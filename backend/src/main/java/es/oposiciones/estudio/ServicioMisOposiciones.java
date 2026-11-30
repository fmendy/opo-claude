package es.oposiciones.estudio;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * «Mis oposiciones»: las que prepara cada usuario. La web las usa como filtro por defecto en la
 * práctica, el catálogo de exámenes y el inicio. Preferencia personal: sin Envers, se exporta y se
 * borra con la cuenta.
 */
@Service
public class ServicioMisOposiciones {

	/** Como mucho, para que el filtro siga teniendo sentido. */
	static final int MAXIMO = 10;

	/**
	 * @param id     oposición
	 * @param titulo título
	 * @param nivel  subgrupo (A1, A2, C1...)
	 */
	public record OposicionElegida(long id, String titulo, String nivel) {
	}

	/**
	 * @param oposicionIds oposiciones que prepara (vacía = ninguna)
	 */
	public record PeticionMisOposiciones(@NotNull @Size(max = MAXIMO) List<@NotNull Long> oposicionIds) {
	}

	private final JdbcClient jdbc;
	private final Clock reloj;

	/**
	 * @param jdbc  sentencias
	 * @param reloj reloj UTC
	 */
	public ServicioMisOposiciones(JdbcClient jdbc, Clock reloj) {
		this.jdbc = jdbc;
		this.reloj = reloj;
	}

	/**
	 * @return oposiciones del usuario (las borradas no salen), por título
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public List<OposicionElegida> mias() {
		return jdbc.sql("""
				SELECT o.id, o.titulo, n.codigo FROM usuario_oposicion uo
				  JOIN oposicion o ON o.id = uo.oposicion_id AND o.eliminado = 0
				  LEFT JOIN cat_nivel_oposicion n ON n.id = o.nivel_id
				 WHERE uo.usuario_id = ? ORDER BY o.titulo""").param(UsuarioActual.id())
				.query((rs, i) -> new OposicionElegida(rs.getLong(1), rs.getString(2), rs.getString(3))).list();
	}

	/**
	 * Sustituye las oposiciones del usuario.
	 *
	 * @param p oposiciones elegidas
	 * @return las guardadas
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public List<OposicionElegida> fijar(PeticionMisOposiciones p) {
		Set<Long> ids = new LinkedHashSet<>(p.oposicionIds());
		for (Long id : ids) {
			boolean existe = jdbc.sql("SELECT COUNT(*) FROM oposicion WHERE id = ? AND eliminado = 0 AND activa = 1")
					.param(id).query(Long.class).single() > 0;
			if (!existe) {
				throw ErrorNegocio.reglaIncumplida("oposicion-inexistente", "La oposición " + id + " no existe.");
			}
		}
		long usuario = UsuarioActual.id();
		jdbc.sql("DELETE FROM usuario_oposicion WHERE usuario_id = ?").param(usuario).update();
		Timestamp ahora = Timestamp.from(reloj.instant());
		ids.forEach(id -> jdbc.sql("INSERT INTO usuario_oposicion (usuario_id, oposicion_id, fecha_creacion) VALUES (?, ?, ?)")
				.params(usuario, id, ahora).update());
		return mias();
	}
}
