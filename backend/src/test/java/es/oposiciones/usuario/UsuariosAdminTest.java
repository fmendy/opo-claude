package es.oposiciones.usuario;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Suspensión de cuentas desde la administración: el suspendido no puede renovar la sesión ni volver
 * a entrar, el cambio queda auditado con su motivo y hay reglas que impiden suspender a quien no se
 * debe.
 */
class UsuariosAdminTest extends PruebaIntegracion {

	@Test
	void suspender_y_reactivar_una_cuenta() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("usradm-admin-" + s, CodigoRol.ADMINISTRADOR);
		Sesion opositor = iniciarSesion("usradm-opositor-" + s, CodigoRol.OPOSITOR);

		String lista = mvc.perform(get("/api/v1/admin/usuarios").param("texto", "usradm-opositor-" + s)
				.header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElementos").value(1))
				.andExpect(jsonPath("$.contenido[0].estado").value("ACTIVO"))
				.andExpect(jsonPath("$.contenido[0].roles", hasItem("OPOSITOR")))
				.andReturn().getResponse().getContentAsString();
		long version = ((Number) JsonPath.read(lista, "$.contenido[0].version")).longValue();

		// Versión obsoleta: 409
		suspension(admin, opositor.usuarioId(), true, version + 7, null).andExpect(status().isConflict());

		suspension(admin, opositor.usuarioId(), true, version, "Spam en los reportes").andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/admin/usuarios").param("texto", "usradm-opositor-" + s).param("estado", "SUSPENDIDO")
				.header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(jsonPath("$.totalElementos").value(1));
		// El token de refresco ya no vale y no puede volver a entrar
		mvc.perform(post("/api/v1/auth/refrescar").contentType(MediaType.APPLICATION_JSON)
				.content("{\"tokenRefresco\":\"" + opositor.tokenRefresco() + "\"}"))
				.andExpect(status().isUnauthorized());
		String enlace = acceso.emitirEnlace(opositor.usuarioId(), null);
		mvc.perform(post("/api/v1/auth/enlace/canjear").contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\":\"" + enlace + "\"}"))
				.andExpect(status().isUnauthorized());
		// Queda en el historial con el motivo
		mvc.perform(get("/api/v1/admin/auditoria/usuario/{id}", opositor.usuarioId())
				.header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].motivo", hasItem("Suspensión de la cuenta: Spam en los reportes")));

		// Reactivar
		suspension(admin, opositor.usuarioId(), false, version + 1, null).andExpect(status().isNoContent());
		iniciarSesion("usradm-opositor-" + s, CodigoRol.OPOSITOR);
	}

	@Test
	void reglas_de_la_suspension() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion admin = iniciarSesion("usradm-a1-" + s, CodigoRol.ADMINISTRADOR);
		Sesion otroAdmin = iniciarSesion("usradm-a2-" + s, CodigoRol.ADMINISTRADOR);
		Sesion opositor = iniciarSesion("usradm-o-" + s, CodigoRol.OPOSITOR);
		long vAdmin = usuarios.obtener(admin.usuarioId()).getVersion();
		long vOtro = usuarios.obtener(otroAdmin.usuarioId()).getVersion();

		suspension(admin, admin.usuarioId(), true, vAdmin, null)
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("suspenderse-a-si-mismo"));
		suspension(admin, otroAdmin.usuarioId(), true, vOtro, null)
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("suspender-administrador"));
		// Usuarios reservados del sistema e inexistentes: 404
		suspension(admin, 1, true, 0, null).andExpect(status().isNotFound());
		suspension(admin, 999_999_999, true, 0, null).andExpect(status().isNotFound());
		// Solo administradores
		suspension(opositor, opositor.usuarioId(), true, 0, null).andExpect(status().isForbidden());
	}

	private ResultActions suspension(Sesion quien, long id, boolean suspendido, long version, String motivo)
			throws Exception {
		return mvc.perform(post("/api/v1/admin/usuarios/{id}/suspension", id)
				.header(HttpHeaders.AUTHORIZATION, quien.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"suspendido\":%s,\"version\":%d%s}".formatted(suspendido, version,
						motivo == null ? "" : ",\"motivo\":\"" + motivo + "\"")));
	}
}
