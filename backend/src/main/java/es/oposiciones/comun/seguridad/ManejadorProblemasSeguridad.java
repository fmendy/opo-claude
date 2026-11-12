package es.oposiciones.comun.seguridad;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Responde 401 y 403 de la cadena de filtros de seguridad en formato
 * {@code application/problem+json}, igual que el resto de errores de la API.
 */
@Component
public class ManejadorProblemasSeguridad implements AuthenticationEntryPoint, AccessDeniedHandler {

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
			throws IOException {
		response.setHeader("WWW-Authenticate", "Bearer");
		escribir(response, HttpStatus.UNAUTHORIZED, "no-autenticado",
				"Necesitas iniciar sesión o tu sesión ha caducado.", request.getRequestURI());
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
			throws IOException {
		escribir(response, HttpStatus.FORBIDDEN, "acceso-denegado", "No tienes permiso para realizar esta acción.",
				request.getRequestURI());
	}

	/** También lo usa {@link FiltroLimitePeticiones}; {@code detalle} no debe contener texto del cliente. */
	static void escribir(HttpServletResponse response, HttpStatus estado, String codigo, String detalle,
			String ruta) throws IOException {
		response.setStatus(estado.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		// Los textos son fijos; solo la ruta procede del cliente y se escapa.
		String json = """
				{"type":"urn:oposiciones:problema:%s","title":"%s","status":%d,"detail":"%s","instance":"%s","codigo":"%s"}"""
				.formatted(codigo, estado.getReasonPhrase(), estado.value(), detalle, escapar(ruta), codigo);
		response.getWriter().write(json);
	}

	private static String escapar(String texto) {
		StringBuilder sb = new StringBuilder(texto.length());
		for (char c : texto.toCharArray()) {
			switch (c) {
				case '"' -> sb.append("\\\"");
				case '\\' -> sb.append("\\\\");
				default -> {
					if (c < 0x20) {
						sb.append(String.format("\\u%04x", (int) c));
					} else {
						sb.append(c);
					}
				}
			}
		}
		return sb.toString();
	}
}
