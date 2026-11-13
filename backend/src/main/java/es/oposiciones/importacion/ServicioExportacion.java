package es.oposiciones.importacion;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.importacion.ImportacionLote.FormatoImportacion;

/**
 * Exportación de preguntas (plan §7.5) en los mismos formatos que se importan. El CSV y el
 * Excel llevan las columnas de la plantilla (con los ids de temas, categorías y norma), así
 * que se pueden volver a importar tal cual; Aiken solo admite test y no tiene explicación;
 * GIFT conserva la explicación y exporta el desarrollo como ensayo. Las preguntas que solo
 * tienen sentido dentro de un examen (supuestos, tablas) no se exportan.
 */
@Service
public class ServicioExportacion {

	private static final List<String> COLUMNAS = LectorCsv.COLUMNAS;
	private static final int LOTE_CONSULTA = 1000;

	/**
	 * Fichero exportado.
	 *
	 * @param nombre      nombre sugerido
	 * @param tipo        tipo MIME
	 * @param contenido   bytes
	 * @param preguntas   preguntas incluidas
	 * @param omitidas    preguntas que el formato no admite (desarrollo en Aiken)
	 */
	public record Exportacion(String nombre, String tipo, byte[] contenido, int preguntas, int omitidas) {
	}

	/** Pregunta en el formato de la plantilla. */
	private record Fila(long id, Map<String, String> valores, List<String> opciones, int correcta) {

		boolean test() {
			return "TEST".equals(valores.get("tipo"));
		}
	}

	private final JdbcClient jdbc;

	/**
	 * @param jdbc consultas
	 */
	public ServicioExportacion(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param formato CSV, EXCEL, AIKEN o GIFT
	 * @param todas   todas las preguntas (solo administradores); si no, las propias
	 * @return fichero
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasAnyRole('OPOSITOR','ADMINISTRADOR')")
	public Exportacion exportar(String formato, boolean todas) {
		FormatoImportacion f;
		try {
			f = FormatoImportacion.valueOf(formato == null ? "CSV" : formato.strip().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			throw ErrorNegocio.reglaIncumplida("formato-desconocido", "Los formatos son CSV, EXCEL, AIKEN y GIFT.");
		}
		if (todas && !UsuarioActual.tieneRol("ADMINISTRADOR")) {
			throw new ErrorNegocio(HttpStatus.FORBIDDEN, "solo-administradores",
					"Solo un administrador puede exportar todas las preguntas.");
		}
		List<Fila> filas = filas(todas, UsuarioActual.id());
		return switch (f) {
			case CSV -> new Exportacion("preguntas.csv", "text/csv;charset=UTF-8", csv(filas), filas.size(), 0);
			case EXCEL -> new Exportacion("preguntas.xlsx",
					"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", excel(filas), filas.size(), 0);
			case AIKEN -> {
				List<Fila> test = filas.stream().filter(Fila::test).toList();
				yield new Exportacion("preguntas-aiken.txt", "text/plain;charset=UTF-8", aiken(test), test.size(),
						filas.size() - test.size());
			}
			case GIFT -> new Exportacion("preguntas.gift", "text/plain;charset=UTF-8", gift(filas), filas.size(), 0);
		};
	}

	private List<Fila> filas(boolean todas, long usuario) {
		List<Fila> filas = new ArrayList<>();
		Map<Long, Fila> porVersion = new HashMap<>();
		Map<Long, Fila> porPregunta = new HashMap<>();
		jdbc.sql("""
				SELECT p.id, v.id AS version_id, t.codigo AS tipo, v.enunciado, v.explicacion,
				       o.codigo AS origen, p.detalle_origen
				  FROM pregunta p
				  JOIN pregunta_version v ON v.id = p.version_actual_id
				  JOIN cat_tipo_pregunta t ON t.id = p.tipo_id
				  JOIN cat_origen_pregunta o ON o.id = p.origen_id
				 WHERE p.eliminado = 0 AND p.solo_en_examen = 0 AND (:todas OR p.autor_id = :usuario)
				 ORDER BY p.id""").param("todas", todas).param("usuario", usuario).query((rs, i) -> {
			Map<String, String> v = new HashMap<>();
			v.put("tipo", rs.getString("tipo"));
			v.put("enunciado", rs.getString("enunciado"));
			v.put("explicacion", texto(rs.getString("explicacion")));
			v.put("origen", rs.getString("origen"));
			v.put("detalle_origen", texto(rs.getString("detalle_origen")));
			Fila f = new Fila(rs.getLong("id"), v, new ArrayList<>(), 0);
			porVersion.put(rs.getLong("version_id"), f);
			porPregunta.put(f.id(), f);
			return f;
		}).list().forEach(filas::add);

		List<Long> versiones = new ArrayList<>(porVersion.keySet());
		List<Long> preguntas = new ArrayList<>(porPregunta.keySet());
		Map<Long, Integer> correctas = new HashMap<>();
		for (List<Long> ids : trozos(versiones)) {
			jdbc.sql("""
					SELECT pregunta_version_id, texto, es_correcta FROM opcion_respuesta
					 WHERE pregunta_version_id IN (:ids) ORDER BY pregunta_version_id, orden""").param("ids", ids)
					.query((rs, i) -> {
						Fila f = porVersion.get(rs.getLong("pregunta_version_id"));
						f.opciones().add(rs.getString("texto"));
						if (rs.getBoolean("es_correcta")) {
							correctas.put(f.id(), f.opciones().size());
						}
						return f;
					}).list();
			// Primer fundamento (la plantilla admite uno)
			jdbc.sql("""
					SELECT f.pregunta_version_id, f.norma_id, f.articulo FROM pregunta_fundamento f
					  JOIN norma n ON n.id = f.norma_id AND n.eliminado = 0
					 WHERE f.pregunta_version_id IN (:ids) ORDER BY f.pregunta_version_id, f.id DESC""")
					.param("ids", ids).query((rs, i) -> {
						Map<String, String> v = porVersion.get(rs.getLong("pregunta_version_id")).valores();
						v.put("norma", rs.getString("norma_id"));
						v.put("articulo", texto(rs.getString("articulo")));
						return v;
					}).list();
		}
		for (List<Long> ids : trozos(preguntas)) {
			ids("""
					SELECT pt.pregunta_id, pt.tema_id FROM pregunta_tema pt
					  JOIN tema t ON t.id = pt.tema_id AND t.eliminado = 0
					 WHERE pt.pregunta_id IN (:ids) ORDER BY pt.pregunta_id, pt.tema_id""", ids, porPregunta, "temas");
			ids("""
					SELECT pc.pregunta_id, pc.categoria_id FROM pregunta_categoria pc
					  JOIN categoria c ON c.id = pc.categoria_id AND c.eliminado = 0
					 WHERE pc.pregunta_id IN (:ids) ORDER BY pc.pregunta_id, pc.categoria_id""", ids, porPregunta,
					"categorias");
		}
		return filas.stream().map(f -> {
			int correcta = correctas.getOrDefault(f.id(), 0);
			for (int i = 0; i < f.opciones().size(); i++) {
				f.valores().put("opcion_" + (i + 1), f.opciones().get(i));
			}
			f.valores().put("correcta", correcta > 0 ? String.valueOf(correcta) : "");
			return new Fila(f.id(), f.valores(), f.opciones(), correcta);
		}).toList();
	}

	private void ids(String sql, List<Long> ids, Map<Long, Fila> porPregunta, String columna) {
		jdbc.sql(sql).param("ids", ids).query((rs, i) -> {
			Map<String, String> v = porPregunta.get(rs.getLong(1)).valores();
			v.merge(columna, rs.getString(2), (a, b) -> a + "|" + b);
			return v;
		}).list();
	}

	private static List<List<Long>> trozos(List<Long> ids) {
		List<List<Long>> trozos = new ArrayList<>();
		for (int i = 0; i < ids.size(); i += LOTE_CONSULTA) {
			trozos.add(ids.subList(i, Math.min(ids.size(), i + LOTE_CONSULTA)));
		}
		return trozos;
	}

	// --- Formatos ---

	private static byte[] csv(List<Fila> filas) {
		StringWriter salida = new StringWriter().append('﻿');
		CSVFormat formato = CSVFormat.DEFAULT.builder().setDelimiter(';').setRecordSeparator("\r\n").get();
		try (CSVPrinter impresora = new CSVPrinter(salida, formato)) {
			impresora.printRecord(COLUMNAS);
			for (Fila f : filas) {
				impresora.printRecord(COLUMNAS.stream().map(c -> f.valores().getOrDefault(c, "")).toList());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return salida.toString().getBytes(StandardCharsets.UTF_8);
	}

	private static byte[] excel(List<Fila> filas) {
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		try {
			Workbook libro = new Workbook(salida, "Oposiciones", "1.0");
			Worksheet hoja = libro.newWorksheet("Preguntas");
			for (int c = 0; c < COLUMNAS.size(); c++) {
				hoja.value(0, c, COLUMNAS.get(c));
				hoja.style(0, c).bold().set();
			}
			for (int r = 0; r < filas.size(); r++) {
				Map<String, String> v = filas.get(r).valores();
				for (int c = 0; c < COLUMNAS.size(); c++) {
					String valor = v.getOrDefault(COLUMNAS.get(c), "");
					if (!valor.isEmpty()) {
						hoja.value(r + 1, c, valor);
					}
				}
			}
			hoja.freezePane(0, 1);
			libro.finish();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return salida.toByteArray();
	}

	/** Aiken: cada pregunta y cada opción en una línea; sin explicación. */
	private static byte[] aiken(List<Fila> filas) {
		StringBuilder s = new StringBuilder();
		for (Fila f : filas) {
			s.append(enUnaLinea(f.valores().get("enunciado"))).append('\n');
			for (int i = 0; i < f.opciones().size(); i++) {
				s.append(FormatosImportacion.letra(i + 1)).append(". ").append(enUnaLinea(f.opciones().get(i))).append('\n');
			}
			s.append("ANSWER: ").append(FormatosImportacion.letra(f.correcta())).append("\n\n");
		}
		return s.toString().getBytes(StandardCharsets.UTF_8);
	}

	/** GIFT con título (id), Markdown, la correcta con «=» y la explicación con «####». */
	private static byte[] gift(List<Fila> filas) {
		StringBuilder s = new StringBuilder("// Exportado desde Oposiciones. Formato GIFT de Moodle.\n\n");
		for (Fila f : filas) {
			s.append("::P").append(f.id()).append(":: [markdown]").append(escaparGift(f.valores().get("enunciado")))
					.append(" {\n");
			for (int i = 0; i < f.opciones().size(); i++) {
				s.append(i + 1 == f.correcta() ? '=' : '~').append(escaparGift(f.opciones().get(i))).append('\n');
			}
			String explicacion = f.valores().get("explicacion");
			if (!explicacion.isEmpty()) {
				s.append("####").append(escaparGift(explicacion)).append('\n');
			}
			s.append("}\n\n");
		}
		return s.toString().getBytes(StandardCharsets.UTF_8);
	}

	private static String escaparGift(String texto) {
		return texto.replace("\\", "\\\\").replaceAll("([~=#{}:])", "\\\\$1").replace("\r", "").replace("\n", "\\n");
	}

	private static String enUnaLinea(String texto) {
		return texto.strip().replaceAll("\\s*\\R\\s*", " ");
	}

	private static String texto(String valor) {
		return valor == null ? "" : valor;
	}
}
