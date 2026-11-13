package es.oposiciones.importacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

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
}
