package es.oposiciones.examen;

import es.oposiciones.catalogo.ValorFijo;
import jakarta.persistence.Converter;

/**
 * Catálogos de los exámenes como enums con el id de su tabla {@code cat_*} (migración V1),
 * con sus conversores JPA.
 */
public final class CatalogosExamen {

	private CatalogosExamen() {
	}

	/** {@code cat_tipo_examen}. */
	public enum TipoExamen implements ValorFijo {
		/** Solo preguntas de test. */
		TEST(1),
		/** Solo supuestos o temas de desarrollo. */
		DESARROLLO(2),
		/** Test y desarrollo. */
		MIXTO(3);

		private final long id;

		TipoExamen(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** {@code cat_modo_examen}. */
	public enum ModoExamen implements ValorFijo {
		/** Sin límite de tiempo; se puede comprobar cada pregunta. */
		ESTUDIO(1),
		/** Con el tiempo oficial y sin ayudas: la nota al final. */
		SIMULACRO(2);

		private final long id;

		ModoExamen(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** {@code cat_estado_intento}. */
	public enum EstadoIntento implements ValorFijo {
		/** Empezado y sin corregir. */
		EN_CURSO(1),
		/** Corregido. */
		FINALIZADO(2),
		/** Dejado sin corregir. */
		ABANDONADO(3);

		private final long id;

		EstadoIntento(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Conversor de {@link TipoExamen}. */
	@Converter(autoApply = true)
	public static class ConversorTipoExamen extends ValorFijo.Conversor<TipoExamen> {
		/** Constructor. */
		public ConversorTipoExamen() {
			super(TipoExamen.class);
		}
	}

	/** Conversor de {@link ModoExamen}. */
	@Converter(autoApply = true)
	public static class ConversorModo extends ValorFijo.Conversor<ModoExamen> {
		/** Constructor. */
		public ConversorModo() {
			super(ModoExamen.class);
		}
	}

	/** Conversor de {@link EstadoIntento}. */
	@Converter(autoApply = true)
	public static class ConversorEstadoIntento extends ValorFijo.Conversor<EstadoIntento> {
		/** Constructor. */
		public ConversorEstadoIntento() {
			super(EstadoIntento.class);
		}
	}
}
