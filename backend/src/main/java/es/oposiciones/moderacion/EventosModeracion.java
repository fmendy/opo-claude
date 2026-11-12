package es.oposiciones.moderacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import es.oposiciones.moderacion.CatalogosModeracion.ResolucionReporte;

/**
 * Eventos de moderación, para avisar al autor (plan §7.4, paso 4). De momento el autor ve
 * sus reportes en {@code GET /preguntas/{id}/reportes}; el aviso por Telegram se
 * engancha a estos eventos cuando exista el módulo {@code telegram}.
 */
public final class EventosModeracion {

	private EventosModeracion() {
	}

	/**
	 * La pregunta ha acumulado reportes suficientes y deja de mostrarse.
	 *
	 * @param preguntaId pregunta
	 * @param autorId    autor
	 * @param reportes   reportes sin resolver
	 */
	public record PreguntaEnRevision(long preguntaId, long autorId, int reportes) {
	}

	/**
	 * Un administrador ha resuelto los reportes de la pregunta.
	 *
	 * @param preguntaId pregunta
	 * @param autorId    autor
	 * @param resolucion resolución
	 * @param nota       nota del administrador
	 */
	public record PreguntaModerada(long preguntaId, long autorId, ResolucionReporte resolucion, String nota) {
	}

	/**
	 * Deja constancia en el registro de cada aviso pendiente de enviar. Se ejecuta tras
	 * confirmar la transacción, así que nunca avisa de un cambio que no llegó a guardarse.
	 */
	@Component
	static class RegistroAvisos {

		private static final Logger LOG = LoggerFactory.getLogger(RegistroAvisos.class);

		@TransactionalEventListener
		void enRevision(PreguntaEnRevision e) {
			LOG.info("Pregunta {} en revisión con {} reportes; aviso al autor {}", e.preguntaId(), e.reportes(),
					e.autorId());
		}

		@TransactionalEventListener
		void moderada(PreguntaModerada e) {
			LOG.info("Reportes de la pregunta {} resueltos ({}); aviso al autor {}", e.preguntaId(), e.resolucion(),
					e.autorId());
		}
	}
}
