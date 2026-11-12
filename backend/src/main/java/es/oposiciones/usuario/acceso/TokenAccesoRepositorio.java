package es.oposiciones.usuario.acceso;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Repositorio de {@link TokenAcceso}.
 */
public interface TokenAccesoRepositorio extends JpaRepository<TokenAcceso, Long> {

	/**
	 * @param hashToken SHA-256 del token
	 * @param tipoId    tipo de token
	 * @return token si existe
	 */
	Optional<TokenAcceso> findByHashTokenAndTipoId(String hashToken, Long tipoId);

	/**
	 * Marca el token como usado solo si aún no lo estaba. Es atómico: si dos peticiones
	 * canjean el mismo enlace a la vez, solo una obtiene 1.
	 *
	 * @param id    id del token
	 * @param ahora instante del canje
	 * @return filas actualizadas (0 o 1)
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update TokenAcceso t set t.usado = true, t.fechaUso = :ahora where t.id = :id and t.usado = false")
	int marcarUsado(Long id, Instant ahora);
}
