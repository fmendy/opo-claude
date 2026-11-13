package es.oposiciones.empresa;

import java.time.Instant;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.empresa.CatalogosEmpresa.EstadoInvitacion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Invitación de una empresa a un opositor para entrar en un grupo. El opositor la acepta o la
 * rechaza; la empresa puede cancelarla mientras esté pendiente.
 */
@Getter
@Entity
@Audited
@Table(name = "invitacion_grupo")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InvitacionGrupo extends EntidadAuditable {

	@Column(name = "grupo_id", nullable = false, updatable = false)
	private Long grupoId;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private Long usuarioId;

	@Column(name = "estado_id", nullable = false)
	private EstadoInvitacion estado = EstadoInvitacion.PENDIENTE;

	@Column(name = "fecha_respuesta")
	private Instant fechaRespuesta;

	/**
	 * @param grupoId   grupo
	 * @param usuarioId opositor invitado
	 */
	public InvitacionGrupo(Long grupoId, Long usuarioId) {
		this.grupoId = grupoId;
		this.usuarioId = usuarioId;
	}

	/**
	 * Cierra una invitación pendiente.
	 *
	 * @param nuevo estado final
	 * @param ahora instante
	 */
	public void cerrar(EstadoInvitacion nuevo, Instant ahora) {
		this.estado = nuevo;
		this.fechaRespuesta = ahora;
	}
}
