package es.oposiciones.contenido;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link Tema}. Los eliminados nunca aparecen.
 */
public interface TemaRepositorio extends JpaRepository<Tema, Long> {

	/**
	 * @param oposicionId oposición
	 * @return temario base ordenado
	 */
	List<Tema> findByOposicionIdOrderByOrdenAscIdAsc(Long oposicionId);

	/**
	 * @param oposicionId oposición
	 * @return si la oposición tiene algún tema
	 */
	boolean existsByOposicionId(Long oposicionId);

	/**
	 * @param ids ids
	 * @return temas existentes (no eliminados) de entre esos ids
	 */
	List<Tema> findByIdIn(Collection<Long> ids);
}
