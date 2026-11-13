package es.oposiciones.empresa;

import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.empresa.CatalogosEmpresa.EstadoEmpresa;
import es.oposiciones.empresa.CatalogosEmpresa.RolEmpresa;
import es.oposiciones.empresa.EmpresaDtos.EmpresaDto;
import es.oposiciones.empresa.EmpresaDtos.Miembro;
import es.oposiciones.empresa.EmpresaDtos.PeticionEmpresa;
import es.oposiciones.usuario.ServicioUsuario;
import es.oposiciones.usuario.Usuario;

/**
 * Registro y verificación de empresas (plan §2 y §5).
 *
 * <p>Cualquier usuario registrado puede solicitar el alta de su empresa, que queda pendiente
 * de verificación y lo hace propietario. Un administrador la verifica, la rechaza con motivo
 * (el propietario puede corregirla y vuelve a quedar pendiente) o la suspende. El rol
 * EMPRESA de cada miembro se sincroniza con esos cambios: lo tiene quien pertenece a alguna
 * empresa verificada. Los permisos dentro de la empresa se comprueban siempre contra la
 * pertenencia guardada, no contra el rol del token, que puede tener hasta 15 minutos.</p>
 */
@Service
public class ServicioEmpresa {

	/** Estados en los que el identificador fiscal queda reservado. */
	private static final Set<EstadoEmpresa> RESERVAN_IDENTIFICADOR = EnumSet.of(EstadoEmpresa.PENDIENTE_VERIFICACION,
			EstadoEmpresa.VERIFICADA, EstadoEmpresa.SUSPENDIDA);
	private static final String ADMINISTRADOR = "ADMINISTRADOR";

	private final EmpresaRepositorio empresas;
	private final MiembroEmpresaRepositorio miembros;
	private final ServicioUsuario usuarios;
	private final Clock reloj;

	/**
	 * @param empresas  repositorio de empresas
	 * @param miembros  repositorio de miembros
	 * @param usuarios  servicio de usuarios (roles y nicks)
	 * @param reloj     reloj UTC
	 */
	public ServicioEmpresa(EmpresaRepositorio empresas, MiembroEmpresaRepositorio miembros, ServicioUsuario usuarios,
			Clock reloj) {
		this.empresas = empresas;
		this.miembros = miembros;
		this.usuarios = usuarios;
		this.reloj = reloj;
	}

	/**
	 * Solicita el alta de una empresa; el usuario queda como propietario.
	 *
	 * @param peticion datos
	 * @return empresa pendiente de verificación
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public EmpresaDto solicitar(PeticionEmpresa peticion) {
		long usuarioId = UsuarioActual.id();
		boolean pendiente = miembros.findByUsuarioId(usuarioId).stream()
				.filter(m -> m.getRol() == RolEmpresa.PROPIETARIO)
				.map(m -> empresas.findById(m.getEmpresaId()))
				.anyMatch(e -> e.isPresent() && e.get().getEstado() == EstadoEmpresa.PENDIENTE_VERIFICACION);
		if (pendiente) {
			throw ErrorNegocio.reglaIncumplida("solicitud-pendiente",
					"Ya tienes una empresa pendiente de verificación. Espera a que la revisemos.");
		}
		String identificador = identificadorLibre(peticion.identificadorFiscal(), -1);
		Empresa e = empresas.saveAndFlush(new Empresa(nombre(peticion), identificador, descripcion(peticion)));
		miembros.saveAndFlush(new MiembroEmpresa(e.getId(), usuarioId, RolEmpresa.PROPIETARIO));
		return aDto(e, RolEmpresa.PROPIETARIO);
	}

	/**
	 * @return empresas a las que pertenece el usuario, con su rol
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<EmpresaDto> mias() {
		Map<Long, RolEmpresa> roles = new java.util.HashMap<>();
		miembros.findByUsuarioId(UsuarioActual.id()).forEach(m -> roles.put(m.getEmpresaId(), m.getRol()));
		return empresas.findByIdInOrderByNombre(roles.keySet()).stream().map(e -> aDto(e, roles.get(e.getId()))).toList();
	}

	/**
	 * @param id id
	 * @return empresa, si el usuario es miembro o administrador (si no, 404)
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public EmpresaDto obtener(long id) {
		Empresa e = buscar(id);
		RolEmpresa rol = rolDe(id);
		if (rol == null && !UsuarioActual.tieneRol(ADMINISTRADOR)) {
			throw ErrorNegocio.noEncontrado("empresa", id);
		}
		return aDto(e, rol);
	}

	/**
	 * El propietario corrige los datos. Una empresa rechazada vuelve a quedar pendiente; el
	 * identificador fiscal de una verificada o suspendida no se puede cambiar.
	 *
	 * @param id       id
	 * @param peticion datos con la versión leída
	 * @return empresa modificada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public EmpresaDto modificar(long id, PeticionEmpresa peticion) {
		Empresa e = exigirRol(id, RolEmpresa.PROPIETARIO);
		e.comprobarVersion(peticion.version());
		String identificador = IdentificadorFiscal.exigir(peticion.identificadorFiscal());
		if (!identificador.equals(e.getIdentificadorFiscal())) {
			if (e.getEstado() == EstadoEmpresa.VERIFICADA || e.getEstado() == EstadoEmpresa.SUSPENDIDA) {
				throw ErrorNegocio.reglaIncumplida("identificador-no-modificable",
						"El NIF o CIF de una empresa verificada no se puede cambiar. Escríbenos si es un error.");
			}
			e.setIdentificadorFiscal(identificadorLibre(identificador, id));
		}
		e.setNombre(nombre(peticion));
		e.setDescripcion(descripcion(peticion));
		if (e.getEstado() == EstadoEmpresa.RECHAZADA) {
			e.setEstado(EstadoEmpresa.PENDIENTE_VERIFICACION);
			e.setMotivoEstado(null);
		}
		return aDto(empresas.saveAndFlush(e), RolEmpresa.PROPIETARIO);
	}

	/**
	 * El propietario añade un gestor por su nick. Solo en empresas verificadas.
	 *
	 * @param id   empresa
	 * @param nick nick del nuevo gestor
	 * @return empresa con sus miembros
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public EmpresaDto anadirGestor(long id, String nick) {
		Empresa e = exigirRol(id, RolEmpresa.PROPIETARIO);
		if (!e.estaVerificada()) {
			throw ErrorNegocio.reglaIncumplida("empresa-no-verificada",
					"Podrás añadir gestores cuando la empresa esté verificada.");
		}
		Usuario u = usuarios.obtenerPorNick(nick);
		if (miembros.findByEmpresaIdAndUsuarioId(id, u.getId()).isPresent()) {
			throw ErrorNegocio.reglaIncumplida("ya-es-miembro", "Ese usuario ya pertenece a la empresa.");
		}
		miembros.saveAndFlush(new MiembroEmpresa(id, u.getId(), RolEmpresa.GESTOR));
		sincronizarRol(u.getId());
		return aDto(e, RolEmpresa.PROPIETARIO);
	}

	/**
	 * Baja de un gestor: la da el propietario o el propio gestor. El propietario no se puede
	 * quitar.
	 *
	 * @param id        empresa
	 * @param usuarioId gestor que sale
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void quitarMiembro(long id, long usuarioId) {
		Empresa e = buscar(id);
		RolEmpresa miRol = rolDe(id);
		boolean propio = usuarioId == UsuarioActual.id();
		if (miRol == null || (miRol != RolEmpresa.PROPIETARIO && !propio)) {
			throw ErrorNegocio.noEncontrado("empresa", id);
		}
		MiembroEmpresa m = miembros.findByEmpresaIdAndUsuarioId(e.getId(), usuarioId)
				.orElseThrow(() -> ErrorNegocio.noEncontrado("miembro", usuarioId));
		if (m.getRol() == RolEmpresa.PROPIETARIO) {
			throw ErrorNegocio.reglaIncumplida("propietario-no-se-quita",
					"El propietario no puede salir de su empresa.");
		}
		miembros.delete(m);
		miembros.flush();
		sincronizarRol(usuarioId);
	}

	/**
	 * @param estado   estado (opcional)
	 * @param pageable paginación
	 * @return empresas para el administrador
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Pagina<EmpresaDto> listar(EstadoEmpresa estado, Pageable pageable) {
		var pagina = estado == null ? empresas.findAllBy(pageable) : empresas.findByEstado(estado, pageable);
		return Pagina.de(pagina, e -> aDto(e, null));
	}

	/**
	 * Verifica una empresa pendiente o reactiva una suspendida.
	 *
	 * @param id id
	 * @return empresa verificada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public EmpresaDto verificar(long id) {
		Empresa e = buscar(id);
		exigirEstado(e, EstadoEmpresa.PENDIENTE_VERIFICACION, EstadoEmpresa.SUSPENDIDA);
		if (e.getFechaVerificacion() == null) {
			e.setVerificadaPor(UsuarioActual.id());
			e.setFechaVerificacion(reloj.instant());
		}
		return cambiarEstado(e, EstadoEmpresa.VERIFICADA, null);
	}

	/**
	 * @param id     id de una empresa pendiente
	 * @param motivo motivo que verá el propietario
	 * @return empresa rechazada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public EmpresaDto rechazar(long id, String motivo) {
		Empresa e = buscar(id);
		exigirEstado(e, EstadoEmpresa.PENDIENTE_VERIFICACION);
		return cambiarEstado(e, EstadoEmpresa.RECHAZADA, motivo);
	}

	/**
	 * @param id     id de una empresa verificada
	 * @param motivo motivo que verá el propietario
	 * @return empresa suspendida (sus miembros pierden el rol EMPRESA)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public EmpresaDto suspender(long id, String motivo) {
		Empresa e = buscar(id);
		exigirEstado(e, EstadoEmpresa.VERIFICADA);
		return cambiarEstado(e, EstadoEmpresa.SUSPENDIDA, motivo);
	}

	/**
	 * Para otros módulos (grupos, preguntas de empresa): exige que el usuario actual sea
	 * miembro de una empresa verificada.
	 *
	 * @param id id de la empresa
	 * @return la empresa
	 * @throws ErrorNegocio 404 si no es miembro; 422 {@code empresa-no-verificada} si no está verificada
	 */
	@Transactional(readOnly = true)
	public Empresa exigirMiembroVerificada(long id) {
		Empresa e = buscar(id);
		if (rolDe(id) == null) {
			throw ErrorNegocio.noEncontrado("empresa", id);
		}
		if (!e.estaVerificada()) {
			throw ErrorNegocio.reglaIncumplida("empresa-no-verificada", "La empresa no está verificada.");
		}
		return e;
	}

	private EmpresaDto cambiarEstado(Empresa e, EstadoEmpresa estado, String motivo) {
		e.setEstado(estado);
		e.setMotivoEstado(motivo == null ? null : TextoSeguro.exigir(motivo, "motivo"));
		empresas.saveAndFlush(e);
		miembros.findByEmpresaIdOrderByFechaCreacion(e.getId()).forEach(m -> sincronizarRol(m.getUsuarioId()));
		return aDto(e, rolDe(e.getId()));
	}

	/** El usuario tiene el rol EMPRESA si y solo si pertenece a alguna empresa verificada. */
	private void sincronizarRol(long usuarioId) {
		usuarios.cambiarRol(usuarioId, CodigoRol.EMPRESA, miembros.perteneceAEmpresaEn(usuarioId, EstadoEmpresa.VERIFICADA));
	}

	private static void exigirEstado(Empresa e, EstadoEmpresa... permitidos) {
		if (!EnumSet.of(permitidos[0], permitidos).contains(e.getEstado())) {
			throw ErrorNegocio.reglaIncumplida("transicion-no-permitida",
					"No se puede hacer eso con una empresa en estado " + e.getEstado() + ".");
		}
	}

	private Empresa exigirRol(long id, RolEmpresa rol) {
		Empresa e = buscar(id);
		if (rolDe(id) != rol) {
			throw ErrorNegocio.noEncontrado("empresa", id);
		}
		return e;
	}

	private RolEmpresa rolDe(long empresaId) {
		Long usuarioId = UsuarioActual.idOrNull();
		return usuarioId == null ? null
				: miembros.findByEmpresaIdAndUsuarioId(empresaId, usuarioId).map(MiembroEmpresa::getRol).orElse(null);
	}

	private Empresa buscar(long id) {
		return empresas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("empresa", id));
	}

	private String identificadorLibre(String texto, long id) {
		String identificador = IdentificadorFiscal.exigir(texto);
		if (empresas.existsByIdentificadorFiscalAndEstadoInAndIdNot(identificador, RESERVAN_IDENTIFICADOR, id)) {
			throw ErrorNegocio.reglaIncumplida("identificador-en-uso",
					"Ya hay una empresa registrada con ese NIF o CIF. Si es la tuya, pide al propietario que te añada como gestor.");
		}
		return identificador;
	}

	private static String nombre(PeticionEmpresa p) {
		return TextoSeguro.exigir(p.nombre(), "nombre");
	}

	private static String descripcion(PeticionEmpresa p) {
		return Textos.limpiar(TextoSeguro.exigir(p.descripcion(), "descripcion"));
	}

	private EmpresaDto aDto(Empresa e, RolEmpresa miRol) {
		List<MiembroEmpresa> lista = miembros.findByEmpresaIdOrderByFechaCreacion(e.getId());
		Map<Long, String> nicks = usuarios.nicks(lista.stream().map(MiembroEmpresa::getUsuarioId).toList());
		List<Miembro> dto = lista.stream()
				.map(m -> new Miembro(m.getUsuarioId(), nicks.get(m.getUsuarioId()), m.getRol().name(), m.getFechaCreacion()))
				.toList();
		return new EmpresaDto(e.getId(), e.getNombre(), e.getIdentificadorFiscal(), e.getDescripcion(), e.getEstado().name(),
				e.getMotivoEstado(), e.getFechaCreacion(), e.getFechaVerificacion(), miRol == null ? null : miRol.name(), dto,
				e.getVersion());
	}
}
