package es.oposiciones.contenido;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Repositorio de {@link Categoria}. Las eliminadas nunca aparecen.
 */
public interface CategoriaRepositorio extends JpaRepository<Categoria, Long> {

	/**
	 * @return categorías globales por nombre
	 */
	List<Categoria> findByEmpresaIdIsNullOrderByNombreAsc();

	/**
	 * @param temaId tema
	 * @return categorías globales relacionadas con el tema
	 */
	@Query("select c from Categoria c join c.temas t where c.empresaId is null and t.id = :temaId order by c.nombre")
	List<Categoria> globalesDeTema(Long temaId);

	/**
	 * @param temaId tema
	 * @return todas las categorías (de cualquier ámbito) relacionadas con el tema
	 */
	@Query("select c from Categoria c join c.temas t where t.id = :temaId")
	List<Categoria> deTema(Long temaId);

	/**
	 * @param nombre nombre sin distinguir mayúsculas
	 * @return si ya existe una categoría global con ese nombre
	 */
	boolean existsByNombreIgnoreCaseAndEmpresaIdIsNull(String nombre);

	/**
	 * @param nombre    nombre
	 * @param empresaId empresa
	 * @return si la empresa ya tiene una categoría con ese nombre
	 */
	boolean existsByNombreIgnoreCaseAndEmpresaId(String nombre, Long empresaId);

	/**
	 * @param empresaIds empresas
	 * @return sus categorías, por nombre
	 */
	List<Categoria> findByEmpresaIdInOrderByNombreAsc(java.util.Collection<Long> empresaIds);
}
