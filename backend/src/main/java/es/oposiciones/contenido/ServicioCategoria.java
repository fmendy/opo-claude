package es.oposiciones.contenido;

import java.time.Clock;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.contenido.ContenidoDtos.CategoriaDto;
import es.oposiciones.contenido.ContenidoDtos.CategoriaPeticion;

/**
 * Categorías globales. Las categorías privadas de empresa llegan en la fase 4 y usarán la
 * misma tabla con {@code empresa_id}.
 */
@Service
public class ServicioCategoria {

	private final CategoriaRepositorio repositorio;
	private final TemaRepositorio temas;
	private final ContenidoMapper mapper;
	private final ApplicationEventPublisher eventos;
	private final Clock reloj;

	/**
	 * @param repositorio repositorio de categorías
	 * @param temas       repositorio de temas
	 * @param mapper      conversor a DTO
	 * @param eventos     publicador de eventos (veto de borrado por otros módulos)
	 * @param reloj       reloj UTC
	 */
	public ServicioCategoria(CategoriaRepositorio repositorio, TemaRepositorio temas, ContenidoMapper mapper,
			ApplicationEventPublisher eventos, Clock reloj) {
		this.repositorio = repositorio;
		this.temas = temas;
		this.mapper = mapper;
		this.eventos = eventos;
		this.reloj = reloj;
	}

	/**
	 * @param temaId si se indica, solo las relacionadas con ese tema
	 * @return categorías globales por nombre
	 */
	@Transactional(readOnly = true)
	public List<CategoriaDto> listarGlobales(Long temaId) {
		List<Categoria> lista = temaId == null ? repositorio.findByEmpresaIdIsNullOrderByNombreAsc()
				: repositorio.globalesDeTema(temaId);
		return lista.stream().map(mapper::aDto).toList();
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
