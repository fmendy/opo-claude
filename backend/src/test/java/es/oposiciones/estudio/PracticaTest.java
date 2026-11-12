package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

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
 * Pregunta aleatoria y corrección (plan §7.1): visibilidad, filtros, que la respuesta
 * correcta no viaje antes de corregir, guardado solo para registrados y repeticiones.
 */
class PracticaTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion admin;
	private long opo;
	private long tema;
	private long temaVacio;
	private long p1;
	private long p2;
	private long borrador;
	private long enRevision;
	private long desarrollo;
	private long deOtraOposicion;

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-practica", CodigoRol.ADMINISTRADOR);
		String sufijo = String.valueOf(System.nanoTime());
		opo = crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Practica " + sufijo + "\",\"nivel\":\"C1\"}");
		tema = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}");
		temaVacio = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Vacío\"}");
		long otraOpo = crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Otra " + sufijo + "\",\"nivel\":\"A1\"}");
		long otroTema = crear("/api/v1/admin/temas", "{\"oposicionId\":" + otraOpo + ",\"titulo\":\"Otro\"}");

		p1 = test("Primera pregunta " + sufijo, tema, true);
		p2 = test("Segunda pregunta " + sufijo, tema, true);
		borrador = test("Borrador " + sufijo, tema, false);
		enRevision = test("En revisión " + sufijo, tema, true);
		jdbc.sql("UPDATE pregunta SET estado_id = 4 WHERE id = ?").param(enRevision).update();
		deOtraOposicion = test("De otra oposición " + sufijo, otroTema, true);
		desarrollo = crear("/api/v1/preguntas", """
				{"tipo":"DESARROLLO","enunciado":"Desarrolla el tema %s","explicacion":"Guion orientativo",
				 "temaIds":[%d],"publicar":true}""".formatted(sufijo, tema));
	}

	private long test(String enunciado, long temaId, boolean publicar) throws Exception {
		return crear("/api/v1/preguntas", """
				{"enunciado":"%s","explicacion":"Porque sí","temaIds":[%d],"publicar":%s,
				 "opciones":[{"texto":"Correcta","correcta":true},{"texto":"Incorrecta 1"},{"texto":"Incorrecta 2"},
				             {"texto":"Ninguna de las anteriores","posicionFija":true}]}"""
				.formatted(enunciado, temaId, publicar));
	}

	@Test
	void solo_salen_preguntas_visibles_del_alcance_y_sin_la_respuesta_correcta() throws Exception {
		Set<Long> vistas = new HashSet<>();
		for (int i = 0; i < 40; i++) {
			String json = aleatoria(null, "{\"oposicionId\":" + opo + "}").andExpect(status().isOk())
					.andReturn().getResponse().getContentAsString();
			// Ningún campo revela la correcta (los textos de opción sí pueden contener la palabra)
			assertThat(json).doesNotContain("\"correcta\"", "\"esCorrecta\"", "\"opcionCorrectaId\"", "\"explicacion\"");
			vistas.add(((Number) JsonPath.read(json, "$.id")).longValue());
			assertThat(JsonPath.<String>read(json, "$.opciones[3].texto")).isEqualTo("Ninguna de las anteriores");
		}
		assertThat(vistas).containsExactlyInAnyOrder(p1, p2)
				.doesNotContain(borrador, enRevision, desarrollo, deOtraOposicion);

		// Desarrollo solo si se pide
		aleatoria(null, "{\"temaIds\":[" + tema + "],\"incluirDesarrollo\":true,\"excluirIds\":[" + p1 + "," + p2 + "]}")
				.andExpect(jsonPath("$.id").value(desarrollo))
				.andExpect(jsonPath("$.opciones", hasSize(0)));

		// Alcance sin preguntas
		aleatoria(null, "{\"temaIds\":[" + temaVacio + "]}")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("sin-preguntas"));
	}

	@Test
	void excluir_las_recientes_y_repetir_si_no_queda_otra() throws Exception {
		for (int i = 0; i < 10; i++) {
			aleatoria(null, "{\"oposicionId\":" + opo + ",\"excluirIds\":[" + p1 + "]}")
					.andExpect(jsonPath("$.id").value(p2));
		}
		aleatoria(null, "{\"oposicionId\":" + opo + ",\"excluirIds\":[" + p1 + "," + p2 + "]}")
				.andExpect(status().isOk());
	}

	@Test
	void anonimo_corrige_sin_guardar_nada() throws Exception {
		Map<String, Long> ids = idsDe(p1);
		long antes = contarRespuestas();
		corregir(null, p1, ids.get("version"), ids.get("correcta"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.correcta").value(true))
				.andExpect(jsonPath("$.explicacion").value("Porque sí"))
				.andExpect(jsonPath("$.guardada").value(false));
		assertThat(contarRespuestas()).isEqualTo(antes);
	}

	@Test
	void registrado_guarda_aciertos_fallos_y_blancos_y_no_le_repite_preguntas() throws Exception {
		Sesion opositor = iniciarSesion("opositor-practica-" + System.nanoTime(), CodigoRol.OPOSITOR);
		Map<String, Long> ids = idsDe(p1);

		corregir(opositor, p1, ids.get("version"), ids.get("incorrecta"))
				.andExpect(jsonPath("$.correcta").value(false))
				.andExpect(jsonPath("$.opcionCorrectaId").value(ids.get("correcta")))
				.andExpect(jsonPath("$.guardada").value(true));
		corregir(opositor, p1, ids.get("version"), null).andExpect(jsonPath("$.correcta").value(false));

		var filas = jdbc.sql("SELECT opcion_id, acierto, tiempo_ms, origen_id FROM respuesta_usuario WHERE usuario_id = ?"
				+ " ORDER BY id").param(opositor.usuarioId()).query().listOfRows();
		assertThat(filas).hasSize(2);
		assertThat(((Number) filas.get(0).get("opcion_id")).longValue()).isEqualTo(ids.get("incorrecta"));
		assertThat(filas.get(0).get("acierto")).isIn(false, 0, (byte) 0);
		assertThat(((Number) filas.get(0).get("tiempo_ms")).intValue()).isEqualTo(4200);
		assertThat(((Number) filas.get(0).get("origen_id")).longValue()).isEqualTo(1L);
		assertThat(filas.get(1).get("opcion_id")).isNull();

		// Ya respondió p1: dentro de esta oposición solo le puede salir p2
		for (int i = 0; i < 10; i++) {
			aleatoria(opositor, "{\"oposicionId\":" + opo + "}").andExpect(jsonPath("$.id").value(p2));
		}
	}

	@Test
	void se_corrige_contra_la_version_mostrada_aunque_la_pregunta_cambie() throws Exception {
		Map<String, Long> v1 = idsDe(p1);
		long version = jdbc.sql("SELECT version FROM pregunta WHERE id = ?").param(p1).query(Long.class).single();
		mvc.perform(put("/api/v1/preguntas/{id}", p1).header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"enunciado":"Enunciado nuevo de la versión 2","temaIds":[%d],"version":%d,
						 "opciones":[{"texto":"Nueva correcta","correcta":true},{"texto":"Nueva incorrecta"}]}"""
						.formatted(tema, version)))
				.andExpect(jsonPath("$.numeroVersion").value(2));
		corregir(null, p1, v1.get("version"), v1.get("correcta")).andExpect(jsonPath("$.correcta").value(true));
	}

	@Test
	void reglas_de_correccion() throws Exception {
		Map<String, Long> ids1 = idsDe(p1);
		Map<String, Long> ids2 = idsDe(p2);
		// Opción de otra pregunta
		corregir(null, p1, ids1.get("version"), ids2.get("correcta"))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("opcion-de-otra-version"));
		// Versión de otra pregunta
		corregir(null, p1, ids2.get("version"), ids2.get("correcta")).andExpect(status().isNotFound());
		// Borrador: no se puede corregir (no es visible)
		Map<String, Long> idsBorrador = idsDe(borrador);
		corregir(null, borrador, idsBorrador.get("version"), idsBorrador.get("correcta")).andExpect(status().isNotFound());
		// En revisión: sí (el usuario ya la había visto)
		Map<String, Long> idsRevision = idsDe(enRevision);
		corregir(null, enRevision, idsRevision.get("version"), idsRevision.get("correcta"))
				.andExpect(jsonPath("$.correcta").value(true));
		// Desarrollo: sin corrección, solo orientación
		long vDesarrollo = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(desarrollo)
				.query(Long.class).single();
		corregir(null, desarrollo, vDesarrollo, null)
				.andExpect(jsonPath("$.correcta").isEmpty())
				.andExpect(jsonPath("$.explicacion").value("Guion orientativo"));
	}

	private Map<String, Long> idsDe(long pregunta) {
		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta)
				.query(Long.class).single();
		long correcta = jdbc.sql("SELECT id FROM opcion_respuesta WHERE pregunta_version_id = ? AND es_correcta")
				.param(version).query(Long.class).single();
		long incorrecta = jdbc.sql("SELECT id FROM opcion_respuesta WHERE pregunta_version_id = ? AND NOT es_correcta"
				+ " ORDER BY orden LIMIT 1").param(version).query(Long.class).single();
		return Map.of("version", version, "correcta", correcta, "incorrecta", incorrecta);
	}

	private long contarRespuestas() {
		return jdbc.sql("SELECT COUNT(*) FROM respuesta_usuario").query(Long.class).single();
	}

	private ResultActions aleatoria(Sesion s, String json) throws Exception {
		return mvc.perform(conSesion(post("/api/v1/preguntas/aleatoria"), s)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions corregir(Sesion s, long pregunta, long version, Long opcion) throws Exception {
		return mvc.perform(conSesion(post("/api/v1/preguntas/{id}/corregir", pregunta), s)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"versionId\":" + version + ",\"opcionId\":" + opcion + ",\"tiempoMs\":4200}"));
	}

	private static MockHttpServletRequestBuilder conSesion(MockHttpServletRequestBuilder p, Sesion s) {
		return s == null ? p : p.header(HttpHeaders.AUTHORIZATION, s.bearer());
	}

	private long crear(String ruta, String json) throws Exception {
		String r = mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(r, "$.id")).longValue();
	}
}
