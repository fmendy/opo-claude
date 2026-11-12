package es.oposiciones.importacion;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

/**
 * Repositorio de {@link ImportacionLote}.
 */
public interface ImportacionLoteRepositorio extends JpaRepository<ImportacionLote, Long> {

	/**
	 * @param usuarioId usuario
	 * @return sus 50 lotes más recientes
	 */
	List<ImportacionLote> findTop50ByUsuarioIdOrderByIdDesc(Long usuarioId);

	/**
	 * Bloquea el lote para que no se confirme dos veces a la vez.
	 *
	 * @param id lote
	 * @return lote bloqueado
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select l from ImportacionLote l where l.id = :id")
	Optional<ImportacionLote> bloquear(long id);
}
