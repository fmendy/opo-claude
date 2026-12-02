package es.oposiciones.examen;

import java.math.BigDecimal;
import java.util.List;

import es.oposiciones.examen.IntentoDtos.PreguntaIntento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO de las plantillas de examen y de los exámenes aleatorios (plan §7.2).
 */
public final class PlantillaDtos {

	/**
	 * Reglas como máximo en una plantilla o examen aleatorio: una por tema permite sortear el
	 * programa de promoción interna del Cuerpo General Administrativo (22 temas).
	 */
	public static final int MAXIMO_REGLAS = 30;

	/** Máximo de preguntas de un examen hecho por un usuario. */
	public static final int MAXIMO_PREGUNTAS = 200;

	private PlantillaDtos() {
	}

	/**
	 * Exactamente uno de los tres ámbitos.
	 *
	 * @param categoriaId  categoría
	 * @param temaId       tema
	 * @param oposicionId  oposición
	 * @param numPreguntas preguntas a sortear
	 * @param personal     sortear de las preguntas propias del usuario: FALLADAS (su última respuesta fue un
	 *                     fallo), DUDOSAS (alguna vez marcó «Dudo») o FLOJAS (de sus tres temas con menos acierto);
	 *                     admite como mucho una oposición como ámbito y no se puede guardar como plantilla
	 */
	public record ReglaPeticion(Long categoriaId, Long temaId, Long oposicionId,
			@NotNull @Min(1) @Max(MAXIMO_PREGUNTAS) Integer numPreguntas, String personal) {

		/**
		 * @param categoriaId  categoría
		 * @param temaId       tema
		 * @param oposicionId  oposición
		 * @param numPreguntas preguntas a sortear
		 */
		public ReglaPeticion(Long categoriaId, Long temaId, Long oposicionId, Integer numPreguntas) {
			this(categoriaId, temaId, oposicionId, numPreguntas, null);
		}
	}

	/**
	 * @param titulo          título
	 * @param descripcion     descripción
	 * @param visibilidad     PRIVADA (por defecto) o PUBLICA
	 * @param aleatoria       si se sortea en cada intento (con {@code reglas}) o es fija (con {@code preguntaIds})
	 * @param preguntaIds     preguntas fijas en orden
	 * @param reglas          reglas del sorteo
	 * @param duracionMinutos tiempo del simulacro (vacío = sin límite)
	 * @param puntosAcierto   puntos por acierto (por defecto 1)
	 * @param puntosFallo     descuento por fallo (por defecto 0)
	 * @param puntosBlanco    descuento por blanco (por defecto 0)
	 * @param version         versión leída (al modificar)
	 * @param empresaId       en el alta: empresa del equipo del usuario; la plantilla es de la empresa
	 *                        (visibilidad EMPRESA), la gestiona su equipo y se asigna a sus grupos
	 */
	public record PlantillaPeticion(
			@NotBlank @Size(max = 300) String titulo,
			@Size(max = 10_000) String descripcion,
			String visibilidad,
			Boolean aleatoria,
			@Size(max = MAXIMO_PREGUNTAS) List<@NotNull Long> preguntaIds,
			@Size(max = MAXIMO_REGLAS) List<@Valid ReglaPeticion> reglas,
			@Min(1) @Max(600) Integer duracionMinutos,
			@DecimalMin("0") BigDecimal puntosAcierto,
			@DecimalMin("0") BigDecimal puntosFallo,
			@DecimalMin("0") BigDecimal puntosBlanco,
			Long version,
			Long empresaId) {
	}

	/**
	 * Examen aleatorio que se empieza en el acto (y, si se pide, se guarda como plantilla).
	 *
	 * @param titulo               título (por defecto «Examen aleatorio»)
	 * @param reglas               reglas del sorteo
	 * @param duracionMinutos      tiempo del simulacro
	 * @param puntosAcierto        puntos por acierto (por defecto 1)
	 * @param puntosFallo          descuento por fallo (por defecto 0)
	 * @param puntosBlanco         descuento por blanco (por defecto 0)
	 * @param modo                 ESTUDIO (por defecto) o SIMULACRO
	 * @param guardarComoPlantilla si se guardan las reglas como plantilla aleatoria
	 * @param visibilidad          visibilidad de esa plantilla
	 */
	public record ExamenAleatorio(@Size(max = 300) String titulo,
			@NotEmpty @Size(max = MAXIMO_REGLAS) List<@Valid ReglaPeticion> reglas,
			@Min(1) @Max(600) Integer duracionMinutos,
			@DecimalMin("0") BigDecimal puntosAcierto,
			@DecimalMin("0") BigDecimal puntosFallo,
			@DecimalMin("0") BigDecimal puntosBlanco,
			String modo, Boolean guardarComoPlantilla, String visibilidad) {
	}

	/**
	 * Guarda las preguntas de un intento como plantilla fija.
	 *
	 * @param titulo      título
	 * @param visibilidad PRIVADA (por defecto) o PUBLICA
	 */
	public record GuardarComoPlantilla(@NotBlank @Size(max = 300) String titulo, String visibilidad) {
	}

	/**
	 * @param categoriaId  categoría
	 * @param temaId       tema
	 * @param oposicionId  oposición
	 * @param ambito       nombre de la categoría, tema u oposición
	 * @param numPreguntas preguntas a sortear
	 * @param disponibles  preguntas que hay ahora en ese ámbito
	 */
	public record ReglaDto(Long categoriaId, Long temaId, Long oposicionId, String ambito, int numPreguntas,
			int disponibles) {
	}

	/**
	 * @param preguntaId pregunta
	 * @param tipo       TEST o DESARROLLO
	 * @param enunciado  enunciado de la versión actual
	 * @param disponible si se puede usar (no está retirada ni eliminada)
	 */
	public record PreguntaPlantilla(Long preguntaId, String tipo, String enunciado, boolean disponible) {
	}

	/**
	 * @param id              id
	 * @param titulo          título
	 * @param autorId         autor
	 * @param visibilidad     PRIVADA o PUBLICA
	 * @param aleatoria       si se sortea en cada intento
	 * @param numPreguntas    preguntas
	 * @param duracionMinutos tiempo
	 * @param propia          si es del usuario actual
	 */
	public record PlantillaResumen(Long id, String titulo, Long autorId, String visibilidad, boolean aleatoria,
			int numPreguntas, Integer duracionMinutos, boolean propia) {
	}

	/**
	 * @param resumen       datos principales
	 * @param descripcion   descripción
	 * @param puntosAcierto puntos por acierto
	 * @param puntosFallo   descuento por fallo
	 * @param puntosBlanco  descuento por blanco
	 * @param reglas        reglas (aleatoria)
	 * @param preguntas     preguntas (fija)
	 * @param version       versión
	 */
	public record PlantillaDto(PlantillaResumen resumen, String descripcion, BigDecimal puntosAcierto,
			BigDecimal puntosFallo, BigDecimal puntosBlanco, List<ReglaDto> reglas, List<PreguntaPlantilla> preguntas,
			Long version) {
	}

	/**
	 * Plantilla lista para hacerla sin sesión (si es aleatoria, cada petición sortea de nuevo).
	 *
	 * @param plantilla configuración
	 * @param preguntas preguntas sin solución
	 */
	public record PlantillaParaHacer(PlantillaDto plantilla, List<PreguntaIntento> preguntas) {
	}

	/**
	 * @param orden      posición mostrada
	 * @param preguntaId pregunta
	 * @param versionId  versión mostrada
	 * @param opcionId   opción elegida ({@code null} = en blanco)
	 */
	public record RespuestaLibre(@NotNull Integer orden, @NotNull Long preguntaId, @NotNull Long versionId,
			Long opcionId) {
	}

	/**
	 * @param respuestas todas las preguntas mostradas, también las que quedaron en blanco
	 */
	public record CorreccionPlantilla(@NotNull @Size(max = MAXIMO_PREGUNTAS) List<@Valid RespuestaLibre> respuestas) {
	}
}
