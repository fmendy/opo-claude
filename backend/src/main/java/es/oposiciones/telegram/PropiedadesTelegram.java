package es.oposiciones.telegram;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración del bot de Telegram ({@code opo.telegram.*}). El token llega siempre por
 * variable de entorno ({@code OPO_TELEGRAM_TOKEN}) y nunca se escribe en el registro.
 *
 * @param token         token de BotFather; vacío = acceso por Telegram desactivado
 * @param bot           nombre de usuario del bot, sin @ (para los enlaces t.me)
 * @param modo          {@code POLLING} (desarrollo, sin URL pública), {@code WEBHOOK}
 *                      (producción) o {@code DESACTIVADO}
 * @param urlWebhook    URL pública HTTPS de {@code /api/v1/telegram/webhook} (modo WEBHOOK)
 * @param secretoWebhook secreto que Telegram envía en {@code X-Telegram-Bot-Api-Secret-Token}
 * @param urlApi        URL base de la Bot API (se cambia en las pruebas)
 */
@ConfigurationProperties("opo.telegram")
public record PropiedadesTelegram(
		String token,
		@DefaultValue("oposiciones_web_bot") String bot,
		@DefaultValue("DESACTIVADO") Modo modo,
		String urlWebhook,
		String secretoWebhook,
		@DefaultValue("https://api.telegram.org") String urlApi) {

	/** Cómo recibe el backend los mensajes del bot. */
	public enum Modo {
		/** El backend pregunta a Telegram (getUpdates); para desarrollo. */
		POLLING,
		/** Telegram llama al backend; necesita URL pública HTTPS. */
		WEBHOOK,
		/** Sin bot: «Entrar con Telegram» responde 503. */
		DESACTIVADO
	}

	/**
	 * @return si el bot está configurado y en marcha
	 */
	public boolean activo() {
		return modo != Modo.DESACTIVADO && token != null && !token.isBlank();
	}
}
