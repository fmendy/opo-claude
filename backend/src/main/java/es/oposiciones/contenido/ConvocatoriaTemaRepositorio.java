package es.oposiciones.contenido;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link ConvocatoriaTema}.
 */
public interface ConvocatoriaTemaRepositorio extends JpaRepository<ConvocatoriaTema, Long> {

	/**
	 * @param convocatoriaId convocatoria
	 * @return temas de la convocatoria por número
	 */
	@EntityGraph(attributePaths = "tema")
	List<ConvocatoriaTema> findByConvocatoriaIdOrderByNumeroOrdenAsc(Long convocatoriaId);

	/**
	 * @param temaId tema
	 * @return si alguna convocatoria lo incluye
	 */
	boolean existsByTemaId(Long temaId);
}
