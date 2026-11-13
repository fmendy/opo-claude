package es.oposiciones.empresa;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import es.oposiciones.empresa.CatalogosEmpresa.EstadoEmpresa;

/**
 * Acceso a {@link MiembroEmpresa}.
 */
public interface MiembroEmpresaRepositorio extends JpaRepository<MiembroEmpresa, Long> {

	/**
	 * @param usuarioId usuario
	 * @return empresas a las que pertenece
	 */
	List<MiembroEmpresa> findByUsuarioId(Long usuarioId);

	/**
	 * @param empresaId empresa
	 * @return sus miembros, por fecha de alta
	 */
	List<MiembroEmpresa> findByEmpresaIdOrderByFechaCreacion(Long empresaId);

	/**
	 * @param empresaId empresa
	 * @param usuarioId usuario
	 * @return pertenencia, si existe
	 */
	Optional<MiembroEmpresa> findByEmpresaIdAndUsuarioId(Long empresaId, Long usuarioId);

	/**
	 * @param usuarioId usuario
	 * @param estado    estado de la empresa
	 * @return si pertenece a alguna empresa (no eliminada) en ese estado
	 */
	@Query("""
			select count(m) > 0 from MiembroEmpresa m, Empresa e
			where e.id = m.empresaId and m.usuarioId = :usuarioId and e.estado = :estado""")
	boolean perteneceAEmpresaEn(Long usuarioId, EstadoEmpresa estado);
}
