package es.oposiciones.examen;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a {@link AsignacionPlantilla}.
 */
public interface AsignacionPlantillaRepositorio extends JpaRepository<AsignacionPlantilla, Long> {

	/**
	 * @param grupoId grupo
	 * @return sus plantillas asignadas, por apertura
	 */
	List<AsignacionPlantilla> findByGrupoIdOrderByFechaAperturaAscIdAsc(Long grupoId);

	/**
	 * @param grupoIds grupos
	 * @return asignaciones de esos grupos
	 */
	List<AsignacionPlantilla> findByGrupoIdIn(Collection<Long> grupoIds);

	/**
	 * @param grupoId     grupo
	 * @param plantillaId plantilla
	 * @return si ya está asignada
	 */
	boolean existsByGrupoIdAndPlantillaId(Long grupoId, Long plantillaId);
}
