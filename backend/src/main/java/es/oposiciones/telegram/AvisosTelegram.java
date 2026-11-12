package es.oposiciones.telegram;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import es.oposiciones.moderacion.EventosModeracion.PreguntaEnRevision;
import es.oposiciones.moderacion.EventosModeracion.PreguntaModerada;
import es.oposiciones.usuario.UsuarioRepositorio;

/**
 * Avisa por Telegram al autor de una pregunta cuando entra en revisión o se resuelven sus
 * reportes (plan §7.4, paso 4), si tiene el chat vinculado. Se envía tras confirmar la
 * transacción y en otro hilo, para no retrasar ni hacer fallar la operación si Telegram
 * no responde.
 */
@Component
public class AvisosTelegram {

	private static final Logger LOG = LoggerFactory.getLogger(AvisosTelegram.class);

	private final PropiedadesTelegram propiedades;
	private final ClienteTelegram cliente;
	private final UsuarioRepositorio usuarios;
	private final TaskExecutor ejecutor;

	/**
	 * @param propiedades configuración del bot
	 * @param cliente     Bot API
	 * @param usuarios    repositorio de usuarios
	 * @param ejecutor    hilos para enviar sin bloquear
	 */
	public AvisosTelegram(PropiedadesTelegram propiedades, ClienteTelegram cliente, UsuarioRepositorio usuarios,
			@Qualifier("applicationTaskExecutor") TaskExecutor ejecutor) {
		this.propiedades = propiedades;
		this.cliente = cliente;
		this.usuarios = usuarios;
		this.ejecutor = ejecutor;
	}

	/**
	 * @param e pregunta que pasa a revisión
	 */
	@TransactionalEventListener
	public void enRevision(PreguntaEnRevision e) {
		avisar(e.autorId(), "⚠️ Tu pregunta <b>" + e.preguntaId() + "</b> ha recibido " + e.reportes()
				+ " reportes y queda oculta mientras un administrador la revisa.");
	}

	/**
	 * @param e reportes resueltos
	 */
	@TransactionalEventListener
	public void moderada(PreguntaModerada e) {
		String que = switch (e.resolucion()) {
			case DESCARTADO -> "se han descartado los reportes: vuelve a estar activa";
			case CORREGIDA -> "se ha corregido con una versión nueva y vuelve a estar activa";
			case RETIRADA -> "se ha retirado";
		};
		String nota = e.nota() == null ? "" : "\n\nNota del administrador: " + html(e.nota());
		avisar(e.autorId(), "Tu pregunta <b>" + e.preguntaId() + "</b> " + que + "." + nota);
	}

	private void avisar(long usuarioId, String texto) {
		if (!propiedades.activo()) {
			return;
		}
		usuarios.findById(usuarioId).map(u -> u.getTelegramChatId()).ifPresent(chat -> ejecutor.execute(() -> {
			try {
				cliente.enviar(chat, texto, List.of());
			} catch (RuntimeException ex) {
				LOG.warn("No se ha podido avisar por Telegram al usuario {}: {}", usuarioId, ex.getMessage());
			}
		}));
	}

	private static String html(String texto) {
		return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
