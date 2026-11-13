package es.oposiciones.empresa;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Regla única de acceso a los contenidos privados de una empresa (preguntas y categorías):
 * los ven su equipo (propietario y gestores) y los alumnos de sus grupos, y solo mientras la
 * empresa esté verificada. Al salir del grupo, o al suspenderse la empresa, se dejan de ver.
 *
 * <p>Otros módulos la usan como fragmento SQL ({@link #EMPRESAS_ACCESIBLES}) dentro de sus
 * propias consultas o con las comprobaciones puntuales de esta clase.</p>
 */
@Component
public class AccesoEmpresas {

	/**
	 * Subconsulta con los ids de las empresas verificadas a las que el usuario
	 * {@code :usuarioAcceso} tiene acceso (equipo o alumno de alguno de sus grupos).
	 */
	public static final String EMPRESAS_ACCESIBLES = """
			SELECT e.id FROM empresa e
			 WHERE e.eliminado = 0 AND e.estado_id = 2
			   AND (EXISTS (SELECT 1 FROM empresa_usuario eu WHERE eu.empresa_id = e.id AND eu.usuario_id = :usuarioAcceso)
			        OR EXISTS (SELECT 1 FROM grupo g JOIN grupo_miembro gm ON gm.grupo_id = g.id
			                    WHERE g.empresa_id = e.id AND g.eliminado = 0 AND gm.usuario_id = :usuarioAcceso))""";

	private final JdbcClient jdbc;

	/**
	 * @param jdbc consultas
	 */
	public AccesoEmpresas(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param usuarioId usuario ({@code null} = anónimo)
	 * @return ids de las empresas cuyos contenidos publicados puede ver
	 */
	public java.util.List<Long> accesibles(Long usuarioId) {
		return usuarioId == null ? java.util.List.of()
				: jdbc.sql(EMPRESAS_ACCESIBLES).param("usuarioAcceso", usuarioId).query(Long.class).list();
	}

	/**
	 * @param usuarioId usuario ({@code null} = anónimo)
	 * @param empresaId empresa
	 * @return si puede ver los contenidos publicados de la empresa
	 */
	public boolean puedeVer(Long usuarioId, long empresaId) {
		return usuarioId != null && jdbc.sql("SELECT COUNT(*) FROM (" + EMPRESAS_ACCESIBLES + ") a WHERE a.id = :empresa")
				.param("usuarioAcceso", usuarioId).param("empresa", empresaId).query(Long.class).single() > 0;
	}

	/**
	 * @param usuarioId usuario ({@code null} = anónimo)
	 * @param grupoId   grupo
	 * @return si es del equipo de la empresa (verificada) dueña del grupo
	 */
	public boolean gestionaGrupo(Long usuarioId, long grupoId) {
		return empresaDeGrupo(grupoId).map(e -> gestiona(usuarioId, e)).orElse(false);
	}

	/**
	 * @param grupoId grupo
	 * @return empresa del grupo, si existe y no está borrado
	 */
	public java.util.Optional<Long> empresaDeGrupo(long grupoId) {
		return jdbc.sql("SELECT empresa_id FROM grupo WHERE id = ? AND eliminado = 0").param(grupoId).query(Long.class).optional();
	}

	/**
	 * Categorías favoritas de un grupo para practicar; se leen en cada consulta, así que un
	 * cambio de la empresa se aplica al momento.
	 *
	 * @param usuarioId alumno
	 * @param grupoId   grupo
	 * @return sus categorías favoritas (no eliminadas), o vacío si el usuario no es alumno del grupo
	 *         o la empresa no está verificada
	 */
	public java.util.Optional<java.util.List<Long>> favoritasDeMiGrupo(long usuarioId, long grupoId) {
		boolean alumno = jdbc.sql("""
				SELECT COUNT(*) FROM grupo_miembro gm JOIN grupo g ON g.id = gm.grupo_id AND g.eliminado = 0
				  JOIN empresa e ON e.id = g.empresa_id AND e.estado_id = 2 AND e.eliminado = 0
				 WHERE gm.grupo_id = :grupo AND gm.usuario_id = :usuario""")
				.param("grupo", grupoId).param("usuario", usuarioId).query(Long.class).single() > 0;
		if (!alumno) {
			return java.util.Optional.empty();
		}
		return java.util.Optional.of(jdbc.sql("""
				SELECT f.categoria_id FROM grupo_categoria_favorita f JOIN categoria c ON c.id = f.categoria_id AND c.eliminado = 0
				 WHERE f.grupo_id = ?""").param(grupoId).query(Long.class).list());
	}

	/**
	 * @param usuarioId usuario ({@code null} = anónimo)
	 * @param empresaId empresa
	 * @return si es del equipo (propietario o gestor) de la empresa y esta está verificada
	 */
	public boolean gestiona(Long usuarioId, long empresaId) {
		return usuarioId != null && jdbc.sql("""
				SELECT COUNT(*) FROM empresa e JOIN empresa_usuario eu ON eu.empresa_id = e.id
				 WHERE e.id = :empresa AND e.eliminado = 0 AND e.estado_id = 2 AND eu.usuario_id = :usuario""")
				.param("empresa", empresaId).param("usuario", usuarioId).query(Long.class).single() > 0;
	}
}
