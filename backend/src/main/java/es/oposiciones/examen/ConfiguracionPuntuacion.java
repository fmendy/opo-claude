package es.oposiciones.examen;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Puntuación común a exámenes oficiales, plantillas e intentos (plan §2):
 * {@code nota = aciertos·p_acierto − fallos·p_fallo − blancos·p_blanco}.
 */
public interface ConfiguracionPuntuacion {

	/**
	 * @return puntos por acierto
	 */
	BigDecimal getPuntosAcierto();

	/**
	 * @return puntos que descuenta cada fallo
	 */
	BigDecimal getPuntosFallo();

	/**
	 * @return puntos que descuenta cada blanco
	 */
	BigDecimal getPuntosBlanco();

	/**
	 * @param aciertos aciertos
	 * @param fallos   fallos
	 * @param blancos  blancos
	 * @return nota con cuatro decimales
	 */
	default BigDecimal nota(int aciertos, int fallos, int blancos) {
		return getPuntosAcierto().multiply(BigDecimal.valueOf(aciertos))
				.subtract(getPuntosFallo().multiply(BigDecimal.valueOf(fallos)))
				.subtract(getPuntosBlanco().multiply(BigDecimal.valueOf(blancos)))
				.setScale(4, RoundingMode.HALF_UP);
	}
}
