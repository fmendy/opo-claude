package es.oposiciones.estudio;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Repetición espaciada tipo Leitner con ajuste SM-2 (plan §7.5). Cinco cajas con
 * intervalos base de 1, 3, 7, 14 y 30 días: un fallo devuelve la pregunta a la caja 1 y un
 * acierto la sube una caja. La facilidad (SM-2) estira o encoge el intervalo de cada
 * pregunta: sube 0,10 con cada acierto y baja 0,20 con cada fallo, entre 1,30 y 3,00. En la
 * caja 5, cada acierto multiplica el intervalo anterior por la facilidad, hasta un año. Un
 * acierto dudoso (el usuario marcó «Dudo») no sube de caja ni cambia la facilidad: vuelve a salir
 * con el intervalo base de su caja, porque pudo ser suerte.
 */
public final class Leitner {

	/** Intervalos base de las cajas 1 a 5, en días. */
	static final int[] INTERVALOS = { 1, 3, 7, 14, 30 };
	static final BigDecimal FACILIDAD_INICIAL = new BigDecimal("2.50");
	static final BigDecimal FACILIDAD_MINIMA = new BigDecimal("1.30");
	static final BigDecimal FACILIDAD_MAXIMA = new BigDecimal("3.00");
	static final int INTERVALO_MAXIMO = 365;
	private static final BigDecimal SUBIDA = new BigDecimal("0.10");
	private static final BigDecimal BAJADA = new BigDecimal("0.20");

	private Leitner() {
	}

	/**
	 * @param caja                  caja (1 a 5)
	 * @param facilidad             factor SM-2
	 * @param intervaloDias         días hasta la próxima revisión
	 * @param aciertosConsecutivos  aciertos seguidos
	 */
	public record Estado(int caja, BigDecimal facilidad, int intervaloDias, int aciertosConsecutivos) {
	}

	/**
	 * Estado de una pregunta nueva antes de su primera respuesta: caja 1 con la facilidad
	 * inicial (un acierto la deja en la caja 2; un fallo, en la 1).
	 *
	 * @return estado inicial
	 */
	public static Estado nueva() {
		return new Estado(1, FACILIDAD_INICIAL, INTERVALOS[0], 0);
	}

	/**
	 * @param e       estado actual
	 * @param acierto si acertó (en blanco cuenta como fallo)
	 * @return estado tras responder
	 */
	public static Estado responder(Estado e, boolean acierto) {
		if (!acierto) {
			BigDecimal f = e.facilidad().subtract(BAJADA).max(FACILIDAD_MINIMA);
			return new Estado(1, f, INTERVALOS[0], 0);
		}
		BigDecimal f = e.facilidad().add(SUBIDA).min(FACILIDAD_MAXIMA);
		int intervalo;
		int caja;
		if (e.caja() >= INTERVALOS.length) {
			caja = INTERVALOS.length;
			intervalo = escalar(Math.max(e.intervaloDias(), INTERVALOS[caja - 1]), f);
		} else {
			caja = e.caja() + 1;
			// La facilidad ajusta el intervalo base: 2,5 lo deja igual, más fácil lo alarga
			intervalo = escalar(INTERVALOS[caja - 1], f.divide(FACILIDAD_INICIAL, 4, RoundingMode.HALF_UP));
		}
		return new Estado(caja, f, intervalo, e.aciertosConsecutivos() + 1);
	}

	/**
	 * @param e       estado actual
	 * @param acierto si acertó (en blanco cuenta como fallo)
	 * @param dudosa  si el usuario marcó que dudaba
	 * @return estado tras responder; un acierto dudoso se queda en su caja
	 */
	public static Estado responder(Estado e, boolean acierto, boolean dudosa) {
		if (!acierto || !dudosa) {
			return responder(e, acierto);
		}
		int caja = Math.clamp(e.caja(), 1, INTERVALOS.length);
		return new Estado(caja, e.facilidad(), INTERVALOS[caja - 1], e.aciertosConsecutivos());
	}

	private static int escalar(int dias, BigDecimal factor) {
		int r = BigDecimal.valueOf(dias).multiply(factor).setScale(0, RoundingMode.HALF_UP).intValue();
		return Math.clamp(r, 1, INTERVALO_MAXIMO);
	}
}
