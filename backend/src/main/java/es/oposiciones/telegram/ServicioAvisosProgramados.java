package es.oposiciones.telegram;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.PropiedadesSeguridad;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.estudio.ServicioPlanEstudio;
import es.oposiciones.estudio.ServicioPlanEstudio.PlanResumen;
import es.oposiciones.telegram.TiposTelegram.Boton;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Avisos programados por Telegram que cada usuario activa si quiere (por defecto, ninguno):
 * <ul>
 * <li><b>Plazos</b>: cada mañana, a quien prepara una oposición («mis oposiciones») se le avisa el día
 * en que se abre el plazo de solicitud de una de sus convocatorias, tres días antes de que cierre y el
 * último día.</li>
 * <li><b>Plan semanal</b>: cada lunes, los temas de la semana de cada plan de estudio con el examen por
 * delante, y los atrasados.</li>
 * <li><b>Pregunta del día</b>: a partir de la hora que elige (en su zona horaria), una pregunta para
 * responder en el bot ({@link ServicioPracticaBot#enviarDiaria}).</li>
 * <li><b>Resumen semanal</b>: el domingo, respuestas, acierto y días practicados de la semana, el tema
 * más flojo y cuánto acierta cuando duda.</li>
 * </ul>
 * Solo a quien tiene Telegram vinculado. Lo enviado se anota en {@code aviso_enviado} para no repetirlo
 * si la tarea se ejecuta dos veces.
 */
@Service
public class ServicioAvisosProgramados {

	private static final Logger LOG = LoggerFactory.getLogger(ServicioAvisosProgramados.class);
	private static final String ZONA_POR_DEFECTO = "Europe/Madrid";
	private static final ZoneId MADRID = ZoneId.of(ZONA_POR_DEFECTO);
	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es"));

	/** Días antes del cierre en que se recuerda el plazo. */
	static final int DIAS_AVISO_CIERRE = 3;

	/** Respuestas de un tema en la semana para considerarlo en el resumen. */
	static final int MINIMO_TEMA_RESUMEN = 5;

	/** Mensajes seguidos antes de una pausa de un segundo (Telegram admite unos 30 por segundo). */
	private static final int LOTE_ENVIO = 25;

	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

	/**
	 * @param plazos         avisar de los plazos de solicitud de sus oposiciones
	 * @param planSemanal    recordar cada lunes los temas de la semana del plan
	 * @param preguntaDiaria enviar cada día una pregunta para responder en el bot
	 * @param horaPregunta   hora local (HH:mm) a partir de la cual se envía
	 * @param zona           zona horaria IANA de esa hora
	 * @param resumenSemanal enviar el domingo un resumen de la semana
	 * @param telegram       si tiene Telegram vinculado (sin él no recibe nada)
	 */
	public record PreferenciasAvisos(boolean plazos, boolean planSemanal, boolean preguntaDiaria, String horaPregunta,
			String zona, boolean resumenSemanal, boolean telegram) {
	}

	/**
	 * Los campos opcionales que no se envían conservan su valor.
	 *
	 * @param plazos         avisar de los plazos de solicitud
	 * @param planSemanal    recordatorio semanal del plan
	 * @param preguntaDiaria pregunta del día
	 * @param horaPregunta   hora local (HH:mm) de la pregunta del día
	 * @param zona           zona horaria IANA (p. ej. Europe/Madrid)
	 * @param resumenSemanal resumen del domingo
	 */
	public record PeticionPreferenciasAvisos(@NotNull Boolean plazos, @NotNull Boolean planSemanal, Boolean preguntaDiaria,
			@Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "debe ser una hora HH:mm") String horaPregunta,
			@Size(max = 64) String zona, Boolean resumenSemanal) {
	}

	private final JdbcClient jdbc;
	private final ClienteTelegram cliente;
	private final PropiedadesTelegram propiedades;
	private final ServicioPlanEstudio planes;
	private final ServicioPracticaBot practicaBot;
	private final Clock reloj;
	private final String urlFrontend;

	/**
	 * @param jdbc        sentencias
	 * @param cliente     Bot API
	 * @param propiedades configuración del bot
	 * @param planes      planes de estudio
	 * @param practicaBot preguntas del bot (la del día)
	 * @param reloj       reloj UTC
	 * @param seguridad   URL pública del frontend, para los enlaces
	 */
	public ServicioAvisosProgramados(JdbcClient jdbc, ClienteTelegram cliente, PropiedadesTelegram propiedades,
			ServicioPlanEstudio planes, ServicioPracticaBot practicaBot, Clock reloj, PropiedadesSeguridad seguridad) {
		this.jdbc = jdbc;
		this.cliente = cliente;
		this.propiedades = propiedades;
		this.planes = planes;
		this.practicaBot = practicaBot;
		this.reloj = reloj;
		this.urlFrontend = seguridad.urlFrontend();
	}

	// --- Preferencias ---

	/**
	 * @return los avisos que quiere el usuario actual
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public PreferenciasAvisos preferencias() {
		long usuario = UsuarioActual.id();
		boolean telegram = jdbc.sql("SELECT telegram_chat_id IS NOT NULL FROM usuario WHERE id = ?").param(usuario)
				.query(Boolean.class).single();
		return jdbc.sql("""
				SELECT plazos, plan_semanal, pregunta_diaria, hora_pregunta, zona, resumen_semanal
				  FROM preferencia_aviso WHERE usuario_id = ?""").param(usuario)
				.query((rs, i) -> new PreferenciasAvisos(rs.getBoolean(1), rs.getBoolean(2), rs.getBoolean(3),
						HORA.format(rs.getObject(4, LocalTime.class)), rs.getString(5), rs.getBoolean(6), telegram))
				.optional().orElse(new PreferenciasAvisos(false, false, false, "09:00", ZONA_POR_DEFECTO, false, telegram));
	}

	/**
	 * @param p avisos que quiere
	 * @return preferencias guardadas
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreferenciasAvisos fijar(PeticionPreferenciasAvisos p) {
		PreferenciasAvisos actual = preferencias();
		String zona = p.zona() == null || p.zona().isBlank() ? actual.zona() : p.zona().strip();
		try {
			ZoneId.of(zona);
		} catch (DateTimeException e) {
			throw ErrorNegocio.reglaIncumplida("zona-invalida", "La zona horaria no existe: " + zona);
		}
		jdbc.sql("""
				INSERT INTO preferencia_aviso (usuario_id, plazos, plan_semanal, pregunta_diaria, hora_pregunta, zona,
				                               resumen_semanal, fecha_modificacion)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?)
				ON DUPLICATE KEY UPDATE plazos = VALUES(plazos), plan_semanal = VALUES(plan_semanal),
				                        pregunta_diaria = VALUES(pregunta_diaria), hora_pregunta = VALUES(hora_pregunta),
				                        zona = VALUES(zona), resumen_semanal = VALUES(resumen_semanal),
				                        fecha_modificacion = VALUES(fecha_modificacion)""")
				.params(UsuarioActual.id(), p.plazos(), p.planSemanal(),
						p.preguntaDiaria() == null ? actual.preguntaDiaria() : p.preguntaDiaria(),
						LocalTime.parse(p.horaPregunta() == null ? actual.horaPregunta() : p.horaPregunta()), zona,
						p.resumenSemanal() == null ? actual.resumenSemanal() : p.resumenSemanal(),
						Timestamp.from(reloj.instant()))
				.update();
		return preferencias();
	}

	// --- Tareas ---

	/** Cada mañana: plazos que se abren hoy, que cierran dentro de tres días o que cierran hoy. */
	@Scheduled(cron = "${opo.avisos.cron-plazos:0 0 9 * * *}", zone = "Europe/Madrid")
	public void tareaPlazos() {
		if (propiedades.activo()) {
			LOG.info("Avisos de plazos enviados: {}", avisarPlazos(LocalDate.now(reloj.withZone(MADRID))));
		}
	}

	/** Cada lunes: temas de la semana del plan de estudio. */
	@Scheduled(cron = "${opo.avisos.cron-plan:0 0 8 * * MON}", zone = "Europe/Madrid")
	public void tareaPlan() {
		if (propiedades.activo()) {
			LOG.info("Recordatorios del plan de estudio enviados: {}", avisarPlanes(LocalDate.now(reloj.withZone(MADRID))));
		}
	}

	/** Cada cuarto de hora: la pregunta del día de quien ya ha llegado a su hora. */
	@Scheduled(cron = "${opo.avisos.cron-diaria:0 */15 * * * *}")
	public void tareaPreguntaDiaria() {
		if (propiedades.activo()) {
			int n = avisarPreguntasDiarias(reloj.instant());
			if (n > 0) {
				LOG.info("Preguntas del día enviadas: {}", n);
			}
		}
	}

	/** Cada domingo por la tarde: resumen de la semana. */
	@Scheduled(cron = "${opo.avisos.cron-resumen:0 0 20 * * SUN}", zone = "Europe/Madrid")
	public void tareaResumen() {
		if (propiedades.activo()) {
			LOG.info("Resúmenes semanales enviados: {}", avisarResumenes(LocalDate.now(reloj.withZone(MADRID))));
		}
	}

	/**
	 * Envía la pregunta del día a quien la quiere y ya ha llegado a su hora local, una vez por día local.
	 * Sin transacción: cada envío queda anotado por separado.
	 *
	 * @param ahora instante de referencia
	 * @return preguntas enviadas
	 */
	public int avisarPreguntasDiarias(Instant ahora) {
		record Fila(long usuario, long chat, LocalTime hora, String zona) {
		}
		List<Fila> filas = jdbc.sql("""
				SELECT u.id, u.telegram_chat_id, pa.hora_pregunta, pa.zona FROM preferencia_aviso pa
				  JOIN usuario u ON u.id = pa.usuario_id AND u.telegram_chat_id IS NOT NULL AND u.estado_id = 1
				 WHERE pa.pregunta_diaria = 1""")
				.query((rs, i) -> new Fila(rs.getLong(1), rs.getLong(2), rs.getObject(3, LocalTime.class), rs.getString(4)))
				.list();
		int enviadas = 0;
		for (Fila f : filas) {
			ZonedDateTime local = ahora.atZone(zona(f.zona()));
			if (local.toLocalTime().isBefore(f.hora())) {
				continue;
			}
			String clave = "DIARIA:" + local.toLocalDate();
			if (!reservar(f.usuario(), clave)) {
				continue;
			}
			try {
				// Si no hay pregunta posible, la clave se queda: no se reintenta cada cuarto de hora
				if (practicaBot.enviarDiaria(f.usuario(), f.chat())) {
					enviadas++;
					pausar(enviadas);
				}
			} catch (RuntimeException e) {
				// Fallo de Telegram: se libera la clave para reintentarlo en la siguiente vuelta
				liberar(f.usuario(), clave);
				LOG.warn("No se ha podido enviar la pregunta del día al usuario {}: {}", f.usuario(), e.getMessage());
			}
		}
		return enviadas;
	}

	/**
	 * Resumen de los siete días que acaban en {@code hoy} (hora de Madrid).
	 *
	 * @param hoy último día de la semana resumida
	 * @return resúmenes enviados
	 */
	public int avisarResumenes(LocalDate hoy) {
		List<long[]> usuarios = jdbc.sql("""
				SELECT u.id, u.telegram_chat_id FROM preferencia_aviso pa
				  JOIN usuario u ON u.id = pa.usuario_id AND u.telegram_chat_id IS NOT NULL AND u.estado_id = 1
				 WHERE pa.resumen_semanal = 1""").query((rs, i) -> new long[] { rs.getLong(1), rs.getLong(2) }).list();
		LocalDateTime desde = utc(hoy.minusDays(6).atStartOfDay(MADRID).toInstant());
		LocalDateTime hasta = utc(hoy.plusDays(1).atStartOfDay(MADRID).toInstant());
		int enviados = 0;
		for (long[] u : usuarios) {
			String clave = "RESUMEN:" + hoy;
			if (!reservar(u[0], clave)) {
				continue;
			}
			try {
				cliente.enviar(u[1], resumen(u[0], desde, hasta), List.of(List.of(
						Boton.llamada("📚 Repasar", ServicioPracticaBot.PREFIJO + "n:REPASO"),
						Boton.llamada("🎲 Practicar", ServicioPracticaBot.PREFIJO + "n:PRACTICA"))));
				enviados++;
				pausar(enviados);
			} catch (RuntimeException e) {
				liberar(u[0], clave);
				LOG.warn("No se ha podido enviar el resumen semanal al usuario {}: {}", u[0], e.getMessage());
			}
		}
		return enviados;
	}

	/** Texto del resumen semanal de un usuario. */
	String resumen(long usuario, LocalDateTime desde, LocalDateTime hasta) {
		List<LocalDateTime> fechas = jdbc.sql("""
				SELECT fecha FROM respuesta_usuario WHERE usuario_id = ? AND fecha >= ? AND fecha < ?""")
				.params(usuario, desde, hasta).query(LocalDateTime.class).list();
		if (fechas.isEmpty()) {
			return "🗓️ <b>Tu semana</b>\n\nEsta semana no has respondido ninguna pregunta. ¿Empezamos con unas pocas?";
		}
		long aciertos = jdbc.sql("""
				SELECT COALESCE(SUM(acierto), 0) FROM respuesta_usuario WHERE usuario_id = ? AND fecha >= ? AND fecha < ?""")
				.params(usuario, desde, hasta).query(Long.class).single();
		long dias = fechas.stream().map(f -> f.toInstant(ZoneOffset.UTC).atZone(MADRID).toLocalDate()).distinct().count();
		StringBuilder t = new StringBuilder("🗓️ <b>Tu semana</b>\n\n")
				.append("✍️ ").append(fechas.size()).append(fechas.size() == 1 ? " respuesta" : " respuestas")
				.append(", ").append(Math.round(aciertos * 100.0 / fechas.size())).append(" % de acierto\n")
				.append("📆 ").append(dias).append(dias == 1 ? " día" : " días").append(" de 7 con práctica\n");
		jdbc.sql("""
				SELECT t.titulo, COUNT(*), SUM(r.acierto) FROM respuesta_usuario r
				  JOIN pregunta_version v ON v.id = r.pregunta_version_id
				  JOIN pregunta_tema pt ON pt.pregunta_id = v.pregunta_id
				  JOIN tema t ON t.id = pt.tema_id AND t.eliminado = 0
				 WHERE r.usuario_id = ? AND r.fecha >= ? AND r.fecha < ?
				 GROUP BY t.id, t.titulo HAVING COUNT(*) >= ?
				 ORDER BY SUM(r.acierto) / COUNT(*), COUNT(*) DESC, t.id LIMIT 1""")
				.params(usuario, desde, hasta, MINIMO_TEMA_RESUMEN)
				.query((rs, i) -> "📉 Tema más flojo: <b>" + html(rs.getString(1)) + "</b> ("
						+ Math.round(rs.getLong(3) * 100.0 / rs.getLong(2)) + " % en " + rs.getLong(2) + " respuestas)\n")
				.optional().ifPresent(t::append);
		jdbc.sql("""
				SELECT COUNT(*), COALESCE(SUM(acierto), 0) FROM respuesta_usuario
				 WHERE usuario_id = ? AND fecha >= ? AND fecha < ? AND dudosa = 1 AND opcion_id IS NOT NULL""")
				.params(usuario, desde, hasta)
				.query((rs, i) -> rs.getLong(1) == 0 ? "" : "🤔 Cuando dudaste acertaste el "
						+ Math.round(rs.getLong(2) * 100.0 / rs.getLong(1)) + " % (" + rs.getLong(1)
						+ (rs.getLong(1) == 1 ? " respuesta)\n" : " respuestas)\n"))
				.optional().ifPresent(t::append);
		return t.append("\nSigue así: ").append(urlFrontend).append("/estadisticas").toString();
	}

	/** Anota que se va a enviar un aviso; devuelve false si ya estaba anotado. */
	private boolean reservar(long usuario, String clave) {
		return jdbc.sql("INSERT IGNORE INTO aviso_enviado (usuario_id, clave, fecha) VALUES (?, ?, ?)")
				.params(usuario, clave, Timestamp.from(reloj.instant())).update() == 1;
	}

	private void liberar(long usuario, String clave) {
		jdbc.sql("DELETE FROM aviso_enviado WHERE usuario_id = ? AND clave = ?").params(usuario, clave).update();
	}

	private static void pausar(int enviados) {
		if (enviados % LOTE_ENVIO == 0) {
			try {
				Thread.sleep(1000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
	}

	private static ZoneId zona(String zona) {
		try {
			return ZoneId.of(zona);
		} catch (DateTimeException e) {
			return MADRID;
		}
	}

	private static LocalDateTime utc(Instant i) {
		return LocalDateTime.ofInstant(i, ZoneOffset.UTC);
	}

	/**
	 * @param hoy día de referencia
	 * @return avisos enviados
	 */
	@Transactional
	public int avisarPlazos(LocalDate hoy) {
		record Fila(long usuario, long chat, long convocatoria, String oposicion, String titulo, LocalDate inicio,
				LocalDate fin) {
		}
		List<Fila> filas = jdbc.sql("""
				SELECT u.id, u.telegram_chat_id, c.id, o.titulo, c.titulo, c.inicio_solicitud, c.fin_solicitud
				  FROM preferencia_aviso pa
				  JOIN usuario u ON u.id = pa.usuario_id AND u.telegram_chat_id IS NOT NULL AND u.estado_id = 1
				  JOIN usuario_oposicion uo ON uo.usuario_id = u.id
				  JOIN oposicion o ON o.id = uo.oposicion_id AND o.eliminado = 0
				  JOIN convocatoria c ON c.oposicion_id = o.id AND c.eliminado = 0
				 WHERE pa.plazos = 1 AND (c.inicio_solicitud = ? OR c.fin_solicitud IN (?, ?))""")
				.params(Date.valueOf(hoy), Date.valueOf(hoy), Date.valueOf(hoy.plusDays(DIAS_AVISO_CIERRE)))
				.query((rs, i) -> new Fila(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getString(5),
						rs.getDate(6) == null ? null : rs.getDate(6).toLocalDate(),
						rs.getDate(7) == null ? null : rs.getDate(7).toLocalDate()))
				.list();
		int enviados = 0;
		for (Fila f : filas) {
			String cabecera = "<b>" + html(f.oposicion()) + "</b>\n" + html(f.titulo()) + "\n\n";
			if (hoy.equals(f.inicio())) {
				String fin = f.fin() == null ? "" : " Acaba el " + FECHA.format(f.fin()) + ".";
				enviados += enviar(f.usuario(), f.chat(), "PLAZO_ABRE:" + f.convocatoria(),
						"📢 " + cabecera + "Hoy se abre el plazo de solicitud." + fin + "\n\n" + urlFrontend + "/oposiciones");
			}
			if (hoy.plusDays(DIAS_AVISO_CIERRE).equals(f.fin())) {
				enviados += enviar(f.usuario(), f.chat(), "PLAZO_CIERRA:" + f.convocatoria(),
						"⏳ " + cabecera + "Quedan " + DIAS_AVISO_CIERRE + " días para presentar la solicitud: acaba el "
								+ FECHA.format(f.fin()) + ".");
			}
			if (hoy.equals(f.fin())) {
				enviados += enviar(f.usuario(), f.chat(), "PLAZO_ULTIMO:" + f.convocatoria(),
						"⚠️ " + cabecera + "Hoy es el último día para presentar la solicitud.");
			}
		}
		return enviados;
	}

	/**
	 * @param hoy día de referencia (el lunes de la semana que se recuerda)
	 * @return avisos enviados
	 */
	@Transactional
	public int avisarPlanes(LocalDate hoy) {
		List<long[]> usuarios = jdbc.sql("""
				SELECT u.id, u.telegram_chat_id FROM preferencia_aviso pa
				  JOIN usuario u ON u.id = pa.usuario_id AND u.telegram_chat_id IS NOT NULL AND u.estado_id = 1
				 WHERE pa.plan_semanal = 1""").query((rs, i) -> new long[] { rs.getLong(1), rs.getLong(2) }).list();
		int enviados = 0;
		for (long[] u : usuarios) {
			for (PlanResumen p : planes.resumenesDe(u[0], hoy)) {
				if (p.diasParaExamen() < 0 || p.semanaActual() < 1) {
					continue;
				}
				String temas = p.temasSemana().isEmpty() ? "Esta semana no tiene temas nuevos: repasa y haz simulacros."
						: "Temas de esta semana:\n" + p.temasSemana().stream()
								.map(t -> (t.completado() ? "✅ " : "• ") + "Tema " + t.numero() + ". " + html(t.titulo()))
								.collect(Collectors.joining("\n"));
				String atrasados = p.atrasados() == 0 ? ""
						: "\n\nTienes " + p.atrasados() + (p.atrasados() == 1 ? " tema" : " temas") + " de semanas pasadas sin marcar.";
				String texto = "📚 <b>" + html(p.oposicionTitulo()) + "</b>: semana " + p.semanaActual() + " de "
						+ p.semanas() + " (faltan " + p.diasParaExamen() + " días para el examen).\n\n" + temas + atrasados
						+ "\n\n" + urlFrontend + "/plan/" + p.id();
				enviados += enviar(u[0], u[1], "PLAN:" + p.id() + ":" + hoy, texto);
			}
		}
		return enviados;
	}

	/** Envía si no se había enviado ya (la clave queda anotada); devuelve 1 si se envió. */
	private int enviar(long usuario, long chat, String clave, String texto) {
		int nuevo = jdbc.sql("INSERT IGNORE INTO aviso_enviado (usuario_id, clave, fecha) VALUES (?, ?, ?)")
				.params(usuario, clave, Timestamp.from(reloj.instant())).update();
		if (nuevo == 0) {
			return 0;
		}
		try {
			cliente.enviar(chat, texto, List.of());
			return 1;
		} catch (RuntimeException e) {
			LOG.warn("No se ha podido enviar el aviso {} al usuario {}: {}", clave, usuario, e.getMessage());
			return 0;
		}
	}

	private static String html(String texto) {
		return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
