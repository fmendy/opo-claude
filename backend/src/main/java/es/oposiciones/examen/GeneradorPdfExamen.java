package es.oposiciones.examen;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;

import es.oposiciones.contenido.ServicioImagenes;

/**
 * Paquete PDF de un examen (plan §7.2): el examen, la hoja de respuestas en blanco y la
 * plantilla de soluciones, los tres con la misma numeración y el mismo orden de opciones.
 * Usa las fuentes estándar del PDF (WinAnsi), que cubren todo el español.
 */
final class GeneradorPdfExamen {

	/**
	 * Pregunta numerada con sus opciones en el orden en que se imprimen; {@code aviso} (o
	 * {@code null}) avisa de que se basa en normativa no vigente.
	 */
	record PreguntaCuaderno(int numero, String tipo, String enunciado, List<String> opciones, int correcta,
			String explicacion, List<String> fundamentos, String aviso) {

		boolean desarrollo() {
			return "DESARROLLO".equals(tipo);
		}
	}

	/** Sección (parte, supuesto o tabla); sin título si el examen no tiene secciones. */
	record SeccionCuaderno(String titulo, String enunciado, List<PreguntaCuaderno> preguntas) {
	}

	/** Todo lo que se imprime. */
	record Cuaderno(String titulo, List<String> cabecera, List<String> instrucciones, List<SeccionCuaderno> secciones,
			Map<String, byte[]> imagenes) {

		/** Sin imágenes. */
		Cuaderno(String titulo, List<String> cabecera, List<String> instrucciones, List<SeccionCuaderno> secciones) {
			this(titulo, cabecera, instrucciones, secciones, Map.of());
		}
	}

	private static final String LETRAS = "abcdef";
	private static final Color GRIS = new Color(110, 110, 110);
	private static final Color FONDO = new Color(235, 235, 235);
	private static final Font TITULO = new Font(Font.HELVETICA, 15, Font.BOLD);
	private static final Font SUBTITULO = new Font(Font.HELVETICA, 12, Font.BOLD);
	private static final float INTERLINEADO = 12.5f;
	private static final Font NORMAL = new Font(Font.HELVETICA, 9.5f);
	private static final Font NEGRITA = new Font(Font.HELVETICA, 9.5f, Font.BOLD);
	private static final Font PEQUENA = new Font(Font.HELVETICA, 8, Font.NORMAL, GRIS);
	private static final Font TABLA = new Font(Font.HELVETICA, 8);
	private static final Font TABLA_NEGRITA = new Font(Font.HELVETICA, 8, Font.BOLD);
	private static final Font CASILLA = new Font(Font.HELVETICA, 8, Font.NORMAL, GRIS);
	private static final Font AVISO = new Font(Font.HELVETICA, 8.5f, Font.BOLDITALIC, new Color(150, 60, 0));

	private GeneradorPdfExamen() {
	}

	/**
	 * @param c contenido
	 * @return ZIP con {@code 1-examen.pdf}, {@code 2-hoja-de-respuestas.pdf} y {@code 3-soluciones.pdf}
	 */
	static byte[] paquete(Cuaderno c) {
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(salida)) {
			escribir(zip, "1-examen.pdf", examen(c));
			escribir(zip, "2-hoja-de-respuestas.pdf", hoja(c));
			escribir(zip, "3-soluciones.pdf", soluciones(c));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return salida.toByteArray();
	}

	private static void escribir(ZipOutputStream zip, String nombre, byte[] datos) throws IOException {
		zip.putNextEntry(new ZipEntry(nombre));
		zip.write(datos);
		zip.closeEntry();
	}

	// --- Documentos ---

	static byte[] examen(Cuaderno c) {
		return documento(c.titulo(), d -> {
			cabecera(d, c.titulo(), c);
			if (!c.instrucciones().isEmpty()) {
				d.add(new Paragraph("Instrucciones", NEGRITA));
				for (String i : c.instrucciones()) {
					Paragraph p = new Paragraph("•  " + texto(i), NORMAL);
					p.setIndentationLeft(8);
					d.add(p);
				}
				d.add(espacio(8));
			}
			for (SeccionCuaderno s : c.secciones()) {
				if (s.titulo() != null) {
					Paragraph t = new Paragraph(texto(s.titulo()), SUBTITULO);
					t.setSpacingBefore(10);
					t.setSpacingAfter(4);
					d.add(t);
				}
				if (s.enunciado() != null) {
					enunciado(d, s.enunciado(), c.imagenes());
				}
				// Una fila por pregunta en una tabla que no parte filas: cada pregunta queda entera en una página
				PdfPTable preguntas = new PdfPTable(1);
				preguntas.setWidthPercentage(100);
				preguntas.setSplitRows(false);
				for (PreguntaCuaderno p : s.preguntas()) {
					PdfPCell bloque = new PdfPCell();
					bloque.setBorder(Rectangle.NO_BORDER);
					bloque.setPadding(0);
					bloque.setPaddingBottom(7);
					Paragraph e = new Paragraph(INTERLINEADO);
					e.add(new Chunk(p.numero() + ". ", NEGRITA));
					e.add(new Chunk(texto(p.enunciado()), NORMAL));
					bloque.addElement(e);
					if (p.aviso() != null) {
						Paragraph aviso = new Paragraph(INTERLINEADO, "[!] " + texto(p.aviso()), AVISO);
						aviso.setIndentationLeft(12);
						bloque.addElement(aviso);
					}
					if (p.desarrollo()) {
						for (int i = 0; i < 6; i++) {
							bloque.addElement(new Paragraph(16, "_".repeat(95), PEQUENA));
						}
					}
					for (int i = 0; i < p.opciones().size(); i++) {
						Paragraph o = new Paragraph(INTERLINEADO, LETRAS.charAt(i) + ")  " + texto(p.opciones().get(i)), NORMAL);
						o.setIndentationLeft(16);
						o.setFirstLineIndent(-12);
						bloque.addElement(o);
					}
					preguntas.addCell(bloque);
				}
				d.add(preguntas);
			}
		});
	}

	static byte[] hoja(Cuaderno c) {
		return documento("Hoja de respuestas", d -> {
			cabecera(d, "Hoja de respuestas", c);
			d.add(new Paragraph("Nombre y apellidos: " + "_".repeat(60), NORMAL));
			d.add(new Paragraph("Fecha: " + "_".repeat(20), NORMAL));
			d.add(espacio(4));
			d.add(new Paragraph("Marque con una X la letra elegida. Para anular una marca, rodéela con un círculo.", PEQUENA));
			for (SeccionCuaderno s : c.secciones()) {
				if (s.titulo() != null) {
					Paragraph t = new Paragraph(texto(s.titulo()), NEGRITA);
					t.setSpacingBefore(10);
					d.add(t);
				}
				int letras = s.preguntas().stream().mapToInt(p -> p.opciones().size()).max().orElse(4);
				letras = Math.max(letras, 1);
				int grupos = letras > 4 ? 3 : 4;
				PdfPTable tabla = new PdfPTable(grupos * (letras + 1));
				tabla.setWidthPercentage(100);
				tabla.setSpacingBefore(4);
				List<PdfPCell> celdas = new ArrayList<>();
				for (PreguntaCuaderno p : s.preguntas()) {
					celdas.add(celda(String.valueOf(p.numero()), TABLA_NEGRITA, Rectangle.NO_BORDER, null));
					if (p.desarrollo()) {
						PdfPCell x = celda("desarrollo", CASILLA, Rectangle.NO_BORDER, null);
						x.setColspan(letras);
						celdas.add(x);
					} else {
						for (int i = 0; i < letras; i++) {
							celdas.add(i < p.opciones().size()
									? celda(String.valueOf(LETRAS.charAt(i)), CASILLA, Rectangle.BOX, null)
									: celda("", CASILLA, Rectangle.NO_BORDER, null));
						}
					}
				}
				// Rellena la última fila para que la tabla se dibuje entera
				int ancho = grupos * (letras + 1);
				int usadas = 0;
				for (PdfPCell x : celdas) {
					usadas += x.getColspan() == 0 ? 1 : x.getColspan();
				}
				while (usadas % ancho != 0) {
					celdas.add(celda("", CASILLA, Rectangle.NO_BORDER, null));
					usadas++;
				}
				celdas.forEach(tabla::addCell);
				d.add(tabla);
			}
		});
	}

	static byte[] soluciones(Cuaderno c) {
		return documento("Soluciones", d -> {
			cabecera(d, "Soluciones", c);
			for (SeccionCuaderno s : c.secciones()) {
				if (s.titulo() != null) {
					Paragraph t = new Paragraph(texto(s.titulo()), NEGRITA);
					t.setSpacingBefore(10);
					d.add(t);
				}
				PdfPTable tabla = new PdfPTable(10);
				tabla.setWidthPercentage(100);
				tabla.setSpacingBefore(4);
				int celdas = 0;
				for (PreguntaCuaderno p : s.preguntas()) {
					tabla.addCell(celda(String.valueOf(p.numero()), TABLA_NEGRITA, Rectangle.BOX, FONDO));
					tabla.addCell(celda(p.desarrollo() || p.correcta() < 0 ? "—" : String.valueOf(LETRAS.charAt(p.correcta())),
							TABLA_NEGRITA, Rectangle.BOX, null));
					celdas += 2;
				}
				while (celdas % 10 != 0) {
					tabla.addCell(celda("", TABLA, Rectangle.NO_BORDER, null));
					celdas++;
				}
				d.add(tabla);
			}
			Paragraph t = new Paragraph("Respuestas y fundamento legal", SUBTITULO);
			t.setSpacingBefore(14);
			t.setSpacingAfter(4);
			d.add(t);
			// La explicación que comparten casi todas (p. ej. «respuesta oficial según la plantilla») se da una vez
			String comun = explicacionComun(c);
			if (comun != null) {
				d.add(new Paragraph(INTERLINEADO, "Salvo que se indique otra cosa: " + texto(comun), NORMAL));
			}
			// Cada respuesta, con el texto de la opción correcta y, a continuación, el fundamento legal que la respalda
			for (SeccionCuaderno s : c.secciones()) {
				for (PreguntaCuaderno p : s.preguntas()) {
					String explicacion = p.explicacion() == null || p.explicacion().equals(comun) ? null : p.explicacion();
					Paragraph e = new Paragraph(INTERLINEADO);
					e.setSpacingBefore(4);
					if (p.correcta() >= 0) {
						e.add(new Chunk(p.numero() + " (" + LETRAS.charAt(p.correcta()) + "). ", NEGRITA));
						e.add(new Chunk(texto(p.opciones().get(p.correcta())), NEGRITA));
					} else {
						e.add(new Chunk(p.numero() + ". " + (p.desarrollo() ? "Pregunta de desarrollo." : "Sin respuesta correcta."),
								NEGRITA));
					}
					if (explicacion != null) {
						e.add(new Chunk("  " + texto(explicacion), NORMAL));
					}
					e.setKeepTogether(true);
					d.add(e);
					if (p.aviso() != null) {
						Paragraph x = new Paragraph("[!] " + texto(p.aviso()), AVISO);
						x.setIndentationLeft(12);
						d.add(x);
					}
					for (String f : p.fundamentos()) {
						Paragraph x = new Paragraph("Fundamento legal: " + texto(f), PEQUENA);
						x.setIndentationLeft(12);
						d.add(x);
					}
				}
			}
		});
	}

	/** Explicación repetida en al menos la mitad de las preguntas (y más de tres), o {@code null}. */
	static String explicacionComun(Cuaderno c) {
		java.util.Map<String, Integer> veces = new java.util.HashMap<>();
		int total = 0;
		for (SeccionCuaderno s : c.secciones()) {
			for (PreguntaCuaderno p : s.preguntas()) {
				total++;
				if (p.explicacion() != null) {
					veces.merge(p.explicacion(), 1, Integer::sum);
				}
			}
		}
		int n = total;
		return veces.entrySet().stream().filter(e -> e.getValue() > 3 && e.getValue() * 2 >= n)
				.max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey).orElse(null);
	}

	// --- Piezas comunes ---

	private static byte[] documento(String pie, Consumer<Document> contenido) {
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		Document d = new Document(PageSize.A4, 48, 48, 48, 56);
		PdfWriter w = PdfWriter.getInstance(d, salida);
		w.setPageEvent(new PdfPageEventHelper() {
			@Override
			public void onEndPage(PdfWriter writer, Document documento) {
				ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_CENTER,
						new Phrase(texto(pie) + "  ·  página " + writer.getPageNumber(), PEQUENA),
						(documento.left() + documento.right()) / 2, documento.bottom() - 24, 0);
			}
		});
		d.addTitle(texto(pie));
		d.addCreator("Oposiciones");
		d.open();
		contenido.accept(d);
		d.close();
		return salida.toByteArray();
	}

	private static void cabecera(Document d, String titulo, Cuaderno c) {
		d.add(new Paragraph(texto(titulo), TITULO));
		if (!titulo.equals(c.titulo())) {
			d.add(new Paragraph(texto(c.titulo()), NEGRITA));
		}
		for (String linea : c.cabecera()) {
			d.add(new Paragraph(texto(linea), PEQUENA));
		}
		d.add(espacio(8));
	}

	/** Enunciado de una sección: párrafos y, si los hay, tablas Markdown ({@code | a | b |}). */
	private static void enunciado(Document d, String texto, Map<String, byte[]> imagenes) {
		List<String> tabla = new ArrayList<>();
		for (String linea : (texto + "\n").split("\n", -1)) {
			String l = linea.strip();
			Matcher imagen = ServicioImagenes.REFERENCIA.matcher(l);
			if (imagen.matches()) {
				imagen(d, imagenes.get(imagen.group(2)), imagen.group(1));
				continue;
			}
			if (l.startsWith("|")) {
				tabla.add(l);
				continue;
			}
			if (!tabla.isEmpty()) {
				d.add(tabla(tabla));
				tabla.clear();
			}
			if (!l.isEmpty()) {
				Paragraph p = new Paragraph(texto(l), NORMAL);
				p.setSpacingAfter(4);
				d.add(p);
			}
		}
	}

	/** Imagen a lo ancho de la página (como mucho, media página de alto); sin datos, su descripción. */
	private static void imagen(Document d, byte[] datos, String descripcion) {
		try {
			if (datos == null) {
				throw new IOException("sin datos");
			}
			Image i = Image.getInstance(datos);
			i.scaleToFit(d.getPageSize().getWidth() - d.leftMargin() - d.rightMargin(), d.getPageSize().getHeight() / 2);
			i.setAlignment(Element.ALIGN_CENTER);
			i.setSpacingBefore(4);
			i.setSpacingAfter(6);
			d.add(i);
		} catch (IOException | RuntimeException e) {
			Paragraph p = new Paragraph(texto("[Imagen: " + descripcion + "]"), PEQUENA);
			p.setSpacingAfter(4);
			d.add(p);
		}
	}

	private static PdfPTable tabla(List<String> lineas) {
		List<List<String>> filas = new ArrayList<>();
		for (String l : lineas) {
			if (l.matches("\\|[\\s:|-]+\\|?")) {
				continue; // separador de la cabecera
			}
			String interior = l.substring(1, l.endsWith("|") && l.length() > 1 ? l.length() - 1 : l.length());
			filas.add(List.of(interior.split("\\|", -1)).stream().map(String::strip).toList());
		}
		int columnas = filas.stream().mapToInt(List::size).max().orElse(1);
		// Anchos proporcionales al contenido (entre 4 y 24 caracteres): en la cabecera cuenta la
		// palabra más larga (+1 por la negrita), porque puede partirse en varias líneas; en el cuerpo, el texto entero
		float[] anchos = new float[columnas];
		for (int f = 0; f < filas.size(); f++) {
			List<String> fila = filas.get(f);
			for (int k = 0; k < fila.size(); k++) {
				int largo = f == 0
						? Arrays.stream(fila.get(k).split("\\s+")).mapToInt(String::length).max().orElse(0) + 1
						: fila.get(k).length();
				// +2: el relleno de la celda
				anchos[k] = Math.max(anchos[k], Math.min(24, Math.max(4, largo)) + 2);
			}
		}
		PdfPTable t = new PdfPTable(anchos);
		t.setWidthPercentage(100);
		t.setSpacingBefore(4);
		t.setSpacingAfter(6);
		t.setHeaderRows(1);
		for (int f = 0; f < filas.size(); f++) {
			for (int k = 0; k < columnas; k++) {
				String v = k < filas.get(f).size() ? filas.get(f).get(k) : "";
				PdfPCell x = celda(v, f == 0 ? TABLA_NEGRITA : TABLA, Rectangle.BOX, f == 0 ? FONDO : null);
				x.setHorizontalAlignment(Element.ALIGN_LEFT);
				x.setVerticalAlignment(Element.ALIGN_TOP);
				t.addCell(x);
			}
		}
		return t;
	}

	private static PdfPCell celda(String texto, Font fuente, int borde, Color fondo) {
		PdfPCell c = new PdfPCell(new Phrase(texto(texto), fuente));
		c.setBorder(borde);
		c.setBorderColor(GRIS);
		c.setHorizontalAlignment(Element.ALIGN_CENTER);
		c.setVerticalAlignment(Element.ALIGN_MIDDLE);
		c.setPadding(3);
		if (fondo != null) {
			c.setBackgroundColor(fondo);
		}
		return c;
	}

	private static Paragraph espacio(float alto) {
		Paragraph p = new Paragraph(" ", PEQUENA);
		p.setSpacingAfter(alto);
		return p;
	}

	/**
	 * Quita las marcas de Markdown más habituales y sustituye lo que las fuentes estándar del
	 * PDF no pueden pintar.
	 */
	static String texto(String s) {
		if (s == null) {
			return "";
		}
		// U+2060 (separador invisible) evita que «<div>» en una pregunta de HTML se tome por una etiqueta
		String limpio = s.replace("**", "").replace("__", "").replace("`", "").replace('−', '-').replace("\u2060", "");
		CharsetEncoder cp1252 = Charset.forName("windows-1252").newEncoder();
		StringBuilder r = new StringBuilder(limpio.length());
		limpio.codePoints().forEach(cp -> {
			String ch = new String(Character.toChars(cp));
			r.append(cp1252.canEncode(ch) ? ch : "?");
		});
		return r.toString();
	}
}
