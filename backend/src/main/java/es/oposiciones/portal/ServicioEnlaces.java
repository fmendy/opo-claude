package es.oposiciones.portal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.comun.web.TextoSeguro;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Enlaces de interés del pie de página: la administración los crea, edita y agrupa en
 * categorías; cualquiera ve los activos.
 */
@Service
public class ServicioEnlaces {

	/** Solo http y https (evita {@code javascript:} y similares). */
	static final String URL = "^https?://\\S+$";

	/**
	 * @param id      categoría
	 * @param nombre  nombre
	 * @param orden   orden de presentación
	 * @param enlaces número de enlaces que tiene
	 * @param version versión para concurrencia optimista
	 */
	public record CategoriaEnlaceDto(long id, String nombre, int orden, int enlaces, Long version) {
	}

	/**
	 * @param id              enlace
	 * @param categoriaId     categoría
	 * @param categoriaNombre nombre de la categoría
	 * @param titulo          texto del enlace
	 * @param url             dirección
	 * @param descripcion     explicación breve
	 * @param orden           orden dentro de la categoría
	 * @param activo          si se muestra en el pie
	 * @param version         versión para concurrencia optimista
	 */
	public record EnlaceInteresDto(long id, long categoriaId, String categoriaNombre, String titulo, String url,
			String descripcion, int orden, boolean activo, Long version) {
	}

	/**
	 * @param id      categoría
	 * @param nombre  nombre
	 * @param enlaces enlaces activos, en orden
	 */
	public record GrupoEnlacesInteres(long id, String nombre, List<EnlaceInteresDto> enlaces) {
	}

	/**
	 * @param nombre  nombre
	 * @param orden   orden de presentación (por defecto 0)
	 * @param version versión leída (obligatoria al modificar)
	 */
	public record PeticionCategoriaEnlace(@NotBlank @Size(max = 100) String nombre, @Min(0) Integer orden, Long version) {
	}

	/**
	 * @param categoriaId categoría
	 * @param titulo      texto del enlace
	 * @param url         dirección http o https
	 * @param descripcion explicación breve
	 * @param orden       orden dentro de la categoría (por defecto 0)
	 * @param activo      si se muestra (por defecto sí)
	 * @param version     versión leída (obligatoria al modificar)
	 */
	public record PeticionEnlaceInteres(
			@NotNull Long categoriaId,
			@NotBlank @Size(max = 200) String titulo,
			@NotBlank @Size(max = 500) @Pattern(regexp = URL, message = "debe ser una URL http o https") String url,
			@Size(max = 500) String descripcion,
			@Min(0) Integer orden,
			Boolean activo,
			Long version) {
	}

	private final CategoriaEnlaceRepositorio categorias;
	private final EnlaceInteresRepositorio enlaces;

	/**
	 * @param categorias categorías
	 * @param enlaces    enlaces
	 */
	public ServicioEnlaces(CategoriaEnlaceRepositorio categorias, EnlaceInteresRepositorio enlaces) {
		this.categorias = categorias;
		this.enlaces = enlaces;
	}

	/**
	 * @return enlaces activos agrupados por categoría (sin las categorías vacías)
	 */
	@Transactional(readOnly = true)
	public List<GrupoEnlacesInteres> publicos() {
		Map<Long, GrupoEnlacesInteres> grupos = new LinkedHashMap<>();
		for (EnlaceInteres e : enlaces.findAllByOrderByCategoriaOrdenAscOrdenAscTituloAsc()) {
			if (e.isActivo()) {
				grupos.computeIfAbsent(e.getCategoria().getId(),
						id -> new GrupoEnlacesInteres(id, e.getCategoria().getNombre(), new ArrayList<>())).enlaces().add(aDto(e));
			}
		}
		return List.copyOf(grupos.values());
	}

	/**
	 * @return todos los enlaces, también los inactivos
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public List<EnlaceInteresDto> todos() {
		return enlaces.findAllByOrderByCategoriaOrdenAscOrdenAscTituloAsc().stream().map(ServicioEnlaces::aDto).toList();
	}

	/**
	 * @param p datos
	 * @return enlace creado
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public EnlaceInteresDto crear(PeticionEnlaceInteres p) {
		EnlaceInteres e = new EnlaceInteres(categoria(p.categoriaId()), "", "");
		aplicar(e, p);
		return aDto(enlaces.saveAndFlush(e));
	}

	/**
	 * @param id enlace
	 * @param p  datos con la versión leída
	 * @return enlace modificado
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public EnlaceInteresDto modificar(long id, PeticionEnlaceInteres p) {
		EnlaceInteres e = enlace(id);
		comprobarVersion(e, p.version());
		e.setCategoria(categoria(p.categoriaId()));
		aplicar(e, p);
		return aDto(enlaces.saveAndFlush(e));
	}

	/**
	 * @param id      enlace
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminar(long id, Long version) {
		EnlaceInteres e = enlace(id);
		if (version != null) {
			comprobarVersion(e, version);
		}
		enlaces.delete(e);
	}

	/**
	 * @return categorías con su número de enlaces
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public List<CategoriaEnlaceDto> categorias() {
		Map<Long, Integer> numero = new java.util.HashMap<>();
		enlaces.findAll().forEach(e -> numero.merge(e.getCategoria().getId(), 1, Integer::sum));
		return categorias.findAllByOrderByOrdenAscNombreAsc().stream()
				.map(c -> new CategoriaEnlaceDto(c.getId(), c.getNombre(), c.getOrden(), numero.getOrDefault(c.getId(), 0),
						c.getVersion()))
				.toList();
	}

	/**
	 * @param p datos
	 * @return categoría creada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public CategoriaEnlaceDto crearCategoria(PeticionCategoriaEnlace p) {
		String nombre = TextoSeguro.exigir(p.nombre(), "nombre").strip();
		if (categorias.existsByNombreIgnoreCase(nombre)) {
			throw ErrorNegocio.reglaIncumplida("categoria-duplicada", "Ya hay una categoría de enlaces con ese nombre.");
		}
		CategoriaEnlace c = categorias.saveAndFlush(new CategoriaEnlace(nombre, p.orden() == null ? 0 : p.orden()));
		return new CategoriaEnlaceDto(c.getId(), c.getNombre(), c.getOrden(), 0, c.getVersion());
	}

	/**
	 * @param id categoría
	 * @param p  datos con la versión leída
	 * @return categoría modificada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public CategoriaEnlaceDto modificarCategoria(long id, PeticionCategoriaEnlace p) {
		CategoriaEnlace c = categoria(id);
		comprobarVersion(c, p.version());
		String nombre = TextoSeguro.exigir(p.nombre(), "nombre").strip();
		if (!nombre.equalsIgnoreCase(c.getNombre()) && categorias.existsByNombreIgnoreCase(nombre)) {
			throw ErrorNegocio.reglaIncumplida("categoria-duplicada", "Ya hay una categoría de enlaces con ese nombre.");
		}
		c.setNombre(nombre);
		c.setOrden(p.orden() == null ? 0 : p.orden());
		c = categorias.saveAndFlush(c);
		return new CategoriaEnlaceDto(c.getId(), c.getNombre(), c.getOrden(), 0, c.getVersion());
	}

	/**
	 * @param id      categoría sin enlaces
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminarCategoria(long id, Long version) {
		CategoriaEnlace c = categoria(id);
		if (version != null) {
			comprobarVersion(c, version);
		}
		if (enlaces.existsByCategoriaId(id)) {
			throw ErrorNegocio.reglaIncumplida("categoria-con-enlaces",
					"La categoría tiene enlaces: muévelos a otra o bórralos antes.");
		}
		categorias.delete(c);
	}

	private void aplicar(EnlaceInteres e, PeticionEnlaceInteres p) {
		e.setTitulo(TextoSeguro.exigir(p.titulo(), "titulo").strip());
		e.setUrl(p.url().strip());
		e.setDescripcion(p.descripcion() == null || p.descripcion().isBlank() ? null
				: TextoSeguro.exigir(p.descripcion(), "descripcion").strip());
		e.setOrden(p.orden() == null ? 0 : p.orden());
		if (p.activo() != null) {
			e.setActivo(p.activo());
		}
	}

	private CategoriaEnlace categoria(long id) {
		return categorias.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("categoría de enlaces", id));
	}

	private EnlaceInteres enlace(long id) {
		return enlaces.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("enlace", id));
	}

	private static void comprobarVersion(EntidadAuditable e, Long version) {
		if (!Objects.equals(e.getVersion(), version)) {
			throw ErrorNegocio.versionObsoleta();
		}
	}

	private static EnlaceInteresDto aDto(EnlaceInteres e) {
		return new EnlaceInteresDto(e.getId(), e.getCategoria().getId(), e.getCategoria().getNombre(), e.getTitulo(), e.getUrl(),
				e.getDescripcion(), e.getOrden(), e.isActivo(), e.getVersion());
	}
}
