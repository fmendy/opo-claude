package es.oposiciones.contenido;

/**
 * Eventos síncronos del módulo de contenido. Se publican justo antes de un borrado y otros
 * módulos (preguntas) los usan para vetarlo lanzando un {@code ErrorNegocio}.
 */
public final class EventosContenido {

	private EventosContenido() {
	}

	/**
	 * @param temaId tema que se va a borrar
	 */
	public record TemaAEliminar(long temaId) {
	}

	/**
	 * @param categoriaId categoría que se va a borrar
	 */
	public record CategoriaAEliminar(long categoriaId) {
	}

	/**
	 * Una norma se ha modificado o derogado: las preguntas que la citan quedan pendientes de
	 * revisar su vigencia. Quien escucha suma en {@code afectadas} las que marca.
	 *
	 * @param normaId   norma
	 * @param afectadas preguntas marcadas (lo rellena el módulo de preguntas)
	 */
	public record NormaModificada(long normaId, java.util.concurrent.atomic.AtomicInteger afectadas) {
	}
}
