package es.oposiciones.examen;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import es.oposiciones.examen.ExamenDtos.SeccionDto;
import es.oposiciones.pregunta.PracticaDtos.OpcionPractica;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO de los intentos de examen (plan §7.2). La solución de una pregunta solo viaja después
 * de corregir el intento o, en modo estudio, de comprobar esa pregunta.
 */
public final class IntentoDtos {

	private IntentoDtos() {
	}

	/**
	 * Exactamente uno de los dos: examen oficial o plantilla.
	 *
	 * @param examenOficialId examen oficial publicado
	 * @param plantillaId     plantilla pública o propia
	 * @param modo            ESTUDIO (por defecto) o SIMULACRO
	 */
	public record IniciarIntento(Long examenOficialId, Long plantillaId, String modo) {
	}

	/**
	 * @param modo ESTUDIO o SIMULACRO (por defecto SIMULACRO)
	 */
	public record PeticionSimulacro(String modo) {
	}

	/**
	 * @param orden    posición de la pregunta en el intento
	 * @param opcionId opción elegida ({@code null} = dejarla en blanco)
	 * @param dudosa   si el usuario duda de ella ({@code null} = no cambia)
	 */
	public record RespuestaPeticion(@NotNull Integer orden, Long opcionId, Boolean dudosa) {
	}

	/**
	 * Guardado automático: solo cambian las preguntas enviadas.
	 *
	 * @param respuestas        respuestas que cambian
	 * @param supuestosElegidos secciones optativas elegidas ({@code null} = no cambian)
	 */
	public record GuardarRespuestas(@Size(max = 300) List<@Valid RespuestaPeticion> respuestas,
			@Size(max = 30) List<Long> supuestosElegidos) {
	}

	/**
	 * @param opcionId opción elegida ({@code null} = la que ya está guardada)
	 * @param dudosa   si el usuario duda de ella ({@code null} = la marca guardada)
	 */
	public record Comprobar(Long opcionId, Boolean dudosa) {
	}

	/**
	 * @param respondidas preguntas con respuesta
	 * @param total       preguntas del intento
	 * @param guardado    instante del guardado
	 */
	public record EstadoGuardado(int respondidas, int total, Instant guardado) {
	}

	/**
	 * @param opcionCorrectaId opción correcta ({@code null} en desarrollo)
	 * @param acierto          si acertó ({@code null} si no se evalúa o es de desarrollo)
	 * @param explicacion      explicación
	 * @param fundamentos      fundamento legal
	 */
	public record Solucion(Long opcionCorrectaId, Boolean acierto, String explicacion, List<FundamentoDto> fundamentos) {
	}

	/**
	 * @param orden           posición
	 * @param numeroOriginal  número en el cuestionario oficial
	 * @param seccionId       sección del examen
	 * @param preguntaId      pregunta
	 * @param versionId       versión mostrada
	 * @param tipo            TEST o DESARROLLO
	 * @param enunciado       enunciado
	 * @param opciones        opciones en el orden que debe verse
	 * @param opcionElegidaId respuesta guardada
	 * @param comprobada      en estudio: ya se vio la solución
	 * @param solucion        solución (solo tras comprobar o corregir)
	 * @param obsoleta        basada en normativa no vigente (solo sale en su examen oficial)
	 * @param motivoObsoleta  por qué está obsoleta
	 */
	public record PreguntaIntento(int orden, String numeroOriginal, Long seccionId, Long preguntaId, Long versionId,
			String tipo, String enunciado, List<OpcionPractica> opciones, Long opcionElegidaId, boolean comprobada,
			Solucion solucion, boolean obsoleta, String motivoObsoleta) {

		/**
		 * Toma el aviso de obsolescencia de la pregunta.
		 *
		 * @param orden           posición
		 * @param numeroOriginal  número en el cuestionario oficial
		 * @param seccionId       sección del examen
		 * @param preguntaId      pregunta
		 * @param versionId       versión mostrada
		 * @param tipo            TEST o DESARROLLO
		 * @param enunciado       enunciado
		 * @param opciones        opciones en el orden que debe verse
		 * @param opcionElegidaId respuesta guardada
		 * @param comprobada      en estudio: ya se vio la solución
		 * @param solucion        solución
		 * @param pregunta        pregunta de la que se lee si está obsoleta
		 */
		public PreguntaIntento(int orden, String numeroOriginal, Long seccionId, Long preguntaId, Long versionId,
				String tipo, String enunciado, List<OpcionPractica> opciones, Long opcionElegidaId, boolean comprobada,
				Solucion solucion, es.oposiciones.pregunta.Pregunta pregunta) {
			this(orden, numeroOriginal, seccionId, preguntaId, versionId, tipo, enunciado, opciones, opcionElegidaId,
					comprobada, solucion, pregunta.isObsoleta(), pregunta.getMotivoObsoleta());
		}
	}

	/**
	 * @param seccionId id de la sección
	 * @param titulo    título
	 * @param evaluada  si cuenta para la nota (obligatoria o supuesto elegido)
	 * @param aciertos  aciertos
	 * @param fallos    fallos
	 * @param blancos   en blanco
	 * @param nota       nota de la sección
	 * @param notaMinima nota mínima publicada para superar esta parte ({@code null} si no se exige)
	 * @param superada   si alcanza esa nota ({@code null} sin nota mínima o si no se evalúa)
	 */
	public record ResultadoSeccion(Long seccionId, String titulo, boolean evaluada, int aciertos, int fallos,
			int blancos, BigDecimal nota, BigDecimal notaMinima, Boolean superada) {
	}

	/**
	 * @param aciertos       aciertos
	 * @param fallos         fallos
	 * @param blancos        en blanco
	 * @param nota           aciertos·p_acierto − fallos·p_fallo − blancos·p_blanco
	 * @param notaMaxima     nota con todo acertado
	 * @param tiempoUsadoSeg segundos empleados ({@code null} sin intento guardado)
	 * @param secciones      desglose por sección
	 * @param notaMinima     nota mínima publicada para superar el ejercicio completo ({@code null} si no hay)
	 * @param superado       si con esta nota se habría superado el ejercicio según las notas mínimas
	 *                       publicadas (del examen y de cada parte evaluada); {@code null} si no hay ninguna
	 */
	public record Resultado(int aciertos, int fallos, int blancos, BigDecimal nota, BigDecimal notaMaxima,
			Integer tiempoUsadoSeg, List<ResultadoSeccion> secciones, BigDecimal notaMinima, Boolean superado) {
	}

	/**
	 * @param id                 intento
	 * @param examenOficialId    examen oficial
	 * @param plantillaId        plantilla
	 * @param titulo             título del examen
	 * @param modo               ESTUDIO o SIMULACRO
	 * @param estado             EN_CURSO, FINALIZADO o ABANDONADO
	 * @param fechaInicio        inicio
	 * @param fechaLimite        fin del tiempo (simulacro)
	 * @param fechaFin           corrección o abandono
	 * @param segundosRestantes  tiempo que queda (simulacro en curso)
	 * @param duracionMinutos    tiempo disponible
	 * @param puntosAcierto      puntos por acierto
	 * @param puntosFallo        descuento por fallo
	 * @param puntosBlanco       descuento por blanco
	 * @param supuestosAResolver optativas que hay que resolver
	 * @param supuestosElegidos  optativas elegidas
	 * @param secciones          secciones del examen
	 * @param preguntas          preguntas en orden
	 * @param resultado          resultado (al corregir)
	 * @param dudosas            orden de las preguntas marcadas como dudosas
	 * @param analisisDudas      al corregir, qué pasó con las dudosas ({@code null} si no hay ninguna evaluada)
	 */
	public record IntentoDto(Long id, Long examenOficialId, Long plantillaId, String titulo, String modo, String estado,
			Instant fechaInicio, Instant fechaLimite, Instant fechaFin, Long segundosRestantes, Integer duracionMinutos,
			BigDecimal puntosAcierto, BigDecimal puntosFallo, BigDecimal puntosBlanco, Integer supuestosAResolver,
			List<Long> supuestosElegidos, List<SeccionDto> secciones, List<PreguntaIntento> preguntas,
			Resultado resultado, List<Integer> dudosas, AnalisisDudas analisisDudas) {
	}

	/**
	 * Las preguntas que el usuario marcó como dudosas y contestó, entre las que cuentan para la nota.
	 *
	 * @param dudosas        contestadas con la marca «Dudo»
	 * @param acertadas      de ellas, acertadas
	 * @param falladas       de ellas, falladas
	 * @param notaSinDudosas nota que habría sacado dejándolas en blanco
	 */
	public record AnalisisDudas(int dudosas, int acertadas, int falladas, BigDecimal notaSinDudosas) {
	}

	/**
	 * @param id              intento
	 * @param examenOficialId examen oficial
	 * @param plantillaId     plantilla
	 * @param titulo          título del examen
	 * @param oposicionTitulo oposición del examen
	 * @param modo            modo
	 * @param estado          estado
	 * @param fechaInicio     inicio
	 * @param fechaLimite     fin del tiempo (simulacro)
	 * @param fechaFin        corrección o abandono
	 * @param respondidas     preguntas con respuesta
	 * @param total           preguntas
	 * @param nota            nota (al corregir)
	 * @param notaMaxima      nota máxima (al corregir)
	 */
	public record IntentoResumen(Long id, Long examenOficialId, Long plantillaId, String titulo, String oposicionTitulo, String modo,
			String estado, Instant fechaInicio, Instant fechaLimite, Instant fechaFin, int respondidas, int total,
			BigDecimal nota, BigDecimal notaMaxima) {
	}

	/**
	 * Examen listo para hacerlo sin sesión: el intento vive en el navegador.
	 *
	 * @param examen    configuración y secciones
	 * @param preguntas preguntas en orden, sin solución
	 */
	public record ExamenParaHacer(ExamenDtos.ExamenOficialDto examen, List<PreguntaIntento> preguntas) {
	}

	/**
	 * @param orden     posición
	 * @param versionId versión que se mostró
	 * @param opcionId  opción elegida ({@code null} = en blanco)
	 */
	public record RespuestaAnonima(@NotNull Integer orden, @NotNull Long versionId, Long opcionId) {
	}

	/**
	 * @param respuestas        respuestas
	 * @param supuestosElegidos secciones optativas elegidas (si faltan, las más respondidas)
	 */
	public record CorreccionAnonima(@NotNull @Size(max = 300) List<@Valid RespuestaAnonima> respuestas,
			@Size(max = 30) List<Long> supuestosElegidos) {
	}

	/**
	 * @param resultado         nota y desglose
	 * @param supuestosElegidos optativas evaluadas
	 * @param preguntas         preguntas con la respuesta enviada y su solución
	 */
	public record ResultadoAnonimo(Resultado resultado, List<Long> supuestosElegidos, List<PreguntaIntento> preguntas) {
	}
}
