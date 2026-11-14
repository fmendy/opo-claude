package es.oposiciones.examen;

import java.time.Instant;

/**
 * Eventos del módulo de exámenes para otros módulos (avisos por Telegram).
 */
public final class EventosExamen {

	private EventosExamen() {
	}

	/**
	 * Una empresa ha asignado un examen a un grupo.
	 *
	 * @param grupoId     grupo
	 * @param plantillaId plantilla asignada
	 * @param titulo      título de la plantilla
	 * @param apertura    apertura (null = ya)
	 * @param cierre      cierre (null = sin cierre)
	 */
	public record ExamenAsignado(long grupoId, long plantillaId, String titulo, Instant apertura, Instant cierre) {
	}
}
