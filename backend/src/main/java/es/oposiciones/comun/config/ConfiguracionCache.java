package es.oposiciones.comun.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * Activa la caché en memoria (Caffeine). Los nombres y la política se configuran en
 * {@code spring.cache.*}; si el volumen crece se sustituirá por Redis sin tocar el código.
 */
@Configuration
@EnableCaching
public class ConfiguracionCache {

	/** Caché de valores de catálogo. */
	public static final String CATALOGOS = "catalogos";
}
