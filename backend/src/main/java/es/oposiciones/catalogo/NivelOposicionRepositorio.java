package es.oposiciones.catalogo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link NivelOposicion}.
 */
public interface NivelOposicionRepositorio extends JpaRepository<NivelOposicion, Long> {

	/**
	 * @param codigo código del nivel
	 * @return nivel si existe
	 */
	Optional<NivelOposicion> findByCodigo(String codigo);
}
