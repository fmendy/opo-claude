package es.oposiciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import es.oposiciones.catalogo.CodigoRol;

/**
 * Toda la API de administración ({@code /api/v1/admin/**}) es solo para administradores:
 * recorre cada endpoint registrado y comprueba que un anónimo recibe 401 y un opositor o
 * una empresa, 403. Cubre automáticamente los endpoints que se añadan después.
 */
class SoloAdministradoresTest extends PruebaIntegracion {

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mapeos;

	@Test
	void ningun_endpoint_de_administracion_admite_a_quien_no_es_administrador() throws Exception {
		String opositor = iniciarSesion("solo-admin-opositor", CodigoRol.OPOSITOR).bearer();
		String empresa = iniciarSesion("solo-admin-empresa", CodigoRol.OPOSITOR, CodigoRol.EMPRESA).bearer();
		List<String> probados = new ArrayList<>();
		for (var info : mapeos.getHandlerMethods().keySet()) {
			for (String patron : info.getPatternValues()) {
				if (!patron.startsWith("/api/v1/admin")) {
					continue;
				}
				String ruta = patron.replaceAll("\\{[^}]+}", "1");
				var metodos = info.getMethodsCondition().getMethods();
				for (RequestMethod m : metodos.isEmpty() ? List.of(RequestMethod.GET) : metodos) {
					HttpMethod metodo = HttpMethod.valueOf(m.name());
					mvc.perform(request(metodo, ruta).contentType(MediaType.APPLICATION_JSON).content("{}"))
							.andExpect(status().isUnauthorized());
					mvc.perform(request(metodo, ruta).header(HttpHeaders.AUTHORIZATION, opositor)
							.contentType(MediaType.APPLICATION_JSON).content("{}"))
							.andExpect(status().isForbidden());
					mvc.perform(request(metodo, ruta).header(HttpHeaders.AUTHORIZATION, empresa)
							.contentType(MediaType.APPLICATION_JSON).content("{}"))
							.andExpect(status().isForbidden());
					probados.add(m + " " + patron);
				}
			}
		}
		// Comprobación de que el recorrido encuentra los endpoints (oposiciones, revisión, empresas...)
		assertThat(probados).hasSizeGreaterThan(30)
				.anyMatch(p -> p.contains("/api/v1/admin/empresas"))
				.anyMatch(p -> p.contains("/api/v1/admin/auditoria"));
	}
}
