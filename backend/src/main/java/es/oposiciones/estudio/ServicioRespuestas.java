package es.oposiciones.estudio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Punto único por el que se guarda cualquier respuesta de un usuario registrado (práctica,
 * examen o repaso): la anota en {@code respuesta_usuario}, fuente de las estadísticas, y
 * actualiza su repetición espaciada.
 */
@Service
public class ServicioRespuestas {

	private final RespuestaUsuarioRepositorio respuestas;
	private final RepasoPreguntaRepositorio repasos;

	/**
	 * @param respuestas respuestas
	 * @param repasos    estado de repetición espaciada
	 */
	public ServicioRespuestas(RespuestaUsuarioRepositorio respuestas, RepasoPreguntaRepositorio repasos) {
		this.respuestas = respuestas;
		this.repasos = repasos;
	}

	/**
	 * @param respuesta  respuesta de un usuario registrado
	 * @param preguntaId pregunta de la versión contestada
	 * @return estado de repaso de la pregunta tras la respuesta
	 */
	@Transactional
	public RepasoPregunta registrar(RespuestaUsuario respuesta, long preguntaId) {
		respuestas.save(respuesta);
		RepasoPregunta r = repasos.bloquear(respuesta.getUsuarioId(), preguntaId)
				.orElseGet(() -> new RepasoPregunta(respuesta.getUsuarioId(), preguntaId));
		r.responder(respuesta.isAcierto(), respuesta.getFecha());
		return repasos.save(r);
	}
}
