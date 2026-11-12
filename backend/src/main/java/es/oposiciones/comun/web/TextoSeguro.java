package es.oposiciones.comun.web;

import java.util.regex.Pattern;

import es.oposiciones.comun.error.ErrorNegocio;

/**
 * Contenido escrito por usuarios (enunciados, opciones, explicaciones): Markdown limitado
 * y nunca HTML.
 *
 * <p>En lugar de sanear (que escaparía {@code <} y {@code &} y estropearía textos como
 * "a &lt; b"), se rechaza cualquier etiqueta HTML. El frontend pinta el Markdown sin
 * permitir HTML, así que no hay vía de XSS.</p>
 */
public final class TextoSeguro {

	/**
	 * Inicio de etiqueta HTML, comentario o declaración: {@code <b}, {@code </p}, {@code <!--},
	 * {@code <?}. Un {@code <} seguido de espacio no abre etiqueta en HTML, así que "a < b" se acepta.
	 */
	private static final Pattern ETIQUETA = Pattern.compile("<[/!?]?[a-zA-Z!?]");

	/** Caracteres de control salvo tabulador y saltos de línea. */
	private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\t\\n\\r]]");

	private TextoSeguro() {
	}

	/**
	 * @param texto texto a comprobar (puede ser {@code null})
	 * @param campo nombre del campo para el mensaje de error
	 * @return el texto sin espacios sobrantes ni caracteres de control
	 */
	public static String exigir(String texto, String campo) {
		if (texto == null) {
			return null;
		}
		if (ETIQUETA.matcher(texto).find()) {
			throw ErrorNegocio.reglaIncumplida("html-no-permitido",
					"El campo '" + campo + "' no puede contener HTML. Usa Markdown (por ejemplo **negrita**).");
		}
		return CONTROL.matcher(texto).replaceAll("").strip();
	}
}
