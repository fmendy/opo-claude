package es.oposiciones;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.usuario.ServicioUsuario;
import es.oposiciones.usuario.Usuario;
import es.oposiciones.usuario.acceso.ServicioAcceso;

/**
 * Base de las pruebas de integración: contexto completo, MySQL real y utilidades para
 * obtener sesiones reales (enlace de un solo uso canjeado por HTTP).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class PruebaIntegracion {

	@Autowired
	protected MockMvc mvc;

	@Autowired
	protected ServicioUsuario usuarios;

	@Autowired
	protected ServicioAcceso acceso;

	/**
	 * Sesión obtenida por la vía real.
	 *
	 * @param usuarioId     id del usuario
	 * @param tokenAcceso   JWT
	 * @param tokenRefresco token de refresco
	 */
	protected record Sesion(long usuarioId, String tokenAcceso, String tokenRefresco) {
		/**
		 * @return valor de la cabecera Authorization
		 */
		public String bearer() {
			return "Bearer " + tokenAcceso;
		}
	}

	/**
	 * Crea (si no existe) un usuario con esos roles e inicia sesión canjeando un enlace.
	 *
	 * @param nick  nick
	 * @param roles roles
	 * @return sesión
	 * @throws Exception si la petición falla
	 */
	protected Sesion iniciarSesion(String nick, CodigoRol... roles) throws Exception {
		Usuario u = usuarios.obtenerOCrear(nick, Set.of(roles));
		String enlace = acceso.emitirEnlace(u.getId(), null);
		String json = mvc.perform(post("/api/v1/auth/enlace/canjear").contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\":\"" + enlace + "\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return new Sesion(u.getId(), JsonPath.read(json, "$.tokenAcceso"), JsonPath.read(json, "$.tokenRefresco"));
	}
}
