package es.oposiciones.examen;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.empresa.AccesoEmpresas;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;
import jakarta.validation.constraints.NotNull;

/**
 * Plantillas de examen asignadas a los grupos de una empresa con fecha de apertura y de
 * cierre (plan §4.7). Las asigna el equipo de la empresa (plantillas de la empresa o
 * públicas); los alumnos del grupo las ven en «Mis grupos» y pueden hacerlas mientras el plazo
 * está abierto ({@link ServicioPlantilla#visible}).
 */
@Service
public class ServicioAsignaciones {

	/** Momento del plazo respecto a ahora. */
	public enum Plazo {
		/** Aún no ha abierto. */
		PROXIMA,
		/** Se puede hacer. */
		ABIERTA,
		/** Ya ha cerrado. */
		CERRADA
	}

	/**
	 * @param plantillaId plantilla de la empresa del grupo, o pública
	 * @param apertura    desde cuándo (vacío = ya)
	 * @param cierre      hasta cuándo, excluido (vacío = sin cierre)
	 */
	public record PeticionAsignacion(@NotNull Long plantillaId, Instant apertura, Instant cierre) {
	}

	/**
	 * Plantilla asignada vista por la empresa o por un alumno.
	 *
	 * @param id              asignación
	 * @param grupoId         grupo
	 * @param grupoTitulo     nombre del grupo
	 * @param empresaNombre   empresa
	 * @param plantillaId     plantilla
	 * @param titulo          título de la plantilla
	 * @param numPreguntas    preguntas
	 * @param duracionMinutos tiempo del simulacro (null = sin límite)
	 * @param apertura        apertura
	 * @param cierre          cierre
	 * @param plazo           PROXIMA, ABIERTA o CERRADA
	 */
	public record ExamenAsignado(long id, long grupoId, String grupoTitulo, String empresaNombre, long plantillaId,
			String titulo, int numPreguntas, Integer duracionMinutos, Instant apertura, Instant cierre, Plazo plazo) {
	}

	private final AsignacionPlantillaRepositorio asignaciones;
	private final PlantillaExamenRepositorio plantillas;
	private final AccesoEmpresas accesoEmpresas;
	private final JdbcClient jdbc;
	private final Clock reloj;
	private final org.springframework.context.ApplicationEventPublisher eventos;

	/**
	 * @param asignaciones   repositorio de asignaciones
	 * @param plantillas     repositorio de plantillas
	 * @param accesoEmpresas equipo de cada empresa
	 * @param jdbc           nombres de grupos y empresas, y grupos del alumno
	 * @param reloj          reloj UTC
	 * @param eventos        avisos (examen asignado)
	 */
	public ServicioAsignaciones(AsignacionPlantillaRepositorio asignaciones, PlantillaExamenRepositorio plantillas,
			AccesoEmpresas accesoEmpresas, JdbcClient jdbc, Clock reloj,
			org.springframework.context.ApplicationEventPublisher eventos) {
		this.asignaciones = asignaciones;
		this.plantillas = plantillas;
		this.accesoEmpresas = accesoEmpresas;
		this.jdbc = jdbc;
		this.reloj = reloj;
		this.eventos = eventos;
	}

	/**
	 * @param grupoId grupo de una empresa del equipo del usuario (si no, 404)
	 * @return sus plantillas asignadas
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<ExamenAsignado> delGrupo(long grupoId) {
		exigirEquipo(grupoId);
		return aDtos(asignaciones.findByGrupoIdOrderByFechaAperturaAscIdAsc(grupoId));
	}

	/**
	 * @param grupoId  grupo de una empresa del equipo del usuario
	 * @param peticion plantilla y plazo
	 * @return asignación creada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public ExamenAsignado asignar(long grupoId, PeticionAsignacion peticion) {
		long empresa = exigirEquipo(grupoId);
		PlantillaExamen p = plantillas.findById(peticion.plantillaId())
				.filter(x -> x.getVisibilidad() == Visibilidad.PUBLICA
						|| (x.getVisibilidad() == Visibilidad.EMPRESA && Long.valueOf(empresa).equals(x.getEmpresaId())))
				.orElseThrow(() -> ErrorNegocio.noEncontrado("plantilla", peticion.plantillaId()));
		if (peticion.apertura() != null && peticion.cierre() != null && !peticion.apertura().isBefore(peticion.cierre())) {
			throw ErrorNegocio.reglaIncumplida("rango-fechas-invalido", "La apertura debe ser anterior al cierre.");
		}
		if (asignaciones.existsByGrupoIdAndPlantillaId(grupoId, p.getId())) {
			throw ErrorNegocio.reglaIncumplida("ya-asignada", "Esa plantilla ya está asignada al grupo.");
		}
		AsignacionPlantilla a = new AsignacionPlantilla(grupoId, p.getId());
		a.setFechaApertura(peticion.apertura());
		a.setFechaCierre(peticion.cierre());
		ExamenAsignado dto = aDtos(List.of(asignaciones.saveAndFlush(a))).getFirst();
		eventos.publishEvent(new EventosExamen.ExamenAsignado(grupoId, p.getId(), p.getTitulo(), a.getFechaApertura(),
				a.getFechaCierre()));
		return dto;
	}

	/**
	 * @param grupoId      grupo
	 * @param asignacionId asignación que se retira
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void quitar(long grupoId, long asignacionId) {
		exigirEquipo(grupoId);
		AsignacionPlantilla a = asignaciones.findById(asignacionId).filter(x -> x.getGrupoId() == grupoId)
				.orElseThrow(() -> ErrorNegocio.noEncontrado("asignación", asignacionId));
		asignaciones.delete(a);
	}

	/**
	 * @return exámenes asignados a los grupos de los que el usuario es alumno (empresas verificadas)
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<ExamenAsignado> misExamenes() {
		List<Long> grupos = jdbc.sql("""
				SELECT gm.grupo_id FROM grupo_miembro gm JOIN grupo g ON g.id = gm.grupo_id AND g.eliminado = 0
				  JOIN empresa e ON e.id = g.empresa_id AND e.estado_id = 2 AND e.eliminado = 0
				 WHERE gm.usuario_id = ?""").param(UsuarioActual.id()).query(Long.class).list();
		if (grupos.isEmpty()) {
			return List.of();
		}
		return aDtos(asignaciones.findByGrupoIdIn(grupos)).stream()
				.sorted(java.util.Comparator.comparing(ExamenAsignado::plazo)
						.thenComparing(e -> e.cierre() == null ? Instant.MAX : e.cierre()))
				.toList();
	}

	private long exigirEquipo(long grupoId) {
		Long empresa = accesoEmpresas.empresaDeGrupo(grupoId).orElse(null);
		if (empresa == null || !accesoEmpresas.gestiona(UsuarioActual.id(), empresa)) {
			throw ErrorNegocio.noEncontrado("grupo", grupoId);
		}
		return empresa;
	}

	private List<ExamenAsignado> aDtos(List<AsignacionPlantilla> lista) {
		if (lista.isEmpty()) {
			return List.of();
		}
		Map<Long, String[]> grupos = new HashMap<>();
		jdbc.sql("SELECT g.id, g.titulo, e.nombre FROM grupo g JOIN empresa e ON e.id = g.empresa_id WHERE g.id IN (:ids)")
				.param("ids", lista.stream().map(AsignacionPlantilla::getGrupoId).toList())
				.query((rs, i) -> Map.entry(rs.getLong(1), new String[] { rs.getString(2), rs.getString(3) })).list()
				.forEach(e -> grupos.put(e.getKey(), e.getValue()));
		Map<Long, PlantillaExamen> porId = new HashMap<>();
		plantillas.findAllById(lista.stream().map(AsignacionPlantilla::getPlantillaId).toList()).forEach(p -> porId.put(p.getId(), p));
		Instant ahora = reloj.instant();
		return lista.stream().filter(a -> porId.containsKey(a.getPlantillaId()) && grupos.containsKey(a.getGrupoId())).map(a -> {
			PlantillaExamen p = porId.get(a.getPlantillaId());
			String[] g = grupos.get(a.getGrupoId());
			Plazo plazo = a.abierta(ahora) ? Plazo.ABIERTA
					: a.getFechaApertura() != null && a.getFechaApertura().isAfter(ahora) ? Plazo.PROXIMA : Plazo.CERRADA;
			return new ExamenAsignado(a.getId(), a.getGrupoId(), g[0], g[1], p.getId(), p.getTitulo(), p.getNumPreguntas(),
					p.getDuracionMinutos(), a.getFechaApertura(), a.getFechaCierre(), plazo);
		}).toList();
	}
}
