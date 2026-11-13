package es.oposiciones.empresa;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * Aislamiento de datos entre empresas (criterio de terminado de la fase 4): las preguntas y
 * categorías de una empresa solo las ven su equipo y los alumnos de sus grupos; ni otra
 * empresa, ni sus alumnos, ni los anónimos. Al salir del grupo se dejan de ver.
 */
class AislamientoEmpresasTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Test
	void las_preguntas_y_categorias_de_una_empresa_solo_las_ven_su_equipo_y_sus_alumnos() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("ais-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion equipoA = iniciarSesion("ais-a-" + s, CodigoRol.OPOSITOR);
		Sesion equipoB = iniciarSesion("ais-b-" + s, CodigoRol.OPOSITOR);
		Sesion ana = iniciarSesion("ais-ana-" + s, CodigoRol.OPOSITOR);
		Sesion luis = iniciarSesion("ais-luis-" + s, CodigoRol.OPOSITOR);
		long empresaA = empresaVerificada(equipoA, admin, "A " + s);
		long empresaB = empresaVerificada(equipoB, admin, "B " + s);
		long grupoA = grupoConAlumno(equipoA, empresaA, ana, "ais-ana-" + s);
		grupoConAlumno(equipoB, empresaB, luis, "ais-luis-" + s);

		// Categoría privada de A
		String json = enviar(post("/api/v1/empresas/" + empresaA + "/categorias"), equipoA.bearer(),
				"{\"nombre\":\"Cat A " + s + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		int categoria = JsonPath.read(json, "$.id");
		mvc.perform(get("/api/v1/empresas/" + empresaA + "/categorias").header(HttpHeaders.AUTHORIZATION, equipoB.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/categorias").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$[*].id", hasItem(categoria)));
		mvc.perform(get("/api/v1/categorias").header(HttpHeaders.AUTHORIZATION, luis.bearer()))
				.andExpect(jsonPath("$[*].id", not(hasItem(categoria))));
		mvc.perform(get("/api/v1/categorias")).andExpect(jsonPath("$[*].id", not(hasItem(categoria))));

		// Pregunta de A, publicada en su categoría, y otra en borrador
		json = enviar(post("/api/v1/preguntas"), equipoA.bearer(), pregunta("Pregunta privada de la empresa A " + s, categoria,
				empresaA, true)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.visibilidad").value("EMPRESA"))
				.andExpect(jsonPath("$.empresaId").value(empresaA))
				.andReturn().getResponse().getContentAsString();
		long pregunta = ((Number) JsonPath.read(json, "$.id")).longValue();
		// Otra empresa no puede crear en A ni usar la categoría de A; una pregunta personal tampoco
		enviar(post("/api/v1/preguntas"), equipoB.bearer(), pregunta("Intento de B en la empresa A " + s, null, empresaA, true))
				.andExpect(status().isNotFound());
		enviar(post("/api/v1/preguntas"), equipoB.bearer(), pregunta("Intento de B con categoría de A " + s, categoria,
				empresaB, true)).andExpect(jsonPath("$.codigo").value("categoria-inexistente"));
		enviar(post("/api/v1/preguntas"), equipoA.bearer(), pregunta("Personal con categoría de A " + s, categoria, null, true))
				.andExpect(jsonPath("$.codigo").value("categoria-inexistente"));

		// Búsqueda para plantillas: el alumno de A la encuentra para sus plantillas privadas, no para
		// las públicas; el alumno de B no la encuentra
		String buscar = "/api/v1/preguntas/buscar?texto=privada de la empresa A " + s;
		mvc.perform(get(buscar).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$[*].id", hasItem((int) pregunta)));
		mvc.perform(get(buscar + "&soloPublicas=true").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get(buscar).header(HttpHeaders.AUTHORIZATION, luis.bearer())).andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get("/api/v1/preguntas/buscar?texto=" + pregunta).header(HttpHeaders.AUTHORIZATION, equipoA.bearer()))
				.andExpect(jsonPath("$[0].id").value(pregunta));
		mvc.perform(get(buscar)).andExpect(status().isUnauthorized());

		// Gestión: el equipo de A la edita y la lista; B no
		mvc.perform(get("/api/v1/preguntas/" + pregunta).header(HttpHeaders.AUTHORIZATION, equipoB.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/preguntas/empresa/" + empresaA).header(HttpHeaders.AUTHORIZATION, equipoA.bearer()))
				.andExpect(jsonPath("$.contenido[*].id", hasItem((int) pregunta)));
		mvc.perform(get("/api/v1/preguntas/empresa/" + empresaA).header(HttpHeaders.AUTHORIZATION, equipoB.bearer()))
				.andExpect(status().isNotFound());

		// Práctica: el alumno de A la recibe; el de B y los anónimos no
		String filtro = "{\"categoriaIds\":[" + categoria + "]}";
		json = enviar(post("/api/v1/preguntas/aleatoria"), ana.bearer(), filtro)
				.andExpect(status().isOk()).andExpect(jsonPath("$.id").value(pregunta))
				.andReturn().getResponse().getContentAsString();
		long versionId = ((Number) JsonPath.read(json, "$.versionId")).longValue();
		enviar(post("/api/v1/preguntas/aleatoria"), luis.bearer(), filtro).andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON).content(filtro))
				.andExpect(status().isNotFound());

		// Corrección, marcadores y reportes siguen la misma regla
		String correccion = "{\"versionId\":" + versionId + "}";
		enviar(post("/api/v1/preguntas/" + pregunta + "/corregir"), ana.bearer(), correccion).andExpect(status().isOk());
		enviar(post("/api/v1/preguntas/" + pregunta + "/corregir"), luis.bearer(), correccion).andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/preguntas/" + pregunta + "/corregir").contentType(MediaType.APPLICATION_JSON).content(correccion))
				.andExpect(status().isNotFound());
		mvc.perform(put("/api/v1/preguntas/" + pregunta + "/marcador").header(HttpHeaders.AUTHORIZATION, luis.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(put("/api/v1/preguntas/" + pregunta + "/marcador").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().is2xxSuccessful());
		enviar(post("/api/v1/preguntas/" + pregunta + "/reportes"), luis.bearer(), "{\"motivo\":\"MAL_FORMULADA\"}")
				.andExpect(status().isNotFound());

		// Despublicada (borrador) deja de verse también para sus alumnos
		enviar(post("/api/v1/preguntas/" + pregunta + "/despublicar"), equipoA.bearer(), "").andExpect(status().isOk());
		enviar(post("/api/v1/preguntas/aleatoria"), ana.bearer(), filtro).andExpect(status().isNotFound());
		enviar(post("/api/v1/preguntas/" + pregunta + "/publicar"), equipoA.bearer(), "").andExpect(status().isOk());
		enviar(post("/api/v1/preguntas/aleatoria"), ana.bearer(), filtro).andExpect(status().isOk());

		// Al salir del grupo, el alumno deja de verla
		mvc.perform(delete("/api/v1/mis-grupos/" + grupoA).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().isNoContent());
		enviar(post("/api/v1/preguntas/aleatoria"), ana.bearer(), filtro).andExpect(status().isNotFound());
		enviar(post("/api/v1/preguntas/" + pregunta + "/corregir"), ana.bearer(), correccion).andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/categorias").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$[*].id", not(hasItem(categoria))));

		// Suspendida la empresa, ni su propio equipo la gestiona
		enviar(post("/api/v1/admin/empresas/" + empresaA + "/suspender"), admin, "{\"motivo\":\"Prueba\"}")
				.andExpect(status().isOk());
		mvc.perform(get("/api/v1/preguntas/empresa/" + empresaA).header(HttpHeaders.AUTHORIZATION, equipoA.bearer()))
				.andExpect(status().isNotFound());
	}

	@Test
	void la_empresa_decide_si_su_pregunta_es_publica_o_solo_para_sus_alumnos() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("aisv-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion equipo = iniciarSesion("aisv-a-" + s, CodigoRol.EMPRESA);
		Sesion ajeno = iniciarSesion("aisv-luis-" + s, CodigoRol.OPOSITOR);
		long empresa = empresaVerificada(equipo, admin, "V " + s);
		String json = enviar(post("/api/v1/empresas/" + empresa + "/categorias"), equipo.bearer(),
				"{\"nombre\":\"Cat V " + s + "\"}").andReturn().getResponse().getContentAsString();
		int categoria = JsonPath.read(json, "$.id");

		// Pública de la empresa: la ve todo el mundo y la gestiona su equipo (aunque solo tenga el rol EMPRESA)
		json = enviar(post("/api/v1/preguntas"), equipo.bearer(),
				"{\"enunciado\":\"Pregunta pública de la empresa V " + s + "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},"
						+ "{\"texto\":\"No\"}],\"publicar\":true,\"empresaId\":" + empresa + ",\"visibilidad\":\"PUBLICA\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.visibilidad").value("PUBLICA"))
				.andExpect(jsonPath("$.empresaId").value(empresa))
				.andReturn().getResponse().getContentAsString();
		long publica = ((Number) JsonPath.read(json, "$.id")).longValue();
		long versionId = versionActual(publica);
		String correccion = "{\"versionId\":" + versionId + "}";
		enviar(post("/api/v1/preguntas/" + publica + "/corregir"), ajeno.bearer(), correccion).andExpect(status().isOk());
		mvc.perform(post("/api/v1/preguntas/" + publica + "/corregir").contentType(MediaType.APPLICATION_JSON).content(correccion))
				.andExpect(status().isOk());
		// Una pública no admite categorías de la empresa
		enviar(post("/api/v1/preguntas"), equipo.bearer(),
				"{\"enunciado\":\"Pública con categoría propia " + s + "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},"
						+ "{\"texto\":\"No\"}],\"categoriaIds\":[" + categoria + "],\"empresaId\":" + empresa
						+ ",\"visibilidad\":\"PUBLICA\"}")
				.andExpect(jsonPath("$.codigo").value("categoria-inexistente"));
		// Con solo el rol EMPRESA no se crean preguntas personales
		enviar(post("/api/v1/preguntas"), equipo.bearer(), pregunta("Personal de una cuenta de empresa " + s, null, null, true))
				.andExpect(status().isForbidden());

		// Pasa a ser solo de la empresa: el ajeno y los anónimos dejan de verla; y vuelve a pública
		enviar(post("/api/v1/preguntas/" + publica + "/visibilidad"), equipo.bearer(), "{\"visibilidad\":\"EMPRESA\"}")
				.andExpect(jsonPath("$.visibilidad").value("EMPRESA"));
		enviar(post("/api/v1/preguntas/" + publica + "/corregir"), ajeno.bearer(), correccion).andExpect(status().isNotFound());
		mvc.perform(post("/api/v1/preguntas/" + publica + "/corregir").contentType(MediaType.APPLICATION_JSON).content(correccion))
				.andExpect(status().isNotFound());
		enviar(post("/api/v1/preguntas/" + publica + "/visibilidad"), ajeno.bearer(), "{\"visibilidad\":\"PUBLICA\"}")
				.andExpect(status().isNotFound());

		// Con una categoría propia no puede volver a pública hasta quitarla
		long version = ((Number) JsonPath.read(mvc.perform(get("/api/v1/preguntas/" + publica)
				.header(HttpHeaders.AUTHORIZATION, equipo.bearer())).andReturn().getResponse().getContentAsString(), "$.version"))
				.longValue();
		enviar(put("/api/v1/preguntas/" + publica), equipo.bearer(),
				"{\"enunciado\":\"Pregunta pública de la empresa V " + s + "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},"
						+ "{\"texto\":\"No\"}],\"categoriaIds\":[" + categoria + "],\"version\":" + version + "}")
				.andExpect(status().isOk());
		enviar(post("/api/v1/preguntas/" + publica + "/visibilidad"), equipo.bearer(), "{\"visibilidad\":\"PUBLICA\"}")
				.andExpect(jsonPath("$.codigo").value("categorias-de-empresa"));
	}

	@Test
	void el_equipo_mantiene_las_categorias_de_su_empresa() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("aisc-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion equipo = iniciarSesion("aisc-a-" + s, CodigoRol.OPOSITOR);
		Sesion otra = iniciarSesion("aisc-b-" + s, CodigoRol.OPOSITOR);
		long empresa = empresaVerificada(equipo, admin, "C " + s);
		empresaVerificada(otra, admin, "D " + s);
		String ruta = "/api/v1/empresas/" + empresa + "/categorias";
		String json = enviar(post(ruta), equipo.bearer(), "{\"nombre\":\"Penal\"}").andExpect(status().isCreated())
				.andExpect(jsonPath("$.empresaId").value(empresa)).andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(json, "$.id")).longValue();
		long version = ((Number) JsonPath.read(json, "$.version")).longValue();
		enviar(post(ruta), equipo.bearer(), "{\"nombre\":\"penal\"}").andExpect(status().isConflict());
		mvc.perform(get(ruta).header(HttpHeaders.AUTHORIZATION, equipo.bearer())).andExpect(jsonPath("$.length()").value(1));

		// Otra empresa no la toca
		enviar(put(ruta + "/" + id), otra.bearer(), "{\"nombre\":\"Hackeada\",\"version\":" + version + "}")
				.andExpect(status().isNotFound());
		mvc.perform(delete(ruta + "/" + id).header(HttpHeaders.AUTHORIZATION, otra.bearer())).andExpect(status().isNotFound());

		json = enviar(put(ruta + "/" + id), equipo.bearer(), "{\"nombre\":\"Derecho penal\",\"version\":" + version + "}")
				.andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Derecho penal"))
				.andReturn().getResponse().getContentAsString();
		version = ((Number) JsonPath.read(json, "$.version")).longValue();
		enviar(post(ruta), equipo.bearer(), "{\"nombre\":\"Civil\"}").andExpect(status().isCreated());
		enviar(put(ruta + "/" + id), equipo.bearer(), "{\"nombre\":\"Civil\",\"version\":" + version + "}")
				.andExpect(status().isConflict());

		// En uso por una pregunta no se puede borrar; sin uso, sí
		enviar(post("/api/v1/preguntas"), equipo.bearer(), pregunta("Pregunta con categoría propia " + s, (int) id, empresa, false))
				.andExpect(status().isCreated());
		mvc.perform(delete(ruta + "/" + id).header(HttpHeaders.AUTHORIZATION, equipo.bearer()))
				.andExpect(status().is4xxClientError());
		json = enviar(post(ruta), equipo.bearer(), "{\"nombre\":\"Temporal\"}").andReturn().getResponse().getContentAsString();
		long temporal = ((Number) JsonPath.read(json, "$.id")).longValue();
		mvc.perform(delete(ruta + "/" + temporal).header(HttpHeaders.AUTHORIZATION, equipo.bearer()))
				.andExpect(status().isNoContent());
	}

	private long versionActual(long pregunta) {
		return jdbc.sql("SELECT version_actual_id FROM pregunta WHERE id = ?").param(pregunta).query(Long.class).single();
	}

	private long empresaVerificada(Sesion propietario, String admin, String nombre) throws Exception {
		String json = enviar(post("/api/v1/empresas"), propietario.bearer(),
				"{\"nombre\":\"" + nombre + "\",\"identificadorFiscal\":\"" + EmpresasTest.dniAleatorio() + "\"}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(json, "$.id")).longValue();
		enviar(post("/api/v1/admin/empresas/" + id + "/verificar"), admin, "").andExpect(status().isOk());
		return id;
	}

	private long grupoConAlumno(Sesion equipo, long empresa, Sesion alumno, String nick) throws Exception {
		String json = enviar(post("/api/v1/empresas/" + empresa + "/grupos"), equipo.bearer(), "{\"titulo\":\"Grupo\"}")
				.andReturn().getResponse().getContentAsString();
		long grupo = ((Number) JsonPath.read(json, "$.id")).longValue();
		json = enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), equipo.bearer(), "{\"nick\":\"" + nick + "\"}")
				.andReturn().getResponse().getContentAsString();
		long invitacion = ((Number) JsonPath.read(json, "$.id")).longValue();
		enviar(post("/api/v1/invitaciones/" + invitacion + "/aceptar"), alumno.bearer(), "").andExpect(status().isOk());
		return grupo;
	}

	private static String pregunta(String enunciado, Integer categoria, Long empresa, boolean publicar) {
		return "{\"enunciado\":\"" + enunciado + "\",\"opciones\":[{\"texto\":\"Sí\",\"correcta\":true},{\"texto\":\"No\"}],"
				+ "\"categoriaIds\":[" + (categoria == null ? "" : categoria) + "],\"publicar\":" + publicar
				+ (empresa == null ? "" : ",\"empresaId\":" + empresa) + "}";
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String bearer, String cuerpo) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
				.content(cuerpo));
	}
}
