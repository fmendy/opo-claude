package es.oposiciones.telegram;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.telegram.TiposTelegram.Actualizacion;
import es.oposiciones.telegram.TiposTelegram.Boton;
import es.oposiciones.telegram.TiposTelegram.Llamada;
import es.oposiciones.telegram.TiposTelegram.Mensaje;
import es.oposiciones.usuario.acceso.ServicioAccesoTelegram;
import es.oposiciones.usuario.acceso.ServicioAccesoTelegram.AperturaBot;
import es.oposiciones.usuario.acceso.ServicioAccesoTelegram.DatosChat;

/**
 * Conversación del bot, igual llegue el mensaje por sondeo o por webhook. Solo atiende
 * chats privados. Los cambios que provoca (alta de usuario) se auditan con origen TELEGRAM.
 */
@Service
public class ServicioBot {

	private static final Logger LOG = LoggerFactory.getLogger(ServicioBot.class);

	/** {@code /start <token>}: el token de vinculación es Base64 URL de 43 caracteres. */
	private static final Pattern START = Pattern.compile("^/start(?:@\\w+)?(?:\\s+([A-Za-z0-9_-]{20,64}))?\\s*$");
	private static final String PREFIJO_CONFIRMAR = "confirmar:";

	private final ServicioAccesoTelegram acceso;
	private final ClienteTelegram cliente;
	private final ServicioPracticaBot practica;

	/**
	 * @param acceso   casos de uso del acceso por Telegram
	 * @param cliente  Bot API
	 * @param practica practicar desde el bot
	 */
	public ServicioBot(ServicioAccesoTelegram acceso, ClienteTelegram cliente, ServicioPracticaBot practica) {
		this.acceso = acceso;
		this.cliente = cliente;
		this.practica = practica;
	}

	/**
	 * Atiende una actualización. Nunca lanza: un fallo se registra y, si se puede, se
	 * explica al usuario (Telegram reintentaría el webhook sin fin si respondiéramos error).
	 *
	 * @param a actualización recibida
	 */
	public void procesar(Actualizacion a) {
		try {
			if (a.llamada() != null) {
				pulsacion(a.llamada());
			} else if (a.mensaje() != null && a.mensaje().chat() != null && "private".equals(a.mensaje().chat().tipo())
					&& a.mensaje().de() != null && !a.mensaje().de().esBot()) {
				mensaje(a.mensaje());
			}
		} catch (RuntimeException e) {
			LOG.error("Error atendiendo la actualización {} de Telegram: {}", a.idActualizacion(), e.toString());
		}
	}

	private void mensaje(Mensaje m) {
		long chat = m.chat().id();
		String texto = m.texto() == null ? "" : m.texto().strip();
		Matcher start = START.matcher(texto);
		if (start.matches() && start.group(1) != null) {
			vincular(chat, start.group(1), m);
		} else if (start.matches()) {
			Optional<String> nick = acceso.nickDelChat(chat);
			cliente.enviar(chat, nick.map(n -> "Hola <b>" + html(n) + "</b>. ").orElse("¡Hola! ")
					+ "Para entrar en la web pulsa <b>Entrar con Telegram</b> en ella y abre el enlace que te dé.\n\n"
					+ "Así no hace falta contraseña: tu cuenta es este chat.", List.of());
		} else if (practica.esComando(texto)) {
			practica.comando(chat, texto);
		} else {
			practica.ayuda(chat);
		}
	}

	private void vincular(long chat, String token, Mensaje m) {
		AperturaBot apertura;
		try {
			apertura = ContextoAuditoria.ejecutar(OrigenCambio.TELEGRAM, "Acceso por Telegram",
					() -> acceso.abrirBot(token, new DatosChat(chat, m.de().alias(), m.de().nombre())));
		} catch (ErrorNegocio e) {
			cliente.enviar(chat, html(e.getMessage()), List.of());
			return;
		}
		String enlace = apertura.urlEnlace();
		StringBuilder texto = new StringBuilder()
				.append(apertura.nuevo() ? "¡Bienvenido! He creado tu cuenta: " : "Hola ")
				.append("<b>").append(html(apertura.nick())).append("</b>.\n\n")
				.append("¿Estás entrando ahora en la web? Pulsa <b>Sí, soy yo</b> y la web seguirá sola.\n")
				.append("<i>Si no has pedido entrar, no pulses nada.</i>\n\n");
		List<List<Boton>> botones;
		if (esPublica(enlace)) {
			texto.append("También puedes abrir la web con un enlace de un solo uso (10 minutos).");
			botones = List.of(List.of(Boton.llamada("✅ Sí, soy yo", PREFIJO_CONFIRMAR + apertura.vinculacionId())),
					List.of(Boton.enlace("🌐 Abrir la web", enlace)));
		} else {
			// Telegram no acepta botones con URL de localhost: en desarrollo va como texto
			texto.append("O copia este enlace de un solo uso (10 minutos) en el navegador:\n<code>")
					.append(html(enlace)).append("</code>");
			botones = List.of(List.of(Boton.llamada("✅ Sí, soy yo", PREFIJO_CONFIRMAR + apertura.vinculacionId())));
		}
		cliente.enviar(chat, texto.toString(), botones);
	}

	private void pulsacion(Llamada l) {
		String datos = l.datos() == null ? "" : l.datos();
		if (practica.esPulsacion(datos) && l.de() != null) {
			practica.pulsacion(l);
			return;
		}
		if (!datos.startsWith(PREFIJO_CONFIRMAR) || l.de() == null) {
			cliente.responderLlamada(l.id(), null);
			return;
		}
		long chat = l.mensaje() != null && l.mensaje().chat() != null ? l.mensaje().chat().id() : l.de().id();
		try {
			long id = Long.parseLong(datos.substring(PREFIJO_CONFIRMAR.length()));
			acceso.confirmar(id, chat);
			cliente.responderLlamada(l.id(), "Hecho");
			cliente.enviar(chat, "✅ Listo: vuelve a la web, ya has entrado.", List.of());
		} catch (NumberFormatException | ErrorNegocio e) {
			cliente.responderLlamada(l.id(), "Ha caducado: vuelve a pedirlo en la web");
		}
	}

	/** Telegram solo admite botones con URL pública (no localhost ni IPs privadas). */
	static boolean esPublica(String url) {
		try {
			String host = URI.create(url).getHost();
			return url.startsWith("https://") && host != null && !host.equals("localhost") && !host.startsWith("127.")
					&& !host.startsWith("10.") && !host.startsWith("192.168.") && host.contains(".");
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	private static String html(String texto) {
		return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
