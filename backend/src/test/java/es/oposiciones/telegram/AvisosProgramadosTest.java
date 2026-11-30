package es.oposiciones.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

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

/**
 * Plazo de solicitud con fechas y avisos programados por Telegram: solo a quien los activa, tiene
 * Telegram vinculado y prepara la oposición, y sin repetirse.
 */
class AvisosProgramadosTest extends PruebaIntegracion {

	@Autowired
	private ServicioAvisosProgramados avisos;

	@Autowired
	private ClienteTelegramFalso telegram;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void avisa_de_los_plazos_y_del_plan_solo_a_quien_lo_quiere() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		long chatQuiere = Math.abs(System.nanoTime() % 1_000_000_000L) + 1_000_000_000L;
		long chatNoQuiere = chatQuiere + 1;
		Sesion admin = iniciarSesion("avisos-prog-admin", CodigoRol.ADMINISTRADOR);
		Sesion quiere = iniciarSesion("avisos-prog-si-" + s, CodigoRol.OPOSITOR);
		Sesion noQuiere = iniciarSesion("avisos-prog-no-" + s, CodigoRol.OPOSITOR);
		jdbc.sql("UPDATE usuario SET telegram_chat_id = ? WHERE id = ?").params(chatQuiere, quiere.usuarioId()).update();
		jdbc.sql("UPDATE usuario SET telegram_chat_id = ? WHERE id = ?").params(chatNoQuiere, noQuiere.usuarioId()).update();

		LocalDate hoy = LocalDate.now(ZoneId.of("Europe/Madrid"));
		long opo = id(enviar(admin, post("/api/v1/admin/oposiciones"), "{\"titulo\":\"Avisos " + s + "\",\"nivel\":\"C1\"}"));
		long tema = id(enviar(admin, post("/api/v1/admin/temas"), "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema único\"}"));
		// Plazo: se abre hoy y cierra dentro de tres días
		String conv = enviar(admin, post("/api/v1/admin/convocatorias"), """
				{"oposicionId":%d,"titulo":"Convocatoria %s","inicioSolicitud":"%s","finSolicitud":"%s"}"""
				.formatted(opo, s, hoy, hoy.plusDays(3))).andExpect(status().isCreated())
				.andExpect(jsonPath("$.finSolicitud").value(hoy.plusDays(3).toString()))
				.andReturn().getResponse().getContentAsString();
		long convocatoria = ((Number) JsonPath.read(conv, "$.id")).longValue();
		enviar(admin, put("/api/v1/admin/convocatorias/{id}/temas", convocatoria),
				"{\"temas\":[{\"temaId\":" + tema + ",\"numero\":1}]}").andExpect(status().isOk());
		enviar(admin, post("/api/v1/admin/convocatorias"), """
				{"oposicionId":%d,"titulo":"Al revés %s","inicioSolicitud":"%s","finSolicitud":"%s"}"""
				.formatted(opo, s, hoy, hoy.minusDays(1)))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("plazo-incoherente"));
		mvc.perform(get("/api/v1/oposiciones/{id}/convocatorias", opo))
				.andExpect(jsonPath("$[0].inicioSolicitud").value(hoy.toString()));

		// Los dos preparan la oposición; solo uno activa los avisos
		for (Sesion u : List.of(quiere, noQuiere)) {
			enviar(u, put("/api/v1/mis-oposiciones"), "{\"oposicionIds\":[" + opo + "]}").andExpect(status().isOk());
		}
		mvc.perform(get("/api/v1/preferencias-avisos").header(HttpHeaders.AUTHORIZATION, quiere.bearer()))
				.andExpect(jsonPath("$.plazos").value(false)).andExpect(jsonPath("$.telegram").value(true));
		enviar(quiere, put("/api/v1/preferencias-avisos"), "{\"plazos\":true,\"planSemanal\":true}")
				.andExpect(status().isOk()).andExpect(jsonPath("$.planSemanal").value(true));

		avisos.avisarPlazos(hoy);
		assertThat(textos(chatQuiere)).anySatisfy(t -> assertThat(t).contains("Hoy se abre el plazo"));
		assertThat(textos(chatNoQuiere)).isEmpty();
		// Ese mismo día no se repite; dentro de tres días, el último día
		int antes = textos(chatQuiere).size();
		avisos.avisarPlazos(hoy);
		assertThat(textos(chatQuiere)).hasSize(antes);
		avisos.avisarPlazos(hoy.plusDays(3));
		assertThat(textos(chatQuiere).getLast()).contains("último día");

		// Plan semanal
		enviar(quiere, post("/api/v1/planes-estudio"),
				"{\"convocatoriaId\":%d,\"fechaExamen\":\"%s\",\"semanasRepaso\":0}".formatted(convocatoria, hoy.plusWeeks(3)))
				.andExpect(status().isCreated());
		avisos.avisarPlanes(hoy);
		assertThat(textos(chatQuiere).getLast()).contains("Temas de esta semana").contains("Tema 1. Tema único");
		int conPlan = textos(chatQuiere).size();
		avisos.avisarPlanes(hoy);
		assertThat(textos(chatQuiere)).hasSize(conPlan);

		// Se exportan con los datos del usuario
		mvc.perform(get("/api/v1/cuenta/exportacion").header(HttpHeaders.AUTHORIZATION, quiere.bearer()))
				.andExpect(jsonPath("$.avisos[0].plazos").value(true));
	}

	private List<String> textos(long chat) {
		return telegram.enviados.stream().filter(e -> e.chatId() == chat).map(Enviado::texto).toList();
	}

	private ResultActions enviar(Sesion quien, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, quien.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private static long id(ResultActions r) throws Exception {
		return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
	}
}
