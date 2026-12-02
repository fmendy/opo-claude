package es.oposiciones.pregunta;

import java.util.List;
import java.util.Set;

import es.oposiciones.pregunta.PreguntaDtos.Referencia;
import es.oposiciones.pregunta.PreguntaDtos.TemaReferencia;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
	 * @param soloNuevas        solo las que el usuario no ha respondido nunca (con sesión)
	 * @param normaId           solo las que citan esta norma en su fundamento
	 * @param articuloDesde     con {@code normaId}: primer artículo, incluido
	 * @param articuloHasta     con {@code normaId}: último artículo, incluido
	 */
	public record PeticionAleatoria(@Size(max = 50) Set<Long> categoriaIds, @Size(max = 50) Set<Long> temaIds,
			Long oposicionId, Boolean incluirDesarrollo, @Size(max = 50) Set<Long> excluirIds, Long grupoId,
			Boolean soloNuevas, Long normaId, @Min(0) @Max(100_000) Integer articuloDesde,
			@Min(0) @Max(100_000) Integer articuloHasta) {

		/**
		 * Sorteo sin los filtros añadidos después (preguntas nuevas, norma y artículos).
		 *
		 * @param categoriaIds      categorías
		 * @param temaIds           temas
		 * @param oposicionId       oposición
		 * @param incluirDesarrollo si pueden salir de desarrollo
		 * @param excluirIds        preguntas a evitar
		 * @param grupoId           favoritas de un grupo
		 */
		public PeticionAleatoria(Set<Long> categoriaIds, Set<Long> temaIds, Long oposicionId, Boolean incluirDesarrollo,
				Set<Long> excluirIds, Long grupoId) {
			this(categoriaIds, temaIds, oposicionId, incluirDesarrollo, excluirIds, grupoId, null, null, null, null);
		}
	}

	/**
	 * Cuántas preguntas hay con unos filtros y cuántas de ellas ha respondido ya el usuario.
	 *
	 * @param total  preguntas que pueden salir con esos filtros
	 * @param vistas de ellas, respondidas alguna vez por el usuario
	 */
	public record Cobertura(long total, long vistas) {
	}

	/**
	 * Norma citada por preguntas que se pueden practicar.
	 *
	 * @param normaId   norma
	 * @param titulo    título
	 * @param preguntas preguntas que la citan
	 */
	public record NormaConPreguntas(long normaId, String titulo, long preguntas) {
	}

	/**
	 * Artículo de una norma citado por preguntas que se pueden practicar.
	 *
	 * @param articulo  número del artículo (el primero que aparece en lo citado: «art. 34.2» es el 34)
	 * @param preguntas preguntas que lo citan
	 */
	public record ArticuloConPreguntas(long articulo, long preguntas) {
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
