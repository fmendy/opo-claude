package es.oposiciones.estudio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * DTO de las estadísticas del usuario (plan §7.3). Los porcentajes son aciertos entre
 * respuestas totales (las en blanco cuentan como no acertadas), con un decimal.
 */
public final class EstadisticasDtos {

	private EstadisticasDtos() {
	}

	/**
	 * Agrupación temporal de la evolución.
	 */
	public enum Agrupacion {
		/** Un punto por día. */
		DIA,
		/** Un punto por semana (empieza en lunes). */
		SEMANA,
		/** Un punto por mes. */
		MES
	}

	/**
	 * Cifras de un conjunto de respuestas.
	 *
	 * @param respuestas        total de respuestas
	 * @param aciertos          acertadas
	 * @param fallos            falladas
	 * @param blancos           en blanco
	 * @param porcentajeAcierto aciertos / respuestas × 100 ({@code null} sin respuestas)
	 * @param tiempoMedioMs     tiempo medio por respuesta ({@code null} si no se midió)
	 */
	public record Cifras(long respuestas, long aciertos, long fallos, long blancos, Double porcentajeAcierto,
			Long tiempoMedioMs) {
	}

	/**
	 * Porcentaje de acierto de todos los usuarios sobre el mismo alcance. Solo se calcula
	 * cuando han respondido suficientes usuarios distintos, para no revelar el resultado de
	 * nadie en concreto.
	 *
	 * @param porcentajeAcierto porcentaje de todos los usuarios
	 * @param usuarios          usuarios distintos que han respondido
	 */
	public record Media(double porcentajeAcierto, long usuarios) {
	}

	/**
	 * Resumen general del usuario.
	 *
	 * @param cifras             cifras del usuario
	 * @param preguntasDistintas preguntas diferentes respondidas
	 * @param media              media de todos los usuarios ({@code null} si no hay bastantes)
	 */
	public record Resumen(Cifras cifras, long preguntasDistintas, Media media) {
	}

	/**
	 * Cifras de una categoría, tema u oposición.
	 *
	 * @param id          id del grupo
	 * @param nombre      nombre o título
	 * @param oposicionId oposición del tema (solo en los temas)
	 * @param cifras      cifras del usuario
	 * @param media       media de todos los usuarios ({@code null} si no hay bastantes)
	 */
	public record Grupo(long id, String nombre, Long oposicionId, Cifras cifras, Media media) {
	}

	/**
	 * Un punto de la evolución temporal.
	 *
	 * @param inicio primer día del periodo, en la zona horaria pedida
	 * @param cifras cifras del periodo
	 */
	public record Punto(LocalDate inicio, Cifras cifras) {
	}

	/**
	 * Evolución temporal, con los periodos sin respuestas incluidos (a cero).
	 *
	 * @param agrupacion agrupación usada
	 * @param zona       zona horaria usada para cortar los días
	 * @param puntos     periodos en orden cronológico
	 */
	public record Evolucion(Agrupacion agrupacion, String zona, List<Punto> puntos) {
	}

	/** Qué le conviene hacer al usuario con las preguntas de las que duda. */
	public enum Recomendacion {
		/** Cuando duda acierta más que el umbral: le compensa contestar. */
		CONTESTAR,
		/** Cuando duda acierta como mucho el umbral: le compensa dejarlas en blanco. */
		DEJAR_EN_BLANCO,
		/** Aún no hay bastantes respuestas dudosas para recomendar nada. */
		POCOS_DATOS
	}

	/**
	 * @param respuestas        respuestas contestadas (sin las en blanco)
	 * @param aciertos          de ellas, acertadas
	 * @param porcentajeAcierto aciertos entre respuestas, con un decimal ({@code null} sin respuestas)
	 */
	public record Calibracion(long respuestas, long aciertos, Double porcentajeAcierto) {
	}

	/**
	 * Puntuación del ejercicio oficial más reciente de la oposición, con la que se decide si compensa
	 * arriesgar.
	 *
	 * @param examen        título del ejercicio
	 * @param puntosAcierto puntos por acierto
	 * @param puntosFallo   descuento por fallo
	 * @param puntosBlanco  descuento por blanco
	 * @param umbral        porcentaje de acierto a partir del cual contestar suma más que dejar en blanco
	 */
	public record PuntuacionReferencia(String examen, BigDecimal puntosAcierto, BigDecimal puntosFallo,
			BigDecimal puntosBlanco, double umbral) {
	}

	/**
	 * Cuánto acierta el usuario cuando está seguro y cuando marca «Dudo». Solo cuentan las respuestas
	 * contestadas desde que existe la marca.
	 *
	 * @param seguras       contestadas sin la marca
	 * @param dudosas       contestadas con la marca
	 * @param puntuacion    puntuación de referencia ({@code null} sin oposición o sin ejercicio oficial)
	 * @param recomendacion qué le compensa con esa puntuación ({@code null} sin puntuación de referencia)
	 * @param minimoDudosas respuestas dudosas necesarias para recomendar
	 */
	public record Seguridad(Calibracion seguras, Calibracion dudosas, PuntuacionReferencia puntuacion,
			Recomendacion recomendacion, int minimoDudosas) {
	}
}
