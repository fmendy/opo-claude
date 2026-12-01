package es.oposiciones.telegram;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import es.oposiciones.telegram.TiposTelegram.Actualizacion;
import es.oposiciones.telegram.TiposTelegram.Boton;
import es.oposiciones.telegram.TiposTelegram.Comando;
import es.oposiciones.telegram.TiposTelegram.Mensaje;
import es.oposiciones.telegram.TiposTelegram.Respuesta;

/**
 * Cliente HTTP de la Bot API con {@link RestClient}: la API es JSON sencillo y no hace
 * falta una librería aparte. El token va en la ruta y nunca aparece en los mensajes de
 * error que se registran.
 */
public class ClienteTelegramHttp implements ClienteTelegram {

	private static final ParameterizedTypeReference<Respuesta<List<Actualizacion>>> ACTUALIZACIONES =
			new ParameterizedTypeReference<>() {
			};
	private static final ParameterizedTypeReference<Respuesta<Mensaje>> MENSAJE =
			new ParameterizedTypeReference<>() {
			};
	private static final ParameterizedTypeReference<Respuesta<Object>> CUALQUIERA =
			new ParameterizedTypeReference<>() {
			};

	private final RestClient http;

	/**
	 * @param propiedades configuración (token y URL de la API)
	 */
	public ClienteTelegramHttp(PropiedadesTelegram propiedades) {
		JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
		// Mayor que la espera del sondeo largo (25 s)
		fabrica.setReadTimeout(Duration.ofSeconds(40));
		this.http = RestClient.builder()
				.baseUrl(propiedades.urlApi() + "/bot" + propiedades.token())
				.requestFactory(fabrica)
				.build();
	}

	@Override
	public long enviar(long chatId, String texto, List<List<Boton>> botones) {
		Map<String, Object> cuerpo = new HashMap<>();
		cuerpo.put("chat_id", chatId);
		cuerpo.put("text", texto);
		cuerpo.put("parse_mode", "HTML");
		cuerpo.put("link_preview_options", Map.of("is_disabled", true));
		if (!botones.isEmpty()) {
			cuerpo.put("reply_markup", TiposTelegram.teclado(botones));
		}
		Mensaje m = llamar("sendMessage", cuerpo, MENSAJE);
		return m == null ? 0 : m.id();
	}

	@Override
	public void editar(long chatId, long mensajeId, String texto, List<List<Boton>> botones) {
		Map<String, Object> cuerpo = new HashMap<>();
		cuerpo.put("chat_id", chatId);
		cuerpo.put("message_id", mensajeId);
		cuerpo.put("text", texto);
		cuerpo.put("parse_mode", "HTML");
		cuerpo.put("link_preview_options", Map.of("is_disabled", true));
		cuerpo.put("reply_markup", TiposTelegram.teclado(botones));
		llamar("editMessageText", cuerpo, CUALQUIERA);
	}

	@Override
	public void editarBotones(long chatId, long mensajeId, List<List<Boton>> botones) {
		llamar("editMessageReplyMarkup",
				Map.of("chat_id", chatId, "message_id", mensajeId, "reply_markup", TiposTelegram.teclado(botones)), CUALQUIERA);
	}

	@Override
	public void fijarComandos(List<Comando> comandos) {
		llamar("setMyCommands", Map.of("commands", comandos), CUALQUIERA);
	}

	@Override
	public void responderLlamada(String idLlamada, String texto) {
		Map<String, Object> cuerpo = new HashMap<>();
		cuerpo.put("callback_query_id", idLlamada);
		if (texto != null) {
			cuerpo.put("text", texto);
		}
		llamar("answerCallbackQuery", cuerpo, CUALQUIERA);
	}

	@Override
	public List<Actualizacion> recibir(long desde, int segundos) {
		List<Actualizacion> r = llamar("getUpdates",
				Map.of("offset", desde, "timeout", segundos, "allowed_updates", List.of("message", "callback_query")),
				ACTUALIZACIONES);
		return r == null ? List.of() : r;
	}

	@Override
	public void fijarWebhook(String url, String secreto) {
		llamar("setWebhook", Map.of("url", url, "secret_token", secreto,
				"allowed_updates", List.of("message", "callback_query"), "drop_pending_updates", true), CUALQUIERA);
	}

	@Override
	public void quitarWebhook() {
		llamar("deleteWebhook", Map.of(), CUALQUIERA);
	}

	private <T> T llamar(String metodo, Object cuerpo, ParameterizedTypeReference<Respuesta<T>> tipo) {
		try {
			Respuesta<T> r = http.post().uri("/" + metodo).contentType(MediaType.APPLICATION_JSON).body(cuerpo)
					.retrieve().body(tipo);
			if (r == null || !r.ok()) {
				throw new ErrorTelegram(metodo + ": " + (r == null ? "sin respuesta" : r.descripcion()));
			}
			return r.resultado();
		} catch (HttpStatusCodeException e) {
			// La respuesta de Telegram explica el error («chat not found»...) y no lleva el token
			throw new ErrorTelegram(metodo + ": " + e.getStatusCode().value() + " " + e.getResponseBodyAsString());
		} catch (RestClientException e) {
			// Sin la causa: su mensaje incluiría la URL, y en ella va el token
			throw new ErrorTelegram(metodo + ": " + e.getClass().getSimpleName());
		}
	}

	/** Fallo al hablar con Telegram (sin datos sensibles en el mensaje). */
	public static class ErrorTelegram extends RuntimeException {
		private static final long serialVersionUID = 1L;

		/**
		 * @param mensaje descripción
		 */
		public ErrorTelegram(String mensaje) {
			super(mensaje);
		}
	}
}
