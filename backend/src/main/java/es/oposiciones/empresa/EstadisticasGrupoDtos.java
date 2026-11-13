package es.oposiciones.empresa;

import java.time.Instant;
import java.util.List;

/**
 * DTO del panel de estadísticas de una empresa por grupo y alumno.
 */
public final class EstadisticasGrupoDtos {

	private EstadisticasGrupoDtos() {
	}

	/**
	 * @param respuestas        respuestas
	 * @param aciertos          aciertos
	 * @param fallos            fallos
	 * @param blancos           en blanco
	 * @param porcentajeAcierto aciertos sobre respuestas (null sin respuestas)
	 * @param tiempoMedioMs     tiempo medio por respuesta (null sin datos)
	 */
	public record CifrasGrupo(long respuestas, long aciertos, long fallos, long blancos, Double porcentajeAcierto,
			Long tiempoMedioMs) {
	}

	/**
	 * @param usuarioId       alumno
	 * @param nick            nick
	 * @param desde           entrada en el grupo (desde ahí cuentan sus respuestas)
	 * @param ultimaRespuesta última respuesta contada
	 * @param cifras          sus cifras
	 */
	public record Alumno(long usuarioId, String nick, Instant desde, Instant ultimaRespuesta, CifrasGrupo cifras) {
	}

	/**
	 * @param id     categoría
	 * @param nombre nombre
	 * @param cifras cifras en las preguntas de esa categoría
	 */
	public record Categoria(long id, String nombre, CifrasGrupo cifras) {
	}

	/**
	 * Panel de un grupo: lo que sus alumnos han respondido a preguntas de la empresa desde que
	 * entraron en el grupo.
	 *
	 * @param grupoId       grupo
	 * @param cifras        total del grupo
	 * @param alumnos       cada alumno (también los que aún no han respondido)
	 * @param porCategoria  por categoría
	 */
	public record EstadisticasGrupo(long grupoId, CifrasGrupo cifras, List<Alumno> alumnos, List<Categoria> porCategoria) {
	}

	/**
	 * @param usuarioId alumno
	 * @param nick      nick
	 * @param cifras    sus cifras
	 * @param porCategoria por categoría
	 */
	public record EstadisticasAlumno(long usuarioId, String nick, CifrasGrupo cifras, List<Categoria> porCategoria) {
	}

	/**
	 * @param posicion   puesto (1 = primero)
	 * @param nick       nick del alumno
	 * @param aciertos   aciertos
	 * @param respuestas respuestas
	 * @param porcentajeAcierto aciertos sobre respuestas
	 * @param yo         si es el usuario que consulta
	 */
	public record PuestoRanking(int posicion, String nick, long aciertos, long respuestas, Double porcentajeAcierto,
			boolean yo) {
	}
}
