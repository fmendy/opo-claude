package es.oposiciones.empresa;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a {@link Grupo} (solo los no eliminados).
 */
public interface GrupoRepositorio extends JpaRepository<Grupo, Long> {

	/**
	 * @param empresaId empresa
	 * @return sus grupos, por título
	 */
	List<Grupo> findByEmpresaIdOrderByTitulo(Long empresaId);

	/**
	 * @param ids ids
	 * @return grupos con esos ids
	 */
	List<Grupo> findByIdIn(Collection<Long> ids);
}
