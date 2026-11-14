package es.oposiciones.portal;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.contenido.ServicioTema;
import es.oposiciones.examen.ExamenDtos.ExamenOficialResumen;
import es.oposiciones.examen.ServicioExamenOficial;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaDto;
import es.oposiciones.oposicion.OposicionDto;
import es.oposiciones.oposicion.ServicioConvocatoria;
import es.oposiciones.oposicion.ServicioOposicion;
import es.oposiciones.pregunta.VisibilidadPreguntas;

/**
 * Catálogo público de oposiciones: listado con filtros y ficha con todo lo que la aplicación
 * sabe de cada una (convocatorias con sus datos y enlaces, temario, categorías, exámenes
 * oficiales y preguntas para practicar). Lo ven también los anónimos; las cifras de preguntas
 * siguen la regla de {@link VisibilidadPreguntas} del usuario que consulta.
 */
@Service
public class ServicioFichaOposicion {

	/**
	 * Oposición en el catálogo.
	 *
	 * @param id                 id
	 * @param titulo             título
	 * @param descripcion        descripción
	 * @param nivel              código del nivel (A1, A2, C1...)
	 * @param nivelNombre        nombre del nivel
	 * @param preguntas          preguntas sueltas visibles para practicar
	 * @param convocatorias      convocatorias registradas
	 * @param ultimaConvocatoria fecha de la convocatoria más reciente
	 * @param examenes           exámenes oficiales publicados
	 */
	public record OposicionCatalogo(long id, String titulo, String descripcion, String nivel, String nivelNombre,
			long preguntas, int convocatorias, LocalDate ultimaConvocatoria, int examenes) {
	}

	/**
	 * @param id          tema
	 * @param orden       orden en el temario base
	 * @param titulo      título
	 * @param descripcion descripción
	 * @param preguntas   preguntas visibles del tema
	 */
	public record TemaFicha(long id, int orden, String titulo, String descripcion, long preguntas) {
	}

	/**
	 * @param id        categoría
	 * @param nombre    nombre
	 * @param preguntas preguntas visibles de la oposición en esa categoría
	 */
	public record CategoriaFicha(long id, String nombre, long preguntas) {
	}

	/**
	 * Ficha completa de una oposición activa.
	 *
	 * @param oposicion     datos de la oposición
	 * @param preguntas     preguntas sueltas visibles para practicar
	 * @param convocatorias ediciones, de la más reciente a la más antigua, con datos y enlaces
	 * @param temas         temario base con sus preguntas
	 * @param categorias    categorías de sus preguntas, de más a menos preguntas
	 * @param examenes      exámenes oficiales publicados
	 */
	public record FichaOposicion(OposicionDto oposicion, long preguntas, List<ConvocatoriaDto> convocatorias,
			List<TemaFicha> temas, List<CategoriaFicha> categorias, List<ExamenOficialResumen> examenes) {
	}

	private final JdbcClient jdbc;
	private final ServicioOposicion oposiciones;
	private final ServicioConvocatoria convocatorias;
	private final ServicioTema temas;
	private final ServicioExamenOficial examenes;

	/**
	 * @param jdbc          consultas de recuento
	 * @param oposiciones   oposiciones
	 * @param convocatorias convocatorias
	 * @param temas         temario
	 * @param examenes      exámenes oficiales
	 */
	public ServicioFichaOposicion(JdbcClient jdbc, ServicioOposicion oposiciones, ServicioConvocatoria convocatorias,
			ServicioTema temas, ServicioExamenOficial examenes) {
		this.jdbc = jdbc;
		this.oposiciones = oposiciones;
		this.convocatorias = convocatorias;
		this.temas = temas;
		this.examenes = examenes;
	}

	/**
	 * @param texto       parte del título o la descripción (opcional)
	 * @param nivel       código del nivel (opcional)
	 * @param categoriaId solo las que tienen preguntas visibles de esa categoría (opcional)
	 * @return oposiciones activas ordenadas por título
	 */
	@Transactional(readOnly = true)
	public List<OposicionCatalogo> catalogo(String texto, String nivel, Long categoriaId) {
		Map<String, Object> parametros = new HashMap<>();
		StringBuilder donde = new StringBuilder(" WHERE o.eliminado = 0 AND o.activa = 1");
		if (texto != null && !texto.isBlank()) {
			donde.append(" AND (o.titulo LIKE :texto OR o.descripcion LIKE :texto)");
			parametros.put("texto", "%" + texto.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
		}
		if (nivel != null && !nivel.isBlank()) {
			donde.append(" AND n.codigo = :nivel");
			parametros.put("nivel", nivel.strip());
		}
		if (categoriaId != null) {
			VisibilidadPreguntas v = VisibilidadPreguntas.para(UsuarioActual.idOrNull()).sueltas()
					.enCategorias(Set.of(categoriaId));
			donde.append(" AND EXISTS (SELECT 1 FROM pregunta p JOIN pregunta_tema pt ON pt.pregunta_id = p.id")
					.append(" JOIN tema t ON t.id = pt.tema_id AND t.eliminado = 0 WHERE t.oposicion_id = o.id AND ")
					.append(v.where()).append(")");
			parametros.putAll(v.parametros());
		}
		Map<Long, Long> preguntas = preguntasPorOposicion();
		return jdbc.sql("SELECT o.id, o.titulo, o.descripcion, n.codigo, n.nombre,"
				+ " (SELECT COUNT(*) FROM convocatoria c WHERE c.oposicion_id = o.id AND c.eliminado = 0) AS convocatorias,"
				+ " (SELECT MAX(c.fecha_convocatoria) FROM convocatoria c WHERE c.oposicion_id = o.id AND c.eliminado = 0) AS ultima,"
				+ " (SELECT COUNT(*) FROM examen_oficial e JOIN convocatoria c ON c.id = e.convocatoria_id"
				+ " WHERE c.oposicion_id = o.id AND c.eliminado = 0 AND e.eliminado = 0 AND e.publicado = 1) AS examenes"
				+ " FROM oposicion o JOIN cat_nivel_oposicion n ON n.id = o.nivel_id" + donde + " ORDER BY o.titulo")
				.params(parametros)
				.query((rs, i) -> new OposicionCatalogo(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
						rs.getString(5), preguntas.getOrDefault(rs.getLong(1), 0L), rs.getInt(6),
						rs.getObject(7, LocalDate.class), rs.getInt(8)))
				.list();
	}

	/**
	 * @param id oposición activa
	 * @return su ficha
	 */
	@Transactional(readOnly = true)
	public FichaOposicion ficha(long id) {
		OposicionDto oposicion = oposiciones.obtener(id, true);
		List<ConvocatoriaDto> ediciones = convocatorias.listar(id, true).stream()
				.map(c -> convocatorias.obtener(c.id(), true))
				.sorted(Comparator.comparing(ConvocatoriaDto::fechaConvocatoria, Comparator.nullsLast(Comparator.reverseOrder())))
				.toList();
		VisibilidadPreguntas v = VisibilidadPreguntas.para(UsuarioActual.idOrNull()).sueltas().deOposicion(id);
		Map<Long, Long> porTema = new HashMap<>();
		jdbc.sql("SELECT pt.tema_id, COUNT(*) FROM pregunta p JOIN pregunta_tema pt ON pt.pregunta_id = p.id WHERE "
				+ v.where() + " GROUP BY pt.tema_id").params(v.parametros())
				.query((rs, i) -> Map.entry(rs.getLong(1), rs.getLong(2))).list()
				.forEach(e -> porTema.put(e.getKey(), e.getValue()));
		List<TemaFicha> temario = temas.temario(id, true).stream()
				.map(t -> new TemaFicha(t.id(), t.orden(), t.titulo(), t.descripcion(), porTema.getOrDefault(t.id(), 0L)))
				.toList();
		List<CategoriaFicha> categorias = jdbc.sql("SELECT c.id, c.nombre, COUNT(*) AS n FROM pregunta p"
				+ " JOIN pregunta_categoria pc ON pc.pregunta_id = p.id JOIN categoria c ON c.id = pc.categoria_id AND c.eliminado = 0"
				+ " WHERE " + v.where() + " GROUP BY c.id, c.nombre ORDER BY n DESC, c.nombre")
				.params(v.parametros())
				.query((rs, i) -> new CategoriaFicha(rs.getLong(1), rs.getString(2), rs.getLong(3))).list();
		long total = jdbc.sql("SELECT COUNT(*) FROM pregunta p WHERE " + v.where()).params(v.parametros())
				.query(Long.class).single();
		return new FichaOposicion(oposicion, total, ediciones, temario, categorias, examenes.publicados(id));
	}

	private Map<Long, Long> preguntasPorOposicion() {
		VisibilidadPreguntas v = VisibilidadPreguntas.para(UsuarioActual.idOrNull()).sueltas();
		Map<Long, Long> mapa = new HashMap<>();
		jdbc.sql("SELECT t.oposicion_id, COUNT(DISTINCT p.id) FROM pregunta p JOIN pregunta_tema pt ON pt.pregunta_id = p.id"
				+ " JOIN tema t ON t.id = pt.tema_id AND t.eliminado = 0 WHERE " + v.where() + " GROUP BY t.oposicion_id")
				.params(v.parametros())
				.query((rs, i) -> Map.entry(rs.getLong(1), rs.getLong(2))).list()
				.forEach(e -> mapa.put(e.getKey(), e.getValue()));
		return mapa;
	}
}
