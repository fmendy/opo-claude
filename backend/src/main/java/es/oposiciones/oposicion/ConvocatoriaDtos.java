package es.oposiciones.oposicion;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO de entrada y salida de convocatorias.
 */
public final class ConvocatoriaDtos {

	private ConvocatoriaDtos() {
	}

	/** Expresión de URL admitida: solo http y https (evita {@code javascript:} y similares). */
	static final String URL = "^https?://\\S+$";

	/**
	 * Convocatoria en un listado.
	 *
	 * @param id                id
	 * @param oposicionId       oposición
	 * @param titulo            título
	 * @param fechaConvocatoria fecha de publicación
	 * @param plazasConvocadas  plazas
	 * @param promocionInterna  si es de promoción interna
	 * @param inicioSolicitud   primer día del plazo de solicitud ({@code null}: no se conoce)
	 * @param finSolicitud      último día del plazo, incluido ({@code null}: no se conoce)
	 */
	public record ConvocatoriaResumen(Long id, Long oposicionId, String titulo, LocalDate fechaConvocatoria,
			Integer plazasConvocadas, boolean promocionInterna, LocalDate inicioSolicitud, LocalDate finSolicitud) {
	}

	/**
	 * Convocatoria completa.
	 *
	 * @param id                 id
	 * @param oposicionId        oposición
	 * @param oposicionTitulo    título de la oposición
	 * @param titulo             título
	 * @param fechaConvocatoria  fecha de publicación
	 * @param enlaceBoe          enlace al BOE
	 * @param plazasConvocadas   plazas
	 * @param plazasDiscapacidad plazas reservadas a discapacidad
	 * @param promocionInterna   si es de promoción interna
	 * @param inicioSolicitud    primer día del plazo de solicitud ({@code null}: no se conoce)
	 * @param finSolicitud       último día del plazo, incluido ({@code null}: no se conoce)
	 * @param enlaces            enlaces de interés
	 * @param datos              datos de interés
	 * @param programa           programa oficial tema a tema, tal como se publica (vacío si no se ha cargado)
	 * @param version            versión para concurrencia optimista
	 */
	public record ConvocatoriaDto(Long id, Long oposicionId, String oposicionTitulo, String titulo,
			LocalDate fechaConvocatoria, String enlaceBoe, Integer plazasConvocadas, Integer plazasDiscapacidad,
			boolean promocionInterna, LocalDate inicioSolicitud, LocalDate finSolicitud, List<EnlaceDto> enlaces,
			List<DatoDto> datos, List<PuntoPrograma> programa, Long version) {
	}

	/**
	 * @param titulo     texto
	 * @param url        dirección
	 * @param tipo       código de tipo
	 * @param tipoNombre nombre del tipo
	 */
	public record EnlaceDto(String titulo, String url, String tipo, String tipoNombre) {
	}

	/**
	 * @param tipo       código de tipo
	 * @param tipoNombre nombre del tipo
	 * @param valor      valor
	 */
	public record DatoDto(String tipo, String tipoNombre, String valor) {
	}

	/**
	 * Alta o modificación de una convocatoria; enlaces y datos se sustituyen completos.
	 *
	 * @param oposicionId        oposición (solo en el alta; se ignora al modificar)
	 * @param titulo             título
	 * @param fechaConvocatoria  fecha de publicación
	 * @param enlaceBoe          enlace al BOE
	 * @param plazasConvocadas   plazas
	 * @param plazasDiscapacidad plazas reservadas a discapacidad
	 * @param promocionInterna   si es de promoción interna (por defecto no)
	 * @param inicioSolicitud    primer día del plazo de solicitud
	 * @param finSolicitud       último día del plazo de solicitud, incluido
	 * @param enlaces            enlaces de interés
	 * @param datos              datos de interés
	 * @param programa           programa oficial; si falta ({@code null}) se deja el que tenga
	 * @param version            versión leída (obligatoria al modificar)
	 */
	public record ConvocatoriaPeticion(
			Long oposicionId,
			@NotBlank @Size(max = 300) String titulo,
			LocalDate fechaConvocatoria,
			@Size(max = 500) @Pattern(regexp = URL, message = "debe ser una URL http o https") String enlaceBoe,
			@Min(0) Integer plazasConvocadas,
			@Min(0) Integer plazasDiscapacidad,
			Boolean promocionInterna,
			LocalDate inicioSolicitud,
			LocalDate finSolicitud,
			@Size(max = 30) List<@Valid EnlacePeticion> enlaces,
			@Size(max = 30) List<@Valid DatoPeticion> datos,
			@Size(max = 200) List<@Valid PuntoPrograma> programa,
			Long version) {
	}

	/**
	 * @param titulo texto del enlace
	 * @param url    dirección http o https
	 * @param tipo   código de {@code cat_tipo_enlace}
	 */
	public record EnlacePeticion(
			@NotBlank @Size(max = 200) String titulo,
			@NotBlank @Size(max = 500) @Pattern(regexp = URL, message = "debe ser una URL http o https") String url,
			@NotBlank String tipo) {
	}

	/**
	 * @param tipo  código de {@code cat_tipo_dato_convocatoria}
	 * @param valor valor
	 */
	public record DatoPeticion(@NotBlank String tipo, @NotNull @NotBlank @Size(max = 5000) String valor) {
	}

	/**
	 * Tema del programa oficial de una convocatoria (entrada y salida).
	 *
	 * @param bloque bloque o parte del programa (opcional)
	 * @param numero número del tema en el programa
	 * @param titulo  título oficial del tema
	 * @param temaIds ids de los temas del temario base de la oposición que lo cubren (opcional)
	 */
	public record PuntoPrograma(@Size(max = 300) String bloque, @NotBlank @Size(max = 20) String numero,
			@NotBlank @Size(max = 5000) String titulo, @Size(max = 50) List<Long> temaIds) {
	}
}
