package es.oposiciones.empresa;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.empresa.CatalogosEmpresa.RolEmpresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Pertenencia de un usuario a una empresa con su rol (tabla {@code empresa_usuario}). Las
 * altas y bajas quedan en el historial Envers.
 */
@Getter
@Entity
@Audited
@Table(name = "empresa_usuario")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MiembroEmpresa extends EntidadAuditable {

	@Column(name = "empresa_id", nullable = false, updatable = false)
	private Long empresaId;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private Long usuarioId;

	@Column(name = "rol_id", nullable = false)
	private RolEmpresa rol;

	/**
	 * @param empresaId empresa
	 * @param usuarioId usuario
	 * @param rol       rol dentro de la empresa
	 */
	public MiembroEmpresa(Long empresaId, Long usuarioId, RolEmpresa rol) {
		this.empresaId = empresaId;
		this.usuarioId = usuarioId;
		this.rol = rol;
	}
}
