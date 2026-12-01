package es.oposiciones.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.pregunta.PracticaDtos.OpcionPractica;
import es.oposiciones.pregunta.PracticaDtos.PreguntaPractica;
import es.oposiciones.telegram.ClienteTelegramFalso.Editado;
import es.oposiciones.telegram.ClienteTelegramFalso.Enviado;
import es.oposiciones.telegram.TiposTelegram.Boton;

/**
 * Practicar desde el bot: solo con cuenta de la web activa y la política aceptada; las respuestas
 * cuentan como las de la web (con canal TELEGRAM) y los botones de una pregunta solo valen para su
 * chat, una vez y durante 24 horas.
 */
class PracticaBotTest extends PruebaIntegracion {

	private static final String SECRETO = "secreto-de-pruebas-123456";
	private static final AtomicLong CHATS = new AtomicLong(System.nanoTime() % 1_000_000_000L + 2_000_000_000L);
	private static final AtomicLong ACTUALIZACIONES = new AtomicLong(5_000_000);

	@Autowired
	private ClienteTelegramFalso telegram;

	@Autowired
	private JdbcClient jdbc;

	private Sesion yo;
	private long chat;
	private long opo;

	@BeforeEach
	void preparar() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("bot-admin", CodigoRol.ADMINISTRADOR);
		yo = iniciarSesion("bot-" + s, CodigoRol.OPOSITOR);
		chat = CHATS.incrementAndGet();
		jdbc.sql("UPDATE usuario SET telegram_chat_id = ? WHERE id = ?").params(chat, yo.usuarioId()).update();
		opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Bot " + s + "\",\"nivel\":\"C1\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
		for (int i = 0; i < 3; i++) {
			crear(admin, "/api/v1/preguntas", """
					{"enunciado":"Pregunta %d del bot %s: a < b & c","temaIds":[%d],"publicar":true,"explicacion":"Porque sí",
					 "opciones":[{"texto":"Correcta","correcta":true},{"texto":"Incorrecta"},{"texto":"Otra"}]}"""
					.formatted(i, s, tema));
		}
		enviar(yo, put("/api/v1/mis-oposiciones"), "{\"oposicionIds\":[" + opo + "]}").andExpect(status().isOk());
		aceptarPolitica();
	}

	private void aceptarPolitica() throws Exception {
		String cuenta = mvc.perform(get("/api/v1/cuenta").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andReturn().getResponse().getContentAsString();
		enviar(yo, post("/api/v1/cuenta/consentimiento"),
				"{\"version\":\"" + JsonPath.read(cuenta, "$.versionPolitica") + "\"}").andExpect(status().is2xxSuccessful());
	}

	@Test
	void sin_cuenta_de_la_web_no_se_practica() throws Exception {
		long desconocido = CHATS.incrementAndGet();
		mensaje(desconocido, "/repaso");
		assertThat(ultimo(desconocido).texto()).contains("necesitas una cuenta en la web", "Entrar con Telegram");
		mensaje(desconocido, "hola");
		assertThat(ultimo(desconocido).texto()).contains("/repaso", "/practicar", "/hoy");
		assertThat(telegram.comandos).extracting(c -> c.comando()).contains("repaso", "practicar", "hoy", "ayuda");
	}

	@Test
	void hace_falta_la_politica_aceptada_y_la_cuenta_activa() throws Exception {
		jdbc.sql("DELETE FROM consentimiento WHERE usuario_id = ?").param(yo.usuarioId()).update();
		mensaje(chat, "/practicar");
		assertThat(ultimo(chat).texto()).contains("aceptar la política de privacidad");
		assertThat(enviadasAlBot()).isZero();

		aceptarPolitica();
		jdbc.sql("UPDATE usuario SET estado_id = 2 WHERE id = ?").param(yo.usuarioId()).update();
		mensaje(chat, "/repaso");
		assertThat(ultimo(chat).texto()).contains("no está activa");
		jdbc.sql("UPDATE usuario SET estado_id = 1 WHERE id = ?").param(yo.usuarioId()).update();
	}

	@Test
	void practicar_dudar_responder_y_que_cuente_en_las_estadisticas() throws Exception {
		mensaje(chat, "/practicar@bot_de_pruebas");
		Enviado pregunta = ultimo(chat);
		assertThat(pregunta.texto()).contains("Práctica", "a &lt; b &amp; c", "A) ", "C) ");
		long id = idPregunta(pregunta);
		int correcta = indiceCorrecta(id);

		// Dudo (dos veces: quitar y volver a poner)
		pulsar(chat, "p:d:" + id);
		pulsar(chat, "p:d:" + id);
		pulsar(chat, "p:d:" + id);
		Editado botones = telegram.editados.getLast();
		assertThat(botones.botones().get(1).getFirst().texto()).isEqualTo("🤔 Dudo ✓");

		pulsar(chat, "p:r:" + id + ":" + correcta);
		assertThat(telegram.respuestasLlamada.getLast()).isEqualTo("✅ Correcta");
		Editado corregida = telegram.editados.getLast();
		assertThat(corregida.texto()).contains("¡Correcta!", "Dudabas", "Porque sí", "Vuelve a salir en");
		assertThat(corregida.botones().getFirst().getFirst().datos()).isEqualTo("p:s:" + id);
		assertThat(jdbc.sql("""
				SELECT COUNT(*) FROM respuesta_usuario WHERE usuario_id = ? AND canal_id = 2 AND dudosa = 1 AND acierto = 1
				   AND origen_id = 1 AND tiempo_ms IS NOT NULL""").param(yo.usuarioId()).query(Long.class).single()).isEqualTo(1);

		// Una sola vez
		pulsar(chat, "p:r:" + id + ":0");
		assertThat(telegram.respuestasLlamada.getLast()).isEqualTo("Ya la has respondido");
		pulsar(chat, "p:d:" + id);
		assertThat(telegram.respuestasLlamada.getLast()).isEqualTo("Ya la has respondido");

		// Cuenta igual que en la web
		mvc.perform(get("/api/v1/estadisticas/resumen").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(jsonPath("$.cifras.respuestas").value(1)).andExpect(jsonPath("$.cifras.aciertos").value(1));

		// Siguiente: otra pregunta de la misma oposición, que se deja en blanco
		pulsar(chat, "p:s:" + id);
		long otra = idPregunta(ultimo(chat));
		assertThat(otra).isNotEqualTo(id);
		pulsar(chat, "p:b:" + otra);
		assertThat(telegram.respuestasLlamada.getLast()).isEqualTo("En blanco");
		assertThat(telegram.editados.getLast().texto()).contains("En blanco");

		// Los botones de otro chat no valen
		long ajeno = CHATS.incrementAndGet();
		pulsar(ajeno, "p:r:" + otra + ":0");
		assertThat(telegram.respuestasLlamada.getLast()).isEqualTo("Necesitas una cuenta en la web");
	}

	@Test
	void repaso_caducidad_y_resumen_del_dia() throws Exception {
		mensaje(chat, "/repaso");
		assertThat(ultimo(chat).texto()).contains("No te queda repaso para hoy");
		pulsar(chat, ultimo(chat).botones().getFirst().getFirst().datos());
		long id = idPregunta(ultimo(chat));
		pulsar(chat, "p:r:" + id + ":" + ((indiceCorrecta(id) + 1) % 3));
		assertThat(telegram.respuestasLlamada.getLast()).isEqualTo("❌ No es correcta");

		// Fallada: vuelve mañana; se adelanta para que toque hoy
		jdbc.sql("UPDATE repaso_pregunta SET proxima_revision = ? WHERE usuario_id = ?")
				.params(LocalDateTime.now(ZoneOffset.UTC).minusDays(1), yo.usuarioId()).update();
		mensaje(chat, "/hoy");
		Enviado dia = ultimo(chat);
		assertThat(dia.texto()).contains("Tu día", "Repaso pendiente hoy: <b>1</b>", "Racha");
		assertThat(dia.botones().getFirst()).extracting(Boton::datos).containsExactly("p:n:REPASO", "p:n:PRACTICA");

		pulsar(chat, "p:n:REPASO");
		Enviado repaso = ultimo(chat);
		assertThat(repaso.texto()).contains("Repaso", "caja 1");
		long r = idPregunta(repaso);
		pulsar(chat, "p:r:" + r + ":" + indiceCorrecta(r));
		assertThat(jdbc.sql("SELECT COUNT(*) FROM respuesta_usuario WHERE usuario_id = ? AND canal_id = 2 AND origen_id = 3")
				.param(yo.usuarioId()).query(Long.class).single()).isEqualTo(1);

		// Una pregunta de hace dos días ha caducado
		mensaje(chat, "/practicar");
		long vieja = idPregunta(ultimo(chat));
		jdbc.sql("UPDATE pregunta_bot SET fecha_envio = ? WHERE id = ?")
				.params(LocalDateTime.now(ZoneOffset.UTC).minusDays(2), vieja).update();
		pulsar(chat, "p:r:" + vieja + ":0");
		assertThat(telegram.respuestasLlamada.getLast()).startsWith("Ha caducado");
		pulsar(chat, "p:r:999999999:0");
		assertThat(telegram.respuestasLlamada.getLast()).isEqualTo("Esta pregunta ya no está disponible");

		// Exportación de los datos
		mvc.perform(get("/api/v1/cuenta/exportacion").param("formato", "JSON").header(HttpHeaders.AUTHORIZATION, yo.bearer()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.preguntas_telegram.length()").value(3))
				.andExpect(jsonPath("$.respuestas[0].canal").value("TELEGRAM"));
	}

	@Test
	void solo_se_envian_preguntas_que_se_responden_bien_en_un_mensaje() {
		List<OpcionPractica> opciones = List.of(new OpcionPractica(1L, "Sí"), new OpcionPractica(2L, "No"));
		assertThat(ServicioPracticaBot.apta(pregunta("TEST", "¿Vale?", opciones))).isTrue();
		assertThat(ServicioPracticaBot.apta(pregunta("DESARROLLO", "¿Vale?", opciones))).isFalse();
		assertThat(ServicioPracticaBot.apta(pregunta("TEST", "Mira:\n| a | b |\n|---|---|", opciones))).isFalse();
		assertThat(ServicioPracticaBot.apta(pregunta("TEST", "![figura](imagen:x)", opciones))).isFalse();
		assertThat(ServicioPracticaBot.apta(pregunta("TEST", "x".repeat(3000), opciones))).isFalse();
		assertThat(ServicioPracticaBot.apta(pregunta("TEST", "¿Vale?", List.of(new OpcionPractica(1L, "Sí"))))).isFalse();
		assertThat(ServicioPracticaBot.recortar("abcdef", 4)).isEqualTo("abc…");
	}

	// --- Ayudas ---

	private static PreguntaPractica pregunta(String tipo, String enunciado, List<OpcionPractica> opciones) {
		return new PreguntaPractica(1L, 1L, tipo, enunciado, opciones, List.of(), List.of(), List.of(), List.of(), null,
				null, null, false);
	}

	private long enviadasAlBot() {
		return jdbc.sql("SELECT COUNT(*) FROM pregunta_bot WHERE usuario_id = ?").param(yo.usuarioId()).query(Long.class)
				.single();
	}

	private static long idPregunta(Enviado e) {
		String datos = e.botones().getFirst().getFirst().datos();
		assertThat(datos).startsWith("p:r:");
		return Long.parseLong(datos.split(":")[2]);
	}

	/** Posición (A = 0) de la opción correcta en el orden en que se envió. */
	private int indiceCorrecta(long preguntaBot) {
		String orden = jdbc.sql("SELECT orden_opciones FROM pregunta_bot WHERE id = ?").param(preguntaBot)
				.query(String.class).single();
		long correcta = jdbc.sql("""
				SELECT o.id FROM opcion_respuesta o JOIN pregunta_bot b ON b.pregunta_version_id = o.pregunta_version_id
				 WHERE b.id = ? AND o.es_correcta = 1""").param(preguntaBot).query(Long.class).single();
		return List.of(orden.split(",")).indexOf(String.valueOf(correcta));
	}

	private Enviado ultimo(long c) {
		List<Enviado> lista = telegram.a(c);
		assertThat(lista).isNotEmpty();
		return lista.getLast();
	}

	private void mensaje(long c, String texto) throws Exception {
		webhook("""
				{"update_id":%d,"message":{"message_id":1,"chat":{"id":%d,"type":"private"},
				 "from":{"id":%d,"is_bot":false,"first_name":"Nombre"},"text":"%s"}}"""
				.formatted(ACTUALIZACIONES.incrementAndGet(), c, c, texto)).andExpect(status().isOk());
	}

	private void pulsar(long c, String datos) throws Exception {
		webhook("""
				{"update_id":%d,"callback_query":{"id":"c%d","from":{"id":%d,"is_bot":false,"first_name":"N"},
				 "message":{"message_id":2,"chat":{"id":%d,"type":"private"}},"data":"%s"}}"""
				.formatted(ACTUALIZACIONES.incrementAndGet(), c, c, c, datos)).andExpect(status().isOk());
	}

	private ResultActions webhook(String json) throws Exception {
		return mvc.perform(post("/api/v1/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", SECRETO)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions enviar(Sesion s, org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder b,
			String json) throws Exception {
		return mvc.perform(b.header(HttpHeaders.AUTHORIZATION, s.bearer()).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return enviar(s, post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
