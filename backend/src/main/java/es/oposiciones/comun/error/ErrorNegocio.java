package es.oposiciones.comun.error;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * Error de dominio que se traduce a una respuesta {@code application/problem+json}.
 *
 * <p>Cada error lleva un {@code codigo} estable (en minúsculas y con guiones) que el cliente
 * puede usar para mostrar mensajes propios, y el estado HTTP con el que se responde.</p>
 */
@Getter
public class ErrorNegocio extends RuntimeException {

	private final HttpStatus estado;
	private final String codigo;

	/**
	 * @param estado  estado HTTP de la respuesta
	 * @param codigo  código estable del problema
	 * @param mensaje detalle legible en español
	 */
	public ErrorNegocio(HttpStatus estado, String codigo, String mensaje) {
		super(mensaje);
		this.estado = estado;
		this.codigo = codigo;
	}

	/**
	 * El recurso pedido no existe o el usuario no puede verlo.
	 *
	 * @param recurso nombre del recurso
	 * @param id      identificador buscado
	 * @return error 404
	 */
	public static ErrorNegocio noEncontrado(String recurso, Object id) {
		return new ErrorNegocio(HttpStatus.NOT_FOUND, "recurso-no-encontrado",
				"No existe " + recurso + " con id " + id);
	}

	/**
	 * El recurso ha cambiado desde que el cliente lo leyó (concurrencia optimista).
	 *
	 * @return error 409
	 */
	public static ErrorNegocio versionObsoleta() {
		return new ErrorNegocio(HttpStatus.CONFLICT, "version-obsoleta",
				"El registro ha sido modificado por otra persona. Recarga los datos y vuelve a intentarlo.");
	}

	/**
	 * Una regla de negocio impide la operación.
	 *
	 * @param codigo  código estable
	 * @param mensaje explicación
	 * @return error 422
	 */
	public static ErrorNegocio reglaIncumplida(String codigo, String mensaje) {
		return new ErrorNegocio(HttpStatus.UNPROCESSABLE_CONTENT, codigo, mensaje);
	}

	/**
	 * Credenciales o tokens no válidos, caducados o ya usados.
	 *
	 * @return error 401
	 */
	public static ErrorNegocio credencialesInvalidas() {
		return new ErrorNegocio(HttpStatus.UNAUTHORIZED, "credenciales-invalidas",
				"El enlace o la sesión no son válidos o han caducado.");
	}
}
