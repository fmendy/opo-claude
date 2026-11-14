package es.oposiciones.pregunta;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.contenido.Categoria;
import es.oposiciones.contenido.CategoriaRepositorio;
import es.oposiciones.contenido.Norma;
import es.oposiciones.contenido.ServicioNorma;
import es.oposiciones.contenido.Tema;
import es.oposiciones.contenido.TemaRepositorio;
import es.oposiciones.empresa.AccesoEmpresas;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.OrigenPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoPeticion;
import es.oposiciones.pregunta.PreguntaDtos.OpcionPeticion;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaDetalle;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaPeticion;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaResumen;
import es.oposiciones.pregunta.PreguntaDtos.VersionDto;
import jakarta.persistence.EntityManager;

/**
 * Casos de uso de preguntas para su autor (opositor) y para administración.
 *
 * <p>Reglas: un opositor solo ve y edita las suyas; editar el contenido crea una versión
 * nueva e inmutable; el autor no puede sacar una pregunta de los estados de moderación
 * (EN_REVISION, RETIRADA) ni editar una retirada; el borrado es lógico.</p>
 */
@Service
public class ServicioPregunta {

	private static final int MIN_OPCIONES = 2;
	private static final int MAX_OPCIONES = 6;

	private final PreguntaRepositorio preguntas;
	private final PreguntaVersionRepositorio versiones;
	private final CategoriaRepositorio categorias;
	private final TemaRepositorio temas;
	private final ServicioNorma normas;
	private final PreguntaMapper mapper;
	private final EntityManager em;
	private final AccesoEmpresas accesoEmpresas;
	private final Clock reloj;
	private final ApplicationEventPublisher eventos;

	/**
	 * @param preguntas  repositorio de preguntas
	 * @param versiones  repositorio de versiones
	 * @param categorias repositorio de categorías
	 * @param temas      repositorio de temas
	 * @param normas     servicio de normas
	 * @param mapper     conversor a DTO
	 * @param em         gestor de entidades
	 * @param reloj      reloj UTC
	 * @param eventos    publicador de eventos (vetos de borrado)
	 * @param accesoEmpresas equipo de cada empresa (preguntas de empresa)
	 */
	public ServicioPregunta(PreguntaRepositorio preguntas, PreguntaVersionRepositorio versiones,
			CategoriaRepositorio categorias, TemaRepositorio temas, ServicioNorma normas, PreguntaMapper mapper,
			EntityManager em, Clock reloj, ApplicationEventPublisher eventos, AccesoEmpresas accesoEmpresas) {
		this.preguntas = preguntas;
		this.versiones = versiones;
		this.categorias = categorias;
		this.temas = temas;
		this.normas = normas;
		this.mapper = mapper;
		this.em = em;
		this.reloj = reloj;
		this.eventos = eventos;
		this.accesoEmpresas = accesoEmpresas;
	}

	/** Contenido versionado tal y como llega en la petición, ya validado y normalizado. */
	private record Contenido(String enunciado, String explicacion, List<Opcion> opciones, List<Fundamento> fundamentos) {
	}

	private record Opcion(String texto, boolean correcta, boolean posicionFija) {
	}

	private record Fundamento(Long normaId, String articulo, String url) {
	}

	/**
	 * @param estado   filtro opcional
	 * @param pageable paginación
	 * @return preguntas del usuario autenticado
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasAnyRole('OPOSITOR','EMPRESA','ADMINISTRADOR')")
	public Pagina<PreguntaResumen> mias(String estado, boolean vigencia, Pageable pageable) {
		return Pagina.de(preguntas.delAutor(UsuarioActual.id(), estadoOpcional(estado), vigencia, pageable),
				mapper::aResumen);
	}

	/**
	 * @param empresaId empresa de cuyo equipo forma parte el usuario (si no, 404)
	 * @param estado    filtro opcional
	 * @param vigencia  solo las pendientes de revisar su vigencia
	 * @param pageable  paginación
	 * @return preguntas de la empresa
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public Pagina<PreguntaResumen> deEmpresa(long empresaId, String estado, boolean vigencia, Pageable pageable) {
		exigirEquipo(empresaId);
		return Pagina.de(preguntas.deEmpresa(empresaId, estadoOpcional(estado), vigencia, pageable), mapper::aResumen);
	}

	/**
	 * @param estado   filtro opcional
	 * @param texto    texto en el enunciado actual
	 * @param pageable paginación
	 * @return preguntas de todos los autores
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Pagina<PreguntaResumen> buscar(String estado, String texto, boolean vigencia, Pageable pageable) {
		return Pagina.de(preguntas.buscar(estadoOpcional(estado), Textos.limpiar(texto), vigencia, pageable),
				mapper::aResumen);
	}

	/**
	 * @param id pregunta
	 * @return detalle con la respuesta correcta (solo autor o administrador)
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public PreguntaDetalle obtener(long id) {
		return mapper.aDetalle(propia(id));
	}

	/**
	 * @param id pregunta
	 * @return versiones de la más reciente a la más antigua
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<VersionDto> versiones(long id) {
		propia(id);
		return versiones.findByPreguntaIdOrderByNumeroVersionDesc(id).stream().map(mapper::aVersion).toList();
	}

	/**
	 * @param peticion datos
	 * @return pregunta creada (versión 1)
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('OPOSITOR','EMPRESA','ADMINISTRADOR')")
	public PreguntaDetalle crear(PreguntaPeticion peticion) {
		TipoPregunta tipo = enumerado(TipoPregunta.class, peticion.tipo(), TipoPregunta.TEST, "tipo de pregunta");
		Long empresaId = peticion.empresaId();
		if (empresaId != null) {
			exigirEquipo(empresaId);
		} else if (!UsuarioActual.tieneRol("OPOSITOR") && !esAdmin()) {
			// Plan §5: con el rol EMPRESA solo se crean preguntas de la propia empresa, no públicas
			throw new org.springframework.security.access.AccessDeniedException("Solo opositores y administradores crean preguntas públicas");
		}
		Contenido contenido = validarContenido(tipo, peticion);
		EstadoPregunta estado = Boolean.TRUE.equals(peticion.publicar()) ? EstadoPregunta.ACTIVA : EstadoPregunta.BORRADOR;
		Visibilidad visibilidad = empresaId == null ? Visibilidad.PUBLICA : visibilidadDeEmpresa(peticion.visibilidad());
		Pregunta p = new Pregunta(tipo, estado, visibilidad,
				enumerado(OrigenPregunta.class, peticion.origen(), OrigenPregunta.PROPIA, "origen"), UsuarioActual.id());
		p.setEmpresaId(empresaId);
		aplicarMetadatos(p, peticion);
		preguntas.save(p);
		nuevaVersion(p, 1, contenido);
		return mapper.aDetalle(preguntas.saveAndFlush(p));
	}

	/**
	 * Aplica todas las validaciones del alta sin guardar nada (vista previa de una
	 * importación).
	 *
	 * @param peticion datos de una pregunta nueva
	 * @return hash normalizado que tendría su contenido, para buscar duplicados
	 * @throws ErrorNegocio con la primera regla incumplida
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasAnyRole('OPOSITOR','EMPRESA','ADMINISTRADOR')")
	public String validar(PreguntaPeticion peticion) {
		TipoPregunta tipo = enumerado(TipoPregunta.class, peticion.tipo(), TipoPregunta.TEST, "tipo de pregunta");
		Contenido c = validarContenido(tipo, peticion);
		enumerado(OrigenPregunta.class, peticion.origen(), OrigenPregunta.PROPIA, "origen");
		TextoSeguro.exigir(Textos.limpiar(peticion.detalleOrigen()), "detalleOrigen");
		categoriasDe(peticion, null);
		temasDe(peticion);
		c.fundamentos().forEach(f -> normas.buscarEntidad(f.normaId()));
		return NormalizadorPregunta.hash(c.enunciado(), c.opciones().stream().map(Opcion::texto).toList());
	}

	/**
	 * Modifica metadatos y, si cambia el contenido, crea una versión nueva.
	 *
	 * @param id       pregunta
	 * @param peticion datos con la versión leída de la pregunta
	 * @return pregunta modificada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreguntaDetalle modificar(long id, PreguntaPeticion peticion) {
		Pregunta p = propia(id);
		p.comprobarVersion(peticion.version());
		if (p.getEstado() == EstadoPregunta.RETIRADA && !esAdmin()) {
			throw ErrorNegocio.reglaIncumplida("pregunta-retirada", "Una pregunta retirada no se puede editar.");
		}
		if (peticion.tipo() != null && !peticion.tipo().equals(p.getTipo().name())) {
			throw ErrorNegocio.reglaIncumplida("tipo-inmutable", "El tipo de una pregunta no se puede cambiar.");
		}
		Contenido contenido = validarContenido(p.getTipo(), peticion);
		if (!contenido.equals(contenidoDe(p.getVersionActual()))) {
			nuevaVersion(p, p.getVersionActual().getNumeroVersion() + 1, contenido);
			marcarVigente(p);
		}
		if (peticion.origen() != null) {
			p.setOrigen(enumerado(OrigenPregunta.class, peticion.origen(), OrigenPregunta.PROPIA, "origen"));
		}
		aplicarMetadatos(p, peticion);
		return mapper.aDetalle(preguntas.saveAndFlush(p));
	}

	/**
	 * El autor (o un administrador) confirma que la pregunta sigue vigente tras un cambio
	 * normativo sin necesidad de cambiar su contenido.
	 *
	 * @param id pregunta
	 * @return pregunta revisada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreguntaDetalle confirmarVigencia(long id) {
		Pregunta p = propia(id);
		marcarVigente(p);
		return mapper.aDetalle(preguntas.saveAndFlush(p));
	}

	/**
	 * El autor (o un administrador) marca la pregunta como obsoleta porque se basa en normativa
	 * que ya no está vigente, o lo deshace. Obsoleta deja de salir en la práctica, el repaso y
	 * las plantillas, y en su examen oficial sale con un aviso. Resuelve la revisión de vigencia.
	 *
	 * @param id       pregunta
	 * @param peticion si queda obsoleta y por qué
	 * @return pregunta modificada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreguntaDetalle marcarObsoleta(long id, PeticionObsoleta peticion) {
		Pregunta p = propia(id);
		boolean obsoleta = Boolean.TRUE.equals(peticion.obsoleta());
		p.setObsoleta(obsoleta);
		p.setMotivoObsoleta(obsoleta && peticion.motivo() != null && !peticion.motivo().isBlank()
				? TextoSeguro.exigir(peticion.motivo(), "motivo").strip() : null);
		p.setFechaObsoleta(obsoleta ? reloj.instant() : null);
		if (obsoleta) {
			p.setRevisionVigencia(false);
			p.setFechaAvisoVigencia(null);
		}
		return mapper.aDetalle(preguntas.saveAndFlush(p));
	}

	/**
	 * @param obsoleta si queda obsoleta ({@code false} la vuelve a poner en circulación)
	 * @param motivo   por qué (p. ej. «Derogado el art. 12 por la Ley 4/2026»)
	 */
	public record PeticionObsoleta(@jakarta.validation.constraints.NotNull Boolean obsoleta,
			@jakarta.validation.constraints.Size(max = 500) String motivo) {
	}

	private void marcarVigente(Pregunta p) {
		p.setRevisionVigencia(false);
		p.setFechaAvisoVigencia(null);
		p.setFechaRevisionVigencia(java.time.LocalDate.ofInstant(reloj.instant(), java.time.ZoneOffset.UTC));
	}

	/**
	 * Pasa una pregunta en borrador a activa.
	 *
	 * @param id pregunta
	 * @return pregunta publicada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreguntaDetalle publicar(long id) {
		Pregunta p = propia(id);
		comprobarNoModerada(p);
		p.setEstado(EstadoPregunta.ACTIVA);
		return mapper.aDetalle(preguntas.saveAndFlush(p));
	}

	/**
	 * Devuelve una pregunta activa a borrador (deja de verse).
	 *
	 * @param id pregunta
	 * @return pregunta en borrador
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreguntaDetalle despublicar(long id) {
		Pregunta p = propia(id);
		comprobarNoModerada(p);
		p.setEstado(EstadoPregunta.BORRADOR);
		return mapper.aDetalle(preguntas.saveAndFlush(p));
	}

	/**
	 * Una pregunta de empresa pasa a pública (la ve todo el mundo; su equipo la sigue
	 * gestionando) o solo a la empresa y sus alumnos. Una pública solo admite categorías
	 * globales.
	 *
	 * @param id          pregunta de una empresa del equipo del usuario
	 * @param visibilidad PUBLICA o EMPRESA
	 * @return pregunta modificada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreguntaDetalle cambiarVisibilidad(long id, String visibilidad) {
		Pregunta p = propia(id);
		if (p.getEmpresaId() == null) {
			throw ErrorNegocio.reglaIncumplida("solo-preguntas-de-empresa",
					"Solo las preguntas de una empresa pueden limitarse a sus alumnos.");
		}
		Visibilidad nueva = visibilidadDeEmpresa(visibilidad);
		if (nueva == Visibilidad.PUBLICA && p.getCategorias().stream().anyMatch(c -> c.getEmpresaId() != null)) {
			throw ErrorNegocio.reglaIncumplida("categorias-de-empresa",
					"Quita antes las categorías propias de la empresa: una pregunta pública solo admite categorías generales.");
		}
		p.setVisibilidad(nueva);
		return mapper.aDetalle(preguntas.saveAndFlush(p));
	}

	/**
	 * Borrado lógico; las respuestas ya dadas conservan su versión.
	 *
	 * @param id      pregunta
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void eliminar(long id, Long version) {
		Pregunta p = propia(id);
		if (version != null) {
			p.comprobarVersion(version);
		}
		eventos.publishEvent(new EventosPregunta.PreguntaAEliminar(id));
		p.marcarEliminada(reloj.instant());
		preguntas.delete(p);
	}

	/**
	 * Busca una pregunta que el usuario puede gestionar: suya, de una empresa (verificada) de
	 * cuyo equipo forma parte, o cualquiera si es administrador. Si no, responde 404 en vez de
	 * 403 para no revelar qué ids existen.
	 */
	private Pregunta propia(long id) {
		Pregunta p = preguntas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", id));
		boolean deSuEmpresa = p.getEmpresaId() != null && accesoEmpresas.gestiona(UsuarioActual.id(), p.getEmpresaId());
		if (!esAdmin() && !p.getAutorId().equals(UsuarioActual.id()) && !deSuEmpresa) {
			throw ErrorNegocio.noEncontrado("pregunta", id);
		}
		return p;
	}

	private static Visibilidad visibilidadDeEmpresa(String codigo) {
		Visibilidad v = enumerado(Visibilidad.class, codigo, Visibilidad.EMPRESA, "visibilidad");
		if (v == Visibilidad.PRIVADA) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido",
					"Una pregunta de empresa es PUBLICA o EMPRESA.");
		}
		return v;
	}

	/** El usuario forma parte del equipo de la empresa y está verificada; si no, 404. */
	private void exigirEquipo(long empresaId) {
		if (!accesoEmpresas.gestiona(UsuarioActual.id(), empresaId)) {
			throw ErrorNegocio.noEncontrado("empresa", empresaId);
		}
	}

	private static boolean esAdmin() {
		return UsuarioActual.tieneRol("ADMINISTRADOR");
	}

	private static void comprobarNoModerada(Pregunta p) {
		if (p.getEstado().esDeModeracion()) {
			throw ErrorNegocio.reglaIncumplida("estado-de-moderacion",
					"La pregunta está " + p.getEstado().name().toLowerCase().replace('_', ' ')
							+ "; solo un administrador puede cambiar su estado.");
		}
	}

	private void nuevaVersion(Pregunta p, int numero, Contenido c) {
		PreguntaVersion v = new PreguntaVersion(p, numero, c.enunciado(), c.explicacion(),
				NormalizadorPregunta.hash(c.enunciado(), c.opciones().stream().map(Opcion::texto).toList()));
		for (int i = 0; i < c.opciones().size(); i++) {
			Opcion o = c.opciones().get(i);
			v.getOpciones().add(new OpcionRespuesta(v, i, o.texto(), o.correcta(), o.posicionFija()));
		}
		for (Fundamento f : c.fundamentos()) {
			Norma norma = normas.buscarEntidad(f.normaId());
			v.getFundamentos().add(new PreguntaFundamento(v, norma, f.articulo(), f.url()));
		}
		versiones.save(v);
		em.flush();
		p.setVersionActual(v);
	}

	private void aplicarMetadatos(Pregunta p, PreguntaPeticion peticion) {
		if (peticion.soloEnExamen() != null) {
			p.setSoloEnExamen(peticion.soloEnExamen());
		}
		p.setDetalleOrigen(TextoSeguro.exigir(Textos.limpiar(peticion.detalleOrigen()), "detalleOrigen"));
		List<Categoria> cats = categoriasDe(peticion, p.getVisibilidad() == Visibilidad.EMPRESA ? p.getEmpresaId() : null);
		List<Tema> ts = temasDe(peticion);
		// Solo se tocan las colecciones si cambian: vaciarlas y rellenarlas igual las marca como
		// modificadas, sube la versión y deja una revisión de auditoría vacía
		if (!ids(p.getCategorias(), Categoria::getId).equals(ids(cats, Categoria::getId))) {
			p.getCategorias().clear();
			p.getCategorias().addAll(cats);
		}
		if (!ids(p.getTemas(), Tema::getId).equals(ids(ts, Tema::getId))) {
			p.getTemas().clear();
			p.getTemas().addAll(ts);
		}
	}

	private static <T> Set<Long> ids(java.util.Collection<T> elementos, java.util.function.Function<T, Long> id) {
		return elementos.stream().map(id).collect(java.util.stream.Collectors.toSet());
	}

	/** Categorías globales o, en una pregunta de empresa, también las de esa empresa (plan §7.7). */
	private List<Categoria> categoriasDe(PreguntaPeticion peticion, Long empresaId) {
		Set<Long> ids = peticion.categoriaIds() == null ? Set.of() : peticion.categoriaIds();
		List<Categoria> cats = categorias.findAllById(ids).stream()
				.filter(c -> c.getEmpresaId() == null || c.getEmpresaId().equals(empresaId)).toList();
		if (cats.size() != ids.size()) {
			throw ErrorNegocio.reglaIncumplida("categoria-inexistente", "Alguna de las categorías no existe.");
		}
		return cats;
	}

	private List<Tema> temasDe(PreguntaPeticion peticion) {
		Set<Long> ids = peticion.temaIds() == null ? Set.of() : peticion.temaIds();
		List<Tema> ts = temas.findByIdIn(ids);
		if (ts.size() != ids.size()) {
			throw ErrorNegocio.reglaIncumplida("tema-inexistente", "Alguno de los temas no existe.");
		}
		return ts;
	}

	private Contenido validarContenido(TipoPregunta tipo, PreguntaPeticion peticion) {
		String enunciado = TextoSeguro.exigir(peticion.enunciado(), "enunciado");
		String explicacion = TextoSeguro.exigir(Textos.limpiar(peticion.explicacion()), "explicacion");
		List<OpcionPeticion> entrada = peticion.opciones() == null ? List.of() : peticion.opciones();
		List<Opcion> opciones = new ArrayList<>();
		if (tipo == TipoPregunta.DESARROLLO) {
			if (!entrada.isEmpty()) {
				throw ErrorNegocio.reglaIncumplida("desarrollo-sin-opciones",
						"Las preguntas de desarrollo no tienen opciones.");
			}
		} else {
			if (entrada.size() < MIN_OPCIONES || entrada.size() > MAX_OPCIONES) {
				throw ErrorNegocio.reglaIncumplida("numero-opciones",
						"Una pregunta test debe tener entre " + MIN_OPCIONES + " y " + MAX_OPCIONES + " opciones.");
			}
			Set<String> vistas = new HashSet<>();
			for (OpcionPeticion o : entrada) {
				String texto = TextoSeguro.exigir(o.texto(), "opciones");
				if (!vistas.add(NormalizadorPregunta.normalizar(texto))) {
					throw ErrorNegocio.reglaIncumplida("opciones-repetidas", "Hay dos opciones con el mismo texto.");
				}
				opciones.add(new Opcion(texto, Boolean.TRUE.equals(o.correcta()), Boolean.TRUE.equals(o.posicionFija())));
			}
			if (opciones.stream().filter(Opcion::correcta).count() != 1) {
				throw ErrorNegocio.reglaIncumplida("una-correcta", "Marca exactamente una opción como correcta.");
			}
		}
		List<Fundamento> fundamentos = (peticion.fundamentos() == null ? List.<FundamentoPeticion>of()
				: peticion.fundamentos()).stream()
				.map(f -> new Fundamento(f.normaId(), Textos.limpiar(f.articulo()), Textos.limpiar(f.url()))).toList();
		return new Contenido(enunciado, explicacion, List.copyOf(opciones), fundamentos);
	}

	private static Contenido contenidoDe(PreguntaVersion v) {
		return new Contenido(v.getEnunciado(), v.getExplicacion(),
				v.getOpciones().stream().map(o -> new Opcion(o.getTexto(), o.isCorrecta(), o.isPosicionFija())).toList(),
				v.getFundamentos().stream()
						.map(f -> new Fundamento(f.getNorma().getId(), f.getArticulo(), f.getUrl())).toList());
	}

	private static EstadoPregunta estadoOpcional(String estado) {
		return estado == null || estado.isBlank() ? null
				: enumerado(EstadoPregunta.class, estado, null, "estado de pregunta");
	}

	private static <E extends Enum<E>> E enumerado(Class<E> tipo, String codigo, E porDefecto, String nombre) {
		if (codigo == null || codigo.isBlank()) {
			return Objects.requireNonNull(porDefecto);
		}
		try {
			return Enum.valueOf(tipo, codigo.strip());
		} catch (IllegalArgumentException e) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido",
					"'" + codigo + "' no es un valor válido de " + nombre + ".");
		}
	}
}
