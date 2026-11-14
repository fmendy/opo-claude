package es.oposiciones.portal;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link EnlaceInteres}.
 */
public interface EnlaceInteresRepositorio extends JpaRepository<EnlaceInteres, Long> {

	/**
	 * @return todos los enlaces con su categoría, en orden
	 */
	@EntityGraph(attributePaths = "categoria")
	List<EnlaceInteres> findAllByOrderByCategoriaOrdenAscOrdenAscTituloAsc();

	/**
	 * @param categoriaId categoría
	 * @return si tiene enlaces
	 */
	boolean existsByCategoriaId(Long categoriaId);
}
