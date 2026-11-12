package es.oposiciones.oposicion;

/**
 * Oposición tal y como sale por la API.
 *
 * @param id          id
 * @param titulo      título
 * @param descripcion descripción
 * @param nivel       código del nivel (A1, A2...)
 * @param nivelNombre nombre legible del nivel
 * @param activa      si está activa
 * @param version     versión para concurrencia optimista (devolverla al modificar)
 */
public record OposicionDto(Long id, String titulo, String descripcion, String nivel, String nivelNombre,
		boolean activa, Long version) {
}
