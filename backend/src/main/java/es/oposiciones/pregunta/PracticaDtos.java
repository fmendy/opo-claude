package es.oposiciones.pregunta;

import java.util.List;
import java.util.Set;

import es.oposiciones.pregunta.PreguntaDtos.Referencia;
import es.oposiciones.pregunta.PreguntaDtos.TemaReferencia;
import jakarta.validation.constraints.Size;

/**
 * DTO de la práctica con preguntas aleatorias. Ninguno de ellos revela la respuesta correcta.
 */
public final class PracticaDtos {

	private PracticaDtos() {
	}

	/**
	 * Alcance del sorteo (los filtros se combinan; vacío = todo lo visible).
	 *
	 * @param categoriaIds      categorías
	 * @param temaIds           temas
	 * @param oposicionId       oposición (deducida de los temas de cada pregunta)
	 * @param incluirDesarrollo si pueden salir preguntas de desarrollo (por defecto no)
	 * @param excluirIds        preguntas vistas hace poco (lo usan los anónimos, que no guardan nada)
	 * @param grupoId           practicar las categorías favoritas de este grupo del usuario (se leen
	 *                          en cada sorteo; sustituye a {@code categoriaIds})
	 */
	public record PeticionAleatoria(@Size(max = 50) Set<Long> categoriaIds, @Size(max = 50) Set<Long> temaIds,
			Long oposicionId, Boolean incluirDesarrollo, @Size(max = 50) Set<Long> excluirIds, Long grupoId) {
	}

	/**
	 * Pregunta lista para responder: opciones barajadas y sin indicar la correcta.
	 *
	 * @param id                 pregunta
	 * @param versionId          versión mostrada (se envía al corregir)
	 * @param tipo               TEST o DESARROLLO
	 * @param enunciado          enunciado
	 * @param opciones           opciones en el orden que debe verse
	 * @param categorias         categorías
	 * @param temas              temas con su oposición
	 * @param oposiciones        oposiciones deducidas de los temas
	 * @param examenesOficiales  exámenes oficiales en los que ha salido (fase 2)
	 * @param dificultad         dificultad calculada
	 * @param origen             origen
	 * @param detalleOrigen      detalle del origen
	 * @param revisionVigencia   puede estar desactualizada: cambió una norma que cita
	 */
	public record PreguntaPractica(Long id, Long versionId, String tipo, String enunciado,
			List<OpcionPractica> opciones, List<Referencia> categorias, List<TemaReferencia> temas,
			List<Referencia> oposiciones, List<AparicionExamen> examenesOficiales, String dificultad, String origen,
			String detalleOrigen, boolean revisionVigencia) {
	}

	/**
	 * @param id    id de la opción (se envía al corregir)
	 * @param texto texto
	 */
	public record OpcionPractica(Long id, String texto) {
	}

	/**
	 * Aparición de la pregunta en un examen oficial (se rellena a partir de la fase 2).
	 *
	 * @param examenId      examen oficial
	 * @param convocatoria  título de la convocatoria
	 * @param anio          año del examen
	 */
	public record AparicionExamen(Long examenId, String convocatoria, Integer anio) {
	}

	/**
	 * Pregunta encontrada al buscar por texto (para añadirla a una plantilla). Sin opciones ni
	 * respuesta correcta.
	 *
	 * @param id        id
	 * @param enunciado enunciado de la versión actual (recortado)
	 * @param estado    ACTIVA o, si es propia, BORRADOR
	 */
	public record PreguntaEncontrada(long id, String enunciado, String estado) {
	}
}
