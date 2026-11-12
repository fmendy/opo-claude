package es.oposiciones.usuario;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositorio de {@link Usuario}.
 */
public interface UsuarioRepositorio extends JpaRepository<Usuario, Long> {

	/**
	 * @param nick nick exacto
	 * @return usuario si existe
	 */
	Optional<Usuario> findByNick(String nick);

	/**
	 * @param chatId id de chat de Telegram
	 * @return usuario si existe
	 */
	Optional<Usuario> findByTelegramChatId(Long chatId);
}
