package es.oposiciones.examen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
 * Realización de exámenes (plan §7.2): simulacro con tiempo y supuesto a elegir, modo
 * estudio con comprobación, corrección idempotente, respuestas a las estadísticas y modo
 * anónimo sin guardar nada.
 */
class IntentoTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion admin;
	private Sesion usuario;
	private long examen;
	private long supuestoI;
	private long supuestoII;
	/** Por pregunta (orden 1 a 4): id, opción correcta y una incorrecta. */
	private final long[][] p = new long[4][];

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-intentos", CodigoRol.ADMINISTRADOR);
		String sufijo = String.valueOf(System.nanoTime());
		usuario = iniciarSesion("opositor-intentos-" + sufijo, CodigoRol.OPOSITOR);
		long opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Intentos " + sufijo + "\",\"nivel\":\"C1\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
		long convocatoria = id(crear(admin, "/api/v1/admin/convocatorias",
				"{\"oposicionId\":" + opo + ",\"titulo\":\"Convocatoria " + sufijo + "\"}"));
		for (int i = 0; i < 4; i++) {
			String r = crear(admin, "/api/v1/preguntas", """
					{"enunciado":"Pregunta %d del examen %s","origen":"OFICIAL","temaIds":[%d],"publicar":true,
					 "soloEnExamen":%s,"explicacion":"Según la plantilla",
					 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true},{"texto":"Tercera"}]}"""
					.formatted(i + 1, sufijo, tema, i >= 2));
			p[i] = new long[] { id(r), ((Number) JsonPath.read(r, "$.opciones[1].id")).longValue(),
					((Number) JsonPath.read(r, "$.opciones[0].id")).longValue() };
		}
		String e = crear(admin, "/api/v1/admin/examenes-oficiales", """
				{"convocatoriaId":%d,"titulo":"Ejercicio","duracionMinutos":100,"puntosAcierto":1,"puntosFallo":0.5,
				 "puntosBlanco":0,"supuestosAResolver":1,"publicado":true,
				 "secciones":[{"titulo":"Primera parte"},
				              {"titulo":"Supuesto I","enunciado":"Caso I","obligatorio":false},
				              {"titulo":"Supuesto II","enunciado":"Caso II","obligatorio":false}]}""".formatted(convocatoria));
		examen = ((Number) JsonPath.read(e, "$.resumen.id")).longValue();
		supuestoI = ((Number) JsonPath.read(e, "$.secciones[1].id")).longValue();
		supuestoII = ((Number) JsonPath.read(e, "$.secciones[2].id")).longValue();
		enviar(admin, put("/api/v1/admin/examenes-oficiales/{id}/preguntas", examen), """
				{"preguntas":[{"preguntaId":%d,"seccion":1,"numeroOriginal":"1"},{"preguntaId":%d,"seccion":1,"numeroOriginal":"2"},
				 {"preguntaId":%d,"seccion":2,"numeroOriginal":"1"},{"preguntaId":%d,"seccion":3,"numeroOriginal":"1"}]}"""
				.formatted(p[0][0], p[1][0], p[2][0], p[3][0])).andExpect(status().isOk());
	}

	@Test
	void cada_seccion_puntua_con_su_propia_puntuacion() throws Exception {
		String leido = mvc.perform(get("/api/v1/admin/examenes-oficiales/{id}", examen)
				.header(HttpHeaders.AUTHORIZATION, admin.bearer())).andReturn().getResponse().getContentAsString();
		long convocatoria = ((Number) JsonPath.read(leido, "$.resumen.convocatoriaId")).longValue();
		long version = ((Number) JsonPath.read(leido, "$.version")).longValue();
		// Las preguntas del supuesto valen 3 y cada fallo descuenta 0,75; la primera parte, lo del examen
		enviar(admin, put("/api/v1/admin/examenes-oficiales/{id}", examen), """
				{"convocatoriaId":%d,"titulo":"Ejercicio","duracionMinutos":100,"puntosAcierto":1,"puntosFallo":0.5,
				 "puntosBlanco":0,"supuestosAResolver":1,"publicado":true,"version":%d,
				 "secciones":[{"titulo":"Primera parte"},
				              {"titulo":"Supuesto I","enunciado":"Caso I","obligatorio":false,"puntosAcierto":3,"puntosFallo":0.75},
				              {"titulo":"Supuesto II","enunciado":"Caso II","obligatorio":false,"puntosAcierto":3,"puntosFallo":0.75}]}"""
				.formatted(convocatoria, version))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.secciones[0].puntosAcierto").value(nullValue()))
				.andExpect(jsonPath("$.secciones[1].puntosAcierto").value(3));

		long intento = id(enviar(usuario, post("/api/v1/intentos"), "{\"examenOficialId\":" + examen + ",\"modo\":\"SIMULACRO\"}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
		guardar(usuario, intento, "{\"respuestas\":[{\"orden\":1,\"opcionId\":%d},{\"orden\":2,\"opcionId\":%d},{\"orden\":3,\"opcionId\":%d}]}"
				.formatted(p[0][1], p[1][2], p[2][1])).andExpect(status().isOk());
		// Primera parte: 1 − 0,5 = 0,5; supuesto I: 3. Máximo: 2 de la primera parte y 3 del supuesto
		corregir(intento, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resultado.nota").value(3.5))
				.andExpect(jsonPath("$.resultado.notaMaxima").value(5))
				.andExpect(jsonPath("$.resultado.secciones[0].nota").value(0.5))
				.andExpect(jsonPath("$.resultado.secciones[1].nota").value(3));
	}

	@Test
	void simulacro_con_supuesto_corregido_de_forma_idempotente() throws Exception {
		String r = enviar(usuario, post("/api/v1/intentos"), "{\"examenOficialId\":" + examen + ",\"modo\":\"SIMULACRO\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.estado").value("EN_CURSO"))
				.andExpect(jsonPath("$.preguntas", hasSize(4)))
				// Orden del cuestionario y ninguna solución antes de corregir
				.andExpect(jsonPath("$.preguntas[0].opciones[1].id").value(p[0][1]))
				.andExpect(jsonPath("$.preguntas[*].solucion").value(everyItem(nullValue())))
				.andExpect(jsonPath("$.segundosRestantes").value(greaterThan(5900)))
				.andReturn().getResponse().getContentAsString();
		assertThat(r).doesNotContain("correcta");
		long intento = id(r);

		guardar(usuario, intento, "{\"respuestas\":[{\"orden\":1,\"opcionId\":%d},{\"orden\":2,\"opcionId\":%d},{\"orden\":3,\"opcionId\":%d}]}"
				.formatted(p[0][1], p[1][2], p[2][1]))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.respondidas").value(3));
		guardar(usuario, intento, "{\"respuestas\":[{\"orden\":1,\"opcionId\":" + p[1][1] + "}]}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("opcion-de-otra-version"));
		guardar(usuario, intento, "{\"supuestosElegidos\":[" + supuestoI + "," + supuestoII + "]}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("demasiados-supuestos"));
		enviar(usuario, post("/api/v1/intentos/{id}/preguntas/1/comprobar", intento), "{}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("solo-modo-estudio"));

		// Nadie más ve el intento
		Sesion otro = iniciarSesion("otro-intentos-" + System.nanoTime(), CodigoRol.OPOSITOR);
		mvc.perform(get("/api/v1/intentos/{id}", intento).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNotFound());

		// Sin supuesto elegido se evalúa el más respondido (el I): 2 aciertos y 1 fallo
		corregir(intento, "clave-1")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("FINALIZADO"))
				.andExpect(jsonPath("$.resultado.aciertos").value(2))
				.andExpect(jsonPath("$.resultado.fallos").value(1))
				.andExpect(jsonPath("$.resultado.blancos").value(0))
				.andExpect(jsonPath("$.resultado.nota").value(1.5))
				.andExpect(jsonPath("$.resultado.notaMaxima").value(3))
				.andExpect(jsonPath("$.resultado.secciones[2].evaluada").value(false))
				.andExpect(jsonPath("$.supuestosElegidos[0]").value(supuestoI))
				.andExpect(jsonPath("$.preguntas[1].solucion.opcionCorrectaId").value(p[1][1]))
				.andExpect(jsonPath("$.preguntas[1].solucion.acierto").value(false))
				.andExpect(jsonPath("$.preguntas[3].solucion.acierto").value(nullValue()));
		// La misma clave devuelve lo mismo; otra clave es un conflicto
		corregir(intento, "clave-1").andExpect(status().isOk()).andExpect(jsonPath("$.resultado.nota").value(1.5));
		corregir(intento, "clave-2").andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("intento-ya-corregido"));
		guardar(usuario, intento, "{\"respuestas\":[]}").andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("intento-cerrado"));

		// Las respuestas evaluadas van a las estadísticas con origen EXAMEN
		assertThat(contar("SELECT COUNT(*) FROM respuesta_usuario WHERE intento_id = ? AND origen_id = 2", intento))
				.isEqualTo(3);
		mvc.perform(get("/api/v1/intentos").param("estado", "FINALIZADO").header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[*].id", hasItem((int) intento)))
				.andExpect(jsonPath("$.contenido[0].nota").value(1.5));
	}

	@Test
	void modo_estudio_comprueba_y_bloquea_cada_pregunta() throws Exception {
		long intento = id(enviar(usuario, post("/api/v1/intentos"), "{\"examenOficialId\":" + examen + "}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.modo").value("ESTUDIO"))
				.andExpect(jsonPath("$.segundosRestantes").value(nullValue()))
				.andReturn().getResponse().getContentAsString());

		enviar(usuario, post("/api/v1/intentos/{id}/preguntas/1/comprobar", intento), "{\"opcionId\":" + p[0][1] + "}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.comprobada").value(true))
				.andExpect(jsonPath("$.solucion.acierto").value(true))
				.andExpect(jsonPath("$.solucion.explicacion").value("Según la plantilla"));
		assertThat(contar("SELECT COUNT(*) FROM respuesta_usuario WHERE intento_id = ?", intento)).isEqualTo(1);
		guardar(usuario, intento, "{\"respuestas\":[{\"orden\":1,\"opcionId\":" + p[0][2] + "}]}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("pregunta-comprobada"));
		// Al reanudar, la comprobada trae su solución y las demás no
		mvc.perform(get("/api/v1/intentos/{id}", intento).header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(jsonPath("$.preguntas[0].solucion.opcionCorrectaId").value(p[0][1]))
				.andExpect(jsonPath("$.preguntas[1].solucion").value(nullValue()));

		// Elige el supuesto II aunque responda algo del I: cuenta el elegido
		guardar(usuario, intento, "{\"supuestosElegidos\":[%d],\"respuestas\":[{\"orden\":3,\"opcionId\":%d},{\"orden\":4,\"opcionId\":%d}]}"
				.formatted(supuestoII, p[2][1], p[3][2])).andExpect(status().isOk());
		corregir(intento, null)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resultado.aciertos").value(1))
				.andExpect(jsonPath("$.resultado.fallos").value(1))
				.andExpect(jsonPath("$.resultado.blancos").value(1))
				.andExpect(jsonPath("$.resultado.nota").value(0.5))
				.andExpect(jsonPath("$.supuestosElegidos[0]").value(supuestoII));
		// La comprobada no se duplica y la que quedó en blanco no cuenta
		assertThat(contar("SELECT COUNT(*) FROM respuesta_usuario WHERE intento_id = ?", intento)).isEqualTo(2);
		corregir(intento, null).andExpect(status().isConflict());
	}

	@Test
	void fuera_de_tiempo_y_abandono() throws Exception {
		long intento = id(enviar(usuario, post("/api/v1/intentos"), "{\"examenOficialId\":" + examen + ",\"modo\":\"SIMULACRO\"}")
				.andReturn().getResponse().getContentAsString());
		guardar(usuario, intento, "{\"respuestas\":[{\"orden\":1,\"opcionId\":" + p[0][1] + "}]}").andExpect(status().isOk());
		jdbc.sql("UPDATE intento_examen SET fecha_limite = UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE WHERE id = ?")
				.param(intento).update();
		guardar(usuario, intento, "{\"respuestas\":[{\"orden\":2,\"opcionId\":" + p[1][1] + "}]}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("tiempo-agotado"));
		// Lo enviado fuera de tiempo no cuenta; lo guardado antes sí
		enviar(usuario, post("/api/v1/intentos/{id}/corregir", intento),
				"{\"respuestas\":[{\"orden\":2,\"opcionId\":" + p[1][1] + "}]}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resultado.aciertos").value(1))
				.andExpect(jsonPath("$.resultado.blancos").value(2));

		long otro = id(enviar(usuario, post("/api/v1/intentos"), "{\"examenOficialId\":" + examen + "}")
				.andReturn().getResponse().getContentAsString());
		enviar(usuario, post("/api/v1/intentos/{id}/abandonar", otro), "").andExpect(status().isNoContent());
		enviar(usuario, post("/api/v1/intentos/{id}/abandonar", otro), "").andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("intento-cerrado"));
		corregir(otro, null).andExpect(status().isUnprocessableEntity());

		// Sin sesión no se puede empezar un intento guardado
		mvc.perform(post("/api/v1/intentos").contentType(MediaType.APPLICATION_JSON)
				.content("{\"examenOficialId\":" + examen + "}")).andExpect(status().isUnauthorized());
	}

	@Test
	void anonimo_hace_el_examen_sin_que_se_guarde_nada() throws Exception {
		String examenJson = mvc.perform(get("/api/v1/examenes/oficiales/{id}/preguntas", examen))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.examen.supuestosAResolver").value(1))
				.andExpect(jsonPath("$.preguntas", hasSize(4)))
				.andExpect(jsonPath("$.preguntas[*].solucion").value(everyItem(nullValue())))
				.andReturn().getResponse().getContentAsString();
		assertThat(examenJson).doesNotContain("correcta");
		List<Integer> versiones = JsonPath.read(examenJson, "$.preguntas[*].versionId");
		long antes = contar("SELECT COUNT(*) FROM respuesta_usuario WHERE pregunta_version_id = ?", versiones.get(0));

		mvc.perform(post("/api/v1/examenes/oficiales/{id}/corregir", examen).contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"supuestosElegidos":[%d],"respuestas":[{"orden":1,"versionId":%d,"opcionId":%d},
						 {"orden":2,"versionId":%d,"opcionId":%d},{"orden":4,"versionId":%d,"opcionId":%d}]}"""
						.formatted(supuestoII, versiones.get(0), p[0][1], versiones.get(1), p[1][1], versiones.get(3), p[3][1])))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.resultado.aciertos").value(3))
				.andExpect(jsonPath("$.resultado.nota").value(3))
				.andExpect(jsonPath("$.supuestosElegidos[0]").value(supuestoII))
				.andExpect(jsonPath("$.preguntas[0].solucion.opcionCorrectaId").value(p[0][1]))
				.andExpect(jsonPath("$.preguntas[2].solucion.acierto").value(nullValue()));
		assertThat(contar("SELECT COUNT(*) FROM respuesta_usuario WHERE pregunta_version_id = ?", versiones.get(0)))
				.isEqualTo(antes);

		// La versión tiene que ser de esa pregunta y el número de pregunta, del examen
		mvc.perform(post("/api/v1/examenes/oficiales/{id}/corregir", examen).contentType(MediaType.APPLICATION_JSON)
				.content("{\"respuestas\":[{\"orden\":1,\"versionId\":" + versiones.get(1) + "}]}"))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("version-de-otra-pregunta"));
		mvc.perform(post("/api/v1/examenes/oficiales/{id}/corregir", examen).contentType(MediaType.APPLICATION_JSON)
				.content("{\"respuestas\":[{\"orden\":99,\"versionId\":" + versiones.get(1) + "}]}"))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("pregunta-inexistente"));
	}

	private ResultActions guardar(Sesion s, long intento, String json) throws Exception {
		return enviar(s, put("/api/v1/intentos/{id}/respuestas", intento), json);
	}

	private ResultActions corregir(long intento, String clave) throws Exception {
		MockHttpServletRequestBuilder b = post("/api/v1/intentos/{id}/corregir", intento)
				.header(HttpHeaders.AUTHORIZATION, usuario.bearer());
		if (clave != null) {
			b = b.header("Idempotency-Key", clave);
		}
		return mvc.perform(b);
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

	private long contar(String sql, Object... parametros) {
		return jdbc.sql(sql).params(parametros).query(Long.class).single();
	}
}
