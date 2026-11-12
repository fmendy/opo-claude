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
}
