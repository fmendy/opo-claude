package es.oposiciones.examen;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Repositorio de {@link ExamenOficial}. Los eliminados nunca aparecen.
 */
public interface ExamenOficialRepositorio extends JpaRepository<ExamenOficial, Long> {

	/**
	 * @param oposicionId oposición ({@code null} = todas)
	 * @return exámenes publicados de oposiciones activas, del más reciente al más antiguo
	 */
	@Query("""
			select e from ExamenOficial e join fetch e.convocatoria c join fetch c.oposicion o
			 where e.publicado = true and o.activa = true and (:oposicionId is null or o.id = :oposicionId)
			 order by e.fecha desc, e.id desc""")
	List<ExamenOficial> publicados(Long oposicionId);

	/**
	 * @param convocatoriaId convocatoria ({@code null} = todas)
	 * @return todos los exámenes (administración)
	 */
	@Query("""
			select e from ExamenOficial e join fetch e.convocatoria c join fetch c.oposicion o
			 where (:convocatoriaId is null or c.id = :convocatoriaId)
			 order by o.titulo, e.fecha desc, e.id desc""")
	List<ExamenOficial> todos(Long convocatoriaId);

	/**
	 * @param preguntaId pregunta
	 * @return si alguna pregunta de un examen oficial no eliminado es esa
	 */
	@Query("select count(p) > 0 from PreguntaExamenOficial p where p.pregunta.id = :preguntaId and p.examen.eliminado = false")
	boolean usaPregunta(Long preguntaId);
}
