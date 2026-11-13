package es.oposiciones.contenido;

import java.time.Clock;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.contenido.ContenidoDtos.CategoriaDto;
import es.oposiciones.contenido.ContenidoDtos.CategoriaPeticion;
import es.oposiciones.empresa.AccesoEmpresas;

/**
 * Categorías globales (las mantienen los administradores) y privadas de empresa (misma tabla
 * con {@code empresa_id}): las mantiene el equipo de la empresa y solo las ven ese equipo y
 * los alumnos de sus grupos ({@link AccesoEmpresas}).
 */
@Service
public class ServicioCategoria {

	private final CategoriaRepositorio repositorio;
	private final TemaRepositorio temas;
	private final ContenidoMapper mapper;
	private final ApplicationEventPublisher eventos;
	private final Clock reloj;
	private final AccesoEmpresas accesoEmpresas;

	/**
	 * @param repositorio repositorio de categorías
	 * @param temas       repositorio de temas
	 * @param mapper      conversor a DTO
	 * @param eventos     publicador de eventos (veto de borrado por otros módulos)
	 * @param reloj       reloj UTC
	 * @param accesoEmpresas acceso a las categorías de empresa
	 */
	public ServicioCategoria(CategoriaRepositorio repositorio, TemaRepositorio temas, ContenidoMapper mapper,
			ApplicationEventPublisher eventos, Clock reloj, AccesoEmpresas accesoEmpresas) {
		this.repositorio = repositorio;
		this.temas = temas;
		this.mapper = mapper;
		this.eventos = eventos;
		this.reloj = reloj;
		this.accesoEmpresas = accesoEmpresas;
	}

	/**
	 * @param temaId si se indica, solo las relacionadas con ese tema
	 * @return categorías globales por nombre y, con sesión, después las de las empresas a las que
	 *         el usuario tiene acceso
	 */
	@Transactional(readOnly = true)
	public List<CategoriaDto> listarVisibles(Long temaId) {
		List<Categoria> lista = new java.util.ArrayList<>(temaId == null ? repositorio.findByEmpresaIdIsNullOrderByNombreAsc()
				: repositorio.globalesDeTema(temaId));
		List<Long> empresas = accesoEmpresas.accesibles(UsuarioActual.idOrNull());
		if (!empresas.isEmpty()) {
			repositorio.findByEmpresaIdInOrderByNombreAsc(empresas).stream()
					.filter(c -> temaId == null || c.getTemas().stream().anyMatch(t -> t.getId().equals(temaId)))
					.forEach(lista::add);
		}
		return lista.stream().map(mapper::aDto).toList();
	}

	/**
	 * @param empresaId empresa de cuyo equipo forma parte el usuario (si no, 404)
	 * @return categorías de la empresa
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<CategoriaDto> listarDeEmpresa(long empresaId) {
		exigirEquipo(empresaId);
		return repositorio.findByEmpresaIdInOrderByNombreAsc(List.of(empresaId)).stream().map(mapper::aDto).toList();
	}

	/**
	 * @param empresaId empresa
	 * @param peticion  datos
	 * @return categoría creada, solo visible para la empresa y sus alumnos
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public CategoriaDto crearDeEmpresa(long empresaId, CategoriaPeticion peticion) {
		exigirEquipo(empresaId);
		String nombre = peticion.nombre().strip();
		if (repositorio.existsByNombreIgnoreCaseAndEmpresaId(nombre, empresaId)) {
			throw nombreRepetido(nombre);
		}
		Categoria c = new Categoria(nombre, empresaId);
		aplicar(c, peticion);
		return mapper.aDto(repositorio.saveAndFlush(c));
	}

	/**
	 * @param empresaId empresa
	 * @param id        categoría de la empresa
	 * @param peticion  datos con la versión leída
	 * @return categoría modificada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public CategoriaDto modificarDeEmpresa(long empresaId, long id, CategoriaPeticion peticion) {
		Categoria c = deEmpresa(empresaId, id);
		c.comprobarVersion(peticion.version());
		String nombre = peticion.nombre().strip();
		if (!nombre.equalsIgnoreCase(c.getNombre()) && repositorio.existsByNombreIgnoreCaseAndEmpresaId(nombre, empresaId)) {
			throw nombreRepetido(nombre);
		}
		c.setNombre(nombre);
		aplicar(c, peticion);
		return mapper.aDto(repositorio.saveAndFlush(c));
	}

	/**
	 * Borrado lógico. No se permite si alguna pregunta la usa.
	 *
	 * @param empresaId empresa
	 * @param id        categoría de la empresa
	 * @param version   versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void eliminarDeEmpresa(long empresaId, long id, Long version) {
		Categoria c = deEmpresa(empresaId, id);
		if (version != null) {
			c.comprobarVersion(version);
		}
		eventos.publishEvent(new EventosContenido.CategoriaAEliminar(id));
		c.marcarEliminada(reloj.instant());
		repositorio.delete(c);
	}

	private Categoria deEmpresa(long empresaId, long id) {
		exigirEquipo(empresaId);
		return repositorio.findById(id).filter(c -> Long.valueOf(empresaId).equals(c.getEmpresaId()))
				.orElseThrow(() -> ErrorNegocio.noEncontrado("categoría", id));
	}

	private void exigirEquipo(long empresaId) {
		if (!accesoEmpresas.gestiona(UsuarioActual.id(), empresaId)) {
			throw ErrorNegocio.noEncontrado("empresa", empresaId);
		}
	}

	/**
	 * @param id categoría
	 * @return categoría global
	 */
	@Transactional(readOnly = true)
	public CategoriaDto obtener(long id) {
		return mapper.aDto(buscarGlobal(id));
	}

	/**
	 * @param peticion datos
	 * @return categoría creada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public CategoriaDto crear(CategoriaPeticion peticion) {
		String nombre = peticion.nombre().strip();
		if (repositorio.existsByNombreIgnoreCaseAndEmpresaIdIsNull(nombre)) {
			throw nombreRepetido(nombre);
		}
		Categoria c = new Categoria(nombre, null);
		aplicar(c, peticion);
		return mapper.aDto(repositorio.saveAndFlush(c));
	}

	/**
	 * @param id       categoría
	 * @param peticion datos con la versión leída
	 * @return categoría modificada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public CategoriaDto modificar(long id, CategoriaPeticion peticion) {
		Categoria c = buscarGlobal(id);
		c.comprobarVersion(peticion.version());
		String nombre = peticion.nombre().strip();
		if (!nombre.equalsIgnoreCase(c.getNombre()) && repositorio.existsByNombreIgnoreCaseAndEmpresaIdIsNull(nombre)) {
			throw nombreRepetido(nombre);
		}
		c.setNombre(nombre);
		aplicar(c, peticion);
		return mapper.aDto(repositorio.saveAndFlush(c));
	}

	/**
	 * Borrado lógico. No se permite si alguna pregunta la usa.
	 *
	 * @param id      categoría
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminar(long id, Long version) {
		Categoria c = buscarGlobal(id);
		if (version != null) {
			c.comprobarVersion(version);
		}
		eventos.publishEvent(new EventosContenido.CategoriaAEliminar(id));
		c.marcarEliminada(reloj.instant());
		repositorio.delete(c);
	}

	private void aplicar(Categoria c, CategoriaPeticion p) {
		c.setDescripcion(Textos.limpiar(p.descripcion()));
		Set<Long> ids = p.temaIds() == null ? Set.of() : p.temaIds();
		List<Tema> encontrados = temas.findByIdIn(ids);
		if (encontrados.size() != ids.size()) {
			throw ErrorNegocio.reglaIncumplida("tema-inexistente", "Alguno de los temas indicados no existe.");
		}
		c.getTemas().clear();
		c.getTemas().addAll(encontrados);
	}

	private Categoria buscarGlobal(long id) {
		return repositorio.findById(id).filter(c -> c.getEmpresaId() == null)
				.orElseThrow(() -> ErrorNegocio.noEncontrado("categoría", id));
	}

	private static ErrorNegocio nombreRepetido(String nombre) {
		return new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "categoria-repetida",
				"Ya existe una categoría llamada '" + nombre + "'.");
	}
}
