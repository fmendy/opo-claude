package es.oposiciones.usuario;

import java.time.Clock;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.CodigoEstadoUsuario;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.catalogo.EstadoUsuarioRepositorio;
import es.oposiciones.catalogo.RolRepositorio;
import es.oposiciones.comun.error.ErrorNegocio;

/**
 * Alta y consulta de usuarios.
 */
@Service
public class ServicioUsuario {

	private final UsuarioRepositorio usuarios;
	private final EstadoUsuarioRepositorio estados;
	private final RolRepositorio roles;
	private final Clock reloj;

	/**
	 * @param usuarios repositorio de usuarios
	 * @param estados  repositorio de estados
	 * @param roles    repositorio de roles
	 * @param reloj    reloj UTC
	 */
	public ServicioUsuario(UsuarioRepositorio usuarios, EstadoUsuarioRepositorio estados, RolRepositorio roles,
			Clock reloj) {
		this.usuarios = usuarios;
		this.estados = estados;
		this.roles = roles;
		this.reloj = reloj;
	}

	/**
	 * Devuelve el usuario con ese nick o lo crea activo; en ambos casos se asegura de que
	 * tenga los roles indicados (nunca quita roles).
	 *
	 * @param nick       nick del usuario
	 * @param rolesNuevos roles que debe tener
	 * @return usuario persistido
	 */
	@Transactional
	public Usuario obtenerOCrear(String nick, Collection<CodigoRol> rolesNuevos) {
		Usuario usuario = usuarios.findByNick(nick).orElseGet(() -> usuarios
				.save(new Usuario(nick, estados.getReferenceById(CodigoEstadoUsuario.ACTIVO.id()))));
		rolesNuevos.forEach(r -> usuario.getRoles().add(roles.getReferenceById(r.id())));
		return usuario;
	}

	/**
	 * @param id id del usuario
	 * @return usuario
	 */
	@Transactional(readOnly = true)
	public Usuario obtener(long id) {
		return usuarios.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("usuario", id));
	}

	/**
	 * @param nick nick exacto
	 * @return usuario con ese nick
	 * @throws ErrorNegocio 404 si no existe
	 */
	@Transactional(readOnly = true)
	public Usuario obtenerPorNick(String nick) {
		return usuarios.findByNick(nick.strip()).orElseThrow(() -> ErrorNegocio.noEncontrado("usuario", nick));
	}

	/**
	 * @param ids ids de usuario
	 * @return nick de cada uno
	 */
	@Transactional(readOnly = true)
	public Map<Long, String> nicks(Collection<Long> ids) {
		Map<Long, String> resultado = new HashMap<>();
		usuarios.findAllById(ids).forEach(u -> resultado.put(u.getId(), u.getNick()));
		return resultado;
	}

	/**
	 * Da o quita un rol (cambio auditado en el historial del usuario). No hace nada si ya
	 * estaba así.
	 *
	 * @param usuarioId usuario
	 * @param rol       rol
	 * @param tener     si debe tenerlo
	 */
	@Transactional
	public void cambiarRol(long usuarioId, CodigoRol rol, boolean tener) {
		Usuario u = obtener(usuarioId);
		boolean tiene = u.getRoles().stream().anyMatch(r -> r.getId() == rol.id());
		if (tener && !tiene) {
			u.getRoles().add(roles.getReferenceById(rol.id()));
		} else if (!tener && tiene) {
			u.getRoles().removeIf(r -> r.getId() == rol.id());
		}
	}

	/**
	 * Derecho de supresión: deja la cuenta anonimizada (no puede volver a entrar) sin borrar la
	 * fila, a la que apuntan la auditoría y otros registros. El cambio queda en su historial;
	 * {@code ServicioBajaCuenta} limpia después las revisiones anteriores.
	 *
	 * @param usuarioId usuario
	 * @return nick anónimo asignado
	 */
	@Transactional
	public String anonimizar(long usuarioId) {
		Usuario u = obtener(usuarioId);
		String anonimo = "anonimo-" + usuarioId;
		u.setNick(anonimo);
		u.setEmail(null);
		u.setAliasTelegram(null);
		u.setTelegramChatId(null);
		u.setHashPassword(null);
		u.setEmailVerificado(false);
		u.setEstado(estados.getReferenceById(CodigoEstadoUsuario.ANONIMIZADO.id()));
		u.getRoles().clear();
		usuarios.saveAndFlush(u);
		return anonimo;
	}

	/**
	 * Registra el instante del último acceso (no genera revisión de auditoría).
	 *
	 * @param usuario usuario gestionado
	 */
	@Transactional
	public void registrarAcceso(Usuario usuario) {
		usuario.setUltimoAcceso(reloj.instant());
	}
}
