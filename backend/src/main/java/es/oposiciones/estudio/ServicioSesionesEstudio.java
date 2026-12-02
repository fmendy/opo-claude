package es.oposiciones.estudio;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.TextoSeguro;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Horas de estudio: sesiones registradas con el temporizador o a mano (leer el temario, esquemas) y el tiempo
 * respondiendo preguntas, que sale de {@code respuesta_usuario} (cada respuesta cuenta como mucho 5 minutos,
 * como en «las que más te cuestan»). Datos personales con SQL, sin Envers.
 */
@Service
public class ServicioSesionesEstudio {

	/** Días que abarca el resumen como mucho. */
	static final int MAXIMO_DIAS = 90;

	/** Una sesión dura como mucho 12 horas. */
	static final int MAXIMO_MINUTOS = 720;

	/** Cada respuesta cuenta como mucho este tiempo al sumar el tiempo respondiendo. */
	static final int TOPE_RESPUESTA_MS = 300_000;

	private static final ZoneId ZONA_POR_DEFECTO = ZoneId.of("Europe/Madrid");

	/** De dónde sale una sesión. */
	public enum OrigenSesion {
		/** Un bloque completado con el temporizador de la web. */
		TEMPORIZADOR,
		/** Añadida a mano. */
		MANUAL
	}

	/**
	 * @param minutos minutos estudiados (1 a 720)
	 * @param inicio  cuándo empezó (por defecto, hace {@code minutos})
	 * @param origen  TEMPORIZADOR o MANUAL (por defecto)
	 * @param temaId  tema estudiado (opcional)
	 * @param nota    qué estudió (opcional, hasta 200 caracteres)
	 */
	public record PeticionSesion(@NotNull @Min(1) @Max(MAXIMO_MINUTOS) Integer minutos, Instant inicio, OrigenSesion origen,
			Long temaId, @Size(max = 200) String nota) {
	}

	/**
	 * @param id          sesión
	 * @param inicio      cuándo empezó
	 * @param minutos     duración en minutos
	 * @param origen      TEMPORIZADOR o MANUAL
	 * @param temaId      tema ({@code null} si no se indicó)
	 * @param temaTitulo  su título
	 * @param nota        qué estudió
	 */
	public record SesionEstudio(long id, Instant inicio, int minutos, OrigenSesion origen, Long temaId, String temaTitulo,
			String nota) {
	}

	/**
	 * @param fecha               día (en la zona del usuario)
	 * @param minutosEstudio      minutos de sesiones de estudio
	 * @param minutosRespondiendo minutos respondiendo preguntas
	 */
	public record DiaEstudio(LocalDate fecha, int minutosEstudio, int minutosRespondiendo) {
	}

	/**
	 * @param dias        un elemento por día, del más antiguo a hoy
	 * @param minutosHoy  total de hoy (estudio y preguntas)
	 * @param minutosSemana total de los últimos 7 días
	 * @param mediaDiaria media diaria del periodo (minutos)
	 * @param sesiones    las sesiones del periodo, de la más reciente a la más antigua
	 */
	public record ResumenEstudio(List<DiaEstudio> dias, int minutosHoy, int minutosSemana, int mediaDiaria,
			List<SesionEstudio> sesiones) {
	}

	private final JdbcClient jdbc;
	private final Clock reloj;

	/**
	 * @param jdbc  sentencias
	 * @param reloj reloj UTC
	 */
	public ServicioSesionesEstudio(JdbcClient jdbc, Clock reloj) {
		this.jdbc = jdbc;
		this.reloj = reloj;
	}

	/**
	 * @param p minutos, inicio, origen, tema y nota
	 * @return sesión guardada
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public SesionEstudio registrar(PeticionSesion p) {
		Instant ahora = reloj.instant();
		Instant inicio = p.inicio() == null ? ahora.minus(Duration.ofMinutes(p.minutos())) : p.inicio();
		if (inicio.isAfter(ahora)) {
			throw ErrorNegocio.reglaIncumplida("sesion-futura", "La sesión no puede empezar en el futuro.");
		}
		if (inicio.isBefore(ahora.minus(Duration.ofDays(MAXIMO_DIAS)))) {
			throw ErrorNegocio.reglaIncumplida("sesion-antigua", "Solo se pueden anotar sesiones de los últimos " + MAXIMO_DIAS + " días.");
		}
		if (p.temaId() != null && jdbc.sql("SELECT COUNT(*) FROM tema WHERE id = ? AND eliminado = 0").param(p.temaId())
				.query(Long.class).single() == 0) {
			throw ErrorNegocio.reglaIncumplida("tema-inexistente", "El tema no existe.");
		}
		String nota = p.nota() == null || p.nota().isBlank() ? null : TextoSeguro.exigir(p.nota().strip(), "nota");
		var clave = new GeneratedKeyHolder();
		jdbc.sql("""
				INSERT INTO sesion_estudio (usuario_id, inicio, duracion_segundos, origen, tema_id, nota)
				VALUES (?, ?, ?, ?, ?, ?)""")
				.params(UsuarioActual.id(), utc(inicio), p.minutos() * 60,
						(p.origen() == null ? OrigenSesion.MANUAL : p.origen()).name(), p.temaId(), nota)
				.update(clave, "id");
		return sesiones("s.id = ?", clave.getKey().longValue()).getFirst();
	}

	/**
	 * @param id sesión propia (si no, 404)
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void borrar(long id) {
		if (jdbc.sql("DELETE FROM sesion_estudio WHERE id = ? AND usuario_id = ?").params(id, UsuarioActual.id()).update() == 0) {
			throw ErrorNegocio.noEncontrado("sesión de estudio", id);
		}
	}

	/**
	 * @param dias días hasta hoy (1 a 90; por defecto 14)
	 * @param zona zona horaria IANA del usuario
	 * @return minutos por día, totales y sesiones del periodo
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public ResumenEstudio resumen(Integer dias, String zona) {
		int n = dias == null ? 14 : dias;
		if (n < 1 || n > MAXIMO_DIAS) {
			throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "dias-invalidos", "El periodo va de 1 a " + MAXIMO_DIAS + " días.");
		}
		ZoneId z = zona(zona);
		LocalDate hoy = LocalDate.ofInstant(reloj.instant(), z);
		LocalDate primero = hoy.minusDays(n - 1L);
		LocalDateTime desde = utc(primero.atStartOfDay(z).toInstant());
		long usuario = UsuarioActual.id();
		Map<LocalDate, int[]> segundos = new TreeMap<>();
		for (LocalDate d = primero; !d.isAfter(hoy); d = d.plusDays(1)) {
			segundos.put(d, new int[2]);
		}
		List<SesionEstudio> sesiones = sesiones("s.usuario_id = ? AND s.inicio >= ?", usuario, desde);
		jdbc.sql("SELECT inicio, duracion_segundos FROM sesion_estudio WHERE usuario_id = ? AND inicio >= ?")
				.params(usuario, desde).query(rs -> {
					int[] s = segundos.get(dia(rs.getObject(1, LocalDateTime.class), z));
					if (s != null) {
						s[0] += rs.getInt(2);
					}
				});
		// Tiempo respondiendo: por hora UTC en SQL y por día local en Java (MySQL no tiene zonas con nombre)
		jdbc.sql("""
				SELECT DATE_FORMAT(fecha, '%Y-%m-%d %H:00:00'), SUM(LEAST(tiempo_ms, ?)) FROM respuesta_usuario
				 WHERE usuario_id = ? AND fecha >= ? AND tiempo_ms IS NOT NULL GROUP BY 1""")
				.params(TOPE_RESPUESTA_MS, usuario, desde).query(rs -> {
					int[] s = segundos.get(dia(LocalDateTime.parse(rs.getString(1).replace(' ', 'T')), z));
					if (s != null) {
						s[1] += (int) (rs.getLong(2) / 1000);
					}
				});
		List<DiaEstudio> lista = new ArrayList<>();
		segundos.forEach((d, s) -> lista.add(new DiaEstudio(d, s[0] / 60, s[1] / 60)));
		int total = lista.stream().mapToInt(d -> d.minutosEstudio() + d.minutosRespondiendo()).sum();
		int semana = lista.stream().skip(Math.max(0, lista.size() - 7L))
				.mapToInt(d -> d.minutosEstudio() + d.minutosRespondiendo()).sum();
		DiaEstudio deHoy = lista.getLast();
		return new ResumenEstudio(lista, deHoy.minutosEstudio() + deHoy.minutosRespondiendo(), semana, total / n, sesiones);
	}

	private List<SesionEstudio> sesiones(String filtro, Object... parametros) {
		return jdbc.sql("""
				SELECT s.id, s.inicio, s.duracion_segundos, s.origen, s.tema_id, t.titulo, s.nota
				  FROM sesion_estudio s LEFT JOIN tema t ON t.id = s.tema_id
				 WHERE\s""" + filtro + " ORDER BY s.inicio DESC, s.id DESC").params(parametros)
				.query((rs, i) -> new SesionEstudio(rs.getLong(1), rs.getObject(2, LocalDateTime.class).toInstant(ZoneOffset.UTC),
						rs.getInt(3) / 60, OrigenSesion.valueOf(rs.getString(4)), rs.getObject(5, Long.class), rs.getString(6),
						rs.getString(7)))
				.list();
	}

	private static LocalDate dia(LocalDateTime utc, ZoneId z) {
		return utc.toInstant(ZoneOffset.UTC).atZone(z).toLocalDate();
	}

	private static LocalDateTime utc(Instant i) {
		return LocalDateTime.ofInstant(i, ZoneOffset.UTC);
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
