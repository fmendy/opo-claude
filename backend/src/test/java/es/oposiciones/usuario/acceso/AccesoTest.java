package es.oposiciones.usuario.acceso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.comun.seguridad.Tokens;

/**
 * Enlaces de un solo uso y rotación de tokens de refresco con detección de reutilización.
 */
class AccesoTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Test
	void un_enlace_solo_se_puede_canjear_una_vez_y_no_se_guarda_en_claro() throws Exception {
		long id = usuarios.obtenerOCrear("enlace-unico", Set.of(CodigoRol.OPOSITOR)).getId();
		String token = acceso.emitirEnlace(id, "10.0.0.1");

		Long enClaro = jdbc.sql("SELECT COUNT(*) FROM token_acceso WHERE hash_token = ?").param(token)
				.query(Long.class).single();
		Long conHash = jdbc.sql("SELECT COUNT(*) FROM token_acceso WHERE hash_token = ?").param(Tokens.hash(token))
				.query(Long.class).single();
		assertThat(enClaro).isZero();
		assertThat(conHash).isOne();

		canjear(token).andExpect(status().isOk());
		canjear(token).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.codigo").value("credenciales-invalidas"));
		canjear("token-inventado").andExpect(status().isUnauthorized());
	}

	@Test
	void reutilizar_un_refresco_rotado_revoca_todo_el_dispositivo() throws Exception {
		Sesion s = iniciarSesion("refresco-rotatorio", CodigoRol.OPOSITOR);

		String r2 = JsonPath.read(refrescar(s.tokenRefresco()).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(), "$.tokenRefresco");
		assertThat(r2).isNotEqualTo(s.tokenRefresco());

		// Alguien presenta el token ya rotado: se asume robo
		refrescar(s.tokenRefresco()).andExpect(status().isUnauthorized());
		// ...y el token legítimo más reciente también queda revocado
		refrescar(r2).andExpect(status().isUnauthorized());
	}

	@Test
	void salir_revoca_la_sesion() throws Exception {
		Sesion s = iniciarSesion("cierre-sesion", CodigoRol.OPOSITOR);
		mvc.perform(post("/api/v1/auth/salir").contentType(MediaType.APPLICATION_JSON)
				.content("{\"tokenRefresco\":\"" + s.tokenRefresco() + "\"}"))
				.andExpect(status().isNoContent());
		refrescar(s.tokenRefresco()).andExpect(status().isUnauthorized());
	}

	private org.springframework.test.web.servlet.ResultActions canjear(String token) throws Exception {
		return mvc.perform(post("/api/v1/auth/enlace/canjear").contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\":\"" + token + "\"}"));
	}

	private org.springframework.test.web.servlet.ResultActions refrescar(String token) throws Exception {
		return mvc.perform(post("/api/v1/auth/refrescar").contentType(MediaType.APPLICATION_JSON)
				.content("{\"tokenRefresco\":\"" + token + "\"}"));
	}
}
