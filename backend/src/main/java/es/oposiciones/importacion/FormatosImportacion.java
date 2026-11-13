package es.oposiciones.importacion;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.dhatim.fastexcel.reader.Cell;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.importacion.ImportacionLote.FormatoImportacion;

/**
 * Traduce Excel, Aiken y GIFT (plan §7.5) al CSV canónico de la plantilla, que después
 * sigue el mismo camino que un CSV subido: vista previa con errores por fila, confirmación
 * en segundo plano e informe de errores. Lo que el formato no permite traducir (un tipo de
 * pregunta GIFT no admitido, una pregunta Aiken sin ANSWER) se marca en la columna interna
 * {@code error_formato} y sale como error de esa fila.
 */
final class FormatosImportacion {

	/** Columna interna con el motivo por el que una pregunta no se pudo traducir. */
	static final String ERROR_FORMATO = "error_formato";
	private static final int MAX_OPCIONES = 6;
	private static final String LETRAS = "ABCDEF";

	private FormatosImportacion() {
	}

	/**
	 * Temas y categorías que se aplican a las filas que no los traen (Aiken y GIFT no los tienen).
	 *
	 * @param temas      ids separados por {@code |} (o vacío)
	 * @param categorias ids separados por {@code |} (o vacío)
	 */
	record Comunes(String temas, String categorias) {

		static final Comunes NINGUNO = new Comunes("", "");
	}

	/**
	 * @param nombre  nombre del fichero
	 * @param pedido  formato indicado por el usuario (o {@code null})
	 * @return formato: el pedido o, si falta, el de la extensión
	 */
	static FormatoImportacion detectar(String nombre, String pedido) {
		if (pedido != null && !pedido.isBlank()) {
			try {
				return FormatoImportacion.valueOf(pedido.strip().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				throw ErrorNegocio.reglaIncumplida("formato-desconocido", "Los formatos son CSV, EXCEL, AIKEN y GIFT.");
			}
		}
		String n = nombre == null ? "" : nombre.toLowerCase(Locale.ROOT);
		if (n.endsWith(".xlsx")) {
			return FormatoImportacion.EXCEL;
		}
		if (n.endsWith(".gift")) {
			return FormatoImportacion.GIFT;
		}
		if (n.endsWith(".aiken")) {
			return FormatoImportacion.AIKEN;
		}
		if (n.endsWith(".xls")) {
			throw ErrorNegocio.reglaIncumplida("formato-desconocido", "Guarda el Excel como .xlsx (el formato .xls antiguo no se admite).");
		}
		return FormatoImportacion.CSV;
	}

	/**
	 * @param formato   EXCEL, AIKEN o GIFT
	 * @param contenido bytes del fichero
	 * @param comunes   temas y categorías para las filas que no los traen
	 * @return CSV canónico (separado por {@code ;})
	 */
	static String aCsv(FormatoImportacion formato, byte[] contenido, Comunes comunes) {
		List<Map<String, String>> filas = new ArrayList<>();
		List<String> cabecera = new ArrayList<>();
		switch (formato) {
			case EXCEL -> {
				List<List<String>> hoja = leerExcel(contenido);
				if (hoja.isEmpty()) {
					throw ErrorNegocio.reglaIncumplida("fichero-vacio", "La primera hoja del Excel está vacía.");
				}
				cabecera = new ArrayList<>(hoja.getFirst().stream().map(c -> c.strip().toLowerCase(Locale.ROOT)).toList());
				// Celdas vacías al final de la cabecera (formato aplicado a toda la fila)
				while (!cabecera.isEmpty() && cabecera.getLast().isEmpty()) {
					cabecera.removeLast();
				}
				filas = new ArrayList<>();
				for (List<String> fila : hoja.subList(1, hoja.size())) {
					Map<String, String> valores = new HashMap<>();
					for (int i = 0; i < cabecera.size(); i++) {
						valores.put(cabecera.get(i), i < fila.size() ? fila.get(i) : "");
					}
					filas.add(valores);
				}
			}
			case AIKEN -> {
				cabecera = new ArrayList<>(LectorCsv.COLUMNAS);
				filas = aiken(LectorCsv.decodificar(contenido));
			}
			case GIFT -> {
				cabecera = new ArrayList<>(LectorCsv.COLUMNAS);
				filas = gift(LectorCsv.decodificar(contenido));
			}
			case CSV -> {
				// Solo para añadir temas o categorías comunes
				LectorCsv.Fichero csv = LectorCsv.leer(LectorCsv.decodificar(contenido));
				cabecera = new ArrayList<>(csv.cabecera().stream().map(c -> c.strip().toLowerCase(Locale.ROOT)).toList());
				filas = new ArrayList<>();
				for (LectorCsv.Fila f : csv.filas()) {
					Map<String, String> valores = new HashMap<>(f.valores());
					if (!f.consistente()) {
						valores.put(ERROR_FORMATO, "La fila no tiene el mismo número de columnas que la cabecera. "
								+ "Revisa que los textos con «;» o saltos de línea vayan entre comillas dobles.");
					}
					filas.add(valores);
				}
			}
		}
		for (String c : List.of("temas", "categorias", ERROR_FORMATO)) {
			if (!cabecera.contains(c)) {
				cabecera.add(c);
			}
		}
		for (Map<String, String> f : filas) {
			if (f.getOrDefault("temas", "").isBlank()) {
				f.put("temas", comunes.temas());
			}
			if (f.getOrDefault("categorias", "").isBlank()) {
				f.put("categorias", comunes.categorias());
			}
		}
		return csv(cabecera, filas);
	}

	// --- Excel ---

	/** Columnas leídas por fila: las canónicas y holgura para columnas extra, que se ignoran después. */
	static final int MAXIMO_COLUMNAS_EXCEL = 100;

	/**
	 * Lee la primera hoja fila a fila y se detiene en cuanto pasa de {@link LectorCsv#MAXIMO_FILAS} filas
	 * con datos (más la cabecera), para que un .xlsx muy comprimido no agote la memoria.
	 */
	private static List<List<String>> leerExcel(byte[] contenido) {
		List<List<String>> resultado = new ArrayList<>();
		try (ReadableWorkbook libro = new ReadableWorkbook(new ByteArrayInputStream(contenido));
				Stream<Row> filas = libro.getFirstSheet().openStream()) {
			Iterator<Row> it = filas.iterator();
			while (it.hasNext()) {
				Row fila = it.next();
				int columnas = Math.min(fila.getCellCount(), MAXIMO_COLUMNAS_EXCEL);
				List<String> valores = new ArrayList<>(columnas);
				for (int i = 0; i < columnas; i++) {
					valores.add(texto(fila.getCell(i)));
				}
				if (valores.stream().anyMatch(v -> !v.isBlank())) {
					if (resultado.size() > LectorCsv.MAXIMO_FILAS) {
						throw LectorCsv.demasiadasFilas();
					}
					resultado.add(valores);
				}
			}
		} catch (ErrorNegocio e) {
			throw e;
		} catch (IOException | RuntimeException e) {
			throw ErrorNegocio.reglaIncumplida("excel-ilegible", "No se puede leer el Excel. Guárdalo como .xlsx y vuelve a subirlo.");
		}
		return resultado;
	}

	private static String texto(Cell c) {
		if (c == null) {
			return "";
		}
		return switch (c.getType()) {
			// 1 se lee como 1, no como 1.0
			case NUMBER -> c.asNumber().stripTrailingZeros().toPlainString();
			case BOOLEAN -> String.valueOf(c.asBoolean());
			case EMPTY, ERROR -> "";
			default -> c.getText() == null ? "" : c.getText();
		};
	}

	// --- Aiken ---

	private static final Pattern OPCION_AIKEN = Pattern.compile("^([A-Za-z])[.)]\\s+(.*)$");
	private static final Pattern RESPUESTA_AIKEN = Pattern.compile("^ANSWER:\\s*([A-Za-z])\\s*$", Pattern.CASE_INSENSITIVE);

	/**
	 * Aiken (Moodle): enunciado, opciones «A. texto» o «A) texto» y «ANSWER: B». Solo test.
	 */
	static List<Map<String, String>> aiken(String texto) {
		List<Map<String, String>> filas = new ArrayList<>();
		StringBuilder enunciado = new StringBuilder();
		List<String> opciones = new ArrayList<>();
		for (String linea : texto.split("\\R")) {
			String l = linea.strip();
			if (l.isEmpty() && opciones.isEmpty()) {
				continue;
			}
			Matcher respuesta = RESPUESTA_AIKEN.matcher(l);
			Matcher opcion = OPCION_AIKEN.matcher(l);
			if (respuesta.matches()) {
				int correcta = Character.toUpperCase(respuesta.group(1).charAt(0)) - 'A' + 1;
				Map<String, String> f = fila(enunciado.toString().strip(), opciones, correcta, null);
				if (opciones.size() < 2) {
					f.put(ERROR_FORMATO, "La pregunta Aiken necesita al menos dos opciones antes de ANSWER.");
				} else if (correcta > opciones.size()) {
					f.put(ERROR_FORMATO, "ANSWER: " + respuesta.group(1) + " no corresponde a ninguna opción.");
				}
				filas.add(f);
				enunciado.setLength(0);
				opciones.clear();
			} else if (opcion.matches() && !enunciado.isEmpty()
					&& Character.toUpperCase(opcion.group(1).charAt(0)) == 'A' + opciones.size()) {
				opciones.add(opcion.group(2).strip());
			} else if (opciones.isEmpty()) {
				enunciado.append(enunciado.isEmpty() ? "" : "\n").append(l);
			} else if (!l.isEmpty()) {
				// Continuación de la última opción
				opciones.set(opciones.size() - 1, opciones.getLast() + " " + l);
			}
		}
		if (!enunciado.isEmpty() || !opciones.isEmpty()) {
			Map<String, String> f = fila(enunciado.toString().strip(), opciones, 0, null);
			f.put(ERROR_FORMATO, "La última pregunta no tiene la línea «ANSWER: letra».");
			filas.add(f);
		}
		return filas;
	}

	// --- GIFT ---

	/**
	 * GIFT (Moodle): «::título:: enunciado {=correcta ~incorrecta ~incorrecta ####explicación}».
	 * Se admiten opción múltiple con una correcta, verdadero/falso ({T}/{F}) y ensayo ({}),
	 * que se importa como desarrollo. El resto de tipos se marca como no admitido.
	 */
	static List<Map<String, String>> gift(String texto) {
		List<Map<String, String>> filas = new ArrayList<>();
		for (String bloque : bloquesGift(texto)) {
			filas.add(preguntaGift(bloque));
		}
		return filas;
	}

	/** Separa las preguntas: termina una al cerrar su «}» y llegar a una línea en blanco. */
	private static List<String> bloquesGift(String texto) {
		List<String> bloques = new ArrayList<>();
		StringBuilder actual = new StringBuilder();
		boolean dentro = false;
		boolean cerrada = false;
		for (String linea : texto.split("\\R")) {
			String l = linea.strip();
			if (!dentro && (l.startsWith("//") || l.startsWith("$CATEGORY:"))) {
				continue;
			}
			if (l.isEmpty() && !dentro) {
				if (cerrada || !actual.toString().isBlank()) {
					if (!actual.toString().isBlank()) {
						bloques.add(actual.toString());
					}
					actual.setLength(0);
					cerrada = false;
				}
				continue;
			}
			actual.append(linea).append('\n');
			for (int i = 0; i < linea.length(); i++) {
				char c = linea.charAt(i);
				if (c == '\\') {
					i++;
				} else if (c == '{') {
					dentro = true;
				} else if (c == '}') {
					dentro = false;
					cerrada = true;
				}
			}
		}
		if (!actual.toString().isBlank()) {
			bloques.add(actual.toString());
		}
		return bloques;
	}

	private static Map<String, String> preguntaGift(String bloque) {
		String b = bloque.strip();
		// Título opcional
		if (b.startsWith("::")) {
			int fin = b.indexOf("::", 2);
			if (fin > 0) {
				b = b.substring(fin + 2).strip();
			}
		}
		int abre = sinEscapar(b, '{', 0);
		int cierra = abre < 0 ? -1 : sinEscapar(b, '}', abre);
		if (abre < 0 || cierra < 0) {
			return conError(desescapar(b), "No se encuentran las respuestas entre llaves { }.");
		}
		String antes = b.substring(0, abre).strip();
		String despues = b.substring(cierra + 1).strip();
		String enunciado = desescapar(quitarMarcaFormato(despues.isEmpty() ? antes : antes + " _____ " + despues));
		String respuestas = b.substring(abre + 1, cierra).strip();

		// Explicación general («####»)
		String explicacion = null;
		int general = respuestas.indexOf("####");
		if (general >= 0) {
			explicacion = desescapar(respuestas.substring(general + 4).strip());
			respuestas = respuestas.substring(0, general).strip();
		}
		if (respuestas.isEmpty()) {
			Map<String, String> f = fila(enunciado, List.of(), 0, explicacion);
			f.put("tipo", "DESARROLLO");
			return f;
		}
		String vf = respuestas.toUpperCase(Locale.ROOT).replaceAll("#.*$", "").strip();
		if (List.of("T", "TRUE", "F", "FALSE").contains(vf)) {
			return fila(enunciado, List.of("Verdadero", "Falso"), vf.startsWith("T") ? 1 : 2, explicacion);
		}
		if (respuestas.startsWith("#")) {
			return conError(enunciado, "Las preguntas numéricas de GIFT no se admiten: solo opción múltiple, verdadero/falso y ensayo.");
		}
		List<String> opciones = new ArrayList<>();
		int correcta = 0;
		int correctas = 0;
		for (String parte : partesGift(respuestas)) {
			char marca = parte.charAt(0);
			String valor = parte.substring(1).strip();
			// Peso «%50%»: solo cuenta como correcta la del 100 %
			Matcher peso = Pattern.compile("^%(-?\\d+(?:\\.\\d+)?)%").matcher(valor);
			boolean conPeso = peso.find();
			if (conPeso) {
				valor = valor.substring(peso.end()).strip();
			}
			int feedback = sinEscapar(valor, '#', 0);
			if (feedback >= 0) {
				valor = valor.substring(0, feedback).strip();
			}
			if (valor.contains("->")) {
				return conError(enunciado, "Las preguntas de emparejamiento de GIFT no se admiten.");
			}
			opciones.add(desescapar(valor));
			boolean esCorrecta = marca == '=' || (conPeso && Double.parseDouble(peso.group(1)) >= 100);
			if (esCorrecta) {
				correctas++;
				correcta = opciones.size();
			}
		}
		if (sinEscapar(respuestas, '~', 0) < 0) {
			return conError(enunciado, "Las preguntas de respuesta corta de GIFT no se admiten: hace falta al menos una opción incorrecta (~).");
		}
		if (correctas != 1) {
			return conError(enunciado, "La pregunta debe tener exactamente una opción correcta (=) y tiene " + correctas + ".");
		}
		Map<String, String> f = fila(enunciado, opciones, correcta, explicacion);
		if (opciones.size() > MAX_OPCIONES) {
			f.put(ERROR_FORMATO, "Como mucho " + MAX_OPCIONES + " opciones.");
		}
		return f;
	}

	/** Divide «=a ~b ~c» en sus respuestas respetando los escapes. */
	private static List<String> partesGift(String respuestas) {
		List<String> partes = new ArrayList<>();
		StringBuilder actual = new StringBuilder();
		for (int i = 0; i < respuestas.length(); i++) {
			char c = respuestas.charAt(i);
			if (c == '\\' && i + 1 < respuestas.length()) {
				actual.append(c).append(respuestas.charAt(++i));
			} else if ((c == '=' || c == '~') && (actual.isEmpty() || Character.isWhitespace(actual.charAt(actual.length() - 1))
					|| actual.toString().isBlank())) {
				if (!actual.toString().isBlank()) {
					partes.add(actual.toString().strip());
				}
				actual.setLength(0);
				actual.append(c);
			} else {
				actual.append(c);
			}
		}
		if (!actual.toString().isBlank()) {
			partes.add(actual.toString().strip());
		}
		return partes.stream().filter(p -> p.length() > 1 && (p.charAt(0) == '=' || p.charAt(0) == '~')).toList();
	}

	private static int sinEscapar(String s, char buscado, int desde) {
		for (int i = desde; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '\\') {
				i++;
			} else if (c == buscado) {
				return i;
			}
		}
		return -1;
	}

	private static String quitarMarcaFormato(String s) {
		return s.replaceFirst("^\\[(html|moodle|plain|markdown)]\\s*", "");
	}

	/** Quita los escapes de GIFT ({@code \~}, {@code \=}, {@code \n}...) en una sola pasada. */
	private static String desescapar(String s) {
		StringBuilder r = new StringBuilder(s.length());
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '\\' && i + 1 < s.length()) {
				char siguiente = s.charAt(++i);
				r.append(siguiente == 'n' ? '\n' : siguiente);
			} else {
				r.append(c);
			}
		}
		return r.toString().strip();
	}

	// --- Comunes ---

	private static Map<String, String> fila(String enunciado, List<String> opciones, int correcta, String explicacion) {
		Map<String, String> f = new HashMap<>();
		f.put("tipo", "TEST");
		f.put("enunciado", enunciado);
		for (int i = 0; i < Math.min(opciones.size(), MAX_OPCIONES); i++) {
			f.put("opcion_" + (i + 1), opciones.get(i));
		}
		f.put("correcta", correcta > 0 ? String.valueOf(correcta) : "");
		f.put("explicacion", explicacion == null ? "" : explicacion);
		return f;
	}

	private static Map<String, String> conError(String enunciado, String motivo) {
		Map<String, String> f = fila(enunciado, List.of(), 0, null);
		f.put(ERROR_FORMATO, motivo);
		return f;
	}

	/** Letra de una opción (A, B...) a partir de su número (1, 2...). */
	static char letra(int numero) {
		return LETRAS.charAt(numero - 1);
	}

	private static String csv(List<String> cabecera, List<Map<String, String>> filas) {
		StringWriter salida = new StringWriter();
		CSVFormat formato = CSVFormat.DEFAULT.builder().setDelimiter(';').setRecordSeparator("\r\n").get();
		try (CSVPrinter impresora = new CSVPrinter(salida, formato)) {
			impresora.printRecord(cabecera);
			for (Map<String, String> f : filas) {
				impresora.printRecord(cabecera.stream().map(c -> f.getOrDefault(c, "")).toList());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return salida.toString();
	}
}
