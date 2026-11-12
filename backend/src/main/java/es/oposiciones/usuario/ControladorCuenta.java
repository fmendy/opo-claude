package es.oposiciones.usuario;

import java.util.Set;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Datos de la cuenta del usuario autenticado.
 */
@RestController
@RequestMapping("/api/v1/cuenta")
@Tag(name = "Cuenta y RGPD")
public class ControladorCuenta {

	private final ServicioUsuario servicio;

	/**
	 * @param servicio servicio de usuarios
	 */
	public ControladorCuenta(ServicioUsuario servicio) {
		this.servicio = servicio;
	}

	/**
	 * Datos públicos de la cuenta.
	 *
	 * @param id        id del usuario
	 * @param nick      nick
	 * @param roles     códigos de rol
	 * @param telegram  si tiene Telegram vinculado
	 */
	public record CuentaDto(long id, String nick, Set<String> roles, boolean telegram) {
	}

	/**
	 * @param jwt token del usuario autenticado
	 * @return datos de su cuenta
	 */
	@GetMapping
	@Operation(summary = "Datos de mi cuenta")
	public CuentaDto miCuenta(@AuthenticationPrincipal Jwt jwt) {
		Usuario u = servicio.obtener(Long.parseLong(jwt.getSubject()));
		return new CuentaDto(u.getId(), u.getNick(), u.codigosRol(), u.getTelegramChatId() != null);
	}
}
