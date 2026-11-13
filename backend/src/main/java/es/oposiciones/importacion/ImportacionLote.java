package es.oposiciones.importacion;

import java.time.Instant;

import org.hibernate.envers.Audited;

import es.oposiciones.catalogo.ValorFijo;
import es.oposiciones.comun.entidad.EntidadAuditable;
import jakarta.persistence.Column;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Lote de importación: un fichero subido, su validación y, al confirmar, cuántas preguntas
 * se crearon. El fichero y los errores por fila van en tablas aparte sin historial.
 */
@Getter
@Entity
@Audited
@Table(name = "importacion_lote")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ImportacionLote extends EntidadAuditable {

	/** {@code cat_formato_importacion}. */
	public enum FormatoImportacion implements ValorFijo {
		/** Texto separado por ; o , (fase 1). */
		CSV(1),
		/** Fase 3. */
		EXCEL(2),
		/** Fase 3. */
		AIKEN(3),
		/** Fase 3. */
		GIFT(4);

		private final long id;

		FormatoImportacion(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** {@code cat_estado_importacion}. */
	public enum EstadoImportacion implements ValorFijo {
		/** Validado; se puede revisar la vista previa y confirmar. */
		VALIDADA(1),
		/** Confirmado; creando preguntas. */
		IMPORTANDO(2),
		/** Terminado. */
		IMPORTADA(3);

		private final long id;

		EstadoImportacion(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Conversor de {@link FormatoImportacion}. */
	@Converter(autoApply = true)
	public static class ConversorFormato extends ValorFijo.Conversor<FormatoImportacion> {
		/** Constructor. */
		public ConversorFormato() {
			super(FormatoImportacion.class);
		}
	}

	/** Conversor de {@link EstadoImportacion}. */
	@Converter(autoApply = true)
	public static class ConversorEstado extends ValorFijo.Conversor<EstadoImportacion> {
		/** Constructor. */
		public ConversorEstado() {
			super(EstadoImportacion.class);
		}
	}

	@Column(name = "formato_id", nullable = false, updatable = false)
	private FormatoImportacion formato;

	@Column(name = "usuario_id", nullable = false, updatable = false)
	private Long usuarioId;

	@Column(name = "nombre_fichero", nullable = false, updatable = false)
	private String nombreFichero;

	@Column(name = "separador", nullable = false, updatable = false, columnDefinition = "char(1)")
	private String separador;

	@Column(name = "estado_id", nullable = false)
	private EstadoImportacion estado;

	@Column(name = "filas_totales", nullable = false)
	private int filasTotales;

	@Column(name = "filas_correctas", nullable = false)
	private int filasCorrectas;

	@Column(name = "filas_erroneas", nullable = false)
	private int filasErroneas;

	@Column(name = "filas_importadas", nullable = false)
	private int filasImportadas;

	@Column(name = "fecha_confirmacion")
	private Instant fechaConfirmacion;

	/**
	 * @param formato       formato del fichero subido
	 * @param usuarioId     quien importa
	 * @param nombreFichero nombre del fichero
	 * @param separador     separador detectado (del CSV canónico si se tradujo de otro formato)
	 */
	ImportacionLote(FormatoImportacion formato, Long usuarioId, String nombreFichero, char separador) {
		this.formato = formato;
		this.usuarioId = usuarioId;
		this.nombreFichero = nombreFichero;
		this.separador = String.valueOf(separador);
		this.estado = EstadoImportacion.VALIDADA;
	}

	/**
	 * @param totales   filas de datos
	 * @param correctas filas importables
	 */
	void fijarRecuento(int totales, int correctas) {
		this.filasTotales = totales;
		this.filasCorrectas = correctas;
		this.filasErroneas = totales - correctas;
	}

	/** Empieza a crear las preguntas. */
	void empezar() {
		this.estado = EstadoImportacion.IMPORTANDO;
	}

	/**
	 * @param importadas preguntas creadas
	 * @param fecha      instante
	 */
	void terminar(int importadas, Instant fecha) {
		this.estado = EstadoImportacion.IMPORTADA;
		this.filasImportadas = importadas;
		this.fechaConfirmacion = fecha;
	}
}
