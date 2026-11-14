package es.oposiciones.desarrollo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;

/**
 * Los datos de demostración pasan todas las validaciones de los servicios, se cargan una
 * sola vez aunque se ejecute de nuevo, cada pregunta enlaza al artículo del BOE y los
 * exámenes oficiales del INAP reproducen el cuestionario original.
 */
@TestPropertySource(properties = { "opo.datos-demo.habilitado=true", "opo.seguridad.acceso-desarrollo-habilitado=true" })
class DatosDemostracionTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private DatosDemostracion datos;

	@Autowired
	private UsuariosDemostracion usuariosDemo;

	@Test
	void carga_oposiciones_temarios_convocatorias_y_preguntas_una_sola_vez() throws Exception {
		long oposiciones = contar("SELECT COUNT(*) FROM oposicion WHERE titulo LIKE 'Cuerpo%Administración%Estado'");
		long temas = contar("SELECT COUNT(*) FROM tema");
		long preguntas = contar("SELECT COUNT(*) FROM pregunta");
		assertThat(oposiciones).isEqualTo(5);
		assertThat(temas).isGreaterThanOrEqualTo(221);
		assertThat(preguntas).isGreaterThanOrEqualTo(400);
		assertThat(contar("SELECT COUNT(*) FROM convocatoria_tema")).isGreaterThanOrEqualTo(221);

		// Idempotente: una segunda ejecución no crea nada
		long examenes = contar("SELECT COUNT(*) FROM examen_oficial_pregunta");
		datos.run(null);
		assertThat(contar("SELECT COUNT(*) FROM tema")).isEqualTo(temas);
		assertThat(contar("SELECT COUNT(*) FROM pregunta")).isEqualTo(preguntas);
		assertThat(contar("SELECT COUNT(*) FROM examen_oficial_pregunta")).isEqualTo(examenes);

		// Las preguntas con fundamento enlazan al artículo exacto del BOE
		assertThat(contar("""
				SELECT COUNT(*) FROM pregunta_fundamento
				 WHERE url NOT LIKE 'https://www.boe.es/buscar/act.php?id=BOE-A-%#%'""")).isZero();
		assertThat(contar("SELECT COUNT(*) FROM pregunta_fundamento")).isGreaterThanOrEqualTo(160);

		// Se puede practicar por oposición y la corrección devuelve el enlace
		long auxiliar = contar("SELECT id FROM oposicion WHERE titulo = 'Cuerpo General Auxiliar de la Administración del Estado'");
		String json = mvc.perform(post("/api/v1/preguntas/aleatoria").contentType(MediaType.APPLICATION_JSON)
				.content("{\"oposicionId\":" + auxiliar + "}")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(json, "$.id")).longValue();
		long version = ((Number) JsonPath.read(json, "$.versionId")).longValue();
		String correccion = mvc.perform(post("/api/v1/preguntas/{id}/corregir", id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"versionId\":" + version + "}")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		if (JsonPath.<Integer>read(correccion, "$.fundamentos.length()") > 0) {
			assertThat(JsonPath.<String>read(correccion, "$.fundamentos[0].url")).startsWith("https://");
		}

		// Exámenes oficiales del INAP: publicados, con las anuladas sustituidas y en el orden original
		mvc.perform(get("/api/v1/examenes/oficiales").param("oposicionId", String.valueOf(auxiliar)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].numPreguntas").value(110))
				.andExpect(jsonPath("$[0].duracionMinutos").value(90));
		assertThat(contar("SELECT COUNT(*) FROM examen_oficial WHERE publicado = 1")).isGreaterThanOrEqualTo(2);
		assertThat(contar("SELECT COUNT(*) FROM examen_oficial_supuesto WHERE obligatorio = 0")).isGreaterThanOrEqualTo(2);
		// Opciones en el orden del cuestionario: la primera pregunta del Auxiliar es la a) y la del
		// Administrativo, la d)
		assertThat(jdbc.sql("""
				SELECT o.orden FROM examen_oficial e
				  JOIN examen_oficial_pregunta ep ON ep.examen_oficial_id = e.id AND ep.numero_orden = 1
				  JOIN pregunta p ON p.id = ep.pregunta_id
				  JOIN opcion_respuesta o ON o.pregunta_version_id = p.version_actual_id AND o.es_correcta = 1
				 WHERE e.titulo LIKE 'Ejercicio único del 23 de mayo de 2026%' AND p.origen_id = 1
				 ORDER BY o.orden""").query(Integer.class).list()).containsExactly(0, 3);
		assertThat(contar("SELECT COUNT(*) FROM pregunta WHERE solo_en_examen = 1")).isGreaterThanOrEqualTo(52);
		assertThat(contar("""
				SELECT COUNT(*) FROM examen_oficial_pregunta WHERE numero_original LIKE 'R%(anulada%'"""))
				.isGreaterThanOrEqualTo(5);

		// La convocatoria es pública, con sus enlaces y datos
		mvc.perform(get("/api/v1/oposiciones/{id}/convocatorias", auxiliar))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].plazasConvocadas").value(1700));

		// Cuerpo Técnico de Hacienda: programa completo, banco propio, primer ejercicio oficial y plantillas
		long hacienda = contar("SELECT id FROM oposicion WHERE titulo = 'Cuerpo Técnico de Hacienda'");
		assertThat(contar("SELECT COUNT(*) FROM tema WHERE oposicion_id = " + hacienda)).isEqualTo(87);
		mvc.perform(get("/api/v1/oposiciones/{id}/ficha", hacienda))
				.andExpect(jsonPath("$.convocatorias[0].plazasConvocadas").value(446))
				.andExpect(jsonPath("$.examenes[*].numPreguntas").value(org.hamcrest.Matchers.containsInAnyOrder(96, 98)))
				.andExpect(jsonPath("$.preguntas").value(org.hamcrest.Matchers.greaterThanOrEqualTo(450)));
		assertThat(contar("""
				SELECT COUNT(DISTINCT p.id) FROM pregunta p JOIN pregunta_categoria pc ON pc.pregunta_id = p.id
				  JOIN categoria c ON c.id = pc.categoria_id WHERE c.nombre = 'Derecho civil'""")).isGreaterThanOrEqualTo(200);
		assertThat(contar("SELECT COUNT(*) FROM plantilla_examen WHERE autor_id = 1 AND visibilidad_id = 3 AND aleatoria = 1"))
				.isGreaterThanOrEqualTo(10);
		long simulacro = contar("SELECT id FROM plantilla_examen WHERE titulo = 'Simulacro Cuerpo Técnico de Hacienda: primer ejercicio'");
		mvc.perform(get("/api/v1/plantillas/{id}/preguntas", simulacro))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.preguntas.length()").value(100));
	}

	@Test
	void crea_los_usuarios_de_prueba_y_la_empresa_verificada_una_sola_vez() throws Exception {
		usuariosDemo.run(null);
		assertThat(contar("""
				SELECT COUNT(*) FROM empresa e JOIN empresa_usuario m ON m.empresa_id = e.id
				  JOIN usuario u ON u.id = m.usuario_id
				 WHERE u.nick = 'demo-empresa' AND e.estado_id = 2 AND m.rol_id = 1""")).isEqualTo(1);
		assertThat(rolesDe(UsuariosDemostracion.EMPRESA)).contains("EMPRESA");
		assertThat(rolesDe(UsuariosDemostracion.ADMIN)).contains("ADMINISTRADOR");
		assertThat(rolesDe(UsuariosDemostracion.OPOSITOR)).containsExactly("OPOSITOR");
	}

	private java.util.List<String> rolesDe(String nick) {
		return jdbc.sql("""
				SELECT r.codigo FROM usuario u JOIN usuario_rol ur ON ur.usuario_id = u.id
				  JOIN cat_rol r ON r.id = ur.rol_id WHERE u.nick = ?""").param(nick).query(String.class).list();
	}

	private long contar(String sql) {
		return jdbc.sql(sql).query(Long.class).single();
	}
}
