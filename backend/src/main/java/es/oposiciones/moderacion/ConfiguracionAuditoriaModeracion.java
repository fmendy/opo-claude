package es.oposiciones.moderacion;

import java.time.Instant;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import es.oposiciones.auditoria.RegistroAuditable;

/**
 * Publica el historial de reportes en la pantalla de auditoría.
 */
@Configuration
public class ConfiguracionAuditoriaModeracion {

	/**
	 * Valores de un reporte en una revisión.
	 *
	 * @param preguntaId        pregunta
	 * @param preguntaVersionId versión reportada
	 * @param usuarioId         quien reporta
	 * @param motivo            motivo
	 * @param comentario        comentario
	 * @param estado            estado
	 * @param resolucion        resolución
	 * @param notaResolucion    nota
	 * @param resueltoPor       administrador
	 * @param fechaResolucion   fecha de resolución
	 */
	public record ReporteHistorico(Long preguntaId, Long preguntaVersionId, Long usuarioId, String motivo,
			String comentario, String estado, String resolucion, String notaResolucion, Long resueltoPor,
			Instant fechaResolucion) {
	}

	/**
	 * @return historial de reportes
	 */
	@Bean
	RegistroAuditable<ReportePregunta> historialReporte() {
		return new RegistroAuditable<>("reporte", ReportePregunta.class, r -> new ReporteHistorico(r.getPreguntaId(),
				r.getPreguntaVersionId(), r.getUsuarioId(), r.getMotivo().name(), r.getComentario(),
				r.getEstado().name(), r.getResolucion() == null ? null : r.getResolucion().name(),
				r.getNotaResolucion(), r.getResueltoPor(), r.getFechaResolucion()));
	}

	/**
	 * @return historial de solicitudes de retirada (la decisión debe poder justificarse)
	 */
	@Bean
	RegistroAuditable<SolicitudRetirada> historialSolicitudRetirada() {
		return new RegistroAuditable<>("solicitud-retirada", SolicitudRetirada.class, s -> java.util.Map.of(
				"preguntaId", s.getPreguntaId(),
				"estado", s.getEstado().name(),
				"notaResolucion", s.getNotaResolucion() == null ? "" : s.getNotaResolucion()));
	}
}
