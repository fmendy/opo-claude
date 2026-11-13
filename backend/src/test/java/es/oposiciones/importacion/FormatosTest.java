package es.oposiciones.importacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Importación desde Excel, Aiken y GIFT y exportación en los cuatro formatos (plan §7.5).
 */
class FormatosTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	private String s;
	private Sesion admin;
	private Sesion opositor;
	private long tema;
	private long categoria;

	@BeforeEach
	void preparar() throws Exception {
		String n = String.valueOf(System.nanoTime());
		s = n.substring(n.length() - 9);
		admin = iniciarSesion("admin-formatos", CodigoRol.ADMINISTRADOR);
		opositor = iniciarSesion("formatos-" + s, CodigoRol.OPOSITOR);
		long opo = crear(admin, "/api/v1/admin/oposiciones", "{\"titulo\":\"Formatos " + s + "\",\"nivel\":\"C1\"}");
		tema = crear(admin, "/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema " + s + "\"}");
		categoria = crear(admin, "/api/v1/admin/categorias", "{\"nombre\":\"Formatos " + s + "\"}");
	}

	@Test
	void importa_aiken_con_temas_comunes() throws Exception {
		String aiken = """
				¿Qué órgano ejerce la potestad legislativa? %1$s
				A. Las Cortes Generales
				B. El Gobierno
				C. El Tribunal Constitucional
				ANSWER: A

				¿Quién sanciona las leyes? %1$s
				A) El Rey
				B) El Presidente del Gobierno
				ANSWER: A

				Pregunta sin respuesta %1$s
				A. Uno
				B. Dos
				""".formatted(s);
		String json = subir("preguntas.txt", aiken.getBytes(StandardCharsets.UTF_8), r -> r.param("formato", "AIKEN")
				.param("temaIds", String.valueOf(tema)).param("categoriaIds", String.valueOf(categoria)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lote.formato").value("AIKEN"))
				.andExpect(jsonPath("$.lote.filasTotales").value(3))
				.andExpect(jsonPath("$.lote.filasCorrectas").value(2))
				.andExpect(jsonPath("$.incidencias", hasSize(1)))
				.andExpect(jsonPath("$.incidencias[0].fila").value(4))
				.andExpect(jsonPath("$.incidencias[0].mensaje", containsString("ANSWER")))
				.andReturn().getResponse().getContentAsString();
		long lote = id(json, "$.lote.id");
		// El informe de errores no lleva la columna interna: su motivo va en «errores»
		String errores = con(opositor, get("/api/v1/importaciones/{id}/errores.csv", lote)).andReturn().getResponse()
				.getContentAsString(StandardCharsets.UTF_8);
		assertThat(errores).doesNotContain(FormatosImportacion.ERROR_FORMATO).contains("ANSWER").contains("Pregunta sin respuesta");

		confirmar(lote);
		assertThat(jdbc.sql("""
				SELECT COUNT(*) FROM pregunta p JOIN pregunta_tema pt ON pt.pregunta_id = p.id AND pt.tema_id = ?
				  JOIN pregunta_categoria pc ON pc.pregunta_id = p.id AND pc.categoria_id = ?
				 WHERE p.autor_id = ?""").params(tema, categoria, opositor.usuarioId()).query(Long.class).single())
				.isEqualTo(2);
	}

	@Test
	void importa_gift_y_senala_los_tipos_no_admitidos() throws Exception {
		String gift = """
				// Banco exportado de Moodle
				::P1:: ¿Cuál es la capital de España? %1$s {
				  =Madrid
				  ~Toledo
				  ####Artículo 5 de la Constitución.
				}

				Desarrolla el Título Preliminar de la Constitución %1$s {}

				¿Cuántos artículos tiene la Constitución? %1$s {#169}
				""".formatted(s);
		subir("banco.gift", gift.getBytes(StandardCharsets.UTF_8), r -> r.param("temaIds", String.valueOf(tema)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lote.formato").value("GIFT"))
				.andExpect(jsonPath("$.lote.filasCorrectas").value(2))
				.andExpect(jsonPath("$.incidencias[0].fila").value(4))
				.andExpect(jsonPath("$.incidencias[0].mensaje", containsString("numéricas")));
	}

	@Test
	void importa_excel() throws Exception {
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		Workbook libro = new Workbook(salida, "Prueba", "1.0");
		Worksheet hoja = libro.newWorksheet("Hoja1");
		List<String> cabecera = List.of("Enunciado", "opcion_1", "opcion_2", "correcta", "temas", "");
		for (int c = 0; c < cabecera.size(); c++) {
			hoja.value(0, c, cabecera.get(c));
		}
		hoja.value(1, 0, "¿Qué artículo de la Constitución regula la Corona? " + s);
		hoja.value(1, 1, "El 56");
		hoja.value(1, 2, "El 1");
		hoja.value(1, 3, 1); // número: se lee «1», no «1.0»
		hoja.value(1, 4, tema); // un solo tema, también numérico
		hoja.value(2, 0, "Fila con la correcta fuera de rango " + s);
		hoja.value(2, 1, "A");
		hoja.value(2, 2, "B");
		hoja.value(2, 3, 3);
		hoja.value(2, 4, tema);
		libro.finish();
		subir("preguntas.xlsx", salida.toByteArray(), r -> r)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lote.formato").value("EXCEL"))
				.andExpect(jsonPath("$.lote.filasCorrectas").value(1))
				.andExpect(jsonPath("$.incidencias[0].fila").value(3))
				.andExpect(jsonPath("$.incidencias[0].columna").value("correcta"));
		// Un fichero que no es un Excel
		subir("roto.xlsx", "no es un excel".getBytes(StandardCharsets.UTF_8), r -> r)
				.andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("excel-ilegible"));
	}

	@Test
	void exporta_en_los_cuatro_formatos_y_se_vuelve_a_importar_igual() throws Exception {
		crear(opositor, "/api/v1/preguntas", """
				{"enunciado":"¿Qué dice el artículo 1.3 {de la} Constitución? %s\\nSegunda línea","temaIds":[%d],"categoriaIds":[%d],
				 "publicar":true,"explicacion":"Monarquía: forma política #1","opciones":[{"texto":"Monarquía = parlamentaria","correcta":true},
				 {"texto":"República ~ federal"},{"texto":"Ninguna de las anteriores"}]}""".formatted(s, tema, categoria));
		crear(opositor, "/api/v1/preguntas", """
				{"tipo":"DESARROLLO","enunciado":"Desarrolla el Título Preliminar %s","temaIds":[%d],"publicar":true}"""
				.formatted(s, tema));

		// CSV: las columnas de la plantilla, con ids
		String csv = new String(exportar("CSV").andExpect(header().string("X-Preguntas-Exportadas", "2"))
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("preguntas.csv")))
				.andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
		LectorCsv.Fichero fichero = LectorCsv.leer(LectorCsv.decodificar(csv.getBytes(StandardCharsets.UTF_8)));
		assertThat(fichero.filas()).hasSize(2);
		assertThat(fichero.filas().getFirst().valor("temas")).isEqualTo(String.valueOf(tema));
		assertThat(fichero.filas().getFirst().valor("categorias")).isEqualTo(String.valueOf(categoria));
		assertThat(fichero.filas().getFirst().valor("correcta")).isEqualTo("1");
		assertThat(fichero.filas().get(1).valor("tipo")).isEqualTo("DESARROLLO");
		reimportarIdenticas("exportado.csv", csv.getBytes(StandardCharsets.UTF_8), null, 2);

		// Excel
		byte[] excel = exportar("EXCEL").andReturn().getResponse().getContentAsByteArray();
		try (ReadableWorkbook libro = new ReadableWorkbook(new ByteArrayInputStream(excel))) {
			List<Row> filas = libro.getFirstSheet().read();
			assertThat(filas).hasSize(3);
			assertThat(filas.getFirst().getCellText(0)).isEqualTo("tipo");
		}
		reimportarIdenticas("exportado.xlsx", excel, null, 2);

		// Aiken: solo test
		byte[] aiken = exportar("AIKEN").andExpect(header().string("X-Preguntas-Omitidas", "1"))
				.andReturn().getResponse().getContentAsByteArray();
		assertThat(new String(aiken, StandardCharsets.UTF_8)).contains("ANSWER: A").doesNotContain("Desarrolla");
		reimportarIdenticas("exportado.txt", aiken, "AIKEN", 1);

		// GIFT: con explicación y escapes; el desarrollo como ensayo
		byte[] gift = exportar("GIFT").andReturn().getResponse().getContentAsByteArray();
		assertThat(new String(gift, StandardCharsets.UTF_8)).contains("\\{de la\\}").contains("####").contains("\\~");
		reimportarIdenticas("exportado.gift", gift, null, 2);

		// «Todas» solo para administradores; formato desconocido
		con(opositor, get("/api/v1/importaciones/exportar").param("todas", "true")).andExpect(status().isForbidden());
		exportar("PDF").andExpect(status().isUnprocessableEntity());
		con(admin, get("/api/v1/importaciones/exportar").param("todas", "true").param("formato", "GIFT"))
				.andExpect(status().isOk());
	}

	/** Reimportar lo exportado no crea nada: cada pregunta es idéntica a la original. */
	private void reimportarIdenticas(String nombre, byte[] contenido, String formato, int preguntas) throws Exception {
		subir(nombre, contenido, r -> formato == null ? r : r.param("formato", formato))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lote.filasTotales").value(preguntas))
				.andExpect(jsonPath("$.lote.filasCorrectas").value(0))
				.andExpect(jsonPath("$.incidencias[*].mensaje", org.hamcrest.Matchers.everyItem(containsString("idéntica"))));
	}

	private ResultActions exportar(String formato) throws Exception {
		return con(opositor, get("/api/v1/importaciones/exportar").param("formato", formato));
	}

	private void confirmar(long lote) throws Exception {
		con(opositor, post("/api/v1/importaciones/{id}/confirmar", lote)).andExpect(status().isAccepted());
		long limite = System.nanoTime() + 60_000_000_000L;
		while (System.nanoTime() < limite) {
			String r = con(opositor, get("/api/v1/importaciones/{id}", lote)).andReturn().getResponse().getContentAsString();
			if ("IMPORTADA".equals(JsonPath.read(r, "$.lote.estado"))) {
				return;
			}
			Thread.sleep(200);
		}
		throw new AssertionError("La importación no ha terminado a tiempo");
	}

	private interface Ajuste {
		MockMultipartHttpServletRequestBuilder aplicar(MockMultipartHttpServletRequestBuilder r);
	}

	private ResultActions subir(String nombre, byte[] contenido, Ajuste ajuste) throws Exception {
		return mvc.perform(ajuste.aplicar(multipart("/api/v1/importaciones")
				.file(new MockMultipartFile("fichero", nombre, "application/octet-stream", contenido)))
				.header(HttpHeaders.AUTHORIZATION, opositor.bearer()));
	}

	private ResultActions con(Sesion sesion, MockHttpServletRequestBuilder peticion) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, sesion.bearer()));
	}

	private long crear(Sesion sesion, String ruta, String json) throws Exception {
		String r = con(sesion, post(ruta).contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return id(r, "$.id");
	}

	private static long id(String json, String ruta) {
		return ((Number) JsonPath.read(json, ruta)).longValue();
	}
}
