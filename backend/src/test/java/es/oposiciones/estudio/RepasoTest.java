package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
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
 * Repaso con repetición espaciada (plan §7.5): cada respuesta de un usuario registrado
 * mueve la pregunta de caja; «Hoy toca repasar» y «Mis falladas».
 */
class RepasoTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion usuario;
	private long opo;
	/** Por pregunta: id, versión, correcta, incorrecta. */
	private final Map<String, long[]> p = new HashMap<>();

	@BeforeEach
	void preparar() throws Exception {
		Sesion admin = iniciarSesion("admin-repaso", CodigoRol.ADMINISTRADOR);
		String sufijo = String.valueOf(System.nanoTime());
		usuario = iniciarSesion("opositor-repaso-" + sufijo, CodigoRol.OPOSITOR);
		opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Repaso " + sufijo + "\",\"nivel\":\"C1\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
		for (String n : new String[] { "fallada", "acertada", "otra" }) {
			String r = crear(admin, "/api/v1/preguntas", """
					{"enunciado":"Pregunta %s del repaso %s","temaIds":[%d],"publicar":true,
					 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true},{"texto":"Tercera"}]}"""
					.formatted(n, sufijo, tema));
			p.put(n, new long[] { id(r), versionActual(id(r)), ((Number) JsonPath.read(r, "$.opciones[1].id")).longValue(),
					((Number) JsonPath.read(r, "$.opciones[0].id")).longValue() });
		}
	}

	@Test
	void hoy_toca_y_mis_falladas() throws Exception {
		// Practicando: una fallada (vuelve mañana) y una acertada (en 3 días)
		corregir("fallada", false, null).andExpect(jsonPath("$.repaso.caja").value(1))
				.andExpect(jsonPath("$.repaso.intervaloDias").value(1));
		corregir("acertada", true, null).andExpect(jsonPath("$.repaso.caja").value(2))
				.andExpect(jsonPath("$.repaso.intervaloDias").value(3));

		resumen().andExpect(jsonPath("$.pendientesHoy").value(0))
				.andExpect(jsonPath("$.falladas").value(1))
				.andExpect(jsonPath("$.total").value(2))
				.andExpect(jsonPath("$.cajas[0]").value(1))
				.andExpect(jsonPath("$.cajas[1]").value(1))
				.andExpect(jsonPath("$.proximosDias", hasSize(7)))
				.andExpect(jsonPath("$.proximosDias[0].preguntas").value(1));
		siguiente("HOY").andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("sin-preguntas"));
		siguiente("FALLADAS").andExpect(status().isOk())
				.andExpect(jsonPath("$.pregunta.id").value(p.get("fallada")[0]))
				.andExpect(jsonPath("$.caja").value(1))
				.andExpect(jsonPath("$.pendientes").value(1))
				// Sin la respuesta correcta
				.andExpect(jsonPath("$.pregunta.opciones[0].correcta").doesNotExist());

		// Llega el día: la fallada toca hoy
		jdbc.sql("UPDATE repaso_pregunta SET proxima_revision = UTC_TIMESTAMP(6) - INTERVAL 1 HOUR WHERE pregunta_id = ?")
				.param(p.get("fallada")[0]).update();
		resumen().andExpect(jsonPath("$.pendientesHoy").value(1));
		siguiente("HOY").andExpect(jsonPath("$.pregunta.id").value(p.get("fallada")[0]));

		// Repasada y acertada: sube a la caja 2 y deja de estar en falladas
		corregir("fallada", true, "REPASO").andExpect(jsonPath("$.repaso.caja").value(2));
		assertThat(jdbc.sql("SELECT COUNT(*) FROM respuesta_usuario WHERE usuario_id = ? AND origen_id = 3")
				.param(usuario.usuarioId()).query(Long.class).single()).isEqualTo(1);
		resumen().andExpect(jsonPath("$.pendientesHoy").value(0)).andExpect(jsonPath("$.falladas").value(0))
				.andExpect(jsonPath("$.cajas[1]").value(2));
	}

	@Test
	void solo_cuentan_las_preguntas_visibles_y_del_alcance() throws Exception {
		corregir("fallada", false, null);
		corregir("otra", false, null);
		resumen().andExpect(jsonPath("$.falladas").value(2));
		// Retirada por moderación: deja de salir en el repaso
		jdbc.sql("UPDATE pregunta SET estado_id = 5 WHERE id = ?").param(p.get("otra")[0]).update();
		resumen().andExpect(jsonPath("$.falladas").value(1));
		// Filtro por oposición y preguntas ya vistas
		enviar(post("/api/v1/repaso/siguiente"), "{\"modo\":\"FALLADAS\",\"oposicionId\":" + opo + ",\"excluirIds\":["
				+ p.get("fallada")[0] + "]}").andExpect(status().isNotFound());
		enviar(post("/api/v1/repaso/siguiente"), "{\"modo\":\"FALLADAS\",\"oposicionId\":" + opo + "}")
				.andExpect(jsonPath("$.pregunta.id").value(p.get("fallada")[0]));
	}

	@Test
	void validaciones_y_sesion() throws Exception {
		mvc.perform(get("/api/v1/repaso/hoy")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/v1/repaso/hoy").param("zona", "Marte/Olympus").header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("zona-desconocida"));
		enviar(post("/api/v1/repaso/siguiente"), "{\"modo\":\"MANANA\"}").andExpect(status().isUnprocessableEntity());
		corregir("otra", true, "EXAMEN").andExpect(status().isUnprocessableEntity());
		// Sin sesión se corrige, pero no hay repaso
		mvc.perform(post("/api/v1/preguntas/{id}/corregir", p.get("otra")[0]).contentType(MediaType.APPLICATION_JSON)
				.content("{\"versionId\":" + p.get("otra")[1] + ",\"opcionId\":" + p.get("otra")[2] + "}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.repaso").doesNotExist());
	}

	@Test
	void las_que_mas_le_cuestan() throws Exception {
		// Tiempo medio: (2 + 2 + 20) / 3 = 8 s; cuesta lo que llega a 1,5 veces, 12 s: solo «otra»
		conTiempo("fallada", 2000);
		conTiempo("acertada", 2000);
		conTiempo("otra", 20000);
		resumen().andExpect(jsonPath("$.lentas").value(1)).andExpect(jsonPath("$.tiempoMedioMs").value(8000));
		siguiente("LENTAS").andExpect(status().isOk()).andExpect(jsonPath("$.pregunta.id").value(p.get("otra")[0]));
		enviar(post("/api/v1/repaso/siguiente"), "{\"modo\":\"LENTAS\",\"oposicionId\":" + opo + ",\"excluirIds\":["
				+ p.get("otra")[0] + "]}").andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("sin-preguntas"));
	}

	private void conTiempo(String n, int ms) throws Exception {
		long[] x = p.get(n);
		enviar(post("/api/v1/preguntas/{id}/corregir", x[0]),
				"{\"versionId\":%d,\"opcionId\":%d,\"tiempoMs\":%d}".formatted(x[1], x[2], ms)).andExpect(status().isOk());
	}

	private ResultActions corregir(String n, boolean acierto, String origen) throws Exception {
		long[] x = p.get(n);
		return enviar(post("/api/v1/preguntas/{id}/corregir", x[0]), "{\"versionId\":%d,\"opcionId\":%d%s}"
				.formatted(x[1], acierto ? x[2] : x[3], origen == null ? "" : ",\"origen\":\"" + origen + "\""));
	}

	private ResultActions resumen() throws Exception {
		return mvc.perform(get("/api/v1/repaso/hoy").param("zona", "Europe/Madrid").header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(status().isOk());
	}

	private ResultActions siguiente(String modo) throws Exception {
		return enviar(post("/api/v1/repaso/siguiente"), "{\"modo\":\"" + modo + "\",\"oposicionId\":" + opo + "}");
	}

	private long versionActual(long preguntaId) {
		return jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(preguntaId).query(Long.class).single();
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, usuario.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, s.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
