package es.oposiciones.estudio;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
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
import es.oposiciones.comun.web.Calendario;
import es.oposiciones.comun.web.Calendario.Evento;
import es.oposiciones.oposicion.ServicioConvocatoria;
import es.oposiciones.pregunta.VisibilidadPreguntas;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Plan de estudio: el temario de una convocatoria repartido por semanas desde la semana actual
 * hasta la fecha del examen, dejando las últimas semanas para repaso y simulacros. El usuario marca
 * cada tema como estudiado; si cambia la fecha del examen, los temas pendientes se vuelven a
 * repartir desde la semana actual. Datos personales de uso: sin Envers, se exportan y se borran con
 * la cuenta.
 */
@Service
public class ServicioPlanEstudio {

	/** Planes por usuario, como mucho. */
	static final int MAXIMO_PLANES = 10;

	/** Un plan llega como mucho a cinco años vista. */
	static final int MAXIMO_SEMANAS = 260;

	/**
	 * @param temaId           tema
	 * @param numero           número oficial del tema en la convocatoria
	 * @param titulo           título
	 * @param semana           semana del plan en que toca
	 * @param completado       si el usuario lo ha marcado como estudiado
	 * @param fechaCompletado  cuándo lo marcó
	 * @param respondidas      preguntas de este tema que ha respondido (todas sus respuestas)
	 * @param aciertos         de ellas, acertadas
	 * @param preguntas        preguntas de test del tema que puede practicar (las que salen en la práctica)
	 * @param vistas           de ellas, cuántas distintas ha respondido alguna vez
	 * @param minutosEstudio   minutos de sesiones de estudio anotadas en este tema
	 */
	public record TemaPlan(long temaId, int numero, String titulo, int semana, boolean completado,
			Instant fechaCompletado, int respondidas, int aciertos, int preguntas, int vistas, int minutosEstudio) {
	}

	/**
	 * @param numero semana del plan (1 = la del inicio)
	 * @param inicio lunes
	 * @param fin    domingo
	 * @param repaso si es una de las semanas finales de repaso
	 * @param temas  temas que tocan esa semana
	 */
	public record SemanaPlan(int numero, LocalDate inicio, LocalDate fin, boolean repaso, List<TemaPlan> temas) {
	}

	/**
	 * @param id                 plan
	 * @param convocatoriaId     convocatoria cuyo temario se estudia
	 * @param convocatoriaTitulo su título
	 * @param oposicionId        oposición
	 * @param oposicionTitulo    su título
	 * @param fechaInicio        lunes de la semana 1
	 * @param fechaExamen        fecha del examen
	 * @param semanasRepaso      semanas finales de repaso
	 * @param semanas            semanas del plan (hasta la del examen)
	 * @param semanaActual       semana en curso (0 si aún no ha empezado; mayor que {@code semanas} si ya pasó)
	 * @param diasParaExamen     días que faltan (negativo si ya pasó)
	 * @param temas              temas del plan
	 * @param completados        temas marcados como estudiados
	 * @param atrasados          temas pendientes de semanas ya pasadas
	 * @param temasSemana        temas de la semana en curso
	 */
	public record PlanResumen(long id, long convocatoriaId, String convocatoriaTitulo, long oposicionId,
			String oposicionTitulo, LocalDate fechaInicio, LocalDate fechaExamen, int semanasRepaso, int semanas,
			int semanaActual, long diasParaExamen, int temas, int completados, int atrasados, List<TemaPlan> temasSemana) {
	}

	/**
	 * @param resumen datos del plan
	 * @param semanas semanas con sus temas
	 */
	public record PlanDto(PlanResumen resumen, List<SemanaPlan> semanas) {
	}

	/**
	 * @param convocatoriaId convocatoria cuyo temario se estudia
	 * @param fechaExamen    fecha (prevista) del examen
	 * @param semanasRepaso  semanas finales de repaso (por defecto 2)
	 */
	public record PeticionPlan(@NotNull Long convocatoriaId, @NotNull LocalDate fechaExamen,
			@Min(0) @Max(26) Integer semanasRepaso) {
	}

	/**
	 * @param fechaExamen   nueva fecha del examen
	 * @param semanasRepaso semanas finales de repaso (por defecto, las que tenía)
	 */
	public record PeticionCambioPlan(@NotNull LocalDate fechaExamen, @Min(0) @Max(26) Integer semanasRepaso) {
	}

	/**
	 * @param completado si el tema queda como estudiado
	 */
	public record PeticionTemaPlan(@NotNull Boolean completado) {
	}

	private record FilaPlan(long id, long usuarioId, long convocatoriaId, String convocatoriaTitulo, long oposicionId,
			String oposicionTitulo, LocalDate inicio, LocalDate examen, int repaso) {
	}

	private final JdbcClient jdbc;
	private final Clock reloj;

	/**
	 * @param jdbc  sentencias
	 * @param reloj reloj UTC
	 */
	public ServicioPlanEstudio(JdbcClient jdbc, Clock reloj) {
		this.jdbc = jdbc;
		this.reloj = reloj;
	}

	/**
	 * @param zona zona horaria IANA del usuario (por defecto Europe/Madrid)
	 * @return planes del usuario, del examen más próximo al más lejano
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<PlanResumen> mios(String zona) {
		LocalDate hoy = hoy(zona);
		return filas("p.usuario_id = ?", UsuarioActual.id()).stream().map(f -> resumen(f, temas(f), hoy)).toList();
	}

	/**
	 * Planes de un usuario sin pasar por la sesión (el recordatorio semanal por Telegram).
	 *
	 * @param usuarioId usuario
	 * @param hoy       día de referencia
	 * @return sus planes, del examen más próximo al más lejano
	 */
	@Transactional(readOnly = true)
	public List<PlanResumen> resumenesDe(long usuarioId, LocalDate hoy) {
		return filas("p.usuario_id = ?", usuarioId).stream().map(f -> resumen(f, temas(f), hoy)).toList();
	}

	/**
	 * @param id   plan propio
	 * @param zona zona horaria
	 * @return plan con sus semanas
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public PlanDto obtener(long id, String zona) {
		return dto(propio(id), hoy(zona));
	}

	/**
	 * Calendario del plan: cada semana (el lunes, con sus temas o como semana de repaso), el día del
	 * examen (con aviso una semana y un día antes) y el plazo de solicitud de su convocatoria si se
	 * conoce. Los UID son estables: reimportarlo tras cambiar la fecha actualiza los eventos.
	 *
	 * @param id          plan propio
	 * @param zona        zona horaria
	 * @param urlFrontend dirección de la web, para enlazar el plan
	 * @return calendario
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public Calendario calendario(long id, String zona, String urlFrontend) {
		FilaPlan f = propio(id);
		PlanDto plan = dto(f, hoy(zona));
		String url = urlFrontend + "/plan/" + f.id();
		Calendario calendario = new Calendario("Plan: " + f.oposicionTitulo(), reloj.instant());
		for (SemanaPlan s : plan.semanas()) {
			String titulo;
			StringBuilder descripcion = new StringBuilder();
			if (!s.temas().isEmpty()) {
				titulo = "Semana " + s.numero() + " del plan: "
						+ (s.temas().size() == 1 ? "tema " : "temas ")
						+ String.join(", ", s.temas().stream().map(t -> String.valueOf(t.numero())).toList());
				s.temas().forEach(t -> descripcion.append("Tema ").append(t.numero()).append(". ").append(t.titulo())
						.append('\n'));
			} else if (s.repaso()) {
				titulo = "Semana " + s.numero() + " del plan: repaso y simulacros";
			} else {
				continue;
			}
			descripcion.append(f.oposicionTitulo());
			calendario.con(new Evento("plan-" + f.id() + "-semana-" + s.numero(), s.inicio(), s.inicio(), titulo,
					descripcion.toString(), url, List.of()));
		}
		calendario.con(new Evento("plan-" + f.id() + "-examen", f.examen(), f.examen(), "Examen: " + f.oposicionTitulo(),
				f.convocatoriaTitulo(), url, List.of(7, 1)));
		jdbc.sql("""
				SELECT c.inicio_solicitud, c.fin_solicitud, c.enlace_boe FROM convocatoria c
				 WHERE c.id = ? AND c.eliminado = 0""").param(f.convocatoriaId())
				.query(rs -> {
					ServicioConvocatoria.eventosPlazo(f.convocatoriaId(), f.oposicionTitulo(), f.convocatoriaTitulo(),
							rs.getObject(1, LocalDate.class), rs.getObject(2, LocalDate.class), rs.getString(3),
							urlFrontend + "/oposiciones/" + f.oposicionId()).forEach(calendario::con);
				});
		return calendario;
	}

	/**
	 * Crea el plan repartiendo el temario de la convocatoria desde la semana actual.
	 *
	 * @param p    convocatoria, fecha del examen y semanas de repaso
	 * @param zona zona horaria
	 * @return plan creado
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PlanDto crear(PeticionPlan p, String zona) {
		long usuario = UsuarioActual.id();
		LocalDate hoy = hoy(zona);
		LocalDate inicio = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		exigirFecha(p.fechaExamen(), hoy, inicio);
		boolean existe = jdbc.sql("SELECT COUNT(*) FROM convocatoria WHERE id = ? AND eliminado = 0")
				.param(p.convocatoriaId()).query(Long.class).single() > 0;
		if (!existe) {
			throw ErrorNegocio.noEncontrado("convocatoria", p.convocatoriaId());
		}
		if (jdbc.sql("SELECT COUNT(*) FROM plan_estudio WHERE usuario_id = ? AND convocatoria_id = ?")
				.params(usuario, p.convocatoriaId()).query(Long.class).single() > 0) {
			throw ErrorNegocio.reglaIncumplida("plan-duplicado", "Ya tienes un plan para esa convocatoria: cámbialo o bórralo.");
		}
		if (jdbc.sql("SELECT COUNT(*) FROM plan_estudio WHERE usuario_id = ?").param(usuario).query(Long.class).single()
				>= MAXIMO_PLANES) {
			throw ErrorNegocio.reglaIncumplida("demasiados-planes", "Puedes tener como mucho " + MAXIMO_PLANES + " planes.");
		}
		List<long[]> temario = jdbc.sql("""
				SELECT ct.tema_id, ct.numero_orden FROM convocatoria_tema ct JOIN tema t ON t.id = ct.tema_id AND t.eliminado = 0
				 WHERE ct.convocatoria_id = ? ORDER BY ct.numero_orden""").param(p.convocatoriaId())
				.query((rs, i) -> new long[] { rs.getLong(1), rs.getInt(2) }).list();
		if (temario.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("convocatoria-sin-temario", "La convocatoria no tiene temario.");
		}
		int repaso = p.semanasRepaso() == null ? 2 : p.semanasRepaso();
		Timestamp ahora = Timestamp.from(reloj.instant());
		var claves = new org.springframework.jdbc.support.GeneratedKeyHolder();
		jdbc.sql("""
				INSERT INTO plan_estudio (usuario_id, convocatoria_id, fecha_inicio, fecha_examen, semanas_repaso,
				                          fecha_creacion, fecha_modificacion) VALUES (?, ?, ?, ?, ?, ?, ?)""")
				.params(usuario, p.convocatoriaId(), Date.valueOf(inicio), Date.valueOf(p.fechaExamen()), repaso, ahora, ahora)
				.update(claves);
		long id = claves.getKey().longValue();
		int[] semanas = repartir(temario.size(), 1, semanasEstudio(inicio, p.fechaExamen(), repaso));
		for (int n = 0; n < temario.size(); n++) {
			jdbc.sql("INSERT INTO plan_estudio_tema (plan_id, tema_id, semana, orden) VALUES (?, ?, ?, ?)")
					.params(id, temario.get(n)[0], semanas[n], temario.get(n)[1]).update();
		}
		return dto(propio(id), hoy);
	}

	/**
	 * Cambia la fecha del examen o las semanas de repaso y vuelve a repartir los temas pendientes
	 * desde la semana actual (los estudiados se quedan donde estaban).
	 *
	 * @param id   plan propio
	 * @param p    nueva fecha y semanas de repaso
	 * @param zona zona horaria
	 * @return plan repartido
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PlanDto cambiar(long id, PeticionCambioPlan p, String zona) {
		FilaPlan f = propio(id);
		LocalDate hoy = hoy(zona);
		exigirFecha(p.fechaExamen(), hoy, f.inicio());
		int repaso = p.semanasRepaso() == null ? f.repaso() : p.semanasRepaso();
		jdbc.sql("UPDATE plan_estudio SET fecha_examen = ?, semanas_repaso = ?, fecha_modificacion = ? WHERE id = ?")
				.params(Date.valueOf(p.fechaExamen()), repaso, Timestamp.from(reloj.instant()), id).update();
		int actual = Math.max(1, semana(f.inicio(), hoy));
		int ultima = Math.max(actual, semanasEstudio(f.inicio(), p.fechaExamen(), repaso));
		List<Long> pendientes = jdbc.sql("""
				SELECT tema_id FROM plan_estudio_tema WHERE plan_id = ? AND fecha_completado IS NULL ORDER BY orden""")
				.param(id).query(Long.class).list();
		int[] semanas = repartir(pendientes.size(), actual, ultima);
		for (int n = 0; n < pendientes.size(); n++) {
			jdbc.sql("UPDATE plan_estudio_tema SET semana = ? WHERE plan_id = ? AND tema_id = ?")
					.params(semanas[n], id, pendientes.get(n)).update();
		}
		return dto(propio(id), hoy);
	}

	/**
	 * @param id      plan propio
	 * @param temaId  tema del plan
	 * @param p       si queda estudiado
	 * @param zona    zona horaria
	 * @return plan actualizado
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PlanDto marcarTema(long id, long temaId, PeticionTemaPlan p, String zona) {
		propio(id);
		int n = jdbc.sql("UPDATE plan_estudio_tema SET fecha_completado = ? WHERE plan_id = ? AND tema_id = ?")
				.params(p.completado() ? Timestamp.from(reloj.instant()) : null, id, temaId).update();
		if (n == 0) {
			throw ErrorNegocio.noEncontrado("tema del plan", temaId);
		}
		return dto(propio(id), hoy(zona));
	}

	/**
	 * @param id plan propio
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void eliminar(long id) {
		propio(id);
		jdbc.sql("DELETE FROM plan_estudio WHERE id = ?").param(id).update();
	}

	// --- Reparto ---

	/**
	 * Reparte {@code n} temas en orden entre las semanas {@code desde}..{@code hasta}, lo más
	 * igualado posible (las primeras semanas se llevan los que sobran).
	 */
	static int[] repartir(int n, int desde, int hasta) {
		int semanas = Math.max(1, hasta - desde + 1);
		int[] resultado = new int[n];
		for (int i = 0; i < n; i++) {
			resultado[i] = desde + (int) ((long) i * semanas / Math.max(1, n));
		}
		return resultado;
	}

	/** Semanas de estudio: todas las del plan salvo las de repaso (al menos una). */
	static int semanasEstudio(LocalDate inicio, LocalDate examen, int repaso) {
		int total = semana(inicio, examen);
		return Math.max(1, total - repaso);
	}

	/** Semana del plan (1 = la de {@code inicio}) en que cae un día. */
	static int semana(LocalDate inicio, LocalDate dia) {
		return (int) Math.floorDiv(ChronoUnit.DAYS.between(inicio, dia), 7) + 1;
	}

	private static void exigirFecha(LocalDate examen, LocalDate hoy, LocalDate inicio) {
		if (!examen.isAfter(hoy)) {
			throw ErrorNegocio.reglaIncumplida("fecha-examen-pasada", "La fecha del examen debe ser posterior a hoy.");
		}
		if (semana(inicio, examen) > MAXIMO_SEMANAS) {
			throw ErrorNegocio.reglaIncumplida("fecha-examen-lejana", "El plan puede durar como mucho cinco años.");
		}
	}

	// --- Consultas ---

	private FilaPlan propio(long id) {
		return filas("p.id = ? AND p.usuario_id = ?", id, UsuarioActual.id()).stream().findFirst()
				.orElseThrow(() -> ErrorNegocio.noEncontrado("plan de estudio", id));
	}

	private List<FilaPlan> filas(String filtro, Object... parametros) {
		return jdbc.sql("""
				SELECT p.id, p.usuario_id, c.id, c.titulo, o.id, o.titulo, p.fecha_inicio, p.fecha_examen, p.semanas_repaso
				  FROM plan_estudio p JOIN convocatoria c ON c.id = p.convocatoria_id JOIN oposicion o ON o.id = c.oposicion_id
				 WHERE """ + " " + filtro + " ORDER BY p.fecha_examen, p.id").params(parametros)
				.query((rs, i) -> new FilaPlan(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getLong(5),
						rs.getString(6), rs.getDate(7).toLocalDate(), rs.getDate(8).toLocalDate(), rs.getInt(9)))
				.list();
	}

	private List<TemaPlan> temas(FilaPlan f) {
		Map<Long, int[]> respuestas = new HashMap<>();
		jdbc.sql("""
				SELECT pt.tema_id, COUNT(*), COALESCE(SUM(r.acierto), 0), COUNT(DISTINCT pt.pregunta_id)
				  FROM plan_estudio_tema e
				  JOIN pregunta_tema pt ON pt.tema_id = e.tema_id
				  JOIN pregunta_version v ON v.pregunta_id = pt.pregunta_id
				  JOIN respuesta_usuario r ON r.pregunta_version_id = v.id AND r.usuario_id = ?
				 WHERE e.plan_id = ? GROUP BY pt.tema_id""").params(f.usuarioId(), f.id())
				.query(rs -> {
					respuestas.put(rs.getLong(1), new int[] { rs.getInt(2), rs.getInt(3), rs.getInt(4) });
				});
		// Las mismas preguntas que sirve la práctica filtrando por el tema: visibles, sueltas y de test
		VisibilidadPreguntas v = VisibilidadPreguntas.para(f.usuarioId()).sueltas().soloTest(false);
		Map<String, Object> parametros = new HashMap<>(v.parametros());
		parametros.put("plan", f.id());
		Map<Long, Integer> disponibles = new HashMap<>();
		jdbc.sql("SELECT pt.tema_id, COUNT(*) FROM pregunta p JOIN pregunta_tema pt ON pt.pregunta_id = p.id"
				+ " JOIN plan_estudio_tema e ON e.tema_id = pt.tema_id AND e.plan_id = :plan WHERE " + v.where()
				+ " GROUP BY pt.tema_id").params(parametros)
				.query(rs -> {
					disponibles.put(rs.getLong(1), rs.getInt(2));
				});
		Map<Long, Integer> minutos = new HashMap<>();
		jdbc.sql("""
				SELECT s.tema_id, SUM(s.duracion_segundos) DIV 60 FROM sesion_estudio s
				  JOIN plan_estudio_tema e ON e.tema_id = s.tema_id AND e.plan_id = ?
				 WHERE s.usuario_id = ? GROUP BY s.tema_id""").params(f.id(), f.usuarioId())
				.query(rs -> {
					minutos.put(rs.getLong(1), rs.getInt(2));
				});
		return jdbc.sql("""
				SELECT e.tema_id, e.orden, t.titulo, e.semana, e.fecha_completado FROM plan_estudio_tema e
				  JOIN tema t ON t.id = e.tema_id WHERE e.plan_id = ? ORDER BY e.semana, e.orden""").param(f.id())
				.query((rs, i) -> {
					int[] r = respuestas.getOrDefault(rs.getLong(1), new int[3]);
					int preguntas = disponibles.getOrDefault(rs.getLong(1), 0);
					Timestamp completado = rs.getTimestamp(5);
					return new TemaPlan(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getInt(4), completado != null,
							completado == null ? null : completado.toInstant(), r[0], r[1], preguntas,
							Math.min(r[2], preguntas), minutos.getOrDefault(rs.getLong(1), 0));
				}).list();
	}

	private PlanResumen resumen(FilaPlan f, List<TemaPlan> temas, LocalDate hoy) {
		int semanas = semana(f.inicio(), f.examen());
		int actual = hoy.isBefore(f.inicio()) ? 0 : semana(f.inicio(), hoy);
		int completados = (int) temas.stream().filter(TemaPlan::completado).count();
		int atrasados = (int) temas.stream().filter(t -> !t.completado() && t.semana() < actual).count();
		return new PlanResumen(f.id(), f.convocatoriaId(), f.convocatoriaTitulo(), f.oposicionId(), f.oposicionTitulo(),
				f.inicio(), f.examen(), f.repaso(), semanas, actual, ChronoUnit.DAYS.between(hoy, f.examen()), temas.size(),
				completados, atrasados, temas.stream().filter(t -> t.semana() == actual).toList());
	}

	private PlanDto dto(FilaPlan f, LocalDate hoy) {
		List<TemaPlan> temas = temas(f);
		PlanResumen r = resumen(f, temas, hoy);
		int ultimaEstudio = semanasEstudio(f.inicio(), f.examen(), f.repaso());
		int hasta = Math.max(r.semanas(), temas.stream().mapToInt(TemaPlan::semana).max().orElse(1));
		List<SemanaPlan> semanas = new ArrayList<>();
		for (int n = 1; n <= hasta; n++) {
			int numero = n;
			LocalDate inicio = f.inicio().plusWeeks(n - 1L);
			semanas.add(new SemanaPlan(n, inicio, inicio.plusDays(6), n > ultimaEstudio,
					temas.stream().filter(t -> t.semana() == numero).toList()));
		}
		return new PlanDto(r, semanas);
	}

	private LocalDate hoy(String zona) {
		ZoneId z;
		try {
			z = zona == null || zona.isBlank() ? ServicioRepaso.ZONA_POR_DEFECTO : ZoneId.of(zona);
		} catch (DateTimeException e) {
			throw ErrorNegocio.reglaIncumplida("zona-horaria-desconocida", "Zona horaria desconocida: " + zona);
		}
		return LocalDate.now(reloj.withZone(z));
	}
}
