package es.oposiciones.moderacion;

import java.time.Instant;
import java.util.List;

import es.oposiciones.pregunta.PreguntaDtos.PreguntaDetalle;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO de reportes y moderación (plan §7.4).
 */
public final class ModeracionDtos {

	private ModeracionDtos() {
	}

	/**
	 * @param motivo     código de {@code cat_motivo_reporte}
	 * @param comentario explicación opcional
	 * @param versionId  versión que vio el usuario (por defecto, la actual)
	 */
	public record PeticionReporte(@NotBlank String motivo, @Size(max = 1000) String comentario, Long versionId) {
	}

	/**
	 * Confirmación al usuario que reporta. No dice cuántos reportes lleva la pregunta.
	 *
	 * @param id     id del reporte
	 * @param motivo motivo
	 * @param fecha  fecha
	 */
	public record ReporteCreado(Long id, String motivo, Instant fecha) {
	}

	/**
	 * Reporte visto por el autor de la pregunta: sin la identidad de quien reporta.
	 *
	 * @param id             id
	 * @param motivo         motivo
	 * @param comentario     comentario
	 * @param numeroVersion  versión reportada
	 * @param estado         ABIERTO, EN_REVISION o RESUELTO
	 * @param resolucion     resolución, si la hay
	 * @param notaResolucion nota del administrador
	 * @param fecha          fecha del reporte
	 */
	public record ReporteRecibido(Long id, String motivo, String comentario, int numeroVersion, String estado,
			String resolucion, String notaResolucion, Instant fecha) {
	}

	/**
	 * Reporte visto por el administrador.
	 *
	 * @param id              id
	 * @param motivo          motivo
	 * @param comentario      comentario
	 * @param numeroVersion   versión reportada
	 * @param usuarioId       quien reporta ({@code null} si se anonimizó)
	 * @param nick            su nick
	 * @param estado          estado
	 * @param resolucion      resolución, si la hay
	 * @param notaResolucion  nota
	 * @param fecha           fecha del reporte
	 * @param fechaResolucion fecha de la resolución
	 */
	public record ReporteAdmin(Long id, String motivo, String comentario, int numeroVersion, Long usuarioId,
			String nick, String estado, String resolucion, String notaResolucion, Instant fecha,
			Instant fechaResolucion) {
	}

	/**
	 * @param motivo motivo
	 * @param total  reportes sin resolver con ese motivo
	 */
	public record RecuentoMotivo(String motivo, long total) {
	}

	/**
	 * Pregunta en la cola de revisión.
	 *
	 * @param preguntaId          pregunta
	 * @param enunciado           enunciado de la versión actual
	 * @param estado              estado de la pregunta
	 * @param numeroVersion       versión actual
	 * @param reportesSinResolver reportes pendientes
	 * @param primerReporte       fecha del reporte pendiente más antiguo
	 * @param motivos             recuento por motivo
	 */
	public record ElementoCola(Long preguntaId, String enunciado, String estado, int numeroVersion,
			long reportesSinResolver, Instant primerReporte, List<RecuentoMotivo> motivos) {
	}

	/**
	 * Todo lo necesario para decidir: la pregunta (con la respuesta correcta) y sus reportes.
	 *
	 * @param pregunta pregunta con su versión actual
	 * @param reportes reportes, primero los pendientes y después los más recientes
	 */
	public record DetalleRevision(PreguntaDetalle pregunta, List<ReporteAdmin> reportes) {
	}

	/**
	 * @param resolucion DESCARTADO, CORREGIDA o RETIRADA
	 * @param nota       nota para el autor y para quienes reportaron
	 * @param version    versión leída de la pregunta (concurrencia optimista)
	 */
	public record PeticionResolucion(@NotBlank String resolucion, @Size(max = 1000) String nota,
			@NotNull Long version) {
	}

	/**
	 * @param estado            estado en que queda la pregunta
	 * @param reportesResueltos reportes cerrados
	 */
	public record ResultadoResolucion(String estado, int reportesResueltos) {
	}
}
