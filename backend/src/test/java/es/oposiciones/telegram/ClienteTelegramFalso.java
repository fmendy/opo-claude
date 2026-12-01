package es.oposiciones.telegram;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import es.oposiciones.telegram.TiposTelegram.Actualizacion;
import es.oposiciones.telegram.TiposTelegram.Boton;
import es.oposiciones.telegram.TiposTelegram.Comando;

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

	/**
	 * @param chatId    chat
	 * @param mensajeId mensaje editado
	 * @param texto     texto nuevo
	 * @param botones   botones nuevos
	 */
	public record Editado(long chatId, long mensajeId, String texto, List<List<Boton>> botones) {
	}

	/** Ediciones de mensajes, en orden. */
	public final List<Editado> editados = new CopyOnWriteArrayList<>();

	/** Comandos fijados en el menú. */
	public final List<Comando> comandos = new CopyOnWriteArrayList<>();

	private final java.util.concurrent.atomic.AtomicLong ultimoMensaje = new java.util.concurrent.atomic.AtomicLong(1000);

	/** Mensajes enviados, en orden. */
	public final List<Enviado> enviados = new CopyOnWriteArrayList<>();

	/** Respuestas a pulsaciones de botones. */
	public final List<String> respuestasLlamada = new CopyOnWriteArrayList<>();

	@Override
	public long enviar(long chatId, String texto, List<List<Boton>> botones) {
		enviados.add(new Enviado(chatId, texto, botones));
		return ultimoMensaje.incrementAndGet();
	}

	@Override
	public void editar(long chatId, long mensajeId, String texto, List<List<Boton>> botones) {
		editados.add(new Editado(chatId, mensajeId, texto, botones));
	}

	@Override
	public void editarBotones(long chatId, long mensajeId, List<List<Boton>> botones) {
		editados.add(new Editado(chatId, mensajeId, null, botones));
	}

	@Override
	public void fijarComandos(List<Comando> lista) {
		comandos.clear();
		comandos.addAll(lista);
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
