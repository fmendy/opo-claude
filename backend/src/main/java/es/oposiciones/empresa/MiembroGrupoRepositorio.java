package es.oposiciones.empresa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a {@link MiembroGrupo}.
 */
public interface MiembroGrupoRepositorio extends JpaRepository<MiembroGrupo, Long> {

	/**
	 * @param grupoId grupo
	 * @return sus miembros, por fecha de alta
	 */
	List<MiembroGrupo> findByGrupoIdOrderByFechaCreacion(Long grupoId);

	/**
	 * @param usuarioId opositor
	 * @return grupos en los que está
	 */
	List<MiembroGrupo> findByUsuarioId(Long usuarioId);

	/**
	 * @param grupoId   grupo
	 * @param usuarioId opositor
	 * @return pertenencia, si existe
	 */
	Optional<MiembroGrupo> findByGrupoIdAndUsuarioId(Long grupoId, Long usuarioId);

	/**
	 * @param grupoId grupo
	 * @return número de miembros
	 */
	long countByGrupoId(Long grupoId);
}
