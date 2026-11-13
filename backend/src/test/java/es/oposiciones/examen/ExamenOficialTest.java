package es.oposiciones.examen;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Exámenes oficiales (plan §7.2): secciones obligatorias y optativas, preguntas en el orden
 * del cuestionario, catálogo público solo de los publicados y preguntas que solo tienen
 * sentido dentro del examen.
 */
class ExamenOficialTest extends PruebaIntegracion {

	private Sesion admin;
	private String sufijo;
	private long opo;
	private long tema;
	private long convocatoria;

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-examenes", CodigoRol.ADMINISTRADOR);
		sufijo = String.valueOf(System.nanoTime());
		opo = crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Examenes " + sufijo + "\",\"nivel\":\"C1\"}");
		tema = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}");
		convocatoria = crear("/api/v1/admin/convocatorias",
				"{\"oposicionId\":" + opo + ",\"titulo\":\"Convocatoria " + sufijo + "\"}");
	}

	@Test
	void crea_un_examen_con_supuestos_y_lo_publica() throws Exception {
		long p1 = pregunta("Primera del cuestionario " + sufijo, false);
		long p2 = pregunta("Segunda del cuestionario " + sufijo, false);
		long s1 = pregunta("Pregunta del supuesto I " + sufijo, true);
		long s2 = pregunta("Pregunta del supuesto II " + sufijo, true);

		// No se pueden pedir más supuestos optativos de los que hay
		enviar(post("/api/v1/admin/examenes-oficiales"), cuerpo(3, false, null))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("supuestos-a-resolver"));

		String creado = enviar(post("/api/v1/admin/examenes-oficiales"), cuerpo(1, false, null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.secciones", hasSize(3)))
				.andExpect(jsonPath("$.secciones[1].obligatorio").value(false))
				.andExpect(jsonPath("$.supuestosAResolver").value(1))
				.andExpect(jsonPath("$.barajarOpciones").value(false))
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(creado, "$.resumen.id")).longValue();
		long version = ((Number) JsonPath.read(creado, "$.version")).longValue();

		// Preguntas en orden, cada una en su sección y con su número original
		enviar(put("/api/v1/admin/examenes-oficiales/{id}/preguntas", id), """
				{"version":%d,"preguntas":[{"preguntaId":%d,"seccion":1,"numeroOriginal":"1"},
				 {"preguntaId":%d,"seccion":1,"numeroOriginal":"R1 (anulada la 2)"},
				 {"preguntaId":%d,"seccion":2,"numeroOriginal":"1"},{"preguntaId":%d,"seccion":3,"numeroOriginal":"1"}]}"""
				.formatted(version, p1, p2, s1, s2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(4)))
				.andExpect(jsonPath("$[1].numeroOrden").value(2))
				.andExpect(jsonPath("$[1].numeroOriginal").value("R1 (anulada la 2)"))
				.andExpect(jsonPath("$[3].seccion").value(3));
		enviar(put("/api/v1/admin/examenes-oficiales/{id}/preguntas", id),
				"{\"preguntas\":[{\"preguntaId\":" + p1 + ",\"seccion\":9}]}")
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("seccion-inexistente"));

		// Sin publicar no aparece en el catálogo público
		mvc.perform(get("/api/v1/examenes/oficiales").param("oposicionId", String.valueOf(opo)))
				.andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/api/v1/examenes/oficiales/{id}", id)).andExpect(status().isNotFound());

		// Al modificar hay que enviar la versión leída
		enviar(put("/api/v1/admin/examenes-oficiales/{id}", id), cuerpo(1, true, 99L))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("version-obsoleta"));
		String leido = mvc.perform(get("/api/v1/admin/examenes-oficiales/{id}", id)
				.header(HttpHeaders.AUTHORIZATION, admin.bearer())).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		long actual = ((Number) JsonPath.read(leido, "$.version")).longValue();
		enviar(put("/api/v1/admin/examenes-oficiales/{id}", id), cuerpo(1, true, actual))
				.andExpect(status().isOk());

		// Publicado: catálogo y detalle públicos, con secciones pero sin preguntas
		mvc.perform(get("/api/v1/examenes/oficiales").param("oposicionId", String.valueOf(opo)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].numPreguntas").value(4))
				.andExpect(jsonPath("$[0].oposicionId").value(opo));
		mvc.perform(get("/api/v1/examenes/oficiales/{id}", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.secciones[1].enunciado").value("Enunciado del supuesto I"))
				.andExpect(jsonPath("$.secciones[1].numPreguntas").value(1))
				.andExpect(jsonPath("$.puntosFallo").value(0.3333));

		// Una sección con preguntas no se puede quitar
		enviar(put("/api/v1/admin/examenes-oficiales/{id}", id), """
				{"titulo":"Ejercicio","puntosAcierto":1,"puntosFallo":0,"puntosBlanco":0,"version":%d,
				 "secciones":[{"titulo":"Primera parte"}]}""".formatted(actual + 1))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("seccion-con-preguntas"));

		// Una pregunta de un examen oficial no se puede borrar
		mvc.perform(delete("/api/v1/preguntas/{id}", p1).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("pregunta-en-examen-oficial"));

		// Borrado lógico del examen: desaparece del catálogo y la pregunta ya se puede borrar
		mvc.perform(delete("/api/v1/admin/examenes-oficiales/{id}", id).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/examenes/oficiales").param("oposicionId", String.valueOf(opo)))
				.andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(delete("/api/v1/preguntas/{id}", p1).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isNoContent());
	}

	@Test
	void las_preguntas_solo_de_examen_no_salen_en_la_practica() throws Exception {
		long otroTema = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Solo examen\"}");
		long suelta = pregunta("Pregunta suelta " + sufijo, false);
		crear("/api/v1/preguntas", opciones("Depende de la tabla " + sufijo, otroTema, true));

		for (int i = 0; i < 5; i++) {
			mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON)
					.content("{\"oposicionId\":" + opo + "}"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.id").value(suelta));
		}
		mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON)
				.content("{\"temaIds\":[" + otroTema + "]}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("sin-preguntas"));
	}

	@Test
	void solo_los_administradores_gestionan_examenes() throws Exception {
		Sesion usuario = iniciarSesion("usuario-examenes", CodigoRol.OPOSITOR);
		mvc.perform(get("/api/v1/admin/examenes-oficiales").header(HttpHeaders.AUTHORIZATION, usuario.bearer()))
				.andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/admin/examenes-oficiales").header(HttpHeaders.AUTHORIZATION, usuario.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(cuerpo(1, false, null)))
				.andExpect(status().isForbidden());
	}

	private String cuerpo(int supuestos, boolean publicado, Long version) {
		return """
				{"convocatoriaId":%d,"titulo":"Ejercicio único (modelo A)","tipo":"TEST","fecha":"2026-05-23",
				 "duracionMinutos":100,"puntosAcierto":1,"puntosFallo":0.3333,"puntosBlanco":0,"supuestosAResolver":%d,
				 "enlaceCuestionario":"https://example.org/cuestionario.pdf","publicado":%s,"version":%s,
				 "secciones":[{"titulo":"Primera parte"},
				              {"titulo":"Supuesto I","enunciado":"Enunciado del supuesto I","obligatorio":false},
				              {"titulo":"Supuesto II","enunciado":"Enunciado del supuesto II","obligatorio":false}]}"""
				.formatted(convocatoria, supuestos, publicado, version);
	}

	private long pregunta(String enunciado, boolean soloEnExamen) throws Exception {
		return crear("/api/v1/preguntas", opciones(enunciado, tema, soloEnExamen));
	}

	private static String opciones(String enunciado, long temaId, boolean soloEnExamen) {
		return """
				{"enunciado":"%s","origen":"OFICIAL","temaIds":[%d],"publicar":true,"soloEnExamen":%s,
				 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true},{"texto":"Tercera"}]}"""
				.formatted(enunciado, temaId, soloEnExamen);
	}

	private ResultActions enviar(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion,
			String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private long crear(String ruta, String json) throws Exception {
		String r = enviar(post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(r, "$.id")).longValue();
	}
}
