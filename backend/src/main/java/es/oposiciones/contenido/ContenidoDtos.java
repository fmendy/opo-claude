package es.oposiciones.contenido;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO de entrada y salida del módulo de contenido.
 */
public final class ContenidoDtos {

	private ContenidoDtos() {
	}

	private static final String URL = "^https?://\\S+$";

	/**
	 * @param id          id
	 * @param oposicionId oposición
	 * @param titulo      título
	 * @param descripcion descripción
	 * @param orden       posición en el temario base
	 * @param version     versión para concurrencia optimista
	 */
	public record TemaDto(Long id, Long oposicionId, String titulo, String descripcion, int orden, Long version) {
	}

	/**
	 * @param oposicionId oposición (solo en el alta)
	 * @param titulo      título
	 * @param descripcion descripción
	 * @param orden       posición en el temario base (por defecto 0)
	 * @param version     versión leída (obligatoria al modificar)
	 */
	public record TemaPeticion(Long oposicionId, @NotBlank @Size(max = 300) String titulo,
			@Size(max = 10_000) String descripcion, @Min(0) Integer orden, Long version) {
	}

	/**
	 * Tema dentro del temario de una convocatoria.
	 *
	 * @param numero numero del tema en la convocatoria
	 * @param temaId tema del temario base
	 * @param titulo título del tema
	 */
	public record TemaConvocatoriaDto(int numero, Long temaId, String titulo) {
	}

	/**
	 * Temario completo de una convocatoria (sustituye al anterior).
	 *
	 * @param temas temas con su número
	 */
	public record TemarioPeticion(@NotNull @Size(max = 500) List<@Valid TemaNumerado> temas) {
	}

	/**
	 * @param temaId tema del temario base de la misma oposición
	 * @param numero número del tema en la convocatoria (único)
	 */
	public record TemaNumerado(@NotNull Long temaId, @NotNull @Min(1) Integer numero) {
	}

	/**
	 * @param id          id
	 * @param nombre      nombre
	 * @param descripcion descripción
	 * @param temaIds     temas relacionados (para sugerir y filtrar)
	 * @param version     versión para concurrencia optimista
	 * @param empresaId   empresa propietaria (null = global)
	 */
	public record CategoriaDto(Long id, String nombre, String descripcion, Set<Long> temaIds, Long version,
			Long empresaId) {
	}

	/**
	 * @param nombre      nombre (único entre las globales)
	 * @param descripcion descripción
	 * @param temaIds     temas relacionados
	 * @param version     versión leída (obligatoria al modificar)
	 */
	public record CategoriaPeticion(@NotBlank @Size(max = 150) String nombre, @Size(max = 5000) String descripcion,
			@Size(max = 200) Set<Long> temaIds, Long version) {
	}

	/**
	 * @param id                  id
	 * @param titulo              título
	 * @param identificadorBoe    identificador BOE
	 * @param url                 enlace al texto
	 * @param vigente             si está vigente
	 * @param fechaUltimaRevision última comprobación de vigencia
	 * @param version             versión para concurrencia optimista
	 */
	public record NormaDto(Long id, String titulo, String identificadorBoe, String url, boolean vigente,
			LocalDate fechaUltimaRevision, LocalDate fechaUltimaModificacion, Long version) {
	}

	/**
	 * @param titulo              título
	 * @param identificadorBoe    identificador BOE, p. ej. BOE-A-1978-31229
	 * @param url                 enlace al texto consolidado
	 * @param vigente             si está vigente (por defecto sí)
	 * @param fechaUltimaRevision última comprobación de vigencia
	 * @param version             versión leída (obligatoria al modificar)
	 */
	public record NormaPeticion(@NotBlank @Size(max = 400) String titulo,
			@Size(max = 40) @Pattern(regexp = "^[A-Z]{2,5}-[A-Z]-\\d{4}-\\d{1,6}$",
					message = "debe tener el formato BOE-A-AAAA-NNNNN") String identificadorBoe,
			@Size(max = 500) @Pattern(regexp = URL, message = "debe ser una URL http o https") String url,
			Boolean vigente, LocalDate fechaUltimaRevision, Long version) {
	}
}
