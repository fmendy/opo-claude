package es.oposiciones.portal;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link AvisoGeneral}.
 */
public interface AvisoGeneralRepositorio extends JpaRepository<AvisoGeneral, Long> {

	/**
	 * @param ahora  instante actual
	 * @param ahora2 el mismo instante
	 * @return avisos vigentes: los importantes primero y después por fecha de inicio
	 */
	List<AvisoGeneral> findByFechaInicioLessThanEqualAndFechaFinGreaterThanOrderByImportanteDescFechaInicioAscIdAsc(
			Instant ahora, Instant ahora2);

	/**
	 * @param pagina página
	 * @return todos, los más recientes primero
	 */
	Page<AvisoGeneral> findAllByOrderByFechaInicioDescIdDesc(Pageable pagina);
}
