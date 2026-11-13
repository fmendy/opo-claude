package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.pregunta.CatalogosPregunta.Dificultad;

/**
 * Dificultad automática (plan §7.5): se reclasifica por porcentaje de acierto con un mínimo
 * de respuestas (4 en las pruebas), solo cambia lo que cambia y queda en el historial.
 */
class DificultadTest extends PruebaIntegracion {

	private static final String RANGOS_INICIALES = """
			{"rangos":[{"codigo":"MUY_FACIL","aciertoMinimo":85,"aciertoMaximo":100},
			 {"codigo":"FACIL","aciertoMinimo":70,"aciertoMaximo":84.99},
			 {"codigo":"MEDIA","aciertoMinimo":45,"aciertoMaximo":69.99},
			 {"codigo":"DIFICIL","aciertoMinimo":25,"aciertoMaximo":44.99},
			 {"codigo":"MUY_DIFICIL","aciertoMinimo":0,"aciertoMaximo":24.99}]}""";

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private TareaDificultad tarea;

	private Sesion admin;
	private Sesion usuario;
	private long tema;
	private String sufijo;

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-dificultad", CodigoRol.ADMINISTRADOR);
		sufijo = String.valueOf(System.nanoTime());
		usuario = iniciarSesion("opositor-dificultad-" + sufijo, CodigoRol.OPOSITOR);
		long opo = id(crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Dificultad " + sufijo + "\",\"nivel\":\"C1\"}"));
		tema = id(crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
	}

	@Test
	void reclasifica_por_porcentaje_de_acierto_y_solo_audita_los_cambios() throws Exception {
		long[] dificil = pregunta("difícil");
		long[] facil = pregunta("fácil");
		long[] pocas = pregunta("con pocas respuestas");
		// 1 de 5 (20 %): muy difícil; 4 de 4 (100 %): muy fácil; 3 respuestas: no se toca
		responder(dificil, true);
		for (int i = 0; i < 3; i++) {
			responder(dificil, false);
		}
		responder(dificil, null);
		for (int i = 0; i < 4; i++) {
			responder(facil, true);
		}
		for (int i = 0; i < 3; i++) {
			responder(pocas, false);
		}

		recalcular().andExpect(status().isOk()).andExpect(jsonPath("$.minimoRespuestas").value(4));
		assertThat(dificultad(dificil[0])).isEqualTo(Dificultad.MUY_DIFICIL.id());
		assertThat(dificultad(facil[0])).isEqualTo(Dificultad.MUY_FACIL.id());
		assertThat(dificultad(pocas[0])).isEqualTo(Dificultad.MEDIA.id());
		assertThat(contar("SELECT COUNT(*) FROM pregunta WHERE id = ? AND fecha_calculo_dificultad IS NOT NULL", pocas[0])).isZero();
		// Porcentaje y respuestas se guardan en todas, también en las que no llegan al mínimo
		assertThat(contar("SELECT total_respuestas FROM pregunta WHERE id = ?", dificil[0])).isEqualTo(5);
		assertThat(jdbc.sql("SELECT porcentaje_acierto FROM pregunta WHERE id = ?").param(dificil[0]).query(BigDecimal.class)
				.single()).isEqualByComparingTo("20");
		assertThat(contar("SELECT total_respuestas FROM pregunta WHERE id = ?", pocas[0])).isEqualTo(3);
		long revisiones = revisiones(dificil[0]);

		// Sin respuestas nuevas, la tarea nocturna no cambia nada ni crea revisiones (solo anota la fecha)
		tarea.recalcular();
		assertThat(revisiones(dificil[0])).isEqualTo(revisiones);
		assertThat(contar("SELECT COUNT(*) FROM pregunta WHERE id = ? AND fecha_calculo_dificultad IS NOT NULL", facil[0])).isEqualTo(1);

		// Ficha de respuestas para el administrador
		mvc.perform(get("/api/v1/admin/preguntas/{id}/respuestas", dificil[0]).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.respuestas").value(5))
				.andExpect(jsonPath("$.aciertos").value(1))
				.andExpect(jsonPath("$.fallos").value(3))
				.andExpect(jsonPath("$.blancos").value(1))
				.andExpect(jsonPath("$.porcentajeAcierto").value(20))
				.andExpect(jsonPath("$.dificultad").value("MUY_DIFICIL"))
				.andExpect(jsonPath("$.opciones", hasSize(2)))
				.andExpect(jsonPath("$.masElegidaId").value(dificil[3]));

		// Un usuario normal no puede
		mvc.perform(post("/api/v1/admin/preguntas/dificultad/recalcular").header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(status().isForbidden());
	}

	@Test
	void rangos_editables_sin_huecos_ni_solapes() throws Exception {
		mvc.perform(get("/api/v1/admin/preguntas/dificultad/rangos").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(jsonPath("$", hasSize(5))).andExpect(jsonPath("$[0].codigo").value("MUY_FACIL"));
		rangos(RANGOS_INICIALES.replace("\"aciertoMaximo\":84.99", "\"aciertoMaximo\":80"))
				.andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("rangos-dificultad"));
		rangos(RANGOS_INICIALES.replace("{\"codigo\":\"MEDIA\",\"aciertoMinimo\":45,\"aciertoMaximo\":69.99},", ""))
				.andExpect(status().isBadRequest());
		try {
			// Muy fácil desde el 90 %: una pregunta con el 87,5 % pasa a fácil
			long[] p = pregunta("casi");
			for (int i = 0; i < 7; i++) {
				responder(p, true);
			}
			responder(p, false);
			rangos(RANGOS_INICIALES.replace("\"aciertoMinimo\":85", "\"aciertoMinimo\":90")
					.replace("\"aciertoMaximo\":84.99", "\"aciertoMaximo\":89.99"))
					.andExpect(status().isOk()).andExpect(jsonPath("$[1].aciertoMaximo").value(89.99));
			recalcular();
			assertThat(dificultad(p[0])).isEqualTo(Dificultad.FACIL.id());
		} finally {
			rangos(RANGOS_INICIALES).andExpect(status().isOk());
		}
		assertThat(jdbc.sql("SELECT acierto_minimo FROM cat_dificultad WHERE id = 1").query(BigDecimal.class).single())
				.isEqualByComparingTo("85");
	}

	/** @return id, versión, correcta, incorrecta */
	private long[] pregunta(String texto) throws Exception {
		String r = crear("/api/v1/preguntas", """
				{"enunciado":"Pregunta %s %s","temaIds":[%d],"publicar":true,
				 "opciones":[{"texto":"Correcta","correcta":true},{"texto":"Incorrecta"}]}""".formatted(texto, sufijo, tema));
		long id = id(r);
		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(id).query(Long.class).single();
		return new long[] { id, version, ((Number) JsonPath.read(r, "$.opciones[0].id")).longValue(),
				((Number) JsonPath.read(r, "$.opciones[1].id")).longValue() };
	}

	private void responder(long[] p, Boolean acierto) throws Exception {
		String opcion = acierto == null ? "" : ",\"opcionId\":" + (acierto ? p[2] : p[3]);
		mvc.perform(post("/api/v1/preguntas/{id}/corregir", p[0]).header(HttpHeaders.AUTHORIZATION, usuario.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("{\"versionId\":" + p[1] + opcion + "}"))
				.andExpect(status().isOk());
	}

	private ResultActions recalcular() throws Exception {
		return mvc.perform(post("/api/v1/admin/preguntas/dificultad/recalcular").header(HttpHeaders.AUTHORIZATION, admin.bearer()));
	}

	private ResultActions rangos(String json) throws Exception {
		return mvc.perform(put("/api/v1/admin/preguntas/dificultad/rangos").header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private long dificultad(long pregunta) {
		return contar("SELECT dificultad_id FROM pregunta WHERE id = ?", pregunta);
	}

	private long revisiones(long pregunta) {
		return contar("SELECT COUNT(*) FROM pregunta_aud WHERE id = ?", pregunta);
	}

	private long contar(String sql, Object... parametros) {
		return jdbc.sql(sql).params(parametros).query(Long.class).single();
	}

	private String crear(String ruta, String json) throws Exception {
		return mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, admin.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
