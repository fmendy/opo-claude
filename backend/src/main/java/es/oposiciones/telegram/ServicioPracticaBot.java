package es.oposiciones.telegram;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.ContextoUsuario;
import es.oposiciones.estudio.RepasoDtos.PeticionRepaso;
import es.oposiciones.estudio.RepasoDtos.PreguntaRepaso;
import es.oposiciones.estudio.RepasoDtos.ResumenRepaso;
import es.oposiciones.estudio.RespuestaUsuario.CanalRespuesta;
import es.oposiciones.estudio.ProgresoDtos.Progreso;
import es.oposiciones.estudio.ServicioMisOposiciones;
import es.oposiciones.estudio.ServicioMisOposiciones.OposicionElegida;
import es.oposiciones.estudio.ServicioPlanEstudio;
import es.oposiciones.estudio.ServicioPlanEstudio.PlanResumen;
import es.oposiciones.estudio.ServicioPractica;
import es.oposiciones.estudio.ServicioPractica.Correccion;
import es.oposiciones.estudio.ServicioProgreso;
import es.oposiciones.estudio.ServicioRepaso;
import es.oposiciones.pregunta.PracticaDtos.OpcionPractica;
import es.oposiciones.pregunta.PracticaDtos.PeticionAleatoria;
import es.oposiciones.pregunta.PracticaDtos.PreguntaPractica;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoDto;
import es.oposiciones.telegram.TiposTelegram.Boton;
import es.oposiciones.telegram.TiposTelegram.Comando;
import es.oposiciones.telegram.TiposTelegram.Llamada;
import es.oposiciones.usuario.ServicioConsentimiento;

/**
 * Practicar desde el bot de Telegram: {@code /repaso}, {@code /practicar}, {@code /hoy} y
 * {@code /ayuda}. Solo para quien ya tiene cuenta en la web (se crea al entrar con Telegram desde
 * ella), activa y con la política de privacidad aceptada. Cada pregunta se guarda en
 * {@code pregunta_bot} y se responde con botones; la corrección es la de la web, en nombre del
 * usuario del chat ({@link ContextoUsuario}), así que cuenta igual en las estadísticas, el repaso,
 * la racha y las medallas, con el canal TELEGRAM.
 */
@Service
public class ServicioPracticaBot {

	private static final Logger LOG = LoggerFactory.getLogger(ServicioPracticaBot.class);

	/** Prefijo de los datos de los botones de la práctica (el de entrar es {@code confirmar:}). */
	static final String PREFIJO = "p:";

	/** Comandos del menú del bot. */
	static final List<Comando> COMANDOS = List.of(
			new Comando("repaso", "Repasar las preguntas que te tocan hoy"),
			new Comando("practicar", "Preguntas al azar de tus oposiciones"),
			new Comando("hoy", "Tu día: repaso pendiente, racha y plan de estudio"),
			new Comando("ayuda", "Qué puedo hacer"));

	/** Una pregunta sin responder caduca pasado este tiempo. */
	static final Duration CADUCIDAD = Duration.ofHours(24);

	/** Por encima de este tiempo la respuesta no guarda el tiempo empleado (el mensaje pudo esperar sin leer). */
	static final Duration TIEMPO_MAXIMO = Duration.ofMinutes(5);

	/** Preguntas que puede pedir un usuario por hora. */
	static final int MAXIMO_POR_HORA = 120;

	static final int MAXIMO_ENUNCIADO = 2500;
	static final int MAXIMO_OPCION = 400;
	static final int MAXIMO_EXPLICACION = 1500;
	private static final int INTENTOS = 5;
	private static final String ZONA = "Europe/Madrid";
	private static final String LETRAS = "ABCDEF";
	private static final Pattern COMANDO = Pattern.compile("^/(repaso|practicar|hoy|ayuda|help)(?:@\\w+)?(?:\\s.*)?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern DATOS = Pattern.compile("^p:(r|b|d|s|n):([A-Z]+|\\d+)(?::(\\d))?$");

	/** Modo de la práctica: de dónde sale la siguiente pregunta. */
	enum Modo {
		/** Lo que toca hoy en el repaso espaciado. */
		REPASO,
		/** Al azar de la primera de «mis oposiciones». */
		PRACTICA
	}

	/** Usuario del chat. */
	record UsuarioBot(long id, String nick, boolean activo, List<String> roles) {
	}

	/** Pregunta enviada por el bot. */
	private record Enviada(long id, long usuarioId, Long mensajeId, long preguntaId, long versionId, List<Long> opciones,
			Modo modo, Long oposicionId, boolean dudosa, Instant fechaEnvio, Instant fechaRespuesta) {
	}

	private final JdbcClient jdbc;
	private final ClienteTelegram cliente;
	private final ServicioPractica practica;
	private final ServicioRepaso repaso;
	private final ServicioMisOposiciones misOposiciones;
	private final ServicioProgreso progreso;
	private final ServicioPlanEstudio planes;
	private final ServicioConsentimiento consentimiento;
	private final Clock reloj;
	private final String urlFrontend;

	/**
	 * @param jdbc           sentencias
	 * @param cliente        Bot API
	 * @param practica       sorteo y corrección
	 * @param repaso         repetición espaciada
	 * @param misOposiciones oposiciones del usuario
	 * @param progreso       racha y objetivo
	 * @param planes         planes de estudio
	 * @param consentimiento política de privacidad
	 * @param reloj          reloj UTC
	 * @param urlFrontend    dirección de la web
	 */
	public ServicioPracticaBot(JdbcClient jdbc, ClienteTelegram cliente, ServicioPractica practica, ServicioRepaso repaso,
			ServicioMisOposiciones misOposiciones, ServicioProgreso progreso, ServicioPlanEstudio planes,
			ServicioConsentimiento consentimiento, Clock reloj, @Value("${opo.seguridad.url-frontend}") String urlFrontend) {
		this.jdbc = jdbc;
		this.cliente = cliente;
		this.practica = practica;
		this.repaso = repaso;
		this.misOposiciones = misOposiciones;
		this.progreso = progreso;
		this.planes = planes;
		this.consentimiento = consentimiento;
		this.reloj = reloj;
		this.urlFrontend = urlFrontend;
	}

	/**
	 * @param texto texto de un mensaje
	 * @return si es uno de los comandos de la práctica
	 */
	public boolean esComando(String texto) {
		return texto != null && COMANDO.matcher(texto.strip()).matches();
	}

	/**
	 * @param datos {@code callback_data} de un botón
	 * @return si es un botón de la práctica
	 */
	public boolean esPulsacion(String datos) {
		return datos != null && datos.startsWith(PREFIJO);
	}

	/**
	 * Atiende un comando. Sin cuenta activa con la política aceptada, explica qué hacer en la web.
	 *
	 * @param chat  chat privado
	 * @param texto comando
	 */
	public void comando(long chat, String texto) {
		Matcher m = COMANDO.matcher(texto.strip());
		String nombre = m.matches() ? m.group(1).toLowerCase() : "ayuda";
		if (nombre.equals("ayuda") || nombre.equals("help")) {
			ayuda(chat);
			return;
		}
		Optional<UsuarioBot> u = habilitado(chat);
		if (u.isEmpty()) {
			return;
		}
		switch (nombre) {
			case "repaso" -> enviarPregunta(u.get(), chat, Modo.REPASO, null);
			case "practicar" -> enviarPregunta(u.get(), chat, Modo.PRACTICA, null);
			default -> hoy(u.get(), chat);
		}
	}

	/**
	 * Qué puede hacer el bot (también responde a cualquier texto que no entiende).
	 *
	 * @param chat chat
	 */
	public void ayuda(long chat) {
		cliente.enviar(chat, """
				Puedo ayudarte a practicar desde aquí:

				/repaso — las preguntas que te tocan hoy en el repaso
				/practicar — preguntas al azar de tus oposiciones
				/hoy — tu repaso pendiente, tu racha y los temas de tu plan

				Responde con los botones. Si no estás seguro, pulsa <b>🤔 Dudo</b> antes de responder. \
				Lo que respondas aquí cuenta igual que en la web: estadísticas, repaso, racha y medallas.

				Para entrar en la web pulsa <b>Entrar con Telegram</b> en ella.""", List.of());
	}

	/**
	 * Atiende un botón de la práctica: responder, dejar en blanco, «Dudo» o pedir la siguiente.
	 *
	 * @param l pulsación
	 */
	public void pulsacion(Llamada l) {
		long chat = l.mensaje() != null && l.mensaje().chat() != null ? l.mensaje().chat().id() : l.de().id();
		Matcher m = DATOS.matcher(l.datos());
		Optional<UsuarioBot> u = usuario(chat);
		if (!m.matches() || u.isEmpty() || !u.get().activo()) {
			cliente.responderLlamada(l.id(), u.isEmpty() ? "Necesitas una cuenta en la web" : "No disponible");
			return;
		}
		if (consentimiento.pendiente(u.get().id())) {
			cliente.responderLlamada(l.id(), "Acepta antes la política de privacidad en la web");
			return;
		}
		if (m.group(1).equals("n")) {
			cliente.responderLlamada(l.id(), null);
			if (permitido(u.get(), chat)) {
				enviarPregunta(u.get(), chat, m.group(2).equals("REPASO") ? Modo.REPASO : Modo.PRACTICA, null);
			}
			return;
		}
		Optional<Enviada> e = m.group(2).chars().allMatch(Character::isDigit) ? enviada(Long.parseLong(m.group(2)), chat)
				: Optional.empty();
		if (e.isEmpty() || e.get().usuarioId() != u.get().id()) {
			cliente.responderLlamada(l.id(), "Esta pregunta ya no está disponible");
			return;
		}
		Enviada p = e.get();
		switch (m.group(1)) {
			case "s" -> {
				cliente.responderLlamada(l.id(), null);
				if (permitido(u.get(), chat)) {
					enviarPregunta(u.get(), chat, p.modo(), p.oposicionId());
				}
			}
			case "d" -> dudar(l, chat, p);
			default -> responder(l, chat, u.get(), p, m.group(1).equals("b") ? null : indice(m.group(3)));
		}
	}

	// --- Comandos ---

	private void hoy(UsuarioBot u, long chat) {
		ResumenRepaso r = como(u, () -> repaso.hoy(ZONA));
		Progreso pr = como(u, () -> progreso.progreso(ZONA));
		List<PlanResumen> mios = como(u, () -> planes.mios(ZONA));
		StringBuilder t = new StringBuilder("📅 <b>Tu día</b>\n\n");
		t.append("📚 Repaso pendiente hoy: <b>").append(r.pendientesHoy()).append("</b>\n");
		if (pr.racha() != null) {
			t.append("🔥 Racha: <b>").append(pr.racha()).append(pr.racha() == 1 ? " día" : " días").append("</b>");
			if (Boolean.TRUE.equals(pr.rachaEnRiesgo())) {
				t.append(" (responde hoy para no perderla)");
			}
			t.append('\n');
		}
		if (pr.hoy() != null && pr.preferencias() != null && pr.preferencias().activa()) {
			t.append("🎯 Hoy: ").append(pr.hoy()).append(" de ").append(pr.preferencias().objetivoDiario())
					.append(" preguntas\n");
		}
		mios.stream().filter(p -> !p.temasSemana().isEmpty()).findFirst().ifPresent(p -> {
			t.append("\n🗓️ Esta semana en tu plan de <b>").append(html(p.oposicionTitulo())).append("</b>:\n");
			p.temasSemana().forEach(tm -> t.append(tm.completado() ? "✔️ " : "• ").append("Tema ").append(tm.numero())
					.append(". ").append(html(tm.titulo())).append('\n'));
		});
		List<Boton> fila = new ArrayList<>();
		if (r.pendientesHoy() > 0) {
			fila.add(Boton.llamada("📚 Repasar (" + r.pendientesHoy() + ")", PREFIJO + "n:REPASO"));
		}
		fila.add(Boton.llamada("🎲 Practicar", PREFIJO + "n:PRACTICA"));
		cliente.enviar(chat, t.toString(), List.of(fila));
	}

	// --- Enviar una pregunta ---

	/**
	 * Pregunta del día (aviso programado): del repaso si hoy toca alguna y, si no, de sus oposiciones.
	 * No envía nada, ni avisa, si el chat ya no es de ese usuario, la cuenta no está activa, falta
	 * aceptar la política o no hay preguntas.
	 *
	 * @param usuarioId usuario que la pidió
	 * @param chat      su chat
	 * @return si se envió
	 */
	public boolean enviarDiaria(long usuarioId, long chat) {
		Optional<UsuarioBot> u = usuario(chat).filter(x -> x.id() == usuarioId && x.activo());
		if (u.isEmpty() || consentimiento.pendiente(usuarioId)) {
			return false;
		}
		boolean repasoHoy = como(u.get(), () -> repaso.hoy(ZONA)).pendientesHoy() > 0;
		return enviarPregunta(u.get(), chat, repasoHoy ? Modo.REPASO : Modo.PRACTICA, null, "☀️ <b>Tu pregunta del día</b>\n");
	}

	private void enviarPregunta(UsuarioBot u, long chat, Modo modo, Long oposicionPedida) {
		if (permitido(u, chat)) {
			enviarPregunta(u, chat, modo, oposicionPedida, null);
		}
	}

	/**
	 * @param aviso cabecera de un aviso programado ({@code null} si lo pidió el usuario): con ella, si no
	 *              hay pregunta no se explica nada
	 * @return si se envió una pregunta
	 */
	private boolean enviarPregunta(UsuarioBot u, long chat, Modo modo, Long oposicionPedida, String aviso) {
		Long oposicion = modo == Modo.PRACTICA
				? Optional.ofNullable(oposicionPedida)
						.or(() -> como(u, misOposiciones::mias).stream().findFirst().map(OposicionElegida::id)).orElse(null)
				: null;
		// Las enviadas y aún sin responder no se repiten
		List<Long> excluir = new ArrayList<>(jdbc.sql("""
				SELECT DISTINCT pregunta_id FROM pregunta_bot
				 WHERE usuario_id = ? AND fecha_respuesta IS NULL AND fecha_envio > ? ORDER BY pregunta_id DESC LIMIT 40""")
				.params(u.id(), utc(reloj.instant().minus(CADUCIDAD))).query(Long.class).list());
		for (int intento = 0; intento < INTENTOS; intento++) {
			PreguntaPractica p;
			String cabecera;
			try {
				if (modo == Modo.REPASO) {
					PreguntaRepaso r = como(u, () -> repaso.siguiente(new PeticionRepaso("HOY", null, ultimas50(excluir), ZONA)));
					p = r.pregunta();
					cabecera = "📚 <b>Repaso</b> · caja " + r.caja() + " · " + (r.pendientes() == 1 ? "queda 1"
							: "quedan " + r.pendientes());
				} else {
					p = como(u, () -> practica.aleatoria(new PeticionAleatoria(null, null, oposicion, false,
							ultimas50(excluir), null)));
					cabecera = "🎲 <b>Práctica</b>" + (p.oposiciones() == null || p.oposiciones().isEmpty() ? ""
							: " · " + html(p.oposiciones().getFirst().nombre()));
				}
			} catch (ErrorNegocio e) {
				if (aviso == null) {
					sinPreguntas(chat, modo, e);
				}
				return false;
			}
			if (!apta(p)) {
				excluir.add(p.id());
				continue;
			}
			enviar(u, chat, modo, oposicion, p, aviso == null ? cabecera : aviso + cabecera);
			return true;
		}
		if (aviso == null) {
			cliente.enviar(chat, "No he encontrado ahora una pregunta que se pueda responder aquí (las que tienen tablas o "
					+ "imágenes solo se ven en la web). Prueba en " + html(urlFrontend) + "/practicar", List.of());
		}
		return false;
	}

	private void sinPreguntas(long chat, Modo modo, ErrorNegocio e) {
		if (!"sin-preguntas".equals(e.getCodigo())) {
			cliente.enviar(chat, html(e.getMessage()), List.of());
		} else if (modo == Modo.REPASO) {
			cliente.enviar(chat, "🎉 No te queda repaso para hoy.",
					List.of(List.of(Boton.llamada("🎲 Practicar", PREFIJO + "n:PRACTICA"))));
		} else {
			cliente.enviar(chat, "No hay preguntas disponibles de tus oposiciones. Elígelas en la web, en «Mi cuenta».",
					List.of());
		}
	}

	private void enviar(UsuarioBot u, long chat, Modo modo, Long oposicion, PreguntaPractica p, String cabecera) {
		List<Long> opciones = p.opciones().stream().map(OpcionPractica::id).toList();
		var clave = new GeneratedKeyHolder();
		jdbc.sql("""
				INSERT INTO pregunta_bot (usuario_id, chat_id, pregunta_id, pregunta_version_id, orden_opciones, modo,
				                          oposicion_id, fecha_envio)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
				.params(u.id(), chat, p.id(), p.versionId(), String.join(",", opciones.stream().map(String::valueOf).toList()),
						modo.name(), oposicion, utc(reloj.instant()))
				.update(clave, "id");
		long id = clave.getKey().longValue();
		StringBuilder t = new StringBuilder(cabecera).append("\n\n<b>").append(html(p.enunciado())).append("</b>\n");
		for (int i = 0; i < p.opciones().size(); i++) {
			t.append('\n').append(LETRAS.charAt(i)).append(") ").append(html(p.opciones().get(i).texto()));
		}
		long mensaje = cliente.enviar(chat, t.toString(), botonesPregunta(id, opciones.size(), false));
		jdbc.sql("UPDATE pregunta_bot SET mensaje_id = ? WHERE id = ?").params(mensaje, id).update();
	}

	private static List<List<Boton>> botonesPregunta(long id, int opciones, boolean dudosa) {
		List<Boton> letras = new ArrayList<>();
		for (int i = 0; i < opciones; i++) {
			letras.add(Boton.llamada(String.valueOf(LETRAS.charAt(i)), PREFIJO + "r:" + id + ":" + i));
		}
		return List.of(letras, List.of(Boton.llamada(dudosa ? "🤔 Dudo ✓" : "🤔 Dudo", PREFIJO + "d:" + id),
				Boton.llamada("En blanco", PREFIJO + "b:" + id)));
	}

	/**
	 * Se responde bien en un mensaje: test, sin tablas ni imágenes y sin textos que no caben.
	 */
	static boolean apta(PreguntaPractica p) {
		if (!"TEST".equals(p.tipo()) || p.opciones() == null || p.opciones().size() < 2
				|| p.opciones().size() > LETRAS.length() || p.enunciado() == null
				|| p.enunciado().length() > MAXIMO_ENUNCIADO || p.enunciado().contains("![")) {
			return false;
		}
		boolean tabla = Arrays.stream(p.enunciado().split("\n")).anyMatch(l -> l.strip().startsWith("|"));
		return !tabla && p.opciones().stream().allMatch(o -> o.texto() != null && o.texto().length() <= MAXIMO_OPCION);
	}

	// --- Responder ---

	private void dudar(Llamada l, long chat, Enviada p) {
		if (p.fechaRespuesta() != null) {
			cliente.responderLlamada(l.id(), "Ya la has respondido");
			return;
		}
		jdbc.sql("UPDATE pregunta_bot SET dudosa = NOT dudosa WHERE id = ? AND fecha_respuesta IS NULL").param(p.id())
				.update();
		cliente.responderLlamada(l.id(), p.dudosa() ? "Quitada la marca «Dudo»" : "Marcada: dudas");
		if (p.mensajeId() != null) {
			intentar(() -> cliente.editarBotones(chat, p.mensajeId(), botonesPregunta(p.id(), p.opciones().size(),
					!p.dudosa())));
		}
	}

	private void responder(Llamada l, long chat, UsuarioBot u, Enviada p, Integer indice) {
		Instant ahora = reloj.instant();
		if (p.fechaRespuesta() != null) {
			cliente.responderLlamada(l.id(), "Ya la has respondido");
			return;
		}
		if (p.fechaEnvio().plus(CADUCIDAD).isBefore(ahora)) {
			cliente.responderLlamada(l.id(), "Ha caducado: pide otra con /repaso o /practicar");
			if (p.mensajeId() != null) {
				intentar(() -> cliente.editarBotones(chat, p.mensajeId(), List.of()));
			}
			return;
		}
		Long opcion = indice == null || indice >= p.opciones().size() ? null : p.opciones().get(indice);
		// Se reserva la respuesta antes de corregir: dos pulsaciones a la vez solo corrigen una
		int reservada = jdbc.sql("""
				UPDATE pregunta_bot SET fecha_respuesta = ?, opcion_id = ? WHERE id = ? AND fecha_respuesta IS NULL""")
				.params(utc(ahora), opcion, p.id()).update();
		if (reservada == 0) {
			cliente.responderLlamada(l.id(), "Ya la has respondido");
			return;
		}
		Duration tiempo = Duration.between(p.fechaEnvio(), ahora);
		Integer ms = tiempo.compareTo(TIEMPO_MAXIMO) <= 0 ? (int) tiempo.toMillis() : null;
		Correccion c;
		try {
			c = como(u, () -> practica.corregir(p.preguntaId(), p.versionId(), opcion, ms,
					p.modo() == Modo.REPASO ? "REPASO" : "ALEATORIA", p.dudosa(), CanalRespuesta.TELEGRAM));
		} catch (ErrorNegocio e) {
			jdbc.sql("UPDATE pregunta_bot SET fecha_respuesta = NULL, opcion_id = NULL WHERE id = ?").param(p.id()).update();
			cliente.responderLlamada(l.id(), recortar(e.getMessage(), 180));
			return;
		}
		boolean acierto = Boolean.TRUE.equals(c.correcta());
		cliente.responderLlamada(l.id(), acierto ? "✅ Correcta" : opcion == null ? "En blanco" : "❌ No es correcta");
		if (p.mensajeId() != null) {
			String texto = corregida(p, c, opcion);
			intentar(() -> cliente.editar(chat, p.mensajeId(), texto,
					List.of(List.of(Boton.llamada("▶️ Siguiente", PREFIJO + "s:" + p.id())))));
		}
	}

	private String corregida(Enviada p, Correccion c, Long elegida) {
		String enunciado = jdbc.sql("SELECT enunciado FROM pregunta_version WHERE id = ?").param(p.versionId())
				.query(String.class).single();
		Map<Long, String> textos = new LinkedHashMap<>();
		jdbc.sql("SELECT id, texto FROM opcion_respuesta WHERE pregunta_version_id = ?").param(p.versionId())
				.query(rs -> {
					textos.put(rs.getLong(1), rs.getString(2));
				});
		StringBuilder t = new StringBuilder(p.modo() == Modo.REPASO ? "📚 <b>Repaso</b>" : "🎲 <b>Práctica</b>")
				.append("\n\n<b>").append(html(enunciado)).append("</b>\n");
		for (int i = 0; i < p.opciones().size(); i++) {
			long id = p.opciones().get(i);
			String marca = id == c.opcionCorrectaId() ? "✅" : Long.valueOf(id).equals(elegida) ? "❌" : "▫️";
			t.append('\n').append(marca).append(' ').append(LETRAS.charAt(i)).append(") ")
					.append(html(textos.getOrDefault(id, "")));
		}
		boolean acierto = Boolean.TRUE.equals(c.correcta());
		t.append("\n\n").append(acierto ? "✅ <b>¡Correcta!</b>" : elegida == null ? "⚪ <b>En blanco</b>"
				: "❌ <b>No es correcta</b>");
		if (acierto && p.dudosa()) {
			t.append("\n🤔 Dudabas: no sube de caja y volverá a salir pronto.");
		}
		if (c.explicacion() != null && !c.explicacion().isBlank()) {
			t.append("\n\n").append(html(recortar(c.explicacion(), MAXIMO_EXPLICACION)));
		}
		for (FundamentoDto f : c.fundamentos() == null ? List.<FundamentoDto>of() : c.fundamentos()) {
			String nombre = html(String.join(", ", Stream.of(f.normaTitulo(), f.articulo())
					.filter(x -> x != null && !x.isBlank()).toList()));
			t.append("\n📖 ").append(f.url() != null && f.url().startsWith("https://")
					? "<a href=\"" + html(f.url()) + "\">" + nombre + "</a>" : nombre);
		}
		if (c.repaso() != null) {
			t.append("\n🔁 Vuelve a salir en ").append(c.repaso().intervaloDias())
					.append(c.repaso().intervaloDias() == 1 ? " día." : " días.");
		}
		return t.toString();
	}

	// --- Usuario del chat ---

	/**
	 * Usuario del chat con cuenta activa y la política aceptada; si no, explica qué hacer.
	 */
	private Optional<UsuarioBot> habilitado(long chat) {
		Optional<UsuarioBot> u = usuario(chat);
		if (u.isEmpty()) {
			cliente.enviar(chat, "Para practicar aquí necesitas una cuenta en la web. Entra en " + html(urlFrontend)
					+ "/entrar y pulsa <b>Entrar con Telegram</b>: tu cuenta quedará unida a este chat.", List.of());
			return Optional.empty();
		}
		if (!u.get().activo()) {
			cliente.enviar(chat, "Tu cuenta no está activa. Si crees que es un error, escríbenos desde la web.", List.of());
			return Optional.empty();
		}
		if (consentimiento.pendiente(u.get().id())) {
			cliente.enviar(chat, "Antes de practicar tienes que aceptar la política de privacidad y los términos de uso en "
					+ "la web: entra en " + html(urlFrontend) + " y acéptalos.", List.of());
			return Optional.empty();
		}
		return u;
	}

	Optional<UsuarioBot> usuario(long chat) {
		return jdbc.sql("""
				SELECT u.id, u.nick, e.codigo FROM usuario u JOIN cat_estado_usuario e ON e.id = u.estado_id
				 WHERE u.telegram_chat_id = ?""").param(chat)
				.query((rs, i) -> new UsuarioBot(rs.getLong(1), rs.getString(2), "ACTIVO".equals(rs.getString(3)),
						jdbc.sql("""
								SELECT r.codigo FROM usuario_rol ur JOIN cat_rol r ON r.id = ur.rol_id WHERE ur.usuario_id = ?""")
								.param(rs.getLong(1)).query(String.class).list()))
				.optional();
	}

	/** Límite de preguntas por hora: si se alcanza, avisa al usuario. */
	private boolean permitido(UsuarioBot u, long chat) {
		long ultimaHora = jdbc.sql("SELECT COUNT(*) FROM pregunta_bot WHERE usuario_id = ? AND fecha_envio > ?")
				.params(u.id(), utc(reloj.instant().minus(Duration.ofHours(1)))).query(Long.class).single();
		if (ultimaHora >= MAXIMO_POR_HORA) {
			cliente.enviar(chat, "Has llegado al límite de " + MAXIMO_POR_HORA + " preguntas por hora. Descansa un poco 🙂",
					List.of());
			return false;
		}
		return true;
	}

	private Optional<Enviada> enviada(long id, long chat) {
		return jdbc.sql("""
				SELECT id, usuario_id, mensaje_id, pregunta_id, pregunta_version_id, orden_opciones, modo, oposicion_id,
				       dudosa, fecha_envio, fecha_respuesta
				  FROM pregunta_bot WHERE id = ? AND chat_id = ?""").params(id, chat)
				.query((rs, i) -> {
					LocalDateTime respuesta = rs.getObject(11, LocalDateTime.class);
					return new Enviada(rs.getLong(1), rs.getLong(2), rs.getObject(3, Long.class), rs.getLong(4),
							rs.getLong(5), Arrays.stream(rs.getString(6).split(",")).map(Long::valueOf).toList(),
							Modo.valueOf(rs.getString(7)), rs.getObject(8, Long.class), rs.getBoolean(9),
							instante(rs.getObject(10, LocalDateTime.class)), respuesta == null ? null : instante(respuesta));
				}).optional();
	}

	// --- Utilidades ---

	private <T> T como(UsuarioBot u, Supplier<T> accion) {
		return ContextoUsuario.como(u.id(), u.nick(), u.roles(), accion);
	}

	/** Los fallos al editar un mensaje (p. ej. «message is not modified») no deben cortar la conversación. */
	private static void intentar(Runnable accion) {
		try {
			accion.run();
		} catch (RuntimeException e) {
			LOG.warn("No se ha podido editar el mensaje de Telegram: {}", e.getMessage());
		}
	}

	private static Integer indice(String s) {
		return s == null ? null : Integer.valueOf(s);
	}

	private static LocalDateTime utc(Instant i) {
		return LocalDateTime.ofInstant(i, ZoneOffset.UTC);
	}

	private static Instant instante(LocalDateTime t) {
		return t.toInstant(ZoneOffset.UTC);
	}

	static String recortar(String texto, int maximo) {
		return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1).stripTrailing() + "…";
	}

	static String html(String texto) {
		return texto == null ? "" : texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

	/** Las peticiones de sorteo admiten como mucho 50 preguntas a excluir: las últimas. */
	private static Set<Long> ultimas50(List<Long> ids) {
		return new LinkedHashSet<>(ids.subList(Math.max(0, ids.size() - 50), ids.size()));
	}
}
