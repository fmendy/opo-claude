package es.oposiciones.contenido;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Contenido oficial: temario, convocatorias con enlaces, datos y temario numerado,
 * categorías y normas, con sus reglas de integridad y permisos.
 */
class ContenidoOficialTest extends PruebaIntegracion {

	private Sesion admin;

	@BeforeEach
	void iniciar() throws Exception {
		admin = iniciarSesion("admin-contenido", CodigoRol.ADMINISTRADOR);
	}

	@Test
	void convocatoria_completa_con_temario_numerado() throws Exception {
		long opo = crear("/api/v1/admin/oposiciones", """
				{"titulo":"Administrativo del Estado","nivel":"C1"}""");
		long t1 = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"La Constitución\",\"orden\":1}");
		long t2 = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"El Gobierno\",\"orden\":2}");
		long t3 = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Las Cortes\",\"orden\":3}");

		long conv = crear("/api/v1/admin/convocatorias", """
				{"oposicionId":%d,"titulo":"Convocatoria 2026","fechaConvocatoria":"2026-03-15",
				 "enlaceBoe":"https://www.boe.es/diario_boe/txt.php?id=BOE-A-2026-1","plazasConvocadas":500,
				 "plazasDiscapacidad":35,"promocionInterna":false,
				 "enlaces":[{"titulo":"Bases","url":"https://ejemplo.es/bases.pdf","tipo":"BASES"}],
				 "datos":[{"tipo":"TASA","valor":"15,30 euros"},{"tipo":"TITULACION","valor":"Bachiller"}]}"""
				.formatted(opo));

		// Lectura pública con enlaces y datos en orden
		mvc.perform(get("/api/v1/convocatorias/{id}", conv))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.oposicionTitulo").value("Administrativo del Estado"))
				.andExpect(jsonPath("$.enlaces[0].tipoNombre").value("Bases"))
				.andExpect(jsonPath("$.datos[*].tipo", contains("TASA", "TITULACION")));
		mvc.perform(get("/api/v1/oposiciones/{id}/convocatorias", opo))
				.andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(get("/api/v1/oposiciones/{id}/temas", opo))
				.andExpect(jsonPath("$[*].titulo", contains("La Constitución", "El Gobierno", "Las Cortes")));

		// Temario de la convocatoria con su propia numeración
		admin(put("/api/v1/admin/convocatorias/{id}/temas", conv), """
				{"temas":[{"temaId":%d,"numero":1},{"temaId":%d,"numero":2}]}""".formatted(t1, t3))
				.andExpect(status().isOk());
		// Renumerar intercambiando números (comprueba que no chocan los índices únicos)
		admin(put("/api/v1/admin/convocatorias/{id}/temas", conv), """
				{"temas":[{"temaId":%d,"numero":2},{"temaId":%d,"numero":1},{"temaId":%d,"numero":3}]}"""
				.formatted(t1, t3, t2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].titulo", contains("Las Cortes", "La Constitución", "El Gobierno")));
		mvc.perform(get("/api/v1/convocatorias/{id}/temas", conv))
				.andExpect(jsonPath("$[0].numero").value(1))
				.andExpect(jsonPath("$[0].titulo").value("Las Cortes"));

		// Reglas del temario
		admin(put("/api/v1/admin/convocatorias/{id}/temas", conv), """
				{"temas":[{"temaId":%d,"numero":1},{"temaId":%d,"numero":1}]}""".formatted(t1, t2))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("numero-repetido"));
		long otraOpo = crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Otra\",\"nivel\":\"A2\"}");
		long ajeno = crear("/api/v1/admin/temas", "{\"oposicionId\":" + otraOpo + ",\"titulo\":\"Ajeno\",\"orden\":1}");
		admin(put("/api/v1/admin/convocatorias/{id}/temas", conv), """
				{"temas":[{"temaId":%d,"numero":1}]}""".formatted(ajeno))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("tema-de-otra-oposicion"));

		// Borrados protegidos
		mvc.perform(delete("/api/v1/admin/temas/{id}", t1).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("tema-en-convocatoria"));
		mvc.perform(delete("/api/v1/admin/oposiciones/{id}", opo).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(jsonPath("$.codigo").value("oposicion-con-convocatorias"));
		mvc.perform(delete("/api/v1/admin/oposiciones/{id}", otraOpo).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(jsonPath("$.codigo").value("oposicion-con-temario"));

		// Modificar la convocatoria sustituye enlaces y datos; el historial lo refleja
		admin(put("/api/v1/admin/convocatorias/{id}", conv), """
				{"titulo":"Convocatoria 2026 (corrección)","plazasConvocadas":520,"promocionInterna":false,
				 "enlaces":[],"datos":[{"tipo":"PLAZO_SOLICITUD","valor":"20 días hábiles"}],"version":0}""")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.enlaces", hasSize(0)))
				.andExpect(jsonPath("$.datos[0].tipo").value("PLAZO_SOLICITUD"));
		mvc.perform(get("/api/v1/admin/auditoria/convocatoria/{id}", conv).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0].valores.enlaces", hasSize(1)))
				.andExpect(jsonPath("$[0].valores.datos", hasSize(2)))
				.andExpect(jsonPath("$[1].valores.datos", hasSize(1)));

		// Si la oposición se desactiva, su contenido deja de ser público
		admin(put("/api/v1/admin/oposiciones/{id}", opo), """
				{"titulo":"Administrativo del Estado","nivel":"C1","activa":false,"version":0}""")
				.andExpect(status().isOk());
		mvc.perform(get("/api/v1/convocatorias/{id}", conv)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/oposiciones/{id}/temas", opo)).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/admin/oposiciones/{id}/temas", opo).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isOk());
	}

	@Test
	void validaciones_de_convocatoria() throws Exception {
		long opo = crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Validaciones\",\"nivel\":\"C2\"}");
		admin(post("/api/v1/admin/convocatorias"), """
				{"oposicionId":%d,"titulo":"X","enlaces":[{"titulo":"Malo","url":"javascript:alert(1)","tipo":"BOE"}]}"""
				.formatted(opo))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errores[0].campo").value("enlaces[0].url"));
		admin(post("/api/v1/admin/convocatorias"), """
				{"oposicionId":%d,"titulo":"X","enlaces":[{"titulo":"Raro","url":"https://a.es","tipo":"NO_EXISTE"}]}"""
				.formatted(opo))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("valor-catalogo-desconocido"));
		admin(post("/api/v1/admin/convocatorias"), """
				{"oposicionId":%d,"titulo":"X","plazasConvocadas":10,"plazasDiscapacidad":11}""".formatted(opo))
				.andExpect(jsonPath("$.codigo").value("plazas-incoherentes"));
	}

	@Test
	void categorias_y_normas() throws Exception {
		long opo = crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Con categorías\",\"nivel\":\"A1\"}");
		long tema = crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\",\"orden\":1}");

		long cat = crear("/api/v1/admin/categorias", "{\"nombre\":\"Derecho constitucional\",\"temaIds\":[" + tema + "]}");
		crear("/api/v1/admin/categorias", "{\"nombre\":\"Informática\"}");
		admin(post("/api/v1/admin/categorias"), "{\"nombre\":\"derecho CONSTITUCIONAL\"}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("categoria-repetida"));
		mvc.perform(get("/api/v1/categorias").param("tema", String.valueOf(tema)))
				.andExpect(jsonPath("$[*].nombre", contains("Derecho constitucional")));
		mvc.perform(get("/api/v1/categorias/{id}", cat))
				.andExpect(jsonPath("$.temaIds[0]").value(tema));

		// Borrar el tema lo quita de la categoría
		mvc.perform(delete("/api/v1/admin/temas/{id}", tema).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/categorias/{id}", cat)).andExpect(jsonPath("$.temaIds", hasSize(0)));

		long norma = crear("/api/v1/admin/normas", """
				{"titulo":"Constitución Española","identificadorBoe":"BOE-A-1978-31229",
				 "url":"https://www.boe.es/buscar/act.php?id=BOE-A-1978-31229"}""");
		admin(post("/api/v1/admin/normas"), "{\"titulo\":\"Copia\",\"identificadorBoe\":\"BOE-A-1978-31229\"}")
				.andExpect(status().isConflict());
		admin(post("/api/v1/admin/normas"), "{\"titulo\":\"Mal\",\"identificadorBoe\":\"1978\"}")
				.andExpect(status().isBadRequest());
		mvc.perform(get("/api/v1/admin/normas").param("texto", "constitu").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(jsonPath("$.contenido[0].id").value(norma));
		// La búsqueda es pública (los autores citan normas en sus preguntas); crear sigue siendo de administración
		mvc.perform(get("/api/v1/normas").param("texto", "constitu"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contenido[0].id").value(norma));
		mvc.perform(post("/api/v1/admin/normas").contentType(MediaType.APPLICATION_JSON).content("{\"titulo\":\"X\"}"))
				.andExpect(status().isUnauthorized());

		// Modificar y borrar normas
		admin(put("/api/v1/admin/normas/{id}", norma), """
				{"titulo":"Constitución Española de 1978","identificadorBoe":"BOE-A-1978-31229","vigente":true,
				 "fechaUltimaRevision":"2026-11-01","version":0}""")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fechaUltimaRevision").value("2026-11-01"));
		admin(put("/api/v1/admin/normas/{id}", norma), "{\"titulo\":\"Otra\",\"version\":0}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("version-obsoleta"));
		long derogada = crear("/api/v1/admin/normas", "{\"titulo\":\"Ley derogada\",\"vigente\":false}");
		mvc.perform(get("/api/v1/admin/normas/{id}", derogada).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(jsonPath("$.vigente").value(false));
		mvc.perform(delete("/api/v1/admin/normas/{id}", derogada).param("version", "0")
				.header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/admin/normas/{id}", derogada).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isNotFound());

		// Modificar y borrar categorías
		admin(put("/api/v1/admin/categorias/{id}", cat), "{\"nombre\":\"Informática\",\"version\":1}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.codigo").value("categoria-repetida"));
		admin(put("/api/v1/admin/categorias/{id}", cat), """
				{"nombre":"Derecho constitucional","descripcion":"Constitución y TC","version":1}""")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.descripcion").value("Constitución y TC"));
		admin(put("/api/v1/admin/categorias/{id}", cat), "{\"nombre\":\"X\",\"temaIds\":[999999],\"version\":2}")
				.andExpect(jsonPath("$.codigo").value("tema-inexistente"));
		mvc.perform(delete("/api/v1/admin/categorias/{id}", cat).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/categorias/{id}", cat)).andExpect(status().isNotFound());
	}

	@Test
	void solo_administradores_mantienen_contenido() throws Exception {
		Sesion opositor = iniciarSesion("opositor-contenido", CodigoRol.OPOSITOR);
		for (String ruta : new String[] { "/api/v1/admin/temas", "/api/v1/admin/convocatorias",
				"/api/v1/admin/categorias", "/api/v1/admin/normas" }) {
			mvc.perform(post(ruta).header(HttpHeaders.AUTHORIZATION, opositor.bearer())
					.contentType(MediaType.APPLICATION_JSON).content("{}"))
					.andExpect(status().isForbidden());
			mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content("{}"))
					.andExpect(status().isUnauthorized());
		}
	}

	private ResultActions admin(MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private long crear(String ruta, String json) throws Exception {
		String respuesta = admin(post(ruta), json).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(respuesta, "$.id")).longValue();
	}
}
