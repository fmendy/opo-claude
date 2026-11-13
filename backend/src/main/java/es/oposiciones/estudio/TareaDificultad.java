package es.oposiciones.estudio;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.comun.error.ErrorNegocio;

/**
 * Recálculo diario de la dificultad (plan §7.5), de madrugada en hora de Madrid
 * ({@code opo.dificultad.cron}; {@code "-"} lo desactiva, como en las pruebas). Queda
 * firmado en el historial con origen SISTEMA. Con varias instancias del backend habría que
 * añadir un bloqueo compartido (p. ej. ShedLock); hoy hay una.
 */
@Configuration
@EnableScheduling
public class TareaDificultad {

	private final ServicioDificultad servicio;

	/**
	 * @param servicio recálculo
	 */
	public TareaDificultad(ServicioDificultad servicio) {
		this.servicio = servicio;
	}

	/** Recalcula; si el administrador ya lo está haciendo, esta vez se salta. */
	@Scheduled(cron = "${opo.dificultad.cron:0 30 3 * * *}", zone = "Europe/Madrid")
	public void recalcular() {
		try {
			ContextoAuditoria.ejecutar(OrigenCambio.SISTEMA, "Recálculo diario de la dificultad", servicio::recalcular);
		} catch (ErrorNegocio e) {
			// recalculo-en-curso: el manual ya lo está haciendo
		}
	}
}
