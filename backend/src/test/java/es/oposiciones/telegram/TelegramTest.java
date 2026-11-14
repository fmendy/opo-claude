package es.oposiciones.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.telegram.ClienteTelegramFalso.Enviado;

/**
 * Acceso por Telegram (plan §8) de extremo a extremo con un cliente de Telegram falso: la
 * web pide el enlace, el usuario abre el bot (webhook), confirma, y la web recibe la sesión.
 */
class TelegramTest extends PruebaIntegracion {

	private static final String SECRETO = "secreto-de-pruebas-123456";
	private static final AtomicLong CHATS = new AtomicLong(System.nanoTime() % 1_000_000_000L);
	private static final AtomicLong ACTUALIZACIONES = new AtomicLong();

	@Autowired
	private ClienteTelegramFalso telegram;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void entrar_con_telegram_de_principio_a_fin() throws Exception {
		String json = mvc.perform(post("/api/v1/auth/telegram/iniciar")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		String token = JsonPath.read(json, "$.token");
		assertThat(JsonPath.<String>read(json, "$.enlace")).isEqualTo("https://t.me/bot_de_pruebas?start=" + token);
		estado(token).andExpect(jsonPath("$.estado").value("PENDIENTE"));

		long chat = CHATS.incrementAndGet();
		mensaje(chat, "Opo_Tester", "/start " + token).andExpect(status().isOk());
		Enviado bienvenida = ultimo(chat);
		assertThat(bienvenida.texto()).contains("He creado tu cuenta", "<b>opo_tester");
		String datos = bienvenida.botones().getFirst().getFirst().datos();
		assertThat(datos).startsWith("confirmar:");
		estado(token).andExpect(jsonPath("$.estado").value("ESPERANDO_CONFIRMACION"))
				.andExpect(jsonPath("$.sesion").isEmpty());

		pulsar(chat, datos).andExpect(status().isOk());
		assertThat(telegram.respuestasLlamada).contains("Hecho");
		String sesion = estado(token).andExpect(jsonPath("$.estado").value("CONFIRMADA"))
				.andReturn().getResponse().getContentAsString();
		String jwt = JsonPath.read(sesion, "$.sesion.tokenAcceso");
		mvc.perform(get("/api/v1/cuenta").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
				.andExpect(jsonPath("$.nick").value(org.hamcrest.Matchers.startsWith("opo_tester")))
				.andExpect(jsonPath("$.telegram").value(true))
				.andExpect(jsonPath("$.roles[0]").value("OPOSITOR"));
		// La sesión se entrega una sola vez
		estado(token).andExpect(jsonPath("$.estado").value("CADUCADA"));

		// El enlace de un solo uso del mensaje también sirve (en local va como texto)
		Matcher m = Pattern.compile("/acceso\\?token=([A-Za-z0-9_-]+)").matcher(bienvenida.texto());
		assertThat(m.find()).isTrue();
		mvc.perform(post("/api/v1/auth/enlace/canjear").contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\":\"" + m.group(1) + "\"}")).andExpect(status().isOk());

		// El alta queda auditada con origen TELEGRAM
		long usuario = jdbc.sql("SELECT id FROM usuario WHERE telegram_chat_id = ?").param(chat).query(Long.class).single();
		long origen = jdbc.sql("""
				SELECT r.origen_cambio_id FROM usuario_aud a JOIN revision_auditoria r ON r.id = a.revision_id
				 WHERE a.id = ? ORDER BY r.id LIMIT 1""").param(usuario).query(Long.class).single();
		assertThat(origen).isEqualTo(3L);

		// Segunda vez: mismo usuario, sin crear otro
		String otro = JsonPath.read(mvc.perform(post("/api/v1/auth/telegram/iniciar")).andReturn().getResponse()
				.getContentAsString(), "$.token");
		mensaje(chat, "Opo_Tester", "/start " + otro);
		assertThat(ultimo(chat).texto()).startsWith("Hola <b>opo_tester");
		assertThat(jdbc.sql("SELECT COUNT(*) FROM usuario WHERE telegram_chat_id = ?").param(chat).query(Long.class)
				.single()).isEqualTo(1L);
	}

	@Test
	void nadie_mas_puede_usar_ni_confirmar_tu_enlace() throws Exception {
		String token = JsonPath.read(mvc.perform(post("/api/v1/auth/telegram/iniciar")).andReturn().getResponse()
				.getContentAsString(), "$.token");
		long victima = CHATS.incrementAndGet();
		long intruso = CHATS.incrementAndGet();
		mensaje(victima, "victima", "/start " + token);
		String datos = ultimo(victima).botones().getFirst().getFirst().datos();

		// Otro chat no puede abrir el mismo token ni confirmar la vinculación ajena
		mensaje(intruso, "intruso", "/start " + token);
		assertThat(ultimo(intruso).texto()).contains("caducado");
		pulsar(intruso, datos);
		assertThat(telegram.respuestasLlamada.getLast()).contains("caducado");
		estado(token).andExpect(jsonPath("$.estado").value("ESPERANDO_CONFIRMACION"));

		// Webhook sin el secreto: como si no existiera
		mvc.perform(post("/api/v1/telegram/webhook").contentType(MediaType.APPLICATION_JSON).content("{\"update_id\":1}"))
				.andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", "otro")
				.contentType(MediaType.APPLICATION_JSON).content("{\"update_id\":1}")).andExpect(status().isNotFound());

		// Caducado: ni estado ni bot
		jdbc.sql("UPDATE token_acceso SET fecha_expiracion = UTC_TIMESTAMP(6) - INTERVAL 1 MINUTE WHERE id = ?")
				.param(Long.parseLong(datos.substring("confirmar:".length()))).update();
		estado(token).andExpect(jsonPath("$.estado").value("CADUCADA"));
		pulsar(victima, datos);
		assertThat(telegram.respuestasLlamada.getLast()).contains("caducado");
		estado("token-inventado-que-no-existe-en-ninguna-parte").andExpect(jsonPath("$.estado").value("CADUCADA"));

		// Los grupos se ignoran; /start a secas explica cómo entrar
		int antes = telegram.enviados.size();
		webhook("{\"update_id\":%d,\"message\":{\"message_id\":1,\"chat\":{\"id\":-5,\"type\":\"group\"},\"from\":{\"id\":7,\"is_bot\":false,\"first_name\":\"G\"},\"text\":\"/start\"}}"
				.formatted(ACTUALIZACIONES.incrementAndGet()));
		assertThat(telegram.enviados).hasSize(antes);
		mensaje(victima, "victima", "/start");
		assertThat(ultimo(victima).texto()).contains("Entrar con Telegram");
	}

	@Test
	void avisa_al_autor_cuando_su_pregunta_entra_en_revision() throws Exception {
		String token = JsonPath.read(mvc.perform(post("/api/v1/auth/telegram/iniciar")).andReturn().getResponse()
				.getContentAsString(), "$.token");
		long chat = CHATS.incrementAndGet();
		mensaje(chat, "autora", "/start " + token);
		pulsar(chat, ultimo(chat).botones().getFirst().getFirst().datos());
		String jwt = JsonPath.read(estado(token).andReturn().getResponse().getContentAsString(), "$.sesion.tokenAcceso");

		Sesion admin = iniciarSesion("admin-telegram", CodigoRol.ADMINISTRADOR);
		long opo = crear("Bearer " + admin.tokenAcceso(), "/api/v1/admin/oposiciones",
				"{\"titulo\":\"Telegram " + chat + "\",\"nivel\":\"C2\"}");
		long tema = crear("Bearer " + admin.tokenAcceso(), "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"T\"}");
		long pregunta = crear("Bearer " + jwt, "/api/v1/preguntas", """
				{"enunciado":"Pregunta de la autora %d","temaIds":[%d],"publicar":true,
				 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"}]}""".formatted(chat, tema));
		for (int i = 0; i < 3; i++) {
			Sesion s = iniciarSesion("reporta-tg-" + chat + "-" + i, CodigoRol.OPOSITOR);
			mvc.perform(post("/api/v1/preguntas/{id}/reportes", pregunta).header(HttpHeaders.AUTHORIZATION, s.bearer())
					.contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"OBSOLETA\"}"))
					.andExpect(status().isCreated());
		}
		long limite = System.currentTimeMillis() + 5_000;
		while (System.currentTimeMillis() < limite && telegram.a(chat).stream().noneMatch(e -> e.texto().contains("revisa"))) {
			Thread.sleep(50);
		}
		assertThat(telegram.a(chat)).anyMatch(e -> e.texto().contains("<b>" + pregunta + "</b>") && e.texto().contains("3 reportes"));
	}

	@Test
	void avisa_de_invitaciones_y_examenes_asignados() throws Exception {
		long chat = CHATS.incrementAndGet();
		String s = Long.toString(chat, 36);
		Sesion admin = iniciarSesion("admin-telegram", CodigoRol.ADMINISTRADOR);
		Sesion empresa = iniciarSesion("tg-emp-" + s, CodigoRol.OPOSITOR);
		Sesion alumna = iniciarSesion("tg-alumna-" + s, CodigoRol.OPOSITOR);
		jdbc.sql("UPDATE usuario SET telegram_chat_id = ? WHERE id = ?").params(chat, alumna.usuarioId()).update();
		int dni = 10_000_000 + (int) (chat % 89_999_999);
		long idEmpresa = crear(empresa.bearer(), "/api/v1/empresas", "{\"nombre\":\"Academia TG " + s
				+ "\",\"identificadorFiscal\":\"" + dni + "TRWAGMYFPDXBNJZSQVHLCKE".charAt(dni % 23) + "\"}");
		mvc.perform(post("/api/v1/admin/empresas/{id}/verificar", idEmpresa).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isOk());
		long grupo = crear(empresa.bearer(), "/api/v1/empresas/" + idEmpresa + "/grupos", "{\"titulo\":\"Tardes\"}");
		long invitacion = crear(empresa.bearer(), "/api/v1/grupos/" + grupo + "/invitaciones", "{\"nick\":\"tg-alumna-" + s + "\"}");
		esperarAviso(chat, "te invita");
		assertThat(telegram.a(chat).getLast().texto()).contains("<b>Academia TG " + s + "</b>", "«Tardes»", "/mis-grupos");
		mvc.perform(post("/api/v1/invitaciones/{id}/aceptar", invitacion).header(HttpHeaders.AUTHORIZATION, alumna.bearer()))
				.andExpect(status().isOk());

		long pregunta = crear(empresa.bearer(), "/api/v1/preguntas", """
				{"enunciado":"Pregunta para el aviso %s","publicar":true,"empresaId":%d,
				 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"}]}""".formatted(s, idEmpresa));
		String json = mvc.perform(post("/api/v1/plantillas").header(HttpHeaders.AUTHORIZATION, empresa.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("{\"titulo\":\"Simulacro TG\",\"aleatoria\":false,\"preguntaIds\":["
						+ pregunta + "],\"empresaId\":" + idEmpresa + "}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long plantilla = ((Number) JsonPath.read(json, "$.resumen.id")).longValue();
		mvc.perform(post("/api/v1/grupos/{id}/plantillas", grupo).header(HttpHeaders.AUTHORIZATION, empresa.bearer())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"plantillaId\":" + plantilla + ",\"cierre\":\"2099-01-31T10:00:00Z\"}"))
				.andExpect(status().isCreated());
		esperarAviso(chat, "examen nuevo");
		assertThat(telegram.a(chat).getLast().texto()).contains("<b>Simulacro TG</b>", "Cierra: 31/1/2099 11:00");
	}

	private void esperarAviso(long chat, String texto) throws InterruptedException {
		long limite = System.currentTimeMillis() + 5_000;
		while (System.currentTimeMillis() < limite && telegram.a(chat).stream().noneMatch(e -> e.texto().contains(texto))) {
			Thread.sleep(50);
		}
		assertThat(telegram.a(chat)).anyMatch(e -> e.texto().contains(texto));
	}

	@Test
	void solo_se_ponen_botones_con_urls_publicas() {
		assertThat(ServicioBot.esPublica("https://oposiciones.example.es/acceso?token=x")).isTrue();
		assertThat(ServicioBot.esPublica("http://localhost:5173/acceso?token=x")).isFalse();
		assertThat(ServicioBot.esPublica("https://localhost/acceso")).isFalse();
		assertThat(ServicioBot.esPublica("https://192.168.1.10/acceso")).isFalse();
		assertThat(ServicioBot.esPublica("no es una url")).isFalse();
	}

	private Enviado ultimo(long chat) {
		List<Enviado> lista = telegram.a(chat);
		assertThat(lista).isNotEmpty();
		return lista.getLast();
	}

	private ResultActions estado(String token) throws Exception {
		return mvc.perform(post("/api/v1/auth/telegram/estado").contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\":\"" + token + "\"}")).andExpect(status().isOk());
	}

	private ResultActions mensaje(long chat, String alias, String texto) throws Exception {
		return webhook("""
				{"update_id":%d,"message":{"message_id":1,"chat":{"id":%d,"type":"private"},
				 "from":{"id":%d,"is_bot":false,"first_name":"Nombre","username":"%s"},"text":"%s"}}"""
				.formatted(ACTUALIZACIONES.incrementAndGet(), chat, chat, alias, texto));
	}

	private ResultActions pulsar(long chat, String datos) throws Exception {
		return webhook("""
				{"update_id":%d,"callback_query":{"id":"c%d","from":{"id":%d,"is_bot":false,"first_name":"N"},
				 "message":{"message_id":2,"chat":{"id":%d,"type":"private"}},"data":"%s"}}"""
				.formatted(ACTUALIZACIONES.incrementAndGet(), chat, chat, chat, datos));
	}

	private ResultActions webhook(String json) throws Exception {
		return mvc.perform(post("/api/v1/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", SECRETO)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private long crear(String bearer, String ruta, String json) throws Exception {
		String r = mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, bearer)
				.contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(r, "$.id")).longValue();
	}
}
