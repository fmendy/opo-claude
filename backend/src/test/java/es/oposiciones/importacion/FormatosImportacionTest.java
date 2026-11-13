package es.oposiciones.importacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.junit.jupiter.api.Test;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.importacion.ImportacionLote.FormatoImportacion;

/**
 * Traducción de Aiken y GIFT al CSV canónico (sin base de datos).
 */
class FormatosImportacionTest {

	@Test
	void detecta_el_formato_por_la_extension_o_el_indicado() {
		assertThat(FormatosImportacion.detectar("preguntas.xlsx", null)).isEqualTo(FormatoImportacion.EXCEL);
		assertThat(FormatosImportacion.detectar("moodle.GIFT", null)).isEqualTo(FormatoImportacion.GIFT);
		assertThat(FormatosImportacion.detectar("preguntas.txt", "aiken")).isEqualTo(FormatoImportacion.AIKEN);
		assertThat(FormatosImportacion.detectar("preguntas.csv", "")).isEqualTo(FormatoImportacion.CSV);
		assertThatThrownBy(() -> FormatosImportacion.detectar("viejo.xls", null)).isInstanceOf(ErrorNegocio.class);
		assertThatThrownBy(() -> FormatosImportacion.detectar("a.csv", "PDF")).isInstanceOf(ErrorNegocio.class);
	}

	@Test
	void aiken() {
		List<Map<String, String>> filas = FormatosImportacion.aiken("""
				¿Cuál es la capital de España?
				A. Madrid
				B) Toledo
				C. Sevilla
				ANSWER: A

				Pregunta en dos líneas:
				continúa aquí
				A. Una opción
				   que sigue
				B. Otra
				answer: b

				Sin respuesta
				A. Uno
				B. Dos
				""");
		assertThat(filas).hasSize(3);
		assertThat(filas.get(0)).containsEntry("enunciado", "¿Cuál es la capital de España?")
				.containsEntry("opcion_2", "Toledo").containsEntry("opcion_3", "Sevilla").containsEntry("correcta", "1")
				.doesNotContainKey(FormatosImportacion.ERROR_FORMATO);
		assertThat(filas.get(1)).containsEntry("enunciado", "Pregunta en dos líneas:\ncontinúa aquí")
				.containsEntry("opcion_1", "Una opción que sigue").containsEntry("correcta", "2");
		assertThat(filas.get(2).get(FormatosImportacion.ERROR_FORMATO)).contains("ANSWER");
	}

	@Test
	void aiken_con_respuesta_que_no_existe() {
		List<Map<String, String>> filas = FormatosImportacion.aiken("Pregunta\nA. Uno\nB. Dos\nANSWER: D\n");
		assertThat(filas.getFirst().get(FormatosImportacion.ERROR_FORMATO)).contains("ANSWER: D");
	}

	@Test
	void gift() {
		List<Map<String, String>> filas = FormatosImportacion.gift("""
				// Comentario
				$CATEGORY: $course$/Constitución

				::Capital:: ¿Cuál es la capital de España? {
				  =Madrid #Bien
				  ~Toledo
				  ~Sevilla
				  ####Art. 5 de la Constitución.
				}

				[markdown]El artículo 1\\:3 dice que la forma política es la Monarquía {=parlamentaria ~absoluta ~federal}

				El Rey es el Jefe del Estado. {T}

				Desarrolla el Título Preliminar. {####Guion: principios.}

				2 + 2 = {#4}

				Empareja {=a -> 1 =b -> 2 ~c -> 3}

				Dos correctas {=uno =dos ~tres}

				Respuesta corta {=Madrid =madrid}

				Escapes \\{llaves\\} {=con \\= igual ~con \\~ virgulilla}
				""");
		assertThat(filas).hasSize(9);
		assertThat(filas.get(0)).containsEntry("enunciado", "¿Cuál es la capital de España?")
				.containsEntry("opcion_1", "Madrid").containsEntry("opcion_3", "Sevilla").containsEntry("correcta", "1")
				.containsEntry("explicacion", "Art. 5 de la Constitución.");
		assertThat(filas.get(1)).containsEntry("enunciado", "El artículo 1:3 dice que la forma política es la Monarquía")
				.containsEntry("opcion_1", "parlamentaria").containsEntry("correcta", "1");
		assertThat(filas.get(2)).containsEntry("opcion_1", "Verdadero").containsEntry("opcion_2", "Falso")
				.containsEntry("correcta", "1");
		assertThat(filas.get(3)).containsEntry("tipo", "DESARROLLO").containsEntry("explicacion", "Guion: principios.");
		assertThat(filas.get(4).get(FormatosImportacion.ERROR_FORMATO)).contains("numéricas");
		assertThat(filas.get(5).get(FormatosImportacion.ERROR_FORMATO)).contains("emparejamiento");
		assertThat(filas.get(6).get(FormatosImportacion.ERROR_FORMATO)).contains("exactamente una");
		assertThat(filas.get(7).get(FormatosImportacion.ERROR_FORMATO)).contains("respuesta corta");
		assertThat(filas.get(8)).containsEntry("enunciado", "Escapes {llaves}").containsEntry("opcion_1", "con = igual")
				.containsEntry("opcion_2", "con ~ virgulilla");
	}

	@Test
	void anade_temas_y_categorias_comunes_a_las_filas_que_no_los_traen() {
		String csv = FormatosImportacion.aCsv(FormatoImportacion.AIKEN,
				"Pregunta de prueba\nA. Uno\nB. Dos\nANSWER: B\n".getBytes(StandardCharsets.UTF_8),
				new FormatosImportacion.Comunes("3|7", "5"));
		LectorCsv.Fila fila = LectorCsv.leer(csv).filas().getFirst();
		assertThat(fila.valor("temas")).isEqualTo("3|7");
		assertThat(fila.valor("categorias")).isEqualTo("5");
		assertThat(fila.valor("correcta")).isEqualTo("2");
	}

	@Test
	void excel_con_demasiadas_filas_se_corta_sin_leerlo_entero() throws IOException {
		byte[] excel = excel(LectorCsv.MAXIMO_FILAS + 2, 0);
		assertThatThrownBy(() -> FormatosImportacion.aCsv(FormatoImportacion.EXCEL, excel, FormatosImportacion.Comunes.NINGUNO))
				.isInstanceOf(ErrorNegocio.class).hasFieldOrPropertyWithValue("codigo", "demasiadas-filas");
	}

	@Test
	void excel_ignora_columnas_lejanas() throws IOException {
		// Una celda en la última columna de la hoja no debe crear miles de columnas
		String csv = FormatosImportacion.aCsv(FormatoImportacion.EXCEL, excel(3, 16_000), FormatosImportacion.Comunes.NINGUNO);
		assertThat(csv.lines().count()).isEqualTo(4);
		assertThat(csv.lines().findFirst().orElseThrow().split("[;,]").length).isLessThan(FormatosImportacion.MAXIMO_COLUMNAS_EXCEL);
	}

	/** Excel con cabecera canónica y {@code filas} preguntas; si {@code columnaLejana > 0}, escribe una celda en ella. */
	private static byte[] excel(int filas, int columnaLejana) throws IOException {
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		Workbook libro = new Workbook(salida, "Prueba", "1.0");
		Worksheet hoja = libro.newWorksheet("Hoja1");
		List<String> cabecera = List.of("enunciado", "opcion_1", "opcion_2", "correcta");
		for (int c = 0; c < cabecera.size(); c++) {
			hoja.value(0, c, cabecera.get(c));
		}
		for (int f = 1; f <= filas; f++) {
			hoja.value(f, 0, "Pregunta " + f);
			hoja.value(f, 1, "Sí");
			hoja.value(f, 2, "No");
			hoja.value(f, 3, 1);
			if (columnaLejana > 0) {
				hoja.value(f, columnaLejana, "x");
			}
		}
		libro.finish();
		return salida.toByteArray();
	}
}
