package es.oposiciones.oposicion;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import es.oposiciones.auditoria.RegistroAuditable;

/**
 * Publica el historial de oposiciones en la pantalla de auditoría.
 */
@Configuration
public class ConfiguracionAuditoriaOposicion {

	/**
	 * @param mapper conversor a DTO
	 * @return registro de oposición para el historial
	 */
	@Bean
	RegistroAuditable<Oposicion> historialOposicion(OposicionMapper mapper) {
		return new RegistroAuditable<>("oposicion", Oposicion.class, mapper::aDto);
	}
}
