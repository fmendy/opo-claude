package es.oposiciones.comun.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Documentación OpenAPI de la API ({@code /v3/api-docs} y {@code /swagger-ui.html}).
 *
 * <p>Es el contrato del que el frontend genera su cliente tipado.</p>
 */
@Configuration
public class ConfiguracionOpenApi {

	/**
	 * Describe la API y el esquema de seguridad Bearer JWT.
	 *
	 * @return definición OpenAPI
	 */
	@Bean
	OpenAPI definicionOpenApi() {
		return new OpenAPI()
				.info(new Info()
						.title("API de preparación de oposiciones")
						.version("v1")
						.description("API REST única para la web, la futura app móvil y el bot de Telegram."))
				.components(new Components().addSecuritySchemes("jwt",
						new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
				.addSecurityItem(new SecurityRequirement().addList("jwt"));
	}
}
