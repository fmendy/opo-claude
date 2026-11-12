package es.oposiciones.comun.error;

import java.net.URI;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Construcción homogénea de respuestas RFC 9457.
 *
 * <p>El campo {@code type} es {@code urn:oposiciones:problema:<codigo>} y además se añade la
 * propiedad {@code codigo} para facilitar su uso desde el cliente.</p>
 */
public final class Problemas {

	private Problemas() {
	}

	/**
	 * @param estado  estado HTTP
	 * @param codigo  código estable del problema
	 * @param titulo  título corto
	 * @param detalle explicación legible
	 * @return problema listo para devolver
	 */
	public static ProblemDetail crear(HttpStatusCode estado, String codigo, String titulo, String detalle) {
		ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, detalle);
		problema.setType(URI.create("urn:oposiciones:problema:" + codigo));
		problema.setTitle(titulo);
		problema.setProperty("codigo", codigo);
		return problema;
	}
}
