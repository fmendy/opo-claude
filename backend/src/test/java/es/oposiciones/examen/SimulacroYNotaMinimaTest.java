package es.oposiciones.examen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Simulacro «como el oficial» (misma estructura por temas que un ejercicio, con preguntas del banco)
 * y comparación del resultado con la nota mínima publicada del ejercicio y de cada parte.
 */
class SimulacroYNotaMinimaTest extends PruebaIntegracion {

	private Sesion admin;
	private String s;
	private long temaA;
	private long temaB;
	private long examen;
	private final List<Long> delExamen = new ArrayList<>();
	private final Set<Long> bancoA = new HashSet<>();
	private final Set<Long> bancoB = new HashSet<>();

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-simulacro", CodigoRol.ADMINISTRADOR);
		s = Long.toString(System.nanoTime(), 36);
		long opo = id(enviar(admin, post("/api/v1/admin/oposiciones"), "{\"titulo\":\"Simulacros " + s + "\",\"nivel\":\"C1\"}"));
		temaA = id(enviar(admin, post("/api/v1/admin/temas"), "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema A\"}"));
		temaB = id(enviar(admin, post("/api/v1/admin/temas"), "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema B\"}"));
		long convocatoria = id(enviar(admin, post("/api/v1/admin/convocatorias"),
				"{\"oposicionId\":" + opo + ",\"titulo\":\"Convocatoria " + s + "\"}"));
		for (int i = 0; i < 4; i++) {
			bancoA.add(pregunta("Banco A " + i, temaA, false));
		}
		for (int i = 0; i < 3; i++) {
			bancoB.add(pregunta("Banco B " + i, temaB, false));
		}
		// Ejercicio: dos preguntas del tema A y una del B en la parte obligatoria y un supuesto optativo
		delExamen.add(pregunta("Examen A1", temaA, false));
		delExamen.add(pregunta("Examen B1", temaB, false));
		delExamen.add(pregunta("Examen A2", temaA, false));
		long supuesto = pregunta("Examen supuesto", temaA, true);
		String creado = enviar(admin, post("/api/v1/admin/examenes-oficiales"), """
				{"convocatoriaId":%d,"titulo":"Ejercicio %s","tipo":"TEST","duracionMinutos":40,"puntosAcierto":1,
				 "puntosFallo":0.5,"puntosBlanco":0,"notaMinima":2,"supuestosAResolver":1,"publicado":true,
				 "secciones":[{"titulo":"Primera parte","notaMinima":1.5},
				              {"titulo":"Supuesto","enunciado":"Caso práctico","obligatorio":false}]}"""
				.formatted(convocatoria, s)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.notaMinima").value(2))
				.andExpect(jsonPath("$.secciones[0].notaMinima").value(1.5))
				.andReturn().getResponse().getContentAsString();
		examen = ((Number) JsonPath.read(creado, "$.resumen.id")).longValue();
		long version = ((Number) JsonPath.read(creado, "$.version")).longValue();
		enviar(admin, put("/api/v1/admin/examenes-oficiales/{id}/preguntas", examen), """
				{"version":%d,"preguntas":[{"preguntaId":%d,"seccion":1},{"preguntaId":%d,"seccion":1},
				 {"preguntaId":%d,"seccion":1},{"preguntaId":%d,"seccion":2}]}"""
				.formatted(version, delExamen.get(0), delExamen.get(1), delExamen.get(2), supuesto))
				.andExpect(status().isOk());
	}

	@Test
	void el_simulacro_reproduce_la_estructura_por_temas_con_otras_preguntas() throws Exception {
		Sesion opositor = iniciarSesion("simulacro-" + s, CodigoRol.OPOSITOR);
		String intento = enviar(opositor, post("/api/v1/examenes/oficiales/{id}/simulacro", examen), "{\"modo\":\"SIMULACRO\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.modo").value("SIMULACRO"))
				.andExpect(jsonPath("$.examenOficialId").value(nullValue()))
				.andExpect(jsonPath("$.preguntas", hasSize(3)))
				// 3 de las 4 preguntas evaluables (el supuesto no se genera): 40 · 3/4 = 30 minutos
				.andExpect(jsonPath("$.duracionMinutos").value(30))
				.andExpect(jsonPath("$.puntosFallo").value(0.5))
				.andReturn().getResponse().getContentAsString();
		List<Number> ids = JsonPath.read(intento, "$.preguntas[*].preguntaId");
		// Mismo orden de temas que el ejercicio (A, B, A) y ninguna del propio ejercicio
		assertThat(bancoA).contains(ids.get(0).longValue(), ids.get(2).longValue());
		assertThat(bancoB).contains(ids.get(1).longValue());
		assertThat(ids.stream().map(Number::longValue)).doesNotContainAnyElementsOf(delExamen);

		// Sin sesión no se puede generar
		mvc.perform(post("/api/v1/examenes/oficiales/{id}/simulacro", examen)).andExpect(status().isUnauthorized());
	}

	@Test
	void el_resultado_dice_si_se_supera_la_nota_minima() throws Exception {
		String para = mvc.perform(get("/api/v1/examenes/oficiales/{id}/preguntas", examen)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		List<Number> versiones = JsonPath.read(para, "$.preguntas[*].versionId");
		long[] correctas = new long[3];
		for (int i = 0; i < 3; i++) {
			correctas[i] = correcta(delExamen.get(i));
		}
		// Tres aciertos en la primera parte: 3 ≥ 1,5 (parte) y 3 ≥ 2 (ejercicio)
		corregir(versiones, correctas[0], correctas[1], correctas[2])
				.andExpect(jsonPath("$.resultado.notaMinima").value(2))
				.andExpect(jsonPath("$.resultado.superado").value(true))
				.andExpect(jsonPath("$.resultado.secciones[0].notaMinima").value(1.5))
				.andExpect(jsonPath("$.resultado.secciones[0].superada").value(true))
				.andExpect(jsonPath("$.resultado.secciones[1].superada").value(nullValue()));
		// Un acierto: 1 < 1,5 en la parte, así que no se supera
		corregir(versiones, correctas[0], null, null)
				.andExpect(jsonPath("$.resultado.superado").value(false))
				.andExpect(jsonPath("$.resultado.secciones[0].superada").value(false));
	}

	private ResultActions corregir(List<Number> versiones, Long r1, Long r2, Long r3) throws Exception {
		return mvc.perform(post("/api/v1/examenes/oficiales/{id}/corregir", examen).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"respuestas":[{"orden":1,"versionId":%d,"opcionId":%s},{"orden":2,"versionId":%d,"opcionId":%s},
						 {"orden":3,"versionId":%d,"opcionId":%s}]}""".formatted(versiones.get(0), r1, versiones.get(1), r2,
						versiones.get(2), r3)))
				.andExpect(status().isOk());
	}

	private long correcta(long pregunta) throws Exception {
		String json = mvc.perform(get("/api/v1/preguntas/{id}", pregunta).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andReturn().getResponse().getContentAsString();
		List<Number> ids = JsonPath.read(json, "$.opciones[?(@.correcta == true)].id");
		return ids.get(0).longValue();
	}

	private long pregunta(String enunciado, long tema, boolean soloEnExamen) throws Exception {
		return id(enviar(admin, post("/api/v1/preguntas"), """
				{"enunciado":"%s %s","origen":"OFICIAL","temaIds":[%d],"publicar":true,"soloEnExamen":%s,
				 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true},{"texto":"Tercera"}]}"""
				.formatted(enunciado, s, tema, soloEnExamen)));
	}

	private ResultActions enviar(Sesion quien, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, quien.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private static long id(ResultActions r) throws Exception {
		return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
	}
}
