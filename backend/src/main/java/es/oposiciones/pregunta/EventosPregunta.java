package es.oposiciones.pregunta;

/**
 * Eventos síncronos del módulo de preguntas, para que otros módulos (exámenes) puedan
 * impedir un borrado sin que este módulo dependa de ellos.
 */
public final class EventosPregunta {

	private EventosPregunta() {
	}

	/**
	 * Se publica antes de borrar una pregunta; un oyente puede lanzar {@code ErrorNegocio}
	 * para impedirlo.
	 *
	 * @param preguntaId pregunta
	 */
	public record PreguntaAEliminar(long preguntaId) {
	}
}
