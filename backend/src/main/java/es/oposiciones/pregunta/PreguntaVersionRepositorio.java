package es.oposiciones.pregunta;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link PreguntaVersion}.
 */
public interface PreguntaVersionRepositorio extends JpaRepository<PreguntaVersion, Long> {

	/**
	 * @param preguntaId pregunta
	 * @return versiones de la más reciente a la más antigua
	 */
	List<PreguntaVersion> findByPreguntaIdOrderByNumeroVersionDesc(Long preguntaId);
}
