package es.oposiciones.comun.seguridad;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Configuración de seguridad ({@code opo.seguridad.*}). Los secretos llegan siempre por
 * variables de entorno, nunca desde el repositorio.
 *
 * @param jwtSecreto                 clave HMAC de firma de los JWT (mínimo 32 bytes)
 * @param emisor                     valor del claim {@code iss}
 * @param duracionAcceso             vida del JWT de acceso
 * @param duracionRefresco           vida del token de refresco
 * @param duracionEnlace             vida de los enlaces de acceso de un solo uso
 * @param urlFrontend                URL pública del frontend, para construir enlaces
 * @param corsOrigenes               orígenes permitidos por CORS
 * @param accesoDesarrolloHabilitado si existe el endpoint de acceso de desarrollo (nunca en producción)
 */
@Validated
@ConfigurationProperties("opo.seguridad")
public record PropiedadesSeguridad(
		@NotBlank @Size(min = 32, message = "debe tener al menos 32 caracteres") String jwtSecreto,
		@DefaultValue("oposiciones") String emisor,
		@DefaultValue("15m") Duration duracionAcceso,
		@DefaultValue("30d") Duration duracionRefresco,
		@DefaultValue("10m") Duration duracionEnlace,
		@DefaultValue("http://localhost:5173") String urlFrontend,
		@DefaultValue("http://localhost:5173") List<String> corsOrigenes,
		@DefaultValue("false") boolean accesoDesarrolloHabilitado) {
}
