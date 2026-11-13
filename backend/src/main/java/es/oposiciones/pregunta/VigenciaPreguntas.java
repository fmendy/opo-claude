package es.oposiciones.pregunta;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import es.oposiciones.contenido.EventosContenido.NormaModificada;

/**
 * Vigencia (plan §7.5): cuando una norma se marca como modificada o se deroga, las preguntas
 * cuya versión actual la citan como fundamento quedan pendientes de revisar. Se marcan por
 * la entidad, así que el cambio queda en su historial. La marca se quita al editar el
 * contenido o al confirmar que sigue vigente ({@link ServicioPregunta#confirmarVigencia}).
 */
@Component
public class VigenciaPreguntas {

	private final JdbcClient jdbc;
	private final PreguntaRepositorio preguntas;
	private final Clock reloj;

	/**
	 * @param jdbc      consultas
	 * @param preguntas repositorio de preguntas
	 * @param reloj     reloj UTC
	 */
	public VigenciaPreguntas(JdbcClient jdbc, PreguntaRepositorio preguntas, Clock reloj) {
		this.jdbc = jdbc;
		this.preguntas = preguntas;
		this.reloj = reloj;
	}

	/**
	 * @param evento norma modificada o derogada
	 */
	@EventListener
	public void alModificarNorma(NormaModificada evento) {
		List<Long> ids = jdbc.sql("""
				SELECT DISTINCT p.id FROM pregunta p
				  JOIN pregunta_fundamento f ON f.pregunta_version_id = p.version_actual_id
				 WHERE f.norma_id = ? AND p.eliminado = 0 AND p.revision_vigencia = 0""")
				.param(evento.normaId()).query(Long.class).list();
		Instant ahora = reloj.instant();
		for (Pregunta p : preguntas.findAllById(ids)) {
			p.setRevisionVigencia(true);
			p.setFechaAvisoVigencia(ahora);
		}
		preguntas.flush();
		evento.afectadas().addAndGet(ids.size());
	}
}
