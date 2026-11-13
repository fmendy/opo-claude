package es.oposiciones.empresa;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Opositor dentro de un grupo (tabla {@code grupo_miembro}). Mientras exista, la empresa del
 * grupo puede ver sus resultados relacionados con ella; la baja borra la fila y Envers guarda
 * la salida.
 */
@Getter
@Entity
@Audited
@Table(name = "grupo_miembro")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MiembroGrupo extends EntidadAuditable {

	@Column(name = "grupo_id", nullable = false, updatable = false)
	private Long grupoId;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private Long usuarioId;

	/**
	 * @param grupoId   grupo
	 * @param usuarioId opositor
	 */
	public MiembroGrupo(Long grupoId, Long usuarioId) {
		this.grupoId = grupoId;
		this.usuarioId = usuarioId;
	}
}
