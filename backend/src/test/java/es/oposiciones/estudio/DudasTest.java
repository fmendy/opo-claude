package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Marca «Dudo»: en la práctica un acierto dudoso no sube de caja; en un examen se guarda con el
 * guardado automático y al corregir se calcula la nota dejando en blanco las dudosas; las
 * estadísticas comparan el acierto con y sin dudas y dicen si compensa arriesgar con la puntuación
 * del último ejercicio oficial.
 */
class DudasTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion admin;
	private Sesion yo;
	private long opo;
	private long examen;
	/** Por pregunta: id, opción correcta y opción incorrecta. */
	private final long[][] p = new long[4][];

	@BeforeEach
	void preparar() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		admin = iniciarSesion("dudas-admin", CodigoRol.ADMINISTRADOR);
		yo = iniciarSesion("dudas-" + s, CodigoRol.OPOSITOR);
		opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Dudas " + s + "\",\"nivel\":\"C1\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
		long convocatoria = id(crear(admin, "/api/v1/admin/convocatorias",
				"{\"oposicionId\":" + opo + ",\"titulo\":\"Convocatoria " + s + "\"}"));
		for (int i = 0; i < 4; i++) {
			String r = crear(admin, "/api/v1/preguntas", """
					{"enunciado":"Pregunta %d de dudas %s","temaIds":[%d],"publicar":true,"explicacion":"Porque sí",
					 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true},{"texto":"Tercera"}]}"""
					.formatted(i + 1, s, tema));
			p[i] = new long[] { id(r), ((Number) JsonPath.read(r, "$.opciones[1].id")).longValue(),
					((Number) JsonPath.read(r, "$.opciones[0].id")).longValue() };
		}
		String e = crear(admin, "/api/v1/admin/examenes-oficiales", """
				{"convocatoriaId":%d,"titulo":"Ejercicio","duracionMinutos":60,"puntosAcierto":1,"puntosFallo":0.25,
				 "puntosBlanco":0,"publicado":true,"secciones":[{"titulo":"Única parte"}]}""".formatted(convocatoria));
		examen = ((Number) JsonPath.read(e, "$.resumen.id")).longValue();
		enviar(admin, put("/api/v1/admin/examenes-oficiales/{id}/preguntas", examen), """
				{"preguntas":[{"preguntaId":%d,"seccion":1},{"preguntaId":%d,"seccion":1},
				 {"preguntaId":%d,"seccion":1},{"preguntaId":%d,"seccion":1}]}"""
				.formatted(p[0][0], p[1][0], p[2][0], p[3][0])).andExpect(status().isOk());
	}

	@Test
	void un_acierto_dudoso_no_sube_de_caja() throws Exception {
		corregir(p[0], true, true).andExpect(status().isOk())
				.andExpect(jsonPath("$.correcta").value(true))
				.andExpect(jsonPath("$.repaso.caja").value(1));
		corregir(p[0], true, false).andExpect(jsonPath("$.repaso.caja").value(2));
		corregir(p[0], true, true).andExpect(jsonPath("$.repaso.caja").value(2));
		corregir(p[0], false, true).andExpect(jsonPath("$.repaso.caja").value(1));
		// En blanco no se guarda como dudosa
		enviar(yo, post("/api/v1/preguntas/{id}/corregir", p[1][0]),
				"{\"versionId\":%d,\"dudosa\":true}".formatted(version(p[1][0]))).andExpect(status().isOk());
		seguridad(null).andExpect(jsonPath("$.dudosas.respuestas").value(3))
				.andExpect(jsonPath("$.dudosas.aciertos").value(2))
				.andExpect(jsonPath("$.seguras.respuestas").value(1))
				.andExpect(jsonPath("$.puntuacion").doesNotExist())
				.andExpect(jsonPath("$.recomendacion").doesNotExist());
	}

	@Test
	void examen_con_dudosas_y_recomendacion() throws Exception {
		String intento = enviar(yo, post("/api/v1/intentos"), "{\"examenOficialId\":" + examen + ",\"modo\":\"SIMULACRO\"}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long id = id(intento);
		Map<Long, Integer> orden = ordenes(intento);
		// 1: acierto dudoso, 2: fallo dudoso, 3: acierto seguro, 4: en blanco
		enviar(yo, put("/api/v1/intentos/{id}/respuestas", id), """
				{"respuestas":[{"orden":%d,"opcionId":%d,"dudosa":true},{"orden":%d,"opcionId":%d,"dudosa":true},
				 {"orden":%d,"opcionId":%d},{"orden":%d,"dudosa":true}]}"""
				.formatted(orden.get(p[0][0]), p[0][1], orden.get(p[1][0]), p[1][2], orden.get(p[2][0]), p[2][1],
						orden.get(p[3][0])))
				.andExpect(status().isOk());
		// Quitar la marca de la 4 (no cambia la respuesta)
		enviar(yo, put("/api/v1/intentos/{id}/respuestas", id),
				"{\"respuestas\":[{\"orden\":%d,\"dudosa\":false}]}".formatted(orden.get(p[3][0]))).andExpect(status().isOk());
		mvc.perform(get("/api/v1/intentos/{id}", id).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.dudosas", containsInAnyOrder(orden.get(p[0][0]), orden.get(p[1][0]))))
				.andExpect(jsonPath("$.analisisDudas").doesNotExist());
		String corregido = mvc.perform(post("/api/v1/intentos/{id}/corregir", id).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.analisisDudas.dudosas").value(2))
				.andExpect(jsonPath("$.analisisDudas.acertadas").value(1))
				.andExpect(jsonPath("$.analisisDudas.falladas").value(1))
				.andReturn().getResponse().getContentAsString();
		assertThat(new BigDecimal(JsonPath.read(corregido, "$.resultado.nota").toString())).isEqualByComparingTo("1.75");
		assertThat(new BigDecimal(JsonPath.read(corregido, "$.analisisDudas.notaSinDudosas").toString()))
				.isEqualByComparingTo("1");

		// Con 1 / 0,25 / 0 compensa contestar a partir del 20 % de acierto; aún hay pocas dudosas
		seguridad(opo).andExpect(status().isOk())
				.andExpect(jsonPath("$.seguras.respuestas").value(1))
				.andExpect(jsonPath("$.dudosas.respuestas").value(2))
				.andExpect(jsonPath("$.dudosas.porcentajeAcierto").value(50.0))
				.andExpect(jsonPath("$.puntuacion.examen").value("Ejercicio"))
				.andExpect(jsonPath("$.puntuacion.umbral").value(20.0))
				.andExpect(jsonPath("$.minimoDudosas").value(20))
				.andExpect(jsonPath("$.recomendacion").value("POCOS_DATOS"));
		for (int i = 0; i < 18; i++) {
			corregir(p[i % 4], i % 2 == 0, true).andExpect(status().isOk());
		}
		seguridad(opo).andExpect(jsonPath("$.dudosas.respuestas").value(20))
				.andExpect(jsonPath("$.recomendacion").value("CONTESTAR"));
		for (int i = 0; i < 40; i++) {
			corregir(p[i % 4], false, true).andExpect(status().isOk());
		}
		seguridad(opo).andExpect(jsonPath("$.recomendacion").value("DEJAR_EN_BLANCO"));
		mvc.perform(get("/api/v1/estadisticas/seguridad")).andExpect(status().isUnauthorized());
	}

	@Test
	void en_modo_estudio_la_marca_va_con_la_comprobacion() throws Exception {
		String intento = enviar(yo, post("/api/v1/intentos"), "{\"examenOficialId\":" + examen + ",\"modo\":\"ESTUDIO\"}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long id = id(intento);
		int orden = ordenes(intento).get(p[0][0]);
		enviar(yo, post("/api/v1/intentos/{id}/preguntas/{orden}/comprobar", id, orden),
				"{\"opcionId\":%d,\"dudosa\":true}".formatted(p[0][1])).andExpect(status().isOk());
		// Comprobada, la marca ya no cambia
		enviar(yo, put("/api/v1/intentos/{id}/respuestas", id),
				"{\"respuestas\":[{\"orden\":%d,\"opcionId\":%d,\"dudosa\":false}]}".formatted(orden, p[0][1]))
				.andExpect(status().isOk());
		mvc.perform(get("/api/v1/intentos/{id}", id).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.dudosas", hasSize(1)));
		seguridad(opo).andExpect(jsonPath("$.dudosas.respuestas").value(1))
				.andExpect(jsonPath("$.dudosas.aciertos").value(1));
	}

	// --- Ayudas ---

	private ResultActions corregir(long[] pregunta, boolean bien, boolean dudosa) throws Exception {
		return enviar(yo, post("/api/v1/preguntas/{id}/corregir", pregunta[0]),
				"{\"versionId\":%d,\"opcionId\":%d,\"dudosa\":%s}".formatted(version(pregunta[0]),
						bien ? pregunta[1] : pregunta[2], dudosa));
	}

	private long version(long pregunta) {
		return jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
	}

	private ResultActions seguridad(Long oposicion) throws Exception {
		MockHttpServletRequestBuilder b = get("/api/v1/estadisticas/seguridad").header(HttpHeaders.AUTHORIZATION, yo.bearer());
		if (oposicion != null) {
			b = b.param("oposicionId", oposicion.toString());
		}
		return mvc.perform(b);
	}

	private static Map<Long, Integer> ordenes(String intento) {
		List<Number> ids = JsonPath.read(intento, "$.preguntas[*].preguntaId");
		List<Integer> ordenes = JsonPath.read(intento, "$.preguntas[*].orden");
		Map<Long, Integer> m = new HashMap<>();
		for (int i = 0; i < ids.size(); i++) {
			m.put(ids.get(i).longValue(), ordenes.get(i));
		}
		return m;
	}

	private ResultActions enviar(Sesion s, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, s.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return enviar(s, post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		Object id = JsonPath.read(json, "$.id");
		return ((Number) id).longValue();
	}
}
