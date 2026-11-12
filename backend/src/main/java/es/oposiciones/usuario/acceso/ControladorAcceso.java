package es.oposiciones.usuario.acceso;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.usuario.acceso.ServicioAcceso.ParTokens;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Autenticación: canje de enlaces de un solo uso, refresco y cierre de sesión.
 * El inicio por Telegram ({@code /auth/telegram/*}) llega en la fase 1.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticación")
public class ControladorAcceso {

	private final ServicioAcceso servicio;

	/**
	 * @param servicio casos de uso de acceso
	 */
	public ControladorAcceso(ServicioAcceso servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param token token del enlace de un solo uso
	 */
	public record PeticionCanje(@NotBlank @Size(max = 100) String token) {
	}

	/**
	 * @param tokenRefresco token de refresco
	 */
	public record PeticionRefresco(@NotBlank @Size(max = 100) String tokenRefresco) {
	}

	/**
	 * @param peticion token del enlace
	 * @param agente   User-Agent
	 * @return JWT de acceso y token de refresco
	 */
	@PostMapping("/enlace/canjear")
	@Operation(summary = "Canjea un enlace de acceso de un solo uso")
	public ParTokens canjear(@Valid @RequestBody PeticionCanje peticion,
			@RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String agente) {
		return servicio.canjearEnlace(peticion.token(), agente);
	}

	/**
	 * @param peticion token de refresco
	 * @param agente   User-Agent
	 * @return nuevo par de tokens
	 */
	@PostMapping("/refrescar")
	@Operation(summary = "Rota el token de refresco y emite un JWT nuevo")
	public ParTokens refrescar(@Valid @RequestBody PeticionRefresco peticion,
			@RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String agente) {
		return servicio.refrescar(peticion.tokenRefresco(), agente);
	}

	/**
	 * @param peticion token de refresco de la sesión a cerrar
	 */
	@PostMapping("/salir")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Cierra la sesión del dispositivo")
	public void salir(@Valid @RequestBody PeticionRefresco peticion) {
		servicio.salir(peticion.tokenRefresco());
	}
}
