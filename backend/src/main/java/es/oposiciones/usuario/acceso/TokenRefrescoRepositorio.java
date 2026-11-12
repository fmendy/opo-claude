package es.oposiciones.usuario.acceso;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Repositorio de {@link TokenRefresco}.
 */
public interface TokenRefrescoRepositorio extends JpaRepository<TokenRefresco, Long> {

	/**
	 * @param hashToken SHA-256 del token
	 * @return token si existe
	 */
	Optional<TokenRefresco> findByHashToken(String hashToken);

	/**
	 * Revoca un token solo si seguía vigente (rotación atómica).
	 *
	 * @param id id del token
	 * @return filas actualizadas (0 o 1)
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update TokenRefresco t set t.revocado = true where t.id = :id and t.revocado = false")
	int revocar(Long id);

	/**
	 * Revoca todos los tokens de un dispositivo (cierre de sesión o reutilización detectada).
	 *
	 * @param dispositivo identificador del dispositivo
	 * @return filas actualizadas
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update TokenRefresco t set t.revocado = true where t.dispositivo = :dispositivo and t.revocado = false")
	int revocarDispositivo(String dispositivo);
}
