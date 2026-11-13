package es.oposiciones.empresa;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO de la API de empresas.
 */
public final class EmpresaDtos {

	private EmpresaDtos() {
	}

	/**
	 * Alta o modificación de una empresa por su propietario.
	 *
	 * @param nombre              nombre comercial
	 * @param identificadorFiscal NIF, NIE o CIF
	 * @param descripcion         descripción opcional
	 * @param version             versión leída (obligatoria al modificar)
	 */
	public record PeticionEmpresa(
			@NotBlank @Size(min = 2, max = 200) String nombre,
			@NotBlank @Size(max = 20) String identificadorFiscal,
			@Size(max = 2000) String descripcion,
			Long version) {
	}

	/**
	 * @param usuarioId id del usuario
	 * @param nick      nick
	 * @param rol       PROPIETARIO o GESTOR
	 * @param desde     fecha de alta en la empresa
	 */
	public record Miembro(long usuarioId, String nick, String rol, Instant desde) {
	}

	/**
	 * Empresa vista por uno de sus miembros o por un administrador.
	 *
	 * @param id                  id
	 * @param nombre              nombre comercial
	 * @param identificadorFiscal NIF, NIE o CIF
	 * @param descripcion         descripción
	 * @param estado              PENDIENTE_VERIFICACION, VERIFICADA, RECHAZADA o SUSPENDIDA
	 * @param motivoEstado        motivo del rechazo o la suspensión
	 * @param fechaCreacion       fecha de la solicitud
	 * @param fechaVerificacion   fecha de la primera verificación
	 * @param miRol               rol del usuario que consulta (null si es un administrador ajeno)
	 * @param miembros            propietario y gestores
	 * @param version             versión para concurrencia optimista
	 */
	public record EmpresaDto(long id, String nombre, String identificadorFiscal, String descripcion, String estado,
			String motivoEstado, Instant fechaCreacion, Instant fechaVerificacion, String miRol, List<Miembro> miembros,
			Long version) {
	}

	/**
	 * @param nick nick del usuario que pasa a ser gestor
	 */
	public record PeticionGestor(@NotBlank @Size(max = 40) String nick) {
	}

	/**
	 * @param motivo motivo del rechazo o la suspensión, que verá el propietario
	 */
	public record PeticionMotivo(@NotBlank @Size(max = 500) String motivo) {
	}
}
