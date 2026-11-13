package es.oposiciones.empresa;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import es.oposiciones.empresa.CatalogosEmpresa.EstadoEmpresa;

/**
 * Acceso a {@link Empresa} (solo las no eliminadas).
 */
public interface EmpresaRepositorio extends JpaRepository<Empresa, Long> {

	/**
	 * @param estado   estado buscado
	 * @param pageable paginación
	 * @return empresas en ese estado
	 */
	Page<Empresa> findByEstado(EstadoEmpresa estado, Pageable pageable);

	/**
	 * @param pageable paginación
	 * @return todas las empresas
	 */
	Page<Empresa> findAllBy(Pageable pageable);

	/**
	 * @param ids ids
	 * @return empresas con esos ids, por nombre
	 */
	List<Empresa> findByIdInOrderByNombre(Collection<Long> ids);

	/**
	 * @param identificador identificador fiscal normalizado
	 * @param estados       estados que cuentan
	 * @param id            empresa que se excluye (la que se está modificando; -1 si ninguna)
	 * @return si otra empresa usa ese identificador
	 */
	boolean existsByIdentificadorFiscalAndEstadoInAndIdNot(String identificador, Collection<EstadoEmpresa> estados, long id);
}
