package es.oposiciones.estudio;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.estudio.RepasoDtos.DiaRepaso;
import es.oposiciones.estudio.RepasoDtos.PeticionPreferenciasRepaso;
import es.oposiciones.estudio.RepasoDtos.PeticionRepaso;
import es.oposiciones.estudio.RepasoDtos.PreferenciasRepaso;
import es.oposiciones.estudio.RepasoDtos.PreguntaRepaso;
import es.oposiciones.estudio.RepasoDtos.ResumenRepaso;
import es.oposiciones.pregunta.ServicioPreguntaAleatoria;
import es.oposiciones.pregunta.VisibilidadPreguntas;

/**
 * Repaso con repetición espaciada (plan §7.5): «Hoy toca repasar» (preguntas cuya próxima
 * revisión cae hoy o antes, en la zona del usuario) y «Mis falladas» (última respuesta
 * fallida). Solo cuentan las preguntas que siguen visibles, sueltas y de test.
 */
@Service
public class ServicioRepaso {

	static final ZoneId ZONA_POR_DEFECTO = ZoneId.of("Europe/Madrid");
	private static final int DIAS_PREVISION = 7;

	private final JdbcClient jdbc;
	private final ServicioPreguntaAleatoria preguntas;
	private final Clock reloj;

	/**
	 * @param jdbc      consultas
	 * @param preguntas preguntas listas para responder
	 * @param reloj     reloj UTC
	 */
	public ServicioRepaso(JdbcClient jdbc, ServicioPreguntaAleatoria preguntas, Clock reloj) {
		this.jdbc = jdbc;
		this.preguntas = preguntas;
		this.reloj = reloj;
	}

	/**
	 * @param zona zona horaria IANA (opcional)
	 * @return pendientes de hoy, falladas, reparto por cajas y previsión de la semana
	 */
	@Transactional(readOnly = true)
	public ResumenRepaso hoy(String zona) {
		ZoneId z = zona(zona);
		Instant finHoy = finDelDia(z, 0);
		Filtro f = filtro(UsuarioActual.id(), null, null);
		Map<String, Object> p = new HashMap<>(f.parametros());
		p.put("usuario", UsuarioActual.id());
		p.put("finHoy", Timestamp.from(finHoy));
		String base = "FROM repaso_pregunta r JOIN pregunta p ON p.id = r.pregunta_id WHERE r.usuario_id = :usuario AND "
				+ f.where();
		long pendientes = contar("SELECT COUNT(*) " + base + " AND r.proxima_revision < :finHoy", p);
		long falladas = contar("SELECT COUNT(*) " + base + " AND r.ultimo_acierto = 0", p);
		long marcadas = contar("SELECT COUNT(*) FROM pregunta_marcada m JOIN pregunta p ON p.id = m.pregunta_id"
				+ " WHERE m.usuario_id = :usuario AND " + f.where(), p);
		Lentas l = lentas(UsuarioActual.id());
		p.put("umbral", l.umbral());
		long lentas = contar("SELECT COUNT(*) FROM repaso_pregunta r JOIN pregunta p ON p.id = r.pregunta_id JOIN (" + TIEMPOS
				+ ") t ON t.pregunta_id = r.pregunta_id WHERE r.usuario_id = :usuario AND t.ms >= :umbral AND " + f.where(), p);
		List<Long> cajas = new ArrayList<>(List.of(0L, 0L, 0L, 0L, 0L));
		jdbc.sql("SELECT r.caja, COUNT(*) " + base + " GROUP BY r.caja").params(p)
				.query((rs, n) -> {
					cajas.set(rs.getInt(1) - 1, rs.getLong(2));
					return null;
				}).list();
		long total = cajas.stream().mapToLong(Long::longValue).sum();

		// Previsión: se agrupa por día local en Java (MySQL no tiene zonas con nombre cargadas)
		p.put("finSemana", Timestamp.from(finDelDia(z, DIAS_PREVISION)));
		Map<LocalDate, Long> porDia = new TreeMap<>();
		LocalDate hoy = LocalDate.ofInstant(reloj.instant(), z);
		for (int d = 1; d <= DIAS_PREVISION; d++) {
			porDia.put(hoy.plusDays(d), 0L);
		}
		jdbc.sql("SELECT r.proxima_revision " + base + " AND r.proxima_revision >= :finHoy"
				+ " AND r.proxima_revision < :finSemana").params(p).query(Timestamp.class).list()
				.forEach(t -> porDia.merge(LocalDate.ofInstant(t.toInstant(), z), 1L, Long::sum));
		List<DiaRepaso> dias = porDia.entrySet().stream().map(e -> new DiaRepaso(e.getKey(), e.getValue())).toList();
		PreferenciasRepaso pref = preferenciasDe(UsuarioActual.id());
		long hechas = hechasHoy(UsuarioActual.id(), z);
		Integer alDia = pref.limiteDiario() == null || pendientes == 0 ? null
				: (int) Math.ceilDiv(pendientes, (long) pref.limiteDiario());
		return new ResumenRepaso(pendientes, falladas, marcadas, total, cajas, dias, lentas,
				l.medio() == 0 ? null : Math.round(l.medio()), pref.limiteDiario(), hechas, alDia);
	}

	/**
	 * @return tope diario y si solo entran los fallos
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public PreferenciasRepaso preferencias() {
		return preferenciasDe(UsuarioActual.id());
	}

	/**
	 * @param p tope diario y si solo entran los fallos
	 * @return preferencias guardadas
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public PreferenciasRepaso fijarPreferencias(PeticionPreferenciasRepaso p) {
		jdbc.sql("""
				INSERT INTO preferencia_repaso (usuario_id, limite_diario, solo_fallos, fecha_modificacion) VALUES (?, ?, ?, ?)
				ON DUPLICATE KEY UPDATE limite_diario = VALUES(limite_diario), solo_fallos = VALUES(solo_fallos),
				                        fecha_modificacion = VALUES(fecha_modificacion)""")
				.params(UsuarioActual.id(), p.limiteDiario(), p.soloFallos(), Timestamp.from(reloj.instant())).update();
		return preferencias();
	}

	/**
	 * @param usuario usuario
	 * @return sus preferencias (sin fila: sin tope y entra todo)
	 */
	PreferenciasRepaso preferenciasDe(long usuario) {
		return jdbc.sql("SELECT limite_diario, solo_fallos FROM preferencia_repaso WHERE usuario_id = ?").param(usuario)
				.query((rs, i) -> new PreferenciasRepaso(rs.getObject(1, Integer.class), rs.getBoolean(2))).optional()
				.orElse(new PreferenciasRepaso(null, false));
	}

	/** Respuestas dadas hoy (en la zona del usuario) desde el repaso. */
	private long hechasHoy(long usuario, ZoneId z) {
		Instant inicio = LocalDate.ofInstant(reloj.instant(), z).atStartOfDay(z).toInstant();
		return jdbc.sql("SELECT COUNT(*) FROM respuesta_usuario WHERE usuario_id = ? AND origen_id = ? AND fecha >= ?")
				.params(usuario, RespuestaUsuario.OrigenRespuesta.REPASO.id(), Timestamp.from(inicio))
				.query(Long.class).single();
	}

	/**
	 * @param peticion modo, alcance y preguntas ya vistas
	 * @return la siguiente pregunta: en HOY, primero las de cajas bajas y las más atrasadas;
	 *         en FALLADAS, primero las falladas más recientemente
	 * @throws ErrorNegocio 404 {@code sin-preguntas} si no queda ninguna
	 */
	@Transactional(readOnly = true)
	public PreguntaRepaso siguiente(PeticionRepaso peticion) {
		String modo = peticion.modo() == null || peticion.modo().isBlank() ? "HOY" : peticion.modo().strip().toUpperCase();
		if (!List.of("HOY", "FALLADAS", "MARCADAS", "LENTAS").contains(modo)) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido",
					"El modo de repaso es HOY, FALLADAS, MARCADAS o LENTAS.");
		}
		boolean falladas = modo.equals("FALLADAS");
		Filtro f = filtro(UsuarioActual.id(), peticion.oposicionId(), peticion.excluirIds());
		Map<String, Object> p = new HashMap<>(f.parametros());
		p.put("usuario", UsuarioActual.id());
		String condicion;
		String base;
		String seleccion = "SELECT r.pregunta_id, r.caja ";
		String orden;
		if (modo.equals("LENTAS")) {
			Lentas l = lentas(UsuarioActual.id());
			p.put("umbral", l.umbral());
			base = "FROM repaso_pregunta r JOIN pregunta p ON p.id = r.pregunta_id JOIN (" + TIEMPOS + ") t"
					+ " ON t.pregunta_id = r.pregunta_id WHERE r.usuario_id = :usuario AND t.ms >= :umbral AND " + f.where();
			orden = " ORDER BY t.ms DESC, r.id";
			return servir(seleccion, base, orden, p, modo);
		}
		if (modo.equals("MARCADAS")) {
			// Las marcadas pueden no estar aún en el repaso: entonces cuentan como caja 1
			base = "FROM pregunta_marcada m JOIN pregunta p ON p.id = m.pregunta_id LEFT JOIN repaso_pregunta r"
					+ " ON r.usuario_id = m.usuario_id AND r.pregunta_id = m.pregunta_id WHERE m.usuario_id = :usuario AND "
					+ f.where();
			seleccion = "SELECT m.pregunta_id, COALESCE(r.caja, 1) ";
			orden = " ORDER BY m.fecha DESC, m.pregunta_id";
			return servir(seleccion, base, orden, p, modo);
		} else if (falladas) {
			condicion = " AND r.ultimo_acierto = 0";
		} else {
			Integer limite = preferenciasDe(UsuarioActual.id()).limiteDiario();
			if (limite != null && !Boolean.TRUE.equals(peticion.ignorarLimite())
					&& hechasHoy(UsuarioActual.id(), zona(peticion.zona())) >= limite) {
				throw new ErrorNegocio(HttpStatus.NOT_FOUND, "limite-diario",
						"Ya has repasado hoy " + limite + " preguntas, tu tope diario. Puedes seguir si quieres.");
			}
			condicion = " AND r.proxima_revision < :finHoy";
			p.put("finHoy", Timestamp.from(finDelDia(zona(peticion.zona()), 0)));
		}
		base = "FROM repaso_pregunta r JOIN pregunta p ON p.id = r.pregunta_id WHERE r.usuario_id = :usuario AND "
				+ f.where() + condicion;
		orden = falladas ? " ORDER BY r.fecha_ultima_respuesta DESC, r.id" : " ORDER BY r.caja, r.proxima_revision, r.id";
		return servir(seleccion, base, orden, p, modo);
	}

	private PreguntaRepaso servir(String seleccion, String base, String orden, Map<String, Object> p, String modo) {
		record Fila(long preguntaId, int caja) {
		}
		Optional<Fila> fila = jdbc.sql(seleccion + base + orden + " LIMIT 1").params(p)
				.query((rs, n) -> new Fila(rs.getLong(1), rs.getInt(2))).optional();
		if (fila.isEmpty()) {
			throw new ErrorNegocio(HttpStatus.NOT_FOUND, "sin-preguntas", switch (modo) {
				case "FALLADAS" -> "No tienes preguntas falladas pendientes.";
				case "MARCADAS" -> "No te quedan preguntas marcadas por repasar.";
				case "LENTAS" -> "No hay preguntas en las que tardes bastante más que en el resto.";
				default -> "Hoy no te toca repasar nada más.";
			});
		}
		long pendientes = contar("SELECT COUNT(*) " + base, p);
		return new PreguntaRepaso(preguntas.practica(fila.get().preguntaId()), fila.get().caja(), pendientes);
	}

	private record Filtro(String where, Map<String, Object> parametros) {
	}

	/**
	 * Tiempo medio del usuario en cada pregunta (milisegundos). Cada respuesta cuenta como mucho
	 * {@value #TIEMPO_MAXIMO_MS} ms: quien deja la pregunta abierta y se va no la convierte en «lenta».
	 */
	private static final String TIEMPOS = "SELECT v.pregunta_id, AVG(LEAST(ru.tiempo_ms, 300000)) AS ms"
			+ " FROM respuesta_usuario ru JOIN pregunta_version v ON v.id = ru.pregunta_version_id"
			+ " WHERE ru.usuario_id = :usuario AND ru.tiempo_ms IS NOT NULL GROUP BY v.pregunta_id";

	/** Tope de cada respuesta al calcular tiempos medios. */
	static final int TIEMPO_MAXIMO_MS = 300_000;

	/** Una pregunta «cuesta» si su tiempo medio llega a este múltiplo del tiempo medio del usuario. */
	static final double FACTOR_LENTAS = 1.5;

	/** Tiempo medio del usuario y umbral a partir del cual una pregunta le cuesta. */
	private record Lentas(double medio, double umbral) {
	}

	private Lentas lentas(long usuario) {
		Double medio = jdbc.sql("SELECT AVG(LEAST(tiempo_ms, " + TIEMPO_MAXIMO_MS + ")) FROM respuesta_usuario"
				+ " WHERE usuario_id = ? AND tiempo_ms IS NOT NULL").param(usuario).query(Double.class).optional().orElse(null);
		// Sin tiempos, ninguna pregunta puede superar el umbral
		return medio == null ? new Lentas(0, Double.MAX_VALUE) : new Lentas(medio, medio * FACTOR_LENTAS);
	}

	private static Filtro filtro(long usuario, Long oposicionId, java.util.Collection<Long> excluir) {
		VisibilidadPreguntas v = VisibilidadPreguntas.para(usuario).sueltas().soloTest(false).deOposicion(oposicionId)
				.excluyendo(excluir);
		return new Filtro(v.where(), v.parametros());
	}

	private long contar(String sql, Map<String, Object> parametros) {
		return jdbc.sql(sql).params(parametros).query(Long.class).single();
	}

	private Instant finDelDia(ZoneId z, int dias) {
		return LocalDate.ofInstant(reloj.instant(), z).plusDays(dias + 1L).atStartOfDay(z).toInstant();
	}

	private static ZoneId zona(String zona) {
		if (zona == null || zona.isBlank()) {
			return ZONA_POR_DEFECTO;
		}
		try {
			return ZoneId.of(zona.strip());
		} catch (DateTimeException e) {
			throw ErrorNegocio.reglaIncumplida("zona-desconocida", "La zona horaria '" + zona + "' no existe.");
		}
	}
}
