package es.oposiciones.portal;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Portal público: catálogo y ficha de oposiciones, enlaces de interés, contacto y preguntas
 * obsoletas (solo salen, con aviso, en su examen oficial).
 */
class PortalTest extends PruebaIntegracion {

	@Test
	void catalogo_y_ficha_de_una_oposicion_y_pregunta_obsoleta() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("portal-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		long opo = id(crear(admin, "/api/v1/admin/oposiciones",
				"{\"titulo\":\"Cuerpo de Bibliotecas " + s + "\",\"descripcion\":\"Escala de ayudantes\",\"nivel\":\"A2\"}"));
		long tema = id(crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Catalogación\"}"));
		long categoria = id(crear(admin, "/api/v1/admin/categorias", "{\"nombre\":\"Biblioteconomía " + s + "\"}"));
		long convocatoria = id(crear(admin, "/api/v1/admin/convocatorias", """
				{"oposicionId":%d,"titulo":"Convocatoria 2026 %s","fechaConvocatoria":"2026-03-01","plazasConvocadas":40,
				 "enlaces":[{"titulo":"Bases","url":"https://www.boe.es/","tipo":"%s"}]}""".formatted(opo, s, tipoEnlace())));
		long vigente = pregunta(admin, "Regla de catalogación vigente " + s, tema, categoria);
		long obsoleta = pregunta(admin, "Regla de catalogación derogada " + s, tema, categoria);

		// Catálogo con filtros por texto, nivel y categoría
		mvc.perform(get("/api/v1/oposiciones/catalogo").param("texto", "Bibliotecas " + s))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].nivel").value("A2"))
				.andExpect(jsonPath("$[0].preguntas").value(2))
				.andExpect(jsonPath("$[0].convocatorias").value(1))
				.andExpect(jsonPath("$[0].ultimaConvocatoria").value("2026-03-01"));
		mvc.perform(get("/api/v1/oposiciones/catalogo").param("texto", s).param("nivel", "C1"))
				.andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/api/v1/oposiciones/catalogo").param("categoriaId", String.valueOf(categoria)))
				.andExpect(jsonPath("$[*].id", hasItem((int) opo)));
		mvc.perform(get("/api/v1/oposiciones/catalogo").param("categoriaId", "999999999"))
				.andExpect(jsonPath("$[*].id", not(hasItem((int) opo))));

		// Ficha: convocatorias con enlaces, temario y categorías con sus preguntas
		mvc.perform(get("/api/v1/oposiciones/{id}/ficha", opo))
				.andExpect(jsonPath("$.oposicion.titulo").value("Cuerpo de Bibliotecas " + s))
				.andExpect(jsonPath("$.preguntas").value(2))
				.andExpect(jsonPath("$.convocatorias[0].id").value(convocatoria))
				.andExpect(jsonPath("$.convocatorias[0].plazasConvocadas").value(40))
				.andExpect(jsonPath("$.convocatorias[0].enlaces[0].titulo").value("Bases"))
				.andExpect(jsonPath("$.temas[0].titulo").value("Catalogación"))
				.andExpect(jsonPath("$.temas[0].preguntas").value(2))
				.andExpect(jsonPath("$.categorias[0].id").value(categoria))
				.andExpect(jsonPath("$.examenes", hasSize(0)));
		mvc.perform(get("/api/v1/oposiciones/999999999/ficha")).andExpect(status().isNotFound());

		// Examen oficial publicado con las dos preguntas
		String e = crear(admin, "/api/v1/admin/examenes-oficiales", """
				{"convocatoriaId":%d,"titulo":"Ejercicio %s","puntosAcierto":1,"puntosFallo":0,"puntosBlanco":0,"publicado":true}"""
				.formatted(convocatoria, s));
		long examen = ((Number) JsonPath.read(e, "$.resumen.id")).longValue();
		enviar(admin, put("/api/v1/admin/examenes-oficiales/{id}/preguntas", examen),
				"{\"preguntas\":[{\"preguntaId\":%d},{\"preguntaId\":%d}]}".formatted(vigente, obsoleta))
				.andExpect(status().isOk());

		// Un opositor no puede marcar como obsoleta una pregunta ajena; el administrador sí
		String opositor = iniciarSesion("portal-opositor-" + s, CodigoRol.OPOSITOR).bearer();
		enviar(opositor, post("/api/v1/preguntas/{id}/obsoleta", obsoleta), "{\"obsoleta\":true}")
				.andExpect(status().isNotFound());
		enviar(admin, post("/api/v1/preguntas/{id}/obsoleta", obsoleta), "{\"obsoleta\":true,\"motivo\":\"Norma derogada\"}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.obsoleta").value(true))
				.andExpect(jsonPath("$.motivoObsoleta").value("Norma derogada"));

		// Fuera del examen deja de contar y de salir en la práctica...
		mvc.perform(get("/api/v1/oposiciones/{id}/ficha", opo))
				.andExpect(jsonPath("$.preguntas").value(1))
				.andExpect(jsonPath("$.examenes[0].id").value(examen));
		for (int i = 0; i < 5; i++) {
			mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON)
					.content("{\"temaIds\":[" + tema + "]}"))
					.andExpect(jsonPath("$.id").value(vigente));
		}
		// ... ni en plantillas
		enviar(admin, post("/api/v1/plantillas"), "{\"titulo\":\"Con obsoleta " + s + "\",\"preguntaIds\":[" + obsoleta + "]}")
				.andExpect(status().isUnprocessableContent());

		// ... pero sigue en su examen oficial, con el aviso
		mvc.perform(get("/api/v1/examenes/oficiales/{id}/preguntas", examen))
				.andExpect(jsonPath("$.preguntas", hasSize(2)))
				.andExpect(jsonPath("$.preguntas[?(@.preguntaId == " + obsoleta + ")].obsoleta").value(hasItem(true)))
				.andExpect(jsonPath("$.preguntas[?(@.preguntaId == " + obsoleta + ")].motivoObsoleta").value(hasItem("Norma derogada")))
				.andExpect(jsonPath("$.preguntas[?(@.preguntaId == " + vigente + ")].obsoleta").value(hasItem(false)));

		// Se puede volver a poner en circulación
		enviar(admin, post("/api/v1/preguntas/{id}/obsoleta", obsoleta), "{\"obsoleta\":false,\"motivo\":\"x\"}")
				.andExpect(jsonPath("$.obsoleta").value(false))
				.andExpect(jsonPath("$.motivoObsoleta").doesNotExist());
	}

	@Test
	void enlaces_de_interes_por_categoria() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("enlaces-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		String opositor = iniciarSesion("enlaces-opositor-" + s, CodigoRol.OPOSITOR).bearer();

		// Los de la migración, sin sesión
		mvc.perform(get("/api/v1/enlaces"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].nombre", hasItem("Boletines y normativa")))
				.andExpect(jsonPath("$[0].enlaces[0].url").value("https://www.boe.es/"));

		// Solo administración
		mvc.perform(get("/api/v1/admin/enlaces").header(HttpHeaders.AUTHORIZATION, opositor)).andExpect(status().isForbidden());

		long categoria = id(crear(admin, "/api/v1/admin/enlaces/categorias", "{\"nombre\":\"Academias " + s + "\",\"orden\":9}"));
		crearConEstado(admin, "/api/v1/admin/enlaces/categorias", "{\"nombre\":\"academias " + s + "\"}")
				.andExpect(jsonPath("$.codigo").value("categoria-duplicada"));
		crearConEstado(admin, "/api/v1/admin/enlaces", "{\"categoriaId\":%d,\"titulo\":\"Malo\",\"url\":\"javascript:alert(1)\"}"
				.formatted(categoria)).andExpect(status().isBadRequest());
		String enlace = crear(admin, "/api/v1/admin/enlaces", """
				{"categoriaId":%d,"titulo":"Recurso %s","url":"https://example.org/","descripcion":"Apuntes"}"""
				.formatted(categoria, s));
		long id = id(enlace);
		mvc.perform(get("/api/v1/enlaces"))
				.andExpect(jsonPath("$[?(@.id == " + categoria + ")].enlaces[0].titulo").value(hasItem("Recurso " + s)));

		// Desactivado no sale en el pie; la versión leída es obligatoria
		enviar(admin, put("/api/v1/admin/enlaces/{id}", id), """
				{"categoriaId":%d,"titulo":"Recurso %s","url":"https://example.org/","activo":false,"version":99}"""
				.formatted(categoria, s)).andExpect(status().isConflict());
		enviar(admin, put("/api/v1/admin/enlaces/{id}", id), """
				{"categoriaId":%d,"titulo":"Recurso %s","url":"https://example.org/","activo":false,"version":%d}"""
				.formatted(categoria, s, ((Number) JsonPath.read(enlace, "$.version")).longValue()))
				.andExpect(jsonPath("$.activo").value(false));
		mvc.perform(get("/api/v1/enlaces")).andExpect(jsonPath("$[*].id", not(hasItem((int) categoria))));

		// Una categoría con enlaces no se borra
		mvc.perform(delete("/api/v1/admin/enlaces/categorias/{id}", categoria).header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(jsonPath("$.codigo").value("categoria-con-enlaces"));
		mvc.perform(delete("/api/v1/admin/enlaces/{id}", id).header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(status().isNoContent());
		mvc.perform(delete("/api/v1/admin/enlaces/categorias/{id}", categoria).header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/admin/enlaces/categorias").header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(jsonPath("$[*].id", not(hasItem((int) categoria))));
	}

	@Test
	void contacto_llega_a_la_bandeja_de_administracion() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("contacto-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion opositor = iniciarSesion("contacto-opositor-" + s, CodigoRol.OPOSITOR);

		// Sin sesión hace falta un email para responder
		contacto(null, "{\"asunto\":\"Duda " + s + "\",\"mensaje\":\"¿Tenéis exámenes de 2024?\"}")
				.andExpect(jsonPath("$.codigo").value("email-obligatorio"));
		contacto(null, "{\"asunto\":\"Duda\",\"mensaje\":\"corto\",\"email\":\"a@ejemplo.es\"}").andExpect(status().isBadRequest());
		long anonimo = id(contacto(null, """
				{"nombre":"Ana","email":"ana@ejemplo.es","asunto":"Duda %s","mensaje":"¿Tenéis exámenes de 2024?"}""".formatted(s))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
		// Con sesión queda vinculado al usuario
		id(contacto(opositor.bearer(), "{\"asunto\":\"Sugerencia " + s + "\",\"mensaje\":\"Añadid modo oscuro, por favor.\"}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());

		mvc.perform(get("/api/v1/admin/contacto").header(HttpHeaders.AUTHORIZATION, opositor.bearer()))
				.andExpect(status().isForbidden());
		mvc.perform(get("/api/v1/admin/contacto?tamano=100").header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(jsonPath("$.contenido[?(@.id == " + anonimo + ")].email").value(hasItem("ana@ejemplo.es")))
				.andExpect(jsonPath("$.contenido[?(@.asunto == 'Sugerencia " + s + "')].nick").value(hasItem("contacto-opositor-" + s)));

		enviar(admin, post("/api/v1/admin/contacto/{id}/atender", anonimo), "{\"nota\":\"Respondido por email\"}")
				.andExpect(status().isNoContent());
		enviar(admin, post("/api/v1/admin/contacto/{id}/atender", anonimo), "{}")
				.andExpect(jsonPath("$.codigo").value("mensaje-atendido"));
		mvc.perform(get("/api/v1/admin/contacto?atendidos=true&tamano=100").header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(jsonPath("$.contenido[?(@.id == " + anonimo + ")].nota").value(hasItem("Respondido por email")));

		// Entra en «mis datos»
		mvc.perform(get("/api/v1/cuenta/exportacion").header(HttpHeaders.AUTHORIZATION, opositor.bearer()))
				.andExpect(jsonPath("$.contacto[0].asunto").value("Sugerencia " + s));
	}

	private ResultActions contacto(String bearer, String json) throws Exception {
		MockHttpServletRequestBuilder p = post("/api/v1/contacto").contentType(MediaType.APPLICATION_JSON).content(json);
		return mvc.perform(bearer == null ? p : p.header(HttpHeaders.AUTHORIZATION, bearer));
	}

	private String tipoEnlace() throws Exception {
		String json = mvc.perform(get("/api/v1/catalogos/tipo-enlace")).andReturn().getResponse().getContentAsString();
		return JsonPath.read(json, "$[0].codigo");
	}

	private long pregunta(String admin, String enunciado, long tema, long categoria) throws Exception {
		return id(crear(admin, "/api/v1/preguntas", """
				{"enunciado":"%s","temaIds":[%d],"categoriaIds":[%d],"publicar":true,
				 "opciones":[{"texto":"Sí","correcta":true},{"texto":"No"}]}""".formatted(enunciado, tema, categoria)));
	}

	private ResultActions enviar(String bearer, MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions crearConEstado(String bearer, String ruta, String json) throws Exception {
		return enviar(bearer, post(ruta), json);
	}

	private String crear(String bearer, String ruta, String json) throws Exception {
		return crearConEstado(bearer, ruta, json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
