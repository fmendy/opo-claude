package es.oposiciones.portal;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * «Contacta con nosotros»: cualquiera (con o sin cuenta) deja un mensaje que llega a la
 * bandeja de la administración, que lo marca como atendido con una nota interna. Se guarda con
 * SQL y sin Envers: es un dato personal que se exporta y se borra con la cuenta.
 */
@Service
public class ServicioContacto {

	/**
	 * @param nombre  nombre (opcional)
	 * @param email   email para responder (opcional)
	 * @param asunto  asunto
	 * @param mensaje texto
	 */
	public record PeticionContacto(@Size(max = 200) String nombre, @Email @Size(max = 254) String email,
			@NotBlank @Size(max = 200) String asunto, @NotBlank @Size(min = 10, max = 5000) String mensaje) {
	}

	/**
	 * @param nota nota interna (opcional)
	 */
	public record PeticionAtencion(@Size(max = 1000) String nota) {
	}

	/**
	 * Mensaje visto por la administración.
	 *
	 * @param id            id
	 * @param usuarioId     usuario que lo envió con sesión
	 * @param nick          su nick
	 * @param nombre        nombre indicado
	 * @param email         email indicado
	 * @param asunto        asunto
	 * @param mensaje       texto
	 * @param atendido      si ya se atendió
	 * @param nota          nota interna
	 * @param fechaCreacion fecha del mensaje
	 * @param fechaAtencion fecha en que se atendió
	 */
	public record MensajeContactoDto(long id, Long usuarioId, String nick, String nombre, String email, String asunto,
			String mensaje, boolean atendido, String nota, Instant fechaCreacion, Instant fechaAtencion) {
	}

	private final JdbcClient jdbc;
	private final Clock reloj;

	/**
	 * @param jdbc  sentencias
	 * @param reloj reloj UTC
	 */
	public ServicioContacto(JdbcClient jdbc, Clock reloj) {
		this.jdbc = jdbc;
		this.reloj = reloj;
	}

	/**
	 * Formulario público (limitado por IP o usuario).
	 *
	 * @param p mensaje
	 * @return número del mensaje
	 */
	@Transactional
	public long enviar(PeticionContacto p) {
		Long usuario = UsuarioActual.idOrNull();
		String email = p.email() == null || p.email().isBlank() ? null : p.email().strip();
		if (usuario == null && email == null) {
			throw ErrorNegocio.reglaIncumplida("email-obligatorio", "Sin sesión, indica un email para poder responderte.");
		}
		var claves = new org.springframework.jdbc.support.GeneratedKeyHolder();
		jdbc.sql("INSERT INTO mensaje_contacto (usuario_id, nombre, email, asunto, mensaje, fecha_creacion) VALUES (?, ?, ?, ?, ?, ?)")
				.params(usuario, opcional(p.nombre(), "nombre"), email, TextoSeguro.exigir(p.asunto(), "asunto").strip(),
						TextoSeguro.exigir(p.mensaje(), "mensaje").strip(), Timestamp.from(reloj.instant()))
				.update(claves);
		return claves.getKey().longValue();
	}

	/**
	 * @param atendidos si se listan los atendidos (por defecto, los pendientes)
	 * @param pagina    página (desde 0)
	 * @param tamano    tamaño (1 a 100)
	 * @return mensajes, los más recientes primero
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Pagina<MensajeContactoDto> listar(boolean atendidos, int pagina, int tamano) {
		int t = Math.clamp(tamano, 1, 100);
		int pag = Math.max(0, pagina);
		long total = jdbc.sql("SELECT COUNT(*) FROM mensaje_contacto WHERE atendido = ?").param(atendidos).query(Long.class).single();
		List<MensajeContactoDto> filas = jdbc.sql("SELECT m.id, m.usuario_id, u.nick, m.nombre, m.email, m.asunto, m.mensaje,"
				+ " m.atendido, m.nota, m.fecha_creacion, m.fecha_atencion FROM mensaje_contacto m"
				+ " LEFT JOIN usuario u ON u.id = m.usuario_id WHERE m.atendido = ?"
				+ " ORDER BY m.fecha_creacion DESC, m.id DESC LIMIT ? OFFSET ?")
				.params(atendidos, t, pag * t)
				.query((rs, i) -> new MensajeContactoDto(rs.getLong(1), (Long) rs.getObject(2, Long.class), rs.getString(3),
						rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7), rs.getBoolean(8), rs.getString(9),
						rs.getTimestamp(10).toInstant(), rs.getTimestamp(11) == null ? null : rs.getTimestamp(11).toInstant()))
				.list();
		return new Pagina<>(filas, pag, t, total, (int) ((total + t - 1) / t));
	}

	/**
	 * @param id mensaje pendiente
	 * @param p  nota interna
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void atender(long id, PeticionAtencion p) {
		Boolean atendido = jdbc.sql("SELECT atendido FROM mensaje_contacto WHERE id = ? FOR UPDATE").param(id)
				.query(Boolean.class).optional().orElseThrow(() -> ErrorNegocio.noEncontrado("mensaje", id));
		if (atendido) {
			throw ErrorNegocio.reglaIncumplida("mensaje-atendido", "Ese mensaje ya está atendido.");
		}
		jdbc.sql("UPDATE mensaje_contacto SET atendido = 1, nota = ?, atendido_por = ?, fecha_atencion = ? WHERE id = ?")
				.params(opcional(p == null ? null : p.nota(), "nota"), UsuarioActual.id(), Timestamp.from(reloj.instant()), id)
				.update();
	}

	private static String opcional(String texto, String campo) {
		return texto == null || texto.isBlank() ? null : TextoSeguro.exigir(texto, campo).strip();
	}
}
