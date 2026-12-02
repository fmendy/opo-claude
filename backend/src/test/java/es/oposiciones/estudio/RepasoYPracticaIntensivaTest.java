package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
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
 * Para quien estudia muchas horas: tope diario del repaso, «solo fallos» (los aciertos seguros fuera del
 * repaso no lo llenan), práctica de solo preguntas nuevas y cuántas ha visto con unos filtros.
 */
class RepasoYPracticaIntensivaTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion yo;
	private long opo;
	/** Por pregunta: id, versión, opción correcta y opción incorrecta. */
	private final long[][] p = new long[3][];

	@BeforeEach
	void preparar() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("intensiva-admin", CodigoRol.ADMINISTRADOR);
		yo = iniciarSesion("intensiva-" + s, CodigoRol.OPOSITOR);
		opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Intensiva " + s + "\",\"nivel\":\"C1\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
		for (int i = 0; i < 3; i++) {
			String r = crear(admin, "/api/v1/preguntas", """
					{"enunciado":"Pregunta %d intensiva %s","temaIds":[%d],"publicar":true,"explicacion":"Porque sí",
					 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"}]}""".formatted(i, s, tema));
			long id = id(r);
			p[i] = new long[] { id,
					jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(id).query(Long.class).single(),
					((Number) JsonPath.read(r, "$.opciones[0].id")).longValue(),
					((Number) JsonPath.read(r, "$.opciones[1].id")).longValue() };
		}
	}

	@Test
	void solo_fallos_no_mete_los_aciertos_seguros_en_el_repaso() throws Exception {
		mvc.perform(get("/api/v1/repaso/preferencias").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.limiteDiario").doesNotExist()).andExpect(jsonPath("$.soloFallos").value(false));
		enviar(put("/api/v1/repaso/preferencias"), "{\"soloFallos\":true}").andExpect(status().isOk())
				.andExpect(jsonPath("$.soloFallos").value(true));
		enviar(put("/api/v1/repaso/preferencias"), "{\"limiteDiario\":0,\"soloFallos\":true}").andExpect(status().isBadRequest());

		corregir(p[0], true, false, null).andExpect(jsonPath("$.repaso").doesNotExist());
		corregir(p[1], true, true, null).andExpect(jsonPath("$.repaso.caja").value(1));
		corregir(p[2], false, false, null).andExpect(jsonPath("$.repaso.caja").value(1));
		assertThat(enRepaso()).isEqualTo(2);
		// Si ya estaba en el repaso, un acierto la mueve como siempre
		corregir(p[2], true, false, null).andExpect(jsonPath("$.repaso.caja").value(2));
	}

	@Test
	void tope_diario_del_repaso() throws Exception {
		for (long[] x : p) {
			corregir(x, false, false, null);
		}
		vencer();
		enviar(put("/api/v1/repaso/preferencias"), "{\"limiteDiario\":2,\"soloFallos\":false}").andExpect(status().isOk());
		mvc.perform(get("/api/v1/repaso/hoy").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.pendientesHoy").value(3)).andExpect(jsonPath("$.limiteDiario").value(2))
				.andExpect(jsonPath("$.hechasHoy").value(0)).andExpect(jsonPath("$.diasParaPonerseAlDia").value(2));
		for (int i = 0; i < 2; i++) {
			long pregunta = siguiente(false).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()
					.transform(j -> ((Number) JsonPath.read(j, "$.pregunta.id")).longValue());
			long[] x = java.util.Arrays.stream(p).filter(q -> q[0] == pregunta).findFirst().orElseThrow();
			corregir(x, false, false, "REPASO");
			vencer();
		}
		siguiente(false).andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("limite-diario"));
		siguiente(true).andExpect(status().isOk());
		mvc.perform(get("/api/v1/repaso/hoy").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.hechasHoy").value(2));
		mvc.perform(get("/api/v1/cuenta/exportacion").param("formato", "JSON").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.preferencias_repaso[0].limite_diario").value(2));
	}

	@Test
	void solo_preguntas_nuevas_y_cobertura() throws Exception {
		String filtro = "{\"oposicionId\":" + opo + "}";
		enviar(post("/api/v1/preguntas/cobertura"), filtro).andExpect(jsonPath("$.total").value(3))
				.andExpect(jsonPath("$.vistas").value(0));
		corregir(p[0], true, false, null);
		corregir(p[0], false, false, null);
		enviar(post("/api/v1/preguntas/cobertura"), filtro).andExpect(jsonPath("$.vistas").value(1));

		String nuevas = "{\"oposicionId\":" + opo + ",\"soloNuevas\":true}";
		Set<Long> salen = new HashSet<>();
		for (int i = 0; i < 20; i++) {
			salen.add(((Number) JsonPath.read(enviar(post("/api/v1/preguntas/aleatoria"), nuevas).andExpect(status().isOk())
					.andReturn().getResponse().getContentAsString(), "$.id")).longValue());
		}
		assertThat(salen).doesNotContain(p[0][0]).isNotEmpty();
		corregir(p[1], true, false, null);
		corregir(p[2], true, false, null);
		enviar(post("/api/v1/preguntas/aleatoria"), nuevas).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("sin-preguntas"));

		mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON).content(nuevas))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("solo-con-sesion"));
		mvc.perform(post("/api/v1/preguntas/cobertura").contentType(MediaType.APPLICATION_JSON).content(filtro))
				.andExpect(status().isUnauthorized());
	}

	// --- Ayudas ---

	private ResultActions corregir(long[] x, boolean bien, boolean dudosa, String origen) throws Exception {
		return enviar(post("/api/v1/preguntas/{id}/corregir", x[0]), "{\"versionId\":%d,\"opcionId\":%d,\"dudosa\":%s%s}"
				.formatted(x[1], bien ? x[2] : x[3], dudosa, origen == null ? "" : ",\"origen\":\"" + origen + "\""))
				.andExpect(status().isOk());
	}

	private ResultActions siguiente(boolean ignorarLimite) throws Exception {
		return enviar(post("/api/v1/repaso/siguiente"),
				"{\"modo\":\"HOY\",\"oposicionId\":%d,\"ignorarLimite\":%s}".formatted(opo, ignorarLimite));
	}

	private void vencer() {
		jdbc.sql("UPDATE repaso_pregunta SET proxima_revision = ? WHERE usuario_id = ?")
				.params(LocalDateTime.now(ZoneOffset.UTC).minusDays(1), yo.usuarioId()).update();
	}

	private long enRepaso() {
		return jdbc.sql("SELECT COUNT(*) FROM repaso_pregunta WHERE usuario_id = ?").param(yo.usuarioId())
				.query(Long.class).single();
	}

	private ResultActions enviar(MockHttpServletRequestBuilder b, String json) throws Exception {
		return mvc.perform(b.header(HttpHeaders.AUTHORIZATION, yo.bearer()).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, s.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
