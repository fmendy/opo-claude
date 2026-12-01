package es.oposiciones.comun.web;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Fichero iCalendar (RFC 5545) de eventos de día completo, para añadir plazos, fechas de examen y
 * semanas de estudio a Google Calendar, Outlook o el calendario del móvil. Los UID son estables, así
 * que importar otra vez el fichero actualiza los eventos en vez de duplicarlos (en los calendarios que
 * lo respetan).
 */
public final class Calendario {

	/** Tipo MIME de iCalendar. */
	public static final MediaType TIPO = new MediaType("text", "calendar", StandardCharsets.UTF_8);

	private static final DateTimeFormatter DIA = DateTimeFormatter.BASIC_ISO_DATE;
	private static final DateTimeFormatter INSTANTE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
			.withZone(ZoneOffset.UTC);

	/**
	 * Evento de uno o varios días completos.
	 *
	 * @param uid          identificador estable (sin dominio: se añade)
	 * @param inicio       primer día
	 * @param fin          último día, incluido
	 * @param titulo       título
	 * @param descripcion  descripción (o {@code null})
	 * @param url          enlace (o {@code null})
	 * @param avisosDias   días de antelación de cada recordatorio respecto al inicio (vacío = ninguno)
	 */
	public record Evento(String uid, LocalDate inicio, LocalDate fin, String titulo, String descripcion, String url,
			List<Integer> avisosDias) {
	}

	private final String nombre;
	private final Instant ahora;
	private final List<Evento> eventos = new ArrayList<>();

	/**
	 * @param nombre nombre del calendario (lo muestran algunos clientes al importarlo)
	 * @param ahora  instante de generación ({@code DTSTAMP})
	 */
	public Calendario(String nombre, Instant ahora) {
		this.nombre = nombre;
		this.ahora = ahora;
	}

	/**
	 * @param evento evento a añadir
	 * @return el propio calendario
	 */
	public Calendario con(Evento evento) {
		eventos.add(evento);
		return this;
	}

	/**
	 * @return número de eventos
	 */
	public int tamano() {
		return eventos.size();
	}

	/**
	 * @return texto iCalendar con saltos CRLF y líneas plegadas a 75 octetos
	 */
	public String texto() {
		List<String> lineas = new ArrayList<>();
		lineas.add("BEGIN:VCALENDAR");
		lineas.add("VERSION:2.0");
		lineas.add("PRODID:-//oposiciones//calendario//ES");
		lineas.add("CALSCALE:GREGORIAN");
		lineas.add("METHOD:PUBLISH");
		lineas.add("X-WR-CALNAME:" + escapar(nombre));
		for (Evento e : eventos) {
			lineas.add("BEGIN:VEVENT");
			lineas.add("UID:" + e.uid() + "@oposiciones");
			lineas.add("DTSTAMP:" + INSTANTE.format(ahora));
			lineas.add("DTSTART;VALUE=DATE:" + DIA.format(e.inicio()));
			// DTEND de un evento de día completo es el día siguiente al último (no incluido)
			lineas.add("DTEND;VALUE=DATE:" + DIA.format(e.fin().plusDays(1)));
			lineas.add("SUMMARY:" + escapar(e.titulo()));
			if (e.descripcion() != null && !e.descripcion().isBlank()) {
				lineas.add("DESCRIPTION:" + escapar(e.descripcion()));
			}
			if (e.url() != null && !e.url().isBlank()) {
				lineas.add("URL:" + e.url());
			}
			lineas.add("TRANSP:TRANSPARENT");
			for (int dias : e.avisosDias()) {
				lineas.add("BEGIN:VALARM");
				lineas.add("ACTION:DISPLAY");
				lineas.add("DESCRIPTION:" + escapar(e.titulo()));
				lineas.add("TRIGGER:" + disparo(dias));
				lineas.add("END:VALARM");
			}
			lineas.add("END:VEVENT");
		}
		lineas.add("END:VCALENDAR");
		StringBuilder sb = new StringBuilder();
		lineas.forEach(l -> sb.append(plegar(l)).append("\r\n"));
		return sb.toString();
	}

	/**
	 * @param fichero nombre del fichero descargado (sin extensión)
	 * @return respuesta HTTP con el calendario como adjunto {@code .ics}
	 */
	public ResponseEntity<byte[]> respuesta(String fichero) {
		return ResponseEntity.ok().contentType(TIPO)
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(fichero + ".ics", StandardCharsets.UTF_8).build().toString())
				.body(texto().getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * El disparo de una alarma es relativo al inicio del evento, que en uno de día completo es a las
	 * 0:00: se avisa a las 9:00 del día que cae {@code dias} antes.
	 */
	static String disparo(int dias) {
		int horas = dias * 24 - 9;
		return horas >= 0 ? "-PT" + horas + "H" : "PT" + (-horas) + "H";
	}

	/** Escapa el texto según RFC 5545 §3.3.11. */
	static String escapar(String texto) {
		return texto.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n")
				.replace("\n", "\\n").replace("\r", "\\n");
	}

	/** Pliega una línea a 75 octetos sin partir caracteres UTF-8 (RFC 5545 §3.1). */
	static String plegar(String linea) {
		StringBuilder sb = new StringBuilder();
		int octetos = 0;
		int limite = 75;
		for (int i = 0; i < linea.length();) {
			int cp = linea.codePointAt(i);
			String c = new String(Character.toChars(cp));
			int n = c.getBytes(StandardCharsets.UTF_8).length;
			if (octetos + n > limite) {
				sb.append("\r\n ");
				octetos = 1;
				limite = 75;
			}
			sb.append(c);
			octetos += n;
			i += Character.charCount(cp);
		}
		return sb.toString();
	}
}
