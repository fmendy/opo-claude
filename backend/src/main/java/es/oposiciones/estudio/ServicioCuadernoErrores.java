package es.oposiciones.estudio;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import jakarta.validation.constraints.NotNull;

/**
 * Cuaderno de errores: las preguntas que el usuario ha fallado alguna vez, con el motivo que anota (no lo
 * sabía, despiste, confusión o lectura) y cuántas veces las ha fallado. Datos personales con SQL, sin
 * Envers; se exportan y se borran con la cuenta.
 */
@Service
public class ServicioCuadernoErrores {

	/** Por qué falló una pregunta. */
	public enum Motivo {
		/** No conocía la respuesta. */
		NO_LO_SABIA,
		/** La sabía, pero se equivocó por descuido. */
		DESPISTE,
		/** Confundió conceptos, plazos u órganos parecidos. */
		CONFUSION,
		/** Leyó mal el enunciado o las opciones. */
		LECTURA
	}

	/** Preguntas que se listan como mucho. */
	static final int MAXIMO_LISTA = 200;

	/**
	 * @param motivo por qué la falló
	 */
	public record PeticionMotivoFallo(@NotNull Motivo motivo) {
	}

	/**
	 * @param preguntaId     pregunta
	 * @param enunciado      enunciado actual
	 * @param motivo         motivo anotado ({@code null} si aún no lo ha clasificado)
	 * @param fallos         veces que la ha fallado (o dejado en blanco)
	 * @param ultimoFallo    la última vez
	 * @param ultimaAcertada si su última respuesta fue un acierto (ya la domina)
	 */
	public record ErrorAnotado(long preguntaId, String enunciado, Motivo motivo, long fallos, Instant ultimoFallo,
			boolean ultimaAcertada) {
	}

	/**
	 * @param porMotivo     preguntas falladas con cada motivo
	 * @param sinClasificar preguntas falladas sin motivo anotado
	 * @param preguntas     las falladas (filtradas), de la fallada más recientemente a la que menos
	 */
	public record CuadernoErrores(Map<Motivo, Long> porMotivo, long sinClasificar, List<ErrorAnotado> preguntas) {
	}

	private final JdbcClient jdbc;
	private final Clock reloj;

	/**
	 * @param jdbc  sentencias
	 * @param reloj reloj UTC
	 */
	public ServicioCuadernoErrores(JdbcClient jdbc, Clock reloj) {
		this.jdbc = jdbc;
		this.reloj = reloj;
	}

	/**
	 * Anota por qué falló una pregunta. Solo de las que ha fallado alguna vez.
	 *
	 * @param preguntaId pregunta
	 * @param p          motivo
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void anotar(long preguntaId, PeticionMotivoFallo p) {
		long usuario = UsuarioActual.id();
		long fallos = jdbc.sql("""
				SELECT COUNT(*) FROM respuesta_usuario r JOIN pregunta_version v ON v.id = r.pregunta_version_id
				 WHERE r.usuario_id = ? AND v.pregunta_id = ? AND r.acierto = 0""").params(usuario, preguntaId)
				.query(Long.class).single();
		if (fallos == 0) {
			throw ErrorNegocio.reglaIncumplida("sin-fallo", "Solo puedes anotar el motivo de una pregunta que has fallado.");
		}
		jdbc.sql("""
				INSERT INTO motivo_fallo (usuario_id, pregunta_id, motivo, fecha) VALUES (?, ?, ?, ?)
				ON DUPLICATE KEY UPDATE motivo = VALUES(motivo), fecha = VALUES(fecha)""")
				.params(usuario, preguntaId, p.motivo().name(), LocalDateTime.ofInstant(reloj.instant(), ZoneOffset.UTC))
				.update();
	}

	/**
	 * @param preguntaId pregunta cuyo motivo se quita
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void quitar(long preguntaId) {
		jdbc.sql("DELETE FROM motivo_fallo WHERE usuario_id = ? AND pregunta_id = ?").params(UsuarioActual.id(), preguntaId)
				.update();
	}

	/**
	 * @param motivo      solo las de este motivo, o {@code SIN} las que no tienen ({@code null} = todas)
	 * @param oposicionId solo las de esta oposición (opcional)
	 * @return recuento por motivo y las preguntas falladas
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public CuadernoErrores cuaderno(String motivo, Long oposicionId) {
		Map<String, Object> p = new HashMap<>();
		p.put("usuario", UsuarioActual.id());
		String filtroOposicion = "";
		if (oposicionId != null) {
			filtroOposicion = " AND EXISTS (SELECT 1 FROM pregunta_tema pt JOIN tema t ON t.id = pt.tema_id AND t.eliminado = 0"
					+ " WHERE pt.pregunta_id = f.pregunta_id AND t.oposicion_id = :oposicion)";
			p.put("oposicion", oposicionId);
		}
		String base = """
				FROM (SELECT v.pregunta_id, COUNT(*) AS fallos, MAX(r.fecha) AS ultimo FROM respuesta_usuario r
				        JOIN pregunta_version v ON v.id = r.pregunta_version_id
				       WHERE r.usuario_id = :usuario AND r.acierto = 0 GROUP BY v.pregunta_id) f
				  JOIN pregunta p ON p.id = f.pregunta_id AND p.eliminado = 0
				  LEFT JOIN motivo_fallo m ON m.usuario_id = :usuario AND m.pregunta_id = f.pregunta_id
				 WHERE 1 = 1""" + filtroOposicion;
		Map<Motivo, Long> porMotivo = new EnumMap<>(Motivo.class);
		for (Motivo m : Motivo.values()) {
			porMotivo.put(m, 0L);
		}
		long[] sin = new long[1];
		jdbc.sql("SELECT m.motivo, COUNT(*) " + base + " GROUP BY m.motivo").params(p).query(rs -> {
			String m = rs.getString(1);
			if (m == null) {
				sin[0] = rs.getLong(2);
			} else {
				porMotivo.put(Motivo.valueOf(m), rs.getLong(2));
			}
		});
		String filtroMotivo = "";
		if ("SIN".equals(motivo)) {
			filtroMotivo = " AND m.motivo IS NULL";
		} else if (motivo != null && !motivo.isBlank()) {
			try {
				p.put("motivo", Motivo.valueOf(motivo).name());
			} catch (IllegalArgumentException e) {
				throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido",
						"El motivo es NO_LO_SABIA, DESPISTE, CONFUSION, LECTURA o SIN.");
			}
			filtroMotivo = " AND m.motivo = :motivo";
		}
		List<ErrorAnotado> preguntas = new ArrayList<>(jdbc.sql("""
				SELECT f.pregunta_id, va.enunciado, m.motivo, f.fallos, f.ultimo,
				       COALESCE((SELECT rp.ultimo_acierto FROM repaso_pregunta rp
				                  WHERE rp.usuario_id = :usuario AND rp.pregunta_id = f.pregunta_id), 0)
				""" + base.replace("JOIN pregunta p ON p.id = f.pregunta_id AND p.eliminado = 0",
				"JOIN pregunta p ON p.id = f.pregunta_id AND p.eliminado = 0 JOIN pregunta_version va ON va.id = p.version_actual_id")
				+ filtroMotivo + " ORDER BY f.ultimo DESC, f.pregunta_id LIMIT " + MAXIMO_LISTA).params(p)
				.query((rs, i) -> new ErrorAnotado(rs.getLong(1), rs.getString(2),
						rs.getString(3) == null ? null : Motivo.valueOf(rs.getString(3)), rs.getLong(4),
						rs.getObject(5, LocalDateTime.class).toInstant(ZoneOffset.UTC), rs.getBoolean(6)))
				.list());
		return new CuadernoErrores(porMotivo, sin[0], preguntas);
	}
}
