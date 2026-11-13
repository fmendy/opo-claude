package es.oposiciones.examen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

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
 * Plantillas de examen y exámenes aleatorios (plan §7.2): fijas y por reglas, privadas y
 * públicas, sorteo sin repetir ni preguntas solo de examen, y modo anónimo.
 */
class PlantillaTest extends PruebaIntegracion {

	private Sesion admin;
	private Sesion usuario;
	private String sufijo;
	private long opo;
	private long temaA;
	private long temaB;
	private long categoria;
	/** Preguntas públicas del tema A (5), del tema B (3), una solo de examen en A y un borrador propio del usuario. */
	private final List<Long> deA = new ArrayList<>();
	private final List<Long> deB = new ArrayList<>();
	private long soloExamen;
	private long privada;
	/** Opción correcta de deA.get(0) y deA.get(1). */
	private long correcta0;
	private long incorrecta1;

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-plantillas", CodigoRol.ADMINISTRADOR);
		sufijo = String.valueOf(System.nanoTime());
		usuario = iniciarSesion("opositor-plantillas-" + sufijo, CodigoRol.OPOSITOR);
		opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Plantillas " + sufijo + "\",\"nivel\":\"C1\"}"));
		temaA = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"A\"}"));
		temaB = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"B\"}"));
		categoria = id(crear(admin, "/api/v1/admin/categorias", "{\"nombre\":\"Plantillas " + sufijo + "\"}"));
		for (int i = 0; i < 5; i++) {
			String r = crear(admin, "/api/v1/preguntas", pregunta("A" + i, temaA, false, true));
			deA.add(id(r));
			if (i == 0) {
				correcta0 = ((Number) JsonPath.read(r, "$.opciones[1].id")).longValue();
			}
			if (i == 1) {
				incorrecta1 = ((Number) JsonPath.read(r, "$.opciones[0].id")).longValue();
			}
		}
		for (int i = 0; i < 3; i++) {
			deB.add(id(crear(admin, "/api/v1/preguntas", pregunta("B" + i, temaB, false, true))));
		}
		soloExamen = id(crear(admin, "/api/v1/preguntas", pregunta("Tabla", temaA, true, true)));
		privada = id(crear(usuario, "/api/v1/preguntas", pregunta("Borrador", temaA, false, false)));
	}

	@Test
	void plantilla_fija_privada_y_luego_publica() throws Exception {
		// Una plantilla pública no puede llevar preguntas que no sean públicas (un borrador propio)
		enviar(usuario, post("/api/v1/plantillas"), fija("PUBLICA", deA.get(0), privada, null))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("pregunta-no-disponible"))
				// El mensaje identifica la pregunta por su enunciado (es del propio usuario)
				.andExpect(jsonPath("$.detail", containsString("«Pregunta Borrador de plantillas")));
		enviar(usuario, post("/api/v1/plantillas"), fija("PRIVADA", deA.get(0), soloExamen, null))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("pregunta-no-disponible"));
		String creada = enviar(usuario, post("/api/v1/plantillas"), fija("PRIVADA", deA.get(0), deA.get(1), privada))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.resumen.numPreguntas").value(3))
				.andExpect(jsonPath("$.resumen.propia").value(true))
				.andExpect(jsonPath("$.preguntas[2].preguntaId").value(privada))
				.andExpect(jsonPath("$.preguntas[2].disponible").value(true))
				.andReturn().getResponse().getContentAsString();
		long plantilla = ((Number) JsonPath.read(creada, "$.resumen.id")).longValue();
		long version = ((Number) JsonPath.read(creada, "$.version")).longValue();

		// Privada: ni otros usuarios ni anónimos la ven
		Sesion otro = iniciarSesion("otro-plantillas-" + sufijo, CodigoRol.OPOSITOR);
		mvc.perform(get("/api/v1/plantillas/{id}", plantilla).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/plantillas/{id}/preguntas", plantilla)).andExpect(status().isNotFound());

		// El autor la hace: preguntas en el orden de la plantilla
		String hecho = enviar(usuario, post("/api/v1/intentos"), "{\"plantillaId\":" + plantilla + "}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.plantillaId").value(plantilla))
				.andExpect(jsonPath("$.preguntas", hasSize(3)))
				.andExpect(jsonPath("$.preguntas[0].preguntaId").value(deA.get(0)))
				.andExpect(jsonPath("$.preguntas[2].preguntaId").value(privada))
				.andReturn().getResponse().getContentAsString();
		// Sale en «Mis exámenes» aunque no sea de un examen oficial
		mvc.perform(get("/api/v1/intentos").header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(jsonPath("$.contenido[*].id", hasItem(((Number) JsonPath.read(hecho, "$.id")).intValue())));
		enviar(usuario, post("/api/v1/intentos"), "{\"plantillaId\":" + plantilla + ",\"examenOficialId\":1}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("examen-o-plantilla"));

		// Reordenar con la versión leída y hacerla pública
		enviar(usuario, put("/api/v1/plantillas/{id}", plantilla), fija("PUBLICA", deA.get(1), deA.get(0), null)
				.replace("}", ",\"version\":" + (version + 7) + "}"))
				.andExpect(status().isConflict());
		enviar(usuario, put("/api/v1/plantillas/{id}", plantilla), fija("PUBLICA", deA.get(1), deA.get(0), null)
				.replace("}", ",\"version\":" + version + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.preguntas[0].preguntaId").value(deA.get(1)))
				.andExpect(jsonPath("$.resumen.numPreguntas").value(2));
		mvc.perform(get("/api/v1/plantillas").param("texto", "fija " + sufijo))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].id", hasItem((int) plantilla)));
		mvc.perform(get("/api/v1/plantillas/mias").header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(jsonPath("$.contenido[*].id", hasItem((int) plantilla)));
		mvc.perform(get("/api/v1/plantillas/mias")).andExpect(status().isUnauthorized());

		// Sin sesión: se hace y se corrige sin guardar nada
		String examen = mvc.perform(get("/api/v1/plantillas/{id}/preguntas", plantilla))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.preguntas", hasSize(2)))
				.andReturn().getResponse().getContentAsString();
		assertThat(examen).doesNotContain("correcta");
		List<Integer> versiones = JsonPath.read(examen, "$.preguntas[*].versionId");
		mvc.perform(post("/api/v1/plantillas/{id}/corregir", plantilla).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"respuestas":[{"orden":1,"preguntaId":%d,"versionId":%d,"opcionId":%d},
						 {"orden":2,"preguntaId":%d,"versionId":%d,"opcionId":%d}]}"""
						.formatted(deA.get(1), versiones.get(0), incorrecta1, deA.get(0), versiones.get(1), correcta0)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resultado.aciertos").value(1))
				.andExpect(jsonPath("$.resultado.fallos").value(1))
				.andExpect(jsonPath("$.resultado.nota").value(0.75))
				.andExpect(jsonPath("$.preguntas[1].solucion.opcionCorrectaId").value(correcta0));
		// Una pregunta que no es de la plantilla no se corrige
		mvc.perform(post("/api/v1/plantillas/{id}/corregir", plantilla).contentType(MediaType.APPLICATION_JSON)
				.content("{\"respuestas\":[{\"orden\":1,\"preguntaId\":%d,\"versionId\":%d}]}"
						.formatted(deB.get(0), versiones.get(0))))
				.andExpect(status().isUnprocessableEntity());

		// Solo el autor la borra
		mvc.perform(delete("/api/v1/plantillas/{id}", plantilla).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(delete("/api/v1/plantillas/{id}", plantilla).header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/plantillas/{id}", plantilla)).andExpect(status().isNotFound());
	}

	@Test
	void examen_aleatorio_por_reglas() throws Exception {
		String r = enviar(usuario, post("/api/v1/examenes/aleatorio"), """
				{"reglas":[{"temaId":%d,"numPreguntas":5},{"temaId":%d,"numPreguntas":2}],"modo":"SIMULACRO",
				 "duracionMinutos":10,"puntosFallo":0.25}""".formatted(temaA, temaB))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.titulo").value("Examen aleatorio"))
				.andExpect(jsonPath("$.plantillaId").value(nullValue()))
				.andExpect(jsonPath("$.puntosFallo").value(0.25))
				.andExpect(jsonPath("$.segundosRestantes").value(greaterThan(590)))
				.andExpect(jsonPath("$.preguntas", hasSize(7)))
				.andReturn().getResponse().getContentAsString();
		List<Integer> ids = JsonPath.read(r, "$.preguntas[*].preguntaId");
		assertThat(new HashSet<>(ids)).hasSize(7);
		// Las 5 primeras son las 5 sueltas del tema A (nunca la de la tabla); las otras 2, del B
		assertThat(ids.subList(0, 5).stream().map(Integer::longValue)).containsExactlyInAnyOrderElementsOf(deA);
		assertThat(deB).containsAll(ids.subList(5, 7).stream().map(Integer::longValue).toList());
		long intento = id(r);

		enviar(usuario, post("/api/v1/examenes/aleatorio"), "{\"reglas\":[{\"temaId\":" + temaB + ",\"numPreguntas\":4}]}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("preguntas-insuficientes"));
		enviar(usuario, post("/api/v1/examenes/aleatorio"),
				"{\"reglas\":[{\"temaId\":%d,\"oposicionId\":%d,\"numPreguntas\":1}]}".formatted(temaA, opo))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("regla-un-ambito"));
		enviar(usuario, post("/api/v1/examenes/aleatorio"), "{\"reglas\":[{\"temaId\":999999999,\"numPreguntas\":1}]}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("ambito-inexistente"));
		enviar(usuario, post("/api/v1/examenes/aleatorio"), "{\"reglas\":[{\"categoriaId\":" + categoria + ",\"numPreguntas\":1}]}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("preguntas-insuficientes"));

		// Guardar las reglas como plantilla aleatoria y repetirla
		String conPlantilla = enviar(usuario, post("/api/v1/examenes/aleatorio"), """
				{"titulo":"Repaso %s","reglas":[{"oposicionId":%d,"numPreguntas":3}],"guardarComoPlantilla":true}"""
				.formatted(sufijo, opo))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.plantillaId").value(notNullValue()))
				.andExpect(jsonPath("$.preguntas", hasSize(3)))
				.andReturn().getResponse().getContentAsString();
		long plantilla = ((Number) JsonPath.read(conPlantilla, "$.plantillaId")).longValue();
		mvc.perform(get("/api/v1/plantillas/{id}", plantilla).header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resumen.aleatoria").value(true))
				.andExpect(jsonPath("$.resumen.visibilidad").value("PRIVADA"))
				.andExpect(jsonPath("$.reglas[0].ambito").value("Plantillas " + sufijo))
				// 8 sueltas: ni la de la tabla ni el borrador
				.andExpect(jsonPath("$.reglas[0].disponibles").value(8));
		enviar(usuario, post("/api/v1/intentos"), "{\"plantillaId\":" + plantilla + "}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.preguntas", hasSize(3)));

		// El primer examen, guardado como plantilla fija con sus 7 preguntas
		enviar(usuario, post("/api/v1/intentos/{id}/plantilla", intento), "{\"titulo\":\"Fallos " + sufijo + "\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.resumen.aleatoria").value(false))
				.andExpect(jsonPath("$.preguntas", hasSize(7)));
	}

	private String fija(String visibilidad, long a, long b, Long c) {
		return """
				{"titulo":"Fija %s","visibilidad":"%s","preguntaIds":[%d,%d%s],"puntosFallo":0.25}"""
				.formatted(sufijo, visibilidad, a, b, c == null ? "" : "," + c);
	}

	private String pregunta(String texto, long tema, boolean soloEnExamen, boolean publicar) {
		return """
				{"enunciado":"Pregunta %s de plantillas %s","temaIds":[%d],"publicar":%s,"soloEnExamen":%s,
				 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true},{"texto":"Tercera"}]}"""
				.formatted(texto, sufijo, tema, publicar, soloEnExamen);
	}

	private ResultActions enviar(Sesion s, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, s.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return enviar(s, post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
