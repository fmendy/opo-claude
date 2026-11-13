package es.oposiciones.empresa;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Categorías favoritas de un grupo (se aplican al practicar) y plantillas de empresa
 * asignadas a un grupo con plazo: solo las hacen sus alumnos y mientras el plazo está abierto.
 */
class FavoritasYAsignacionesTest extends PruebaIntegracion {

	@Test
	void favoritas_y_examenes_asignados_al_grupo() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("fav-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion equipo = iniciarSesion("fav-emp-" + s, CodigoRol.OPOSITOR);
		Sesion otra = iniciarSesion("fav-otra-" + s, CodigoRol.OPOSITOR);
		Sesion ana = iniciarSesion("fav-ana-" + s, CodigoRol.OPOSITOR);
		Sesion luis = iniciarSesion("fav-luis-" + s, CodigoRol.OPOSITOR);
		long empresa = empresaVerificada(equipo, admin, "Fav " + s);
		long empresaOtra = empresaVerificada(otra, admin, "Otra " + s);
		int categoria = JsonPath.read(enviar(post("/api/v1/empresas/" + empresa + "/categorias"), equipo.bearer(),
				"{\"nombre\":\"Favorita\"}").andReturn().getResponse().getContentAsString(), "$.id");
		int ajena = JsonPath.read(enviar(post("/api/v1/empresas/" + empresaOtra + "/categorias"), otra.bearer(),
				"{\"nombre\":\"Ajena\"}").andReturn().getResponse().getContentAsString(), "$.id");
		String json = enviar(post("/api/v1/preguntas"), equipo.bearer(), "{\"enunciado\":\"Pregunta favorita de la academia " + s
				+ "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},{\"texto\":\"No\"}],\"categoriaIds\":[" + categoria
				+ "],\"publicar\":true,\"empresaId\":" + empresa + "}").andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		long pregunta = ((Number) JsonPath.read(json, "$.id")).longValue();

		json = enviar(post("/api/v1/empresas/" + empresa + "/grupos"), equipo.bearer(), "{\"titulo\":\"Grupo\"}")
				.andReturn().getResponse().getContentAsString();
		long grupo = ((Number) JsonPath.read(json, "$.id")).longValue();
		json = enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), equipo.bearer(), "{\"nick\":\"fav-ana-" + s + "\"}")
				.andReturn().getResponse().getContentAsString();
		enviar(post("/api/v1/invitaciones/" + JsonPath.read(json, "$.id") + "/aceptar"), ana.bearer(), "")
				.andExpect(status().isOk());

		// Favoritas: sin ellas no se puede practicar el grupo; las de otra empresa no valen
		String practicar = "{\"grupoId\":" + grupo + "}";
		enviar(post("/api/v1/preguntas/aleatoria"), ana.bearer(), practicar)
				.andExpect(jsonPath("$.codigo").value("grupo-sin-favoritas"));
		enviar(put("/api/v1/grupos/" + grupo + "/favoritas"), equipo.bearer(), "{\"categoriaIds\":[" + ajena + "]}")
				.andExpect(jsonPath("$.codigo").value("categoria-inexistente"));
		enviar(put("/api/v1/grupos/" + grupo + "/favoritas"), otra.bearer(), "{\"categoriaIds\":[]}")
				.andExpect(status().isNotFound());
		enviar(put("/api/v1/grupos/" + grupo + "/favoritas"), equipo.bearer(), "{\"categoriaIds\":[" + categoria + "]}")
				.andExpect(jsonPath("$.categoriaFavoritaIds[0]").value(categoria));
		mvc.perform(get("/api/v1/mis-grupos").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$[0].favoritas[0].nombre").value("Favorita"));
		enviar(post("/api/v1/preguntas/aleatoria"), ana.bearer(), practicar)
				.andExpect(status().isOk()).andExpect(jsonPath("$.id").value(pregunta));
		enviar(post("/api/v1/preguntas/aleatoria"), luis.bearer(), practicar).andExpect(status().isNotFound());

		// Plantilla de la empresa: sin asignar, sus alumnos no la ven
		json = enviar(post("/api/v1/plantillas"), equipo.bearer(), "{\"titulo\":\"Simulacro " + s
				+ "\",\"aleatoria\":false,\"preguntaIds\":[" + pregunta + "],\"empresaId\":" + empresa + "}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.resumen.visibilidad").value("EMPRESA"))
				.andReturn().getResponse().getContentAsString();
		long plantilla = ((Number) JsonPath.read(json, "$.resumen.id")).longValue();
		mvc.perform(get("/api/v1/empresas/" + empresa + "/plantillas").header(HttpHeaders.AUTHORIZATION, equipo.bearer()))
				.andExpect(jsonPath("$[*].id", hasItem((int) plantilla)));
		mvc.perform(get("/api/v1/empresas/" + empresa + "/plantillas").header(HttpHeaders.AUTHORIZATION, otra.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/plantillas/" + plantilla).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().isNotFound());

		// Asignada con apertura futura: aún no
		Instant manana = Instant.now().plus(1, ChronoUnit.DAYS);
		json = enviar(post("/api/v1/grupos/" + grupo + "/plantillas"), equipo.bearer(),
				"{\"plantillaId\":" + plantilla + ",\"apertura\":\"" + manana + "\"}")
				.andExpect(status().isCreated()).andExpect(jsonPath("$.plazo").value("PROXIMA"))
				.andReturn().getResponse().getContentAsString();
		long asignacion = ((Number) JsonPath.read(json, "$.id")).longValue();
		enviar(post("/api/v1/grupos/" + grupo + "/plantillas"), equipo.bearer(), "{\"plantillaId\":" + plantilla + "}")
				.andExpect(jsonPath("$.codigo").value("ya-asignada"));
		mvc.perform(get("/api/v1/mis-grupos/examenes").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$[0].plazo").value("PROXIMA"))
				.andExpect(jsonPath("$[0].titulo").value("Simulacro " + s));
		enviar(post("/api/v1/intentos"), ana.bearer(), "{\"plantillaId\":" + plantilla + "}").andExpect(status().isNotFound());

		// Abierta: la ve y la hace; el PDF (con soluciones) sigue siendo solo para el equipo
		mvc.perform(delete("/api/v1/grupos/" + grupo + "/plantillas/" + asignacion).header(HttpHeaders.AUTHORIZATION,
				equipo.bearer())).andExpect(status().isNoContent());
		enviar(post("/api/v1/grupos/" + grupo + "/plantillas"), equipo.bearer(), "{\"plantillaId\":" + plantilla
				+ ",\"cierre\":\"" + manana + "\"}").andExpect(jsonPath("$.plazo").value("ABIERTA"));
		mvc.perform(get("/api/v1/plantillas/" + plantilla).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().isOk());
		enviar(post("/api/v1/intentos"), ana.bearer(), "{\"plantillaId\":" + plantilla + "}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.preguntas[0].preguntaId").value(pregunta));
		mvc.perform(get("/api/v1/plantillas/" + plantilla + "/pdf").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/plantillas/" + plantilla).header(HttpHeaders.AUTHORIZATION, luis.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/plantillas/" + plantilla)).andExpect(status().isNotFound());

		// Otra empresa no puede asignar la plantilla a su grupo ni ver las asignaciones
		json = enviar(post("/api/v1/empresas/" + empresaOtra + "/grupos"), otra.bearer(), "{\"titulo\":\"Suyo\"}")
				.andReturn().getResponse().getContentAsString();
		long grupoOtra = ((Number) JsonPath.read(json, "$.id")).longValue();
		enviar(post("/api/v1/grupos/" + grupoOtra + "/plantillas"), otra.bearer(), "{\"plantillaId\":" + plantilla + "}")
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/grupos/" + grupo + "/plantillas").header(HttpHeaders.AUTHORIZATION, otra.bearer()))
				.andExpect(status().isNotFound());
		enviar(post("/api/v1/grupos/" + grupo + "/plantillas"), equipo.bearer(), "{\"plantillaId\":" + plantilla
				+ ",\"apertura\":\"" + manana + "\",\"cierre\":\"" + Instant.now() + "\"}")
				.andExpect(jsonPath("$.codigo").value("rango-fechas-invalido"));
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
