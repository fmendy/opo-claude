package es.oposiciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/**
 * Comprueba que el contrato OpenAPI se publica y lo exporta a
 * {@code target/openapi/openapi.json}, de donde el frontend genera su cliente tipado
 * ({@code npm run api:generar}).
 */
class ContratoOpenApiTest extends PruebaIntegracion {

	@Test
	void exporta_el_contrato_openapi() throws Exception {
		String json = mvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
		assertThat(json).contains("/api/v1/oposiciones", "/api/v1/auth/enlace/canjear");
		Path destino = Path.of("target", "openapi", "openapi.json");
		Files.createDirectories(destino.getParent());
		Files.writeString(destino, json, StandardCharsets.UTF_8);
	}
}
