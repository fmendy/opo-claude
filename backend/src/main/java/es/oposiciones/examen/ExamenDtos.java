package es.oposiciones.examen;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO de los exámenes oficiales (plan §7.2).
 */
public final class ExamenDtos {

	private static final String URL = "^https?://\\S+$";

	private ExamenDtos() {
	}

	/**
	 * @param titulo      «Primera parte», «Supuesto I»...
	 * @param enunciado   enunciado del supuesto o contexto común (tabla)
	 * @param tipo        TEST (por defecto) o DESARROLLO
	 * @param obligatorio si hay que resolverla siempre (por defecto sí)
	 * @param puntosAcierto puntos por acierto de la sección (si falta, los del examen)
	 * @param puntosFallo   puntos que descuenta cada fallo (si falta, los del examen)
	 * @param puntosBlanco  puntos que descuenta cada blanco (si falta, los del examen)
	 * @param notaMinima    nota mínima publicada para superar esta parte (si se exige por separado)
	 */
	public record SeccionPeticion(@NotBlank @Size(max = 200) String titulo, @Size(max = 20_000) String enunciado,
			String tipo, Boolean obligatorio, @DecimalMin("0") BigDecimal puntosAcierto, @DecimalMin("0") BigDecimal puntosFallo,
			@DecimalMin("0") BigDecimal puntosBlanco, @DecimalMin("0") BigDecimal notaMinima) {
	}

	/**
	 * @param convocatoriaId     convocatoria (solo al crear)
	 * @param titulo             título
	 * @param descripcion        notas (anuladas, reservas, fuente)
	 * @param tipo               TEST, DESARROLLO o MIXTO
	 * @param fecha              fecha del ejercicio
	 * @param duracionMinutos    tiempo oficial
	 * @param puntosAcierto      puntos por acierto
	 * @param puntosFallo        descuento por fallo
	 * @param puntosBlanco       descuento por blanco
	 * @param notaMinima         nota mínima publicada para superar el ejercicio (vacía si no se conoce)
	 * @param supuestosAResolver secciones optativas que hay que resolver
	 * @param barajarOpciones    si se barajan las opciones (por defecto no: orden oficial)
	 * @param enlaceCuestionario PDF original
	 * @param enlacePlantilla    plantilla oficial de respuestas
	 * @param publicado          si lo ven los usuarios
	 * @param secciones          partes y supuestos, en orden (se sustituyen al modificar)
	 * @param version            versión leída (al modificar)
	 */
	public record ExamenOficialPeticion(
			Long convocatoriaId,
			@NotBlank @Size(max = 300) String titulo,
			@Size(max = 10_000) String descripcion,
			String tipo,
			LocalDate fecha,
			@Min(1) Integer duracionMinutos,
			@NotNull @DecimalMin("0") BigDecimal puntosAcierto,
			@NotNull @DecimalMin("0") BigDecimal puntosFallo,
			@NotNull @DecimalMin("0") BigDecimal puntosBlanco,
			@DecimalMin("0") BigDecimal notaMinima,
			@Min(1) Integer supuestosAResolver,
			Boolean barajarOpciones,
			@Size(max = 500) @Pattern(regexp = URL) String enlaceCuestionario,
			@Size(max = 500) @Pattern(regexp = URL) String enlacePlantilla,
			Boolean publicado,
			@Size(max = 30) List<@Valid SeccionPeticion> secciones,
			Long version) {
	}

	/**
	 * @param preguntaId     pregunta
	 * @param seccion        número de la sección (o {@code null})
	 * @param numeroOriginal número en el cuestionario oficial
	 */
	public record PreguntaAsignada(@NotNull Long preguntaId, Integer seccion, @Size(max = 20) String numeroOriginal) {
	}

	/**
	 * @param preguntas preguntas en orden (sustituyen a las actuales)
	 * @param version   versión leída del examen
	 */
	/**
	 * Enunciado y puntuación propia de una sección (para poner al día un examen ya creado sin tocar lo demás).
	 *
	 * @param numero        sección (su orden en el examen)
	 * @param enunciado     enunciado de la sección
	 * @param puntosAcierto puntos por acierto ({@code null}: los del examen)
	 * @param puntosFallo   puntos por fallo ({@code null}: los del examen)
	 * @param puntosBlanco  puntos por blanco ({@code null}: los del examen)
	 * @param notaMinima    nota mínima de la sección ({@code null}: no se exige por separado)
	 */
	public record PuntuacionSeccion(int numero, String enunciado, BigDecimal puntosAcierto, BigDecimal puntosFallo,
			BigDecimal puntosBlanco, BigDecimal notaMinima) {
	}

	public record AsignacionPreguntas(@NotNull @Size(max = 300) List<@Valid PreguntaAsignada> preguntas, Long version) {
	}

	/**
	 * @param id           id
	 * @param numero       orden
	 * @param titulo       título
	 * @param enunciado    enunciado o contexto común
	 * @param tipo         TEST o DESARROLLO
	 * @param obligatorio  si es obligatoria
	 * @param numPreguntas preguntas de la sección
	 * @param puntosAcierto puntos por acierto propios de la sección ({@code null}: los del examen)
	 * @param puntosFallo   puntos por fallo propios ({@code null}: los del examen)
	 * @param puntosBlanco  puntos por blanco propios ({@code null}: los del examen)
	 * @param notaMinima    nota mínima publicada para superar la sección ({@code null}: no se exige)
	 */
	public record SeccionDto(Long id, int numero, String titulo, String enunciado, String tipo, boolean obligatorio,
			int numPreguntas, BigDecimal puntosAcierto, BigDecimal puntosFallo, BigDecimal puntosBlanco,
			BigDecimal notaMinima) {
	}

	/**
	 * @param id                 id
	 * @param titulo             título
	 * @param convocatoriaId     convocatoria
	 * @param convocatoriaTitulo título de la convocatoria
	 * @param oposicionId        oposición
	 * @param oposicionTitulo    título de la oposición
	 * @param fecha              fecha
	 * @param duracionMinutos    tiempo oficial
	 * @param numPreguntas       preguntas
	 * @param tipo               tipo
	 * @param publicado          si está publicado
	 */
	public record ExamenOficialResumen(Long id, String titulo, Long convocatoriaId, String convocatoriaTitulo,
			Long oposicionId, String oposicionTitulo, LocalDate fecha, Integer duracionMinutos, int numPreguntas,
			String tipo, boolean publicado) {
	}

	/**
	 * @param resumen            datos principales
	 * @param descripcion        notas
	 * @param puntosAcierto      puntos por acierto
	 * @param puntosFallo        descuento por fallo
	 * @param puntosBlanco       descuento por blanco
	 * @param notaMinima         nota mínima publicada para superar el ejercicio ({@code null}: no se conoce)
	 * @param supuestosAResolver optativas que hay que resolver
	 * @param barajarOpciones    si se barajan las opciones
	 * @param enlaceCuestionario PDF original
	 * @param enlacePlantilla    plantilla oficial
	 * @param secciones          secciones
	 * @param version            versión
	 */
	public record ExamenOficialDto(ExamenOficialResumen resumen, String descripcion, BigDecimal puntosAcierto,
			BigDecimal puntosFallo, BigDecimal puntosBlanco, BigDecimal notaMinima, Integer supuestosAResolver,
			boolean barajarOpciones,
			String enlaceCuestionario, String enlacePlantilla, List<SeccionDto> secciones, Long version) {
	}

	/**
	 * Pregunta asignada a un examen, vista desde administración.
	 *
	 * @param numeroOrden    posición
	 * @param numeroOriginal número en el cuestionario oficial
	 * @param seccion        número de la sección
	 * @param preguntaId     pregunta
	 * @param enunciado      enunciado de la versión actual
	 * @param estado         estado de la pregunta
	 */
	public record PreguntaDeExamen(int numeroOrden, String numeroOriginal, Integer seccion, Long preguntaId,
			String enunciado, String estado) {
	}
}
