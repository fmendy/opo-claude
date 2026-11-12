package es.oposiciones.comun.config;

import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import es.oposiciones.comun.seguridad.UsuarioActual;

/**
 * Activa la auditoría de Spring Data JPA.
 *
 * <p>El auditor es el id del usuario autenticado; si no hay usuario (procesos del sistema)
 * se deja {@code NULL}, tal y como define el modelo de datos. {@code fecha_modificacion} solo
 * se rellena en modificaciones reales, no en el alta.</p>
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorActual", modifyOnCreate = false)
public class ConfiguracionJpa {

	/**
	 * Proveedor del usuario que crea o modifica un registro.
	 *
	 * @return id del usuario autenticado, o vacío si actúa el sistema
	 */
	@Bean
	AuditorAware<Long> auditorActual() {
		return () -> Optional.ofNullable(UsuarioActual.idOrNull());
	}
}
