package es.oposiciones.comun.seguridad;

import java.time.Instant;
import java.util.Collection;
import java.util.function.Supplier;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Ejecuta código en nombre de un usuario fuera de una petición web (el bot de Telegram): el hilo
 * lleva la misma autenticación que tendría con su sesión, así que {@link UsuarioActual}, la
 * visibilidad de las preguntas, los permisos y la auditoría funcionan igual que en la web. Quien la
 * usa debe haber comprobado antes que el usuario es quien dice ser (en el bot, por su chat).
 */
public final class ContextoUsuario {

	private ContextoUsuario() {
	}

	/**
	 * @param usuarioId usuario
	 * @param nick      su nick (claim {@code nick}, como en el token de la web)
	 * @param roles     sus roles (sin el prefijo {@code ROLE_})
	 * @param accion    acción a ejecutar en este hilo
	 * @param <T>       resultado
	 * @return lo que devuelve la acción
	 */
	public static <T> T como(long usuarioId, String nick, Collection<String> roles, Supplier<T> accion) {
		Jwt jwt = Jwt.withTokenValue("interno").header("alg", "none").subject(String.valueOf(usuarioId))
				.claim("nick", nick).issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
		var anterior = SecurityContextHolder.getContext().getAuthentication();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt,
				roles.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList()));
		try {
			return accion.get();
		} finally {
			SecurityContextHolder.getContext().setAuthentication(anterior);
		}
	}
}
