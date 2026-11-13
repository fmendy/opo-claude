package es.oposiciones.empresa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Registro y verificación de empresas, gestores y sincronización del rol EMPRESA.
 */
class EmpresasTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Test
	void ciclo_de_vida_de_una_empresa() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion propietario = iniciarSesion("emp-prop-" + s, CodigoRol.OPOSITOR);
		Sesion otro = iniciarSesion("emp-otro-" + s, CodigoRol.OPOSITOR);
		String admin = iniciarSesion("emp-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		String nif = dniAleatorio();

		enviar(post("/api/v1/empresas"), propietario.bearer(), datos("Academia " + s, "12345678A", null))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("identificador-fiscal-invalido"));
		String json = enviar(post("/api/v1/empresas"), propietario.bearer(), datos("Academia " + s, nif.toLowerCase(), null))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.estado").value("PENDIENTE_VERIFICACION"))
				.andExpect(jsonPath("$.identificadorFiscal").value(nif))
				.andExpect(jsonPath("$.miRol").value("PROPIETARIO"))
				.andExpect(jsonPath("$.miembros[0].nick").value("emp-prop-" + s))
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(json, "$.id")).longValue();

		enviar(post("/api/v1/empresas"), propietario.bearer(), datos("Otra " + s, dniAleatorio(), null))
				.andExpect(jsonPath("$.codigo").value("solicitud-pendiente"));
		enviar(post("/api/v1/empresas"), otro.bearer(), datos("Copia " + s, nif, null))
				.andExpect(jsonPath("$.codigo").value("identificador-en-uso"));
		// Quien no es miembro no la ve
		mvc.perform(get("/api/v1/empresas/" + id).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/empresas/mias").header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(jsonPath("$.length()").value(0));
		enviar(post("/api/v1/empresas/" + id + "/gestores"), propietario.bearer(), gestor("emp-otro-" + s))
				.andExpect(jsonPath("$.codigo").value("empresa-no-verificada"));

		// Rechazo y reenvío
		enviar(post("/api/v1/admin/empresas/" + id + "/rechazar"), admin, "{\"motivo\":\"Falta la descripción\"}")
				.andExpect(jsonPath("$.estado").value("RECHAZADA"))
				.andExpect(jsonPath("$.motivoEstado").value("Falta la descripción"));
		long version = version(id, propietario);
		enviar(put("/api/v1/empresas/" + id), propietario.bearer(), datos("Academia " + s, nif, version))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.estado").value("PENDIENTE_VERIFICACION"))
				.andExpect(jsonPath("$.motivoEstado").doesNotExist());
		assertThat(tieneRolEmpresa(propietario.usuarioId())).isFalse();

		// Verificación: el propietario recibe el rol EMPRESA
		enviar(post("/api/v1/admin/empresas/" + id + "/verificar"), admin, "")
				.andExpect(jsonPath("$.estado").value("VERIFICADA"))
				.andExpect(jsonPath("$.fechaVerificacion").exists());
		assertThat(tieneRolEmpresa(propietario.usuarioId())).isTrue();
		mvc.perform(get("/api/v1/admin/empresas?estado=VERIFICADA&tamano=100").header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(jsonPath("$.contenido[*].id", hasItem((int) id)));
		version = version(id, propietario);
		enviar(put("/api/v1/empresas/" + id), propietario.bearer(), datos("Academia " + s, dniAleatorio(), version))
				.andExpect(jsonPath("$.codigo").value("identificador-no-modificable"));

		// Gestores
		enviar(post("/api/v1/empresas/" + id + "/gestores"), propietario.bearer(), gestor("emp-otro-" + s))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.miembros.length()").value(2));
		assertThat(tieneRolEmpresa(otro.usuarioId())).isTrue();
		mvc.perform(get("/api/v1/empresas/" + id).header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(jsonPath("$.miRol").value("GESTOR"));
		enviar(post("/api/v1/empresas/" + id + "/gestores"), otro.bearer(), gestor("emp-admin-" + s))
				.andExpect(status().isNotFound());
		mvc.perform(delete("/api/v1/empresas/" + id + "/miembros/" + propietario.usuarioId())
				.header(HttpHeaders.AUTHORIZATION, propietario.bearer()))
				.andExpect(jsonPath("$.codigo").value("propietario-no-se-quita"));
		mvc.perform(delete("/api/v1/empresas/" + id + "/miembros/" + otro.usuarioId())
				.header(HttpHeaders.AUTHORIZATION, otro.bearer()))
				.andExpect(status().isNoContent());
		assertThat(tieneRolEmpresa(otro.usuarioId())).isFalse();

		// Suspensión y reactivación
		enviar(post("/api/v1/admin/empresas/" + id + "/suspender"), admin, "{\"motivo\":\"Uso indebido\"}")
				.andExpect(jsonPath("$.estado").value("SUSPENDIDA"));
		assertThat(tieneRolEmpresa(propietario.usuarioId())).isFalse();
		enviar(post("/api/v1/admin/empresas/" + id + "/suspender"), admin, "{\"motivo\":\"Otra vez\"}")
				.andExpect(jsonPath("$.codigo").value("transicion-no-permitida"));
		enviar(post("/api/v1/admin/empresas/" + id + "/verificar"), admin, "")
				.andExpect(jsonPath("$.estado").value("VERIFICADA"));
		assertThat(tieneRolEmpresa(propietario.usuarioId())).isTrue();

		// Historial de auditoría
		mvc.perform(get("/api/v1/admin/auditoria/empresa/" + id).header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(status().isOk());
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String bearer, String cuerpo) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
				.content(cuerpo));
	}

	private long version(long id, Sesion s) throws Exception {
		String json = mvc.perform(get("/api/v1/empresas/" + id).header(HttpHeaders.AUTHORIZATION, s.bearer()))
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(json, "$.version")).longValue();
	}

	private boolean tieneRolEmpresa(long usuarioId) {
		return jdbc.sql("SELECT COUNT(*) FROM usuario_rol WHERE usuario_id = ? AND rol_id = ?")
				.params(usuarioId, CodigoRol.EMPRESA.id()).query(Long.class).single() > 0;
	}

	private static String gestor(String nick) {
		return "{\"nick\":\"" + nick + "\"}";
	}

	private static String datos(String nombre, String nif, Long version) {
		return "{\"nombre\":\"" + nombre + "\",\"identificadorFiscal\":\"" + nif + "\""
				+ (version == null ? "" : ",\"version\":" + version) + "}";
	}

	/**
	 * @return DNI válido al azar, para no chocar con otras pruebas en la misma base de datos
	 */
	static String dniAleatorio() {
		int numero = ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
		return numero + String.valueOf("TRWAGMYFPDXBNJZSQVHLCKE".charAt(numero % 23));
	}
}
