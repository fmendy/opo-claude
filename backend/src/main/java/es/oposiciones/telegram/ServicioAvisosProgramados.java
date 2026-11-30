package es.oposiciones.telegram;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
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

import es.oposiciones.comun.seguridad.PropiedadesSeguridad;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.estudio.ServicioPlanEstudio;
import es.oposiciones.estudio.ServicioPlanEstudio.PlanResumen;
import jakarta.validation.constraints.NotNull;

/**
 * Avisos programados por Telegram que cada usuario activa si quiere (por defecto, ninguno):
 * <ul>
 * <li><b>Plazos</b>: cada mañana, a quien prepara una oposición («mis oposiciones») se le avisa el día
 * en que se abre el plazo de solicitud de una de sus convocatorias, tres días antes de que cierre y el
 * último día.</li>
 * <li><b>Plan semanal</b>: cada lunes, los temas de la semana de cada plan de estudio con el examen por
 * delante, y los atrasados.</li>
 * </ul>
 * Solo a quien tiene Telegram vinculado. Lo enviado se anota en {@code aviso_enviado} para no repetirlo
 * si la tarea se ejecuta dos veces.
 */
@Service
public class ServicioAvisosProgramados {

	private static final Logger LOG = LoggerFactory.getLogger(ServicioAvisosProgramados.class);
	private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es"));

	/** Días antes del cierre en que se recuerda el plazo. */
	static final int DIAS_AVISO_CIERRE = 3;

	/**
	 * @param plazos      avisar de los plazos de solicitud de sus oposiciones
	 * @param planSemanal recordar cada lunes los temas de la semana del plan
	 * @param telegram    si tiene Telegram vinculado (sin él no recibe nada)
	 */
	public record PreferenciasAvisos(boolean plazos, boolean planSemanal, boolean telegram) {
	}

	/**
	 * @param plazos      avisar de los plazos de solicitud
	 * @param planSemanal recordatorio semanal del plan
	 */
	public record PeticionPreferenciasAvisos(@NotNull Boolean plazos, @NotNull Boolean planSemanal) {
	}

	private final JdbcClient jdbc;
	private final ClienteTelegram cliente;
	private final PropiedadesTelegram propiedades;
	private final ServicioPlanEstudio planes;
	private final Clock reloj;
	private final String urlFrontend;

	/**
	 * @param jdbc        sentencias
	 * @param cliente     Bot API
	 * @param propiedades configuración del bot
	 * @param planes      planes de estudio
	 * @param reloj       reloj UTC
	 * @param seguridad   URL pública del frontend, para los enlaces
	 */
	public ServicioAvisosProgramados(JdbcClient jdbc, ClienteTelegram cliente, PropiedadesTelegram propiedades,
			ServicioPlanEstudio planes, Clock reloj, PropiedadesSeguridad seguridad) {
		this.jdbc = jdbc;
		this.cliente = cliente;
		this.propiedades = propiedades;
		this.planes = planes;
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
		return jdbc.sql("SELECT plazos, plan_semanal FROM preferencia_aviso WHERE usuario_id = ?").param(usuario)
				.query((rs, i) -> new PreferenciasAvisos(rs.getBoolean(1), rs.getBoolean(2), telegram)).optional()
				.orElse(new PreferenciasAvisos(false, false, telegram));
	}

	/**
	 * @param p avisos que quiere
	 * @return preferencias guardadas
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreferenciasAvisos fijar(PeticionPreferenciasAvisos p) {
		jdbc.sql("""
				INSERT INTO preferencia_aviso (usuario_id, plazos, plan_semanal, fecha_modificacion) VALUES (?, ?, ?, ?)
				ON DUPLICATE KEY UPDATE plazos = VALUES(plazos), plan_semanal = VALUES(plan_semanal),
				                        fecha_modificacion = VALUES(fecha_modificacion)""")
				.params(UsuarioActual.id(), p.plazos(), p.planSemanal(), Timestamp.from(reloj.instant())).update();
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
