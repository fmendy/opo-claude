package es.oposiciones.usuario.acceso;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.Tokens;
import es.oposiciones.usuario.ServicioUsuario;
import es.oposiciones.usuario.Usuario;
import es.oposiciones.usuario.UsuarioRepositorio;
import es.oposiciones.usuario.acceso.ServicioAcceso.ParTokens;

/**
 * Acceso por Telegram (plan §8), independiente de cómo lleguen los mensajes del bot
 * (sondeo o webhook):
 *
 * <ol>
 * <li>La web pide un token de vinculación de 5 minutos ({@link #iniciar}).</li>
 * <li>El usuario abre el bot con ese token ({@link #abrirBot}): se busca o crea el usuario
 * por su {@code chat_id} y el bot le envía un enlace de acceso de un solo uso.</li>
 * <li>Si además confirma en el bot que es él ({@link #confirmar}), la web que pidió el
 * token, que va consultando {@link #estado}, recibe la sesión sin abrir el enlace.</li>
 * </ol>
 *
 * <p>La confirmación explícita evita que alguien envíe a otra persona un enlace al bot
 * generado por él y se quede con su sesión al sondear.</p>
 */
@Service
public class ServicioAccesoTelegram {

	/** Vida del token de vinculación (plan §10). */
	static final Duration DURACION_VINCULACION = Duration.ofMinutes(5);

	private static final SecureRandom ALEATORIO = new SecureRandom();

	/**
	 * @param token  token en claro (va en {@code t.me/<bot>?start=<token>})
	 * @param caduca instante de caducidad
	 */
	public record Vinculacion(String token, Instant caduca) {
	}

	/** Situación de una vinculación vista desde la web. */
	public enum EstadoVinculacion {
		/** Aún no se ha abierto el bot. */
		PENDIENTE,
		/** El bot ya identificó al usuario; falta que confirme. */
		ESPERANDO_CONFIRMACION,
		/** Confirmada: se entrega la sesión (una sola vez). */
		CONFIRMADA,
		/** Caducada, usada o inexistente. */
		CADUCADA
	}

	/**
	 * @param estado estado
	 * @param sesion tokens de sesión, solo en CONFIRMADA
	 */
	public record Estado(EstadoVinculacion estado, ParTokens sesion) {
	}

	/**
	 * Datos del chat de Telegram.
	 *
	 * @param chatId id del chat privado
	 * @param alias  alias (@usuario) si tiene
	 * @param nombre nombre visible
	 */
	public record DatosChat(long chatId, String alias, String nombre) {
	}

	/**
	 * Resultado de abrir el bot con un token.
	 *
	 * @param nick           nick del usuario
	 * @param vinculacionId  id de la vinculación (para el botón de confirmar)
	 * @param urlEnlace      enlace de acceso de un solo uso a la web
	 * @param nuevo          si la cuenta se acaba de crear
	 */
	public record AperturaBot(String nick, long vinculacionId, String urlEnlace, boolean nuevo) {
	}

	private final TokenAccesoRepositorio tokens;
	private final UsuarioRepositorio usuarios;
	private final ServicioUsuario servicioUsuario;
	private final ServicioAcceso acceso;
	private final Clock reloj;

	/**
	 * @param tokens          tokens de un solo uso
	 * @param usuarios        repositorio de usuarios
	 * @param servicioUsuario alta de usuarios
	 * @param acceso          enlaces y sesiones
	 * @param reloj           reloj UTC
	 */
	public ServicioAccesoTelegram(TokenAccesoRepositorio tokens, UsuarioRepositorio usuarios,
			ServicioUsuario servicioUsuario, ServicioAcceso acceso, Clock reloj) {
		this.tokens = tokens;
		this.usuarios = usuarios;
		this.servicioUsuario = servicioUsuario;
		this.acceso = acceso;
		this.reloj = reloj;
	}

	/**
	 * @param ip IP que lo pide
	 * @return token de vinculación de 5 minutos
	 */
	@Transactional
	public Vinculacion iniciar(String ip) {
		String token = Tokens.generar();
		Instant caduca = reloj.instant().plus(DURACION_VINCULACION);
		tokens.save(new TokenAcceso(null, TipoToken.VINCULACION_TELEGRAM, Tokens.hash(token), caduca, ip));
		return new Vinculacion(token, caduca);
	}

	/**
	 * Consulta de la web. Al ver la vinculación confirmada la consume y entrega la sesión.
	 *
	 * @param token         token en claro
	 * @param agenteUsuario User-Agent
	 * @return estado (y sesión si está confirmada)
	 */
	@Transactional
	public Estado estado(String token, String agenteUsuario) {
		Instant ahora = reloj.instant();
		Optional<TokenAcceso> t = tokens.findByHashTokenAndTipoId(Tokens.hash(token), TipoToken.VINCULACION_TELEGRAM.id());
		if (t.isEmpty() || t.get().isUsado() || t.get().getFechaExpiracion().isBefore(ahora)) {
			return new Estado(EstadoVinculacion.CADUCADA, null);
		}
		TokenAcceso v = t.get();
		if (v.getUsuarioId() == null) {
			return new Estado(EstadoVinculacion.PENDIENTE, null);
		}
		if (v.getFechaConfirmacion() == null) {
			return new Estado(EstadoVinculacion.ESPERANDO_CONFIRMACION, null);
		}
		Usuario usuario = servicioUsuario.obtener(v.getUsuarioId());
		// Atómico: si dos consultas llegan a la vez, solo una recibe la sesión
		if (!usuario.estaActivo() || tokens.marcarUsado(v.getId(), ahora) != 1) {
			return new Estado(EstadoVinculacion.CADUCADA, null);
		}
		return new Estado(EstadoVinculacion.CONFIRMADA, acceso.abrirSesion(usuario, agenteUsuario));
	}

	/**
	 * El usuario abre el bot con {@code /start <token>}.
	 *
	 * @param token token de vinculación en claro
	 * @param chat  datos del chat
	 * @return datos para la respuesta del bot
	 * @throws ErrorNegocio {@code vinculacion-caducada} o {@code cuenta-inactiva}
	 */
	@Transactional
	public AperturaBot abrirBot(String token, DatosChat chat) {
		Instant ahora = reloj.instant();
		TokenAcceso v = tokens.findByHashTokenAndTipoId(Tokens.hash(token), TipoToken.VINCULACION_TELEGRAM.id())
				.filter(t -> !t.isUsado() && !t.getFechaExpiracion().isBefore(ahora))
				.orElseThrow(ServicioAccesoTelegram::caducada);
		boolean nuevo = usuarios.findByTelegramChatId(chat.chatId()).isEmpty();
		Usuario usuario = usuarioDelChat(chat);
		if (!usuario.estaActivo()) {
			throw new ErrorNegocio(HttpStatus.FORBIDDEN, "cuenta-inactiva", "Tu cuenta no está activa.");
		}
		// Un token ya abierto por otro chat no se puede reutilizar
		if (v.getUsuarioId() != null && !v.getUsuarioId().equals(usuario.getId())) {
			throw caducada();
		}
		v.vincular(usuario.getId());
		String enlace = acceso.urlEnlace(acceso.emitirEnlace(usuario.getId(), null));
		return new AperturaBot(usuario.getNick(), v.getId(), enlace, nuevo);
	}

	/**
	 * El usuario pulsa «Sí, soy yo» en el bot.
	 *
	 * @param vinculacionId vinculación
	 * @param chatId        chat que confirma
	 * @return nick del usuario
	 * @throws ErrorNegocio {@code vinculacion-caducada}
	 */
	@Transactional
	public String confirmar(long vinculacionId, long chatId) {
		Instant ahora = reloj.instant();
		Usuario usuario = usuarios.findByTelegramChatId(chatId).orElseThrow(ServicioAccesoTelegram::caducada);
		TokenAcceso v = tokens.findById(vinculacionId)
				.filter(t -> t.getTipoId() == TipoToken.VINCULACION_TELEGRAM.id())
				.filter(t -> usuario.getId().equals(t.getUsuarioId()))
				.filter(t -> !t.isUsado() && t.getFechaConfirmacion() == null && !t.getFechaExpiracion().isBefore(ahora))
				.orElseThrow(ServicioAccesoTelegram::caducada);
		v.confirmar(ahora);
		return usuario.getNick();
	}

	/**
	 * @param chatId chat
	 * @return nick del usuario vinculado a ese chat, si lo hay
	 */
	@Transactional(readOnly = true)
	public Optional<String> nickDelChat(long chatId) {
		return usuarios.findByTelegramChatId(chatId).map(Usuario::getNick);
	}

	private Usuario usuarioDelChat(DatosChat chat) {
		String alias = chat.alias() == null ? null : chat.alias().substring(0, Math.min(64, chat.alias().length()));
		Optional<Usuario> existente = usuarios.findByTelegramChatId(chat.chatId());
		if (existente.isPresent()) {
			existente.get().setAliasTelegram(alias);
			return existente.get();
		}
		Usuario u = servicioUsuario.obtenerOCrear(nickLibre(alias != null ? alias : chat.nombre()), List.of(CodigoRol.OPOSITOR));
		u.setTelegramChatId(chat.chatId());
		u.setAliasTelegram(alias);
		return usuarios.saveAndFlush(u);
	}

	/** Nick a partir del alias o el nombre, en minúsculas y sin símbolos, que no exista ya. */
	private String nickLibre(String base) {
		String limpio = base == null ? "" : Normalizer.normalize(base, Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
		if (limpio.length() < 3) {
			limpio = "opositor";
		}
		limpio = limpio.substring(0, Math.min(limpio.length(), 30));
		String nick = limpio;
		while (usuarios.findByNick(nick).isPresent()) {
			nick = limpio + "-" + (1000 + ALEATORIO.nextInt(9000));
		}
		return nick;
	}

	private static ErrorNegocio caducada() {
		return ErrorNegocio.reglaIncumplida("vinculacion-caducada",
				"El enlace ha caducado o ya se ha usado. Vuelve a la web y pulsa «Entrar con Telegram».");
	}
}
