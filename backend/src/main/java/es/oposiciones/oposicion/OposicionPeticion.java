package es.oposiciones.oposicion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Datos para crear o modificar una oposición.
 *
 * @param titulo      título (obligatorio)
 * @param descripcion descripción opcional
 * @param nivel       código del nivel (A1, A2, B, C1, C2, E)
 * @param activa      si está activa (por defecto sí)
 * @param version     versión leída; obligatoria al modificar para detectar cambios concurrentes
 */
public record OposicionPeticion(
		@NotBlank @Size(max = 200) String titulo,
		@Size(max = 10_000) String descripcion,
		@NotBlank @Size(max = 40) String nivel,
		Boolean activa,
		Long version) {
}
