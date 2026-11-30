package es.oposiciones.paquete;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.oposicion.ConvocatoriaDtos.EnlacePeticion;
import es.oposiciones.paquete.FormatoPaquete.Convocatoria;
import es.oposiciones.paquete.FormatoPaquete.Examen;
import es.oposiciones.paquete.FormatoPaquete.Imagen;
import es.oposiciones.paquete.FormatoPaquete.Oposicion;
import es.oposiciones.paquete.FormatoPaquete.Paquete;
import es.oposiciones.paquete.FormatoPaquete.Pregunta;
import es.oposiciones.paquete.FormatoPaquete.PreguntaNumerada;
import es.oposiciones.paquete.FormatoPaquete.Seccion;
import es.oposiciones.paquete.FormatoPaquete.Tema;
import es.oposiciones.paquete.FormatoPaquete.TemaPrograma;
import tools.jackson.databind.json.JsonMapper;

/** Con el contenido inicial cargado (mismas propiedades que DatosDemostracionTest: comparten contexto). */
@TestPropertySource(properties = { "opo.datos-demo.habilitado=true", "opo.seguridad.acceso-desarrollo-habilitado=true" })
class PaquetesTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private JsonMapper json;

	@Test
	void exportar_e_importar_en_la_misma_instalacion_no_cambia_nada() throws Exception {
		Sesion admin = iniciarSesion("admin-paq-" + sufijo(), CodigoRol.ADMINISTRADOR);
		byte[] exportado = exportarHacienda(admin);
		Paquete paquete = json.readValue(exportado, Paquete.class);
		assertThat(paquete.oposiciones()).extracting(FormatoPaquete.Oposicion::titulo).contains("Cuerpo Técnico de Hacienda");
		assertThat(paquete.examenes()).hasSize(2);
		assertThat(paquete.preguntas()).allSatisfy(p -> assertThat(p.clave()).isNotBlank());

		String vista = subir(admin, "hacienda.json", exportado).andExpect(status().isOk())
				.andExpect(jsonPath("$.paquete.estado").value("ANALIZADO"))
				.andExpect(jsonPath("$.diferencias.resumen.preguntasNuevas").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.preguntasModificadas").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.oposicionesNuevas").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.temasNuevos").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.categoriasNuevas").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.normasNuevas").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.examenesNuevos").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.plantillasNuevas").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.errores").value(0))
				.andReturn().getResponse().getContentAsString();
		assertThat(JsonPath.<Integer>read(vista, "$.diferencias.resumen.preguntasSinCambios")).isGreaterThan(700);
		long id = ((Number) JsonPath.read(vista, "$.paquete.id")).longValue();

		con(admin, post("/api/v1/admin/paquetes/{id}/descartar", id)).andExpect(status().isOk())
				.andExpect(jsonPath("$.paquete.estado").value("DESCARTADO"));
		con(admin, post("/api/v1/admin/paquetes/{id}/aplicar", id)).andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.codigo").value("paquete-no-aplicable"));
		con(admin, get("/api/v1/admin/paquetes")).andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == " + id + ")].estado").value("DESCARTADO"));
	}

	@Test
	void la_vista_previa_no_cambia_nada_y_al_aplicar_se_actualiza_la_misma_pregunta() throws Exception {
		String s = sufijo();
		Sesion admin = iniciarSesion("admin-paq-" + s, CodigoRol.ADMINISTRADOR);
		Paquete exportado = json.readValue(exportarHacienda(admin), Paquete.class);
		Pregunta original = exportado.preguntas().stream().filter(p -> p.clave().startsWith("CTH-civil-")).findFirst()
				.orElseThrow();
		Pregunta revisada = new Pregunta(original.clave(), original.tipo(), original.enunciado(), original.opciones(),
				original.correcta(), original.explicacion() + " Revisada en el paquete " + s + ".", original.norma(),
				original.articulo(), original.url(), original.origen(), original.detalleOrigen(), original.categorias(),
				original.temas(), original.soloEnExamen());
		Pregunta nueva = new Pregunta("PRUEBA-" + s, "TEST", "¿Qué comprueba la pregunta de prueba del paquete " + s + "?",
				List.of("La importación de paquetes", "Nada en absoluto", "La exportación a PDF", "El repaso espaciado"), 0,
				"Es una pregunta de prueba.", null, null, null, "PROPIA", null, original.categorias(), original.temas(), null);
		Pregunta mala = new Pregunta("PRUEBA-MAL-" + s, "TEST", "¿Esta pregunta del paquete " + s + " tiene una categoría?",
				List.of("No", "Sí"), 0, null, null, null, null, null, null, List.of("Categoría inexistente " + s),
				original.temas(), null);
		long id = idDeClave(original.clave());
		String explicacionAntes = explicacion(id);

		String vista = subir(admin, "cambios.json", paquete(exportado, revisada, nueva, mala)).andExpect(status().isOk())
				.andExpect(jsonPath("$.diferencias.resumen.preguntasNuevas").value(1))
				.andExpect(jsonPath("$.diferencias.resumen.preguntasModificadas").value(1))
				.andExpect(jsonPath("$.diferencias.resumen.errores").value(1))
				.andExpect(jsonPath("$.diferencias.errores[0].elemento").value("Pregunta PRUEBA-MAL-" + s))
				.andReturn().getResponse().getContentAsString();
		List<String> campos = JsonPath.read(vista,
				"$.diferencias.preguntas[?(@.clave == '" + original.clave() + "')].campos[*].campo");
		assertThat(campos).containsExactly("Explicación");
		assertThat(JsonPath.<List<String>>read(vista,
				"$.diferencias.preguntas[?(@.clave == '" + original.clave() + "')].campos[0].despues").getFirst())
				.endsWith("Revisada en el paquete " + s + ".");
		// La vista previa no cambia nada
		assertThat(explicacion(id)).isEqualTo(explicacionAntes);
		assertThat(jdbc.sql("SELECT COUNT(*) FROM clave_contenido WHERE clave = ?").param("PRUEBA-" + s)
				.query(Long.class).single()).isZero();

		long paquete = ((Number) JsonPath.read(vista, "$.paquete.id")).longValue();
		con(admin, post("/api/v1/admin/paquetes/{id}/aplicar", paquete)).andExpect(status().isAccepted())
				.andExpect(jsonPath("$.paquete.estado").value("APLICANDO"));
		String resultado = esperar(admin, paquete);
		assertThat(JsonPath.<String>read(resultado, "$.paquete.estado")).isEqualTo("APLICADO");
		assertThat(JsonPath.<String>read(resultado, "$.paquete.aplicadoPor")).isEqualTo("admin-paq-" + s);
		assertThat(JsonPath.<Integer>read(resultado, "$.resultado.creados")).isEqualTo(1);
		assertThat(JsonPath.<Integer>read(resultado, "$.resultado.actualizadas")).isEqualTo(1);
		assertThat(JsonPath.<List<String>>read(resultado, "$.resultado.errores[*].elemento"))
				.containsExactly("Pregunta PRUEBA-MAL-" + s);

		// La misma pregunta, con una versión nueva; la nueva es del sistema y la firma su motivo
		assertThat(idDeClave(original.clave())).isEqualTo(id);
		assertThat(explicacion(id)).endsWith("Revisada en el paquete " + s + ".");
		long creada = idDeClave("PRUEBA-" + s);
		assertThat(jdbc.sql("SELECT autor_id FROM pregunta WHERE id = ?").param(creada).query(Long.class).single()).isEqualTo(1);
		assertThat(jdbc.sql("""
				SELECT r.motivo FROM pregunta_aud a JOIN revision_auditoria r ON r.id = a.revision_id
				 WHERE a.id = ? ORDER BY r.id DESC LIMIT 1""").param(id).query(String.class).single())
				.startsWith("Paquete de contenido " + paquete).endsWith("aplicado por admin-paq-" + s);

		// Se deja como estaba: el paquete exportado devuelve la explicación y la de prueba se elimina
		long restaurar = ((Number) JsonPath.read(subir(admin, "original.json", paquete(exportado, original))
				.andExpect(jsonPath("$.diferencias.resumen.preguntasModificadas").value(1))
				.andReturn().getResponse().getContentAsString(), "$.paquete.id")).longValue();
		con(admin, post("/api/v1/admin/paquetes/{id}/aplicar", restaurar)).andExpect(status().isAccepted());
		assertThat(JsonPath.<Integer>read(esperar(admin, restaurar), "$.resultado.actualizadas")).isEqualTo(1);
		assertThat(explicacion(id)).isEqualTo(explicacionAntes);
		con(admin, delete("/api/v1/preguntas/{id}", creada)).andExpect(status().isNoContent());
	}

	@Test
	void varias_convocatorias_por_oposicion_y_puesta_al_dia_de_temas_y_convocatorias() throws Exception {
		String s = sufijo();
		Sesion admin = iniciarSesion("admin-paq-" + s, CodigoRol.ADMINISTRADOR);
		String clave = "PRU" + s;
		List<Tema> temario = List.of(new Tema("I", 1, "Primer tema " + s, "Descripción del primer tema"),
				new Tema("I", 2, "Segundo tema " + s, "Descripción del segundo tema"),
				new Tema("II", 1, "Tercer tema " + s, "Descripción del tercer tema"));
		Convocatoria libre = new Convocatoria("Ingreso libre " + s, LocalDate.of(2026, 11, 26), "https://www.boe.es/a", 100, 10,
				null, List.of(new EnlacePeticion("BOE", "https://www.boe.es/a", "BOE")), List.of(), null, null,
				LocalDate.of(2026, 11, 27), null);
		Convocatoria interna = new Convocatoria("Promoción interna " + s, LocalDate.of(2026, 11, 26), null, 50, 5, true,
				List.of(), List.of(), List.of(0, 2),
				List.of(new TemaPrograma("I. Bloque propio", "1", "Primer tema oficial " + s, List.of(0, 2)),
						new TemaPrograma(null, "2", "Segundo", null)), null, null);
		Pregunta pregunta = new Pregunta("PRU-EX-" + s, "TEST", "¿Qué prueba el examen de promoción interna " + s + "?",
				List.of("Que cuelga de su convocatoria", "Nada", "El PDF", "El repaso"), 0, "Prueba.", null, null, null, "OFICIAL",
				null, List.of(), List.of(List.of(clave, 2)), null);
		// Una captura del cuestionario, citada en el enunciado de la sección
		String claveImagen = "prueba-" + s.toLowerCase();
		byte[] png = png();
		Imagen imagen = new Imagen(claveImagen, "image/png", "Captura de prueba", Base64.getEncoder().encodeToString(png));
		Examen examen = new Examen(clave, interna.titulo(), "Ejercicio de prueba " + s, null, "TEST", LocalDate.of(2027, 5, 1),
				60, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO, null, null, null,
				List.of(new Seccion("Cuestionario", "Mira la captura:\n\n![Captura de prueba](imagen:" + claveImagen + ")", true,
						List.of(new PreguntaNumerada("1", pregunta)), null, null, null, null)), List.of(), null);
		String titulo = "Oposición de prueba " + s;

		String vista = subir(admin, "convocatorias.json", json.writeValueAsBytes(new Paquete(List.of(), List.of(),
				List.of(new Oposicion(clave, titulo, "A2", null, temario, null, List.of(libre, interna))), List.of(),
				List.of(examen), List.of(), List.of(imagen)))).andExpect(status().isOk())
				.andExpect(jsonPath("$.diferencias.resumen.convocatoriasNuevas").value(2))
				.andExpect(jsonPath("$.diferencias.resumen.examenesNuevos").value(1))
				.andExpect(jsonPath("$.diferencias.resumen.errores").value(0)).andReturn().getResponse().getContentAsString();
		// Imagen, oposición, 3 temas, 2 convocatorias, la pregunta del examen y el examen
		assertThat(JsonPath.<Integer>read(aplicarSinErrores(admin, vista), "$.resultado.creados")).isEqualTo(9);

		// La imagen se sirve sin sesión, con caché y ETag; la desconocida es 404
		String etag = mvc.perform(get("/api/v1/imagenes/{clave}", claveImagen)).andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
				.andExpect(content().bytes(png)).andReturn().getResponse().getHeader(HttpHeaders.ETAG);
		mvc.perform(get("/api/v1/imagenes/{clave}", claveImagen).header(HttpHeaders.IF_NONE_MATCH, etag))
				.andExpect(status().isNotModified());
		mvc.perform(get("/api/v1/imagenes/{clave}", "no-existe-" + claveImagen)).andExpect(status().isNotFound());

		long opo = jdbc.sql("SELECT id FROM oposicion WHERE titulo = ?").param(titulo).query(Long.class).single();
		long idInterna = jdbc.sql("SELECT id FROM convocatoria WHERE oposicion_id = ? AND titulo = ?")
				.params(opo, interna.titulo()).query(Long.class).single();
		assertThat(jdbc.sql("SELECT promocion_interna FROM convocatoria WHERE id = ?").param(idInterna).query(Boolean.class)
				.single()).isTrue();
		assertThat(temarioDe(idInterna)).containsExactly("1:1", "2:3");
		// Programa oficial tal como se publica, independiente del temario base
		mvc.perform(get("/api/v1/convocatorias/{id}", idInterna)).andExpect(status().isOk())
				.andExpect(jsonPath("$.programa[*].numero").value(org.hamcrest.Matchers.contains("1", "2")))
				.andExpect(jsonPath("$.programa[0].bloque").value("I. Bloque propio"))
				.andExpect(jsonPath("$.programa[1].bloque").doesNotExist())
				.andExpect(jsonPath("$.programa[0].temaIds").value(org.hamcrest.Matchers.contains(
						temaId(opo, 1).intValue(), temaId(opo, 3).intValue())))
				.andExpect(jsonPath("$.programa[1].temaIds").isEmpty());

		// El PDF del examen lleva la captura (si no, saldría su descripción entre corchetes)
		long idExamen = jdbc.sql("SELECT id FROM examen_oficial WHERE titulo = ?").param(examen.titulo()).query(Long.class).single();
		jdbc.sql("UPDATE examen_oficial SET publicado = 1 WHERE id = ?").param(idExamen).update();
		mvc.perform(get("/api/v1/examenes/oficiales/{id}/pdf", idExamen)).andExpect(status().isOk());

		// En la administración, un tema de otra oposición se rechaza y un PUT sin programa lo conserva
		String conv = con(admin, get("/api/v1/admin/convocatorias/{id}", idInterna)).andReturn().getResponse().getContentAsString();
		int version = JsonPath.read(conv, "$.version");
		con(admin, put("/api/v1/admin/convocatorias/{id}", idInterna).contentType(MediaType.APPLICATION_JSON).content(
				"{\"titulo\":\"" + interna.titulo() + "\",\"promocionInterna\":true,\"version\":" + version
						+ ",\"programa\":[{\"numero\":\"1\",\"titulo\":\"Otro\",\"temaIds\":[" + Long.MAX_VALUE + "]}]}"))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.codigo").value("tema-de-otra-oposicion"));
		con(admin, put("/api/v1/admin/convocatorias/{id}", idInterna).contentType(MediaType.APPLICATION_JSON).content(
				"{\"titulo\":\"" + interna.titulo() + "\",\"promocionInterna\":true,\"plazasConvocadas\":50,"
						+ "\"plazasDiscapacidad\":5,\"version\":" + version + "}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.programa.length()").value(2));
		assertThat(jdbc.sql("SELECT convocatoria_id FROM examen_oficial WHERE titulo = ?").param(examen.titulo())
				.query(Long.class).single()).isEqualTo(idInterna);

		// El paquete cambia: plazas de la convocatoria libre y título del segundo tema
		Convocatoria libre2 = new Convocatoria(libre.titulo(), libre.fecha(), libre.enlaceBoe(), 120, 12, null, libre.enlaces(),
				List.of(), null, null, LocalDate.of(2026, 11, 27), LocalDate.of(2026, 12, 28));
		List<Tema> temario2 = List.of(temario.get(0), new Tema("I", 2, "Segundo tema revisado " + s, "Otra descripción"),
				temario.get(2));
		byte[] cambiado = json.writeValueAsBytes(new Paquete(List.of(), List.of(),
				List.of(new Oposicion(clave, titulo, "A2", null, temario2, null, List.of(libre2, interna))), List.of(),
				List.of(examen), List.of()));
		vista = subir(admin, "cambiado.json", cambiado).andExpect(status().isOk())
				.andExpect(jsonPath("$.diferencias.resumen.convocatoriasNuevas").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.convocatoriasModificadas").value(1))
				.andExpect(jsonPath("$.diferencias.convocatoriasModificadas[0]").value(titulo + ": " + libre.titulo()))
				.andExpect(jsonPath("$.diferencias.resumen.temasModificados").value(1))
				.andReturn().getResponse().getContentAsString();
		aplicarSinErrores(admin, vista);
		assertThat(jdbc.sql("SELECT plazas_convocadas FROM convocatoria WHERE oposicion_id = ? AND titulo = ?")
				.params(opo, libre.titulo()).query(Integer.class).single()).isEqualTo(120);
		assertThat(jdbc.sql("SELECT titulo FROM tema WHERE oposicion_id = ? AND orden = 2").param(opo).query(String.class)
				.single()).isEqualTo("Segundo tema revisado " + s);

		// Lo editado después en la aplicación se respeta mientras el paquete no cambie
		jdbc.sql("UPDATE convocatoria SET plazas_convocadas = 130 WHERE oposicion_id = ? AND titulo = ?")
				.params(opo, libre.titulo()).update();
		subir(admin, "igual.json", cambiado).andExpect(status().isOk())
				.andExpect(jsonPath("$.diferencias.resumen.convocatoriasModificadas").value(0))
				.andExpect(jsonPath("$.diferencias.resumen.temasModificados").value(0));
	}

	private String aplicarSinErrores(Sesion admin, String vista) throws Exception {
		long id = ((Number) JsonPath.read(vista, "$.paquete.id")).longValue();
		con(admin, post("/api/v1/admin/paquetes/{id}/aplicar", id)).andExpect(status().isAccepted());
		String resultado = esperar(admin, id);
		assertThat(JsonPath.<String>read(resultado, "$.paquete.estado")).isEqualTo("APLICADO");
		assertThat(JsonPath.<List<Object>>read(resultado, "$.resultado.errores")).isEmpty();
		return resultado;
	}

	private Long temaId(long oposicion, int orden) {
		return jdbc.sql("SELECT id FROM tema WHERE oposicion_id = ? AND orden = ?").params(oposicion, orden).query(Long.class).single();
	}

	/** Un PNG pequeño de verdad (lo lee el generador de PDF). */
	private static byte[] png() throws java.io.IOException {
		java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(4, 3, java.awt.image.BufferedImage.TYPE_INT_RGB);
		java.io.ByteArrayOutputStream salida = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(i, "png", salida);
		return salida.toByteArray();
	}

	/** «número:orden del tema en el temario base» del temario de una convocatoria. */
	private List<String> temarioDe(long convocatoria) {
		return jdbc.sql("""
				SELECT CONCAT(ct.numero_orden, ':', t.orden) FROM convocatoria_tema ct JOIN tema t ON t.id = ct.tema_id
				 WHERE ct.convocatoria_id = ? ORDER BY ct.numero_orden""").param(convocatoria).query(String.class).list();
	}

	@Test
	void rechaza_lo_que_no_es_un_paquete_y_solo_lo_usan_los_administradores() throws Exception {
		String s = sufijo();
		Sesion admin = iniciarSesion("admin-paq-" + s, CodigoRol.ADMINISTRADOR);
		Sesion opositor = iniciarSesion("opo-paq-" + s, CodigoRol.OPOSITOR);
		subir(admin, "texto.json", "esto no es JSON".getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("paquete-invalido"));
		subir(admin, "sin-clave.json", """
				{"preguntas":[{"enunciado":"Una pregunta sin clave en el paquete","opciones":["Sí","No"]}]}"""
				.getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("paquete-invalido"));
		subir(opositor, "x.json", "{}".getBytes(StandardCharsets.UTF_8)).andExpect(status().isForbidden());
		con(opositor, get("/api/v1/admin/paquetes/exportar")).andExpect(status().isForbidden());
		con(admin, get("/api/v1/admin/paquetes/{id}", 999_999_999)).andExpect(status().isNotFound());
	}

	private byte[] exportarHacienda(Sesion admin) throws Exception {
		long hacienda = jdbc.sql("SELECT id FROM oposicion WHERE titulo = 'Cuerpo Técnico de Hacienda' AND eliminado = 0")
				.query(Long.class).single();
		return con(admin, get("/api/v1/admin/paquetes/exportar").param("oposicionId", String.valueOf(hacienda)))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
						org.hamcrest.Matchers.containsString("paquete-contenido-")))
				.andReturn().getResponse().getContentAsByteArray();
	}

	/** El paquete exportado, solo con estas preguntas en el banco y sin exámenes ni plantillas. */
	private byte[] paquete(Paquete base, Pregunta... preguntas) {
		return json.writeValueAsBytes(new Paquete(base.normas(), base.categorias(), base.oposiciones(),
				List.of(preguntas), List.of(), List.of()));
	}

	private String esperar(Sesion admin, long paquete) throws Exception {
		for (int i = 0; i < 300; i++) {
			String detalle = con(admin, get("/api/v1/admin/paquetes/{id}", paquete)).andExpect(status().isOk())
					.andReturn().getResponse().getContentAsString();
			if (!"APLICANDO".equals(JsonPath.read(detalle, "$.paquete.estado"))) {
				return detalle;
			}
			Thread.sleep(100);
		}
		throw new AssertionError("El paquete " + paquete + " no terminó de aplicarse");
	}

	private ResultActions subir(Sesion sesion, String nombre, byte[] contenido) throws Exception {
		return mvc.perform(multipart("/api/v1/admin/paquetes")
				.file(new MockMultipartFile("fichero", nombre, "application/json", contenido))
				.header(HttpHeaders.AUTHORIZATION, sesion.bearer()));
	}

	private ResultActions con(Sesion sesion,
			org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, sesion.bearer()));
	}

	private long idDeClave(String clave) {
		return jdbc.sql("SELECT entidad_id FROM clave_contenido WHERE tipo = 'PREGUNTA' AND clave = ?").param(clave)
				.query(Long.class).single();
	}

	private String explicacion(long id) {
		return jdbc.sql("""
				SELECT v.explicacion FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
				 WHERE p.id = ?""").param(id).query(String.class).single();
	}

	private static String sufijo() {
		return UUID.randomUUID().toString().substring(0, 8);
	}
}
