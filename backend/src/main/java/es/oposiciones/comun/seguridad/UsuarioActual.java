package es.oposiciones.comun.seguridad;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Acceso estático al usuario autenticado en el hilo actual.
 *
 * <p>Se usa desde componentes que no son beans de Spring (por ejemplo el listener de
 * revisiones de Envers). En controladores y servicios es preferible recibir el JWT.</p>
 */
public final class UsuarioActual {

	private UsuarioActual() {
	}

	/**
	 * @return id del usuario autenticado, o {@code null} si la petición es anónima o es un proceso
	 */
	public static Long idOrNull() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth instanceof JwtAuthenticationToken jwt && auth.isAuthenticated()) {
			return Long.valueOf(jwt.getToken().getSubject());
		}
		return null;
	}

	/**
	 * @param rol código de rol, p. ej. {@code ADMINISTRADOR}
	 * @return si el usuario autenticado tiene ese rol
	 */
	public static boolean tieneRol(String rol) {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		return auth != null && auth.getAuthorities().stream().anyMatch(a -> ("ROLE_" + rol).equals(a.getAuthority()));
	}

	/**
	 * @return id del usuario autenticado
	 * @throws org.springframework.security.authentication.AuthenticationCredentialsNotFoundException si no hay sesión
	 */
	public static long id() {
		Long id = idOrNull();
		if (id == null) {
			throw new org.springframework.security.authentication.AuthenticationCredentialsNotFoundException(
					"Se necesita una sesión");
		}
		return id;
	}
}
