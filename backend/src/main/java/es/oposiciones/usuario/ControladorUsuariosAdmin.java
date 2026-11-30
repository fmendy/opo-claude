package es.oposiciones.usuario;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.usuario.ServicioUsuariosAdmin.UsuarioAdminDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Usuarios en la administración: consulta y suspensión de cuentas.
 */
@RestController
@RequestMapping("/api/v1/admin/usuarios")
@Tag(name = "Administración: usuarios")
public class ControladorUsuariosAdmin {

	/**
	 * @param suspendido estado deseado
	 * @param version    versión leída
	 * @param motivo     motivo (queda en la auditoría)
	 */
	public record PeticionSuspension(@NotNull Boolean suspendido, @NotNull Long version, @Size(max = 400) String motivo) {
	}

	private final ServicioUsuariosAdmin servicio;

	/**
	 * @param servicio usuarios
	 */
	public ControladorUsuariosAdmin(ServicioUsuariosAdmin servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param texto  parte del nick
	 * @param estado ACTIVO, SUSPENDIDO o ANONIMIZADO
	 * @param pagina página
	 * @param tamano tamaño
	 * @return usuarios
	 */
	@GetMapping
	@Operation(operationId = "adminListarUsuarios", summary = "Usuarios por nick y estado")
	public Pagina<UsuarioAdminDto> listar(@RequestParam(required = false) String texto,
			@RequestParam(required = false) String estado, @RequestParam(defaultValue = "0") int pagina,
			@RequestParam(defaultValue = "20") int tamano) {
		return servicio.listar(texto, estado, pagina, tamano);
	}

	/**
	 * @param id usuario
	 * @param p  suspender o reactivar, con la versión leída
	 */
	@PostMapping("/{id}/suspension")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "adminCambiarSuspension", summary = "Suspende o reactiva una cuenta")
	public void cambiarSuspension(@PathVariable long id, @Valid @RequestBody PeticionSuspension p) {
		String motivo = (p.suspendido() ? "Suspensión de la cuenta" : "Reactivación de la cuenta")
				+ (p.motivo() == null || p.motivo().isBlank() ? "" : ": " + TextoSeguro.exigir(p.motivo(), "motivo").strip());
		ContextoAuditoria.ejecutar(OrigenCambio.WEB, motivo, () -> {
			servicio.cambiarSuspension(id, p.suspendido(), p.version());
			return null;
		});
	}
}
