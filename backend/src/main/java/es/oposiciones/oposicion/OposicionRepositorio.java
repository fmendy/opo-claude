package es.oposiciones.oposicion;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link Oposicion}. Los registros con borrado lógico nunca aparecen.
 */
public interface OposicionRepositorio extends JpaRepository<Oposicion, Long> {

	/**
	 * @param pageable paginación y orden
	 * @return oposiciones activas con su nivel
	 */
	@EntityGraph(attributePaths = "nivel")
	Page<Oposicion> findByActivaTrue(Pageable pageable);

	/**
	 * @param pageable paginación y orden
	 * @return todas las oposiciones no eliminadas con su nivel
	 */
	@EntityGraph(attributePaths = "nivel")
	Page<Oposicion> findAllBy(Pageable pageable);
}
