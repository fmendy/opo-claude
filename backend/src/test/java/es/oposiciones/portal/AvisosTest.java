package es.oposiciones.portal;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Avisos generales: la administración los programa entre dos fechas y cualquiera (también sin
 * sesión) ve solo los vigentes.
 */
class AvisosTest extends PruebaIntegracion {

	@Test
	void solo_se_ven_los_vigentes_y_los_gestiona_la_administracion() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("avisos-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		String opositor = iniciarSesion("avisos-opositor-" + s, CodigoRol.OPOSITOR).bearer();
		Instant ahora = Instant.now().truncatedTo(ChronoUnit.SECONDS);

		String vigente = "Mantenimiento del servidor " + s;
		String programado = "Nueva convocatoria " + s;
		String caducado = "Aviso pasado " + s;
		long id = id(enviar(admin, post("/api/v1/admin/avisos"), cuerpo(vigente, true, ahora.minus(Duration.ofHours(1)),
				ahora.plus(Duration.ofDays(1)), null)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.estado").value("VIGENTE")));
		enviar(admin, post("/api/v1/admin/avisos"), cuerpo(programado, false, ahora.plus(Duration.ofDays(2)),
				ahora.plus(Duration.ofDays(3)), null)).andExpect(jsonPath("$.estado").value("PROGRAMADO"));
		enviar(admin, post("/api/v1/admin/avisos"), cuerpo(caducado, false, ahora.minus(Duration.ofDays(3)),
				ahora.minus(Duration.ofDays(2)), null)).andExpect(jsonPath("$.estado").value("CADUCADO"));

		// Sin sesión se ven solo los vigentes
		mvc.perform(get("/api/v1/avisos"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].texto", hasItem(vigente)))
				.andExpect(jsonPath("$[*].texto", not(hasItem(programado))))
				.andExpect(jsonPath("$[*].texto", not(hasItem(caducado))))
				.andExpect(jsonPath("$[?(@.id == " + id + ")].importante", hasItem(true)));

		// La administración los ve todos
		mvc.perform(get("/api/v1/admin/avisos").param("tamano", "100").header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(jsonPath("$.contenido[*].texto", hasItem(caducado)));

		// Reglas: fechas al revés, HTML, versión obsoleta y solo administradores
		enviar(admin, post("/api/v1/admin/avisos"), cuerpo("Al revés " + s, false, ahora, ahora.minusSeconds(60), null))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("fechas-aviso"));
		enviar(admin, post("/api/v1/admin/avisos"), cuerpo("<b>Hola</b>", false, ahora, ahora.plusSeconds(60), null))
				.andExpect(status().isUnprocessableContent());
		enviar(admin, put("/api/v1/admin/avisos/{id}", id), cuerpo(vigente, false, ahora, ahora.plusSeconds(60), 99L))
				.andExpect(status().isConflict());
		enviar(opositor, post("/api/v1/admin/avisos"), cuerpo("Intruso " + s, false, ahora, ahora.plusSeconds(60), null))
				.andExpect(status().isForbidden());

		// Adelantar el fin lo retira; borrarlo también
		enviar(admin, put("/api/v1/admin/avisos/{id}", id),
				cuerpo(vigente, true, ahora.minus(Duration.ofHours(2)), ahora.minus(Duration.ofHours(1)), 0L))
				.andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CADUCADO"));
		mvc.perform(get("/api/v1/avisos")).andExpect(jsonPath("$[*].texto", not(hasItem(vigente))));
		mvc.perform(delete("/api/v1/admin/avisos/{id}", id).param("version", "1").header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(status().isNoContent());
		mvc.perform(delete("/api/v1/admin/avisos/{id}", id).header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(status().isNotFound());
	}

	private static String cuerpo(String texto, boolean importante, Instant inicio, Instant fin, Long version) {
		return "{\"texto\":\"%s\",\"importante\":%s,\"fechaInicio\":\"%s\",\"fechaFin\":\"%s\"%s}".formatted(texto,
				importante, inicio, fin, version == null ? "" : ",\"version\":" + version);
	}

	private ResultActions enviar(String bearer, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private static long id(ResultActions r) throws Exception {
		return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
	}
}
