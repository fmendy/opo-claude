package es.oposiciones.importacion;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import es.oposiciones.comun.error.ErrorNegocio;

/**
 * Lee el CSV de importación (plan §7.7): UTF-8 (con o sin BOM), cabecera en la primera
 * fila, separador {@code ;} por defecto con detección automática de {@code ,}, comillas
 * dobles para textos con separador o saltos de línea, máximo {@value #MAXIMO_FILAS} filas.
 * Los problemas de todo el fichero se lanzan como {@link ErrorNegocio}; los de cada fila
 * los decide {@link ConversorFila}.
 */
final class LectorCsv {

	/** Filas de datos admitidas. */
	static final int MAXIMO_FILAS = 5000;

	/** Columnas admitidas, en el orden de la plantilla. */
	static final List<String> COLUMNAS = List.of("tipo", "enunciado", "opcion_1", "opcion_2", "opcion_3", "opcion_4",
			"opcion_5", "opcion_6", "correcta", "explicacion", "categorias", "temas", "origen", "detalle_origen",
			"norma", "articulo");

	/**
	 * Una fila de datos.
	 *
	 * @param numero      fila del fichero (la cabecera es la 1)
	 * @param valores     valor de cada columna (vacío si falta)
	 * @param originales  valores tal cual, en el orden de la cabecera (para el informe)
	 * @param consistente si tiene tantas columnas como la cabecera
	 */
	record Fila(int numero, Map<String, String> valores, List<String> originales, boolean consistente) {

		String valor(String columna) {
			return valores.getOrDefault(columna, "");
		}
	}

	/**
	 * @param separador separador detectado
	 * @param cabecera  cabecera tal cual
	 * @param filas     filas de datos
	 */
	record Fichero(char separador, List<String> cabecera, List<Fila> filas) {
	}

	private LectorCsv() {
	}

	/**
	 * @param bytes contenido subido
	 * @return texto decodificado sin BOM
	 */
	static String decodificar(byte[] bytes) {
		try {
			String texto = StandardCharsets.UTF_8.newDecoder()
					.onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT)
					.decode(ByteBuffer.wrap(bytes)).toString();
			return texto.startsWith("﻿") ? texto.substring(1) : texto;
		} catch (CharacterCodingException e) {
			throw ErrorNegocio.reglaIncumplida("fichero-no-utf8",
					"El fichero no está en UTF-8. En Excel, guárdalo como «CSV UTF-8 (delimitado por comas)».");
		}
	}

	/**
	 * @param texto contenido ya decodificado
	 * @return fichero leído
	 */
	static Fichero leer(String texto) {
		if (texto.isBlank()) {
			throw ErrorNegocio.reglaIncumplida("fichero-vacio", "El fichero está vacío.");
		}
		char separador = detectarSeparador(texto);
		CSVFormat formato = CSVFormat.DEFAULT.builder()
				.setDelimiter(separador)
				.setHeader()
				.setSkipHeaderRecord(true)
				.setIgnoreEmptyLines(true)
				.setIgnoreSurroundingSpaces(true)
				.setAllowMissingColumnNames(false)
				.get();
		try (CSVParser parser = CSVParser.builder().setReader(new StringReader(texto)).setFormat(formato).get()) {
			List<String> cabecera = parser.getHeaderNames();
			comprobarCabecera(cabecera);
			List<Fila> filas = new ArrayList<>();
			for (CSVRecord r : parser) {
				if (filas.size() == MAXIMO_FILAS) {
					throw demasiadasFilas();
				}
				Map<String, String> valores = new LinkedHashMap<>();
				List<String> originales = new ArrayList<>();
				for (int i = 0; i < r.size(); i++) {
					originales.add(r.get(i));
					if (i < cabecera.size()) {
						valores.put(cabecera.get(i).strip().toLowerCase(Locale.ROOT), r.get(i).strip());
					}
				}
				filas.add(new Fila((int) r.getRecordNumber() + 1, valores, originales, r.isConsistent()));
			}
			return new Fichero(separador, cabecera, filas);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} catch (IllegalArgumentException | IllegalStateException | UncheckedIOException e) {
			throw ErrorNegocio.reglaIncumplida("csv-mal-formado", "No se ha podido leer el CSV: " + e.getMessage());
		}
	}

	/** El separador más frecuente en la cabecera: {@code ;} (Excel en español) o {@code ,}. */
	private static char detectarSeparador(String texto) {
		int fin = texto.indexOf('\n');
		String cabecera = fin < 0 ? texto : texto.substring(0, fin);
		long puntoYComa = cabecera.chars().filter(c -> c == ';').count();
		long comas = cabecera.chars().filter(c -> c == ',').count();
		return comas > puntoYComa ? ',' : ';';
	}

	private static void comprobarCabecera(List<String> cabecera) {
		Set<String> desconocidas = new TreeSet<>();
		Set<String> vistas = new TreeSet<>();
		for (String c : cabecera) {
			String nombre = c.strip().toLowerCase(Locale.ROOT);
			if (!COLUMNAS.contains(nombre) && !nombre.equals(FormatosImportacion.ERROR_FORMATO)) {
				desconocidas.add(c);
			}
			vistas.add(nombre);
		}
		if (!desconocidas.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("columnas-desconocidas", "Columnas desconocidas: "
					+ String.join(", ", desconocidas) + ". Las admitidas son: " + String.join(", ", COLUMNAS) + ".");
		}
		if (!vistas.contains("enunciado")) {
			throw ErrorNegocio.reglaIncumplida("falta-enunciado", "Falta la columna obligatoria «enunciado».");
		}
	}

	static ErrorNegocio demasiadasFilas() {
		return ErrorNegocio.reglaIncumplida("demasiadas-filas",
				"El fichero tiene más de " + MAXIMO_FILAS + " filas. Divídelo en varios.");
	}
}
