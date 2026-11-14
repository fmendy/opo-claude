package es.oposiciones.moderacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Solicitud de retirada por derechos de autor (plan §6): formulario público sin cuenta y
 * resolución por un administrador; aceptarla retira la pregunta.
 */
class SolicitudRetiradaTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Test
	void el_titular_pide_retirar_una_pregunta_y_un_administrador_decide() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion autor = iniciarSesion("ret-autor-" + s, CodigoRol.OPOSITOR);
		String admin = iniciarSesion("ret-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		String json = mvc.perform(post("/api/v1/preguntas").header(HttpHeaders.AUTHORIZATION, autor.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("{\"enunciado\":\"Pregunta copiada de un libro " + s
						+ "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},{\"texto\":\"No\"}],\"publicar\":true}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long pregunta = ((Number) JsonPath.read(json, "$.id")).longValue();

		// El formulario muestra el enunciado (sin sesión), nunca de una pregunta que no sea pública
		mvc.perform(get("/api/v1/solicitudes-retirada/pregunta/" + pregunta))
				.andExpect(jsonPath("$.enunciado").value("Pregunta copiada de un libro " + s))
				.andExpect(jsonPath("$.opciones").doesNotExist());
		mvc.perform(get("/api/v1/solicitudes-retirada/pregunta/999999999")).andExpect(status().isNotFound());

		// Validaciones del formulario (sin sesión)
		solicitar(pregunta, "editorial@ejemplo.es", false).andExpect(status().isBadRequest());
		solicitar(pregunta, "no-es-un-email", true).andExpect(status().isBadRequest());
		solicitar(999_999_999L, "editorial@ejemplo.es", true).andExpect(status().isNotFound());
		long primera = ((Number) JsonPath.read(solicitar(pregunta, "editorial@ejemplo.es", true)
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
		long segunda = ((Number) JsonPath.read(solicitar(pregunta, "autora@ejemplo.es", true)
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();

		// Cola del administrador
		mvc.perform(get("/api/v1/admin/solicitudes-retirada?tamano=100").header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(jsonPath("$.contenido[*].id", hasItem((int) primera)))
				.andExpect(jsonPath("$.contenido[?(@.id == " + primera + ")].enunciado")
						.value(hasItem("Pregunta copiada de un libro " + s)));

		// Rechazar exige motivo; una vez resuelta no se vuelve a resolver
		resolver(admin, primera, "{\"aceptar\":false}").andExpect(jsonPath("$.codigo").value("motivo-obligatorio"));
		resolver(admin, primera, "{\"aceptar\":false,\"nota\":\"No se aporta la obra\"}")
				.andExpect(jsonPath("$.estado").value("RECHAZADA"));
		resolver(admin, primera, "{\"aceptar\":true}").andExpect(jsonPath("$.codigo").value("solicitud-resuelta"));
		assertThat(estadoPregunta(pregunta)).isEqualTo(3L);

		// Aceptarla retira la pregunta: deja de poder corregirse y ya no admite más solicitudes
		resolver(admin, segunda, "{\"aceptar\":true}")
				.andExpect(jsonPath("$.estado").value("ACEPTADA"))
				.andExpect(jsonPath("$.estadoPregunta").value("RETIRADA"));
		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
		mvc.perform(post("/api/v1/preguntas/" + pregunta + "/corregir").contentType(MediaType.APPLICATION_JSON)
				.content("{\"versionId\":" + version + "}")).andExpect(status().isNotFound());
		solicitar(pregunta, "otra@ejemplo.es", true).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/admin/auditoria/solicitud-retirada/" + segunda).header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(status().isOk());
	}

	private org.springframework.test.web.servlet.ResultActions solicitar(long pregunta, String email, boolean declaracion)
			throws Exception {
		return mvc.perform(post("/api/v1/solicitudes-retirada").contentType(MediaType.APPLICATION_JSON).content("""
				{"preguntaId":%d,"nombre":"Editorial Ejemplo","email":"%s","relacion":"REPRESENTANTE",
				 "obra":"Manual de Derecho Administrativo, 3.ª edición",
				 "descripcion":"La pregunta reproduce literalmente el ejercicio 12 del capítulo 4.","declaracion":%s}"""
				.formatted(pregunta, email, declaracion)));
	}

	private org.springframework.test.web.servlet.ResultActions resolver(String admin, long id, String cuerpo) throws Exception {
		return mvc.perform(post("/api/v1/admin/solicitudes-retirada/" + id + "/resolver").header(HttpHeaders.AUTHORIZATION, admin)
				.contentType(MediaType.APPLICATION_JSON).content(cuerpo));
	}

	private long estadoPregunta(long pregunta) {
		return jdbc.sql("SELECT estado_id FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
	}
}
