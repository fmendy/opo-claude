package es.oposiciones.catalogo;

import jakarta.persistence.AttributeConverter;

/**
 * Valor de catálogo representado en Java como enum con el id sembrado en su tabla
 * {@code cat_*}. Se usa para catálogos de estados y tipos que el código interpreta y que
 * no se editan desde la aplicación; la tabla y su FK siguen existiendo en la base de datos.
 */
public interface ValorFijo {

	/**
	 * @return id en la tabla de catálogo
	 */
	long id();

	/**
	 * @param tipo  enum de catálogo
	 * @param id    id en la tabla
	 * @param <E>   tipo del enum
	 * @return valor con ese id
	 */
	static <E extends Enum<E> & ValorFijo> E deId(Class<E> tipo, long id) {
		for (E e : tipo.getEnumConstants()) {
			if (e.id() == id) {
				return e;
			}
		}
		throw new IllegalArgumentException(tipo.getSimpleName() + " desconocido: " + id);
	}

	/**
	 * Conversor JPA entre el enum y su id. Cada catálogo declara una subclase con
	 * {@code @Converter(autoApply = true)}.
	 *
	 * @param <E> tipo del enum
	 */
	abstract class Conversor<E extends Enum<E> & ValorFijo> implements AttributeConverter<E, Long> {

		private final Class<E> tipo;

		/**
		 * @param tipo enum de catálogo
		 */
		protected Conversor(Class<E> tipo) {
			this.tipo = tipo;
		}

		@Override
		public Long convertToDatabaseColumn(E valor) {
			return valor == null ? null : valor.id();
		}

		@Override
		public E convertToEntityAttribute(Long id) {
			return id == null ? null : deId(tipo, id);
		}
	}
}
