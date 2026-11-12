package es.oposiciones.telegram;

import java.util.List;

import es.oposiciones.telegram.TiposTelegram.Actualizacion;
import es.oposiciones.telegram.TiposTelegram.Boton;

/**
 * Operaciones de la Bot API que usa la aplicación. Interfaz para poder sustituirla en las
 * pruebas: nunca se llama a Telegram de verdad desde ellas.
 */
public interface ClienteTelegram {

	/**
	 * @param chatId  chat
	 * @param texto   texto (HTML limitado de Telegram: {@code <b>}, {@code <a>}...)
	 * @param botones filas de botones bajo el mensaje (puede estar vacío)
	 */
	void enviar(long chatId, String texto, List<List<Boton>> botones);

	/**
	 * Cierra el «cargando» del botón pulsado, con un aviso breve opcional.
	 *
	 * @param idLlamada id de la llamada
	 * @param texto     aviso (o {@code null})
	 */
	void responderLlamada(String idLlamada, String texto);

	/**
	 * Sondeo largo de mensajes nuevos.
	 *
	 * @param desde    primer {@code update_id} que interesa
	 * @param segundos espera máxima en el servidor de Telegram
	 * @return actualizaciones
	 */
	List<Actualizacion> recibir(long desde, int segundos);

	/**
	 * @param url     URL pública del webhook
	 * @param secreto secreto que Telegram enviará en cada llamada
	 */
	void fijarWebhook(String url, String secreto);

	/** Quita el webhook (necesario para usar el sondeo). */
	void quitarWebhook();
}
