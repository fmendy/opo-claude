package es.oposiciones.estudio;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * Repositorio de {@link RespuestaUsuario}.
 */
public interface RespuestaUsuarioRepositorio extends JpaRepository<RespuestaUsuario, Long> {

	/**
	 * Preguntas respondidas más recientemente por el usuario, para no repetirlas.
	 *
	 * @param usuarioId usuario
	 * @param limite    cuántas respuestas recientes mirar
	 * @return ids de pregunta (puede haber repetidos)
	 */
	@Query(value = """
			SELECT v.pregunta_id FROM respuesta_usuario r
			  JOIN pregunta_version v ON v.id = r.pregunta_version_id
			 WHERE r.usuario_id = :usuarioId
			 ORDER BY r.fecha DESC
			 LIMIT :limite""", nativeQuery = true)
	List<Long> preguntasRecientes(Long usuarioId, int limite);
}
