package es.oposiciones.pregunta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Detección de duplicados (plan §7.5) al crear y al importar: idénticas por el hash del
 * contenido normalizado y parecidas por el índice de texto completo, confirmadas con el
 * porcentaje de palabras en común. Solo se comparan preguntas que el usuario puede ver
 * (activas y públicas) o propias.
 */
@Service
public class ServicioDuplicados {

	/** Palabras en común (sobre el total) para considerar parecido un enunciado. */
	public static final double PARECIDO_MINIMO = 0.7;
	private static final int MAXIMO = 5;
	private static final String ALCANCE = "p.eliminado = 0 AND (p.autor_id = :usuario OR (p.estado_id = 3 AND p.visibilidad_id = 3))"
			+ " AND (:excluir IS NULL OR p.id <> :excluir)";

	private final JdbcClient jdbc;

	/**
	 * @param jdbc consultas
	 */
	public ServicioDuplicados(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param enunciado enunciado
	 * @param opciones  textos de las opciones (vacío en desarrollo)
	 * @param excluirId la propia pregunta, al editarla
	 */
	public record PeticionSimilares(@NotBlank @Size(max = 4000) String enunciado, @Size(max = 6) List<@Size(max = 1000) String> opciones,
			Long excluirId) {
	}

	/**
	 * @param preguntaId pregunta existente
	 * @param enunciado  su enunciado
	 * @param identica   mismo contenido normalizado (enunciado y opciones)
	 * @param parecido   porcentaje de palabras del enunciado en común (100 en las idénticas)
	 */
	public record Similar(Long preguntaId, String enunciado, boolean identica, int parecido) {
	}

	/**
	 * @param enunciado enunciado
	 * @param opciones  opciones
	 * @param excluirId pregunta a no comparar (la que se edita)
	 * @param usuario   usuario que crea o edita
	 * @return idénticas primero y luego parecidas, como mucho cinco
	 */
	@Transactional(readOnly = true)
	public List<Similar> similares(String enunciado, List<String> opciones, Long excluirId, long usuario) {
		Map<Long, Similar> resultado = new LinkedHashMap<>();
		String hash = NormalizadorPregunta.hash(enunciado, opciones == null ? List.of() : opciones);
		jdbc.sql("SELECT p.id, v.enunciado FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id"
				+ " WHERE v.hash_normalizado = :hash AND " + ALCANCE + " ORDER BY p.id LIMIT " + MAXIMO)
				.param("hash", hash).param("usuario", usuario).param("excluir", excluirId)
				.query((rs, n) -> resultado.put(rs.getLong(1), new Similar(rs.getLong(1), rs.getString(2), true, 100)))
				.list();
		for (Similar s : parecidas(enunciado, usuario, excluirId)) {
			if (resultado.size() >= MAXIMO) {
				break;
			}
			resultado.putIfAbsent(s.preguntaId(), s);
		}
		return new ArrayList<>(resultado.values());
	}

	/**
	 * @param enunciado enunciado
	 * @param usuario   usuario
	 * @return la pregunta más parecida (o {@code null}); la usa la importación
	 */
	@Transactional(readOnly = true)
	public Long parecida(String enunciado, long usuario) {
		List<Similar> p = parecidas(enunciado, usuario, null);
		return p.isEmpty() ? null : p.getFirst().preguntaId();
	}

	private List<Similar> parecidas(String enunciado, long usuario, Long excluirId) {
		record Candidata(long id, String enunciado) {
		}
		List<Candidata> candidatas = jdbc.sql("""
				SELECT p.id, v.enunciado FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
				 WHERE MATCH (v.enunciado) AGAINST (:texto IN NATURAL LANGUAGE MODE) AND\s""" + ALCANCE + """
				 \sORDER BY MATCH (v.enunciado) AGAINST (:texto IN NATURAL LANGUAGE MODE) DESC LIMIT 10""")
				.param("texto", enunciado).param("usuario", usuario).param("excluir", excluirId)
				.query((rs, n) -> new Candidata(rs.getLong(1), rs.getString(2))).list();
		Set<String> palabras = palabras(enunciado);
		List<Similar> resultado = new ArrayList<>();
		for (Candidata c : candidatas) {
			Set<String> otras = palabras(c.enunciado());
			Set<String> comunes = new HashSet<>(palabras);
			comunes.retainAll(otras);
			Set<String> todas = new HashSet<>(palabras);
			todas.addAll(otras);
			double parecido = todas.isEmpty() ? 0 : (double) comunes.size() / todas.size();
			if (parecido >= PARECIDO_MINIMO) {
				resultado.add(new Similar(c.id(), c.enunciado(), false, (int) Math.round(parecido * 100)));
			}
		}
		resultado.sort((a, b) -> Integer.compare(b.parecido(), a.parecido()));
		return resultado;
	}

	private static Set<String> palabras(String texto) {
		return Arrays.stream(NormalizadorPregunta.normalizar(texto).split(" ")).filter(p -> p.length() >= 3)
				.collect(Collectors.toSet());
	}
}
