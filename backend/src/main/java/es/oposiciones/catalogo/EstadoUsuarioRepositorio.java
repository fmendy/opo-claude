package es.oposiciones.catalogo;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link EstadoUsuario}.
 */
public interface EstadoUsuarioRepositorio extends JpaRepository<EstadoUsuario, Long> {
}
