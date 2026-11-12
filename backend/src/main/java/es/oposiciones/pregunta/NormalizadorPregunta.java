package es.oposiciones.pregunta;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import es.oposiciones.comun.seguridad.Tokens;

/**
 * Normalización de textos para detectar preguntas idénticas y opciones repetidas: sin
 * mayúsculas, tildes, puntuación blanda ni espacios sobrantes. El orden de las opciones
 * no cuenta, porque al usuario se le muestran barajadas.
 */
public final class NormalizadorPregunta {

	private static final Pattern MARCAS = Pattern.compile("\\p{M}+");
	/**
	 * Puntuación "blanda" que no cambia el significado. Los símbolos con significado
	 * ({@code < > = % € + -}...) se conservan: "a &lt; c" y "a &gt; c" no son la misma opción.
	 */
	private static final Pattern PUNTUACION_BLANDA = Pattern.compile("[.,;:¡!¿?\"'«»“”‘’()\\[\\]{}…·]+");
	private static final Pattern ESPACIOS = Pattern.compile("\\s+");

	/** Opción que se refiere a otras por letra o posición: debería ir con posición fija. */
	private static final Pattern REFERENCIA_A_OTRAS = Pattern.compile(
			"\\b(todas|ninguna|ambas|las dos)\\s+(de\\s+)?(las\\s+)?(anteriores|respuestas|opciones)\\b"
					+ "|\\b(opci[oó]n|respuesta)(es)?\\s+[a-f]\\b|\\b[a-f]\\)\\s*(y|o)\\s*[a-f]\\)",
			Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

	private NormalizadorPregunta() {
	}

	/**
	 * @param texto texto original
	 * @return texto normalizado para comparar
	 */
	public static String normalizar(String texto) {
		if (texto == null) {
			return "";
		}
		String sinTildes = MARCAS.matcher(Normalizer.normalize(texto, Normalizer.Form.NFD)).replaceAll("");
		String sinPuntuacion = PUNTUACION_BLANDA.matcher(sinTildes.toLowerCase(Locale.ROOT)).replaceAll(" ");
		return ESPACIOS.matcher(sinPuntuacion).replaceAll(" ").strip();
	}

	/**
	 * @param enunciado enunciado
	 * @param opciones  textos de las opciones en cualquier orden
	 * @return SHA-256 hexadecimal del contenido normalizado
	 */
	public static String hash(String enunciado, Collection<String> opciones) {
		List<String> normalizadas = new ArrayList<>(opciones.stream().map(NormalizadorPregunta::normalizar).toList());
		normalizadas.sort(null);
		return Tokens.hash(normalizar(enunciado) + "\u0000" + String.join("\u0000", normalizadas));
	}

	/**
	 * @param texto texto de una opción
	 * @return si parece referirse a otras opciones ("todas las anteriores", "a y b"...)
	 */
	public static boolean seRefiereAOtras(String texto) {
		return texto != null && REFERENCIA_A_OTRAS.matcher(texto).find();
	}
}
