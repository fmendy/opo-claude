package es.oposiciones.desarrollo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.paquete.CargadorPaquete.ResultadoCarga;
import es.oposiciones.paquete.FormatoPaquete;
import es.oposiciones.paquete.FormatoPaquete.Paquete;
import es.oposiciones.paquete.FormatoPaquete.Pregunta;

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

		// Las preguntas con fundamento enlazan al artículo exacto del BOE (el RGPD, que no tiene texto consolidado, a su
		// publicación en la web del BOE)
		assertThat(contar("""
				SELECT COUNT(*) FROM pregunta_fundamento
				 WHERE url NOT LIKE 'https://www.boe.es/buscar/act.php?id=BOE-A-%#%'
				   AND url <> 'https://www.boe.es/buscar/doc.php?id=DOUE-L-2016-80807'""")).isZero();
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
				.andExpect(jsonPath("$[*].numPreguntas").value(org.hamcrest.Matchers.containsInAnyOrder(110, 40)))
				.andExpect(jsonPath("$[*].duracionMinutos").value(org.hamcrest.Matchers.containsInAnyOrder(90, 60)));
		// Los nueve ejercicios de 2025 de Auxiliar, TAI, Gestión y GSI de construir_examenes_inap.py, más los
		// tres del Administrativo y el ordinario de Auxiliar
		assertThat(contar("""
				SELECT COUNT(*) FROM examen_oficial e JOIN convocatoria c ON c.id = e.convocatoria_id
				 WHERE e.fecha IN ('2026-05-23', '2026-07-24')""")).isEqualTo(13);
		// Las capturas del ejercicio de promoción interna de Auxiliar se sirven y las citan sus bloques
		assertThat(contar("SELECT COUNT(*) FROM imagen_contenido WHERE clave LIKE 'aux25-pi-%'")).isEqualTo(4);
		assertThat(contar("SELECT COUNT(*) FROM examen_oficial_supuesto WHERE enunciado LIKE '%](imagen:aux25-pi-%'"))
				.isEqualTo(4);
		mvc.perform(get("/api/v1/imagenes/{clave}", "aux25-pi-word")).andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
						.string("Content-Type", "image/png"));
		// Las etiquetas de las preguntas de HTML llevan un separador invisible tras «<»
		assertThat(contar("""
				SELECT COUNT(*) FROM opcion_respuesta WHERE texto LIKE CONCAT('%<', UNHEX('E281A0'), 'div%')"""))
				.isGreaterThan(0);
		assertThat(contar("SELECT COUNT(*) FROM examen_oficial WHERE publicado = 1")).isGreaterThanOrEqualTo(2);
		assertThat(contar("SELECT COUNT(*) FROM examen_oficial_supuesto WHERE obligatorio = 0")).isGreaterThanOrEqualTo(2);
		// Opciones en el orden del cuestionario: la primera pregunta del Auxiliar es la a), la del TAI la c) y la
		// del Administrativo, la d)
		assertThat(jdbc.sql("""
				SELECT o.orden FROM examen_oficial e
				  JOIN examen_oficial_pregunta ep ON ep.examen_oficial_id = e.id AND ep.numero_orden = 1
				  JOIN pregunta p ON p.id = ep.pregunta_id
				  JOIN opcion_respuesta o ON o.pregunta_version_id = p.version_actual_id AND o.es_correcta = 1
				 WHERE e.titulo LIKE 'Ejercicio único del 23 de mayo de 2026%' AND p.origen_id = 1
				 ORDER BY o.orden""").query(Integer.class).list()).containsExactly(0, 2, 3);
		assertThat(contar("SELECT COUNT(*) FROM pregunta WHERE solo_en_examen = 1")).isGreaterThanOrEqualTo(52);
		assertThat(contar("""
				SELECT COUNT(*) FROM examen_oficial_pregunta WHERE numero_original LIKE 'R%(anulada%'"""))
				.isGreaterThanOrEqualTo(5);

		// La convocatoria es pública, con sus enlaces y datos
		// Cuatro convocatorias: ingreso libre y promoción interna de 2025 y de 2026
		mvc.perform(get("/api/v1/oposiciones/{id}/convocatorias", auxiliar))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].plazasConvocadas")
						.value(org.hamcrest.Matchers.containsInAnyOrder(475, 1450, 1700, 720)))
				.andExpect(jsonPath("$[0].promocionInterna").value(true));
		// La de promoción interna trae su programa oficial (8 temas propios), además del temario base que lo cubre
		mvc.perform(get("/api/v1/oposiciones/{id}/ficha", auxiliar))
				.andExpect(jsonPath("$.convocatorias[?(@.plazasConvocadas == 475)].programa[*].numero")
						.value(org.hamcrest.Matchers.contains("1", "2", "3", "4", "5", "6", "7", "8")))
				// y, en cada tema, los del temario base que lo cubren (el 1 del programa, el 21 del temario base)
				.andExpect(jsonPath("$.convocatorias[?(@.plazasConvocadas == 475)].programa[0].temaIds.length()")
						.value(org.hamcrest.Matchers.contains(1)))
				.andExpect(jsonPath("$.convocatorias[?(@.plazasConvocadas == 1450)].programa[*]")
						.value(org.hamcrest.Matchers.empty()));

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

	@Test
	void una_pregunta_corregida_en_el_fichero_actualiza_la_misma_pregunta_sin_duplicarla() {
		Paquete original = datos.leer();
		assertThat(datos.aplicar(original).errores()).isEmpty();
		Pregunta p = original.preguntas().stream().filter(x -> x.clave().startsWith("CTH-civil-")).findFirst().orElseThrow();
		long id = idDeClave(p.clave());
		long versiones = contar("SELECT COUNT(*) FROM pregunta_version WHERE pregunta_id = " + id);
		long total = contar("SELECT COUNT(*) FROM pregunta");
		List<String> opciones = new ArrayList<>(p.opciones());
		opciones.set(1, opciones.get(1) + " (corregida)");
		Pregunta corregida = new Pregunta(p.clave(), p.tipo(), p.enunciado(), opciones, p.correcta(),
				p.explicacion() + " Revisada.", p.norma(), p.articulo(), p.url(), p.origen(), p.detalleOrigen(),
				p.categorias(), p.temas(), p.soloEnExamen());
		Paquete cambiados = conPregunta(original, p, corregida);
		try {
			// Misma pregunta, versión nueva con el contenido corregido
			ResultadoCarga r = datos.aplicar(cambiados);
			assertThat(r.creados()).isZero();
			assertThat(r.actualizadas()).isEqualTo(1);
			assertThat(r.errores()).isEmpty();
			assertThat(idDeClave(p.clave())).isEqualTo(id);
			assertThat(contar("SELECT COUNT(*) FROM pregunta")).isEqualTo(total);
			assertThat(contar("SELECT COUNT(*) FROM pregunta_version WHERE pregunta_id = " + id)).isEqualTo(versiones + 1);
			assertThat(jdbc.sql("""
					SELECT v.explicacion FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
					 WHERE p.id = ?""").param(id).query(String.class).single()).endsWith("Revisada.");

			// Sin cambios en el fichero, una nueva carga no toca nada
			assertThat(datos.aplicar(cambiados).actualizadas()).isZero();

			// Una pregunta cargada antes de existir las claves se adopta por su contenido, sin duplicarla
			jdbc.sql("DELETE FROM clave_contenido WHERE tipo = 'PREGUNTA' AND clave = ?").param(p.clave()).update();
			assertThat(datos.aplicar(cambiados).creados()).isZero();
			assertThat(idDeClave(p.clave())).isEqualTo(id);
			assertThat(contar("SELECT COUNT(*) FROM pregunta_version WHERE pregunta_id = " + id)).isEqualTo(versiones + 1);
		} finally {
			datos.aplicar(original);
		}
		assertThat(contar("SELECT COUNT(*) FROM pregunta_version WHERE pregunta_id = " + id)).isEqualTo(versiones + 2);
	}

	@Test
	void las_claves_del_fichero_son_coherentes() {
		Pregunta a = new Pregunta("A-1", "TEST", "Enunciado de la primera pregunta", List.of("Uno", "Dos"), 0, null,
				null, null, null, null, null, List.of(), List.of(), null);
		Pregunta otraConLaMismaClave = new Pregunta("A-1", "TEST", "Enunciado de otra pregunta distinta",
				List.of("Uno", "Dos"), 0, null, null, null, null, null, null, List.of(), List.of(), null);
		Pregunta mismoContenidoOtraClave = new Pregunta("A-2", "TEST", "Enunciado de la primera pregunta",
				List.of("Dos", "Uno"), 1, null, null, null, null, null, null, List.of(), List.of(), null);
		Pregunta sinClave = new Pregunta(null, "TEST", "Enunciado sin clave", List.of("Uno", "Dos"), 0, null, null,
				null, null, null, null, List.of(), List.of(), null);

		FormatoPaquete.comprobar(soloPreguntas(a, a));
		assertThatThrownBy(() -> FormatoPaquete.comprobar(soloPreguntas(a, otraConLaMismaClave)))
				.hasMessageContaining("A-1");
		assertThatThrownBy(() -> FormatoPaquete.comprobar(soloPreguntas(a, mismoContenidoOtraClave)))
				.hasMessageContaining("mismo contenido");
		assertThatThrownBy(() -> FormatoPaquete.comprobar(soloPreguntas(sinClave)))
				.hasMessageContaining("sin clave");
		// El fichero real cumple las reglas (leer() las comprueba)
		datos.leer();
	}

	private static Paquete soloPreguntas(Pregunta... preguntas) {
		return new Paquete(List.of(), List.of(), List.of(), List.of(preguntas), List.of(), List.of());
	}

	private static Paquete conPregunta(Paquete d, Pregunta vieja, Pregunta nueva) {
		List<Pregunta> preguntas = d.preguntas().stream().map(x -> x == vieja ? nueva : x).toList();
		return new Paquete(d.normas(), d.categorias(), d.oposiciones(), preguntas, d.examenes(), d.plantillas());
	}

	private long idDeClave(String clave) {
		return jdbc.sql("SELECT entidad_id FROM clave_contenido WHERE tipo = 'PREGUNTA' AND clave = ?").param(clave)
				.query(Long.class).single();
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
