package es.oposiciones.moderacion;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.empresa.AccesoEmpresas;
import es.oposiciones.moderacion.CatalogosModeracion.EstadoReporte;
import es.oposiciones.moderacion.CatalogosModeracion.MotivoReporte;
import es.oposiciones.moderacion.CatalogosModeracion.ResolucionReporte;
import es.oposiciones.moderacion.EventosModeracion.PreguntaEnRevision;
import es.oposiciones.moderacion.EventosModeracion.PreguntaModerada;
import es.oposiciones.moderacion.ModeracionDtos.DetalleRevision;
import es.oposiciones.moderacion.ModeracionDtos.ElementoCola;
import es.oposiciones.moderacion.ModeracionDtos.PeticionReporte;
import es.oposiciones.moderacion.ModeracionDtos.PeticionResolucion;
import es.oposiciones.moderacion.ModeracionDtos.RecuentoMotivo;
import es.oposiciones.moderacion.ModeracionDtos.ReporteAdmin;
import es.oposiciones.moderacion.ModeracionDtos.ReporteCreado;
import es.oposiciones.moderacion.ModeracionDtos.ReporteRecibido;
import es.oposiciones.moderacion.ModeracionDtos.ResultadoResolucion;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;
import es.oposiciones.pregunta.Pregunta;
import es.oposiciones.pregunta.PreguntaMapper;
import es.oposiciones.pregunta.PreguntaRepositorio;
import es.oposiciones.pregunta.PreguntaVersion;
import es.oposiciones.pregunta.PreguntaVersionRepositorio;

/**
 * Reportes y moderación (plan §2 "Reportes" y §7.4).
 *
 * <ol>
 * <li>Un usuario registrado reporta una pregunta visible con un motivo, una sola vez.</li>
 * <li>Con {@code opo.moderacion.reportes-para-revision} (3) reportes sin resolver, la
 * pregunta pasa a EN_REVISION y deja de salir en la práctica, exámenes y búsquedas
 * públicas (que solo muestran preguntas activas).</li>
 * <li>Un administrador resuelve todos los pendientes a la vez: descartar (vuelve a
 * activa), corregir (exige que ya exista una versión nueva, creada editando la pregunta)
 * o retirar.</li>
 * </ol>
 *
 * <p>Las operaciones que cambian el estado bloquean la fila de la pregunta para que dos
 * reportes simultáneos o un reporte y una resolución no se pisen.</p>
 */
@Service
public class ServicioModeracion {

	private final ReportePreguntaRepositorio reportes;
	private final PreguntaRepositorio preguntas;
	private final PreguntaVersionRepositorio versiones;
	private final PreguntaMapper mapper;
	private final JdbcClient jdbc;
	private final ApplicationEventPublisher eventos;
	private final Clock reloj;
	private final int umbral;
	private final AccesoEmpresas accesoEmpresas;

	/**
	 * @param reportes  repositorio de reportes
	 * @param preguntas repositorio de preguntas
	 * @param versiones repositorio de versiones
	 * @param mapper    conversor de preguntas
	 * @param jdbc      consultas de lectura
	 * @param eventos   publicador de eventos
	 * @param reloj     reloj UTC
	 * @param umbral    reportes sin resolver que mandan una pregunta a revisión
	 * @param accesoEmpresas acceso a las preguntas de empresa
	 */
	public ServicioModeracion(ReportePreguntaRepositorio reportes, PreguntaRepositorio preguntas,
			PreguntaVersionRepositorio versiones, PreguntaMapper mapper, JdbcClient jdbc,
			ApplicationEventPublisher eventos, Clock reloj,
			@Value("${opo.moderacion.reportes-para-revision:3}") int umbral, AccesoEmpresas accesoEmpresas) {
		this.reportes = reportes;
		this.preguntas = preguntas;
		this.versiones = versiones;
		this.mapper = mapper;
		this.jdbc = jdbc;
		this.eventos = eventos;
		this.reloj = reloj;
		this.umbral = umbral;
		this.accesoEmpresas = accesoEmpresas;
	}

	/**
	 * @param preguntaId pregunta
	 * @param peticion   motivo, comentario y versión vista
	 * @return reporte creado
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public ReporteCreado reportar(long preguntaId, PeticionReporte peticion) {
		long usuario = UsuarioActual.id();
		Pregunta p = preguntas.bloquear(preguntaId).orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", preguntaId));
		// Solo lo que el usuario puede haber visto: pública o de una empresa suya, y activa (o ya en revisión)
		boolean visible = (p.getVisibilidad() == Visibilidad.PUBLICA || (p.getVisibilidad() == Visibilidad.EMPRESA
				&& p.getEmpresaId() != null && accesoEmpresas.puedeVer(usuario, p.getEmpresaId())))
				&& (p.getEstado() == EstadoPregunta.ACTIVA || p.getEstado() == EstadoPregunta.EN_REVISION);
		if (!visible) {
			throw ErrorNegocio.noEncontrado("pregunta", preguntaId);
		}
		if (p.getAutorId().equals(usuario)) {
			throw ErrorNegocio.reglaIncumplida("reporte-propio",
					"No puedes reportar tus propias preguntas: edítalas directamente.");
		}
		MotivoReporte motivo = motivo(peticion.motivo());
		String comentario = Textos.limpiar(peticion.comentario());
		if (comentario != null) {
			comentario = TextoSeguro.exigir(comentario, "comentario");
		}
		if (motivo == MotivoReporte.OTRO && comentario == null) {
			throw ErrorNegocio.reglaIncumplida("comentario-obligatorio",
					"Si el motivo es «Otro», explica el problema en el comentario.");
		}
		long versionId = versionReportada(p, peticion.versionId());
		if (reportes.existsByUsuarioIdAndPreguntaId(usuario, preguntaId)) {
			throw new ErrorNegocio(HttpStatus.CONFLICT, "reporte-duplicado", "Ya has reportado esta pregunta.");
		}

		ReportePregunta reporte = reportes.saveAndFlush(
				new ReportePregunta(preguntaId, versionId, usuario, motivo, comentario));
		List<ReportePregunta> pendientes = reportes.findByPreguntaIdAndEstadoNot(preguntaId, EstadoReporte.RESUELTO);
		if (p.getEstado() == EstadoPregunta.ACTIVA && pendientes.size() >= umbral) {
			p.setEstado(EstadoPregunta.EN_REVISION);
			preguntas.saveAndFlush(p);
			eventos.publishEvent(new PreguntaEnRevision(preguntaId, p.getAutorId(), pendientes.size()));
		}
		if (p.getEstado() == EstadoPregunta.EN_REVISION) {
			pendientes.forEach(ReportePregunta::pasarARevision);
		}
		return new ReporteCreado(reporte.getId(), motivo.name(), reporte.getFechaCreacion());
	}

	/**
	 * Reportes recibidos por una pregunta, para su autor (sin decir quién reportó).
	 *
	 * @param preguntaId pregunta propia (o cualquiera, si es administrador)
	 * @return reportes del más reciente al más antiguo
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<ReporteRecibido> recibidos(long preguntaId) {
		Pregunta p = preguntas.findById(preguntaId).orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", preguntaId));
		if (!esAdmin() && !p.getAutorId().equals(UsuarioActual.id())) {
			throw ErrorNegocio.noEncontrado("pregunta", preguntaId);
		}
		List<ReportePregunta> lista = reportes.findByPreguntaIdOrderByIdDesc(preguntaId);
		Map<Long, Integer> numeros = numerosDeVersion(lista);
		return lista.stream().map(r -> new ReporteRecibido(r.getId(), r.getMotivo().name(), r.getComentario(),
				numeros.get(r.getPreguntaVersionId()), r.getEstado().name(), nombre(r.getResolucion()),
				r.getNotaResolucion(), r.getFechaCreacion())).toList();
	}

	/**
	 * Cola de revisión: preguntas con reportes sin resolver. Primero las que ya están en
	 * revisión (ocultas), después las que tienen más reportes y, a igualdad, las más antiguas.
	 *
	 * @param pageable página
	 * @return página de la cola
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Pagina<ElementoCola> cola(Pageable pageable) {
		long total = jdbc.sql("""
				SELECT COUNT(DISTINCT r.pregunta_id) FROM reporte_pregunta r
				  JOIN pregunta p ON p.id = r.pregunta_id AND p.eliminado = 0
				 WHERE r.estado_id <> 3""").query(Long.class).single();
		List<Map<String, Object>> filas = jdbc.sql("""
				SELECT p.id, v.enunciado, e.codigo AS estado, v.numero_version, COUNT(*) AS pendientes,
				       MIN(r.fecha_creacion) AS primero
				  FROM reporte_pregunta r
				  JOIN pregunta p ON p.id = r.pregunta_id AND p.eliminado = 0
				  JOIN pregunta_version v ON v.id = p.version_actual_id
				  JOIN cat_estado_pregunta e ON e.id = p.estado_id
				 WHERE r.estado_id <> 3
				 GROUP BY p.id
				 ORDER BY p.estado_id = 4 DESC, pendientes DESC, primero, p.id
				 LIMIT :tamano OFFSET :desplazamiento""")
				.param("tamano", pageable.getPageSize())
				.param("desplazamiento", pageable.getOffset())
				.query().listOfRows();

		Map<Long, List<RecuentoMotivo>> motivos = new HashMap<>();
		if (!filas.isEmpty()) {
			Set<Long> ids = filas.stream().map(f -> ((Number) f.get("id")).longValue()).collect(Collectors.toSet());
			jdbc.sql("""
					SELECT r.pregunta_id, m.codigo, COUNT(*) AS total FROM reporte_pregunta r
					  JOIN cat_motivo_reporte m ON m.id = r.motivo_id
					 WHERE r.estado_id <> 3 AND r.pregunta_id IN (:ids)
					 GROUP BY r.pregunta_id, m.codigo, m.orden ORDER BY total DESC, m.orden""")
					.param("ids", ids).query().listOfRows()
					.forEach(f -> motivos.computeIfAbsent(((Number) f.get("pregunta_id")).longValue(), k -> new ArrayList<>())
							.add(new RecuentoMotivo((String) f.get("codigo"), ((Number) f.get("total")).longValue())));
		}

		List<ElementoCola> contenido = filas.stream().map(f -> {
			long id = ((Number) f.get("id")).longValue();
			return new ElementoCola(id, (String) f.get("enunciado"), (String) f.get("estado"),
					((Number) f.get("numero_version")).intValue(), ((Number) f.get("pendientes")).longValue(),
					instante(f.get("primero")), motivos.getOrDefault(id, List.of()));
		}).toList();
		int paginas = pageable.getPageSize() == 0 ? 0 : (int) Math.ceil((double) total / pageable.getPageSize());
		return new Pagina<>(contenido, pageable.getPageNumber(), pageable.getPageSize(), total, paginas);
	}

	/**
	 * @param preguntaId pregunta
	 * @return pregunta con la respuesta correcta y todos sus reportes
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public DetalleRevision detalle(long preguntaId) {
		Pregunta p = preguntas.findById(preguntaId).orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", preguntaId));
		List<ReportePregunta> lista = reportes.findByPreguntaIdOrderByIdDesc(preguntaId);
		Map<Long, Integer> numeros = numerosDeVersion(lista);
		Map<Long, String> nicks = nicks(lista);
		List<ReporteAdmin> dtos = lista.stream()
				.sorted(Comparator.comparing((ReportePregunta r) -> r.getEstado() == EstadoReporte.RESUELTO))
				.map(r -> new ReporteAdmin(r.getId(), r.getMotivo().name(), r.getComentario(),
						numeros.get(r.getPreguntaVersionId()), r.getUsuarioId(), nicks.get(r.getUsuarioId()),
						r.getEstado().name(), nombre(r.getResolucion()), r.getNotaResolucion(), r.getFechaCreacion(),
						r.getFechaResolucion()))
				.toList();
		return new DetalleRevision(mapper.aDetalle(p), dtos);
	}

	/**
	 * Resuelve todos los reportes pendientes de la pregunta.
	 *
	 * @param preguntaId pregunta
	 * @param peticion   resolución, nota y versión leída
	 * @return estado final
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public ResultadoResolucion resolver(long preguntaId, PeticionResolucion peticion) {
		Pregunta p = preguntas.bloquear(preguntaId).orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", preguntaId));
		p.comprobarVersion(peticion.version());
		ResolucionReporte resolucion = enumerado(ResolucionReporte.class, peticion.resolucion(), "resolución");
		List<ReportePregunta> pendientes = reportes.findByPreguntaIdAndEstadoNot(preguntaId, EstadoReporte.RESUELTO);
		if (pendientes.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("sin-reportes-pendientes", "Esta pregunta no tiene reportes pendientes.");
		}
		String nota = Textos.limpiar(peticion.nota());
		if (nota != null) {
			nota = TextoSeguro.exigir(nota, "nota");
		}

		switch (resolucion) {
			case DESCARTADO -> reactivar(p);
			case CORREGIDA -> {
				Long actual = p.getVersionActual().getId();
				if (pendientes.stream().anyMatch(r -> r.getPreguntaVersionId().equals(actual))) {
					throw ErrorNegocio.reglaIncumplida("sin-version-nueva",
							"Los reportes se refieren a la versión actual. Edita la pregunta para crear la versión"
									+ " corregida y después resuelve como corregida.");
				}
				reactivar(p);
			}
			case RETIRADA -> p.setEstado(EstadoPregunta.RETIRADA);
		}
		Instant ahora = reloj.instant();
		long admin = UsuarioActual.id();
		for (ReportePregunta r : pendientes) {
			r.resolver(resolucion, nota, admin, ahora);
		}
		preguntas.saveAndFlush(p);
		eventos.publishEvent(new PreguntaModerada(preguntaId, p.getAutorId(), resolucion, nota));
		return new ResultadoResolucion(p.getEstado().name(), pendientes.size());
	}

	/** Una pregunta en revisión vuelve a mostrarse; en cualquier otro estado se deja como está. */
	private static void reactivar(Pregunta p) {
		if (p.getEstado() == EstadoPregunta.EN_REVISION) {
			p.setEstado(EstadoPregunta.ACTIVA);
		}
	}

	private long versionReportada(Pregunta p, Long versionId) {
		if (versionId == null) {
			return p.getVersionActual().getId();
		}
		PreguntaVersion v = versiones.findById(versionId)
				.filter(x -> x.getPregunta().getId().equals(p.getId()))
				.orElseThrow(() -> ErrorNegocio.reglaIncumplida("version-de-otra-pregunta",
						"La versión indicada no pertenece a esta pregunta."));
		return v.getId();
	}

	private Map<Long, Integer> numerosDeVersion(List<ReportePregunta> lista) {
		Set<Long> ids = lista.stream().map(ReportePregunta::getPreguntaVersionId).collect(Collectors.toSet());
		return versiones.findAllById(ids).stream()
				.collect(Collectors.toMap(PreguntaVersion::getId, PreguntaVersion::getNumeroVersion));
	}

	private Map<Long, String> nicks(List<ReportePregunta> lista) {
		Set<Long> ids = lista.stream().map(ReportePregunta::getUsuarioId).filter(Objects::nonNull)
				.collect(Collectors.toSet());
		if (ids.isEmpty()) {
			return Map.of();
		}
		return jdbc.sql("SELECT id, nick FROM usuario WHERE id IN (:ids)").param("ids", ids).query().listOfRows()
				.stream().collect(Collectors.toMap(f -> ((Number) f.get("id")).longValue(), f -> (String) f.get("nick")));
	}

	private static MotivoReporte motivo(String codigo) {
		return enumerado(MotivoReporte.class, codigo, "motivo de reporte");
	}

	private static <E extends Enum<E>> E enumerado(Class<E> tipo, String codigo, String nombre) {
		try {
			return Enum.valueOf(tipo, codigo.strip());
		} catch (IllegalArgumentException e) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido",
					"'" + codigo + "' no es un valor válido de " + nombre + ".");
		}
	}

	private static String nombre(Enum<?> valor) {
		return valor == null ? null : valor.name();
	}

	private static Instant instante(Object valor) {
		return switch (valor) {
			case null -> null;
			case Instant i -> i;
			case LocalDateTime l -> l.toInstant(ZoneOffset.UTC);
			case java.sql.Timestamp t -> t.toInstant();
			default -> throw new IllegalStateException("Fecha inesperada: " + valor.getClass());
		};
	}

	private static boolean esAdmin() {
		return UsuarioActual.tieneRol("ADMINISTRADOR");
	}
}
