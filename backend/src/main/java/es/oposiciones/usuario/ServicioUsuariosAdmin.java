package es.oposiciones.usuario;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.CodigoEstadoUsuario;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.catalogo.EstadoUsuarioRepositorio;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;

/**
 * Consulta de usuarios y suspensión de cuentas desde la administración. Un usuario suspendido no
 * puede entrar ni renovar su sesión (lo comprueban el acceso y el refresco); además se revocan sus
 * tokens de refresco, así que su sesión acaba cuando caduca el token de acceso (15 minutos como
 * mucho). El cambio de estado queda en el historial de auditoría del usuario.
 */
@Service
public class ServicioUsuariosAdmin {

	/** Usuarios creados por la migración (sistema y usuario genérico de las cuentas borradas). */
	private static final long ULTIMO_USUARIO_RESERVADO = 2;

	/**
	 * Usuario visto por la administración.
	 *
	 * @param id            id
	 * @param nick          nick
	 * @param estado        ACTIVO, SUSPENDIDO o ANONIMIZADO
	 * @param roles         códigos de rol
	 * @param telegram      si tiene Telegram vinculado
	 * @param ultimoAcceso  último acceso
	 * @param fechaCreacion alta
	 * @param version       versión para la concurrencia optimista
	 */
	public record UsuarioAdminDto(long id, String nick, String estado, List<String> roles, boolean telegram,
			Instant ultimoAcceso, Instant fechaCreacion, long version) {
	}

	private final UsuarioRepositorio usuarios;
	private final EstadoUsuarioRepositorio estados;
	private final JdbcClient jdbc;

	/**
	 * @param usuarios repositorio de usuarios
	 * @param estados  estados de cuenta
	 * @param jdbc     sentencias
	 */
	public ServicioUsuariosAdmin(UsuarioRepositorio usuarios, EstadoUsuarioRepositorio estados, JdbcClient jdbc) {
		this.usuarios = usuarios;
		this.estados = estados;
		this.jdbc = jdbc;
	}

	/**
	 * @param texto  parte del nick (opcional)
	 * @param estado código de estado (opcional)
	 * @param pagina página (desde 0)
	 * @param tamano tamaño (1 a 100)
	 * @return usuarios por nick, sin los reservados del sistema
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Pagina<UsuarioAdminDto> listar(String texto, String estado, int pagina, int tamano) {
		int t = Math.clamp(tamano, 1, 100);
		int pag = Math.max(0, pagina);
		String patron = texto == null || texto.isBlank() ? "%" : "%" + texto.strip().replace("\\", "\\\\")
				.replace("%", "\\%").replace("_", "\\_") + "%";
		String codigo = estado == null || estado.isBlank() ? null : estado.strip();
		String filtro = " FROM usuario u JOIN cat_estado_usuario e ON e.id = u.estado_id"
				+ " WHERE u.id > ? AND u.nick LIKE ? AND (? IS NULL OR e.codigo = ?)";
		long total = jdbc.sql("SELECT COUNT(*)" + filtro).params(ULTIMO_USUARIO_RESERVADO, patron, codigo, codigo)
				.query(Long.class).single();
		List<UsuarioAdminDto> filas = jdbc.sql("SELECT u.id, u.nick, e.codigo,"
				+ " (SELECT GROUP_CONCAT(r.codigo ORDER BY r.orden) FROM usuario_rol ur JOIN cat_rol r ON r.id = ur.rol_id"
				+ " WHERE ur.usuario_id = u.id), u.telegram_chat_id IS NOT NULL, u.ultimo_acceso, u.fecha_creacion, u.version"
				+ filtro + " ORDER BY u.nick LIMIT ? OFFSET ?")
				.params(ULTIMO_USUARIO_RESERVADO, patron, codigo, codigo, t, pag * t)
				.query((rs, i) -> new UsuarioAdminDto(rs.getLong(1), rs.getString(2), rs.getString(3),
						rs.getString(4) == null ? List.of() : Arrays.asList(rs.getString(4).split(",")), rs.getBoolean(5),
						rs.getTimestamp(6) == null ? null : rs.getTimestamp(6).toInstant(),
						rs.getTimestamp(7).toInstant(), rs.getLong(8)))
				.list();
		return new Pagina<>(filas, pag, t, total, (int) ((total + t - 1) / t));
	}

	/**
	 * Suspende o reactiva una cuenta. No se puede suspender uno mismo, ni a otro administrador, ni
	 * una cuenta anonimizada o reservada del sistema.
	 *
	 * @param id         usuario
	 * @param suspendido estado deseado
	 * @param version    versión leída
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void cambiarSuspension(long id, boolean suspendido, Long version) {
		Usuario u = usuarios.findById(id).filter(x -> x.getId() > ULTIMO_USUARIO_RESERVADO)
				.orElseThrow(() -> ErrorNegocio.noEncontrado("usuario", id));
		if (version == null) {
			throw ErrorNegocio.reglaIncumplida("version-obligatoria",
					"Indica la versión que has leído para modificar el registro.");
		}
		if (!version.equals(u.getVersion())) {
			throw ErrorNegocio.versionObsoleta();
		}
		long actual = u.getEstado().getId();
		if (actual == CodigoEstadoUsuario.ANONIMIZADO.id()) {
			throw ErrorNegocio.reglaIncumplida("usuario-anonimizado", "Esa cuenta se dio de baja y ya no existe.");
		}
		if (suspendido && u.getId().equals(UsuarioActual.id())) {
			throw ErrorNegocio.reglaIncumplida("suspenderse-a-si-mismo", "No puedes suspender tu propia cuenta.");
		}
		if (suspendido && u.codigosRol().contains(CodigoRol.ADMINISTRADOR.name())) {
			throw ErrorNegocio.reglaIncumplida("suspender-administrador",
					"Un administrador no se puede suspender desde la aplicación.");
		}
		CodigoEstadoUsuario nuevo = suspendido ? CodigoEstadoUsuario.SUSPENDIDO : CodigoEstadoUsuario.ACTIVO;
		if (actual == nuevo.id()) {
			return;
		}
		u.setEstado(estados.getReferenceById(nuevo.id()));
		usuarios.saveAndFlush(u);
		if (suspendido) {
			jdbc.sql("UPDATE token_refresco SET revocado = 1 WHERE usuario_id = ? AND revocado = 0").param(id).update();
		}
	}
}
