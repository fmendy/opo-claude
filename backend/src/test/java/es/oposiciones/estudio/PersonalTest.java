package es.oposiciones.estudio;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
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
 * Marcadores y notas personales (plan §7.5): solo los ve su dueño, sobre preguntas que
 * puede ver, y alimentan «Mis marcadas» en el repaso.
 */
class PersonalTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion usuario;
	private Sesion otro;
	private String sufijo;
	private long publica;
	private long otraPublica;
	private long borradorAjeno;
	private long borradorPropio;

	@BeforeEach
	void preparar() throws Exception {
		Sesion admin = iniciarSesion("admin-personal", CodigoRol.ADMINISTRADOR);
		sufijo = String.valueOf(System.nanoTime());
		usuario = iniciarSesion("opositor-personal-" + sufijo, CodigoRol.OPOSITOR);
		otro = iniciarSesion("otro-personal-" + sufijo, CodigoRol.OPOSITOR);
		long opo = id(crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Personal " + sufijo + "\",\"nivel\":\"C1\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
		publica = pregunta(admin, "Pública con artículo " + sufijo, tema, true);
		otraPublica = pregunta(admin, "Otra pública " + sufijo, tema, true);
		borradorAjeno = pregunta(otro, "Borrador de otro " + sufijo, tema, false);
		borradorPropio = pregunta(usuario, "Borrador mío " + sufijo, tema, false);
	}

	@Test
	void marcar_y_anotar() throws Exception {
		enviar(usuario, get("/api/v1/preguntas/{id}/personal", publica), null)
				.andExpect(jsonPath("$.marcada").value(false)).andExpect(jsonPath("$.nota").doesNotExist());
		// Marcar es idempotente
		enviar(usuario, put("/api/v1/preguntas/{id}/marcador", publica), null).andExpect(jsonPath("$.marcada").value(true));
		enviar(usuario, put("/api/v1/preguntas/{id}/marcador", publica), null).andExpect(status().isOk());
		nota(usuario, publica, "  Ojo: es el artículo 57, no el 56  ")
				.andExpect(jsonPath("$.nota").value("Ojo: es el artículo 57, no el 56"))
				.andExpect(jsonPath("$.marcada").value(true));
		nota(usuario, publica, "Versión corregida").andExpect(jsonPath("$.nota").value("Versión corregida"));
		nota(usuario, publica, "<b>negrita</b>").andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("html-no-permitido"));
		nota(usuario, otraPublica, "Solo nota");

		// Nadie más los ve
		enviar(otro, get("/api/v1/preguntas/{id}/personal", publica), null).andExpect(jsonPath("$.marcada").value(false))
				.andExpect(jsonPath("$.nota").doesNotExist());

		// Listado con filtros y búsqueda en enunciado o nota
		guardadas(usuario, "TODAS", null).andExpect(jsonPath("$.totalElementos").value(2));
		guardadas(usuario, "MARCADAS", null).andExpect(jsonPath("$.contenido", hasSize(1)))
				.andExpect(jsonPath("$.contenido[0].preguntaId").value(publica))
				.andExpect(jsonPath("$.contenido[0].nota").value("Versión corregida"));
		guardadas(usuario, "NOTAS", null).andExpect(jsonPath("$.totalElementos").value(2));
		guardadas(usuario, "TODAS", "corregida").andExpect(jsonPath("$.contenido", hasSize(1)));
		guardadas(usuario, "TODAS", "Otra pública " + sufijo).andExpect(jsonPath("$.contenido[0].preguntaId").value(otraPublica));
		guardadas(otro, "TODAS", null).andExpect(jsonPath("$.totalElementos").value(0));

		// Una pregunta retirada sigue en la lista, marcada como no disponible
		jdbc.sql("UPDATE pregunta SET estado_id = 5 WHERE id = ?").param(otraPublica).update();
		guardadas(usuario, "NOTAS", "Otra pública").andExpect(jsonPath("$.contenido[0].visible").value(false));

		// Borrar: nota vacía y desmarcar
		nota(usuario, publica, "").andExpect(jsonPath("$.nota").doesNotExist());
		enviar(usuario, delete("/api/v1/preguntas/{id}/marcador", publica), null).andExpect(jsonPath("$.marcada").value(false));
		guardadas(usuario, "MARCADAS", null).andExpect(jsonPath("$.totalElementos").value(0));
	}

	@Test
	void solo_preguntas_que_el_usuario_puede_ver() throws Exception {
		enviar(usuario, put("/api/v1/preguntas/{id}/marcador", borradorAjeno), null).andExpect(status().isNotFound());
		enviar(usuario, put("/api/v1/preguntas/{id}/marcador", borradorPropio), null).andExpect(status().isOk());
		nota(usuario, 999_999_999L, "x").andExpect(status().isNotFound());
		nota(usuario, publica, "x".repeat(ServicioPersonal.MAXIMO_NOTA + 1)).andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/guardadas")).andExpect(status().isUnauthorized());
		guardadas(usuario, "RARAS", null).andExpect(status().isUnprocessableEntity());
	}

	@Test
	void repasar_las_marcadas() throws Exception {
		enviar(usuario, put("/api/v1/preguntas/{id}/marcador", publica), null);
		enviar(usuario, put("/api/v1/preguntas/{id}/marcador", otraPublica), null);
		enviar(usuario, get("/api/v1/repaso/hoy"), null).andExpect(jsonPath("$.marcadas").value(2));
		// La última marcada sale primero; aún no está en el repaso, así que cuenta como caja 1
		enviar(usuario, post("/api/v1/repaso/siguiente"), "{\"modo\":\"MARCADAS\"}")
				.andExpect(jsonPath("$.pregunta.id").value(otraPublica))
				.andExpect(jsonPath("$.caja").value(1))
				.andExpect(jsonPath("$.pendientes").value(2));
		enviar(usuario, post("/api/v1/repaso/siguiente"), "{\"modo\":\"MARCADAS\",\"excluirIds\":[" + otraPublica + "," + publica + "]}")
				.andExpect(status().isNotFound());
	}

	private long pregunta(Sesion s, String enunciado, long tema, boolean publicar) throws Exception {
		return id(crear(s, "/api/v1/preguntas", """
				{"enunciado":"%s","temaIds":[%d],"publicar":%s,
				 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true}]}""".formatted(enunciado, tema, publicar)));
	}

	private ResultActions nota(Sesion s, long pregunta, String texto) throws Exception {
		return enviar(s, put("/api/v1/preguntas/{id}/nota", pregunta), "{\"texto\":\"" + texto + "\"}");
	}

	private ResultActions guardadas(Sesion s, String filtro, String texto) throws Exception {
		MockHttpServletRequestBuilder b = get("/api/v1/guardadas").param("filtro", filtro);
		if (texto != null) {
			b = b.param("texto", texto);
		}
		return enviar(s, b, null);
	}

	private ResultActions enviar(Sesion s, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		MockHttpServletRequestBuilder b = peticion.header(HttpHeaders.AUTHORIZATION, s.bearer());
		if (json != null) {
			b = b.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return mvc.perform(b);
	}

	private String crear(Sesion s, String ruta, String json) throws Exception {
		return mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, s.bearer()).contentType(MediaType.APPLICATION_JSON)
				.content(json)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
