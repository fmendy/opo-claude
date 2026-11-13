package es.oposiciones.examen;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;

/**
 * Repositorio de {@link PlantillaExamen}. Las eliminadas nunca aparecen.
 */
public interface PlantillaExamenRepositorio extends JpaRepository<PlantillaExamen, Long> {

	/**
	 * @param visibilidad visibilidad
	 * @param texto       texto a buscar en el título ({@code null} = todas)
	 * @param pageable    página
	 * @return plantillas con esa visibilidad
	 */
	@Query("""
			select p from PlantillaExamen p
			 where p.visibilidad = :visibilidad
			   and (:texto is null or lower(p.titulo) like lower(concat('%', :texto, '%')))""")
	Page<PlantillaExamen> conVisibilidad(Visibilidad visibilidad, String texto, Pageable pageable);

	/**
	 * @param autorId  autor
	 * @param pageable página
	 * @return plantillas del autor
	 */
	Page<PlantillaExamen> findByAutorId(Long autorId, Pageable pageable);

	/**
	 * @param empresaId empresa
	 * @return plantillas de la empresa, por título
	 */
	java.util.List<PlantillaExamen> findByEmpresaIdOrderByTitulo(Long empresaId);
}
