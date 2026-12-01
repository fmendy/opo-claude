package es.oposiciones.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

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
import es.oposiciones.telegram.ClienteTelegramFalso.Enviado;
import es.oposiciones.telegram.TiposTelegram.Boton;

/**
 * Pregunta del día (a la hora local que elige el usuario, una vez al día) y resumen semanal por
 * Telegram; las preferencias se guardan con su hora y su zona.
 */
class PreguntaDiariaYResumenTest extends PruebaIntegracion {

	private static final AtomicLong CHATS = new AtomicLong(System.nanoTime() % 1_000_000_000L + 3_000_000_000L);
	private static final ZoneId MEXICO = ZoneId.of("America/Mexico_City");

	@Autowired
	private ClienteTelegramFalso telegram;

	@Autowired
	private ServicioAvisosProgramados avisos;

	@Autowired
	private JdbcClient jdbc;

	private Sesion yo;
	private long chat;
	private String tema;
	private long pregunta;
	private long correcta;
	private long incorrecta;

	@BeforeEach
	void preparar() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("diaria-admin", CodigoRol.ADMINISTRADOR);
		yo = iniciarSesion("diaria-" + s, CodigoRol.OPOSITOR);
		chat = CHATS.incrementAndGet();
		jdbc.sql("UPDATE usuario SET telegram_chat_id = ? WHERE id = ?").params(chat, yo.usuarioId()).update();
		long opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Diaria " + s + "\",\"nivel\":\"C1\"}"));
		tema = "Tema diario " + s;
		long t = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"" + tema + "\"}"));
		String r = crear(admin, "/api/v1/preguntas", """
				{"enunciado":"Pregunta diaria %s","temaIds":[%d],"publicar":true,"explicacion":"Porque sí",
				 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"}]}""".formatted(s, t));
		pregunta = id(r);
		correcta = ((Number) JsonPath.read(r, "$.opciones[0].id")).longValue();
		incorrecta = ((Number) JsonPath.read(r, "$.opciones[1].id")).longValue();
		enviar(yo, put("/api/v1/mis-oposiciones"), "{\"oposicionIds\":[" + opo + "]}").andExpect(status().isOk());
		String cuenta = mvc.perform(get("/api/v1/cuenta").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andReturn().getResponse().getContentAsString();
		enviar(yo, post("/api/v1/cuenta/consentimiento"),
				"{\"version\":\"" + JsonPath.read(cuenta, "$.versionPolitica") + "\"}").andExpect(status().is2xxSuccessful());
	}

	@Test
	void preferencias_con_hora_y_zona() throws Exception {
		mvc.perform(get("/api/v1/preferencias-avisos").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.preguntaDiaria").value(false)).andExpect(jsonPath("$.horaPregunta").value("09:00"))
				.andExpect(jsonPath("$.zona").value("Europe/Madrid"));
		enviar(yo, put("/api/v1/preferencias-avisos"), """
				{"plazos":false,"planSemanal":true,"preguntaDiaria":true,"horaPregunta":"10:30","zona":"America/Mexico_City",
				 "resumenSemanal":true}""")
				.andExpect(status().isOk()).andExpect(jsonPath("$.horaPregunta").value("10:30"))
				.andExpect(jsonPath("$.zona").value("America/Mexico_City")).andExpect(jsonPath("$.resumenSemanal").value(true));
		// Lo que no se envía se conserva
		enviar(yo, put("/api/v1/preferencias-avisos"), "{\"plazos\":true,\"planSemanal\":false}")
				.andExpect(jsonPath("$.preguntaDiaria").value(true)).andExpect(jsonPath("$.horaPregunta").value("10:30"));
		enviar(yo, put("/api/v1/preferencias-avisos"), "{\"plazos\":true,\"planSemanal\":false,\"zona\":\"Marte/Olimpo\"}")
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("zona-invalida"));
		enviar(yo, put("/api/v1/preferencias-avisos"), "{\"plazos\":true,\"planSemanal\":false,\"horaPregunta\":\"25:00\"}")
				.andExpect(status().isBadRequest());
	}

	@Test
	void la_pregunta_del_dia_sale_a_su_hora_local_una_vez_al_dia() throws Exception {
		enviar(yo, put("/api/v1/preferencias-avisos"), """
				{"plazos":false,"planSemanal":false,"preguntaDiaria":true,"horaPregunta":"10:30","zona":"America/Mexico_City"}""")
				.andExpect(status().isOk());
		LocalDate dia = LocalDate.now(MEXICO).plusDays(1);
		avisos.avisarPreguntasDiarias(dia.atTime(LocalTime.of(10, 0)).atZone(MEXICO).toInstant());
		assertThat(telegram.a(chat)).isEmpty();

		avisos.avisarPreguntasDiarias(dia.atTime(LocalTime.of(10, 45)).atZone(MEXICO).toInstant());
		List<Enviado> enviados = telegram.a(chat);
		assertThat(enviados).hasSize(1);
		assertThat(enviados.getFirst().texto()).contains("Tu pregunta del día", "Pregunta diaria");
		assertThat(enviados.getFirst().botones().getFirst()).extracting(Boton::texto).containsExactly("A", "B");

		avisos.avisarPreguntasDiarias(dia.atTime(LocalTime.of(18, 0)).atZone(MEXICO).toInstant());
		assertThat(telegram.a(chat)).hasSize(1);
		avisos.avisarPreguntasDiarias(dia.plusDays(1).atTime(LocalTime.of(11, 0)).atZone(MEXICO).toInstant());
		assertThat(telegram.a(chat)).hasSize(2);

		// Sin la política aceptada no se envía (ni se avisa)
		jdbc.sql("DELETE FROM consentimiento WHERE usuario_id = ?").param(yo.usuarioId()).update();
		avisos.avisarPreguntasDiarias(dia.plusDays(2).atTime(LocalTime.of(11, 0)).atZone(MEXICO).toInstant());
		assertThat(telegram.a(chat)).hasSize(2);
	}

	@Test
	void resumen_de_la_semana() throws Exception {
		enviar(yo, put("/api/v1/preferencias-avisos"), "{\"plazos\":false,\"planSemanal\":false,\"resumenSemanal\":true}")
				.andExpect(status().isOk());
		LocalDate hoy = LocalDate.now(ZoneId.of("Europe/Madrid"));
		avisos.avisarResumenes(hoy);
		assertThat(telegram.a(chat).getLast().texto()).contains("no has respondido ninguna pregunta");

		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
		// 3 aciertos y 2 fallos; dudó en uno acertado y en uno fallado
		long[][] respuestas = { { correcta, 1 }, { incorrecta, 1 }, { correcta, 0 }, { correcta, 0 }, { incorrecta, 0 } };
		for (long[] r : respuestas) {
			enviar(yo, post("/api/v1/preguntas/{id}/corregir", pregunta),
					"{\"versionId\":%d,\"opcionId\":%d,\"dudosa\":%s}".formatted(version, r[0], r[1] == 1)).andExpect(status().isOk());
		}
		avisos.avisarResumenes(hoy.plusDays(1));
		Enviado resumen = telegram.a(chat).getLast();
		assertThat(resumen.texto()).contains("Tu semana", "5 respuestas, 60 % de acierto", "1 día de 7",
				"Tema más flojo: <b>" + tema + "</b> (60 % en 5 respuestas)", "Cuando dudaste acertaste el 50 % (2 respuestas)");
		assertThat(resumen.botones().getFirst()).extracting(Boton::datos).containsExactly("p:n:REPASO", "p:n:PRACTICA");
		int antes = telegram.a(chat).size();
		avisos.avisarResumenes(hoy.plusDays(1));
		assertThat(telegram.a(chat)).hasSize(antes);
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
