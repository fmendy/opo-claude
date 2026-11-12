package es.oposiciones.comun.web;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/**
 * Página de resultados con formato estable para la API.
 *
 * <p>Se usa en lugar de serializar {@link Page} directamente para que el contrato no
 * dependa de detalles internos de Spring Data. Los parámetros de entrada son
 * {@code ?pagina=&tamano=&orden=}.</p>
 *
 * @param contenido      elementos de la página
 * @param pagina         número de página (empieza en 0)
 * @param tamano         tamaño de página solicitado
 * @param totalElementos número total de elementos
 * @param totalPaginas   número total de páginas
 * @param <T>            tipo de los elementos
 */
public record Pagina<T>(List<T> contenido, int pagina, int tamano, long totalElementos, int totalPaginas) {

	/**
	 * Construye una página de DTO a partir de una página de entidades.
	 *
	 * @param page   página de Spring Data
	 * @param mapper conversión de cada elemento
	 * @param <E>    tipo de origen
	 * @param <T>    tipo de destino
	 * @return página para la API
	 */
	public static <E, T> Pagina<T> de(Page<E> page, Function<E, T> mapper) {
		return new Pagina<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
				page.getTotalElements(), page.getTotalPages());
	}
}
