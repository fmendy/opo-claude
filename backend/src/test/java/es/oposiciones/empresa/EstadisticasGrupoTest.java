package es.oposiciones.empresa;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Criterio de terminado de la fase 4: una empresa crea un grupo, invita a dos opositores y
 * ve solo sus resultados (en sus preguntas, desde que entraron, y nada de quien sale), con
 * ranking opcional para los alumnos.
 */
class EstadisticasGrupoTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Test
	void una_empresa_ve_solo_los_resultados_de_sus_alumnos_en_sus_preguntas() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("est-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion equipo = iniciarSesion("est-emp-" + s, CodigoRol.OPOSITOR);
		Sesion otraEmpresa = iniciarSesion("est-otra-" + s, CodigoRol.OPOSITOR);
		Sesion ana = iniciarSesion("est-ana-" + s, CodigoRol.OPOSITOR);
		Sesion luis = iniciarSesion("est-luis-" + s, CodigoRol.OPOSITOR);
		Sesion pepe = iniciarSesion("est-pepe-" + s, CodigoRol.OPOSITOR);
		long empresa = empresaVerificada(equipo, admin, "Est " + s);
		empresaVerificada(otraEmpresa, admin, "Otra " + s);
		String json = enviar(post("/api/v1/empresas/" + empresa + "/categorias"), equipo.bearer(), "{\"nombre\":\"Leyes\"}")
				.andReturn().getResponse().getContentAsString();
		int categoria = JsonPath.read(json, "$.id");
		long privada1 = pregunta(equipo, "Primera privada de la academia " + s, categoria, empresa, "EMPRESA");
		long privada2 = pregunta(equipo, "Segunda privada de la academia " + s, categoria, empresa, "EMPRESA");
		long publicaEmpresa = pregunta(equipo, "Pública de la academia " + s, null, empresa, "PUBLICA");
		long ajena = pregunta(pepe, "Pregunta pública de otro autor " + s, null, null, null);

		// Antes de entrar en el grupo: no cuenta
		responder(ana, publicaEmpresa, true);
		// Quien no está en el grupo: no cuenta
		responder(pepe, publicaEmpresa, true);

		json = enviar(post("/api/v1/empresas/" + empresa + "/grupos"), equipo.bearer(), "{\"titulo\":\"Mañanas\"}")
				.andReturn().getResponse().getContentAsString();
		long grupo = ((Number) JsonPath.read(json, "$.id")).longValue();
		unirse(equipo, grupo, ana, "est-ana-" + s);
		unirse(equipo, grupo, luis, "est-luis-" + s);

		responder(ana, privada1, true);
		responder(ana, privada2, false);
		responder(luis, privada1, true);
		// Una pregunta que no es de la empresa: no cuenta
		responder(ana, ajena, true);

		String ruta = "/api/v1/grupos/" + grupo + "/estadisticas";
		mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, equipo.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cifras.respuestas").value(3))
				.andExpect(jsonPath("$.cifras.aciertos").value(2))
				.andExpect(jsonPath("$.alumnos.length()").value(2))
				.andExpect(jsonPath("$.alumnos[0].nick").value("est-ana-" + s))
				.andExpect(jsonPath("$.alumnos[0].cifras.respuestas").value(2))
				.andExpect(jsonPath("$.alumnos[0].cifras.porcentajeAcierto").value(50.0))
				.andExpect(jsonPath("$.alumnos[1].cifras.respuestas").value(1))
				.andExpect(jsonPath("$.porCategoria[0].nombre").value("Leyes"))
				.andExpect(jsonPath("$.porCategoria[0].cifras.respuestas").value(3));
		mvc.perform(get("/api/v1/grupos/" + grupo + "/miembros/" + ana.usuarioId() + "/estadisticas")
				.header(HttpHeaders.AUTHORIZATION, equipo.bearer()))
				.andExpect(jsonPath("$.cifras.aciertos").value(1))
				.andExpect(jsonPath("$.porCategoria[0].cifras.fallos").value(1));
		mvc.perform(get("/api/v1/grupos/" + grupo + "/miembros/" + pepe.usuarioId() + "/estadisticas")
				.header(HttpHeaders.AUTHORIZATION, equipo.bearer()))
				.andExpect(status().isNotFound());
		// Otra empresa y los alumnos no ven el panel
		mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, otraEmpresa.bearer())).andExpect(status().isNotFound());
		mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, ana.bearer())).andExpect(status().isNotFound());

		// Ranking: apagado por defecto; al activarlo lo ven los alumnos del grupo y nadie más
		String ranking = "/api/v1/mis-grupos/" + grupo + "/ranking";
		mvc.perform(get(ranking).header(HttpHeaders.AUTHORIZATION, ana.bearer())).andExpect(status().isNotFound());
		long version = ((Number) JsonPath.read(mvc.perform(get("/api/v1/grupos/" + grupo)
				.header(HttpHeaders.AUTHORIZATION, equipo.bearer())).andReturn().getResponse().getContentAsString(), "$.version"))
				.longValue();
		enviar(put("/api/v1/grupos/" + grupo), equipo.bearer(), "{\"titulo\":\"Mañanas\",\"ranking\":true,\"version\":" + version + "}")
				.andExpect(jsonPath("$.ranking").value(true));
		mvc.perform(get("/api/v1/mis-grupos").header(HttpHeaders.AUTHORIZATION, luis.bearer()))
				.andExpect(jsonPath("$[0].ranking").value(true));
		mvc.perform(get(ranking).header(HttpHeaders.AUTHORIZATION, luis.bearer()))
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].posicion").value(1))
				.andExpect(jsonPath("$[0].aciertos").value(1))
				.andExpect(jsonPath("$[0].yo").value(true))
				.andExpect(jsonPath("$[1].nick").value("est-ana-" + s));
		mvc.perform(get(ranking).header(HttpHeaders.AUTHORIZATION, pepe.bearer())).andExpect(status().isNotFound());

		// Cuando un alumno sale, la empresa deja de ver sus resultados
		mvc.perform(delete("/api/v1/mis-grupos/" + grupo).header(HttpHeaders.AUTHORIZATION, luis.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, equipo.bearer()))
				.andExpect(jsonPath("$.cifras.respuestas").value(2))
				.andExpect(jsonPath("$.alumnos.length()").value(1));
		mvc.perform(get("/api/v1/grupos/" + grupo + "/miembros/" + luis.usuarioId() + "/estadisticas")
				.header(HttpHeaders.AUTHORIZATION, equipo.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get(ruta + "?desde=2030-01-01T00:00:00Z&hasta=2020-01-01T00:00:00Z").header(HttpHeaders.AUTHORIZATION,
				equipo.bearer())).andExpect(jsonPath("$.codigo").value("rango-fechas-invalido"));
	}

	private void responder(Sesion s, long pregunta, boolean bien) throws Exception {
		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
		long opcion = jdbc.sql("SELECT id FROM opcion_respuesta WHERE pregunta_version_id = ? AND es_correcta = ?")
				.params(version, bien).query(Long.class).list().getFirst();
		enviar(post("/api/v1/preguntas/" + pregunta + "/corregir"), s.bearer(),
				"{\"versionId\":" + version + ",\"opcionId\":" + opcion + ",\"tiempoMs\":5000}")
				.andExpect(status().isOk());
	}

	private long pregunta(Sesion autor, String enunciado, Integer categoria, Long empresa, String visibilidad) throws Exception {
		String json = enviar(post("/api/v1/preguntas"), autor.bearer(), "{\"enunciado\":\"" + enunciado
				+ "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},{\"texto\":\"No\"}],\"categoriaIds\":["
				+ (categoria == null ? "" : categoria) + "],\"publicar\":true"
				+ (empresa == null ? "" : ",\"empresaId\":" + empresa + ",\"visibilidad\":\"" + visibilidad + "\"") + "}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}

	private void unirse(Sesion equipo, long grupo, Sesion alumno, String nick) throws Exception {
		String json = enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), equipo.bearer(), "{\"nick\":\"" + nick + "\"}")
				.andReturn().getResponse().getContentAsString();
		long invitacion = ((Number) JsonPath.read(json, "$.id")).longValue();
		enviar(post("/api/v1/invitaciones/" + invitacion + "/aceptar"), alumno.bearer(), "").andExpect(status().isOk());
	}

	private long empresaVerificada(Sesion propietario, String admin, String nombre) throws Exception {
		String json = enviar(post("/api/v1/empresas"), propietario.bearer(),
				"{\"nombre\":\"" + nombre + "\",\"identificadorFiscal\":\"" + EmpresasTest.dniAleatorio() + "\"}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(json, "$.id")).longValue();
		enviar(post("/api/v1/admin/empresas/" + id + "/verificar"), admin, "").andExpect(status().isOk());
		return id;
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String bearer, String cuerpo) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
				.content(cuerpo));
	}
}
