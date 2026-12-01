package es.oposiciones.estudio;

import org.springframework.jdbc.core.simple.JdbcClient;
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
	private final JdbcClient jdbc;

	/**
	 * @param respuestas respuestas
	 * @param repasos    estado de repetición espaciada
	 * @param jdbc       alta de la fila de repaso sin bloquear huecos del índice
	 */
	public ServicioRespuestas(RespuestaUsuarioRepositorio respuestas, RepasoPreguntaRepositorio repasos, JdbcClient jdbc) {
		this.respuestas = respuestas;
		this.repasos = repasos;
		this.jdbc = jdbc;
	}

	/**
	 * @param respuesta  respuesta de un usuario registrado
	 * @param preguntaId pregunta de la versión contestada
	 * @return estado de repaso de la pregunta tras la respuesta
	 */
	@Transactional
	public RepasoPregunta registrar(RespuestaUsuario respuesta, long preguntaId) {
		respuestas.save(respuesta);
		// Primero se asegura la fila y después se bloquea: un SELECT ... FOR UPDATE sobre una fila
		// que no existe bloquea el hueco del índice y dos altas a la vez acababan en interbloqueo
		// (prueba de carga con 200 usuarios). INSERT IGNORE no bloquea huecos.
		Leitner.Estado nueva = Leitner.nueva();
		jdbc.sql("""
				INSERT IGNORE INTO repaso_pregunta (usuario_id, pregunta_id, caja, facilidad, intervalo_dias, proxima_revision,
				                                    ultimo_acierto, fecha_ultima_respuesta)
				VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP(6), 0, UTC_TIMESTAMP(6))""")
				.params(respuesta.getUsuarioId(), preguntaId, nueva.caja(), nueva.facilidad(), nueva.intervaloDias()).update();
		RepasoPregunta r = repasos.bloquear(respuesta.getUsuarioId(), preguntaId).orElseThrow();
		r.responder(respuesta.isAcierto(), Boolean.TRUE.equals(respuesta.getDudosa()), respuesta.getFecha());
		return repasos.save(r);
	}
}
