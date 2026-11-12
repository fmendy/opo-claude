package es.oposiciones.auditoria;

import java.util.function.Function;

/**
 * Declara que una entidad puede consultarse en la pantalla de historial.
 *
 * <p>Cada módulo publica un bean de este tipo con el nombre público de la entidad (el que
 * aparece en la URL) y cómo convertir una versión histórica en su DTO, de modo que las
 * entidades nunca salen por la API.</p>
 *
 * @param nombre nombre en la URL, p. ej. {@code oposicion}
 * @param clase  clase de la entidad auditada
 * @param aDto   conversión de la entidad histórica a DTO
 * @param <E>    tipo de la entidad
 */
public record RegistroAuditable<E>(String nombre, Class<E> clase, Function<E, ?> aDto) {

	/**
	 * Convierte una instancia histórica sin conocer su tipo estático.
	 *
	 * @param entidad entidad devuelta por Envers
	 * @return DTO
	 */
	Object convertir(Object entidad) {
		return aDto.apply(clase.cast(entidad));
	}
}
