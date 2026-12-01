package es.oposiciones.estudio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.estudio.EstadisticasDtos.Agrupacion;
import es.oposiciones.estudio.EstadisticasDtos.Calibracion;
import es.oposiciones.estudio.EstadisticasDtos.PuntuacionReferencia;
import es.oposiciones.estudio.EstadisticasDtos.Recomendacion;
import es.oposiciones.estudio.EstadisticasDtos.Seguridad;
import es.oposiciones.estudio.EstadisticasDtos.Cifras;
import es.oposiciones.estudio.EstadisticasDtos.Evolucion;
import es.oposiciones.estudio.EstadisticasDtos.Grupo;
import es.oposiciones.estudio.EstadisticasDtos.Media;
import es.oposiciones.estudio.EstadisticasDtos.Punto;
import es.oposiciones.estudio.EstadisticasDtos.Resumen;

/**
 * Estadísticas del usuario actual (plan §7.3), calculadas directamente sobre
 * {@code respuesta_usuario}. El plan solo prevé la tabla de acumulados
 * {@code resumen_estadistica} si estas consultas dejan de ser rápidas.
 *
 * <p>
 * Una pregunta cuenta en cada una de sus categorías y temas; en las oposiciones cuenta una
 * sola vez aunque tenga varios temas de la misma. Se agrupa por las categorías y temas
 * actuales de la pregunta, no por los que tenía al responderla.
 */
@Service
public class ServicioEstadisticas {

	/** Más periodos que estos en la evolución se consideran un error del cliente. */
	static final int MAXIMO_PUNTOS = 400;

	/** Respuestas dudosas necesarias para recomendar si compensa contestarlas. */
	static final int MINIMO_DUDOSAS = 20;

	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH");

	private static final String AGREGADOS = """
			COUNT(*) AS respuestas, COALESCE(SUM(r.acierto), 0) AS aciertos,
			COALESCE(SUM(r.opcion_id IS NULL), 0) AS blancos,
			COALESCE(SUM(r.tiempo_ms), 0) AS suma_tiempo, COUNT(r.tiempo_ms) AS con_tiempo,
			COUNT(DISTINCT r.usuario_id) AS usuarios""";

	private static final String DESDE_RESPUESTAS = """
			\sFROM respuesta_usuario r
			 JOIN pregunta_version v ON v.id = r.pregunta_version_id""";

	/** Por qué se agrupa: uniones con la tabla del grupo (alias {@code g}) y sus columnas. */
	private enum Dimension {
		CATEGORIA("""
				\sJOIN pregunta_categoria pc ON pc.pregunta_id = v.pregunta_id
				 JOIN categoria g ON g.id = pc.categoria_id AND g.eliminado = 0""", "g.nombre", "NULL"),
		TEMA("""
				\sJOIN pregunta_tema pt ON pt.pregunta_id = v.pregunta_id
				 JOIN tema g ON g.id = pt.tema_id AND g.eliminado = 0""", "g.titulo", "g.oposicion_id"),
		OPOSICION("""
				\sJOIN (SELECT DISTINCT pt.pregunta_id, t.oposicion_id FROM pregunta_tema pt
				         JOIN tema t ON t.id = pt.tema_id AND t.eliminado = 0) po ON po.pregunta_id = v.pregunta_id
				 JOIN oposicion g ON g.id = po.oposicion_id AND g.eliminado = 0""", "g.titulo", "NULL");

		private final String uniones;
		private final String nombre;
		private final String oposicion;

		Dimension(String uniones, String nombre, String oposicion) {
			this.uniones = uniones;
			this.nombre = nombre;
			this.oposicion = oposicion;
		}
	}

	/**
	 * Filtro común a todas las consultas.
	 *
	 * @param desde       desde este instante, incluido (opcional)
	 * @param hasta       hasta este instante, excluido (opcional)
	 * @param oposicionId solo preguntas de esta oposición (opcional)
	 */
	public record Alcance(Instant desde, Instant hasta, Long oposicionId) {

		/** Comprueba que el rango de fechas tiene sentido. */
		public Alcance {
			if (desde != null && hasta != null && !desde.isBefore(hasta)) {
				throw ErrorNegocio.reglaIncumplida("rango-fechas-invalido",
						"La fecha de inicio debe ser anterior a la de fin.");
			}
		}
	}

	private final JdbcClient jdbc;
	private final Clock reloj;
	private final int minimoUsuariosMedia;

	/**
	 * Medias de todos los usuarios, por alcance (y dimensión). Recorren todas las respuestas, así
	 * que se recalculan como mucho cada {@code opo.estadisticas.minutos-cache-media} (10 por defecto; 0 en las pruebas): la comparación no necesita estar al segundo
	 * (prueba de carga: 1,4 s por consulta con un millón de respuestas).
	 */
	private final Cache<Object, Object> medias;

	/** Clave de la caché de medias: dimensión ({@code null} = resumen) y alcance. */
	private record ClaveMedia(Dimension dimension, Alcance alcance) {
	}

	/**
	 * @param jdbc                acceso a la base de datos
	 * @param reloj               reloj UTC
	 * @param minimoUsuariosMedia usuarios distintos necesarios para mostrar la media de todos
	 * @param minutosCacheMedia   minutos que se reutilizan las medias de todos los usuarios
	 */
	public ServicioEstadisticas(JdbcClient jdbc, Clock reloj,
			@Value("${opo.estadisticas.minimo-usuarios-media:5}") int minimoUsuariosMedia,
			@Value("${opo.estadisticas.minutos-cache-media:10}") int minutosCacheMedia) {
		this.jdbc = jdbc;
		this.reloj = reloj;
		this.minimoUsuariosMedia = minimoUsuariosMedia;
		this.medias = Caffeine.newBuilder().maximumSize(2_000).expireAfterWrite(Duration.ofMinutes(minutosCacheMedia)).build();
	}

	/**
	 * @param alcance filtro
	 * @return cifras generales del usuario y la media de todos los usuarios
	 */
	public Resumen resumen(Alcance alcance) {
		Consulta propia = new Consulta(alcance, UsuarioActual.id(), null);
		Map<String, Object> fila = jdbc.sql("SELECT " + AGREGADOS + ", COUNT(DISTINCT v.pregunta_id) AS preguntas"
				+ DESDE_RESPUESTAS + propia.donde()).params(propia.parametros).query().singleRow();
		Acumulador global = (Acumulador) medias.get(new ClaveMedia(null, alcance), clave -> {
			Consulta todos = new Consulta(alcance, null, null);
			return Acumulador.de(jdbc.sql("SELECT " + AGREGADOS + DESDE_RESPUESTAS + todos.donde())
					.params(todos.parametros).query().singleRow());
		});
		return new Resumen(Acumulador.de(fila).cifras(), numero(fila, "preguntas"), media(global));
	}

	/**
	 * Calibración: cuánto acierta el usuario cuando está seguro y cuando duda y, con la puntuación del
	 * ejercicio oficial más reciente de la oposición, si le compensa contestar las dudosas. Contestar
	 * da de media {@code p·acierto − (1 − p)·fallo} y dejarla en blanco {@code −blanco}, así que
	 * compensa cuando {@code p > (fallo − blanco) / (acierto + fallo)}.
	 *
	 * @param alcance filtro
	 * @return calibración y recomendación
	 */
	public Seguridad seguridad(Alcance alcance) {
		Consulta propia = new Consulta(alcance, UsuarioActual.id(), null);
		Map<Boolean, Calibracion> porMarca = new HashMap<>();
		jdbc.sql("SELECT r.dudosa, COUNT(*), COALESCE(SUM(r.acierto), 0)" + DESDE_RESPUESTAS + propia.donde()
				+ " AND r.opcion_id IS NOT NULL AND r.dudosa IS NOT NULL GROUP BY r.dudosa").params(propia.parametros)
				.query(rs -> {
					long n = rs.getLong(2);
					long a = rs.getLong(3);
					porMarca.put(rs.getBoolean(1), new Calibracion(n, a, porcentaje(a, n)));
				});
		Calibracion vacia = new Calibracion(0, 0, null);
		Calibracion seguras = porMarca.getOrDefault(false, vacia);
		Calibracion dudosas = porMarca.getOrDefault(true, vacia);
		PuntuacionReferencia puntuacion = alcance.oposicionId() == null ? null : puntuacionReferencia(alcance.oposicionId());
		Recomendacion recomendacion = null;
		if (puntuacion != null) {
			recomendacion = dudosas.respuestas() < MINIMO_DUDOSAS ? Recomendacion.POCOS_DATOS
					: dudosas.porcentajeAcierto() > puntuacion.umbral() ? Recomendacion.CONTESTAR
							: Recomendacion.DEJAR_EN_BLANCO;
		}
		return new Seguridad(seguras, dudosas, puntuacion, recomendacion, MINIMO_DUDOSAS);
	}

	/** Ejercicio oficial publicado más reciente de la oposición (lectura entre módulos por SQL). */
	private PuntuacionReferencia puntuacionReferencia(long oposicionId) {
		return jdbc.sql("""
				SELECT e.titulo, e.puntos_acierto, e.puntos_fallo, e.puntos_blanco
				  FROM examen_oficial e JOIN convocatoria c ON c.id = e.convocatoria_id AND c.eliminado = 0
				 WHERE c.oposicion_id = ? AND e.publicado = 1 AND e.eliminado = 0 AND e.puntos_acierto > 0
				 ORDER BY e.fecha IS NULL, e.fecha DESC, e.id DESC LIMIT 1""").param(oposicionId)
				.query((rs, i) -> {
					BigDecimal pa = rs.getBigDecimal(2);
					BigDecimal pf = rs.getBigDecimal(3);
					BigDecimal pb = rs.getBigDecimal(4);
					return new PuntuacionReferencia(rs.getString(1), pa, pf, pb, umbral(pa, pf, pb));
				}).optional().orElse(null);
	}

	/**
	 * @param acierto puntos por acierto (positivo)
	 * @param fallo   descuento por fallo
	 * @param blanco  descuento por blanco
	 * @return porcentaje de acierto (con un decimal) a partir del cual contestar suma más que dejar en blanco
	 */
	static double umbral(BigDecimal acierto, BigDecimal fallo, BigDecimal blanco) {
		BigDecimal diferencia = fallo.subtract(blanco).max(BigDecimal.ZERO);
		return diferencia.multiply(BigDecimal.valueOf(100)).divide(acierto.add(fallo), 1, RoundingMode.HALF_UP)
				.doubleValue();
	}

	private static Double porcentaje(long aciertos, long respuestas) {
		return respuestas == 0 ? null
				: BigDecimal.valueOf(aciertos * 100.0 / respuestas).setScale(1, RoundingMode.HALF_UP).doubleValue();
	}

	/**
	 * @param alcance filtro
	 * @return cifras por categoría
	 */
	public List<Grupo> porCategoria(Alcance alcance) {
		return agrupar(Dimension.CATEGORIA, alcance);
	}

	/**
	 * @param alcance filtro
	 * @return cifras por tema
	 */
	public List<Grupo> porTema(Alcance alcance) {
		return agrupar(Dimension.TEMA, alcance);
	}

	/**
	 * @param alcance filtro
	 * @return cifras por oposición
	 */
	public List<Grupo> porOposicion(Alcance alcance) {
		return agrupar(Dimension.OPOSICION, alcance);
	}

	/**
	 * Evolución en el tiempo. La base de datos agrupa por hora UTC y aquí se reparten las
	 * horas en días de la zona del usuario: MySQL no trae cargadas las zonas horarias con
	 * nombre, y así los cambios de horario se respetan.
	 *
	 * @param alcance    filtro
	 * @param agrupacion día, semana o mes
	 * @param zona       zona horaria IANA del usuario (p. ej. {@code Europe/Madrid})
	 * @return puntos en orden cronológico, con los periodos vacíos a cero
	 */
	public Evolucion evolucion(Alcance alcance, Agrupacion agrupacion, String zona) {
		ZoneId zonaId = zona(zona);
		Consulta propia = new Consulta(alcance, UsuarioActual.id(), null);
		List<Map<String, Object>> horas = jdbc.sql("SELECT DATE_FORMAT(r.fecha, '%Y-%m-%d %H') AS hora, " + AGREGADOS
				+ DESDE_RESPUESTAS + propia.donde() + " GROUP BY hora").params(propia.parametros).query().listOfRows();

		TreeMap<LocalDate, Acumulador> periodos = new TreeMap<>();
		for (Map<String, Object> fila : horas) {
			LocalDate dia = LocalDateTime.parse((String) fila.get("hora"), HORA).atOffset(ZoneOffset.UTC)
					.atZoneSameInstant(zonaId).toLocalDate();
			periodos.computeIfAbsent(inicioPeriodo(dia, agrupacion), d -> new Acumulador()).sumar(Acumulador.de(fila));
		}

		LocalDate primero = alcance.desde() != null ? inicioPeriodo(alcance.desde().atZone(zonaId).toLocalDate(), agrupacion)
				: periodos.isEmpty() ? null : periodos.firstKey();
		List<Punto> puntos = new ArrayList<>();
		if (primero != null) {
			Instant fin = alcance.hasta() != null ? alcance.hasta().minusNanos(1) : reloj.instant();
			LocalDate ultimo = inicioPeriodo(fin.atZone(zonaId).toLocalDate(), agrupacion);
			if (!periodos.isEmpty() && periodos.lastKey().isAfter(ultimo)) {
				ultimo = periodos.lastKey();
			}
			for (LocalDate d = primero; !d.isAfter(ultimo); d = siguiente(d, agrupacion)) {
				if (puntos.size() == MAXIMO_PUNTOS) {
					throw ErrorNegocio.reglaIncumplida("rango-demasiado-amplio", "Demasiados periodos (máximo "
							+ MAXIMO_PUNTOS + "): acorta el rango o agrupa por semanas o meses.");
				}
				puntos.add(new Punto(d, periodos.getOrDefault(d, new Acumulador()).cifras()));
			}
		}
		return new Evolucion(agrupacion, zonaId.getId(), puntos);
	}

	private List<Grupo> agrupar(Dimension dimension, Alcance alcance) {
		Consulta propia = new Consulta(alcance, UsuarioActual.id(), dimension);
		String select = "SELECT g.id AS id, " + dimension.nombre + " AS nombre, " + dimension.oposicion
				+ " AS oposicion_id, " + AGREGADOS + DESDE_RESPUESTAS + dimension.uniones;
		Map<Long, Map<String, Object>> filas = new LinkedHashMap<>();
		jdbc.sql(select + propia.donde() + " GROUP BY g.id ORDER BY nombre").params(propia.parametros).query()
				.listOfRows().forEach(f -> filas.put(numero(f, "id"), f));
		if (filas.isEmpty()) {
			return List.of();
		}

		// Medias de todos los usuarios para todos los grupos de la dimensión (en caché)
		@SuppressWarnings("unchecked")
		Map<Long, Acumulador> globales = (Map<Long, Acumulador>) medias.get(new ClaveMedia(dimension, alcance), clave -> {
			Consulta todos = new Consulta(alcance, null, dimension);
			Map<Long, Acumulador> mapa = new HashMap<>();
			jdbc.sql(select + todos.donde() + " GROUP BY g.id").params(todos.parametros).query()
					.listOfRows().forEach(f -> mapa.put(numero(f, "id"), Acumulador.de(f)));
			return mapa;
		});

		return filas.values().stream().map(f -> {
			Object opo = f.get("oposicion_id");
			return new Grupo(numero(f, "id"), (String) f.get("nombre"), opo == null ? null : ((Number) opo).longValue(),
					Acumulador.de(f).cifras(), media(globales.get(numero(f, "id"))));
		}).toList();
	}

	private Media media(Acumulador global) {
		if (global == null || global.usuarios < minimoUsuariosMedia || global.respuestas == 0) {
			return null;
		}
		return new Media(global.cifras().porcentajeAcierto(), global.usuarios);
	}

	private static ZoneId zona(String zona) {
		try {
			return ZoneId.of(zona);
		} catch (DateTimeException e) {
			throw ErrorNegocio.reglaIncumplida("zona-horaria-desconocida", "Zona horaria desconocida: " + zona);
		}
	}

	private static LocalDate inicioPeriodo(LocalDate dia, Agrupacion agrupacion) {
		return switch (agrupacion) {
			case DIA -> dia;
			case SEMANA -> dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
			case MES -> dia.withDayOfMonth(1);
		};
	}

	private static LocalDate siguiente(LocalDate inicio, Agrupacion agrupacion) {
		return switch (agrupacion) {
			case DIA -> inicio.plusDays(1);
			case SEMANA -> inicio.plusWeeks(1);
			case MES -> inicio.plusMonths(1);
		};
	}

	private static long numero(Map<String, Object> fila, String columna) {
		Object valor = fila.get(columna);
		return valor == null ? 0 : ((Number) valor).longValue();
	}

	/** Cláusula WHERE y sus parámetros para un alcance, de un usuario o de todos. */
	private static final class Consulta {

		private final StringBuilder donde = new StringBuilder(" WHERE 1 = 1");
		private final Map<String, Object> parametros = new HashMap<>();

		Consulta(Alcance alcance, Long usuarioId, Dimension dimension) {
			if (usuarioId != null) {
				donde.append(" AND r.usuario_id = :usuario");
				parametros.put("usuario", usuarioId);
			}
			// LocalDateTime en UTC: el conector no aplica ninguna conversión de zona.
			if (alcance.desde() != null) {
				donde.append(" AND r.fecha >= :desde");
				parametros.put("desde", LocalDateTime.ofInstant(alcance.desde(), ZoneOffset.UTC));
			}
			if (alcance.hasta() != null) {
				donde.append(" AND r.fecha < :hasta");
				parametros.put("hasta", LocalDateTime.ofInstant(alcance.hasta(), ZoneOffset.UTC));
			}
			if (alcance.oposicionId() != null) {
				parametros.put("oposicion", alcance.oposicionId());
				if (dimension == Dimension.TEMA || dimension == Dimension.OPOSICION) {
					donde.append(dimension == Dimension.TEMA ? " AND g.oposicion_id = :oposicion" : " AND g.id = :oposicion");
				} else {
					donde.append("""
							\sAND EXISTS (SELECT 1 FROM pregunta_tema ft JOIN tema fx ON fx.id = ft.tema_id AND fx.eliminado = 0
							              WHERE ft.pregunta_id = v.pregunta_id AND fx.oposicion_id = :oposicion)""");
				}
			}
		}

		String donde() {
			return donde.toString();
		}
	}

	/** Sumas parciales que se pueden combinar (horas en días, días en semanas...). */
	private static final class Acumulador {

		private long respuestas;
		private long aciertos;
		private long blancos;
		private long sumaTiempo;
		private long conTiempo;
		private long usuarios;

		static Acumulador de(Map<String, Object> fila) {
			Acumulador a = new Acumulador();
			a.respuestas = numero(fila, "respuestas");
			a.aciertos = numero(fila, "aciertos");
			a.blancos = numero(fila, "blancos");
			a.sumaTiempo = numero(fila, "suma_tiempo");
			a.conTiempo = numero(fila, "con_tiempo");
			a.usuarios = numero(fila, "usuarios");
			return a;
		}

		void sumar(Acumulador otro) {
			respuestas += otro.respuestas;
			aciertos += otro.aciertos;
			blancos += otro.blancos;
			sumaTiempo += otro.sumaTiempo;
			conTiempo += otro.conTiempo;
		}

		Cifras cifras() {
			Double porcentaje = respuestas == 0 ? null : Math.round(aciertos * 1000.0 / respuestas) / 10.0;
			Long tiempo = conTiempo == 0 ? null : Math.round((double) sumaTiempo / conTiempo);
			return new Cifras(respuestas, aciertos, respuestas - aciertos - blancos, blancos, porcentaje, tiempo);
		}
	}
}
