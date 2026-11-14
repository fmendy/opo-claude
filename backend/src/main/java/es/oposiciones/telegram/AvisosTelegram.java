package es.oposiciones.telegram;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import es.oposiciones.comun.seguridad.PropiedadesSeguridad;
import es.oposiciones.empresa.EventosEmpresa.InvitacionEnviada;
import es.oposiciones.examen.EventosExamen.ExamenAsignado;
import es.oposiciones.moderacion.EventosModeracion.PreguntaEnRevision;
import es.oposiciones.moderacion.EventosModeracion.PreguntaModerada;
import es.oposiciones.usuario.UsuarioRepositorio;

/**
 * Avisos por Telegram a quien tenga el chat vinculado: al autor de una pregunta cuando entra
 * en revisión o se resuelven sus reportes (plan §7.4, paso 4), al opositor invitado a un
 * grupo y a los alumnos de un grupo cuando su empresa les asigna un examen. Se envía tras confirmar la
 * transacción y en otro hilo, para no retrasar ni hacer fallar la operación si Telegram
 * no responde.
 */
@Component
public class AvisosTelegram {

	private static final Logger LOG = LoggerFactory.getLogger(AvisosTelegram.class);

	private final PropiedadesTelegram propiedades;
	private final ClienteTelegram cliente;
	private final UsuarioRepositorio usuarios;
	private final TaskExecutor ejecutor;
	private final JdbcClient jdbc;
	private final String urlFrontend;

	/** Fechas de los avisos, en la hora peninsular española. */
	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d/M/yyyy HH:mm", Locale.forLanguageTag("es"))
			.withZone(ZoneId.of("Europe/Madrid"));

	/**
	 * @param propiedades configuración del bot
	 * @param cliente     Bot API
	 * @param usuarios    repositorio de usuarios
	 * @param ejecutor    hilos para enviar sin bloquear
	 * @param jdbc        alumnos de un grupo con Telegram vinculado
	 * @param seguridad   URL pública del frontend, para los enlaces
	 */
	public AvisosTelegram(PropiedadesTelegram propiedades, ClienteTelegram cliente, UsuarioRepositorio usuarios,
			@Qualifier("applicationTaskExecutor") TaskExecutor ejecutor, JdbcClient jdbc, PropiedadesSeguridad seguridad) {
		this.propiedades = propiedades;
		this.cliente = cliente;
		this.usuarios = usuarios;
		this.ejecutor = ejecutor;
		this.jdbc = jdbc;
		this.urlFrontend = seguridad.urlFrontend();
	}

	/**
	 * @param e invitación a un grupo
	 */
	@TransactionalEventListener
	public void invitado(InvitacionEnviada e) {
		avisar(e.usuarioId(), "👋 <b>" + html(e.empresa()) + "</b> te invita a su grupo «" + html(e.grupo())
				+ "». Si aceptas, verá tus resultados en sus preguntas.\n\nResponde en " + urlFrontend + "/mis-grupos");
	}

	/**
	 * @param e examen asignado a un grupo: se avisa a cada alumno
	 */
	@TransactionalEventListener
	public void examenAsignado(ExamenAsignado e) {
		if (!propiedades.activo()) {
			return;
		}
		String plazo = (e.apertura() == null ? "" : "\nAbre: " + fecha(e.apertura()))
				+ (e.cierre() == null ? "" : "\nCierra: " + fecha(e.cierre()));
		String texto = "📝 Tienes un examen nuevo: <b>" + html(e.titulo()) + "</b>" + plazo + "\n\n" + urlFrontend + "/mis-grupos";
		jdbc.sql("""
				SELECT u.id, u.telegram_chat_id FROM grupo_miembro gm JOIN usuario u ON u.id = gm.usuario_id
				 WHERE gm.grupo_id = ? AND u.telegram_chat_id IS NOT NULL""")
				.param(e.grupoId()).query((rs, i) -> new long[] { rs.getLong(1), rs.getLong(2) }).list()
				.forEach(a -> enviar(a[0], a[1], texto));
	}

	/**
	 * @param e pregunta que pasa a revisión
	 */
	@TransactionalEventListener
	public void enRevision(PreguntaEnRevision e) {
		avisar(e.autorId(), "⚠️ Tu pregunta <b>" + e.preguntaId() + "</b> ha recibido " + e.reportes()
				+ " reportes y queda oculta mientras un administrador la revisa.");
	}

	/**
	 * @param e reportes resueltos
	 */
	@TransactionalEventListener
	public void moderada(PreguntaModerada e) {
		String que = switch (e.resolucion()) {
			case DESCARTADO -> "se han descartado los reportes: vuelve a estar activa";
			case CORREGIDA -> "se ha corregido con una versión nueva y vuelve a estar activa";
			case RETIRADA -> "se ha retirado";
		};
		String nota = e.nota() == null ? "" : "\n\nNota del administrador: " + html(e.nota());
		avisar(e.autorId(), "Tu pregunta <b>" + e.preguntaId() + "</b> " + que + "." + nota);
	}

	private void avisar(long usuarioId, String texto) {
		if (!propiedades.activo()) {
			return;
		}
		usuarios.findById(usuarioId).map(u -> u.getTelegramChatId()).ifPresent(chat -> enviar(usuarioId, chat, texto));
	}

	private void enviar(long usuarioId, long chat, String texto) {
		ejecutor.execute(() -> {
			try {
				cliente.enviar(chat, texto, List.of());
			} catch (RuntimeException ex) {
				LOG.warn("No se ha podido avisar por Telegram al usuario {}: {}", usuarioId, ex.getMessage());
			}
		});
	}

	private static String fecha(Instant instante) {
		return FECHA.format(instante);
	}

	private static String html(String texto) {
		return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
