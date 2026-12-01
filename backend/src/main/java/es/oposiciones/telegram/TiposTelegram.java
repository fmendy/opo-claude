package es.oposiciones.telegram;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Subconjunto de los tipos de la Bot API de Telegram que usa el bot
 * (https://core.telegram.org/bots/api). Se ignoran los campos desconocidos.
 */
public final class TiposTelegram {

	private TiposTelegram() {
	}

	/**
	 * @param idActualizacion {@code update_id}
	 * @param mensaje         mensaje nuevo
	 * @param llamada         pulsación de un botón
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Actualizacion(@JsonProperty("update_id") long idActualizacion,
			@JsonProperty("message") Mensaje mensaje,
			@JsonProperty("callback_query") Llamada llamada) {
	}

	/**
	 * @param id    {@code message_id}
	 * @param chat  chat
	 * @param de    remitente
	 * @param texto texto
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Mensaje(@JsonProperty("message_id") long id, @JsonProperty("chat") Chat chat,
			@JsonProperty("from") Remitente de, @JsonProperty("text") String texto) {
	}

	/**
	 * @param id   id del chat (en los privados coincide con el del usuario)
	 * @param tipo {@code private}, {@code group}...
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Chat(@JsonProperty("id") long id, @JsonProperty("type") String tipo) {
	}

	/**
	 * @param id     id del usuario
	 * @param esBot  si es un bot
	 * @param nombre nombre
	 * @param alias  {@code username}, sin @
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Remitente(@JsonProperty("id") long id, @JsonProperty("is_bot") boolean esBot,
			@JsonProperty("first_name") String nombre, @JsonProperty("username") String alias) {
	}

	/**
	 * @param id      id de la llamada (para responderla)
	 * @param de      quien pulsa
	 * @param mensaje mensaje que tenía el botón
	 * @param datos   {@code callback_data}
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Llamada(@JsonProperty("id") String id, @JsonProperty("from") Remitente de,
			@JsonProperty("message") Mensaje mensaje, @JsonProperty("data") String datos) {
	}

	/**
	 * Botón bajo un mensaje: abre una URL o envía {@code datos} al bot.
	 *
	 * @param texto texto del botón
	 * @param url   URL que abre (o {@code null})
	 * @param datos datos que envía al pulsarlo (o {@code null})
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Boton(@JsonProperty("text") String texto, @JsonProperty("url") String url,
			@JsonProperty("callback_data") String datos) {

		/**
		 * @param texto texto
		 * @param datos datos de la llamada
		 * @return botón que envía datos al bot
		 */
		public static Boton llamada(String texto, String datos) {
			return new Boton(texto, null, datos);
		}

		/**
		 * @param texto texto
		 * @param url   URL https pública
		 * @return botón que abre una URL
		 */
		public static Boton enlace(String texto, String url) {
			return new Boton(texto, url, null);
		}
	}

	/**
	 * Comando del menú del bot.
	 *
	 * @param comando     nombre sin la barra (p. ej. {@code repaso})
	 * @param descripcion texto que muestra Telegram
	 */
	public record Comando(@JsonProperty("command") String comando, @JsonProperty("description") String descripcion) {
	}

	/**
	 * Respuesta de la Bot API.
	 *
	 * @param ok          si fue bien
	 * @param resultado   resultado
	 * @param descripcion descripción del error
	 * @param <T>         tipo del resultado
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Respuesta<T>(@JsonProperty("ok") boolean ok, @JsonProperty("result") T resultado,
			@JsonProperty("description") String descripcion) {
	}

	/**
	 * @param filas filas de botones
	 * @return teclado en línea para {@code reply_markup}
	 */
	static Map<String, Object> teclado(List<List<Boton>> filas) {
		return Map.of("inline_keyboard", filas);
	}
}
