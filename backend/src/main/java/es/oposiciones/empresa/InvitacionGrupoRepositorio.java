package es.oposiciones.empresa;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import es.oposiciones.empresa.CatalogosEmpresa.EstadoInvitacion;

/**
 * Acceso a {@link InvitacionGrupo}.
 */
public interface InvitacionGrupoRepositorio extends JpaRepository<InvitacionGrupo, Long> {

	/**
	 * @param grupoId grupo
	 * @return invitaciones del grupo, de la más reciente a la más antigua
	 */
	List<InvitacionGrupo> findByGrupoIdOrderByFechaCreacionDesc(Long grupoId);

	/**
	 * @param grupoId grupo
	 * @param estado  estado
	 * @return invitaciones del grupo en ese estado
	 */
	List<InvitacionGrupo> findByGrupoIdAndEstado(Long grupoId, EstadoInvitacion estado);

	/**
	 * @param usuarioId opositor
	 * @param estado    estado
	 * @return sus invitaciones en ese estado, de la más reciente a la más antigua
	 */
	List<InvitacionGrupo> findByUsuarioIdAndEstadoOrderByFechaCreacionDesc(Long usuarioId, EstadoInvitacion estado);

	/**
	 * @param grupoId   grupo
	 * @param usuarioId opositor
	 * @param estado    estado
	 * @return si existe una invitación así
	 */
	boolean existsByGrupoIdAndUsuarioIdAndEstado(Long grupoId, Long usuarioId, EstadoInvitacion estado);
}
