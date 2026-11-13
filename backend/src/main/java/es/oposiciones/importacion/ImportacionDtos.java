package es.oposiciones.importacion;

import java.time.Instant;
import java.util.List;

/**
 * DTO de la importación de preguntas (plan §7.7).
 */
public final class ImportacionDtos {

	private ImportacionDtos() {
	}

	/**
	 * Error o aviso de una fila.
	 *
	 * @param fila                  fila del fichero (la cabecera es la 1)
	 * @param columna               columna afectada ({@code null} = toda la fila)
	 * @param mensaje               explicación
	 * @param bloqueante            si impide importar la fila (si no, es un aviso)
	 * @param preguntaRelacionadaId pregunta igual o parecida ya existente
	 */
	public record Incidencia(int fila, String columna, String mensaje, boolean bloqueante,
			Long preguntaRelacionadaId) {
	}

	/**
	 * @param id                lote
	 * @param nombreFichero     fichero subido
	 * @param formato           CSV, EXCEL, AIKEN o GIFT
	 * @param estado            VALIDADA, IMPORTANDO o IMPORTADA
	 * @param filasTotales      filas de datos
	 * @param filasCorrectas    filas que se importarán (o se importaron)
	 * @param filasErroneas     filas con errores o duplicadas
	 * @param filasImportadas   preguntas creadas
	 * @param fecha             subida
	 * @param fechaConfirmacion confirmación
	 */
	public record Lote(Long id, String nombreFichero, String formato, String estado, int filasTotales, int filasCorrectas,
			int filasErroneas, int filasImportadas, Instant fecha, Instant fechaConfirmacion) {
	}

	/**
	 * Vista previa (o resultado, tras confirmar).
	 *
	 * @param lote                datos del lote
	 * @param incidencias         errores y avisos, por fila (como mucho {@value ServicioImportacion#MAXIMO_INCIDENCIAS})
	 * @param incidenciasOmitidas incidencias que no caben en la respuesta (están en el CSV de errores)
	 */
	public record VistaPrevia(Lote lote, List<Incidencia> incidencias, int incidenciasOmitidas) {
	}
}
