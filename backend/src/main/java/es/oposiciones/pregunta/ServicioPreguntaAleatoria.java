package es.oposiciones.pregunta;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.ValorFijo;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.empresa.AccesoEmpresas;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;
import es.oposiciones.pregunta.PracticaDtos.ArticuloConPreguntas;
import es.oposiciones.pregunta.PracticaDtos.Cobertura;
import es.oposiciones.pregunta.PracticaDtos.NormaConPreguntas;
import es.oposiciones.pregunta.PracticaDtos.OpcionPractica;
import es.oposiciones.pregunta.PracticaDtos.PeticionAleatoria;
import es.oposiciones.pregunta.PracticaDtos.PreguntaEncontrada;
import es.oposiciones.pregunta.PracticaDtos.PreguntaPractica;
import es.oposiciones.pregunta.PreguntaDtos.Referencia;
import es.oposiciones.pregunta.PreguntaDtos.TemaReferencia;

/**
 * Sorteo de preguntas para practicar (plan §7.1) y acceso a la versión que se corrige.
 *
 * <p>El sorteo cuenta las candidatas con la regla de {@link VisibilidadPreguntas} y elige
 * un desplazamiento con {@code SecureRandom}: es uniforme y no depende de {@code ORDER BY
 * RAND()}, que recorre toda la tabla. Si al excluir las vistas recientemente no queda
 * ninguna, se repite antes que dejar al usuario sin preguntas.</p>
 */
@Service
public class ServicioPreguntaAleatoria {

	/** Tope de candidatas que se leen para un sorteo de varias preguntas. */
	public static final int MAXIMO_CANDIDATAS = 20_000;

	/** Resultados como mucho de una búsqueda por texto. */
	public static final int MAXIMO_BUSQUEDA = 20;

	private final JdbcClient jdbc;
	private final PreguntaRepositorio preguntas;
	private final PreguntaVersionRepositorio versiones;
	private final AccesoEmpresas accesoEmpresas;

	/**
	 * @param jdbc           cliente JDBC para el sorteo
	 * @param preguntas      repositorio de preguntas
	 * @param versiones      repositorio de versiones
	 * @param accesoEmpresas acceso a las preguntas de empresa
	 */
	public ServicioPreguntaAleatoria(JdbcClient jdbc, PreguntaRepositorio preguntas,
			PreguntaVersionRepositorio versiones, AccesoEmpresas accesoEmpresas) {
		this.jdbc = jdbc;
		this.preguntas = preguntas;
		this.versiones = versiones;
		this.accesoEmpresas = accesoEmpresas;
	}

	/**
	 * @param peticion   alcance del sorteo
	 * @param recientes  preguntas a evitar (vistas hace poco)
	 * @return pregunta lista para responder, sin la respuesta correcta
	 */
	@Transactional(readOnly = true)
	public PreguntaPractica sortear(PeticionAleatoria peticion, Collection<Long> recientes) {
		Long id = elegir(peticion, recientes).or(() -> elegir(peticion, Set.of()))
				.orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "sin-preguntas",
						"No hay preguntas disponibles con esos filtros."));
		Pregunta p = preguntas.findById(id).orElseThrow();
		return aPractica(p);
	}

	/**
	 * Una pregunta concreta lista para responder (repaso): versión actual, opciones barajadas.
	 *
	 * @param preguntaId pregunta
	 * @return pregunta sin la respuesta correcta
	 */
	@Transactional(readOnly = true)
	public PreguntaPractica practica(long preguntaId) {
		return aPractica(preguntas.findById(preguntaId).orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", preguntaId)));
	}

	/**
	 * Versión que se va a corregir. Se puede corregir cualquier versión de una pregunta
	 * pública que no esté retirada ni eliminada (también si pasó a revisión después de
	 * mostrarse: el usuario ya la vio).
	 *
	 * @param preguntaId pregunta
	 * @param versionId  versión mostrada
	 * @return versión con sus opciones y fundamentos
	 */
	@Transactional(readOnly = true)
	public PreguntaVersion versionParaCorregir(long preguntaId, long versionId) {
		Pregunta p = preguntas.findById(preguntaId)
				.filter(this::visibleParaUsuario)
				.filter(x -> x.getEstado() == EstadoPregunta.ACTIVA || x.getEstado() == EstadoPregunta.EN_REVISION)
				.orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", preguntaId));
		PreguntaVersion v = versiones.findById(versionId)
				.filter(x -> x.getPregunta().getId().equals(p.getId()))
				.orElseThrow(() -> ErrorNegocio.noEncontrado("versión de la pregunta", versionId));
		v.getOpciones().size();
		v.getFundamentos().forEach(f -> f.getNorma().getTitulo());
		return v;
	}

	/**
	 * Candidatas para un examen aleatorio: preguntas de test visibles, sueltas y del alcance.
	 *
	 * @param categoriaId categoría (o {@code null})
	 * @param temaId      tema (o {@code null})
	 * @param oposicionId oposición (o {@code null})
	 * @param excluir     preguntas ya elegidas por otras reglas
	 * @return ids (como mucho {@value #MAXIMO_CANDIDATAS})
	 */
	@Transactional(readOnly = true)
	public List<Long> candidatas(Long categoriaId, Long temaId, Long oposicionId, Collection<Long> excluir) {
		VisibilidadPreguntas filtro = VisibilidadPreguntas.para(UsuarioActual.idOrNull()).sueltas().soloTest(false)
				.enCategorias(categoriaId == null ? null : Set.of(categoriaId))
				.enTemas(temaId == null ? null : Set.of(temaId))
				.deOposicion(oposicionId)
				.excluyendo(excluir);
		return jdbc.sql("SELECT p.id FROM pregunta p WHERE " + filtro.where() + " ORDER BY p.id LIMIT " + MAXIMO_CANDIDATAS)
				.params(filtro.parametros()).query(Long.class).list();
	}

	/**
	 * Como {@link #candidatas}, pero solo entre unas preguntas concretas (las propias del usuario: sus
	 * falladas, sus dudosas...).
	 *
	 * @param ids         preguntas entre las que elegir
	 * @param oposicionId oposición (o {@code null})
	 * @param excluir     preguntas ya elegidas por otras reglas
	 * @return las que se pueden sortear
	 */
	@Transactional(readOnly = true)
	public List<Long> candidatasEntre(Collection<Long> ids, Long oposicionId, Collection<Long> excluir) {
		VisibilidadPreguntas filtro = VisibilidadPreguntas.para(UsuarioActual.idOrNull()).sueltas().soloTest(false)
				.deOposicion(oposicionId).excluyendo(excluir).entre(ids);
		return jdbc.sql("SELECT p.id FROM pregunta p WHERE " + filtro.where() + " ORDER BY p.id LIMIT " + MAXIMO_CANDIDATAS)
				.params(filtro.parametros()).query(Long.class).list();
	}

	/**
	 * @param ids     preguntas
	 * @param autorId autor cuyas preguntas propias (no retiradas) y de sus empresas también valen
	 *                ({@code null} = solo las públicas)
	 * @return los ids que se pueden usar en un examen de usuario: visibles para el autor (públicas o
	 *         de sus empresas) o propias, y nunca las que solo tienen sentido dentro de su examen oficial
	 */
	@Transactional(readOnly = true)
	public Set<Long> utilizables(Collection<Long> ids, Long autorId) {
		if (ids.isEmpty()) {
			return Set.of();
		}
		VisibilidadPreguntas filtro = VisibilidadPreguntas.para(autorId);
		Map<String, Object> parametros = new java.util.HashMap<>(filtro.parametros());
		parametros.put("ids", ids);
		parametros.put("autor", autorId == null ? -1L : autorId);
		parametros.put("retirada", EstadoPregunta.RETIRADA.id());
		return new java.util.HashSet<>(jdbc.sql("SELECT p.id FROM pregunta p WHERE p.id IN (:ids) AND p.solo_en_examen = 0 AND p.obsoleta = 0 AND ((" + filtro.where()
				+ ") OR (p.autor_id = :autor AND p.eliminado = 0 AND p.version_actual_id IS NOT NULL"
				+ " AND p.estado_id <> :retirada))")
				.params(parametros).query(Long.class).list());
	}

	/**
	 * Busca por texto del enunciado (o por número) las preguntas que el usuario puede poner en
	 * una plantilla fija: en una pública, solo públicas y activas; en una privada, también las de
	 * sus empresas y las propias no retiradas. Nunca las que solo tienen sentido en su examen.
	 *
	 * @param texto        al menos 3 caracteres del enunciado, o el número de la pregunta
	 * @param soloPublicas si la plantilla es pública
	 * @return hasta {@value #MAXIMO_BUSQUEDA} preguntas, las más recientes primero
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<PreguntaEncontrada> buscar(String texto, boolean soloPublicas) {
		String limpio = texto == null ? "" : texto.strip();
		boolean numero = limpio.matches("[0-9]{1,18}");
		if (limpio.length() < 3 && !numero) {
			return List.of();
		}
		long usuario = UsuarioActual.id();
		VisibilidadPreguntas filtro = soloPublicas ? VisibilidadPreguntas.publicas() : VisibilidadPreguntas.para(usuario);
		Map<String, Object> parametros = new java.util.HashMap<>(filtro.parametros());
		parametros.put("autor", soloPublicas ? -1L : usuario);
		parametros.put("retirada", EstadoPregunta.RETIRADA.id());
		// LIKE con '\' como escape por defecto en MySQL: se escapan los comodines del usuario
		parametros.put("patron", "%" + limpio.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
		parametros.put("numero", numero ? Long.parseLong(limpio) : -1L);
		return jdbc.sql("SELECT p.id, v.enunciado, p.estado_id FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id"
				+ " WHERE p.solo_en_examen = 0 AND p.obsoleta = 0 AND ((" + filtro.where() + ") OR (p.autor_id = :autor AND p.eliminado = 0"
				+ " AND p.estado_id <> :retirada)) AND (v.enunciado LIKE :patron OR p.id = :numero)"
				+ " ORDER BY p.id DESC LIMIT " + MAXIMO_BUSQUEDA)
				.params(parametros)
				.query((rs, i) -> new PreguntaEncontrada(rs.getLong(1), recortar(rs.getString(2)),
						ValorFijo.deId(EstadoPregunta.class, rs.getLong(3)).name()))
				.list();
	}

	/**
	 * Para explicar en un mensaje qué preguntas fallan sin revelar el texto de las que el
	 * usuario no puede ver.
	 *
	 * @param ids preguntas
	 * @return enunciado actual (recortado a 80 caracteres) de las que el usuario ve o son suyas
	 */
	@Transactional(readOnly = true)
	public Map<Long, String> enunciadosVisibles(Collection<Long> ids) {
		if (ids.isEmpty()) {
			return Map.of();
		}
		Long usuario = UsuarioActual.idOrNull();
		VisibilidadPreguntas filtro = VisibilidadPreguntas.para(usuario);
		Map<String, Object> parametros = new java.util.HashMap<>(filtro.parametros());
		parametros.put("ids", ids);
		parametros.put("autor", usuario == null ? -1L : usuario);
		Map<Long, String> resultado = new java.util.HashMap<>();
		// Sin el filtro de estado: también las propias en borrador o retiradas
		jdbc.sql("SELECT p.id, v.enunciado FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id"
				+ " WHERE p.id IN (:ids) AND ((" + filtro.where() + ") OR p.autor_id = :autor)")
				.params(parametros).query((rs, i) -> Map.entry(rs.getLong(1), rs.getString(2))).list()
				.forEach(e -> resultado.put(e.getKey(), e.getValue().length() > 80 ? e.getValue().substring(0, 80) + "…" : e.getValue()));
		return resultado;
	}

	private static String recortar(String texto) {
		return texto.length() > 200 ? texto.substring(0, 200) + "…" : texto;
	}

	private Optional<Long> elegir(PeticionAleatoria peticion, Collection<Long> excluir) {
		VisibilidadPreguntas filtro = alcance(peticion)
				.noRespondidasPor(Boolean.TRUE.equals(peticion.soloNuevas()) ? UsuarioActual.idOrNull() : null)
				.excluyendo(excluir);
		Map<String, Object> parametros = filtro.parametros();
		long total = jdbc.sql("SELECT COUNT(*) FROM pregunta p WHERE " + filtro.where()).params(parametros)
				.query(Long.class).single();
		if (total == 0) {
			return Optional.empty();
		}
		long desplazamiento = BarajadorOpciones.indiceAleatorio(total);
		return jdbc.sql("SELECT p.id FROM pregunta p WHERE " + filtro.where()
				+ " ORDER BY p.id LIMIT 1 OFFSET " + desplazamiento)
				.params(parametros).query(Long.class).optional();
	}

	/**
	 * Preguntas que pueden salir con unos filtros (sin «solo nuevas» ni exclusiones) y cuántas ha
	 * respondido ya el usuario actual.
	 *
	 * @param peticion filtros del sorteo
	 * @return total y vistas
	 */
	@Transactional(readOnly = true)
	public Cobertura cobertura(PeticionAleatoria peticion) {
		VisibilidadPreguntas todas = alcance(peticion);
		long total = jdbc.sql("SELECT COUNT(*) FROM pregunta p WHERE " + todas.where()).params(todas.parametros())
				.query(Long.class).single();
		VisibilidadPreguntas nuevas = alcance(peticion).noRespondidasPor(UsuarioActual.id());
		long sinVer = jdbc.sql("SELECT COUNT(*) FROM pregunta p WHERE " + nuevas.where()).params(nuevas.parametros())
				.query(Long.class).single();
		return new Cobertura(total, total - sinVer);
	}

	/**
	 * @return normas citadas por preguntas que puede practicar el usuario, de la más citada a la menos
	 */
	@Transactional(readOnly = true)
	public List<NormaConPreguntas> normasConPreguntas() {
		VisibilidadPreguntas v = VisibilidadPreguntas.para(UsuarioActual.idOrNull()).sueltas().soloTest(false);
		return jdbc.sql("SELECT n.id, n.titulo, COUNT(DISTINCT p.id) AS c FROM pregunta p"
				+ " JOIN pregunta_fundamento pf ON pf.pregunta_version_id = p.version_actual_id"
				+ " JOIN norma n ON n.id = pf.norma_id AND n.eliminado = 0 WHERE " + v.where()
				+ " GROUP BY n.id, n.titulo ORDER BY c DESC, n.titulo").params(v.parametros())
				.query((rs, i) -> new NormaConPreguntas(rs.getLong(1), rs.getString(2), rs.getLong(3))).list();
	}

	/**
	 * @param normaId norma
	 * @return sus artículos citados por preguntas que puede practicar el usuario, en orden
	 */
	@Transactional(readOnly = true)
	public List<ArticuloConPreguntas> articulos(long normaId) {
		VisibilidadPreguntas v = VisibilidadPreguntas.para(UsuarioActual.idOrNull()).sueltas().soloTest(false);
		Map<String, Object> parametros = new java.util.HashMap<>(v.parametros());
		parametros.put("normaArticulos", normaId);
		return jdbc.sql("SELECT " + VisibilidadPreguntas.NUMERO_ARTICULO + " AS n, COUNT(DISTINCT p.id) FROM pregunta p"
				+ " JOIN pregunta_fundamento pf ON pf.pregunta_version_id = p.version_actual_id AND pf.norma_id = :normaArticulos"
				+ " WHERE " + v.where() + " AND pf.articulo IS NOT NULL GROUP BY n HAVING n IS NOT NULL ORDER BY n")
				.params(parametros).query((rs, i) -> new ArticuloConPreguntas(rs.getLong(1), rs.getLong(2))).list();
	}

	/** Filtros comunes al sorteo y a la cobertura. */
	private VisibilidadPreguntas alcance(PeticionAleatoria peticion) {
		return VisibilidadPreguntas.para(UsuarioActual.idOrNull())
				.sueltas()
				.soloTest(Boolean.TRUE.equals(peticion.incluirDesarrollo()))
				.enCategorias(peticion.grupoId() == null ? peticion.categoriaIds() : favoritas(peticion.grupoId()))
				.enTemas(peticion.temaIds())
				.deOposicion(peticion.oposicionId())
				.conFundamento(peticion.normaId(), peticion.articuloDesde(), peticion.articuloHasta());
	}

	/** Categorías favoritas de un grupo del usuario, leídas en este momento (plan §2). */
	private Collection<Long> favoritas(long grupoId) {
		Long usuario = UsuarioActual.idOrNull();
		List<Long> favoritas = (usuario == null ? Optional.<List<Long>>empty() : accesoEmpresas.favoritasDeMiGrupo(usuario, grupoId))
				.orElseThrow(() -> ErrorNegocio.noEncontrado("grupo", grupoId));
		if (favoritas.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("grupo-sin-favoritas", "Tu grupo aún no tiene categorías favoritas.");
		}
		return favoritas;
	}

	/** Pública, o de una empresa a la que el usuario actual tiene acceso. */
	private boolean visibleParaUsuario(Pregunta p) {
		return p.getVisibilidad() == Visibilidad.PUBLICA || (p.getVisibilidad() == Visibilidad.EMPRESA
				&& p.getEmpresaId() != null && accesoEmpresas.puedeVer(UsuarioActual.idOrNull(), p.getEmpresaId()));
	}

	private static PreguntaPractica aPractica(Pregunta p) {
		PreguntaVersion v = p.getVersionActual();
		List<OpcionPractica> opciones = BarajadorOpciones.barajar(v.getOpciones()).stream()
				.map(o -> new OpcionPractica(o.getId(), o.getTexto())).toList();
		List<TemaReferencia> temas = p.getTemas().stream().sorted(Comparator.comparing(t -> t.getId()))
				.map(t -> new TemaReferencia(t.getId(), t.getTitulo(), t.getOposicion().getId(),
						t.getOposicion().getTitulo()))
				.toList();
		List<Referencia> oposiciones = temas.stream()
				.collect(Collectors.toMap(TemaReferencia::oposicionId, TemaReferencia::oposicionTitulo, (a, b) -> a,
						java.util.TreeMap::new))
				.entrySet().stream().map(e -> new Referencia(e.getKey(), e.getValue())).toList();
		return new PreguntaPractica(p.getId(), v.getId(), p.getTipo().name(), v.getEnunciado(), opciones,
				p.getCategorias().stream().sorted(Comparator.comparing(c -> c.getNombre()))
						.map(c -> new Referencia(c.getId(), c.getNombre())).toList(),
				temas, oposiciones, List.of(), p.getDificultad().name(), p.getOrigen().name(), p.getDetalleOrigen(),
				p.isRevisionVigencia());
	}
}
