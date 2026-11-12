package es.oposiciones.usuario;

import java.time.Clock;
import java.util.Collection;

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
	 * Registra el instante del último acceso (no genera revisión de auditoría).
	 *
	 * @param usuario usuario gestionado
	 */
	@Transactional
	public void registrarAcceso(Usuario usuario) {
		usuario.setUltimoAcceso(reloj.instant());
	}
}
