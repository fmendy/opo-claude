package es.oposiciones.telegram;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import es.oposiciones.telegram.TiposTelegram.Actualizacion;
import es.oposiciones.telegram.TiposTelegram.Boton;

/**
 * Cliente de Telegram de las pruebas: no sale a la red y guarda lo que el bot envía.
 */
public class ClienteTelegramFalso implements ClienteTelegram {

	/**
	 * @param chatId  chat
	 * @param texto   texto
	 * @param botones botones
	 */
	public record Enviado(long chatId, String texto, List<List<Boton>> botones) {
	}

	/** Mensajes enviados, en orden. */
	public final List<Enviado> enviados = new CopyOnWriteArrayList<>();

	/** Respuestas a pulsaciones de botones. */
	public final List<String> respuestasLlamada = new CopyOnWriteArrayList<>();

	@Override
	public void enviar(long chatId, String texto, List<List<Boton>> botones) {
		enviados.add(new Enviado(chatId, texto, botones));
	}

	@Override
	public void responderLlamada(String idLlamada, String texto) {
		respuestasLlamada.add(texto);
	}

	@Override
	public List<Actualizacion> recibir(long desde, int segundos) {
		return List.of();
	}

	@Override
	public void fijarWebhook(String url, String secreto) {
	}

	@Override
	public void quitarWebhook() {
	}

	/**
	 * @param chatId chat
	 * @return mensajes enviados a ese chat
	 */
	public List<Enviado> a(long chatId) {
		return enviados.stream().filter(e -> e.chatId() == chatId).toList();
	}
}
