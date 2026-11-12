package es.oposiciones.catalogo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import es.oposiciones.comun.error.ErrorNegocio;

/**
 * Repositorio base de las tablas {@code cat_*}: búsqueda por código estable.
 *
 * @param <T> entidad de catálogo
 */
@NoRepositoryBean
public interface RepositorioCatalogo<T extends CatalogoBase> extends JpaRepository<T, Long> {

	/**
	 * @param codigo código estable
	 * @return valor si existe
	 */
	Optional<T> findByCodigo(String codigo);

	/**
	 * Valor activo por código o error 422 con un mensaje claro.
	 *
	 * @param codigo   código recibido del cliente
	 * @param catalogo nombre legible del catálogo, para el mensaje
	 * @return valor del catálogo
	 */
	default T exigir(String codigo, String catalogo) {
		return findByCodigo(codigo).filter(CatalogoBase::isActivo)
				.orElseThrow(() -> ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido",
						"'" + codigo + "' no es un valor válido de " + catalogo + "."));
	}
}
