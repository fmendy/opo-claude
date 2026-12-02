package es.oposiciones.pregunta;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import es.oposiciones.empresa.AccesoEmpresas;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;

/**
 * Regla única de visibilidad de preguntas (plan §4.7): un usuario ve una pregunta si está
 * activa y es pública, o si es de una empresa (verificada) de cuyo equipo forma parte o en
 * cuyos grupos está ({@link AccesoEmpresas}). Los anónimos solo ven las públicas.
 *
 * <p>Genera el {@code WHERE} SQL sobre el alias {@code p} de la tabla {@code pregunta}
 * para que lo reutilicen el sorteo de preguntas aleatorias, los exámenes y las
 * estadísticas. Los filtros de alcance (categorías, temas, oposición) se combinan con AND.
 * Todos los valores van como parámetros con nombre: nunca se concatena entrada del cliente.</p>
 */
public final class VisibilidadPreguntas {

	private final List<String> condiciones = new ArrayList<>();
	private final Map<String, Object> parametros = new LinkedHashMap<>();

	private VisibilidadPreguntas(Long usuarioId) {
		condiciones.add("p.eliminado = 0");
		condiciones.add("p.version_actual_id IS NOT NULL");
		condiciones.add("p.estado_id = :estadoActiva");
		parametros.put("estadoActiva", EstadoPregunta.ACTIVA.id());
		parametros.put("visibilidadPublica", Visibilidad.PUBLICA.id());
		if (usuarioId == null) {
			condiciones.add("p.visibilidad_id = :visibilidadPublica");
		} else {
			condiciones.add("(p.visibilidad_id = :visibilidadPublica OR (p.visibilidad_id = :visibilidadEmpresa"
					+ " AND p.empresa_id IN (" + AccesoEmpresas.EMPRESAS_ACCESIBLES + ")))");
			parametros.put("visibilidadEmpresa", Visibilidad.EMPRESA.id());
			parametros.put("usuarioAcceso", usuarioId);
		}
	}

	/**
	 * @return preguntas que puede ver cualquier usuario, incluidos los anónimos
	 */
	public static VisibilidadPreguntas publicas() {
		return new VisibilidadPreguntas(null);
	}

	/**
	 * @param usuarioId usuario ({@code null} = anónimo, como {@link #publicas()})
	 * @return preguntas que puede ver ese usuario: las públicas y las de las empresas a las que
	 *         tiene acceso
	 */
	public static VisibilidadPreguntas para(Long usuarioId) {
		return new VisibilidadPreguntas(usuarioId);
	}

	/**
	 * Excluye las preguntas que solo tienen sentido dentro de su examen (dependen del
	 * enunciado de un supuesto o de una tabla) y las obsoletas, que solo se muestran, con un
	 * aviso, en el examen oficial al que pertenecen.
	 *
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas sueltas() {
		condiciones.add("p.solo_en_examen = 0");
		// Las obsoletas (normativa no vigente) solo salen dentro de su examen oficial
		condiciones.add("p.obsoleta = 0");
		return this;
	}

	/**
	 * @param incluirDesarrollo si se incluyen las preguntas de desarrollo
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas soloTest(boolean incluirDesarrollo) {
		if (!incluirDesarrollo) {
			condiciones.add("p.tipo_id = :tipoTest");
			parametros.put("tipoTest", TipoPregunta.TEST.id());
		}
		return this;
	}

	/**
	 * @param categoriaIds categorías (vacío = sin filtro)
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas enCategorias(Collection<Long> categoriaIds) {
		if (categoriaIds != null && !categoriaIds.isEmpty()) {
			condiciones.add("EXISTS (SELECT 1 FROM pregunta_categoria pc WHERE pc.pregunta_id = p.id"
					+ " AND pc.categoria_id IN (:categorias))");
			parametros.put("categorias", categoriaIds);
		}
		return this;
	}

	/**
	 * @param temaIds temas (vacío = sin filtro)
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas enTemas(Collection<Long> temaIds) {
		if (temaIds != null && !temaIds.isEmpty()) {
			condiciones.add("EXISTS (SELECT 1 FROM pregunta_tema pt WHERE pt.pregunta_id = p.id"
					+ " AND pt.tema_id IN (:temas))");
			parametros.put("temas", temaIds);
		}
		return this;
	}

	/**
	 * La oposición de una pregunta se deduce de sus temas.
	 *
	 * @param oposicionId oposición ({@code null} = sin filtro)
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas deOposicion(Long oposicionId) {
		if (oposicionId != null) {
			condiciones.add("EXISTS (SELECT 1 FROM pregunta_tema pto JOIN tema t ON t.id = pto.tema_id"
					+ " WHERE pto.pregunta_id = p.id AND t.eliminado = 0 AND t.oposicion_id = :oposicion)");
			parametros.put("oposicion", oposicionId);
		}
		return this;
	}

	/**
	 * @param preguntaIds preguntas que no deben salir (vacío = sin filtro)
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas excluyendo(Collection<Long> preguntaIds) {
		if (preguntaIds != null && !preguntaIds.isEmpty()) {
			condiciones.add("p.id NOT IN (:excluidas)");
			parametros.put("excluidas", preguntaIds);
		}
		return this;
	}

	/**
	 * @param preguntaIds solo estas preguntas ({@code null} = sin filtro; vacío = ninguna)
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas entre(Collection<Long> preguntaIds) {
		if (preguntaIds != null) {
			if (preguntaIds.isEmpty()) {
				condiciones.add("1 = 0");
			} else {
				condiciones.add("p.id IN (:entre)");
				parametros.put("entre", preguntaIds);
			}
		}
		return this;
	}

	/**
	 * Solo las que el usuario no ha respondido nunca (en ninguna de sus versiones). Lee
	 * {@code respuesta_usuario} por SQL, sin depender del módulo de estudio.
	 *
	 * @param usuarioId usuario ({@code null} = sin filtro)
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas noRespondidasPor(Long usuarioId) {
		if (usuarioId != null) {
			condiciones.add("NOT EXISTS (SELECT 1 FROM respuesta_usuario rn JOIN pregunta_version vn"
					+ " ON vn.id = rn.pregunta_version_id WHERE vn.pregunta_id = p.id AND rn.usuario_id = :usuarioNuevas)");
			parametros.put("usuarioNuevas", usuarioId);
		}
		return this;
	}

	/**
	 * Preguntas cuya versión actual cita una norma y, si se indica, un artículo dentro de un rango
	 * (el número es el primero que aparece en el artículo citado: «art. 34.2» es el 34).
	 *
	 * @param normaId norma ({@code null} = sin filtro)
	 * @param desde   primer artículo, incluido (opcional)
	 * @param hasta   último artículo, incluido (opcional)
	 * @return la propia especificación
	 */
	public VisibilidadPreguntas conFundamento(Long normaId, Integer desde, Integer hasta) {
		if (normaId != null) {
			StringBuilder c = new StringBuilder("EXISTS (SELECT 1 FROM pregunta_fundamento pf WHERE pf.pregunta_version_id"
					+ " = p.version_actual_id AND pf.norma_id = :norma");
			parametros.put("norma", normaId);
			if (desde != null) {
				c.append(" AND ").append(NUMERO_ARTICULO).append(" >= :articuloDesde");
				parametros.put("articuloDesde", desde);
			}
			if (hasta != null) {
				c.append(" AND ").append(NUMERO_ARTICULO).append(" <= :articuloHasta");
				parametros.put("articuloHasta", hasta);
			}
			condiciones.add(c.append(')').toString());
		}
		return this;
	}

	/** Número del artículo citado (el primero que aparece) en {@code pregunta_fundamento pf}. */
	public static final String NUMERO_ARTICULO = "CAST(REGEXP_SUBSTR(pf.articulo, '[0-9]+') AS UNSIGNED)";

	/**
	 * @return condición SQL sobre el alias {@code p}
	 */
	public String where() {
		return String.join(" AND ", condiciones);
	}

	/**
	 * @return parámetros con nombre de la condición
	 */
	public Map<String, Object> parametros() {
		return parametros;
	}
}
