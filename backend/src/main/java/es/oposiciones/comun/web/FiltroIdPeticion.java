package es.oposiciones.comun.web;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Asigna a cada petición un identificador que aparece en todos los registros (MDC
 * {@code idPeticion}) y se devuelve en la cabecera {@code X-Request-Id}.
 *
 * <p>Si el cliente o el proxy ya envían un identificador válido se reutiliza.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FiltroIdPeticion extends OncePerRequestFilter {

	/** Cabecera HTTP con el identificador de la petición. */
	public static final String CABECERA = "X-Request-Id";

	private static final Pattern FORMATO_VALIDO = Pattern.compile("[A-Za-z0-9-]{8,64}");

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String recibido = request.getHeader(CABECERA);
		String id = recibido != null && FORMATO_VALIDO.matcher(recibido).matches() ? recibido
				: UUID.randomUUID().toString();
		MDC.put("idPeticion", id);
		response.setHeader(CABECERA, id);
		try {
			chain.doFilter(request, response);
		} finally {
			MDC.remove("idPeticion");
		}
	}
}
