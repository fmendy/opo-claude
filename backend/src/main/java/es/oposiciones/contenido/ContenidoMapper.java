package es.oposiciones.contenido;

import java.util.Set;
import java.util.stream.Collectors;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import es.oposiciones.contenido.ContenidoDtos.CategoriaDto;
import es.oposiciones.contenido.ContenidoDtos.NormaDto;
import es.oposiciones.contenido.ContenidoDtos.TemaConvocatoriaDto;
import es.oposiciones.contenido.ContenidoDtos.TemaDto;

/**
 * Conversión de las entidades de contenido a DTO (MapStruct).
 */
@Mapper
public interface ContenidoMapper {

	/**
	 * @param t tema
	 * @return DTO
	 */
	@Mapping(target = "oposicionId", source = "oposicion.id")
	TemaDto aDto(Tema t);

	/**
	 * @param ct tema de convocatoria
	 * @return DTO
	 */
	@Mapping(target = "numero", source = "numeroOrden")
	@Mapping(target = "temaId", source = "tema.id")
	@Mapping(target = "titulo", source = "tema.titulo")
	TemaConvocatoriaDto aDto(ConvocatoriaTema ct);

	/**
	 * @param c categoría
	 * @return DTO
	 */
	@Mapping(target = "temaIds", source = "temas")
	CategoriaDto aDto(Categoria c);

	/**
	 * @param n norma
	 * @return DTO
	 */
	NormaDto aDto(Norma n);

	/**
	 * @param temas temas
	 * @return sus ids
	 */
	default Set<Long> ids(Set<Tema> temas) {
		return temas.stream().map(Tema::getId).collect(Collectors.toCollection(java.util.TreeSet::new));
	}
}
