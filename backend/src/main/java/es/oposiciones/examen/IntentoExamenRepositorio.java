package es.oposiciones.examen;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import es.oposiciones.examen.CatalogosExamen.EstadoIntento;
import jakarta.persistence.LockModeType;

/**
 * Repositorio de {@link IntentoExamen}.
 */
public interface IntentoExamenRepositorio extends JpaRepository<IntentoExamen, Long> {

	/**
	 * @param id intento
	 * @return el intento con la fila bloqueada hasta el final de la transacción (corrección)
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from IntentoExamen i where i.id = :id")
	Optional<IntentoExamen> bloquear(long id);

	/**
	 * @param usuarioId usuario
	 * @param estado    estado ({@code null} = todos)
	 * @param examenId  examen oficial ({@code null} = todos)
	 * @param pageable  página
	 * @return intentos del usuario
	 */
	@Query("""
			select i from IntentoExamen i
			 where i.usuarioId = :usuarioId and (:estado is null or i.estado = :estado)
			   and (:examenId is null or i.examenOficial.id = :examenId)""")
	Page<IntentoExamen> delUsuario(long usuarioId, EstadoIntento estado, Long examenId, Pageable pageable);
}
