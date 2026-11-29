package es.oposiciones.paquete;

import java.time.Instant;
import java.util.List;

/** DTOs de los paquetes de contenido (administración). */
public final class PaqueteDtos {

	private PaqueteDtos() {
	}

	/**
	 * Paquete subido, sin el detalle de sus diferencias.
	 *
	 * @param estado ANALIZADO (pendiente de aplicar), APLICANDO, APLICADO, FALLIDO o DESCARTADO
	 */
	public record PaqueteResumen(long id, String nombre, String estado, Instant fechaCreacion, String creadoPor,
			Instant fechaAplicacion, String aplicadoPor, ResumenPaquete resumen) {
	}

	/**
	 * Paquete con lo que cambiaría al aplicarlo y, una vez aplicado, lo que se hizo.
	 *
	 * @param resultado null hasta que termine de aplicarse
	 */
	public record PaqueteDetalle(PaqueteResumen paquete, DiferenciasPaquete diferencias, ResultadoPaquete resultado) {
	}

	/**
	 * Recuentos de la vista previa. Los tres últimos faltan en las vistas previas guardadas antes de
	 * existir (por eso admiten null).
	 *
	 * @param temasModificados         temas existentes cuyo título o descripción cambiaría
	 * @param convocatoriasNuevas      convocatorias que se crearían
	 * @param convocatoriasModificadas convocatorias existentes que se pondrían al día
	 */
	public record ResumenPaquete(int normasNuevas, int oposicionesNuevas, int temasNuevos, int categoriasNuevas,
			int preguntasNuevas, int preguntasModificadas, int preguntasAdoptadas, int preguntasSinCambios,
			int preguntasOmitidas, int examenesNuevos, int plantillasNuevas, int errores, int avisos,
			Integer temasModificados, Integer convocatoriasNuevas, Integer convocatoriasModificadas) {
	}

	/**
	 * Vista previa: qué crearía y qué cambiaría el paquete respecto a la base de datos actual. Las
	 * normas, oposiciones, categorías, exámenes y plantillas que ya existen no se modifican; las
	 * preguntas, los temas y las convocatorias, sí.
	 *
	 * @param preguntas                solo las que cambian (nuevas, modificadas, adoptadas u omitidas)
	 * @param errores                  elementos que no se aplicarán
	 * @param avisos                   situaciones a revisar que no impiden aplicar
	 * @param convocatoriasNuevas      «oposición: convocatoria» que se crearían
	 * @param convocatoriasModificadas «oposición: convocatoria» que se pondrían al día (datos, enlaces o temario)
	 */
	public record DiferenciasPaquete(ResumenPaquete resumen, List<String> normasNuevas, List<String> oposicionesNuevas,
			List<String> categoriasNuevas, List<String> examenesNuevos, List<String> plantillasNuevas,
			List<CambioPreguntaPaquete> preguntas, List<IncidenciaPaquete> errores, List<IncidenciaPaquete> avisos,
			List<String> convocatoriasNuevas, List<String> convocatoriasModificadas) {
	}

	/**
	 * @param accion     NUEVA, MODIFICADA, ADOPTADA (ya cargada sin clave: se le asigna) u OMITIDA
	 *                   (eliminada o retirada: no se toca)
	 * @param preguntaId pregunta existente (null si es nueva)
	 * @param campos     cambios campo a campo (vacío si es nueva o no cambia nada)
	 * @param motivo     por qué se omite
	 */
	public record CambioPreguntaPaquete(String clave, String accion, Long preguntaId, String enunciado,
			List<CambioCampoPaquete> campos, String motivo) {
	}

	/** Un campo de una pregunta antes y después de aplicar el paquete. */
	public record CambioCampoPaquete(String campo, String antes, String despues) {
	}

	/** Problema de un elemento del paquete (pregunta por su clave, examen o plantilla por su título). */
	public record IncidenciaPaquete(String elemento, String mensaje) {
	}

	/**
	 * Resultado de aplicar el paquete.
	 *
	 * @param creados      elementos creados (normas, oposiciones, temas, categorías, preguntas, exámenes y plantillas)
	 * @param actualizadas preguntas modificadas
	 * @param errores      elementos que no se pudieron aplicar
	 * @param error        motivo si la aplicación se interrumpió
	 */
	public record ResultadoPaquete(int creados, int actualizadas, List<IncidenciaPaquete> errores, String error) {
	}
}
