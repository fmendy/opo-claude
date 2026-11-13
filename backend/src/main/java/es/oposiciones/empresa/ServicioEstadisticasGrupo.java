package es.oposiciones.empresa;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.empresa.EstadisticasGrupoDtos.Alumno;
import es.oposiciones.empresa.EstadisticasGrupoDtos.Categoria;
import es.oposiciones.empresa.EstadisticasGrupoDtos.CifrasGrupo;
import es.oposiciones.empresa.EstadisticasGrupoDtos.EstadisticasAlumno;
import es.oposiciones.empresa.EstadisticasGrupoDtos.EstadisticasGrupo;
import es.oposiciones.empresa.EstadisticasGrupoDtos.PuestoRanking;

/**
 * Panel de estadísticas de una empresa por grupo y alumno, y ranking opcional (plan §7.3 y
 * §7.5).
 *
 * <p>Una empresa solo ve lo relacionado con ella (plan §6): las respuestas de los alumnos
 * <b>actuales</b> del grupo a <b>preguntas de la empresa</b>, dadas <b>desde que entraron</b>
 * en el grupo. Al salir del grupo se borra la fila de {@code grupo_miembro} y todas sus
 * respuestas dejan de contar. Consultas de solo lectura en SQL sobre {@code respuesta_usuario}
 * (otro módulo), como el resto de estadísticas.</p>
 */
@Service
public class ServicioEstadisticasGrupo {

	private static final String AGREGADOS = """
			COUNT(r.id) AS respuestas, COALESCE(SUM(r.acierto), 0) AS aciertos,
			COALESCE(SUM(r.id IS NOT NULL AND r.opcion_id IS NULL), 0) AS blancos,
			AVG(r.tiempo_ms) AS tiempo_medio""";

	/** Respuestas que cuentan: de alumnos del grupo, a preguntas de la empresa, desde su entrada. */
	private static final String RESPUESTAS_DEL_GRUPO = """
			\sFROM grupo_miembro gm
			 JOIN respuesta_usuario r ON r.usuario_id = gm.usuario_id AND r.fecha >= gm.fecha_creacion
			 JOIN pregunta_version v ON v.id = r.pregunta_version_id
			 JOIN pregunta p ON p.id = v.pregunta_id AND p.empresa_id = :empresa
			WHERE gm.grupo_id = :grupo""";

	private final JdbcClient jdbc;
	private final ServicioGrupo grupos;
	private final MiembroGrupoRepositorio miembros;

	/**
	 * @param jdbc     consultas
	 * @param grupos   permisos sobre el grupo
	 * @param miembros pertenencia de los alumnos
	 */
	public ServicioEstadisticasGrupo(JdbcClient jdbc, ServicioGrupo grupos, MiembroGrupoRepositorio miembros) {
		this.jdbc = jdbc;
		this.grupos = grupos;
		this.miembros = miembros;
	}

	/**
	 * @param grupoId grupo de una empresa del equipo del usuario (si no, 404)
	 * @param desde   desde este instante (opcional)
	 * @param hasta   hasta este instante, excluido (opcional)
	 * @return total, por alumno y por categoría
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public EstadisticasGrupo deGrupo(long grupoId, Instant desde, Instant hasta) {
		Grupo g = grupos.gestionable(grupoId);
		Map<String, Object> p = parametros(g, desde, hasta);
		String fechas = filtroFechas(desde, hasta);

		CifrasGrupo total = cifras(jdbc.sql("SELECT " + AGREGADOS + RESPUESTAS_DEL_GRUPO + fechas).params(p).query()
				.singleRow());

		List<Alumno> alumnos = new ArrayList<>();
		// Todos los alumnos, también los que aún no han respondido (LEFT JOIN)
		jdbc.sql("SELECT gm.usuario_id, u.nick, gm.fecha_creacion AS desde, MAX(r.fecha) AS ultima, " + AGREGADOS
				+ " FROM grupo_miembro gm JOIN usuario u ON u.id = gm.usuario_id"
				+ " LEFT JOIN (respuesta_usuario r JOIN pregunta_version v ON v.id = r.pregunta_version_id"
				+ " JOIN pregunta p ON p.id = v.pregunta_id AND p.empresa_id = :empresa)"
				+ " ON r.usuario_id = gm.usuario_id AND r.fecha >= gm.fecha_creacion" + fechas
				+ " WHERE gm.grupo_id = :grupo GROUP BY gm.usuario_id, u.nick, gm.fecha_creacion ORDER BY aciertos DESC, u.nick")
				.params(p).query().listOfRows()
				.forEach(f -> alumnos.add(new Alumno(numero(f, "usuario_id"), (String) f.get("nick"), instante(f.get("desde")),
						instante(f.get("ultima")), cifras(f))));

		return new EstadisticasGrupo(grupoId, total, alumnos, porCategoria(p, fechas));
	}

	/**
	 * @param grupoId   grupo de una empresa del equipo del usuario
	 * @param usuarioId alumno actual del grupo (si no, 404)
	 * @param desde     desde (opcional)
	 * @param hasta     hasta, excluido (opcional)
	 * @return cifras del alumno y por categoría
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public EstadisticasAlumno deAlumno(long grupoId, long usuarioId, Instant desde, Instant hasta) {
		Grupo g = grupos.gestionable(grupoId);
		if (miembros.findByGrupoIdAndUsuarioId(grupoId, usuarioId).isEmpty()) {
			throw ErrorNegocio.noEncontrado("alumno", usuarioId);
		}
		Map<String, Object> p = parametros(g, desde, hasta);
		p.put("alumno", usuarioId);
		String fechas = filtroFechas(desde, hasta) + " AND gm.usuario_id = :alumno";
		Map<String, Object> fila = jdbc.sql("SELECT u.nick, " + AGREGADOS + RESPUESTAS_DEL_GRUPO.replace(
				"JOIN respuesta_usuario", "JOIN usuario u ON u.id = gm.usuario_id\n JOIN respuesta_usuario") + fechas
				+ " GROUP BY u.nick").params(p).query().listOfRows().stream().findFirst().orElse(Map.of());
		String nick = fila.containsKey("nick") ? (String) fila.get("nick")
				: jdbc.sql("SELECT nick FROM usuario WHERE id = ?").param(usuarioId).query(String.class).single();
		return new EstadisticasAlumno(usuarioId, nick, cifras(fila), porCategoria(p, fechas));
	}

	/**
	 * Clasificación del grupo para uno de sus alumnos, si la empresa la ha activado.
	 *
	 * @param grupoId grupo del que el usuario es alumno (si no, o si el ranking está apagado, 404)
	 * @return alumnos con alguna respuesta, de más a menos aciertos
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<PuestoRanking> ranking(long grupoId) {
		long yo = UsuarioActual.id();
		Map<String, Object> grupo = jdbc.sql("""
				SELECT g.empresa_id FROM grupo g JOIN grupo_miembro gm ON gm.grupo_id = g.id AND gm.usuario_id = :yo
				 JOIN empresa e ON e.id = g.empresa_id AND e.estado_id = 2 AND e.eliminado = 0
				 WHERE g.id = :grupo AND g.eliminado = 0 AND g.ranking_activo = 1""")
				.param("yo", yo).param("grupo", grupoId).query().listOfRows().stream().findFirst()
				.orElseThrow(() -> ErrorNegocio.noEncontrado("ranking", grupoId));
		Map<String, Object> p = new HashMap<>();
		p.put("grupo", grupoId);
		p.put("empresa", grupo.get("empresa_id"));
		List<PuestoRanking> puestos = new ArrayList<>();
		jdbc.sql("SELECT gm.usuario_id, u.nick, " + AGREGADOS + RESPUESTAS_DEL_GRUPO.replace("JOIN respuesta_usuario",
				"JOIN usuario u ON u.id = gm.usuario_id\n JOIN respuesta_usuario")
				+ " GROUP BY gm.usuario_id, u.nick ORDER BY aciertos DESC, respuestas ASC, u.nick")
				.params(p).query().listOfRows().forEach(f -> {
					CifrasGrupo c = cifras(f);
					puestos.add(new PuestoRanking(puestos.size() + 1, (String) f.get("nick"), c.aciertos(), c.respuestas(),
							c.porcentajeAcierto(), numero(f, "usuario_id") == yo));
				});
		return puestos;
	}

	private List<Categoria> porCategoria(Map<String, Object> p, String fechas) {
		List<Categoria> lista = new ArrayList<>();
		jdbc.sql("SELECT c.id, c.nombre, " + AGREGADOS + RESPUESTAS_DEL_GRUPO.replace("WHERE gm.grupo_id",
				"JOIN pregunta_categoria pc ON pc.pregunta_id = p.id\n JOIN categoria c ON c.id = pc.categoria_id AND c.eliminado = 0\n"
						+ "WHERE gm.grupo_id")
				+ fechas + " GROUP BY c.id, c.nombre ORDER BY c.nombre")
				.params(p).query().listOfRows()
				.forEach(f -> lista.add(new Categoria(numero(f, "id"), (String) f.get("nombre"), cifras(f))));
		return lista;
	}

	private static Map<String, Object> parametros(Grupo g, Instant desde, Instant hasta) {
		if (desde != null && hasta != null && !desde.isBefore(hasta)) {
			throw ErrorNegocio.reglaIncumplida("rango-fechas-invalido", "La fecha de inicio debe ser anterior a la de fin.");
		}
		Map<String, Object> p = new HashMap<>();
		p.put("grupo", g.getId());
		p.put("empresa", g.getEmpresaId());
		if (desde != null) {
			p.put("desde", LocalDateTime.ofInstant(desde, ZoneOffset.UTC));
		}
		if (hasta != null) {
			p.put("hasta", LocalDateTime.ofInstant(hasta, ZoneOffset.UTC));
		}
		return p;
	}

	private static String filtroFechas(Instant desde, Instant hasta) {
		return (desde == null ? "" : " AND r.fecha >= :desde") + (hasta == null ? "" : " AND r.fecha < :hasta");
	}

	private static CifrasGrupo cifras(Map<String, Object> f) {
		long respuestas = numero(f, "respuestas");
		long aciertos = numero(f, "aciertos");
		long blancos = numero(f, "blancos");
		Object tiempo = f.get("tiempo_medio");
		return new CifrasGrupo(respuestas, aciertos, respuestas - aciertos - blancos, blancos,
				respuestas == 0 ? null : Math.round(1000.0 * aciertos / respuestas) / 10.0,
				tiempo == null ? null : Math.round(((Number) tiempo).doubleValue()));
	}

	private static long numero(Map<String, Object> f, String columna) {
		Object v = f.get(columna);
		return v == null ? 0 : ((Number) v).longValue();
	}

	private static Instant instante(Object valor) {
		return switch (valor) {
			case null -> null;
			case Timestamp t -> t.toLocalDateTime().toInstant(ZoneOffset.UTC);
			case LocalDateTime l -> l.toInstant(ZoneOffset.UTC);
			default -> throw new IllegalStateException("Fecha inesperada: " + valor.getClass());
		};
	}
}
