package es.oposiciones.paquete;

import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Ejecuta una acción como el usuario sistema (id 1) con rol de administrador, sin JWT real: el
 * contenido de los paquetes es institucional, así que lo crea y lo firma el sistema aunque lo
 * aplique un administrador (su nick queda en el motivo de la revisión de auditoría).
 */
public final class ContextoSistema {

	private ContextoSistema() {
	}

	/**
	 * @param accion acción a ejecutar en este hilo
	 * @param <T>    resultado
	 * @return lo que devuelve la acción
	 */
	public static <T> T comoAdministrador(Supplier<T> accion) {
		Jwt jwt = Jwt.withTokenValue("sistema").header("alg", "none").subject("1")
				.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build();
		var anterior = SecurityContextHolder.getContext().getAuthentication();
		SecurityContextHolder.getContext().setAuthentication(
				new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
		try {
			return accion.get();
		} finally {
			SecurityContextHolder.getContext().setAuthentication(anterior);
		}
	}
}
