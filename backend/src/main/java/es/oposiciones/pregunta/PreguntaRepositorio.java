package es.oposiciones.pregunta;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import jakarta.persistence.LockModeType;

/**
 * Repositorio de {@link Pregunta}. Las eliminadas nunca aparecen.
 */
public interface PreguntaRepositorio extends JpaRepository<Pregunta, Long> {

	/**
	 * @param autorId  autor
	 * @param estado   estado (opcional)
	 * @param pageable paginación
	 * @return preguntas del autor con su versión actual
	 */
	@EntityGraph(attributePaths = "versionActual")
	@Query("""
			select p from Pregunta p where p.autorId = :autorId and (:estado is null or p.estado = :estado)
			   and (:vigencia = false or p.revisionVigencia = true)""")
	Page<Pregunta> delAutor(Long autorId, EstadoPregunta estado, boolean vigencia, Pageable pageable);

	/**
	 * @param empresaId empresa
	 * @param estado    estado (opcional)
	 * @param vigencia  solo las pendientes de revisar su vigencia
	 * @param pageable  paginación
	 * @return preguntas de la empresa con su versión actual
	 */
	@EntityGraph(attributePaths = "versionActual")
	@Query("""
			select p from Pregunta p where p.empresaId = :empresaId and (:estado is null or p.estado = :estado)
			   and (:vigencia = false or p.revisionVigencia = true)""")
	Page<Pregunta> deEmpresa(Long empresaId, EstadoPregunta estado, boolean vigencia, Pageable pageable);

	/**
	 * @param estado   estado (opcional)
	 * @param texto    texto a buscar en el enunciado actual (opcional)
	 * @param pageable paginación
	 * @return preguntas que cumplen los filtros
	 */
	@EntityGraph(attributePaths = "versionActual")
	@Query("""
			select p from Pregunta p join p.versionActual v
			 where (:estado is null or p.estado = :estado)
			   and (:texto is null or lower(v.enunciado) like lower(concat('%', :texto, '%')))
			   and (:vigencia = false or p.revisionVigencia = true)""")
	Page<Pregunta> buscar(EstadoPregunta estado, String texto, boolean vigencia, Pageable pageable);

	/**
	 * @param temaId tema
	 * @return si alguna pregunta no eliminada usa el tema
	 */
	boolean existsByTemasId(Long temaId);

	/**
	 * @param categoriaId categoría
	 * @return si alguna pregunta no eliminada usa la categoría
	 */
	boolean existsByCategoriasId(Long categoriaId);

	/**
	 * @param hash hash normalizado
	 * @return ids de preguntas no eliminadas cuya versión actual tiene ese hash
	 */
	@Query("select p.id from Pregunta p join p.versionActual v where v.hashNormalizado = :hash")
	List<Long> conHash(String hash);

	/**
	 * Lee la pregunta bloqueando su fila hasta el final de la transacción, para que dos
	 * operaciones simultáneas (p. ej. dos reportes que alcanzan el umbral) no se pisen.
	 *
	 * @param id pregunta
	 * @return pregunta bloqueada
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Pregunta p where p.id = :id")
	Optional<Pregunta> bloquear(long id);
}
