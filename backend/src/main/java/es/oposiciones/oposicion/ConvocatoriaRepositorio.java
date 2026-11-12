package es.oposiciones.oposicion;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link Convocatoria}. Las eliminadas nunca aparecen.
 */
public interface ConvocatoriaRepositorio extends JpaRepository<Convocatoria, Long> {

	/**
	 * @param oposicionId oposición
	 * @return convocatorias, de la más reciente a la más antigua
	 */
	List<Convocatoria> findByOposicionIdOrderByFechaConvocatoriaDescIdDesc(Long oposicionId);

	/**
	 * @param oposicionId oposición
	 * @return si tiene alguna convocatoria no eliminada
	 */
	boolean existsByOposicionId(Long oposicionId);
}
