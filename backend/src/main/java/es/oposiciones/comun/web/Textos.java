package es.oposiciones.comun.web;

/**
 * Normalización de textos recibidos por la API.
 */
public final class Textos {

	private Textos() {
	}

	/**
	 * @param texto texto recibido
	 * @return texto sin espacios sobrantes, o {@code null} si está vacío
	 */
	public static String limpiar(String texto) {
		return texto == null || texto.isBlank() ? null : texto.strip();
	}
}
