package es.oposiciones.oposicion;

/**
 * Evento síncrono publicado justo antes de borrar una oposición. Otros módulos (temario,
 * preguntas) lo escuchan y lanzan un {@code ErrorNegocio} si la oposición aún tiene
 * contenido que depende de ella, lo que cancela el borrado.
 *
 * @param oposicionId oposición que se va a borrar
 */
public record OposicionAEliminar(long oposicionId) {
}
