package es.oposiciones.moderacion;

import es.oposiciones.catalogo.ValorFijo;
import jakarta.persistence.Converter;

/**
 * Catálogos de los reportes como enums con el id de su tabla {@code cat_*} (migración V1),
 * con sus conversores JPA.
 */
public final class CatalogosModeracion {

	private CatalogosModeracion() {
	}

	/** {@code cat_motivo_reporte}. */
	public enum MotivoReporte implements ValorFijo {
		/** El enunciado o las opciones se entienden mal. */
		MAL_FORMULADA(1),
		/** La opción marcada como correcta no lo es. */
		RESPUESTA_INCORRECTA(2),
		/** La norma ha cambiado. */
		OBSOLETA(3),
		/** Ya existe otra igual. */
		DUPLICADA(4),
		/** Ofensivo, spam o fuera de lugar. */
		CONTENIDO_INADECUADO(5),
		/** Copiada sin permiso. */
		DERECHOS_DE_AUTOR(6),
		/** Cualquier otro (conviene explicarlo en el comentario). */
		OTRO(7);

		private final long id;

		MotivoReporte(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** {@code cat_estado_reporte}. */
	public enum EstadoReporte implements ValorFijo {
		/** Recibido; la pregunta aún no ha llegado al umbral. */
		ABIERTO(1),
		/** La pregunta está en revisión por acumular reportes. */
		EN_REVISION(2),
		/** Un administrador lo ha resuelto. */
		RESUELTO(3);

		private final long id;

		EstadoReporte(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** {@code cat_resolucion_reporte}. */
	public enum ResolucionReporte implements ValorFijo {
		/** La pregunta era correcta: vuelve a estar activa. */
		DESCARTADO(1),
		/** Se ha creado una versión nueva que corrige el problema. */
		CORREGIDA(2),
		/** La pregunta se retira. */
		RETIRADA(3);

		private final long id;

		ResolucionReporte(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Conversor de {@link MotivoReporte}. */
	@Converter(autoApply = true)
	public static class ConversorMotivo extends ValorFijo.Conversor<MotivoReporte> {
		/** Constructor. */
		public ConversorMotivo() {
			super(MotivoReporte.class);
		}
	}

	/** Conversor de {@link EstadoReporte}. */
	@Converter(autoApply = true)
	public static class ConversorEstado extends ValorFijo.Conversor<EstadoReporte> {
		/** Constructor. */
		public ConversorEstado() {
			super(EstadoReporte.class);
		}
	}

	/** Conversor de {@link ResolucionReporte}. */
	@Converter(autoApply = true)
	public static class ConversorResolucion extends ValorFijo.Conversor<ResolucionReporte> {
		/** Constructor. */
		public ConversorResolucion() {
			super(ResolucionReporte.class);
		}
	}

	/** Estado de una solicitud de retirada por derechos de autor ({@code cat_estado_solicitud}, V21). */
	public enum EstadoSolicitud implements ValorFijo {
		/** Sin revisar. */
		PENDIENTE(1),
		/** Aceptada: la pregunta se ha retirado. */
		ACEPTADA(2),
		/** Rechazada con un motivo. */
		RECHAZADA(3);

		private final long id;

		EstadoSolicitud(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Conversor de {@link EstadoSolicitud}. */
	@Converter(autoApply = true)
	public static class ConversorEstadoSolicitud extends ValorFijo.Conversor<EstadoSolicitud> {
		/** Constructor. */
		public ConversorEstadoSolicitud() {
			super(EstadoSolicitud.class);
		}
	}
}
