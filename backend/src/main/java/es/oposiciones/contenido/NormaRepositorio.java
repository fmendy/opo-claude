package es.oposiciones.contenido;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Repositorio de {@link Norma}. Las eliminadas nunca aparecen.
 */
public interface NormaRepositorio extends JpaRepository<Norma, Long> {

	/**
	 * @param texto    texto a buscar en título o identificador (puede ser {@code null})
	 * @param pageable paginación
	 * @return normas que coinciden
	 */
	@Query("""
			select n from Norma n
			 where :texto is null
			    or lower(n.titulo) like lower(concat('%', :texto, '%'))
			    or lower(n.identificadorBoe) like lower(concat('%', :texto, '%'))""")
	Page<Norma> buscar(String texto, Pageable pageable);

	/**
	 * @param identificadorBoe identificador BOE
	 * @return si ya existe una norma no eliminada con ese identificador
	 */
	boolean existsByIdentificadorBoe(String identificadorBoe);
}
