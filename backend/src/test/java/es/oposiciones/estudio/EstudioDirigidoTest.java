package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.List;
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
 * Estudio dirigido: practicar por norma y artículo, examen con mis falladas, dudosas o temas flojos, y
 * cuaderno de errores con el motivo de cada fallo.
 */
class EstudioDirigidoTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion yo;
	private long opo;
	private long norma;
	/** Por pregunta: id, versión, opción correcta y opción incorrecta. */
	private final long[][] p = new long[6][];

	@BeforeEach
	void preparar() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("dirigido-admin", CodigoRol.ADMINISTRADOR);
		yo = iniciarSesion("dirigido-" + s, CodigoRol.OPOSITOR);
		opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Dirigido " + s + "\",\"nivel\":\"C1\"}"));
		long temaA = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema A\"}"));
		long temaB = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema B\"}"));
		norma = id(crear(admin, "/api/v1/admin/normas", "{\"titulo\":\"Ley de pruebas " + s + "\"}"));
		String[] articulos = { "art. 3", "art. 12", "art. 12.2", "art. 40", null, null };
		for (int i = 0; i < 6; i++) {
			String fundamento = articulos[i] == null ? ""
					: ",\"fundamentos\":[{\"normaId\":%d,\"articulo\":\"%s\"}]".formatted(norma, articulos[i]);
			String r = crear(admin, "/api/v1/preguntas", """
					{"enunciado":"Pregunta %d dirigida %s","temaIds":[%d],"publicar":true,"explicacion":"Porque sí",
					 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"}]%s}"""
					.formatted(i, s, i < 3 ? temaA : temaB, fundamento));
			long id = id(r);
			p[i] = new long[] { id,
					jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(id).query(Long.class).single(),
					((Number) JsonPath.read(r, "$.opciones[0].id")).longValue(),
					((Number) JsonPath.read(r, "$.opciones[1].id")).longValue() };
		}
	}

	@Test
	void practicar_por_norma_y_articulo() throws Exception {
		mvc.perform(get("/api/v1/preguntas/normas")).andExpect(status().isOk());
		String normas = mvc.perform(get("/api/v1/preguntas/normas").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andReturn().getResponse().getContentAsString();
		List<Integer> preguntas = JsonPath.read(normas, "$[?(@.normaId == " + norma + ")].preguntas");
		assertThat(preguntas).containsExactly(4);
		mvc.perform(get("/api/v1/preguntas/normas/{id}/articulos", norma))
				.andExpect(jsonPath("$", hasSize(3)))
				.andExpect(jsonPath("$[0].articulo").value(3)).andExpect(jsonPath("$[0].preguntas").value(1))
				.andExpect(jsonPath("$[1].articulo").value(12)).andExpect(jsonPath("$[1].preguntas").value(2))
				.andExpect(jsonPath("$[2].articulo").value(40));

		String filtro = "{\"normaId\":%d,\"articuloDesde\":10,\"articuloHasta\":20}".formatted(norma);
		Set<Long> salen = new HashSet<>();
		for (int i = 0; i < 15; i++) {
			salen.add(((Number) JsonPath.read(enviar(post("/api/v1/preguntas/aleatoria"), filtro).andExpect(status().isOk())
					.andReturn().getResponse().getContentAsString(), "$.id")).longValue());
		}
		assertThat(salen).containsExactlyInAnyOrder(p[1][0], p[2][0]);
		enviar(post("/api/v1/preguntas/cobertura"), "{\"normaId\":" + norma + "}").andExpect(jsonPath("$.total").value(4));
	}

	@Test
	void examen_con_mis_falladas_dudosas_y_temas_flojos() throws Exception {
		String falladas = regla("FALLADAS", 10);
		aleatorio(falladas).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("preguntas-insuficientes"));

		corregir(p[0], false, false);
		corregir(p[1], false, false);
		corregir(p[2], true, true);
		for (int i = 0; i < 5; i++) {
			corregir(p[3 + i % 3], false, false);
		}
		// Falladas: 0, 1, 3, 4 y 5 (de cada una, su última respuesta fue un fallo)
		aleatorio(falladas).andExpect(status().is2xxSuccessful()).andExpect(jsonPath("$.preguntas", hasSize(5)));
		aleatorio(regla("DUDOSAS", 10)).andExpect(jsonPath("$.preguntas", hasSize(1)))
				.andExpect(jsonPath("$.preguntas[0].preguntaId").value((int) p[2][0]));
		// Temas flojos: solo el tema B tiene 5 respuestas (todas falladas)
		String flojas = aleatorio(regla("FLOJAS", 10)).andExpect(jsonPath("$.preguntas", hasSize(3)))
				.andReturn().getResponse().getContentAsString();
		List<Number> ids = JsonPath.read(flojas, "$.preguntas[*].preguntaId");
		assertThat(ids.stream().map(Number::longValue)).containsExactlyInAnyOrder(p[3][0], p[4][0], p[5][0]);

		enviar(post("/api/v1/examenes/aleatorio"), "{\"titulo\":\"Mis fallos\",\"guardarComoPlantilla\":true,\"reglas\":["
				+ falladas + "]}").andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("regla-personal"));
		aleatorio("{\"personal\":\"FALLADAS\",\"temaId\":1,\"numPreguntas\":2}").andExpect(jsonPath("$.codigo").value("regla-un-ambito"));
		aleatorio("{\"personal\":\"OTRAS\",\"numPreguntas\":2}").andExpect(jsonPath("$.codigo").value("valor-catalogo-desconocido"));
	}

	@Test
	void cuaderno_de_errores() throws Exception {
		corregir(p[0], false, false);
		corregir(p[0], false, false);
		corregir(p[1], false, false);
		corregir(p[2], true, false);

		enviar(put("/api/v1/preguntas/{id}/motivo-fallo", p[0][0]), "{\"motivo\":\"NO_LO_SABIA\"}").andExpect(status().isNoContent());
		enviar(put("/api/v1/preguntas/{id}/motivo-fallo", p[2][0]), "{\"motivo\":\"DESPISTE\"}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("sin-fallo"));
		cuaderno("").andExpect(jsonPath("$.porMotivo.NO_LO_SABIA").value(1)).andExpect(jsonPath("$.porMotivo.DESPISTE").value(0))
				.andExpect(jsonPath("$.sinClasificar").value(1)).andExpect(jsonPath("$.preguntas", hasSize(2)));
		cuaderno("?motivo=NO_LO_SABIA&oposicionId=" + opo).andExpect(jsonPath("$.preguntas", hasSize(1)))
				.andExpect(jsonPath("$.preguntas[0].preguntaId").value((int) p[0][0]))
				.andExpect(jsonPath("$.preguntas[0].fallos").value(2))
				.andExpect(jsonPath("$.preguntas[0].ultimaAcertada").value(false));
		cuaderno("?motivo=SIN").andExpect(jsonPath("$.preguntas[0].preguntaId").value((int) p[1][0]));
		cuaderno("?motivo=RARO").andExpect(status().isUnprocessableContent());

		mvc.perform(get("/api/v1/cuenta/exportacion").param("formato", "JSON").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.cuaderno_errores[0].motivo").value("NO_LO_SABIA"));
		mvc.perform(delete("/api/v1/preguntas/{id}/motivo-fallo", p[0][0]).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isNoContent());
		cuaderno("").andExpect(jsonPath("$.sinClasificar").value(2));
		mvc.perform(get("/api/v1/cuaderno-errores")).andExpect(status().isUnauthorized());
	}

	// --- Ayudas ---

	private String regla(String personal, int n) {
		return "{\"personal\":\"%s\",\"oposicionId\":%d,\"numPreguntas\":%d}".formatted(personal, opo, n);
	}

	private ResultActions aleatorio(String regla) throws Exception {
		return enviar(post("/api/v1/examenes/aleatorio"), "{\"titulo\":\"Mis fallos\",\"reglas\":[" + regla + "]}");
	}

	private ResultActions cuaderno(String consulta) throws Exception {
		return mvc.perform(get("/api/v1/cuaderno-errores" + consulta).header(HttpHeaders.AUTHORIZATION, yo.bearer()));
	}

	private void corregir(long[] x, boolean bien, boolean dudosa) throws Exception {
		enviar(post("/api/v1/preguntas/{id}/corregir", x[0]),
				"{\"versionId\":%d,\"opcionId\":%d,\"dudosa\":%s}".formatted(x[1], bien ? x[2] : x[3], dudosa))
				.andExpect(status().isOk());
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
