package es.oposiciones;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Punto de entrada del backend de la aplicación de preparación de oposiciones.
 *
 * <p>Monolito modular: cada paquete de primer nivel ({@code catalogo}, {@code oposicion},
 * {@code usuario}, {@code auditoria}...) es un módulo de negocio y {@code comun} contiene
 * la infraestructura compartida. Todas las fechas se guardan y procesan en UTC.</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AplicacionOposiciones {

	/**
	 * Arranca la aplicación fijando la zona horaria de la JVM a UTC.
	 *
	 * @param args argumentos de línea de comandos
	 */
	public static void main(String[] args) {
		TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
		SpringApplication.run(AplicacionOposiciones.class, args);
	}
}
