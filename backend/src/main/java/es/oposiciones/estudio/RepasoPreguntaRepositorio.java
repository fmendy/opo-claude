package es.oposiciones.estudio;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

/**
 * Repositorio de {@link RepasoPregunta}.
 */
public interface RepasoPreguntaRepositorio extends JpaRepository<RepasoPregunta, Long> {

	/**
	 * @param usuarioId  usuario
	 * @param preguntaId pregunta
	 * @return el estado con la fila bloqueada (dos respuestas a la vez no se pisan)
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from RepasoPregunta r where r.usuarioId = :usuarioId and r.preguntaId = :preguntaId")
	Optional<RepasoPregunta> bloquear(Long usuarioId, Long preguntaId);
}
