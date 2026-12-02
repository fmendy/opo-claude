package es.oposiciones.estudio;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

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
 * Horas de estudio: sesiones del temporizador o a mano, resumen por día con el tiempo respondiendo preguntas,
 * minutos por tema en el plan, aislamiento entre usuarios y exportación.
 */
class SesionesEstudioTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Test
	void sesiones_resumen_y_plan() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("horas-admin", CodigoRol.ADMINISTRADOR);
		Sesion yo = iniciarSesion("horas-" + s, CodigoRol.OPOSITOR);
		Sesion otro = iniciarSesion("horas-otro-" + s, CodigoRol.OPOSITOR);
		long opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Horas " + s + "\",\"nivel\":\"C1\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema horas\",\"orden\":1}"));
		long conv = id(crear(admin, "/api/v1/admin/convocatorias", "{\"oposicionId\":" + opo + ",\"titulo\":\"Conv " + s + "\"}"));
		enviar(admin, put("/api/v1/admin/convocatorias/{id}/temas", conv), "{\"temas\":[{\"temaId\":" + tema + ",\"numero\":1}]}")
				.andExpect(status().isOk());
		String r = crear(admin, "/api/v1/preguntas", """
				{"enunciado":"Pregunta de horas %s","temaIds":[%d],"publicar":true,"explicacion":"Porque sí",
				 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"}]}""".formatted(s, tema));
		long pregunta = id(r);
		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();

		// Una sesión del temporizador de 25 min con tema y otra a mano de 60 min hace dos días
		long sesion = id(enviar(yo, post("/api/v1/sesiones-estudio"),
				"{\"minutos\":25,\"origen\":\"TEMPORIZADOR\",\"temaId\":%d,\"nota\":\"Esquema del tema\"}".formatted(tema))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.temaTitulo").value("Tema horas"))
				.andExpect(jsonPath("$.minutos").value(25)).andReturn().getResponse().getContentAsString());
		Instant haceDosDias = Instant.now().minus(2, ChronoUnit.DAYS);
		enviar(yo, post("/api/v1/sesiones-estudio"), "{\"minutos\":60,\"inicio\":\"%s\"}".formatted(haceDosDias))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.origen").value("MANUAL"));
		// 3 minutos respondiendo (dos respuestas; una de 10 min cuenta 5)
		enviar(yo, post("/api/v1/preguntas/{id}/corregir", pregunta), "{\"versionId\":%d,\"tiempoMs\":60000}".formatted(version))
				.andExpect(status().isOk());
		enviar(yo, post("/api/v1/preguntas/{id}/corregir", pregunta), "{\"versionId\":%d,\"tiempoMs\":600000}".formatted(version))
				.andExpect(status().isOk());

		resumen(yo, "?dias=7").andExpect(status().isOk())
				.andExpect(jsonPath("$.dias", hasSize(7)))
				.andExpect(jsonPath("$.dias[6].minutosEstudio").value(25))
				.andExpect(jsonPath("$.dias[6].minutosRespondiendo").value(6))
				.andExpect(jsonPath("$.minutosHoy").value(31))
				.andExpect(jsonPath("$.minutosSemana").value(91))
				.andExpect(jsonPath("$.mediaDiaria").value(13))
				.andExpect(jsonPath("$.sesiones", hasSize(2)));
		resumen(yo, "?dias=0").andExpect(status().isBadRequest());

		// En el plan, el tema lleva sus minutos de estudio
		LocalDate examen = LocalDate.now(ZoneId.of("Europe/Madrid")).plusWeeks(4);
		enviar(yo, post("/api/v1/planes-estudio"), "{\"convocatoriaId\":%d,\"fechaExamen\":\"%s\"}".formatted(conv, examen))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.semanas[0].temas[0].minutosEstudio").value(25));

		// Validaciones, aislamiento y exportación
		enviar(yo, post("/api/v1/sesiones-estudio"), "{\"minutos\":10,\"inicio\":\"%s\"}".formatted(Instant.now().plusSeconds(3600)))
				.andExpect(jsonPath("$.codigo").value("sesion-futura"));
		enviar(yo, post("/api/v1/sesiones-estudio"), "{\"minutos\":10,\"temaId\":999999999}")
				.andExpect(jsonPath("$.codigo").value("tema-inexistente"));
		enviar(yo, post("/api/v1/sesiones-estudio"), "{\"minutos\":1000}").andExpect(status().isBadRequest());
		enviar(yo, post("/api/v1/sesiones-estudio"), "{\"minutos\":10,\"nota\":\"<b>x</b>\"}").andExpect(status().is4xxClientError());
		mvc.perform(delete("/api/v1/sesiones-estudio/{id}", sesion).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNotFound());
		resumen(otro, "").andExpect(jsonPath("$.sesiones", hasSize(0)));
		mvc.perform(get("/api/v1/cuenta/exportacion").param("formato", "JSON").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.sesiones_estudio", hasSize(2)));
		mvc.perform(delete("/api/v1/sesiones-estudio/{id}", sesion).header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isNoContent());
		resumen(yo, "?dias=7&zona=Europe/Madrid").andExpect(jsonPath("$.sesiones", hasSize(1)));
		mvc.perform(get("/api/v1/sesiones-estudio/resumen")).andExpect(status().isUnauthorized());
	}

	private ResultActions resumen(Sesion s, String consulta) throws Exception {
		return mvc.perform(get("/api/v1/sesiones-estudio/resumen" + consulta).header(HttpHeaders.AUTHORIZATION, s.bearer()));
	}

	private ResultActions enviar(Sesion s, MockHttpServletRequestBuilder b, String json) throws Exception {
		return mvc.perform(b.header(HttpHeaders.AUTHORIZATION, s.bearer()).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return enviar(s, post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
