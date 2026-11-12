package es.oposiciones.comun.error;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduce todas las excepciones de la API a {@code application/problem+json} (RFC 9457).
 *
 * <p>Los errores inesperados se registran con su traza y al cliente solo se le devuelve un
 * mensaje genérico, sin detalles internos.</p>
 */
@RestControllerAdvice
public class ManejadorErrores extends ResponseEntityExceptionHandler {

	private static final Logger LOG = LoggerFactory.getLogger(ManejadorErrores.class);

	/**
	 * Errores de dominio lanzados por los servicios.
	 *
	 * @param ex error
	 * @return problema con el estado y código del error
	 */
	@ExceptionHandler(ErrorNegocio.class)
	public ProblemDetail errorNegocio(ErrorNegocio ex) {
		return Problemas.crear(ex.getEstado(), ex.getCodigo(), ex.getEstado().getReasonPhrase(), ex.getMessage());
	}

	/**
	 * Conflicto de concurrencia detectado por Hibernate al guardar.
	 *
	 * @param ex error
	 * @return problema 409
	 */
	@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
	public ProblemDetail concurrencia(ObjectOptimisticLockingFailureException ex) {
		return errorNegocio(ErrorNegocio.versionObsoleta());
	}

	/**
	 * Restricción de la base de datos (normalmente un valor único repetido).
	 *
	 * @param ex error
	 * @return problema 409
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ProblemDetail integridad(DataIntegrityViolationException ex) {
		LOG.info("Violación de integridad: {}", ex.getMostSpecificCause().getMessage());
		return Problemas.crear(HttpStatus.CONFLICT, "conflicto-datos", "Conflict",
				"Los datos chocan con otro registro existente (por ejemplo, un valor que debe ser único).");
	}

	/**
	 * Orden por una propiedad inexistente en {@code ?orden=}.
	 *
	 * @param ex error
	 * @return problema 400
	 */
	@ExceptionHandler(PropertyReferenceException.class)
	public ProblemDetail ordenInvalido(PropertyReferenceException ex) {
		return Problemas.crear(HttpStatus.BAD_REQUEST, "orden-invalido", "Bad Request",
				"No se puede ordenar por '" + ex.getPropertyName() + "'.");
	}

	/**
	 * Denegación de {@code @PreAuthorize} dentro de un controlador.
	 *
	 * @param ex error
	 * @return problema 403
	 */
	@ExceptionHandler(AccessDeniedException.class)
	public ProblemDetail accesoDenegado(AccessDeniedException ex) {
		return Problemas.crear(HttpStatus.FORBIDDEN, "acceso-denegado", "Forbidden",
				"No tienes permiso para realizar esta acción.");
	}

	/**
	 * Fallo de autenticación propagado desde un controlador.
	 *
	 * @param ex error
	 * @return problema 401
	 */
	@ExceptionHandler(AuthenticationException.class)
	public ProblemDetail noAutenticado(AuthenticationException ex) {
		return errorNegocio(ErrorNegocio.credencialesInvalidas());
	}

	/**
	 * Cualquier error no previsto.
	 *
	 * @param ex error
	 * @return problema 500 sin detalles internos
	 */
	@ExceptionHandler(Exception.class)
	public ProblemDetail inesperado(Exception ex) {
		LOG.error("Error no controlado", ex);
		return Problemas.crear(HttpStatus.INTERNAL_SERVER_ERROR, "error-interno", "Internal Server Error",
				"Se ha producido un error inesperado. Si persiste, contacta con el soporte.");
	}

	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return ResponseEntity.badRequest().body(Problemas.crear(HttpStatus.BAD_REQUEST, "cuerpo-no-legible",
				"Bad Request", "El cuerpo de la petición no es JSON válido en UTF-8 o tiene un formato incorrecto."));
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail problema = Problemas.crear(HttpStatus.BAD_REQUEST, "datos-no-validos", "Bad Request",
				"Hay campos con valores no válidos.");
		List<Map<String, String>> errores = ex.getBindingResult().getFieldErrors().stream()
				.map(e -> Map.of("campo", e.getField(), "mensaje", String.valueOf(e.getDefaultMessage())))
				.toList();
		problema.setProperty("errores", errores);
		return ResponseEntity.badRequest().body(problema);
	}
}
