package es.oposiciones.portal;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link CategoriaEnlace}.
 */
public interface CategoriaEnlaceRepositorio extends JpaRepository<CategoriaEnlace, Long> {

	/**
	 * @return categorías en orden de presentación
	 */
	List<CategoriaEnlace> findAllByOrderByOrdenAscNombreAsc();

	/**
	 * @param nombre nombre
	 * @return si ya existe una categoría con ese nombre (sin distinguir mayúsculas)
	 */
	boolean existsByNombreIgnoreCase(String nombre);
}
