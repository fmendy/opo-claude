package es.oposiciones.usuario;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/**
 * Datos de la cuenta del usuario autenticado y aceptación de la política de privacidad.
 */
@RestController
@RequestMapping("/api/v1/cuenta")
@Tag(name = "Cuenta y RGPD")
public class ControladorCuenta {

	private final ServicioUsuario servicio;
	private final ServicioConsentimiento consentimientos;

	/**
	 * @param servicio        servicio de usuarios
	 * @param consentimientos aceptación de la política
	 */
	public ControladorCuenta(ServicioUsuario servicio, ServicioConsentimiento consentimientos) {
		this.servicio = servicio;
		this.consentimientos = consentimientos;
	}

	/**
	 * Datos públicos de la cuenta.
	 *
	 * @param id                     id del usuario
	 * @param nick                   nick
	 * @param roles                  códigos de rol
	 * @param telegram               si tiene Telegram vinculado
	 * @param versionPolitica        versión vigente de la política de privacidad y los términos
	 * @param consentimientoPendiente si aún no ha aceptado esa versión
	 */
	public record CuentaDto(long id, String nick, Set<String> roles, boolean telegram, String versionPolitica,
			boolean consentimientoPendiente) {
	}

	/**
	 * @param version versión de la política que el usuario ha leído y acepta
	 */
	public record PeticionConsentimiento(@NotBlank String version) {
	}

	/**
	 * @param jwt token del usuario autenticado
	 * @return datos de su cuenta
	 */
	@GetMapping
	@Operation(operationId = "miCuenta", summary = "Datos de mi cuenta")
	public CuentaDto miCuenta(@AuthenticationPrincipal Jwt jwt) {
		Usuario u = servicio.obtener(Long.parseLong(jwt.getSubject()));
		return new CuentaDto(u.getId(), u.getNick(), u.codigosRol(), u.getTelegramChatId() != null,
				consentimientos.versionVigente(), consentimientos.pendiente(u.getId()));
	}

	/**
	 * @param peticion versión aceptada
	 */
	@PostMapping("/consentimiento")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "aceptarPolitica", summary = "Acepto la política de privacidad y los términos vigentes")
	public void aceptar(@Valid @RequestBody PeticionConsentimiento peticion) {
		consentimientos.aceptar(peticion.version());
	}
}
