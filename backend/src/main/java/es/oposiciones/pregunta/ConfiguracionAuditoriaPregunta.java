package es.oposiciones.pregunta;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import es.oposiciones.auditoria.RegistroAuditable;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaResumen;

/**
 * Publica el historial de preguntas en la pantalla de auditoría (estado, metadatos y
 * versión vigente en cada revisión; el contenido completo está en sus versiones).
 */
@Configuration
public class ConfiguracionAuditoriaPregunta {

	/**
	 * Valores de una pregunta en una revisión.
	 *
	 * @param resumen        datos principales
	 * @param versionActualId versión vigente en esa revisión
	 */
	public record PreguntaHistorica(PreguntaResumen resumen, Long versionActualId) {
	}

	/**
	 * @param mapper conversor
	 * @return historial de preguntas
	 */
	@Bean
	RegistroAuditable<Pregunta> historialPregunta(PreguntaMapper mapper) {
		return new RegistroAuditable<>("pregunta", Pregunta.class, p -> new PreguntaHistorica(
				p.getVersionActual() == null ? null : mapper.aResumen(p),
				p.getVersionActual() == null ? null : p.getVersionActual().getId()));
	}
}
