package es.oposiciones.estudio;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.pregunta.VisibilidadPreguntas;
import jakarta.validation.constraints.Size;

/**
 * Marcadores y notas personales por pregunta (plan §7.5). Solo los ve su dueño. Se puede
 * marcar o anotar cualquier pregunta que el usuario pueda ver: visible para todos o propia.
 */
@Service
public class ServicioPersonal {

	/** Longitud máxima de una nota. */
	public static final int MAXIMO_NOTA = 4000;

	private final JdbcClient jdbc;
	private final Clock reloj;

	/**
	 * @param jdbc  consultas
	 * @param reloj reloj UTC
	 */
	public ServicioPersonal(JdbcClient jdbc, Clock reloj) {
		this.jdbc = jdbc;
		this.reloj = reloj;
	}

	/**
	 * @param marcada         si está marcada
	 * @param nota            nota personal (o {@code null})
	 * @param notaModificada  última modificación de la nota
	 */
	public record EstadoPersonal(boolean marcada, String nota, Instant notaModificada) {
	}

	/**
	 * @param texto nota ({@code null} o vacía = borrarla)
	 */
	public record PeticionNota(@Size(max = MAXIMO_NOTA) String texto) {
	}

	/**
	 * @param preguntaId pregunta
	 * @param enunciado  enunciado de la versión actual
	 * @param tipo       TEST o DESARROLLO
	 * @param marcada    si está marcada
	 * @param nota       nota personal
	 * @param fecha      lo último que hizo el usuario con ella (marcar o anotar)
	 * @param visible    si sigue disponible (no retirada ni borrada)
	 */
	public record PreguntaGuardada(Long preguntaId, String enunciado, String tipo, boolean marcada, String nota,
			Instant fecha, boolean visible) {
	}

	/**
	 * @param preguntaId pregunta visible o propia
	 * @return marcador y nota del usuario
	 */
	@Transactional(readOnly = true)
	public EstadoPersonal estado(long preguntaId) {
		exigirVisible(preguntaId);
		return leer(UsuarioActual.id(), preguntaId);
	}

	/**
	 * @param preguntaId pregunta visible o propia
	 * @param marcar     marcar o desmarcar (idempotente)
	 * @return estado tras el cambio
	 */
	@Transactional
	public EstadoPersonal marcar(long preguntaId, boolean marcar) {
		exigirVisible(preguntaId);
		long usuario = UsuarioActual.id();
		if (marcar) {
			jdbc.sql("INSERT IGNORE INTO pregunta_marcada (usuario_id, pregunta_id, fecha) VALUES (?, ?, ?)")
					.params(usuario, preguntaId, Timestamp.from(reloj.instant())).update();
		} else {
			jdbc.sql("DELETE FROM pregunta_marcada WHERE usuario_id = ? AND pregunta_id = ?").params(usuario, preguntaId)
					.update();
		}
		return leer(usuario, preguntaId);
	}

	/**
	 * @param preguntaId pregunta visible o propia
	 * @param texto      nota (vacía = borrarla)
	 * @return estado tras el cambio
	 */
	@Transactional
	public EstadoPersonal anotar(long preguntaId, String texto) {
		exigirVisible(preguntaId);
		long usuario = UsuarioActual.id();
		String limpio = texto == null ? "" : TextoSeguro.exigir(texto.strip(), "texto");
		if (limpio.length() > MAXIMO_NOTA) {
			throw ErrorNegocio.reglaIncumplida("nota-larga", "La nota no puede pasar de " + MAXIMO_NOTA + " caracteres.");
		}
		if (limpio.isEmpty()) {
			jdbc.sql("DELETE FROM nota_pregunta WHERE usuario_id = ? AND pregunta_id = ?").params(usuario, preguntaId)
					.update();
		} else {
			Timestamp ahora = Timestamp.from(reloj.instant());
			jdbc.sql("""
					INSERT INTO nota_pregunta (usuario_id, pregunta_id, texto, fecha_creacion, fecha_modificacion)
					VALUES (?, ?, ?, ?, ?)
					ON DUPLICATE KEY UPDATE texto = VALUES(texto), fecha_modificacion = VALUES(fecha_modificacion)""")
					.params(usuario, preguntaId, limpio, ahora, ahora).update();
		}
		return leer(usuario, preguntaId);
	}

	/**
	 * @param filtro TODAS (por defecto), MARCADAS o NOTAS
	 * @param texto  texto a buscar en el enunciado o la nota (opcional)
	 * @param pagina página (desde 0)
	 * @param tamano tamaño de página (1 a 100)
	 * @return preguntas marcadas o con nota, de la más reciente a la más antigua
	 */
	@Transactional(readOnly = true)
	public Pagina<PreguntaGuardada> guardadas(String filtro, String texto, int pagina, int tamano) {
		String f = filtro == null || filtro.isBlank() ? "TODAS" : filtro.strip().toUpperCase();
		if (!List.of("TODAS", "MARCADAS", "NOTAS").contains(f)) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido", "El filtro es TODAS, MARCADAS o NOTAS.");
		}
		int t = Math.clamp(tamano, 1, 100);
		int pag = Math.max(0, pagina);
		VisibilidadPreguntas v = VisibilidadPreguntas.para(UsuarioActual.id());
		Map<String, Object> p = new HashMap<>(v.parametros());
		p.put("usuario", UsuarioActual.id());
		// Unión de marcadas y anotadas, con su fecha más reciente
		String guardadas = """
				SELECT g.pregunta_id, MAX(g.marcada) AS marcada, MAX(g.fecha) AS fecha FROM (
				  SELECT pregunta_id, 1 AS marcada, fecha FROM pregunta_marcada WHERE usuario_id = :usuario
				  UNION ALL
				  SELECT pregunta_id, 0 AS marcada, fecha_modificacion FROM nota_pregunta WHERE usuario_id = :usuario
				) g GROUP BY g.pregunta_id""";
		StringBuilder donde = new StringBuilder(" WHERE p.eliminado = 0");
		if (f.equals("MARCADAS")) {
			donde.append(" AND g.marcada = 1");
		} else if (f.equals("NOTAS")) {
			donde.append(" AND n.id IS NOT NULL");
		}
		if (texto != null && !texto.isBlank()) {
			donde.append(" AND (v.enunciado LIKE :texto OR n.texto LIKE :texto)");
			p.put("texto", "%" + texto.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
		}
		String desde = " FROM (" + guardadas + ") g JOIN pregunta p ON p.id = g.pregunta_id"
				+ " JOIN pregunta_version v ON v.id = p.version_actual_id"
				+ " LEFT JOIN nota_pregunta n ON n.usuario_id = :usuario AND n.pregunta_id = g.pregunta_id" + donde;
		long total = jdbc.sql("SELECT COUNT(*)" + desde).params(p).query(Long.class).single();
		p.put("limite", t);
		p.put("desplazamiento", pag * t);
		List<PreguntaGuardada> filas = jdbc.sql("SELECT g.pregunta_id, v.enunciado, p.tipo_id, g.marcada, n.texto, g.fecha, ("
				+ v.where() + ") AS visible" + desde + " ORDER BY g.fecha DESC, g.pregunta_id LIMIT :limite OFFSET :desplazamiento")
				.params(p)
				.query((rs, n) -> new PreguntaGuardada(rs.getLong(1), rs.getString(2), rs.getLong(3) == 2 ? "DESARROLLO" : "TEST",
						rs.getBoolean(4), rs.getString(5), rs.getTimestamp(6).toInstant(), rs.getBoolean(7)))
				.list();
		return new Pagina<>(filas, pag, t, total, (int) ((total + t - 1) / t));
	}

	private EstadoPersonal leer(long usuario, long preguntaId) {
		boolean marcada = jdbc.sql("SELECT COUNT(*) FROM pregunta_marcada WHERE usuario_id = ? AND pregunta_id = ?")
				.params(usuario, preguntaId).query(Long.class).single() > 0;
		record Nota(String texto, Instant fecha) {
		}
		Nota nota = jdbc.sql("SELECT texto, fecha_modificacion FROM nota_pregunta WHERE usuario_id = ? AND pregunta_id = ?")
				.params(usuario, preguntaId).query((rs, n) -> new Nota(rs.getString(1), rs.getTimestamp(2).toInstant()))
				.optional().orElse(new Nota(null, null));
		return new EstadoPersonal(marcada, nota.texto(), nota.fecha());
	}

	/** Visible para el usuario o propia (no eliminada); si no, 404 como si no existiera. */
	private void exigirVisible(long preguntaId) {
		VisibilidadPreguntas v = VisibilidadPreguntas.para(UsuarioActual.id());
		Map<String, Object> p = new HashMap<>(v.parametros());
		p.put("id", preguntaId);
		p.put("usuario", UsuarioActual.id());
		boolean visible = jdbc.sql("SELECT COUNT(*) FROM pregunta p WHERE p.id = :id AND ((" + v.where()
				+ ") OR (p.autor_id = :usuario AND p.eliminado = 0))").params(p).query(Long.class).single() > 0;
		if (!visible) {
			throw ErrorNegocio.noEncontrado("pregunta", preguntaId);
		}
	}
}
