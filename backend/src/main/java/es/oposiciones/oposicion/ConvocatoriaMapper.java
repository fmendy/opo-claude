package es.oposiciones.oposicion;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaDto;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaResumen;
import es.oposiciones.oposicion.ConvocatoriaDtos.DatoDto;
import es.oposiciones.oposicion.ConvocatoriaDtos.EnlaceDto;
import es.oposiciones.oposicion.ConvocatoriaDtos.PuntoPrograma;

/**
 * Conversión de {@link Convocatoria} a sus DTO (MapStruct).
 */
@Mapper
public interface ConvocatoriaMapper {

	/**
	 * @param c convocatoria
	 * @return resumen
	 */
	@Mapping(target = "oposicionId", source = "oposicion.id")
	ConvocatoriaResumen aResumen(Convocatoria c);

	/**
	 * @param c convocatoria
	 * @return detalle completo
	 */
	@Mapping(target = "oposicionId", source = "oposicion.id")
	@Mapping(target = "oposicionTitulo", source = "oposicion.titulo")
	ConvocatoriaDto aDto(Convocatoria c);

	/**
	 * @param e enlace
	 * @return DTO
	 */
	@Mapping(target = "tipo", source = "tipo.codigo")
	@Mapping(target = "tipoNombre", source = "tipo.nombre")
	EnlaceDto aDto(ConvocatoriaEnlace e);

	/**
	 * @param d dato
	 * @return DTO
	 */
	@Mapping(target = "tipo", source = "tipo.codigo")
	@Mapping(target = "tipoNombre", source = "tipo.nombre")
	DatoDto aDto(ConvocatoriaDato d);

	/**
	 * @param p tema del programa oficial
	 * @return DTO
	 */
	default PuntoPrograma aDto(ConvocatoriaPrograma p) {
		return new PuntoPrograma(p.getBloque(), p.getNumero(), p.getTitulo(), p.getTemaIds().stream().sorted().toList());
	}
}
