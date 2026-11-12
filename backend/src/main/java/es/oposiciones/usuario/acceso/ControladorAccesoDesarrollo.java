package es.oposiciones.usuario.acceso;

import java.util.EnumSet;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.usuario.ServicioUsuario;
import es.oposiciones.usuario.Usuario;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * <b>Solo desarrollo.</b> Genera un enlace de acceso para cualquier nick sin pasar por
 * Telegram, para poder trabajar en el frontend antes de la fase 1.
 *
 * <p>Solo existe si {@code opo.seguridad.acceso-desarrollo-habilitado=true} (perfil
 * {@code dev}); en producción el bean no se crea y la ruta responde 404.</p>
 */
@RestController
@RequestMapping("/api/v1/auth/desarrollo")
@Tag(name = "Autenticación")
@ConditionalOnBooleanProperty("opo.seguridad.acceso-desarrollo-habilitado")
public class ControladorAccesoDesarrollo {

	private final ServicioUsuario usuarios;
	private final ServicioAcceso acceso;

	/**
	 * @param usuarios servicio de usuarios
	 * @param acceso   casos de uso de acceso
	 */
	public ControladorAccesoDesarrollo(ServicioUsuario usuarios, ServicioAcceso acceso) {
		this.usuarios = usuarios;
		this.acceso = acceso;
	}

	/**
	 * @param nick  nick del usuario (se crea si no existe)
	 * @param roles roles que debe tener; por defecto OPOSITOR
	 */
	public record PeticionEnlaceDesarrollo(@NotBlank @Pattern(regexp = "[a-z0-9_-]{3,40}") String nick,
			Set<CodigoRol> roles) {
	}

	/**
	 * @param token token en claro
	 * @param url   URL del frontend que lo canjea
	 */
	public record EnlaceDesarrollo(String token, String url) {
	}

	/**
	 * @param peticion nick y roles
	 * @return enlace de acceso de un solo uso
	 */
	@PostMapping("/enlace")
	@Operation(summary = "[Solo desarrollo] Enlace de acceso para cualquier nick")
	public EnlaceDesarrollo enlace(@Valid @RequestBody PeticionEnlaceDesarrollo peticion) {
		Set<CodigoRol> roles = peticion.roles() == null || peticion.roles().isEmpty()
				? EnumSet.of(CodigoRol.OPOSITOR) : peticion.roles();
		Usuario usuario = usuarios.obtenerOCrear(peticion.nick(), roles);
		String token = acceso.emitirEnlace(usuario.getId(), null);
		return new EnlaceDesarrollo(token, acceso.urlEnlace(token));
	}
}
