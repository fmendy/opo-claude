package es.oposiciones.estudio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.pregunta.CatalogosPregunta.Dificultad;
import es.oposiciones.pregunta.Pregunta;
import es.oposiciones.pregunta.PreguntaRepositorio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Dificultad automática (plan §7.5). Toda pregunta nace en MEDIA; cada madrugada y cuando el
 * administrador pulsa «Recalcular ahora» se reclasifican las que tienen al menos
 * {@code opo.dificultad.minimo-respuestas} respuestas según su porcentaje de acierto y los
 * rangos de {@code cat_dificultad}. Solo se modifican (y quedan en el historial Envers) las
 * que cambian de nivel; el porcentaje, el número de respuestas y la fecha del cálculo se
 * guardan por SQL (datos derivados, sin historial).
 */
@Service
public class ServicioDificultad {

	private static final Logger LOG = LoggerFactory.getLogger(ServicioDificultad.class);
	private static final BigDecimal CIEN = BigDecimal.valueOf(100);

	private final JdbcClient jdbc;
	private final JdbcTemplate plantilla;
	private final PreguntaRepositorio preguntas;
	private final TransactionTemplate transacciones;
	private final Clock reloj;
	private final int minimoRespuestas;
	/** Evita dos recálculos a la vez (la tarea nocturna y el botón). */
	private final ReentrantLock enCurso = new ReentrantLock();

	/**
	 * @param jdbc             consultas
	 * @param plantilla        actualizaciones por lotes
	 * @param preguntas        repositorio de preguntas
	 * @param transacciones    transacción del recálculo
	 * @param reloj            reloj UTC
	 * @param minimoRespuestas respuestas necesarias para reclasificar una pregunta
	 */
	public ServicioDificultad(JdbcClient jdbc, JdbcTemplate plantilla, PreguntaRepositorio preguntas,
			TransactionTemplate transacciones,
			Clock reloj, @Value("${opo.dificultad.minimo-respuestas:30}") int minimoRespuestas) {
		this.jdbc = jdbc;
		this.plantilla = plantilla;
		this.preguntas = preguntas;
		this.transacciones = transacciones;
		this.reloj = reloj;
		this.minimoRespuestas = minimoRespuestas;
	}

	/**
	 * @param codigo        MUY_FACIL ... MUY_DIFICIL
	 * @param nombre        nombre
	 * @param aciertoMinimo porcentaje mínimo (incluido)
	 * @param aciertoMaximo porcentaje máximo (incluido)
	 */
	public record Rango(@NotNull String codigo, String nombre,
			@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal aciertoMinimo,
			@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal aciertoMaximo) {
	}

	/**
	 * @param rangos los cinco niveles
	 */
	public record PeticionRangos(@NotNull @Size(min = 5, max = 5) List<@Valid Rango> rangos) {
	}

	/**
	 * @param evaluadas        preguntas con respuestas suficientes
	 * @param cambiadas        preguntas que han cambiado de nivel
	 * @param sinDatos         preguntas con alguna respuesta pero menos del mínimo
	 * @param minimoRespuestas mínimo configurado
	 * @param porNivel         preguntas evaluadas en cada nivel
	 * @param fecha            instante del cálculo
	 */
	public record ResultadoRecalculo(int evaluadas, int cambiadas, int sinDatos, int minimoRespuestas,
			Map<String, Integer> porNivel, Instant fecha) {
	}

	/**
	 * @param opcionId   opción de la versión actual
	 * @param texto      texto
	 * @param correcta   si es la correcta
	 * @param elegida    veces elegida (en la versión actual)
	 */
	public record OpcionElegida(Long opcionId, String texto, boolean correcta, long elegida) {
	}

	/**
	 * Ficha de respuestas de una pregunta para el administrador.
	 *
	 * @param respuestas        respuestas totales (todas las versiones)
	 * @param aciertos          aciertos
	 * @param fallos            fallos (respuesta elegida incorrecta)
	 * @param blancos           en blanco
	 * @param porcentajeAcierto aciertos entre respuestas ({@code null} sin respuestas)
	 * @param dificultad        dificultad actual
	 * @param fechaCalculo      último recálculo
	 * @param minimoRespuestas  respuestas necesarias para reclasificarla
	 * @param opciones          opciones de la versión actual con las veces que se eligió cada una
	 * @param masElegidaId      opción más elegida de la versión actual
	 * @param otrasVersiones    respuestas dadas a versiones anteriores
	 */
	public record RespuestasPregunta(long respuestas, long aciertos, long fallos, long blancos,
			BigDecimal porcentajeAcierto, String dificultad, Instant fechaCalculo, int minimoRespuestas,
			List<OpcionElegida> opciones, Long masElegidaId, long otrasVersiones) {
	}

	/**
	 * Recálculo manual («Recalcular ahora»).
	 *
	 * @return resumen del recálculo
	 */
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public ResultadoRecalculo recalcularAhora() {
		return ContextoAuditoria.ejecutar(OrigenCambio.WEB, "Recálculo manual de la dificultad", this::recalcular);
	}

	/**
	 * Recálculo completo. Lo usan la tarea nocturna y el botón; si ya hay uno en marcha, 409.
	 *
	 * @return resumen del recálculo
	 */
	public ResultadoRecalculo recalcular() {
		if (!enCurso.tryLock()) {
			throw new ErrorNegocio(HttpStatus.CONFLICT, "recalculo-en-curso", "Ya hay un recálculo de dificultad en marcha.");
		}
		try {
			ResultadoRecalculo r = transacciones.execute(estado -> calcular());
			LOG.info("Dificultad recalculada: {} preguntas evaluadas, {} cambiadas", r.evaluadas(), r.cambiadas());
			return r;
		} finally {
			enCurso.unlock();
		}
	}

	private ResultadoRecalculo calcular() {
		Instant ahora = reloj.instant();
		List<Rango> rangos = rangos();
		record Cifras(long preguntaId, long respuestas, long aciertos, long dificultadId) {
		}
		List<Cifras> todas = jdbc.sql("""
				SELECT v.pregunta_id, COUNT(*), SUM(r.acierto), p.dificultad_id
				  FROM respuesta_usuario r
				  JOIN pregunta_version v ON v.id = r.pregunta_version_id
				  JOIN pregunta p ON p.id = v.pregunta_id AND p.eliminado = 0
				 GROUP BY v.pregunta_id, p.dificultad_id""")
				.query((rs, n) -> new Cifras(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4))).list();
		Map<String, Integer> porNivel = new java.util.LinkedHashMap<>();
		rangos.forEach(g -> porNivel.put(g.codigo(), 0));
		Map<Long, Dificultad> cambios = new HashMap<>();
		List<Long> sinCambio = new ArrayList<>();
		int sinDatos = 0;
		for (Cifras c : todas) {
			if (c.respuestas() < minimoRespuestas) {
				sinDatos++;
				continue;
			}
			Dificultad nivel = clasificar(porcentaje(c.aciertos(), c.respuestas()), rangos);
			porNivel.merge(nivel.name(), 1, Integer::sum);
			if (nivel.id() != c.dificultadId()) {
				cambios.put(c.preguntaId(), nivel);
			} else {
				sinCambio.add(c.preguntaId());
			}
		}
		// Las que cambian, por la entidad: quedan en el historial con su versión
		for (Pregunta p : preguntas.findAllById(cambios.keySet())) {
			p.setDificultad(cambios.get(p.getId()));
		}
		preguntas.flush();
		// Porcentaje y respuestas de todas (datos derivados: por SQL, sin revisión ni versión nuevas);
		// la fecha del cálculo, solo en las evaluadas
		Timestamp fecha = Timestamp.from(ahora);
		Set<Long> evaluadas = new HashSet<>(sinCambio);
		evaluadas.addAll(cambios.keySet());
		plantilla.batchUpdate("""
				UPDATE pregunta SET porcentaje_acierto = ?, total_respuestas = ?,
				       fecha_calculo_dificultad = CASE WHEN ? THEN ? ELSE fecha_calculo_dificultad END
				 WHERE id = ?""", todas, 500, (ps, c) -> {
			ps.setBigDecimal(1, porcentaje(c.aciertos(), c.respuestas()));
			ps.setLong(2, c.respuestas());
			ps.setBoolean(3, evaluadas.contains(c.preguntaId()));
			ps.setTimestamp(4, fecha);
			ps.setLong(5, c.preguntaId());
		});
		return new ResultadoRecalculo(cambios.size() + sinCambio.size(), cambios.size(), sinDatos, minimoRespuestas,
				porNivel, ahora);
	}

	/**
	 * @param p      porcentaje (0 a 100, dos decimales)
	 * @param rangos rangos de los cinco niveles
	 * @return nivel cuyo rango contiene el porcentaje
	 */
	static Dificultad clasificar(BigDecimal p, List<Rango> rangos) {
		for (Rango g : rangos) {
			if (p.compareTo(g.aciertoMinimo()) >= 0 && p.compareTo(g.aciertoMaximo()) <= 0) {
				return Dificultad.valueOf(g.codigo());
			}
		}
		throw new IllegalStateException("Ningún rango de dificultad contiene " + p + " %");
	}

	static BigDecimal porcentaje(long aciertos, long total) {
		return BigDecimal.valueOf(aciertos).multiply(CIEN).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
	}

	/**
	 * @return los cinco rangos, de muy fácil a muy difícil
	 */
	public List<Rango> rangos() {
		return jdbc.sql("SELECT codigo, nombre, acierto_minimo, acierto_maximo FROM cat_dificultad ORDER BY orden")
				.query((rs, n) -> new Rango(rs.getString(1), rs.getString(2), rs.getBigDecimal(3), rs.getBigDecimal(4)))
				.list();
	}

	/**
	 * Cambia los rangos. Deben cubrir del 0 al 100 sin huecos ni solapes, de más fácil a más
	 * difícil (el mínimo de cada nivel es el máximo del siguiente más 0,01).
	 *
	 * @param peticion los cinco rangos
	 * @return rangos guardados
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public List<Rango> cambiarRangos(PeticionRangos peticion) {
		List<Rango> nuevos = peticion.rangos();
		Map<Dificultad, Rango> porNivel = new EnumMap<>(Dificultad.class);
		for (Rango g : nuevos) {
			Dificultad d;
			try {
				d = Dificultad.valueOf(g.codigo());
			} catch (IllegalArgumentException e) {
				throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido", "'" + g.codigo() + "' no es un nivel de dificultad.");
			}
			porNivel.put(d, g);
		}
		if (porNivel.size() != Dificultad.values().length) {
			throw ErrorNegocio.reglaIncumplida("rangos-dificultad", "Hay que indicar los cinco niveles una vez cada uno.");
		}
		// De más fácil (rango más alto) a más difícil (rango más bajo)
		BigDecimal techo = CIEN;
		for (Dificultad d : Dificultad.values()) {
			Rango g = porNivel.get(d);
			BigDecimal min = g.aciertoMinimo();
			BigDecimal max = g.aciertoMaximo();
			if (min.stripTrailingZeros().scale() > 2 || max.stripTrailingZeros().scale() > 2) {
				throw ErrorNegocio.reglaIncumplida("rangos-dificultad", "Los porcentajes admiten como mucho dos decimales.");
			}
			if (max.compareTo(techo) != 0 || min.compareTo(max) > 0) {
				throw ErrorNegocio.reglaIncumplida("rangos-dificultad", "Los rangos deben ir de 100 a 0 sin huecos ni solapes: «"
						+ d.name() + "» tendría que acabar en " + techo + " %.");
			}
			techo = min.subtract(new BigDecimal("0.01"));
		}
		if (porNivel.get(Dificultad.MUY_DIFICIL).aciertoMinimo().signum() != 0) {
			throw ErrorNegocio.reglaIncumplida("rangos-dificultad", "El nivel más difícil debe empezar en 0 %.");
		}
		Timestamp ahora = Timestamp.from(reloj.instant());
		porNivel.forEach((d, g) -> jdbc.sql("""
				UPDATE cat_dificultad SET acierto_minimo = ?, acierto_maximo = ?, modificado_por = ?, fecha_modificacion = ?
				 WHERE id = ?""").params(g.aciertoMinimo(), g.aciertoMaximo(), UsuarioActual.id(), ahora, d.id()).update());
		return rangos();
	}

	/**
	 * @param preguntaId pregunta
	 * @return aciertos, fallos, blancos y opción más elegida
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public RespuestasPregunta respuestas(long preguntaId) {
		Pregunta p = preguntas.findById(preguntaId).orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", preguntaId));
		record Totales(long total, long aciertos, long blancos, long actuales) {
		}
		Totales t = jdbc.sql("""
				SELECT COUNT(*), COALESCE(SUM(r.acierto), 0), COALESCE(SUM(r.opcion_id IS NULL), 0),
				       COALESCE(SUM(v.id = ?), 0)
				  FROM respuesta_usuario r JOIN pregunta_version v ON v.id = r.pregunta_version_id
				 WHERE v.pregunta_id = ?""")
				.params(p.getVersionActual().getId(), preguntaId)
				.query((rs, n) -> new Totales(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4))).single();
		Map<Long, Long> veces = new HashMap<>();
		jdbc.sql("SELECT opcion_id, COUNT(*) FROM respuesta_usuario WHERE pregunta_version_id = ? AND opcion_id IS NOT NULL"
				+ " GROUP BY opcion_id").param(p.getVersionActual().getId())
				.query((rs, n) -> veces.put(rs.getLong(1), rs.getLong(2))).list();
		List<OpcionElegida> opciones = p.getVersionActual().getOpciones().stream()
				.map(o -> new OpcionElegida(o.getId(), o.getTexto(), o.isCorrecta(), veces.getOrDefault(o.getId(), 0L)))
				.toList();
		Long masElegida = opciones.stream().filter(o -> o.elegida() > 0)
				.max(java.util.Comparator.comparingLong(OpcionElegida::elegida)).map(OpcionElegida::opcionId).orElse(null);
		return new RespuestasPregunta(t.total(), t.aciertos(), t.total() - t.aciertos() - t.blancos(), t.blancos(),
				t.total() == 0 ? null : porcentaje(t.aciertos(), t.total()), p.getDificultad().name(),
				p.getFechaCalculoDificultad(), minimoRespuestas, opciones, masElegida, t.total() - t.actuales());
	}
}
