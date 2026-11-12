package es.oposiciones.moderacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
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
 * Reportes y moderación (plan §2 y §7.4): regla de 3 reportes, ocultación en la práctica,
 * cola de revisión y las tres resoluciones.
 */
class ModeracionTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private String sufijo;
	private Sesion admin;
	private Sesion autor;
	private Sesion ana;
	private Sesion bea;
	private Sesion carlos;
	private long tema;
	private long pregunta;

	@BeforeEach
	void preparar() throws Exception {
		String n = String.valueOf(System.nanoTime());
		sufijo = n.substring(n.length() - 9);
		admin = iniciarSesion("admin-moderacion", CodigoRol.ADMINISTRADOR);
		autor = iniciarSesion("autor-" + sufijo, CodigoRol.OPOSITOR);
		ana = iniciarSesion("ana-m-" + sufijo, CodigoRol.OPOSITOR);
		bea = iniciarSesion("bea-m-" + sufijo, CodigoRol.OPOSITOR);
		carlos = iniciarSesion("carlos-m-" + sufijo, CodigoRol.OPOSITOR);
		long opo = crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Moderacion " + sufijo + "\",\"nivel\":\"C2\"}");
		tema = crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}");
		pregunta = pregunta(autor, "Pregunta dudosa " + sufijo, true);
	}

	@Test
	void con_tres_reportes_la_pregunta_pasa_a_revision_y_deja_de_salir() throws Exception {
		reportar(ana, pregunta, "{\"motivo\":\"RESPUESTA_INCORRECTA\",\"comentario\":\"La correcta es la B\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.motivo").value("RESPUESTA_INCORRECTA"));
		reportar(bea, pregunta, "{\"motivo\":\"MAL_FORMULADA\"}").andExpect(status().isCreated());
		assertEstado("ACTIVA");
		aleatoria().andExpect(jsonPath("$.id").value(pregunta));

		reportar(carlos, pregunta, "{\"motivo\":\"RESPUESTA_INCORRECTA\"}").andExpect(status().isCreated());
		assertEstado("EN_REVISION");
		aleatoria().andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("sin-preguntas"));

		// El autor ve los reportes, pero no quién los hizo
		con(autor, get("/api/v1/preguntas/{id}/reportes", pregunta))
				.andExpect(jsonPath("$", hasSize(3)))
				.andExpect(jsonPath("$[0].estado").value("EN_REVISION"))
				.andExpect(jsonPath("$[2].comentario").value("La correcta es la B"))
				.andExpect(jsonPath("$[2].numeroVersion").value(1))
				.andExpect(content().string(not(containsString("nick"))))
				.andExpect(content().string(not(containsString("usuarioId"))));

		// En la cola, primero las que están en revisión, con el recuento por motivo
		String cola = con(admin, get("/api/v1/admin/revision?tamano=100")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		String base = "$.contenido[?(@.preguntaId == " + pregunta + ")]";
		assertThat(JsonPath.<List<Object>>read(cola, base + ".reportesSinResolver"))
				.containsExactly(3);
		assertThat(JsonPath.<List<Object>>read(cola, base + ".motivos[0].motivo"))
				.containsExactly("RESPUESTA_INCORRECTA");
		assertThat(JsonPath.<String>read(cola, "$.contenido[0].estado")).isEqualTo("EN_REVISION");

		// El administrador ve quién reportó
		con(admin, get("/api/v1/admin/revision/preguntas/{id}", pregunta))
				.andExpect(jsonPath("$.pregunta.estado").value("EN_REVISION"))
				.andExpect(jsonPath("$.pregunta.opciones[0].correcta").value(true))
				.andExpect(jsonPath("$.reportes", hasSize(3)))
				.andExpect(jsonPath("$.reportes[2].nick").value("ana-m-" + sufijo));

		// Un cuarto reporte con la pregunta ya en revisión entra directamente en revisión
		Sesion david = iniciarSesion("david-m-" + sufijo, CodigoRol.OPOSITOR);
		reportar(david, pregunta, "{\"motivo\":\"OBSOLETA\"}").andExpect(status().isCreated());
		con(autor, get("/api/v1/preguntas/{id}/reportes", pregunta)).andExpect(jsonPath("$[0].estado").value("EN_REVISION"));
	}

	@Test
	void reglas_al_reportar() throws Exception {
		mvc.perform(post("/api/v1/preguntas/{id}/reportes", pregunta).contentType(MediaType.APPLICATION_JSON)
				.content("{\"motivo\":\"OTRO\"}")).andExpect(status().isUnauthorized());
		reportar(autor, pregunta, "{\"motivo\":\"OBSOLETA\"}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("reporte-propio"));
		reportar(ana, pregunta, "{\"motivo\":\"OTRO\"}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("comentario-obligatorio"));
		reportar(ana, pregunta, "{\"motivo\":\"INVENTADO\"}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("valor-catalogo-desconocido"));
		reportar(ana, pregunta, "{\"motivo\":\"OTRO\",\"comentario\":\"<script>alert(1)</script>\"}")
				.andExpect(status().isUnprocessableContent());
		long otra = pregunta(autor, "Otra pregunta " + sufijo, true);
		long versionDeOtra = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(otra)
				.query(Long.class).single();
		reportar(ana, pregunta, "{\"motivo\":\"OBSOLETA\",\"versionId\":" + versionDeOtra + "}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("version-de-otra-pregunta"));

		reportar(ana, pregunta, "{\"motivo\":\"OTRO\",\"comentario\":\"La pregunta cita a < b\"}").andExpect(status().isCreated());
		reportar(ana, pregunta, "{\"motivo\":\"OBSOLETA\"}")
				.andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("reporte-duplicado"));

		// Un borrador no es visible: no se puede reportar
		long borrador = pregunta(autor, "Borrador " + sufijo, false);
		reportar(ana, borrador, "{\"motivo\":\"OBSOLETA\"}").andExpect(status().isNotFound());

		// Permisos: los reportes recibidos solo los ve el autor; la cola, el administrador
		con(bea, get("/api/v1/preguntas/{id}/reportes", pregunta)).andExpect(status().isNotFound());
		con(ana, get("/api/v1/admin/revision")).andExpect(status().isForbidden());
		con(ana, post("/api/v1/admin/revision/preguntas/{id}/resolver", pregunta).contentType(MediaType.APPLICATION_JSON)
				.content("{\"resolucion\":\"RETIRADA\",\"version\":0}")).andExpect(status().isForbidden());
	}

	@Test
	void descartar_devuelve_la_pregunta_a_activa_y_cierra_los_reportes() throws Exception {
		alUmbral();
		long version = versionPregunta();
		resolver("{\"resolucion\":\"DESCARTADO\",\"version\":" + (version - 1) + "}")
				.andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("version-obsoleta"));
		resolver("{\"resolucion\":\"DESCARTADO\",\"nota\":\"La respuesta es correcta\",\"version\":" + version + "}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("ACTIVA"))
				.andExpect(jsonPath("$.reportesResueltos").value(3));
		aleatoria().andExpect(jsonPath("$.id").value(pregunta));
		con(autor, get("/api/v1/preguntas/{id}/reportes", pregunta))
				.andExpect(jsonPath("$[0].estado").value("RESUELTO"))
				.andExpect(jsonPath("$[0].resolucion").value("DESCARTADO"))
				.andExpect(jsonPath("$[0].notaResolucion").value("La respuesta es correcta"));
		resolver("{\"resolucion\":\"DESCARTADO\",\"version\":" + versionPregunta() + "}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("sin-reportes-pendientes"));

		// Ya no está en la cola; el historial del reporte queda en auditoría
		con(admin, get("/api/v1/admin/revision?tamano=100"))
				.andExpect(jsonPath("$.contenido[?(@.preguntaId == " + pregunta + ")]", hasSize(0)));
		long reporte = jdbc.sql("SELECT MIN(id) FROM reporte_pregunta WHERE pregunta_id = ?").param(pregunta)
				.query(Long.class).single();
		con(admin, get("/api/v1/admin/auditoria/reporte/{id}", reporte)).andExpect(status().isOk());
	}

	@Test
	void corregir_exige_una_version_nueva() throws Exception {
		alUmbral();
		resolver("{\"resolucion\":\"CORREGIDA\",\"version\":" + versionPregunta() + "}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("sin-version-nueva"));

		con(admin, put("/api/v1/preguntas/{id}", pregunta).contentType(MediaType.APPLICATION_JSON).content("""
				{"enunciado":"Pregunta corregida %s","temaIds":[%d],"version":%d,
				 "opciones":[{"texto":"Buena","correcta":true},{"texto":"Mala"}]}""".formatted(sufijo, tema, versionPregunta())))
				.andExpect(jsonPath("$.numeroVersion").value(2))
				.andExpect(jsonPath("$.estado").value("EN_REVISION"));
		resolver("{\"resolucion\":\"CORREGIDA\",\"version\":" + versionPregunta() + "}")
				.andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACTIVA"));
		con(autor, get("/api/v1/preguntas/{id}/reportes", pregunta))
				.andExpect(jsonPath("$[0].resolucion").value("CORREGIDA"))
				.andExpect(jsonPath("$[0].numeroVersion").value(1));
	}

	@Test
	void retirar_la_saca_para_siempre_y_el_autor_no_puede_reactivarla() throws Exception {
		reportar(ana, pregunta, "{\"motivo\":\"DERECHOS_DE_AUTOR\"}").andExpect(status().isCreated());
		// Se puede resolver antes de llegar al umbral
		resolver("{\"resolucion\":\"RETIRADA\",\"version\":" + versionPregunta() + "}")
				.andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("RETIRADA"));
		aleatoria().andExpect(status().isNotFound());
		con(autor, post("/api/v1/preguntas/{id}/publicar", pregunta))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("estado-de-moderacion"));
		reportar(bea, pregunta, "{\"motivo\":\"OBSOLETA\"}").andExpect(status().isNotFound());
	}

	private void alUmbral() throws Exception {
		reportar(ana, pregunta, "{\"motivo\":\"RESPUESTA_INCORRECTA\"}").andExpect(status().isCreated());
		reportar(bea, pregunta, "{\"motivo\":\"RESPUESTA_INCORRECTA\"}").andExpect(status().isCreated());
		reportar(carlos, pregunta, "{\"motivo\":\"MAL_FORMULADA\"}").andExpect(status().isCreated());
		assertEstado("EN_REVISION");
	}

	private void assertEstado(String estado) throws Exception {
		con(autor, get("/api/v1/preguntas/{id}", pregunta)).andExpect(jsonPath("$.estado").value(estado));
	}

	private long versionPregunta() {
		return jdbc.sql("SELECT version FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
	}

	private ResultActions aleatoria() throws Exception {
		return mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON)
				.content("{\"temaIds\":[" + tema + "]}"));
	}

	private ResultActions reportar(Sesion s, long id, String json) throws Exception {
		return con(s, post("/api/v1/preguntas/{id}/reportes", id).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions resolver(String json) throws Exception {
		return con(admin, post("/api/v1/admin/revision/preguntas/{id}/resolver", pregunta)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions con(Sesion s, MockHttpServletRequestBuilder peticion) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, s.bearer()));
	}

	private long pregunta(Sesion s, String enunciado, boolean publicar) throws Exception {
		return crear(s, "/api/v1/preguntas", """
				{"enunciado":"%s","temaIds":[%d],"publicar":%s,
				 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"},{"texto":"Depende"}]}"""
				.formatted(enunciado, tema, publicar));
	}

	private long crear(Sesion s, String ruta, String json) throws Exception {
		String r = con(s, post(ruta).contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(r, "$.id")).longValue();
	}
}
