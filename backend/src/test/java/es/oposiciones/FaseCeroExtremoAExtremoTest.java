package es.oposiciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.catalogo.CodigoRol;

/**
 * Criterio de terminado de la Fase 0: una entidad de ejemplo con auditoría completa y un
 * endpoint protegido, probados de extremo a extremo con autenticación real y MySQL real.
 */
class FaseCeroExtremoAExtremoTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private static final String OPOSICION = """
			{"titulo":"Auxiliar Administrativo del Estado","descripcion":"Cuerpo General Auxiliar","nivel":"C2"}""";

	@Test
	void ciclo_de_vida_completo_queda_auditado() throws Exception {
		Sesion admin = iniciarSesion("admin-e2e", CodigoRol.ADMINISTRADOR);

		// Alta
		String creada = mvc.perform(post("/api/v1/admin/oposiciones")
				.header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.header("X-Origen-Cliente", "WEB")
				.contentType(MediaType.APPLICATION_JSON).content(OPOSICION))
				.andExpect(status().isCreated())
				.andExpect(header().exists(HttpHeaders.LOCATION))
				.andExpect(jsonPath("$.nivel").value("C2"))
				.andExpect(jsonPath("$.nivelNombre").value("Subgrupo C2"))
				.andExpect(jsonPath("$.version").value(0))
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(creada, "$.id")).longValue();

		// Lectura pública, sin autenticación
		mvc.perform(get("/api/v1/oposiciones/{id}", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.titulo").value("Auxiliar Administrativo del Estado"));

		// Modificación con la versión leída
		mvc.perform(put("/api/v1/admin/oposiciones/{id}", id)
				.header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.header("X-Origen-Cliente", "WEB")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"titulo":"Auxiliar Administrativo","nivel":"C2","version":0}"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1));

		// Modificar con una versión obsoleta: conflicto
		mvc.perform(put("/api/v1/admin/oposiciones/{id}", id)
				.header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"titulo":"Otro","nivel":"C2","version":0}"""))
				.andExpect(status().isConflict())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.codigo").value("version-obsoleta"));

		// Borrado lógico
		mvc.perform(delete("/api/v1/admin/oposiciones/{id}", id)
				.header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.header("X-Origen-Cliente", "WEB"))
				.andExpect(status().isNoContent());
		mvc.perform(get("/api/v1/oposiciones/{id}", id))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.codigo").value("recurso-no-encontrado"));

		// Columnas de auditoría y borrado lógico en la fila
		Map<String, Object> fila = jdbc.sql(
				"SELECT creado_por, modificado_por, fecha_modificacion, eliminado, fecha_eliminacion FROM oposicion WHERE id = ?")
				.param(id).query().singleRow();
		assertThat(((Number) fila.get("creado_por")).longValue()).isEqualTo(admin.usuarioId());
		assertThat(((Number) fila.get("modificado_por")).longValue()).isEqualTo(admin.usuarioId());
		assertThat(fila.get("fecha_modificacion")).isNotNull();
		assertThat(fila.get("eliminado")).isIn(true, 1, (byte) 1);
		assertThat(fila.get("fecha_eliminacion")).isNotNull();

		// Historial completo: quién, cuándo, cómo y qué
		mvc.perform(get("/api/v1/admin/auditoria/oposicion/{id}", id)
				.header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(3)))
				.andExpect(jsonPath("$[0].operacion").value("ALTA"))
				.andExpect(jsonPath("$[0].valores.titulo").value("Auxiliar Administrativo del Estado"))
				.andExpect(jsonPath("$[1].operacion").value("MODIFICACION"))
				.andExpect(jsonPath("$[1].valores.titulo").value("Auxiliar Administrativo"))
				.andExpect(jsonPath("$[2].operacion").value("BAJA"))
				.andExpect(jsonPath("$[*].usuarioId").value(org.hamcrest.Matchers.everyItem(
						org.hamcrest.Matchers.equalTo((int) admin.usuarioId()))))
				.andExpect(jsonPath("$[*].origen").value(org.hamcrest.Matchers.everyItem(
						org.hamcrest.Matchers.equalTo("WEB"))))
				.andExpect(jsonPath("$[0].ip").value("127.0.0.1"))
				.andExpect(jsonPath("$[0].fecha").exists());
	}

	@Test
	void matriz_de_permisos_del_mantenimiento_de_oposiciones() throws Exception {
		Sesion opositor = iniciarSesion("opositor-permisos", CodigoRol.OPOSITOR);
		Sesion empresa = iniciarSesion("empresa-permisos", CodigoRol.EMPRESA);
		Sesion admin = iniciarSesion("admin-permisos", CodigoRol.ADMINISTRADOR);

		// Anónimo: 401 en problem+json
		mvc.perform(post("/api/v1/admin/oposiciones").contentType(MediaType.APPLICATION_JSON).content(OPOSICION))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.codigo").value("no-autenticado"));

		// Opositor y empresa: 403
		for (Sesion s : new Sesion[] { opositor, empresa }) {
			mvc.perform(post("/api/v1/admin/oposiciones").header(HttpHeaders.AUTHORIZATION, s.bearer())
					.contentType(MediaType.APPLICATION_JSON).content(OPOSICION))
					.andExpect(status().isForbidden())
					.andExpect(jsonPath("$.codigo").value("acceso-denegado"));
			mvc.perform(get("/api/v1/admin/auditoria/oposicion/1").header(HttpHeaders.AUTHORIZATION, s.bearer()))
					.andExpect(status().isForbidden());
		}

		// Administrador: permitido
		mvc.perform(post("/api/v1/admin/oposiciones").header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(OPOSICION))
				.andExpect(status().isCreated());

		// Lectura pública para todos
		mvc.perform(get("/api/v1/oposiciones").param("tamano", "5").param("orden", "titulo,asc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tamano").value(5))
				.andExpect(jsonPath("$.contenido").isArray());

		// JWT manipulado: 401
		mvc.perform(get("/api/v1/cuenta").header(HttpHeaders.AUTHORIZATION, admin.bearer() + "x"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void validacion_y_orden_invalido_devuelven_problemas() throws Exception {
		Sesion admin = iniciarSesion("admin-validacion", CodigoRol.ADMINISTRADOR);
		mvc.perform(post("/api/v1/admin/oposiciones").header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("{\"titulo\":\" \",\"nivel\":\"C2\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("datos-no-validos"))
				.andExpect(jsonPath("$.errores[0].campo").value("titulo"));
		mvc.perform(post("/api/v1/admin/oposiciones").header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("{\"titulo\":\"X\",\"nivel\":\"Z9\"}"))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.codigo").value("valor-catalogo-desconocido"));
		mvc.perform(post("/api/v1/admin/oposiciones").header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content("{no es json"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("cuerpo-no-legible"));
		mvc.perform(get("/api/v1/oposiciones").param("orden", "noExiste,asc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.codigo").value("orden-invalido"));
	}

	@Test
	void cuenta_es_un_endpoint_protegido() throws Exception {
		mvc.perform(get("/api/v1/cuenta")).andExpect(status().isUnauthorized());
		Sesion s = iniciarSesion("opositor-cuenta", CodigoRol.OPOSITOR);
		mvc.perform(get("/api/v1/cuenta").header(HttpHeaders.AUTHORIZATION, s.bearer()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nick").value("opositor-cuenta"))
				.andExpect(jsonPath("$.roles[0]").value("OPOSITOR"));
	}

	@Test
	void catalogos_publicos() throws Exception {
		mvc.perform(get("/api/v1/catalogos/nivel-oposicion"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(6)))
				.andExpect(jsonPath("$[0].codigo").value("A1"));
		mvc.perform(get("/api/v1/catalogos/dificultad"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(5)));
		mvc.perform(get("/api/v1/catalogos/usuario"))
				.andExpect(status().isNotFound());
	}

	@Test
	void el_endpoint_de_desarrollo_no_existe_fuera_de_dev() throws Exception {
		mvc.perform(post("/api/v1/auth/desarrollo/enlace").contentType(MediaType.APPLICATION_JSON)
				.content("{\"nick\":\"intruso\",\"roles\":[\"ADMINISTRADOR\"]}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void los_cambios_sin_peticion_se_firman_por_el_sistema() {
		// El soporte de pruebas de Spring simula una petición en el hilo del test; un proceso
		// real (tarea programada, arranque) no la tiene.
		org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
		long id = usuarios.obtenerOCrear("creado-por-proceso", java.util.Set.of(CodigoRol.OPOSITOR)).getId();
		Map<String, Object> rev = jdbc.sql("""
				SELECT r.usuario_id, c.codigo AS origen
				  FROM usuario_aud a
				  JOIN revision_auditoria r ON r.id = a.revision_id
				  JOIN cat_origen_cambio c ON c.id = r.origen_cambio_id
				 WHERE a.id = ? AND a.tipo_revision = 0""").param(id).query().singleRow();
		assertThat(((Number) rev.get("usuario_id")).longValue()).isEqualTo(1L);
		assertThat(rev.get("origen")).isEqualTo("SISTEMA");
		Long roles = jdbc.sql("SELECT COUNT(*) FROM usuario_rol_aud WHERE usuario_id = ?").param(id)
				.query(Long.class).single();
		assertThat(roles).isEqualTo(1L);
	}
}
