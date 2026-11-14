package es.oposiciones.examen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Paquete PDF (plan §7.2): tres documentos en un ZIP, con la misma numeración y el mismo
 * orden de opciones en el examen y en las soluciones.
 */
class PdfExamenTest extends PruebaIntegracion {

	private Sesion admin;
	private String sufijo;
	private long tema;
	private long convocatoria;

	@BeforeEach
	void preparar() throws Exception {
		admin = iniciarSesion("admin-pdf", CodigoRol.ADMINISTRADOR);
		sufijo = String.valueOf(System.nanoTime());
		long opo = id(crear("/api/v1/admin/oposiciones", "{\"titulo\":\"Pdf " + sufijo + "\",\"nivel\":\"C1\"}"));
		tema = id(crear("/api/v1/admin/temas", "{\"oposicionId\":" + opo + ",\"titulo\":\"Tema\"}"));
		convocatoria = id(crear("/api/v1/admin/convocatorias", "{\"oposicionId\":" + opo + ",\"titulo\":\"Conv " + sufijo + "\"}"));
	}

	@Test
	void examen_oficial_con_tabla_y_supuesto() throws Exception {
		long p1 = pregunta("¿Qué editorial tiene más ejemplares?");
		long p2 = pregunta("Pregunta del supuesto sobre la queja");
		// p1 se apoya en un artículo y además queda obsoleta: sigue en su examen oficial, con aviso
		long norma = id(crear("/api/v1/admin/normas", "{\"titulo\":\"Ley de bibliotecas " + sufijo + "\"}"));
		String leida = mvc.perform(get("/api/v1/preguntas/{id}", p1).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
				.andReturn().getResponse().getContentAsString();
		enviar(put("/api/v1/preguntas/{id}", p1), """
				{"enunciado":"¿Qué editorial tiene más ejemplares? %s","temaIds":[%d],"explicacion":"Porque lo dice la norma",
				 "fundamentos":[{"normaId":%d,"articulo":"art. 7"}],"version":%d,
				 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true},{"texto":"Tercera"}]}"""
				.formatted(sufijo, tema, norma, ((Number) JsonPath.read(leida, "$.version")).longValue())).andExpect(status().isOk());
		enviar(post("/api/v1/preguntas/{id}/obsoleta", p1), "{\"obsoleta\":true,\"motivo\":\"Derogado el art. 7.\"}")
				.andExpect(status().isOk());
		String e = crear("/api/v1/admin/examenes-oficiales", """
				{"convocatoriaId":%d,"titulo":"Ejercicio único","fecha":"2026-05-23","duracionMinutos":90,
				 "puntosAcierto":1,"puntosFallo":0.3333,"puntosBlanco":0,"supuestosAResolver":1,
				 "secciones":[{"titulo":"Tabla Préstamos","enunciado":"Responda según la tabla:\\n\\n| Título | Editorial |\\n|---|---|\\n| Aranmanoth | Destino |"},
				              {"titulo":"Supuesto I","enunciado":"Doña Clara presenta una queja.","obligatorio":false}]}"""
				.formatted(convocatoria));
		long examen = ((Number) JsonPath.read(e, "$.resumen.id")).longValue();
		enviar(put("/api/v1/admin/examenes-oficiales/{id}/preguntas", examen),
				"{\"preguntas\":[{\"preguntaId\":%d,\"seccion\":1},{\"preguntaId\":%d,\"seccion\":2}]}".formatted(p1, p2))
				.andExpect(status().isOk());

		// Sin publicar no se descarga
		mvc.perform(get("/api/v1/examenes/oficiales/{id}/pdf", examen)).andExpect(status().isNotFound());
		String leido = mvc.perform(get("/api/v1/admin/examenes-oficiales/{id}", examen)
				.header(HttpHeaders.AUTHORIZATION, admin.bearer())).andReturn().getResponse().getContentAsString();
		enviar(put("/api/v1/admin/examenes-oficiales/{id}", examen), """
				{"titulo":"Ejercicio único","fecha":"2026-05-23","duracionMinutos":90,"puntosAcierto":1,"puntosFallo":0.3333,
				 "puntosBlanco":0,"supuestosAResolver":1,"publicado":true,"version":%d,
				 "secciones":[{"titulo":"Tabla Préstamos","enunciado":"Responda según la tabla:\\n\\n| Título | Editorial |\\n|---|---|\\n| Aranmanoth | Destino |"},
				              {"titulo":"Supuesto I","enunciado":"Doña Clara presenta una queja.","obligatorio":false}]}"""
				.formatted(((Number) JsonPath.read(leido, "$.version")).longValue())).andExpect(status().isOk());

		Map<String, String> pdfs = descargar(mvc.perform(get("/api/v1/examenes/oficiales/{id}/pdf", examen))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/zip"))
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
						"attachment; filename=\"examen-oficial-" + examen + ".zip\"")));
		assertThat(pdfs).containsOnlyKeys("1-examen.pdf", "2-hoja-de-respuestas.pdf", "3-soluciones.pdf");

		String examenPdf = pdfs.get("1-examen.pdf");
		assertThat(examenPdf).contains("Ejercicio único", "Fecha: 23/05/2026", "Duración: 90 minutos",
				"1 de los 1 supuestos optativos", "error -0,3333", "Tabla Préstamos", "Aranmanoth", "Destino",
				"Supuesto I (optativo)", "Doña Clara presenta una queja.", "1. ¿Qué editorial tiene más ejemplares?",
				"2. Pregunta del supuesto", "Normativa no vigente");
		// Orden del cuestionario: la correcta (Segunda) es la b) en el examen y en las soluciones
		assertThat(letraDe(examenPdf, "Segunda")).isEqualTo("b");
		assertThat(pdfs.get("2-hoja-de-respuestas.pdf")).contains("Hoja de respuestas", "Nombre y apellidos");
		assertThat(pdfs.get("3-soluciones.pdf")).contains("Soluciones", "Respuestas y fundamento legal",
				"1 (b). Segunda Porque lo dice la norma", "Fundamento legal: Ley de bibliotecas " + sufijo + ", art. 7",
				"Derogado el art. 7.", "2 (b). Segunda");
	}

	@Test
	void plantilla_con_opciones_barajadas_coherentes() throws Exception {
		long p1 = pregunta("Primera pregunta de la plantilla en PDF");
		String r = crear("/api/v1/plantillas", """
				{"titulo":"Repaso %s","visibilidad":"PUBLICA","preguntaIds":[%d],"duracionMinutos":15}"""
				.formatted(sufijo, p1));
		long plantilla = ((Number) JsonPath.read(r, "$.resumen.id")).longValue();
		for (int i = 0; i < 4; i++) {
			Map<String, String> pdfs = descargar(mvc.perform(get("/api/v1/plantillas/{id}/pdf", plantilla))
					.andExpect(status().isOk()));
			String letra = letraDe(pdfs.get("1-examen.pdf"), "Segunda");
			assertThat(pdfs.get("3-soluciones.pdf")).contains("1 (" + letra + "). Segunda Porque lo dice la norma");
			assertThat(pdfs.get("1-examen.pdf")).contains("Repaso " + sufijo, "Duración: 15 minutos", "1 preguntas");
		}
		// Privada: sin sesión, 404
		String privada = crear("/api/v1/plantillas", "{\"titulo\":\"Privada\",\"preguntaIds\":[" + p1 + "]}");
		mvc.perform(get("/api/v1/plantillas/{id}/pdf", ((Number) JsonPath.read(privada, "$.resumen.id")).longValue()))
				.andExpect(status().isNotFound());
	}

	@Test
	void la_explicacion_comun_se_da_una_vez() throws Exception {
		List<GeneradorPdfExamen.PreguntaCuaderno> preguntas = new java.util.ArrayList<>();
		for (int i = 1; i <= 5; i++) {
			preguntas.add(new GeneradorPdfExamen.PreguntaCuaderno(i, "TEST", "Pregunta " + i, List.of("Sí", "No"), 0,
					i == 5 ? "Explicación propia" : "Según la plantilla oficial", List.of(), null));
		}
		byte[] pdf = GeneradorPdfExamen.soluciones(new GeneradorPdfExamen.Cuaderno("Examen", List.of(), List.of(),
				List.of(new GeneradorPdfExamen.SeccionCuaderno(null, null, preguntas))));
		String texto = new PdfTextExtractor(new PdfReader(pdf)).getTextFromPage(1).replaceAll("[ \t]+", " ");
		assertThat(texto).contains("Salvo que se indique otra cosa: Según la plantilla oficial", "5 (a). Sí Explicación propia",
				"1 (a). Sí");
		assertThat(texto.split("Según la plantilla oficial", -1)).hasSize(2);
	}

	@Test
	void sustituye_lo_que_no_se_puede_pintar() {
		assertThat(GeneradorPdfExamen.texto("**a** ≤ b − c ñ €")).isEqualTo("a ? b - c ñ €");
	}

	/** Letra con la que aparece una opción en el examen. */
	private static String letraDe(String examen, String opcion) {
		Matcher m = Pattern.compile("([a-f])\\)\\s+" + opcion).matcher(examen);
		assertThat(m.find()).isTrue();
		return m.group(1);
	}

	private static Map<String, String> descargar(ResultActions r) throws Exception {
		byte[] zip = r.andReturn().getResponse().getContentAsByteArray();
		Map<String, String> textos = new LinkedHashMap<>();
		try (ZipInputStream entrada = new ZipInputStream(new ByteArrayInputStream(zip))) {
			ZipEntry e;
			while ((e = entrada.getNextEntry()) != null) {
				PdfReader lector = new PdfReader(entrada.readAllBytes());
				StringBuilder texto = new StringBuilder();
				PdfTextExtractor extractor = new PdfTextExtractor(lector);
				for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
					texto.append(extractor.getTextFromPage(pagina)).append('\n');
				}
				textos.put(e.getName(), texto.toString().replaceAll("[ \\t]+", " "));
			}
		}
		return textos;
	}

	private long pregunta(String enunciado) throws Exception {
		return id(crear("/api/v1/preguntas", """
				{"enunciado":"%s %s","temaIds":[%d],"publicar":true,"explicacion":"Porque lo dice la norma",
				 "opciones":[{"texto":"Primera"},{"texto":"Segunda","correcta":true},{"texto":"Tercera"}]}"""
				.formatted(enunciado, sufijo, tema)));
	}

	private ResultActions enviar(MockHttpServletRequestBuilder peticion, String json) throws Exception {
		return mvc.perform(peticion.header(HttpHeaders.AUTHORIZATION, admin.bearer())
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private String crear(String ruta, String json) throws Exception {
		return enviar(post(ruta), json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
	}

	private static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}
}
