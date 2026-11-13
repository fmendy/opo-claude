package es.oposiciones.empresa;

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
 * Grupos e invitaciones: la empresa crea un grupo e invita a dos opositores, que aceptan o
 * rechazan; cada opositor ve con qué empresas comparte datos y puede salir; otra empresa no
 * ve nada del grupo.
 */
class GruposTest extends PruebaIntegracion {

	@Test
	void una_empresa_crea_un_grupo_e_invita_a_dos_opositores() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("grp-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion empresa = iniciarSesion("grp-emp-" + s, CodigoRol.OPOSITOR);
		Sesion otraEmpresa = iniciarSesion("grp-otra-" + s, CodigoRol.OPOSITOR);
		Sesion ana = iniciarSesion("grp-ana-" + s, CodigoRol.OPOSITOR);
		Sesion luis = iniciarSesion("grp-luis-" + s, CodigoRol.OPOSITOR);
		long idEmpresa = empresaVerificada(empresa, admin, "Academia " + s);
		long idOtra = empresaVerificada(otraEmpresa, admin, "Otra " + s);

		// Un opositor cualquiera no puede crear grupos en una empresa ajena
		enviar(post("/api/v1/empresas/" + idEmpresa + "/grupos"), ana.bearer(), "{\"titulo\":\"Intruso\"}")
				.andExpect(status().isNotFound());
		String json = enviar(post("/api/v1/empresas/" + idEmpresa + "/grupos"), empresa.bearer(),
				"{\"titulo\":\"Mañanas " + s + "\",\"descripcion\":\"Grupo de prueba\"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.activo").value(true))
				.andReturn().getResponse().getContentAsString();
		long grupo = ((Number) JsonPath.read(json, "$.id")).longValue();

		// Invitaciones
		String inv = enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), empresa.bearer(), nick("grp-ana-" + s))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.estado").value("PENDIENTE"))
				.andReturn().getResponse().getContentAsString();
		long invAna = ((Number) JsonPath.read(inv, "$.id")).longValue();
		enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), empresa.bearer(), nick("grp-ana-" + s))
				.andExpect(jsonPath("$.codigo").value("invitacion-pendiente"));
		enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), empresa.bearer(), nick("no-existe-" + s))
				.andExpect(status().isNotFound());
		inv = enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), empresa.bearer(), nick("grp-luis-" + s))
				.andReturn().getResponse().getContentAsString();
		long invLuis = ((Number) JsonPath.read(inv, "$.id")).longValue();

		// El opositor ve la invitación con la empresa; nadie más puede responderla
		mvc.perform(get("/api/v1/invitaciones").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$[0].empresaNombre").value("Academia " + s))
				.andExpect(jsonPath("$[0].grupoTitulo").value("Mañanas " + s));
		enviar(post("/api/v1/invitaciones/" + invAna + "/aceptar"), luis.bearer(), "")
				.andExpect(status().isNotFound());
		enviar(post("/api/v1/invitaciones/" + invAna + "/aceptar"), ana.bearer(), "")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.empresaNombre").value("Academia " + s));
		enviar(post("/api/v1/invitaciones/" + invAna + "/aceptar"), ana.bearer(), "")
				.andExpect(jsonPath("$.codigo").value("invitacion-respondida"));
		enviar(post("/api/v1/invitaciones/" + invLuis + "/rechazar"), luis.bearer(), "")
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/mis-grupos").header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(jsonPath("$[0].grupoId").value(grupo))
				.andExpect(jsonPath("$[0].empresaNombre").value("Academia " + s));
		mvc.perform(get("/api/v1/mis-grupos").header(HttpHeaders.AUTHORIZATION, luis.bearer()))
				.andExpect(jsonPath("$.length()").value(0));

		// La empresa ve a sus alumnos y el estado de las invitaciones
		mvc.perform(get("/api/v1/grupos/" + grupo + "/miembros").header(HttpHeaders.AUTHORIZATION, empresa.bearer()))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].nick").value("grp-ana-" + s));
		mvc.perform(get("/api/v1/grupos/" + grupo + "/invitaciones").header(HttpHeaders.AUTHORIZATION, empresa.bearer()))
				.andExpect(jsonPath("$[?(@.nick == 'grp-luis-" + s + "')].estado").value("RECHAZADA"));
		enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), empresa.bearer(), nick("grp-ana-" + s))
				.andExpect(jsonPath("$.codigo").value("ya-es-miembro"));

		// Aislamiento: la otra empresa no ve el grupo, sus alumnos ni sus invitaciones
		mvc.perform(get("/api/v1/grupos/" + grupo).header(HttpHeaders.AUTHORIZATION, otraEmpresa.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/grupos/" + grupo + "/miembros").header(HttpHeaders.AUTHORIZATION, otraEmpresa.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/empresas/" + idEmpresa + "/grupos").header(HttpHeaders.AUTHORIZATION, otraEmpresa.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/empresas/" + idOtra + "/grupos").header(HttpHeaders.AUTHORIZATION, otraEmpresa.bearer()))
				.andExpect(jsonPath("$.length()").value(0));

		// Volver a invitar a quien rechazó y cancelar; desactivar el grupo impide invitar
		inv = enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), empresa.bearer(), nick("grp-luis-" + s))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long invLuis2 = ((Number) JsonPath.read(inv, "$.id")).longValue();
		mvc.perform(delete("/api/v1/grupos/" + grupo + "/invitaciones/" + invLuis2)
				.header(HttpHeaders.AUTHORIZATION, empresa.bearer()))
				.andExpect(status().isNoContent());
		enviar(post("/api/v1/invitaciones/" + invLuis2 + "/aceptar"), luis.bearer(), "")
				.andExpect(jsonPath("$.codigo").value("invitacion-respondida"));
		long version = ((Number) JsonPath.read(mvc.perform(get("/api/v1/grupos/" + grupo)
				.header(HttpHeaders.AUTHORIZATION, empresa.bearer())).andReturn().getResponse().getContentAsString(),
				"$.version")).longValue();
		enviar(put("/api/v1/grupos/" + grupo), empresa.bearer(),
				"{\"titulo\":\"Mañanas " + s + "\",\"activo\":false,\"version\":" + version + "}")
				.andExpect(jsonPath("$.activo").value(false))
				.andExpect(jsonPath("$.miembros").value(1));
		enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), empresa.bearer(), nick("grp-luis-" + s))
				.andExpect(jsonPath("$.codigo").value("grupo-inactivo"));

		// El alumno sale del grupo y la empresa deja de verlo
		mvc.perform(delete("/api/v1/mis-grupos/" + grupo).header(HttpHeaders.AUTHORIZATION, ana.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/grupos/" + grupo + "/miembros").header(HttpHeaders.AUTHORIZATION, empresa.bearer()))
				.andExpect(jsonPath("$.length()").value(0));

		// Borrar el grupo
		mvc.perform(delete("/api/v1/grupos/" + grupo).header(HttpHeaders.AUTHORIZATION, empresa.bearer()))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/grupos/" + grupo).header(HttpHeaders.AUTHORIZATION, empresa.bearer()))
				.andExpect(status().isNotFound());
		mvc.perform(get("/api/v1/admin/auditoria/grupo/" + grupo).header(HttpHeaders.AUTHORIZATION, admin))
				.andExpect(status().isOk());
	}

	@Test
	void una_empresa_suspendida_no_gestiona_grupos_ni_se_aceptan_sus_invitaciones() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		String admin = iniciarSesion("grs-admin-" + s, CodigoRol.ADMINISTRADOR).bearer();
		Sesion empresa = iniciarSesion("grs-emp-" + s, CodigoRol.OPOSITOR);
		Sesion ana = iniciarSesion("grs-ana-" + s, CodigoRol.OPOSITOR);
		long idEmpresa = empresaVerificada(empresa, admin, "Academia " + s);
		String json = enviar(post("/api/v1/empresas/" + idEmpresa + "/grupos"), empresa.bearer(), "{\"titulo\":\"Tardes\"}")
				.andReturn().getResponse().getContentAsString();
		long grupo = ((Number) JsonPath.read(json, "$.id")).longValue();
		String inv = enviar(post("/api/v1/grupos/" + grupo + "/invitaciones"), empresa.bearer(), nick("grs-ana-" + s))
				.andReturn().getResponse().getContentAsString();
		long invitacion = ((Number) JsonPath.read(inv, "$.id")).longValue();

		enviar(post("/api/v1/admin/empresas/" + idEmpresa + "/suspender"), admin, "{\"motivo\":\"Prueba\"}")
				.andExpect(status().isOk());
		mvc.perform(get("/api/v1/grupos/" + grupo).header(HttpHeaders.AUTHORIZATION, empresa.bearer()))
				.andExpect(jsonPath("$.codigo").value("empresa-no-verificada"));
		enviar(post("/api/v1/invitaciones/" + invitacion + "/aceptar"), ana.bearer(), "")
				.andExpect(jsonPath("$.codigo").value("empresa-no-verificada"));
	}

	private long empresaVerificada(Sesion propietario, String admin, String nombre) throws Exception {
		String json = enviar(post("/api/v1/empresas"), propietario.bearer(),
				"{\"nombre\":\"" + nombre + "\",\"identificadorFiscal\":\"" + EmpresasTest.dniAleatorio() + "\"}")
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(json, "$.id")).longValue();
		enviar(post("/api/v1/admin/empresas/" + id + "/verificar"), admin, "").andExpect(status().isOk());
		return id;
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String bearer, String cuerpo) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, bearer).contentType(MediaType.APPLICATION_JSON)
				.content(cuerpo));
	}

	private static String nick(String nick) {
		return "{\"nick\":\"" + nick + "\"}";
	}
}
