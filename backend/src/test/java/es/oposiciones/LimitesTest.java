package es.oposiciones;

import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import es.oposiciones.catalogo.CodigoRol;

/**
 * Límites de peticiones (plan §10): por IP para anónimos, por usuario con sesión, y 429
 * con {@code Retry-After} al superarlos.
 */
@TestPropertySource(properties = { "opo.limites.habilitado=true", "opo.limites.aleatoria-anonimo=3",
		"opo.limites.aleatoria-usuario=5", "opo.limites.acceso=1000", "opo.limites.reportes=2" })
class LimitesTest extends PruebaIntegracion {

	@Test
	void los_anonimos_se_limitan_por_ip_y_los_usuarios_por_su_cuenta() throws Exception {
		for (int i = 0; i < 3; i++) {
			mvc.perform(aleatoria("10.0.0.1")).andExpect(header().exists("X-RateLimit-Remaining"));
		}
		mvc.perform(aleatoria("10.0.0.1"))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists(HttpHeaders.RETRY_AFTER))
				.andExpect(jsonPath("$.codigo").value("demasiadas-peticiones"));
		// Otra IP tiene su propio contador
		mvc.perform(aleatoria("10.0.0.2")).andExpect(status().is(not(429)));

		// Con sesión, desde la IP ya agotada, cuenta su propio límite (5)
		Sesion s = iniciarSesion("limitado-" + System.nanoTime(), CodigoRol.OPOSITOR);
		for (int i = 0; i < 5; i++) {
			mvc.perform(aleatoria("10.0.0.1").header(HttpHeaders.AUTHORIZATION, s.bearer()))
					.andExpect(status().is(not(429)));
		}
		mvc.perform(aleatoria("10.0.0.1").header(HttpHeaders.AUTHORIZATION, s.bearer()))
				.andExpect(status().isTooManyRequests());
	}

	@Test
	void los_reportes_se_limitan_por_usuario() throws Exception {
		Sesion s = iniciarSesion("reportero-" + System.nanoTime(), CodigoRol.OPOSITOR);
		for (int i = 0; i < 2; i++) {
			// La pregunta no existe: cuenta igualmente, el límite va antes que la lógica
			mvc.perform(reporte(s)).andExpect(status().isNotFound());
		}
		mvc.perform(reporte(s)).andExpect(status().isTooManyRequests());
	}

	private static MockHttpServletRequestBuilder aleatoria(String ip) {
		return post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON).content("{}")
				.with(r -> {
					r.setRemoteAddr(ip);
					return r;
				});
	}

	private static MockHttpServletRequestBuilder reporte(Sesion s) {
		return post("/api/v1/preguntas/999999999/reportes").header(HttpHeaders.AUTHORIZATION, s.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"OBSOLETA\"}");
	}
}
