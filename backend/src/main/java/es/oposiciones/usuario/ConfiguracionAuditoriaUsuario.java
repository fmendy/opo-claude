package es.oposiciones.usuario;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import es.oposiciones.auditoria.RegistroAuditable;

/**
 * Publica el historial de usuarios en la pantalla de auditoría.
 */
@Configuration
public class ConfiguracionAuditoriaUsuario {

	/**
	 * Valores de un usuario en una revisión (sin credenciales).
	 *
	 * @param id             id
	 * @param nick           nick
	 * @param email          email
	 * @param aliasTelegram  alias de Telegram
	 * @param telegramChatId id de chat
	 * @param estado         código de estado
	 */
	public record UsuarioHistorico(Long id, String nick, String email, String aliasTelegram, Long telegramChatId,
			String estado) {
	}

	/**
	 * @return registro de usuario para el historial
	 */
	@Bean
	RegistroAuditable<Usuario> historialUsuario() {
		return new RegistroAuditable<>("usuario", Usuario.class, u -> new UsuarioHistorico(u.getId(), u.getNick(),
				u.getEmail(), u.getAliasTelegram(), u.getTelegramChatId(),
				u.getEstado() == null ? null : u.getEstado().getCodigo()));
	}
}
