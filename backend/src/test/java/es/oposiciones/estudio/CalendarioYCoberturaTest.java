package es.oposiciones.estudio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.comun.web.Calendario;
import es.oposiciones.comun.web.Calendario.Evento;

/**
 * Calendario (.ics) del plazo de una convocatoria y de un plan de estudio, y cobertura de cada tema
 * del plan: cuántas preguntas tiene para practicar y cuántas ha visto ya el usuario.
 */
class CalendarioYCoberturaTest extends PruebaIntegracion {

	@Test
	void el_texto_icalendar_se_escapa_y_se_pliega() {
		String largo = "Plazo de solicitud: Cuerpo de Gestión de la Administración Civil del Estado, ingreso libre; año 2027";
		String ics = new Calendario("Mi plan", Instant.parse("2026-12-01T10:00:00Z"))
				.con(new Evento("x-1", LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 20), largo, "Línea 1\nLínea 2", null,
						List.of(3, 0)))
				.texto();
		assertThat(ics).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n")
				.contains("DTSTART;VALUE=DATE:20270104\r\n", "DTEND;VALUE=DATE:20270121\r\n",
						"DESCRIPTION:Línea 1\\nLínea 2", "TRIGGER:-PT63H", "TRIGGER:PT9H", "UID:x-1@oposiciones",
						"DTSTAMP:20261201T100000Z");
		for (String linea : ics.split("\r\n")) {
			assertThat(linea.getBytes(StandardCharsets.UTF_8).length).as(linea).isLessThanOrEqualTo(75);
		}
		// Desplegado, el título vuelve a estar entero y con la coma y el punto y coma escapados
		assertThat(ics.replace("\r\n ", "")).contains("SUMMARY:" + largo.replace(",", "\\,").replace(";", "\\;"));
	}

	@Test
	void calendario_del_plazo_y_del_plan_y_cobertura_por_tema() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("calendario-admin", CodigoRol.ADMINISTRADOR);
		Sesion yo = iniciarSesion("calendario-" + s, CodigoRol.OPOSITOR);
		Sesion otro = iniciarSesion("calendario-otro-" + s, CodigoRol.OPOSITOR);
		long opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Calendario " + s + "\",\"nivel\":\"A2\"}"));
		long conTemas = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Con preguntas\",\"orden\":1}"));
		long vacio = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Sin preguntas\",\"orden\":2}"));
		LocalDate hoy = LocalDate.now(ZoneId.of("Europe/Madrid"));
		long conv = id(crear(admin, "/api/v1/admin/convocatorias", """
				{"oposicionId":%d,"titulo":"Conv %s","enlaceBoe":"https://www.boe.es/x","inicioSolicitud":"%s",
				 "finSolicitud":"%s"}""".formatted(opo, s, hoy.plusDays(10), hoy.plusDays(30))));
		long sinFechas = id(crear(admin, "/api/v1/admin/convocatorias", "{\"oposicionId\":" + opo + ",\"titulo\":\"Otra " + s + "\"}"));
		enviar(admin, put("/api/v1/admin/convocatorias/{id}/temas", conv),
				"{\"temas\":[{\"temaId\":%d,\"numero\":1},{\"temaId\":%d,\"numero\":2}]}".formatted(conTemas, vacio))
				.andExpect(status().isOk());
		long[] preguntas = new long[3];
		for (int i = 0; i < 3; i++) {
			preguntas[i] = id(crear(admin, "/api/v1/preguntas", """
					{"enunciado":"Pregunta %d de calendario %s","temaIds":[%d],"publicar":%s,"explicacion":"Porque sí",
					 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"}]}""".formatted(i, s, conTemas, i < 2)));
		}

		// Plazo público
		String ics = mvc.perform(get("/api/v1/convocatorias/{id}/calendario", conv))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("text/calendar"))
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, Matchers.containsString(".ics")))
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		String desplegado = ics.replace("\r\n ", "");
		assertThat(desplegado).contains("SUMMARY:Plazo de solicitud: Calendario " + s,
				"SUMMARY:Último día de solicitud: Calendario " + s,
				"DTSTART;VALUE=DATE:" + hoy.plusDays(30).toString().replace("-", ""), "BOE: https://www.boe.es/x",
				"/oposiciones/" + opo);
		mvc.perform(get("/api/v1/convocatorias/{id}/calendario", sinFechas))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("plazo-sin-fechas"));

		// Plan con cobertura: el primer tema tiene 2 preguntas publicadas (1 vista), el segundo ninguna
		long version = ((Number) JsonPath.read(mvc.perform(post("/api/v1/preguntas/aleatoria")
				.header(HttpHeaders.AUTHORIZATION, yo.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"temaIds\":[" + conTemas + "],\"excluirIds\":[" + preguntas[1] + "]}"))
				.andExpect(jsonPath("$.id").value((int) preguntas[0]))
				.andReturn().getResponse().getContentAsString(), "$.versionId")).longValue();
		for (int i = 0; i < 2; i++) {
			enviar(yo, post("/api/v1/preguntas/{id}/corregir", preguntas[0]), "{\"versionId\":" + version + "}")
					.andExpect(status().isOk());
		}
		String plan = enviar(yo, post("/api/v1/planes-estudio"),
				"{\"convocatoriaId\":%d,\"fechaExamen\":\"%s\",\"semanasRepaso\":1}".formatted(conv, hoy.plusWeeks(3)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.semanas[0].temas[0].preguntas").value(2))
				.andExpect(jsonPath("$.semanas[0].temas[0].vistas").value(1))
				.andExpect(jsonPath("$.semanas[0].temas[0].respondidas").value(2))
				.andReturn().getResponse().getContentAsString();
		List<Integer> sinPreguntas = JsonPath.read(plan, "$.semanas[*].temas[?(@.temaId == " + vacio + ")].preguntas");
		assertThat(sinPreguntas).containsExactly(0);
		long id = ((Number) JsonPath.read(plan, "$.resumen.id")).longValue();

		String delPlan = mvc.perform(get("/api/v1/planes-estudio/{id}/calendario", id).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("text/calendar"))
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8).replace("\r\n ", "");
		assertThat(delPlan).contains("SUMMARY:Semana 1 del plan: tema 1", "Tema 1. Con preguntas",
				"repaso y simulacros", "SUMMARY:Examen: Calendario " + s,
				"DTSTART;VALUE=DATE:" + hoy.plusWeeks(3).toString().replace("-", ""), "UID:plan-" + id + "-examen@oposiciones",
				"SUMMARY:Plazo de solicitud: Calendario " + s, "/plan/" + id);
		mvc.perform(get("/api/v1/planes-estudio/{id}/calendario", id).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/planes-estudio/{id}/calendario", id)).andExpect(status().isUnauthorized());
	}

	private ResultActions enviar(Sesion quien, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, quien.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return enviar(s, post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
