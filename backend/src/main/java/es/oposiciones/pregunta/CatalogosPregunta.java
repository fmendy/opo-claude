package es.oposiciones.pregunta;

import es.oposiciones.catalogo.ValorFijo;
import jakarta.persistence.Converter;

/**
 * Catálogos de la pregunta como enums con el id de su tabla {@code cat_*} (migración V1),
 * con sus conversores JPA.
 */
public final class CatalogosPregunta {

	private CatalogosPregunta() {
	}

	/** {@code cat_tipo_pregunta}. */
	public enum TipoPregunta implements ValorFijo {
		/** Con opciones y exactamente una correcta. */
		TEST(1),
		/** Sin opciones; se muestra para practicar y no se corrige. */
		DESARROLLO(2);

		private final long id;

		TipoPregunta(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** {@code cat_estado_pregunta}. */
	public enum EstadoPregunta implements ValorFijo {
		/** Solo la ve su autor. */
		BORRADOR(1),
		/** Reservado para una futura cola de moderación previa. */
		PENDIENTE(2),
		/** Visible según su visibilidad. */
		ACTIVA(3),
		/** Oculta por acumular reportes; la resuelve un administrador. */
		EN_REVISION(4),
		/** Retirada por moderación o derechos de autor. */
		RETIRADA(5);

		private final long id;

		EstadoPregunta(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}

		/**
		 * @return si el estado lo fija la moderación y el autor no puede cambiarlo
		 */
		public boolean esDeModeracion() {
			return this == EN_REVISION || this == RETIRADA;
		}
	}

	/** {@code cat_visibilidad}. */
	public enum Visibilidad implements ValorFijo {
		/** Solo el autor. */
		PRIVADA(1),
		/** Miembros de grupos de la empresa (fase 4). */
		EMPRESA(2),
		/** Todo el mundo, incluidos anónimos. */
		PUBLICA(3);

		private final long id;

		Visibilidad(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** {@code cat_origen_pregunta}. */
	public enum OrigenPregunta implements ValorFijo {
		/** Examen oficial. */
		OFICIAL(1),
		/** Elaboración propia. */
		PROPIA(2),
		/** Material de academia. */
		ACADEMIA(3),
		/** Libro de texto. */
		LIBRO(4),
		/** Otra fuente. */
		OTRO(5);

		private final long id;

		OrigenPregunta(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** {@code cat_dificultad}; los rangos de acierto viven en la tabla y se usan en la fase 3. */
	public enum Dificultad implements ValorFijo {
		/** 85 % de acierto o más. */
		MUY_FACIL(1),
		/** 70–84 %. */
		FACIL(2),
		/** 45–69 %; valor inicial de toda pregunta. */
		MEDIA(3),
		/** 25–44 %. */
		DIFICIL(4),
		/** Menos del 25 %. */
		MUY_DIFICIL(5);

		private final long id;

		Dificultad(long id) {
			this.id = id;
		}

		@Override
		public long id() {
			return id;
		}
	}

	/** Conversor de {@link TipoPregunta}. */
	@Converter(autoApply = true)
	public static class ConversorTipo extends ValorFijo.Conversor<TipoPregunta> {
		/** Constructor. */
		public ConversorTipo() {
			super(TipoPregunta.class);
		}
	}

	/** Conversor de {@link EstadoPregunta}. */
	@Converter(autoApply = true)
	public static class ConversorEstado extends ValorFijo.Conversor<EstadoPregunta> {
		/** Constructor. */
		public ConversorEstado() {
			super(EstadoPregunta.class);
		}
	}

	/** Conversor de {@link Visibilidad}. */
	@Converter(autoApply = true)
	public static class ConversorVisibilidad extends ValorFijo.Conversor<Visibilidad> {
		/** Constructor. */
		public ConversorVisibilidad() {
			super(Visibilidad.class);
		}
	}

	/** Conversor de {@link OrigenPregunta}. */
	@Converter(autoApply = true)
	public static class ConversorOrigen extends ValorFijo.Conversor<OrigenPregunta> {
		/** Constructor. */
		public ConversorOrigen() {
			super(OrigenPregunta.class);
		}
	}

	/** Conversor de {@link Dificultad}. */
	@Converter(autoApply = true)
	public static class ConversorDificultad extends ValorFijo.Conversor<Dificultad> {
		/** Constructor. */
		public ConversorDificultad() {
			super(Dificultad.class);
		}
	}
}
