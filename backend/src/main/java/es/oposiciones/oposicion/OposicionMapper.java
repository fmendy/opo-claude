package es.oposiciones.oposicion;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Conversión entre la entidad {@link Oposicion} y sus DTO (MapStruct).
 */
@Mapper
public interface OposicionMapper {

	/**
	 * @param oposicion entidad
	 * @return DTO
	 */
	@Mapping(target = "nivel", source = "nivel.codigo")
	@Mapping(target = "nivelNombre", source = "nivel.nombre")
	OposicionDto aDto(Oposicion oposicion);
}
