package es.oposiciones.pregunta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Preguntas versionadas: alta, validaciones, versionado, propiedad, estados y vetos.
 */
class PreguntasTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private Sesion admin;
	private Sesion autor;
	private long tema;
	private long categoria;
	private long norma;

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-preguntas", CodigoRol.ADMINISTRADOR);
		autor = iniciarSesion("autor-preguntas", CodigoRol.OPOSITOR);
		long opo = crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Opo preguntas " + System.nanoTime()
				+ "\",\"nivel\":\"C2\"}");
		tema = crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Constitución\"}");
		categoria = crear(admin, "/api/v1/admin/categorias", "{\"nombre\":\"Cat " + System.nanoTime() + "\"}");
		norma = crear(admin, "/api/v1/admin/normas", "{\"titulo\":\"Constitución Española " + System.nanoTime() + "\"}");
	}

	private String pregunta(String enunciado, String opciones) {
		return """
				{"enunciado":"%s","explicacion":"Art. 1.3 CE","opciones":%s,
				 "categoriaIds":[%d],"temaIds":[%d],"origen":"LIBRO","detalleOrigen":"Manual 2026",
				 "fundamentos":[{"normaId":%d,"articulo":"art. 1.3"}]}""".formatted(enunciado, opciones, categoria, tema,
				norma);
	}

	private static final String OPCIONES = """
			[{"texto":"La Monarquía parlamentaria","correcta":true},{"texto":"La República"},
			 {"texto":"Ninguna de las anteriores","posicionFija":true}]""";

	@Test
	void ciclo_de_vida_y_versionado() throws Exception {
		String creada = como(autor, post("/api/v1/preguntas"), pregunta("¿Cuál es la forma política del Estado?", OPCIONES))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.estado").value("BORRADOR"))
				.andExpect(jsonPath("$.visibilidad").value("PUBLICA"))
				.andExpect(jsonPath("$.dificultad").value("MEDIA"))
				.andExpect(jsonPath("$.numeroVersion").value(1))
				.andExpect(jsonPath("$.opciones[0].correcta").value(true))
				.andExpect(jsonPath("$.temas[0].oposicionTitulo").value(containsString("Opo preguntas")))
				.andExpect(jsonPath("$.fundamentos[0].articulo").value("art. 1.3"))
				.andExpect(jsonPath("$.avisos", hasSize(0)))
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(creada, "$.id")).longValue();
		long opcionV1 = ((Number) JsonPath.read(creada, "$.opciones[0].id")).longValue();
		long v = ((Number) JsonPath.read(creada, "$.version")).longValue();

		// Solo cambian metadatos: misma versión de contenido
		String r = como(autor, put("/api/v1/preguntas/{id}", id), pregunta("¿Cuál es la forma política del Estado?", OPCIONES)
				.replace("Manual 2026", "Manual 2027").replace("}]}", "}],\"version\":" + v + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.numeroVersion").value(1))
				.andExpect(jsonPath("$.detalleOrigen").value("Manual 2027"))
				.andReturn().getResponse().getContentAsString();
		long vObsoleta = v;
		v = ((Number) JsonPath.read(r, "$.version")).longValue();

		// Cambia el enunciado: versión 2; la versión 1 se conserva intacta
		como(autor, put("/api/v1/preguntas/{id}", id), pregunta("Según la CE, ¿cuál es la forma política del Estado español?",
				OPCIONES).replace("}]}", "}],\"version\":" + v + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.numeroVersion").value(2));
		como(autor, get("/api/v1/preguntas/{id}/versiones", id), null)
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[1].numeroVersion").value(1))
				.andExpect(jsonPath("$[1].enunciado").value("¿Cuál es la forma política del Estado?"))
				.andExpect(jsonPath("$[1].opciones[0].id").value(opcionV1));

		// Versión obsoleta
		como(autor, put("/api/v1/preguntas/{id}", id), pregunta("Otro enunciado distinto", OPCIONES)
				.replace("}]}", "}],\"version\":" + vObsoleta + "}"))
				.andExpect(status().isConflict());

		// Publicar y despublicar
		como(autor, post("/api/v1/preguntas/{id}/publicar", id), null).andExpect(jsonPath("$.estado").value("ACTIVA"));
		como(autor, post("/api/v1/preguntas/{id}/despublicar", id), null).andExpect(jsonPath("$.estado").value("BORRADOR"));

		// Propiedad: otro opositor no la ve (404, no 403); el administrador sí
		Sesion otro = iniciarSesion("otro-autor", CodigoRol.OPOSITOR);
		como(otro, get("/api/v1/preguntas/{id}", id), null).andExpect(status().isNotFound());
		como(otro, post("/api/v1/preguntas/{id}/publicar", id), null).andExpect(status().isNotFound());
		como(admin, get("/api/v1/preguntas/{id}", id), null).andExpect(status().isOk());
		como(admin, get("/api/v1/admin/preguntas").param("texto", "forma política"), null)
				.andExpect(jsonPath("$.contenido[*].id", hasItem((int) id)));

		// Estados de moderación: el autor no puede publicar una en revisión ni editar una retirada
		jdbc.sql("UPDATE pregunta SET estado_id = 4 WHERE id = ?").param(id).update();
		como(autor, post("/api/v1/preguntas/{id}/publicar", id), null)
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("estado-de-moderacion"));
		jdbc.sql("UPDATE pregunta SET estado_id = 5 WHERE id = ?").param(id).update();
		long versionActual = jdbc.sql("SELECT version FROM pregunta WHERE id = ?").param(id).query(Long.class).single();
		como(autor, put("/api/v1/preguntas/{id}", id), pregunta("Intento de edición de retirada", OPCIONES)
				.replace("}]}", "}],\"version\":" + versionActual + "}"))
				.andExpect(jsonPath("$.codigo").value("pregunta-retirada"));

		// Vetos: tema y categoría en uso no se pueden borrar
		como(admin, delete("/api/v1/admin/temas/{id}", tema), null)
				.andExpect(jsonPath("$.codigo").value("tema-con-preguntas"));
		como(admin, delete("/api/v1/admin/categorias/{id}", categoria), null)
				.andExpect(jsonPath("$.codigo").value("categoria-con-preguntas"));

		// Borrado lógico
		como(autor, delete("/api/v1/preguntas/{id}", id), null).andExpect(status().isNoContent());
		como(autor, get("/api/v1/preguntas/{id}", id), null).andExpect(status().isNotFound());
		como(autor, get("/api/v1/preguntas").param("tamano", "100"), null)
				.andExpect(jsonPath("$.contenido[*].id", org.hamcrest.Matchers.not(hasItem((int) id))));
		como(admin, delete("/api/v1/admin/temas/{id}", tema), null).andExpect(status().isNoContent());
	}

	@Test
	void validaciones_del_contenido() throws Exception {
		como(autor, post("/api/v1/preguntas"), pregunta("Sin correcta ninguna aquí", """
				[{"texto":"A"},{"texto":"B"}]""")).andExpect(jsonPath("$.codigo").value("una-correcta"));
		como(autor, post("/api/v1/preguntas"), pregunta("Dos correctas a la vez", """
				[{"texto":"A","correcta":true},{"texto":"B","correcta":true}]""")).andExpect(jsonPath("$.codigo").value("una-correcta"));
		como(autor, post("/api/v1/preguntas"), pregunta("Una sola opción posible", """
				[{"texto":"A","correcta":true}]""")).andExpect(jsonPath("$.codigo").value("numero-opciones"));
		como(autor, post("/api/v1/preguntas"), pregunta("Opciones repetidas aquí", """
				[{"texto":"Madrid","correcta":true},{"texto":"  madrid. "}]""")).andExpect(jsonPath("$.codigo").value("opciones-repetidas"));
		como(autor, post("/api/v1/preguntas"), pregunta("Con <script>alert(1)</script> dentro", OPCIONES))
				.andExpect(jsonPath("$.codigo").value("html-no-permitido"));
		// Los signos < y & sueltos sí se permiten (textos legales y matemáticos)
		como(autor, post("/api/v1/preguntas"), pregunta("Si a < b y b < c & c > 0, entonces", """
				[{"texto":"a < c","correcta":true},{"texto":"a > c"}]""")).andExpect(status().isCreated());
		como(autor, post("/api/v1/preguntas"), """
				{"tipo":"DESARROLLO","enunciado":"Desarrolla el título preliminar de la CE","opciones":[{"texto":"x"}]}""")
				.andExpect(jsonPath("$.codigo").value("desarrollo-sin-opciones"));
		como(autor, post("/api/v1/preguntas"), """
				{"tipo":"DESARROLLO","enunciado":"Desarrolla el título preliminar de la CE","publicar":true}""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.estado").value("ACTIVA"))
				.andExpect(jsonPath("$.opciones", hasSize(0)));
		como(autor, post("/api/v1/preguntas"), pregunta("Tema que no existe en la BD", OPCIONES)
				.replace("\"temaIds\":[" + tema + "]", "\"temaIds\":[999999]"))
				.andExpect(jsonPath("$.codigo").value("tema-inexistente"));
		como(autor, post("/api/v1/preguntas"), pregunta("Origen con valor inventado", OPCIONES).replace("LIBRO", "INVENTADO"))
				.andExpect(jsonPath("$.codigo").value("valor-catalogo-desconocido"));
	}

	@Test
	void avisos_para_el_editor() throws Exception {
		String opciones = """
				[{"texto":"Uno","correcta":true},{"texto":"Dos"},{"texto":"Todas las anteriores"}]""";
		como(autor, post("/api/v1/preguntas"), pregunta("Pregunta con avisos de editor", opciones))
				.andExpect(jsonPath("$.avisos[0]").value(containsString("posición fija")));
		como(autor, post("/api/v1/preguntas"), pregunta("PREGUNTA con avisos de editor!", opciones))
				.andExpect(jsonPath("$.avisos[*]", hasItem(containsString("mismo contenido"))));
	}

	@Test
	void la_base_de_datos_impide_dos_opciones_correctas() throws Exception {
		String creada = como(autor, post("/api/v1/preguntas"), pregunta("Pregunta para probar el índice", OPCIONES))
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(creada, "$.id")).longValue();
		long version = jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(id).query(Long.class).single();
		assertThatThrownBy(() -> jdbc.sql("""
				INSERT INTO opcion_respuesta (pregunta_version_id, orden, texto, es_correcta) VALUES (?, 99, 'Otra', 1)""")
				.param(version).update())
				.isInstanceOf(DataIntegrityViolationException.class);
		List<Long> correctas = jdbc.sql("SELECT id FROM opcion_respuesta WHERE pregunta_version_id = ? AND es_correcta")
				.param(version).query(Long.class).list();
		assertThat(correctas).hasSize(1);
	}

	@Test
	void permisos() throws Exception {
		Sesion empresa = iniciarSesion("empresa-preguntas", CodigoRol.EMPRESA);
		como(empresa, post("/api/v1/preguntas"), pregunta("Empresa intentando crear pública", OPCIONES))
				.andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/preguntas").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isUnauthorized());
		como(autor, get("/api/v1/admin/preguntas"), null).andExpect(status().isForbidden());
	}

	private ResultActions como(Sesion s, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		peticion.header(HttpHeaders.AUTHORIZATION, s.bearer());
		if (json != null) {
			peticion.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return mvc.perform(peticion);
	}

	private long crear(Sesion s, String ruta, String json) throws Exception {
		String r = como(s, post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(r, "$.id")).longValue();
	}
}
