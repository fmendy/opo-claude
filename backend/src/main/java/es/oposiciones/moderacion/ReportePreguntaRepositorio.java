package es.oposiciones.moderacion;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import es.oposiciones.moderacion.CatalogosModeracion.EstadoReporte;

/**
 * Repositorio de {@link ReportePregunta}.
 */
public interface ReportePreguntaRepositorio extends JpaRepository<ReportePregunta, Long> {

	/**
	 * @param usuarioId  usuario
	 * @param preguntaId pregunta
	 * @return si ese usuario ya reportó la pregunta
	 */
	boolean existsByUsuarioIdAndPreguntaId(Long usuarioId, Long preguntaId);

	/**
	 * @param preguntaId pregunta
	 * @param estado     estado excluido (RESUELTO, para quedarse con los pendientes)
	 * @return reportes de la pregunta que no están en ese estado
	 */
	List<ReportePregunta> findByPreguntaIdAndEstadoNot(Long preguntaId, EstadoReporte estado);

	/**
	 * @param preguntaId pregunta
	 * @return todos los reportes de la pregunta, del más reciente al más antiguo
	 */
	List<ReportePregunta> findByPreguntaIdOrderByIdDesc(Long preguntaId);
}
