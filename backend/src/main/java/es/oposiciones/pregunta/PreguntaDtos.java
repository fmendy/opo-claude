package es.oposiciones.pregunta;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO de entrada y salida de preguntas (vista del autor y de administración).
 */
public final class PreguntaDtos {

	private PreguntaDtos() {
	}

	/**
	 * Alta o modificación de una pregunta. Cambiar enunciado, explicación, opciones o
	 * fundamento crea una versión nueva; el resto se modifica en la pregunta.
	 *
	 * @param tipo          TEST (por defecto) o DESARROLLO; no se puede cambiar después
	 * @param enunciado     enunciado en Markdown limitado
	 * @param explicacion   explicación de la respuesta
	 * @param opciones      opciones en orden de redacción (2 a 6 en test; ninguna en desarrollo)
	 * @param categoriaIds  categorías
	 * @param temaIds       temas (de ellos se deduce la oposición)
	 * @param origen        OFICIAL, PROPIA (por defecto), ACADEMIA, LIBRO u OTRO
	 * @param detalleOrigen detalle de la fuente
	 * @param fundamentos   fundamento legal
	 * @param publicar      en el alta: si se publica ya (ACTIVA) o queda en borrador
	 * @param version       versión leída de la pregunta (obligatoria al modificar)
	 * @param soloEnExamen  depende del contexto de un examen y no sale en la práctica aleatoria
	 * @param empresaId     en el alta: empresa (del equipo del usuario) a la que pertenece y cuyo
	 *                      equipo la gestiona. No se puede cambiar después
	 * @param visibilidad   en el alta de una pregunta de empresa: EMPRESA (por defecto; solo la ven
	 *                      su equipo y los alumnos de sus grupos) o PUBLICA (la ve todo el mundo)
	 */
	public record PreguntaPeticion(
			String tipo,
			@NotBlank @Size(min = 10, max = 4000) String enunciado,
			@Size(max = 8000) String explicacion,
			@Size(max = 6) List<@Valid OpcionPeticion> opciones,
			@Size(max = 20) Set<Long> categoriaIds,
			@Size(max = 20) Set<Long> temaIds,
			String origen,
			@Size(max = 500) String detalleOrigen,
			@Size(max = 10) List<@Valid FundamentoPeticion> fundamentos,
			Boolean publicar,
			Long version,
			Boolean soloEnExamen,
			Long empresaId,
			String visibilidad) {
	}

	/**
	 * @param visibilidad EMPRESA (solo su equipo y sus alumnos) o PUBLICA (todo el mundo)
	 */
	public record PeticionVisibilidad(@jakarta.validation.constraints.NotBlank String visibilidad) {
	}

	/**
	 * @param texto        texto de la opción
	 * @param correcta     si es la correcta (exactamente una)
	 * @param posicionFija si se muestra siempre al final ("todas las anteriores"...)
	 */
	public record OpcionPeticion(@NotBlank @Size(max = 1000) String texto, Boolean correcta, Boolean posicionFija) {
	}

	/**
	 * @param normaId  norma citada
	 * @param articulo artículo o apartado
	 * @param url      enlace directo al artículo
	 */
	public record FundamentoPeticion(@NotNull Long normaId, @Size(max = 100) String articulo,
			@Size(max = 500) @Pattern(regexp = "^https?://\\S+$", message = "debe ser una URL http o https") String url) {
	}

	/**
	 * Pregunta completa para su autor o un administrador (incluye la respuesta correcta).
	 *
	 * @param id            id
	 * @param tipo          tipo
	 * @param estado        estado
	 * @param visibilidad   visibilidad
	 * @param origen        origen
	 * @param detalleOrigen detalle del origen
	 * @param autorId       autor
	 * @param dificultad    dificultad calculada
	 * @param numeroVersion número de la versión actual
	 * @param enunciado     enunciado
	 * @param explicacion   explicación
	 * @param opciones      opciones en orden de redacción
	 * @param fundamentos   fundamento legal
	 * @param categorias    categorías
	 * @param temas         temas con su oposición
	 * @param version       versión de la pregunta para concurrencia optimista
	 * @param avisos        advertencias para el editor (no impiden guardar)
	 * @param soloEnExamen  depende del contexto de un examen y no sale en la práctica aleatoria
	 * @param revisionVigencia pendiente de revisar porque cambió una norma que cita
	 * @param empresaId     empresa a la que pertenece (null si es de un usuario)
	 * @param obsoleta      basada en normativa no vigente (solo sale en su examen oficial)
	 * @param motivoObsoleta por qué está obsoleta
	 */
	public record PreguntaDetalle(Long id, String tipo, String estado, String visibilidad, String origen,
			String detalleOrigen, Long autorId, String dificultad, int numeroVersion, String enunciado,
			String explicacion, List<OpcionDetalle> opciones, List<FundamentoDto> fundamentos,
			List<Referencia> categorias, List<TemaReferencia> temas, Long version, List<String> avisos, boolean soloEnExamen,
			boolean revisionVigencia, Long empresaId, boolean obsoleta, String motivoObsoleta) {
	}

	/**
	 * @param id           id de la opción (es lo que se envía al responder)
	 * @param orden        orden de redacción
	 * @param texto        texto
	 * @param correcta     si es la correcta
	 * @param posicionFija si va siempre al final
	 */
	public record OpcionDetalle(Long id, int orden, String texto, boolean correcta, boolean posicionFija) {
	}

	/**
	 * @param normaId     norma
	 * @param normaTitulo título de la norma
	 * @param articulo    artículo
	 * @param url         enlace
	 */
	public record FundamentoDto(Long normaId, String normaTitulo, String articulo, String url) {

		/**
		 * @param f fundamento de una versión
		 * @return DTO; sin enlace al artículo, lleva al menos el de la norma completa
		 */
		public static FundamentoDto de(PreguntaFundamento f) {
			return new FundamentoDto(f.getNorma().getId(), f.getNorma().getTitulo(), f.getArticulo(),
					f.getUrl() != null ? f.getUrl() : f.getNorma().getUrl());
		}
	}

	/**
	 * @param id     id
	 * @param nombre nombre
	 */
	public record Referencia(Long id, String nombre) {
	}

	/**
	 * @param id              tema
	 * @param titulo          título del tema
	 * @param oposicionId     oposición deducida
	 * @param oposicionTitulo título de la oposición
	 */
	public record TemaReferencia(Long id, String titulo, Long oposicionId, String oposicionTitulo) {
	}

	/**
	 * Pregunta en un listado.
	 *
	 * @param id                id
	 * @param tipo              tipo
	 * @param estado            estado
	 * @param enunciado         enunciado (recortado)
	 * @param numeroVersion     versión actual
	 * @param dificultad        dificultad
	 * @param fechaModificacion última modificación (o creación)
	 * @param revisionVigencia  pendiente de revisar por un cambio normativo
	 * @param visibilidad       PUBLICA o EMPRESA
	 * @param obsoleta          basada en normativa no vigente
	 */
	public record PreguntaResumen(Long id, String tipo, String estado, String enunciado, int numeroVersion,
			String dificultad, Instant fechaModificacion, boolean revisionVigencia, String visibilidad, boolean obsoleta) {
	}

	/**
	 * Una versión histórica del contenido.
	 *
	 * @param numeroVersion número
	 * @param fecha         fecha de creación de la versión
	 * @param autorCambio   usuario que la creó
	 * @param enunciado     enunciado
	 * @param explicacion   explicación
	 * @param opciones      opciones
	 * @param fundamentos   fundamento legal
	 */
	public record VersionDto(int numeroVersion, Instant fecha, Long autorCambio, String enunciado, String explicacion,
			List<OpcionDetalle> opciones, List<FundamentoDto> fundamentos) {
	}
}
