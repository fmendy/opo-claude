package es.oposiciones.pregunta;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Orden aleatorio de las opciones (plan §7.6): la posición de la correcta no debe ser
 * predecible. Las opciones con posición fija ("todas las anteriores"...) van siempre al
 * final, en su orden de redacción.
 */
public final class BarajadorOpciones {

	private static final Random ALEATORIO = new SecureRandom();

	private BarajadorOpciones() {
	}

	/**
	 * @param opciones opciones en orden de redacción
	 * @return nueva lista barajada con un generador seguro
	 */
	public static List<OpcionRespuesta> barajar(List<OpcionRespuesta> opciones) {
		return barajar(opciones, ALEATORIO);
	}

	/**
	 * @param opciones  opciones en orden de redacción
	 * @param aleatorio generador (inyectable en pruebas)
	 * @return nueva lista barajada
	 */
	static List<OpcionRespuesta> barajar(List<OpcionRespuesta> opciones, Random aleatorio) {
		List<OpcionRespuesta> libres = new ArrayList<>();
		List<OpcionRespuesta> fijas = new ArrayList<>();
		for (OpcionRespuesta o : opciones) {
			(o.isPosicionFija() ? fijas : libres).add(o);
		}
		Collections.shuffle(libres, aleatorio);
		libres.addAll(fijas);
		return libres;
	}

	/**
	 * @param limite tamaño del rango
	 * @return entero aleatorio seguro en [0, limite)
	 */
	static long indiceAleatorio(long limite) {
		return limite <= 1 ? 0 : ALEATORIO.nextLong(limite);
	}
}
