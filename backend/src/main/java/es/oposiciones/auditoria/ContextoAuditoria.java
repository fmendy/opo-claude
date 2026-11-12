package es.oposiciones.auditoria;

import java.util.function.Supplier;

/**
 * Permite fijar explícitamente el origen y el motivo de los cambios del hilo actual.
 *
 * <p>Lo usan las importaciones, el bot de Telegram y los procesos internos, donde el origen
 * no se puede deducir de la petición HTTP. El valor se limpia siempre al terminar.</p>
 *
 * <pre>{@code
 * ContextoAuditoria.ejecutar(OrigenCambio.IMPORTACION, "Lote 42", () -> servicio.crear(...));
 * }</pre>
 */
public final class ContextoAuditoria {

	private static final ThreadLocal<Datos> ACTUAL = new ThreadLocal<>();

	private ContextoAuditoria() {
	}

	/**
	 * Datos fijados para el hilo actual.
	 *
	 * @param origen origen del cambio
	 * @param motivo motivo opcional
	 */
	public record Datos(OrigenCambio origen, String motivo) {
	}

	/**
	 * Ejecuta una operación con un origen y motivo concretos.
	 *
	 * @param origen    origen del cambio
	 * @param motivo    motivo opcional (puede ser {@code null})
	 * @param operacion operación a ejecutar
	 * @param <T>       tipo del resultado
	 * @return resultado de la operación
	 */
	public static <T> T ejecutar(OrigenCambio origen, String motivo, Supplier<T> operacion) {
		Datos anterior = ACTUAL.get();
		ACTUAL.set(new Datos(origen, motivo));
		try {
			return operacion.get();
		} finally {
			if (anterior == null) {
				ACTUAL.remove();
			} else {
				ACTUAL.set(anterior);
			}
		}
	}

	/**
	 * @return datos fijados o {@code null} si no hay ninguno
	 */
	public static Datos actual() {
		return ACTUAL.get();
	}
}
