package es.oposiciones.catalogo;

/**
 * Valor de un catálogo tal y como lo ve el cliente.
 *
 * @param id          id del valor
 * @param codigo      código estable
 * @param nombre      nombre legible
 * @param descripcion descripción opcional
 * @param orden       orden de presentación
 */
public record ValorCatalogo(long id, String codigo, String nombre, String descripcion, int orden) {
}
