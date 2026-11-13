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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.estudio.RepasoDtos.DiaRepaso;
import es.oposiciones.estudio.RepasoDtos.PeticionRepaso;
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
		Filtro f = filtro(null, null);
		Map<String, Object> p = new HashMap<>(f.parametros());
		p.put("usuario", UsuarioActual.id());
		p.put("finHoy", Timestamp.from(finHoy));
		String base = "FROM repaso_pregunta r JOIN pregunta p ON p.id = r.pregunta_id WHERE r.usuario_id = :usuario AND "
				+ f.where();
		long pendientes = contar("SELECT COUNT(*) " + base + " AND r.proxima_revision < :finHoy", p);
		long falladas = contar("SELECT COUNT(*) " + base + " AND r.ultimo_acierto = 0", p);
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
		return new ResumenRepaso(pendientes, falladas, total, cajas, dias);
	}

	/**
	 * @param peticion modo, alcance y preguntas ya vistas
	 * @return la siguiente pregunta: en HOY, primero las de cajas bajas y las más atrasadas;
	 *         en FALLADAS, primero las falladas más recientemente
	 * @throws ErrorNegocio 404 {@code sin-preguntas} si no queda ninguna
	 */
	@Transactional(readOnly = true)
	public PreguntaRepaso siguiente(PeticionRepaso peticion) {
		boolean falladas = "FALLADAS".equalsIgnoreCase(peticion.modo());
		if (peticion.modo() != null && !falladas && !"HOY".equalsIgnoreCase(peticion.modo())) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido", "El modo de repaso es HOY o FALLADAS.");
		}
		Filtro f = filtro(peticion.oposicionId(), peticion.excluirIds());
		Map<String, Object> p = new HashMap<>(f.parametros());
		p.put("usuario", UsuarioActual.id());
		String condicion;
		if (falladas) {
			condicion = " AND r.ultimo_acierto = 0";
		} else {
			condicion = " AND r.proxima_revision < :finHoy";
			p.put("finHoy", Timestamp.from(finDelDia(zona(peticion.zona()), 0)));
		}
		String base = "FROM repaso_pregunta r JOIN pregunta p ON p.id = r.pregunta_id WHERE r.usuario_id = :usuario AND "
				+ f.where() + condicion;
		String orden = falladas ? " ORDER BY r.fecha_ultima_respuesta DESC, r.id" : " ORDER BY r.caja, r.proxima_revision, r.id";
		record Fila(long preguntaId, int caja) {
		}
		Optional<Fila> fila = jdbc.sql("SELECT r.pregunta_id, r.caja " + base + orden + " LIMIT 1").params(p)
				.query((rs, n) -> new Fila(rs.getLong(1), rs.getInt(2))).optional();
		if (fila.isEmpty()) {
			throw new ErrorNegocio(HttpStatus.NOT_FOUND, "sin-preguntas",
					falladas ? "No tienes preguntas falladas pendientes." : "Hoy no te toca repasar nada más.");
		}
		long pendientes = contar("SELECT COUNT(*) " + base, p);
		return new PreguntaRepaso(preguntas.practica(fila.get().preguntaId()), fila.get().caja(), pendientes);
	}

	private record Filtro(String where, Map<String, Object> parametros) {
	}

	private static Filtro filtro(Long oposicionId, java.util.Collection<Long> excluir) {
		VisibilidadPreguntas v = VisibilidadPreguntas.publicas().sueltas().soloTest(false).deOposicion(oposicionId)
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
