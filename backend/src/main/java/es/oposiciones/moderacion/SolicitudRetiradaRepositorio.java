package es.oposiciones.moderacion;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import es.oposiciones.moderacion.CatalogosModeracion.EstadoSolicitud;

/**
 * Acceso a {@link SolicitudRetirada}.
 */
public interface SolicitudRetiradaRepositorio extends JpaRepository<SolicitudRetirada, Long> {

	/**
	 * @param estado   estado
	 * @param pageable paginación
	 * @return solicitudes en ese estado
	 */
	Page<SolicitudRetirada> findByEstado(EstadoSolicitud estado, Pageable pageable);
}
