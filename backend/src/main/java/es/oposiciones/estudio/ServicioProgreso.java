package es.oposiciones.estudio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.ValorFijo;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.estudio.ProgresoDtos.Dia;
import es.oposiciones.estudio.ProgresoDtos.Medalla;
import es.oposiciones.estudio.ProgresoDtos.PeticionPreferencias;
import es.oposiciones.estudio.ProgresoDtos.Preferencias;
import es.oposiciones.estudio.ProgresoDtos.Progreso;
import es.oposiciones.estudio.ProgresoDtos.ProgresoOposicion;
import es.oposiciones.pregunta.VisibilidadPreguntas;

/**
 * Motivación ligera (plan §9), activable por usuario: racha de días, objetivo diario,
 * medallas por hitos y progreso por oposición.
 *
 * <p>Todo sale de lo que ya se guarda: la racha y el objetivo, de {@code respuesta_usuario}
 * (agrupada por hora UTC en SQL y por día de la zona del usuario en Java, porque MySQL no
 * tiene cargadas las zonas con nombre); los exámenes, de {@code intento_examen}; las
 * dominadas, de la última caja del repaso. Las medallas se conceden al consultar el
 * progreso, de una en una y sin repetir (clave primaria), y la respuesta marca las nuevas
 * para celebrarlas.</p>
 */
@Service
public class ServicioProgreso {

	static final int OBJETIVO_POR_DEFECTO = 20;
	private static final int DIAS_SEMANA = 7;
	private static final long INTENTO_FINALIZADO = 2;
	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH");

	/** Qué se mide para cada medalla. */
	enum Metrica {
		/** Respuestas en total. */
		RESPUESTAS,
		/** Mejor racha de días. */
		RACHA,
		/** Días en los que se cumplió el objetivo diario. */
		DIAS_OBJETIVO,
		/** Exámenes terminados. */
		EXAMENES,
		/** Preguntas en la última caja del repaso. */
		DOMINADAS
	}

	/** {@code cat_medalla}: los ids coinciden con la semilla de V16. */
	enum TipoMedalla implements ValorFijo {
		PRIMERA_RESPUESTA(1, Metrica.RESPUESTAS, 1),
		RESPUESTAS_100(2, Metrica.RESPUESTAS, 100),
		RESPUESTAS_1000(3, Metrica.RESPUESTAS, 1000),
		RESPUESTAS_5000(4, Metrica.RESPUESTAS, 5000),
		RACHA_3(5, Metrica.RACHA, 3),
		RACHA_7(6, Metrica.RACHA, 7),
		RACHA_30(7, Metrica.RACHA, 30),
		RACHA_100(8, Metrica.RACHA, 100),
		OBJETIVO_1(9, Metrica.DIAS_OBJETIVO, 1),
		OBJETIVO_30(10, Metrica.DIAS_OBJETIVO, 30),
		EXAMEN_1(11, Metrica.EXAMENES, 1),
		EXAMEN_10(12, Metrica.EXAMENES, 10),
		DOMINADAS_10(13, Metrica.DOMINADAS, 10),
		DOMINADAS_100(14, Metrica.DOMINADAS, 100);

		private final long id;
		private final Metrica metrica;
		private final long umbral;

		TipoMedalla(long id, Metrica metrica, long umbral) {
			this.id = id;
			this.metrica = metrica;
			this.umbral = umbral;
		}

		@Override
		public long id() {
			return id;
		}
	}

	private final JdbcClient jdbc;
	private final Clock reloj;

	/**
	 * @param jdbc  consultas
	 * @param reloj reloj UTC
	 */
	public ServicioProgreso(JdbcClient jdbc, Clock reloj) {
		this.jdbc = jdbc;
		this.reloj = reloj;
	}

	/**
	 * @return preferencias del usuario (por defecto, activa y 20 al día)
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public Preferencias preferencias() {
		return preferencias(UsuarioActual.id());
	}

	/**
	 * @param peticion nuevas preferencias
	 * @return preferencias guardadas
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public Preferencias cambiarPreferencias(PeticionPreferencias peticion) {
		jdbc.sql("""
				INSERT INTO preferencia_progreso (usuario_id, activa, objetivo_diario, fecha_modificacion)
				VALUES (:usuario, :activa, :objetivo, :fecha)
				ON DUPLICATE KEY UPDATE activa = VALUES(activa), objetivo_diario = VALUES(objetivo_diario),
				                        fecha_modificacion = VALUES(fecha_modificacion)""")
				.param("usuario", UsuarioActual.id()).param("activa", peticion.activa())
				.param("objetivo", peticion.objetivoDiario()).param("fecha", Timestamp.from(reloj.instant())).update();
		return new Preferencias(peticion.activa(), peticion.objetivoDiario());
	}

	/**
	 * Calcula el progreso y concede las medallas que se hayan alcanzado.
	 *
	 * @param zona zona horaria IANA del usuario (por defecto Europe/Madrid)
	 * @return progreso; con la motivación desactivada, solo las preferencias
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public Progreso progreso(String zona) {
		long usuario = UsuarioActual.id();
		ZoneId z = zona(zona);
		Preferencias p = preferencias(usuario);
		if (!p.activa()) {
			return new Progreso(p, z.getId(), null, null, null, null, List.of(), List.of(), List.of());
		}

		Map<LocalDate, Integer> porDia = respuestasPorDia(usuario, z);
		LocalDate hoy = LocalDate.ofInstant(reloj.instant(), z);
		int deHoy = porDia.getOrDefault(hoy, 0);
		int racha = rachaActual(porDia, hoy);
		int mejor = mejorRacha(porDia);
		List<Dia> semana = new ArrayList<>();
		for (int i = DIAS_SEMANA - 1; i >= 0; i--) {
			LocalDate d = hoy.minusDays(i);
			int n = porDia.getOrDefault(d, 0);
			semana.add(new Dia(d, n, n >= p.objetivoDiario()));
		}

		Map<Metrica, Long> valores = new EnumMap<>(Metrica.class);
		valores.put(Metrica.RESPUESTAS, porDia.values().stream().mapToLong(Integer::longValue).sum());
		valores.put(Metrica.RACHA, (long) mejor);
		valores.put(Metrica.DIAS_OBJETIVO, porDia.values().stream().filter(n -> n >= p.objetivoDiario()).count());
		valores.put(Metrica.EXAMENES, jdbc.sql("SELECT COUNT(*) FROM intento_examen WHERE usuario_id = ? AND estado_id = ?")
				.params(usuario, INTENTO_FINALIZADO).query(Long.class).single());
		valores.put(Metrica.DOMINADAS, jdbc.sql("SELECT COUNT(*) FROM repaso_pregunta WHERE usuario_id = ? AND caja = ?")
				.params(usuario, Leitner.INTERVALOS.length).query(Long.class).single());

		return new Progreso(p, z.getId(), deHoy, racha, racha > 0 && deHoy == 0, mejor, semana,
				medallas(usuario, valores), oposiciones(usuario));
	}

	private Preferencias preferencias(long usuario) {
		return jdbc.sql("SELECT activa, objetivo_diario FROM preferencia_progreso WHERE usuario_id = ?").param(usuario)
				.query((rs, i) -> new Preferencias(rs.getBoolean("activa"), rs.getInt("objetivo_diario"))).optional()
				.orElse(new Preferencias(true, OBJETIVO_POR_DEFECTO));
	}

	/** Respuestas de cada día de la zona del usuario. */
	private Map<LocalDate, Integer> respuestasPorDia(long usuario, ZoneId zona) {
		Map<LocalDate, Integer> porDia = new TreeMap<>();
		jdbc.sql("""
				SELECT DATE_FORMAT(fecha, '%Y-%m-%d %H') AS hora, COUNT(*) AS n FROM respuesta_usuario
				 WHERE usuario_id = ? GROUP BY hora""").param(usuario).query((rs, i) -> {
			LocalDate dia = LocalDateTime.parse(rs.getString("hora"), HORA).atOffset(ZoneOffset.UTC)
					.atZoneSameInstant(zona).toLocalDate();
			porDia.merge(dia, rs.getInt("n"), Integer::sum);
			return dia;
		}).list();
		return porDia;
	}

	/** La racha sigue viva hasta que acaba el día: si hoy aún no hay respuestas, cuenta desde ayer. */
	static int rachaActual(Map<LocalDate, Integer> porDia, LocalDate hoy) {
		LocalDate d = porDia.containsKey(hoy) ? hoy : hoy.minusDays(1);
		int racha = 0;
		while (porDia.containsKey(d)) {
			racha++;
			d = d.minusDays(1);
		}
		return racha;
	}

	static int mejorRacha(Map<LocalDate, Integer> porDia) {
		int mejor = 0;
		int actual = 0;
		LocalDate anterior = null;
		for (LocalDate d : new TreeMap<>(porDia).keySet()) {
			actual = anterior != null && anterior.plusDays(1).equals(d) ? actual + 1 : 1;
			mejor = Math.max(mejor, actual);
			anterior = d;
		}
		return mejor;
	}

	private List<Medalla> medallas(long usuario, Map<Metrica, Long> valores) {
		Map<Long, Instant> obtenidas = new HashMap<>();
		jdbc.sql("SELECT medalla_id, fecha_obtencion FROM medalla_usuario WHERE usuario_id = ?").param(usuario)
				.query((rs, i) -> obtenidas.put(rs.getLong(1), rs.getTimestamp(2).toInstant())).list();
		Instant ahora = reloj.instant();
		List<Medalla> resultado = new ArrayList<>();
		for (TipoMedalla m : TipoMedalla.values()) {
			long valor = valores.get(m.metrica);
			Instant fecha = obtenidas.get(m.id);
			boolean nueva = false;
			if (fecha == null && valor >= m.umbral) {
				// Dos consultas a la vez: solo una la inserta y la celebra
				nueva = jdbc.sql("""
						INSERT IGNORE INTO medalla_usuario (usuario_id, medalla_id, fecha_obtencion) VALUES (?, ?, ?)""")
						.params(usuario, m.id, Timestamp.from(ahora)).update() == 1;
				fecha = ahora;
			}
			resultado.add(new Medalla(m.name(), m.umbral, Math.min(valor, m.umbral), fecha, nueva));
		}
		return resultado;
	}

	/** Preguntas visibles sueltas de test acertadas al menos una vez, por oposición. */
	private List<ProgresoOposicion> oposiciones(long usuario) {
		VisibilidadPreguntas v = VisibilidadPreguntas.para(usuario).sueltas().soloTest(false);
		return jdbc.sql("""
				SELECT o.id, o.titulo, COUNT(DISTINCT p.id) AS total,
				       COUNT(DISTINCT a.pregunta_id) AS acertadas
				  FROM pregunta p
				  JOIN pregunta_tema pt ON pt.pregunta_id = p.id
				  JOIN tema t ON t.id = pt.tema_id AND t.eliminado = 0
				  JOIN oposicion o ON o.id = t.oposicion_id AND o.eliminado = 0
				  LEFT JOIN (SELECT DISTINCT pv.pregunta_id FROM respuesta_usuario r
				               JOIN pregunta_version pv ON pv.id = r.pregunta_version_id
				              WHERE r.usuario_id = :usuario AND r.acierto) a ON a.pregunta_id = p.id
				 WHERE\s""" + v.where() + """

				 GROUP BY o.id, o.titulo
				HAVING acertadas > 0
				 ORDER BY acertadas / total DESC, o.titulo""").params(v.parametros()).param("usuario", usuario)
				.query((rs, i) -> {
					long acertadas = rs.getLong("acertadas");
					long total = rs.getLong("total");
					double porcentaje = BigDecimal.valueOf(acertadas * 100.0 / total).setScale(2, RoundingMode.HALF_UP)
							.doubleValue();
					return new ProgresoOposicion(rs.getLong("id"), rs.getString("titulo"), acertadas, total, porcentaje);
				}).list();
	}

	private static ZoneId zona(String zona) {
		if (zona == null || zona.isBlank()) {
			return ServicioRepaso.ZONA_POR_DEFECTO;
		}
		try {
			return ZoneId.of(zona);
		} catch (DateTimeException e) {
			throw ErrorNegocio.reglaIncumplida("zona-horaria-desconocida", "Zona horaria desconocida: " + zona);
		}
	}
}
