package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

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
 * Motivación ligera (plan §9): racha, objetivo diario, medallas y progreso por oposición.
 */
class ProgresoTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion usuario;
	private long oposicion;
	private long version;

	@BeforeEach
	void preparar() throws Exception {
		String sufijo = String.valueOf(System.nanoTime());
		Sesion admin = iniciarSesion("admin-progreso", CodigoRol.ADMINISTRADOR);
		usuario = iniciarSesion("opositor-progreso-" + sufijo, CodigoRol.OPOSITOR);
		oposicion = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Progreso " + sufijo + "\",\"nivel\":\"C1\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + oposicion + ",\"titulo\":\"Tema\"}"));
		for (int i = 0; i < 2; i++) {
			long pregunta = id(crear(admin, "/api/v1/preguntas", """
					{"enunciado":"Pregunta de progreso %d %s","temaIds":[%d],"publicar":true,
					 "opciones":[{"texto":"Correcta","correcta":true},{"texto":"Incorrecta"}]}""".formatted(i, sufijo, tema)));
			version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
		}
	}

	@Test
	void sin_actividad_no_hay_racha_ni_medallas() throws Exception {
		progreso().andExpect(status().isOk())
				.andExpect(jsonPath("$.preferencias.activa").value(true))
				.andExpect(jsonPath("$.preferencias.objetivoDiario").value(20))
				.andExpect(jsonPath("$.zona").value("UTC"))
				.andExpect(jsonPath("$.hoy").value(0))
				.andExpect(jsonPath("$.racha").value(0))
				.andExpect(jsonPath("$.rachaEnRiesgo").value(false))
				.andExpect(jsonPath("$.semana", hasSize(7)))
				.andExpect(jsonPath("$.medallas", hasSize(ServicioProgreso.TipoMedalla.values().length)))
				.andExpect(jsonPath("$.medallas[?(@.fecha != null)]", hasSize(0)))
				.andExpect(jsonPath("$.oposiciones", hasSize(0)));
		mvc.perform(get("/api/v1/progreso")).andExpect(status().isUnauthorized());
	}

	@Test
	void racha_objetivo_y_medallas() throws Exception {
		LocalDate hoy = LocalDate.now(ZoneOffset.UTC);
		// Ayer y los dos días anteriores: racha de 3 que sigue viva aunque hoy aún no haya nada
		for (int d = 1; d <= 3; d++) {
			responder(hoy.minusDays(d), true);
		}
		// Una racha antigua de 5 días
		for (int d = 20; d <= 24; d++) {
			responder(hoy.minusDays(d), false);
		}
		String json = progreso().andExpect(jsonPath("$.hoy").value(0))
				.andExpect(jsonPath("$.racha").value(3))
				.andExpect(jsonPath("$.rachaEnRiesgo").value(true))
				.andExpect(jsonPath("$.mejorRacha").value(5))
				.andExpect(jsonPath("$.semana[5].respuestas").value(1))
				.andExpect(jsonPath("$.semana[6].fecha").value(hoy.toString()))
				.andReturn().getResponse().getContentAsString();
		assertThat(medalla(json, "PRIMERA_RESPUESTA")).containsEntry("nueva", true);
		assertThat(medalla(json, "RACHA_3")).containsEntry("nueva", true);
		assertThat(medalla(json, "RACHA_7").get("fecha")).isNull();
		assertThat(medalla(json, "RACHA_7")).containsEntry("valor", 5).containsEntry("umbral", 7);
		assertThat(medalla(json, "OBJETIVO_1").get("fecha")).isNull();
		// Progreso: una de las dos preguntas de la oposición acertada
		assertThat(JsonPath.<List<Map<String, Object>>>read(json, "$.oposiciones[?(@.oposicionId == " + oposicion + ")]"))
				.singleElement().satisfies(o -> {
					assertThat(o).containsEntry("acertadas", 1).containsEntry("total", 2);
					assertThat(((Number) o.get("porcentaje")).doubleValue()).isEqualTo(50.0);
				});

		// La segunda consulta no las vuelve a celebrar
		String otra = progreso().andReturn().getResponse().getContentAsString();
		assertThat(medalla(otra, "RACHA_3")).containsEntry("nueva", false);
		assertThat(medalla(otra, "RACHA_3").get("fecha")).isNotNull();

		// Objetivo de 2 al día: hoy se cumple
		preferencias("{\"activa\":true,\"objetivoDiario\":2}").andExpect(status().isOk());
		responder(hoy, true);
		responder(hoy, false);
		String conHoy = progreso().andExpect(jsonPath("$.hoy").value(2))
				.andExpect(jsonPath("$.racha").value(4))
				.andExpect(jsonPath("$.rachaEnRiesgo").value(false))
				.andExpect(jsonPath("$.semana[6].objetivoCumplido").value(true))
				.andExpect(jsonPath("$.semana[5].objetivoCumplido").value(false))
				.andReturn().getResponse().getContentAsString();
		assertThat(medalla(conHoy, "OBJETIVO_1")).containsEntry("nueva", true);
	}

	@Test
	void la_motivacion_se_puede_desactivar() throws Exception {
		responder(LocalDate.now(ZoneOffset.UTC), true);
		preferencias("{\"activa\":false,\"objetivoDiario\":30}").andExpect(status().isOk())
				.andExpect(jsonPath("$.activa").value(false));
		enviar(get("/api/v1/progreso/preferencias"), null).andExpect(jsonPath("$.objetivoDiario").value(30));
		progreso().andExpect(jsonPath("$.preferencias.activa").value(false))
				.andExpect(jsonPath("$.hoy").doesNotExist())
				.andExpect(jsonPath("$.medallas", hasSize(0)));
		// Desactivada no concede medallas
		assertThat(jdbc.sql("SELECT COUNT(*) FROM medalla_usuario WHERE usuario_id = ?").param(usuario.usuarioId())
				.query(Long.class).single()).isZero();
		// Validación del objetivo y de la zona
		preferencias("{\"activa\":true,\"objetivoDiario\":0}").andExpect(status().isBadRequest());
		preferencias("{\"activa\":true}").andExpect(status().isBadRequest());
		enviar(get("/api/v1/progreso").param("zona", "Marte/Olympus"), null).andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("zona-horaria-desconocida"));
	}

	/** Respuesta guardada a mediodía UTC de ese día (hoy, hace un minuto). */
	private void responder(LocalDate dia, boolean acierto) {
		Instant fecha = dia.equals(LocalDate.now(ZoneOffset.UTC)) ? Instant.now().minus(Duration.ofSeconds(1))
				: dia.atTime(12, 0).toInstant(ZoneOffset.UTC);
		jdbc.sql("""
				INSERT INTO respuesta_usuario (usuario_id, pregunta_version_id, acierto, origen_id, fecha)
				VALUES (?, ?, ?, 1, ?)""").params(usuario.usuarioId(), version, acierto, Timestamp.from(fecha)).update();
	}

	private static Map<String, Object> medalla(String json, String codigo) {
		return JsonPath.<List<Map<String, Object>>>read(json, "$.medallas[?(@.codigo == '" + codigo + "')]").getFirst();
	}

	private ResultActions progreso() throws Exception {
		return enviar(get("/api/v1/progreso").param("zona", "UTC"), null);
	}

	private ResultActions preferencias(String json) throws Exception {
		return enviar(put("/api/v1/progreso/preferencias"), json);
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String json) throws Exception {
		MockHttpServletRequestBuilder b = peticion.header(HttpHeaders.AUTHORIZATION, usuario.bearer());
		if (json != null) {
			b = b.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return mvc.perform(b);
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, s.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
