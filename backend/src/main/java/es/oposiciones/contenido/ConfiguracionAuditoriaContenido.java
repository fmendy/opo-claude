package es.oposiciones.contenido;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import es.oposiciones.auditoria.RegistroAuditable;
import es.oposiciones.oposicion.Convocatoria;
import es.oposiciones.oposicion.ConvocatoriaMapper;

/**
 * Publica el historial de temas, convocatorias, categorías y normas en la pantalla de auditoría.
 */
@Configuration
public class ConfiguracionAuditoriaContenido {

	/**
	 * @param mapper conversor
	 * @return historial de temas
	 */
	@Bean
	RegistroAuditable<Tema> historialTema(ContenidoMapper mapper) {
		return new RegistroAuditable<>("tema", Tema.class, mapper::aDto);
	}

	/**
	 * @param mapper conversor
	 * @return historial de categorías
	 */
	@Bean
	RegistroAuditable<Categoria> historialCategoria(ContenidoMapper mapper) {
		return new RegistroAuditable<>("categoria", Categoria.class, mapper::aDto);
	}

	/**
	 * @param mapper conversor
	 * @return historial de normas
	 */
	@Bean
	RegistroAuditable<Norma> historialNorma(ContenidoMapper mapper) {
		return new RegistroAuditable<>("norma", Norma.class, mapper::aDto);
	}

	/**
	 * @param mapper conversor
	 * @return historial de convocatorias (con sus enlaces y datos en cada revisión)
	 */
	@Bean
	RegistroAuditable<Convocatoria> historialConvocatoria(ConvocatoriaMapper mapper) {
		return new RegistroAuditable<>("convocatoria", Convocatoria.class, mapper::aDto);
	}
}
