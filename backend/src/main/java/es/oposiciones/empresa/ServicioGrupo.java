package es.oposiciones.empresa;

import java.time.Clock;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.empresa.CatalogosEmpresa.EstadoInvitacion;
import es.oposiciones.empresa.GrupoDtos.GrupoDto;
import es.oposiciones.empresa.GrupoDtos.InvitacionDto;
import es.oposiciones.empresa.GrupoDtos.MiGrupoDto;
import es.oposiciones.empresa.GrupoDtos.MiembroGrupoDto;
import es.oposiciones.empresa.GrupoDtos.PeticionGrupo;
import es.oposiciones.oposicion.ServicioOposicion;
import es.oposiciones.usuario.ServicioUsuario;
import es.oposiciones.usuario.Usuario;

/**
 * Grupos de una empresa e invitaciones (plan §2 y §4.7).
 *
 * <p>Los gestiona cualquier miembro (propietario o gestor) de la empresa, que debe estar
 * verificada; para los demás, el grupo no existe (404). El opositor entra solo aceptando una
 * invitación y puede salir cuando quiera: desde ese momento la empresa deja de ver sus
 * resultados. Altas, bajas e invitaciones quedan auditadas.</p>
 */
@Service
public class ServicioGrupo {

	private final GrupoRepositorio grupos;
	private final MiembroGrupoRepositorio miembros;
	private final InvitacionGrupoRepositorio invitaciones;
	private final ServicioEmpresa empresas;
	private final EmpresaRepositorio repositorioEmpresas;
	private final ServicioUsuario usuarios;
	private final ServicioOposicion oposiciones;
	private final Clock reloj;
	private final org.springframework.jdbc.core.simple.JdbcClient jdbc;
	private final org.springframework.context.ApplicationEventPublisher eventos;

	/**
	 * @param grupos              repositorio de grupos
	 * @param miembros            repositorio de miembros de grupo
	 * @param invitaciones        repositorio de invitaciones
	 * @param empresas            servicio de empresas (pertenencia)
	 * @param repositorioEmpresas repositorio de empresas (nombres)
	 * @param usuarios            servicio de usuarios (nicks)
	 * @param oposiciones         servicio de oposiciones
	 * @param reloj               reloj UTC
	 * @param jdbc                consultas de solo lectura sobre categorías
	 * @param eventos             avisos (invitación enviada)
	 */
	public ServicioGrupo(GrupoRepositorio grupos, MiembroGrupoRepositorio miembros, InvitacionGrupoRepositorio invitaciones,
			ServicioEmpresa empresas, EmpresaRepositorio repositorioEmpresas, ServicioUsuario usuarios,
			ServicioOposicion oposiciones, Clock reloj, org.springframework.jdbc.core.simple.JdbcClient jdbc, org.springframework.context.ApplicationEventPublisher eventos) {
		this.grupos = grupos;
		this.miembros = miembros;
		this.invitaciones = invitaciones;
		this.empresas = empresas;
		this.repositorioEmpresas = repositorioEmpresas;
		this.usuarios = usuarios;
		this.oposiciones = oposiciones;
		this.reloj = reloj;
		this.jdbc = jdbc;
		this.eventos = eventos;
	}

	// --- Empresa ---

	/**
	 * @param empresaId empresa de la que el usuario es miembro
	 * @return sus grupos
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<GrupoDto> listar(long empresaId) {
		empresas.exigirMiembroVerificada(empresaId);
		return grupos.findByEmpresaIdOrderByTitulo(empresaId).stream().map(this::aDto).toList();
	}

	/**
	 * @param empresaId empresa
	 * @param peticion  datos
	 * @return grupo creado
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public GrupoDto crear(long empresaId, PeticionGrupo peticion) {
		empresas.exigirMiembroVerificada(empresaId);
		Grupo g = new Grupo(empresaId, titulo(peticion));
		aplicar(g, peticion);
		return aDto(grupos.saveAndFlush(g));
	}

	/**
	 * @param id grupo
	 * @return grupo (solo para miembros de su empresa)
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public GrupoDto obtener(long id) {
		return aDto(gestionable(id));
	}

	/**
	 * @param id       grupo
	 * @param peticion datos con la versión leída
	 * @return grupo modificado
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public GrupoDto modificar(long id, PeticionGrupo peticion) {
		Grupo g = gestionable(id);
		g.comprobarVersion(peticion.version());
		g.setTitulo(titulo(peticion));
		aplicar(g, peticion);
		return aDto(grupos.saveAndFlush(g));
	}

	/**
	 * Borra el grupo: saca a sus alumnos y cancela las invitaciones pendientes.
	 *
	 * @param id      grupo
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void eliminar(long id, Long version) {
		Grupo g = gestionable(id);
		if (version != null) {
			g.comprobarVersion(version);
		}
		invitaciones.findByGrupoIdAndEstado(id, EstadoInvitacion.PENDIENTE)
				.forEach(i -> i.cerrar(EstadoInvitacion.CANCELADA, reloj.instant()));
		miembros.deleteAll(miembros.findByGrupoIdOrderByFechaCreacion(id));
		g.marcarEliminada(reloj.instant());
		grupos.delete(g);
	}

	/**
	 * @param id grupo
	 * @return sus alumnos
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<MiembroGrupoDto> miembros(long id) {
		gestionable(id);
		List<MiembroGrupo> lista = miembros.findByGrupoIdOrderByFechaCreacion(id);
		Map<Long, String> nicks = usuarios.nicks(lista.stream().map(MiembroGrupo::getUsuarioId).toList());
		return lista.stream().map(m -> new MiembroGrupoDto(m.getUsuarioId(), nicks.get(m.getUsuarioId()), m.getFechaCreacion()))
				.toList();
	}

	/**
	 * La empresa saca a un alumno del grupo.
	 *
	 * @param id        grupo
	 * @param usuarioId alumno
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void expulsar(long id, long usuarioId) {
		gestionable(id);
		MiembroGrupo m = miembros.findByGrupoIdAndUsuarioId(id, usuarioId)
				.orElseThrow(() -> ErrorNegocio.noEncontrado("miembro", usuarioId));
		miembros.delete(m);
	}

	/**
	 * Invita a un opositor por su nick.
	 *
	 * @param id   grupo
	 * @param nick nick del opositor
	 * @return invitación pendiente
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public InvitacionDto invitar(long id, String nick) {
		Grupo g = gestionable(id);
		if (!g.isActivo()) {
			throw ErrorNegocio.reglaIncumplida("grupo-inactivo", "Activa el grupo para enviar invitaciones.");
		}
		Usuario u = usuarios.obtenerPorNick(nick);
		if (miembros.findByGrupoIdAndUsuarioId(id, u.getId()).isPresent()) {
			throw ErrorNegocio.reglaIncumplida("ya-es-miembro", "Ese opositor ya está en el grupo.");
		}
		if (invitaciones.existsByGrupoIdAndUsuarioIdAndEstado(id, u.getId(), EstadoInvitacion.PENDIENTE)) {
			throw ErrorNegocio.reglaIncumplida("invitacion-pendiente", "Ese opositor ya tiene una invitación pendiente.");
		}
		InvitacionGrupo i = invitaciones.saveAndFlush(new InvitacionGrupo(id, u.getId()));
		InvitacionDto dto = aDto(i, g, Map.of(u.getId(), u.getNick()));
		eventos.publishEvent(new EventosEmpresa.InvitacionEnviada(u.getId(), dto.empresaNombre(), g.getTitulo()));
		return dto;
	}

	/**
	 * @param id grupo
	 * @return invitaciones del grupo, de la más reciente a la más antigua
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<InvitacionDto> invitaciones(long id) {
		Grupo g = gestionable(id);
		List<InvitacionGrupo> lista = invitaciones.findByGrupoIdOrderByFechaCreacionDesc(id);
		Map<Long, String> nicks = usuarios.nicks(lista.stream().map(InvitacionGrupo::getUsuarioId).toList());
		return lista.stream().map(i -> aDto(i, g, nicks)).toList();
	}

	/**
	 * @param id           grupo
	 * @param invitacionId invitación pendiente que se retira
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void cancelarInvitacion(long id, long invitacionId) {
		gestionable(id);
		InvitacionGrupo i = invitaciones.findById(invitacionId).filter(x -> x.getGrupoId() == id)
				.orElseThrow(() -> ErrorNegocio.noEncontrado("invitación", invitacionId));
		exigirPendiente(i);
		i.cerrar(EstadoInvitacion.CANCELADA, reloj.instant());
	}

	/**
	 * Fija las categorías favoritas del grupo (sustituye las anteriores).
	 *
	 * @param id           grupo
	 * @param categoriaIds categorías globales o de la empresa del grupo
	 * @return grupo con sus favoritas
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public GrupoDto fijarFavoritas(long id, java.util.Set<Long> categoriaIds) {
		Grupo g = gestionable(id);
		if (!categoriaIds.isEmpty()) {
			long validas = jdbc.sql("""
					SELECT COUNT(*) FROM categoria WHERE id IN (:ids) AND eliminado = 0
					   AND (empresa_id IS NULL OR empresa_id = :empresa)""")
					.param("ids", categoriaIds).param("empresa", g.getEmpresaId()).query(Long.class).single();
			if (validas != categoriaIds.size()) {
				throw ErrorNegocio.reglaIncumplida("categoria-inexistente",
						"Alguna categoría no existe o es de otra empresa.");
			}
		}
		g.getCategoriaFavoritaIds().clear();
		g.getCategoriaFavoritaIds().addAll(categoriaIds);
		return aDto(grupos.saveAndFlush(g));
	}

	// --- Opositor ---

	/**
	 * @return invitaciones pendientes del usuario
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<InvitacionDto> misInvitaciones() {
		List<InvitacionGrupo> lista = invitaciones.findByUsuarioIdAndEstadoOrderByFechaCreacionDesc(UsuarioActual.id(),
				EstadoInvitacion.PENDIENTE);
		Map<Long, Grupo> porId = grupos.findByIdIn(lista.stream().map(InvitacionGrupo::getGrupoId).toList()).stream()
				.collect(Collectors.toMap(Grupo::getId, Function.identity()));
		return lista.stream().filter(i -> porId.containsKey(i.getGrupoId()))
				.map(i -> aDto(i, porId.get(i.getGrupoId()), Map.of())).toList();
	}

	/**
	 * Acepta una invitación: el usuario entra en el grupo y la empresa podrá ver sus
	 * resultados relacionados con ella.
	 *
	 * @param invitacionId invitación propia y pendiente
	 * @return grupo en el que ha entrado
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public MiGrupoDto aceptar(long invitacionId) {
		InvitacionGrupo i = propia(invitacionId);
		exigirPendiente(i);
		Grupo g = grupos.findById(i.getGrupoId()).orElseThrow(() -> ErrorNegocio.noEncontrado("invitación", invitacionId));
		Empresa e = repositorioEmpresas.findById(g.getEmpresaId())
				.filter(Empresa::estaVerificada)
				.orElseThrow(() -> ErrorNegocio.reglaIncumplida("empresa-no-verificada",
						"La empresa que te invitó no está activa ahora mismo."));
		i.cerrar(EstadoInvitacion.ACEPTADA, reloj.instant());
		MiembroGrupo m = miembros.findByGrupoIdAndUsuarioId(g.getId(), i.getUsuarioId())
				.orElseGet(() -> miembros.saveAndFlush(new MiembroGrupo(g.getId(), i.getUsuarioId())));
		return new MiGrupoDto(g.getId(), g.getTitulo(), e.getNombre(), tituloOposicion(g), m.getFechaCreacion(),
				g.isRankingActivo(), favoritas(g));
	}

	/**
	 * @param invitacionId invitación propia y pendiente
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void rechazar(long invitacionId) {
		InvitacionGrupo i = propia(invitacionId);
		exigirPendiente(i);
		i.cerrar(EstadoInvitacion.RECHAZADA, reloj.instant());
	}

	/**
	 * @return grupos del usuario: con qué empresas comparte sus resultados
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<MiGrupoDto> misGrupos() {
		List<MiembroGrupo> lista = miembros.findByUsuarioId(UsuarioActual.id());
		Map<Long, Grupo> porId = grupos.findByIdIn(lista.stream().map(MiembroGrupo::getGrupoId).toList()).stream()
				.collect(Collectors.toMap(Grupo::getId, Function.identity()));
		Map<Long, String> nombres = new HashMap<>();
		repositorioEmpresas.findAllById(porId.values().stream().map(Grupo::getEmpresaId).toList())
				.forEach(e -> nombres.put(e.getId(), e.getNombre()));
		return lista.stream().filter(m -> porId.containsKey(m.getGrupoId())).map(m -> {
			Grupo g = porId.get(m.getGrupoId());
			return new MiGrupoDto(g.getId(), g.getTitulo(), nombres.get(g.getEmpresaId()), tituloOposicion(g),
					m.getFechaCreacion(), g.isRankingActivo(), favoritas(g));
		}).sorted(Comparator.comparing(MiGrupoDto::empresaNombre).thenComparing(MiGrupoDto::titulo)).toList();
	}

	/**
	 * El usuario sale de un grupo; la empresa deja de ver sus resultados.
	 *
	 * @param grupoId grupo
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void salir(long grupoId) {
		MiembroGrupo m = miembros.findByGrupoIdAndUsuarioId(grupoId, UsuarioActual.id())
				.orElseThrow(() -> ErrorNegocio.noEncontrado("grupo", grupoId));
		miembros.delete(m);
	}

	// --- Apoyo ---

	/**
	 * Para las estadísticas del grupo.
	 *
	 * @param id grupo
	 * @return grupo existente cuya empresa (verificada) tiene al usuario en su equipo; si no, 404
	 */
	Grupo gestionable(long id) {
		Grupo g = grupos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("grupo", id));
		try {
			empresas.exigirMiembroVerificada(g.getEmpresaId());
		} catch (ErrorNegocio e) {
			if ("empresa-no-verificada".equals(e.getCodigo())) {
				throw e;
			}
			throw ErrorNegocio.noEncontrado("grupo", id);
		}
		return g;
	}

	private InvitacionGrupo propia(long invitacionId) {
		return invitaciones.findById(invitacionId).filter(i -> i.getUsuarioId() == UsuarioActual.id())
				.orElseThrow(() -> ErrorNegocio.noEncontrado("invitación", invitacionId));
	}

	private static void exigirPendiente(InvitacionGrupo i) {
		if (i.getEstado() != EstadoInvitacion.PENDIENTE) {
			throw ErrorNegocio.reglaIncumplida("invitacion-respondida", "Esa invitación ya no está pendiente.");
		}
	}

	private void aplicar(Grupo g, PeticionGrupo p) {
		if (p.oposicionId() != null) {
			oposiciones.buscar(p.oposicionId());
		}
		g.setOposicionId(p.oposicionId());
		g.setDescripcion(Textos.limpiar(TextoSeguro.exigir(p.descripcion(), "descripcion")));
		if (p.activo() != null) {
			g.setActivo(p.activo());
		}
		if (p.ranking() != null) {
			g.setRankingActivo(p.ranking());
		}
	}

	private static String titulo(PeticionGrupo p) {
		return TextoSeguro.exigir(p.titulo(), "titulo");
	}

	private List<GrupoDtos.CategoriaFavorita> favoritas(Grupo g) {
		if (g.getCategoriaFavoritaIds().isEmpty()) {
			return List.of();
		}
		return jdbc.sql("SELECT id, nombre FROM categoria WHERE id IN (:ids) AND eliminado = 0 ORDER BY nombre")
				.param("ids", g.getCategoriaFavoritaIds())
				.query((rs, i) -> new GrupoDtos.CategoriaFavorita(rs.getLong(1), rs.getString(2))).list();
	}

	private String tituloOposicion(Grupo g) {
		return g.getOposicionId() == null ? null : oposiciones.buscar(g.getOposicionId()).getTitulo();
	}

	private GrupoDto aDto(Grupo g) {
		return new GrupoDto(g.getId(), g.getEmpresaId(), g.getTitulo(), g.getOposicionId(), tituloOposicion(g),
				g.getDescripcion(), g.isActivo(), miembros.countByGrupoId(g.getId()),
				invitaciones.findByGrupoIdAndEstado(g.getId(), EstadoInvitacion.PENDIENTE).size(), g.getVersion(),
				g.isRankingActivo(), java.util.Set.copyOf(g.getCategoriaFavoritaIds()));
	}

	private InvitacionDto aDto(InvitacionGrupo i, Grupo g, Map<Long, String> nicks) {
		String empresa = repositorioEmpresas.findById(g.getEmpresaId()).map(Empresa::getNombre).orElse(null);
		return new InvitacionDto(i.getId(), g.getId(), g.getTitulo(), empresa, nicks.get(i.getUsuarioId()),
				i.getEstado().name(), i.getFechaCreacion(), i.getFechaRespuesta());
	}
}
