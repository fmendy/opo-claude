package es.oposiciones.pregunta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * Vigencia (plan §7.5): si una norma se modifica o se deroga, las preguntas que la citan en
 * su versión actual quedan pendientes de revisar. Y detección de duplicados al escribir.
 */
class VigenciaYDuplicadosTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion admin;
	private Sesion autor;
	private String sufijo;
	private long tema;
	private long norma;

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-vigencia", CodigoRol.ADMINISTRADOR);
		sufijo = String.valueOf(System.nanoTime());
		autor = iniciarSesion("autor-vigencia-" + sufijo, CodigoRol.OPOSITOR);
		long opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Vigencia " + sufijo + "\",\"nivel\":\"C1\"}"));
		tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
		norma = id(crear(admin, "/api/v1/admin/normas", "{\"titulo\":\"Ley de prueba " + sufijo + "\"}"));
	}

	@Test
	void una_norma_modificada_manda_sus_preguntas_a_revisar() throws Exception {
		long cita = pregunta("Pregunta que cita la ley " + sufijo, true);
		long noCita = pregunta("Pregunta sin fundamento " + sufijo, false);
		long yaNoCita = pregunta("Pregunta que dejó de citarla " + sufijo, true);
		// Una versión nueva sin fundamento: la versión actual ya no la cita
		enviar(autor, put("/api/v1/preguntas/{id}", yaNoCita), cuerpo("Pregunta que dejó de citarla " + sufijo, false, version(yaNoCita)))
				.andExpect(status().isOk());

		marcarModificada().andExpect(status().isOk())
				.andExpect(jsonPath("$.afectadas").value(1))
				.andExpect(jsonPath("$.norma.fechaUltimaModificacion").value("2026-11-01"));
		detalle(cita).andExpect(jsonPath("$.revisionVigencia").value(true));
		detalle(noCita).andExpect(jsonPath("$.revisionVigencia").value(false));
		detalle(yaNoCita).andExpect(jsonPath("$.revisionVigencia").value(false));
		// El cambio queda en el historial de la pregunta
		assertThat(jdbc.sql("SELECT COUNT(*) FROM pregunta_aud WHERE id = ? AND revision_vigencia = 1").param(cita)
				.query(Long.class).single()).isEqualTo(1);
		// Filtro de pendientes en «Mis preguntas»
		enviar(autor, get("/api/v1/preguntas").param("vigencia", "true"), null)
				.andExpect(jsonPath("$.contenido[*].id", hasItem((int) cita)))
				.andExpect(jsonPath("$.contenido[*].id", not(hasItem((int) noCita))))
				.andExpect(jsonPath("$.contenido[0].revisionVigencia").value(true));
		// En la práctica se avisa de que puede estar desactualizada
		mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON)
				.content("{\"temaIds\":[" + tema + "],\"excluirIds\":[" + noCita + "," + yaNoCita + "]}"))
				.andExpect(jsonPath("$.id").value(cita)).andExpect(jsonPath("$.revisionVigencia").value(true));
		// Marcarla otra vez no repite las ya pendientes
		marcarModificada().andExpect(jsonPath("$.afectadas").value(0));

		// El autor confirma que sigue vigente
		enviar(autor, post("/api/v1/preguntas/{id}/vigencia", cita), null).andExpect(status().isOk())
				.andExpect(jsonPath("$.revisionVigencia").value(false));
		assertThat(jdbc.sql("SELECT fecha_revision_vigencia IS NOT NULL FROM pregunta WHERE id = ?").param(cita)
				.query(Boolean.class).single()).isTrue();
		// Nadie más puede confirmarla
		Sesion otro = iniciarSesion("otro-vigencia-" + sufijo, CodigoRol.OPOSITOR);
		enviar(otro, post("/api/v1/preguntas/{id}/vigencia", cita), null).andExpect(status().isNotFound());

		// Derogar la norma también la manda a revisar; editar el contenido la da por revisada
		String n = enviar(admin, get("/api/v1/admin/normas/{id}", norma), null).andReturn().getResponse().getContentAsString();
		enviar(admin, put("/api/v1/admin/normas/{id}", norma), "{\"titulo\":\"Ley de prueba " + sufijo
				+ "\",\"vigente\":false,\"version\":" + JsonPath.read(n, "$.version") + "}").andExpect(status().isOk());
		detalle(cita).andExpect(jsonPath("$.revisionVigencia").value(true));
		enviar(autor, put("/api/v1/preguntas/{id}", cita), cuerpo("Pregunta que cita la ley, corregida " + sufijo, true, version(cita)))
				.andExpect(jsonPath("$.revisionVigencia").value(false));
	}

	@Test
	void avisa_de_preguntas_identicas_o_parecidas() throws Exception {
		String enunciado = "Según la Constitución, quién sanciona y promulga las leyes aprobadas por las Cortes " + sufijo;
		long existente = pregunta(enunciado, false);
		// Idéntica: mismo enunciado y opciones
		similares(enunciado, "[\"Correcta\",\"Incorrecta\"]", null)
				.andExpect(jsonPath("$[0].preguntaId").value(existente))
				.andExpect(jsonPath("$[0].identica").value(true));
		// Parecida: el mismo enunciado con otra palabra
		similares(enunciado.replace("sanciona", "firma"), "[\"Otra\",\"Distinta\"]", null)
				.andExpect(jsonPath("$[0].preguntaId").value(existente))
				.andExpect(jsonPath("$[0].identica").value(false))
				.andExpect(jsonPath("$[0].parecido").isNumber());
		// Al editarla no se compara consigo misma
		similares(enunciado, "[\"Correcta\",\"Incorrecta\"]", existente).andExpect(jsonPath("$", hasSize(0)));
		// Un borrador solo se le propone a su autor
		String borrador = "Borrador privado sobre el plazo de los recursos de alzada " + sufijo;
		crear(autor, "/api/v1/preguntas", cuerpo(borrador, false, null));
		similares(borrador, "[\"Correcta\",\"Incorrecta\"]", null).andExpect(jsonPath("$[0].identica").value(true));
		Sesion otro = iniciarSesion("otro-duplicados-" + sufijo, CodigoRol.OPOSITOR);
		enviar(otro, post("/api/v1/preguntas/similares"), "{\"enunciado\":\"" + borrador + "\",\"opciones\":[\"Correcta\",\"Incorrecta\"]}")
				.andExpect(jsonPath("$", hasSize(0)));
	}

	private long pregunta(String enunciado, boolean conFundamento) throws Exception {
		return id(crear(autor, "/api/v1/preguntas", cuerpo(enunciado, conFundamento, null).replace("\"publicar\":false", "\"publicar\":true")));
	}

	private String cuerpo(String enunciado, boolean conFundamento, Long version) {
		return """
				{"enunciado":"%s","temaIds":[%d],"publicar":false,%s%s
				 "opciones":[{"texto":"Correcta","correcta":true},{"texto":"Incorrecta"}]}"""
				.formatted(enunciado, tema, conFundamento ? "\"fundamentos\":[{\"normaId\":" + norma + ",\"articulo\":\"art. 1\"}]," : "",
						version == null ? "" : "\"version\":" + version + ",");
	}

	private long version(long pregunta) {
		return jdbc.sql("SELECT version FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
	}

	private ResultActions marcarModificada() throws Exception {
		return enviar(admin, post("/api/v1/admin/normas/{id}/modificada", norma).param("fecha", "2026-11-01"), null);
	}

	private ResultActions detalle(long pregunta) throws Exception {
		return enviar(autor, get("/api/v1/preguntas/{id}", pregunta), null);
	}

	private ResultActions similares(String enunciado, String opciones, Long excluir) throws Exception {
		return enviar(autor, post("/api/v1/preguntas/similares"), "{\"enunciado\":\"" + enunciado + "\",\"opciones\":" + opciones
				+ (excluir == null ? "" : ",\"excluirId\":" + excluir) + "}");
	}

	private ResultActions enviar(Sesion s, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		MockHttpServletRequestBuilder b = peticion.header(HttpHeaders.AUTHORIZATION, s.bearer());
		if (json != null) {
			b = b.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return mvc.perform(b);
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return enviar(s, post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
