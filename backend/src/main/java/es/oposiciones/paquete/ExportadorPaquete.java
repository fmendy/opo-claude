package es.oposiciones.paquete;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import es.oposiciones.contenido.ServicioImagenes;
import es.oposiciones.oposicion.ConvocatoriaDtos.DatoPeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.EnlacePeticion;
import es.oposiciones.paquete.FormatoPaquete.Categoria;
import es.oposiciones.paquete.FormatoPaquete.Convocatoria;
import es.oposiciones.paquete.FormatoPaquete.Examen;
import es.oposiciones.paquete.FormatoPaquete.Norma;
import es.oposiciones.paquete.FormatoPaquete.Oposicion;
import es.oposiciones.paquete.FormatoPaquete.Paquete;
import es.oposiciones.paquete.FormatoPaquete.Plantilla;
import es.oposiciones.paquete.FormatoPaquete.Pregunta;
import es.oposiciones.paquete.FormatoPaquete.PreguntaNumerada;
import es.oposiciones.paquete.FormatoPaquete.Regla;
import es.oposiciones.paquete.FormatoPaquete.Seccion;
import es.oposiciones.paquete.FormatoPaquete.Tema;
import es.oposiciones.pregunta.NormalizadorPregunta;
import tools.jackson.databind.json.JsonMapper;

/**
 * Exporta el contenido institucional como paquete, en el mismo formato que se importa, de modo que
 * exportar e importar en la misma instalación no cambia nada. Incluye:
 * <ul>
 * <li>las preguntas globales, públicas y activas que gestionan los paquetes: las que tienen clave
 * y las creadas por el sistema o por administradores (a estas se les asigna una clave
 * {@code PREG-<id>}, que queda registrada para que al reimportarlas se reconozcan);</li>
 * <li>los exámenes oficiales de las convocatorias de cada oposición exportada, con sus preguntas en
 * orden;</li>
 * <li>las oposiciones (con su temario y sus convocatorias, cada una con su temario), normas y
 * categorías a las que remiten,
 * y las plantillas públicas del sistema cuyas reglas se pueden expresar con lo exportado.</li>
 * </ul>
 * Con una oposición, solo sus preguntas y exámenes; pero se incluyen todas las oposiciones a las
 * que remiten esas preguntas, para que al reimportarlas no pierdan sus otros temas.
 */
@Component
class ExportadorPaquete {

	private static final long PUBLICA = 3;
	private static final long ACTIVA = 3;
	private static final long ADMINISTRADOR = 3;

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final ServicioImagenes imagenes;

	ExportadorPaquete(JdbcClient jdbc, JsonMapper json, ServicioImagenes imagenes) {
		this.jdbc = jdbc;
		this.json = json;
		this.imagenes = imagenes;
	}

	/**
	 * @param nombre    nombre del fichero
	 * @param contenido JSON del paquete
	 * @param preguntas preguntas exportadas (banco y exámenes)
	 * @param avisos    lo que el formato no puede expresar
	 */
	record Exportacion(String nombre, byte[] contenido, int preguntas, List<String> avisos) {
	}

	private record FilaTema(long id, long oposicionId, int orden, String titulo, String descripcion) {
	}

	/**
	 * @param oposicionId solo esta oposición (null: todo)
	 * @return el paquete
	 */
	Exportacion exportar(Long oposicionId) {
		List<String> avisos = new ArrayList<>();

		// Preguntas del banco y exámenes de las oposiciones elegidas
		List<Long> elegidas = oposicionId == null
				? jdbc.sql("SELECT id FROM oposicion WHERE eliminado = 0 ORDER BY id").query(Long.class).list()
				: jdbc.sql("SELECT id FROM oposicion WHERE id = ? AND eliminado = 0").param(oposicionId).query(Long.class).list();
		Map<Long, List<Long>> convocatoriasDe = new LinkedHashMap<>();
		for (long o : elegidas) {
			convocatoriasDe.put(o, jdbc.sql("""
					SELECT id FROM convocatoria WHERE oposicion_id = ? AND eliminado = 0
					 ORDER BY fecha_convocatoria, id""").param(o).query(Long.class).list());
		}
		List<Long> idsConvocatorias = convocatoriasDe.values().stream().flatMap(List::stream).toList();
		List<Map<String, Object>> examenes = idsConvocatorias.isEmpty() ? List.of() : jdbc.sql("""
				SELECT e.*, c.oposicion_id, c.titulo AS convocatoria_titulo, t.codigo AS tipo FROM examen_oficial e
				  JOIN convocatoria c ON c.id = e.convocatoria_id JOIN cat_tipo_examen t ON t.id = e.tipo_examen_id
				 WHERE e.convocatoria_id IN (:convocatorias) AND e.eliminado = 0 ORDER BY e.id""")
				.param("convocatorias", idsConvocatorias).query().listOfRows();
		Set<Long> enExamenes = new LinkedHashSet<>();
		Map<Long, List<Map<String, Object>>> preguntasDeExamen = new HashMap<>();
		for (Map<String, Object> e : examenes) {
			long id = largo(e.get("id"));
			List<Map<String, Object>> filas = jdbc.sql("""
					SELECT ep.pregunta_id, ep.numero_original, s.numero AS seccion FROM examen_oficial_pregunta ep
					  JOIN examen_oficial_supuesto s ON s.id = ep.supuesto_id
					 WHERE ep.examen_oficial_id = ? ORDER BY ep.numero_orden""").param(id).query().listOfRows();
			preguntasDeExamen.put(id, filas);
			filas.forEach(f -> enExamenes.add(largo(f.get("pregunta_id"))));
		}
		String filtro = oposicionId == null ? "" : """
				 AND EXISTS (SELECT 1 FROM pregunta_tema pt JOIN tema t ON t.id = pt.tema_id
				             WHERE pt.pregunta_id = p.id AND t.oposicion_id = :oposicion)""";
		var consulta = jdbc.sql("""
				SELECT p.id FROM pregunta p
				 WHERE p.empresa_id IS NULL AND p.visibilidad_id = :publica AND p.estado_id = :activa AND p.eliminado = 0
				   AND (p.autor_id = 1
				        OR EXISTS (SELECT 1 FROM clave_contenido k WHERE k.tipo = 'PREGUNTA' AND k.entidad_id = p.id)
				        OR EXISTS (SELECT 1 FROM usuario_rol r WHERE r.usuario_id = p.autor_id AND r.rol_id = :admin))"""
				+ filtro + " ORDER BY p.id").param("publica", PUBLICA).param("activa", ACTIVA).param("admin", ADMINISTRADOR);
		if (oposicionId != null) {
			consulta = consulta.param("oposicion", oposicionId);
		}
		List<Long> banco = consulta.query(Long.class).list().stream().filter(id -> !enExamenes.contains(id)).toList();

		Set<Long> todas = new LinkedHashSet<>(banco);
		todas.addAll(enExamenes);
		Map<Long, Map<String, Object>> datos = datosPreguntas(new ArrayList<>(todas));

		// Oposiciones: las elegidas y las que aparecen en los temas de las preguntas
		Set<Long> oposiciones = new LinkedHashSet<>(elegidas);
		datos.values().forEach(d -> temasDe(d).forEach(t -> oposiciones.add(t.oposicionId())));
		Map<Long, String> claveOposicion = new LinkedHashMap<>();
		Map<Long, FilaTema> temaPorId = new HashMap<>();
		List<Oposicion> oposicionesPaquete = new ArrayList<>();
		for (long o : oposiciones) {
			Oposicion op = oposicion(o, convocatoriasDe.getOrDefault(o, List.of()), claveOposicion, temaPorId, avisos);
			if (op != null) {
				oposicionesPaquete.add(op);
			}
		}

		// Primero las de los exámenes: dos preguntas con el mismo contenido serían la misma al cargar el
		// paquete, así que una repetida en un examen reutiliza la entrada y una repetida en el banco se omite
		Map<Long, String> claveNorma = new LinkedHashMap<>();
		Set<Long> categorias = new LinkedHashSet<>();
		Map<Long, Pregunta> preguntas = new LinkedHashMap<>();
		Map<String, Pregunta> porContenido = new HashMap<>();
		for (long id : enExamenes) {
			Pregunta p = pregunta(id, datos.get(id), claveOposicion, temaPorId, claveNorma, categorias, avisos);
			Pregunta igual = porContenido.putIfAbsent(NormalizadorPregunta.hash(p.enunciado(), p.opciones()), p);
			if (igual != null) {
				avisos.add("La pregunta " + p.clave() + " de un examen repite el contenido de " + igual.clave()
						+ ": se exporta como esa.");
			}
			preguntas.put(id, igual == null ? p : igual);
		}
		List<Long> bancoUnico = new ArrayList<>();
		for (long id : banco) {
			Pregunta p = pregunta(id, datos.get(id), claveOposicion, temaPorId, claveNorma, categorias, avisos);
			Pregunta igual = porContenido.putIfAbsent(NormalizadorPregunta.hash(p.enunciado(), p.opciones()), p);
			if (igual != null) {
				avisos.add("La pregunta " + p.clave() + " repite el contenido de " + igual.clave() + " y no se exporta.");
			} else {
				preguntas.put(id, p);
				bancoUnico.add(id);
			}
		}

		List<Examen> examenesPaquete = new ArrayList<>();
		for (Map<String, Object> e : examenes) {
			examenesPaquete.add(examen(e, preguntasDeExamen.get(largo(e.get("id"))), preguntas, claveOposicion));
		}

		List<Plantilla> plantillas = plantillas(claveOposicion, temaPorId, categorias, avisos);

		List<Norma> normas = new ArrayList<>();
		claveNorma.forEach((id, clave) -> jdbc.sql("SELECT titulo, identificador_boe, url FROM norma WHERE id = ?")
				.param(id).query((rs, n) -> new Norma(clave, rs.getString(1), rs.getString(2), rs.getString(3)))
				.optional().ifPresent(normas::add));
		List<Categoria> categoriasPaquete = new ArrayList<>();
		for (long c : categorias) {
			List<List<Object>> temas = new ArrayList<>();
			jdbc.sql("SELECT tema_id FROM categoria_tema WHERE categoria_id = ? ORDER BY tema_id").param(c)
					.query(Long.class).list().forEach(t -> {
						FilaTema ft = temaPorId.get(t);
						if (ft != null) {
							temas.add(List.of(claveOposicion.get(ft.oposicionId()), ft.orden() - 1));
						}
					});
			jdbc.sql("SELECT nombre, descripcion FROM categoria WHERE id = ?").param(c)
					.query((rs, n) -> new Categoria(rs.getString(1), rs.getString(2), temas)).optional()
					.ifPresent(categoriasPaquete::add);
		}

		// Imágenes que citan los enunciados de las secciones exportadas
		List<FormatoPaquete.Imagen> imagenesPaquete = imagenes.leer(ServicioImagenes.referencias(examenesPaquete.stream()
				.flatMap(e -> e.secciones().stream()).map(FormatoPaquete.Seccion::enunciado).toList())).stream()
				.map(i -> new FormatoPaquete.Imagen(i.clave(), i.tipo(), i.textoAlternativo(),
						java.util.Base64.getEncoder().encodeToString(i.datos())))
				.toList();
		Paquete paquete = new Paquete(normas, categoriasPaquete, oposicionesPaquete,
				bancoUnico.stream().map(preguntas::get).toList(), examenesPaquete, plantillas, imagenesPaquete);
		FormatoPaquete.comprobar(paquete);
		String sufijo = oposicionId == null ? "completo" : claveOposicion.getOrDefault(oposicionId, "oposicion-" + oposicionId);
		return new Exportacion("paquete-contenido-" + sufijo + "-" + LocalDate.now() + ".json",
				json.writerWithDefaultPrettyPrinter().writeValueAsBytes(paquete), preguntas.size(), avisos);
	}

	private Oposicion oposicion(long id, List<Long> convocatorias, Map<Long, String> claves,
			Map<Long, FilaTema> temaPorId, List<String> avisos) {
		Optional<Map<String, Object>> fila = jdbc.sql("""
				SELECT o.titulo, o.descripcion, n.codigo AS nivel FROM oposicion o
				  JOIN cat_nivel_oposicion n ON n.id = o.nivel_id WHERE o.id = ? AND o.eliminado = 0""")
				.param(id).query().listOfRows().stream().findFirst();
		if (fila.isEmpty()) {
			return null;
		}
		String clave = clave(CargadorPaquete.OPOSICION, id, "OPO-" + id);
		claves.put(id, clave);
		List<FilaTema> temas = jdbc.sql("""
				SELECT id, oposicion_id, orden, titulo, descripcion FROM tema
				 WHERE oposicion_id = ? AND eliminado = 0 ORDER BY orden, id""").param(id)
				.query((rs, n) -> new FilaTema(rs.getLong(1), rs.getLong(2), rs.getInt(3), rs.getString(4), rs.getString(5)))
				.list();
		List<Tema> temario = new ArrayList<>();
		for (int i = 0; i < temas.size(); i++) {
			FilaTema t = temas.get(i);
			if (t.orden() != i + 1) {
				avisos.add("Los temas de «" + fila.get().get("titulo") + "» no están numerados de 1 en 1: el paquete los"
						+ " numera por su posición.");
			}
			FilaTema normalizado = new FilaTema(t.id(), t.oposicionId(), i + 1, t.titulo(), t.descripcion());
			temaPorId.put(t.id(), normalizado);
			temario.add(new Tema(null, i + 1, t.titulo(), t.descripcion()));
		}
		List<Convocatoria> lista = convocatorias.stream().map(c -> convocatoria(c, temaPorId, temario.size(), avisos)).toList();
		return new Oposicion(clave, (String) fila.get().get("titulo"), (String) fila.get().get("nivel"),
				(String) fila.get().get("descripcion"), temario, null, lista.isEmpty() ? null : lista);
	}

	private Convocatoria convocatoria(long id, Map<Long, FilaTema> temaPorId, int temario, List<String> avisos) {
		List<long[]> filas = jdbc.sql("""
				SELECT tema_id, numero_orden FROM convocatoria_tema WHERE convocatoria_id = ? ORDER BY numero_orden, id""")
				.param(id).query((rs, n) -> new long[] { rs.getLong(1), rs.getLong(2) }).list();
		List<Integer> indices = new ArrayList<>();
		boolean seguidos = true;
		for (int i = 0; i < filas.size(); i++) {
			FilaTema t = temaPorId.get(filas.get(i)[0]);
			if (t == null) {
				continue;
			}
			indices.add(t.orden() - 1);
			seguidos &= filas.get(i)[1] == indices.size();
		}
		if (!seguidos) {
			avisos.add("El temario de la convocatoria " + id + " no está numerado de 1 en 1: el paquete lo numera por su posición.");
		}
		boolean completo = indices.equals(java.util.stream.IntStream.range(0, temario).boxed().toList());
		List<EnlacePeticion> enlaces = jdbc.sql("""
				SELECT e.titulo, e.url, t.codigo FROM convocatoria_enlace e JOIN cat_tipo_enlace t ON t.id = e.tipo_enlace_id
				 WHERE e.convocatoria_id = ? ORDER BY e.orden, e.id""").param(id)
				.query((rs, n) -> new EnlacePeticion(rs.getString(1), rs.getString(2), rs.getString(3))).list();
		List<DatoPeticion> datos = jdbc.sql("""
				SELECT t.codigo, d.valor FROM convocatoria_dato d JOIN cat_tipo_dato_convocatoria t ON t.id = d.tipo_dato_id
				 WHERE d.convocatoria_id = ? ORDER BY d.orden, d.id""").param(id)
				.query((rs, n) -> new DatoPeticion(rs.getString(1), rs.getString(2))).list();
		List<FormatoPaquete.TemaPrograma> programa = CargadorPaquete.programaActual(jdbc, id).stream()
				.map(t -> new FormatoPaquete.TemaPrograma(t.bloque(), t.numero(), t.titulo(), t.temas().isEmpty() ? null : t.temas()))
				.toList();
		return jdbc.sql("""
				SELECT titulo, fecha_convocatoria, enlace_boe, plazas_convocadas, plazas_discapacidad, promocion_interna,
				       inicio_solicitud, fin_solicitud
				  FROM convocatoria WHERE id = ?""").param(id)
				.query((rs, n) -> new Convocatoria(rs.getString(1),
						rs.getDate(2) == null ? null : rs.getDate(2).toLocalDate(), rs.getString(3),
						(Integer) rs.getObject(4), (Integer) rs.getObject(5), rs.getBoolean(6) ? Boolean.TRUE : null,
						enlaces, datos, completo ? null : indices, programa.isEmpty() ? null : programa,
						rs.getDate(7) == null ? null : rs.getDate(7).toLocalDate(),
						rs.getDate(8) == null ? null : rs.getDate(8).toLocalDate())).single();
	}

	/** Datos de cada pregunta (versión actual, opciones, fundamentos, categorías y temas). */
	private Map<Long, Map<String, Object>> datosPreguntas(List<Long> ids) {
		Map<Long, Map<String, Object>> datos = new LinkedHashMap<>();
		for (int desde = 0; desde < ids.size(); desde += 500) {
			List<Long> bloque = ids.subList(desde, Math.min(ids.size(), desde + 500));
			jdbc.sql("""
					SELECT p.id, t.codigo AS tipo, o.codigo AS origen, p.detalle_origen, p.solo_en_examen,
					       v.enunciado, v.explicacion
					  FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
					  JOIN cat_tipo_pregunta t ON t.id = p.tipo_id JOIN cat_origen_pregunta o ON o.id = p.origen_id
					 WHERE p.id IN (:ids)""").param("ids", bloque).query().listOfRows()
					.forEach(f -> datos.put(largo(f.get("id")), new HashMap<>(f)));
			jdbc.sql("""
					SELECT p.id, o.texto, o.es_correcta FROM pregunta p
					  JOIN opcion_respuesta o ON o.pregunta_version_id = p.version_actual_id
					 WHERE p.id IN (:ids) ORDER BY p.id, o.orden""").param("ids", bloque).query().listOfRows()
					.forEach(f -> lista(datos.get(largo(f.get("id"))), "opciones").add(f));
			jdbc.sql("""
					SELECT p.id, f.norma_id, f.articulo, f.url FROM pregunta p
					  JOIN pregunta_fundamento f ON f.pregunta_version_id = p.version_actual_id
					 WHERE p.id IN (:ids) ORDER BY p.id, f.id""").param("ids", bloque).query().listOfRows()
					.forEach(f -> lista(datos.get(largo(f.get("id"))), "fundamentos").add(f));
			jdbc.sql("""
					SELECT pc.pregunta_id AS id, c.id AS categoria_id, c.nombre FROM pregunta_categoria pc
					  JOIN categoria c ON c.id = pc.categoria_id
					 WHERE pc.pregunta_id IN (:ids) AND c.empresa_id IS NULL AND c.eliminado = 0 ORDER BY c.nombre""")
					.param("ids", bloque).query().listOfRows()
					.forEach(f -> lista(datos.get(largo(f.get("id"))), "categorias").add(f));
			jdbc.sql("""
					SELECT pt.pregunta_id AS id, t.id AS tema_id, t.oposicion_id FROM pregunta_tema pt
					  JOIN tema t ON t.id = pt.tema_id
					 WHERE pt.pregunta_id IN (:ids) AND t.eliminado = 0 ORDER BY t.oposicion_id, t.orden""")
					.param("ids", bloque).query().listOfRows()
					.forEach(f -> lista(datos.get(largo(f.get("id"))), "temas").add(f));
		}
		return datos;
	}

	private record TemaDe(long temaId, long oposicionId) {
	}

	private static List<TemaDe> temasDe(Map<String, Object> d) {
		return lista(d, "temas").stream().map(f -> new TemaDe(largo(f.get("tema_id")), largo(f.get("oposicion_id")))).toList();
	}

	private Pregunta pregunta(long id, Map<String, Object> d, Map<Long, String> claveOposicion,
			Map<Long, FilaTema> temaPorId, Map<Long, String> claveNorma, Set<Long> categorias, List<String> avisos) {
		String clave = clave(CargadorPaquete.PREGUNTA, id, "PREG-" + id);
		List<String> opciones = new ArrayList<>();
		int correcta = 0;
		for (Map<String, Object> o : lista(d, "opciones")) {
			if (verdadero(o.get("es_correcta"))) {
				correcta = opciones.size();
			}
			opciones.add((String) o.get("texto"));
		}
		List<Map<String, Object>> fundamentos = lista(d, "fundamentos");
		if (fundamentos.size() > 1) {
			avisos.add("La pregunta " + clave + " tiene " + fundamentos.size() + " fundamentos legales: el paquete solo"
					+ " admite uno y se exporta el primero.");
		}
		String norma = null;
		String articulo = null;
		String url = null;
		if (!fundamentos.isEmpty()) {
			long normaId = largo(fundamentos.get(0).get("norma_id"));
			norma = claveNorma.computeIfAbsent(normaId, n -> clave(CargadorPaquete.NORMA, n, null));
			articulo = (String) fundamentos.get(0).get("articulo");
			url = (String) fundamentos.get(0).get("url");
		}
		List<String> nombres = new ArrayList<>();
		for (Map<String, Object> c : lista(d, "categorias")) {
			categorias.add(largo(c.get("categoria_id")));
			nombres.add((String) c.get("nombre"));
		}
		List<List<Object>> temas = new ArrayList<>();
		for (TemaDe t : temasDe(d)) {
			FilaTema ft = temaPorId.get(t.temaId());
			if (ft != null) {
				temas.add(List.of(claveOposicion.get(ft.oposicionId()), ft.orden() - 1));
			}
		}
		return new Pregunta(clave, (String) d.get("tipo"), (String) d.get("enunciado"), opciones, correcta,
				(String) d.get("explicacion"), norma, articulo, url, (String) d.get("origen"), (String) d.get("detalle_origen"),
				nombres, temas, verdadero(d.get("solo_en_examen")) ? Boolean.TRUE : null);
	}

	private Examen examen(Map<String, Object> e, List<Map<String, Object>> filas, Map<Long, Pregunta> preguntas,
			Map<Long, String> claveOposicion) {
		long id = largo(e.get("id"));
		Map<Integer, List<PreguntaNumerada>> porSeccion = new TreeMap<>();
		for (Map<String, Object> f : filas) {
			porSeccion.computeIfAbsent(((Number) f.get("seccion")).intValue(), k -> new ArrayList<>())
					.add(new PreguntaNumerada((String) f.get("numero_original"), preguntas.get(largo(f.get("pregunta_id")))));
		}
		List<Seccion> secciones = jdbc.sql("""
				SELECT numero, titulo, enunciado, obligatorio, puntos_acierto, puntos_fallo, puntos_blanco, nota_minima
				  FROM examen_oficial_supuesto WHERE examen_oficial_id = ? ORDER BY numero""").param(id)
				.query((rs, n) -> new Seccion(rs.getString(2), rs.getString(3), rs.getBoolean(4),
						porSeccion.getOrDefault(rs.getInt(1), List.of()), sinCeros(rs.getBigDecimal(5)),
						sinCeros(rs.getBigDecimal(6)), sinCeros(rs.getBigDecimal(7)), sinCeros(rs.getBigDecimal(8))))
				.list();
		return new Examen(claveOposicion.get(largo(e.get("oposicion_id"))), (String) e.get("convocatoria_titulo"),
				(String) e.get("titulo"),
				(String) e.get("descripcion"), (String) e.get("tipo"),
				e.get("fecha") == null ? null : ((java.sql.Date) e.get("fecha")).toLocalDate(),
				(Integer) e.get("duracion_minutos"), (BigDecimal) e.get("puntos_acierto"), (BigDecimal) e.get("puntos_fallo"),
				(BigDecimal) e.get("puntos_blanco"), (Integer) e.get("supuestos_a_resolver"),
				(String) e.get("enlace_cuestionario"), (String) e.get("enlace_plantilla"), secciones, List.of(),
				sinCeros((BigDecimal) e.get("nota_minima")));
	}

	/** Plantillas públicas aleatorias del sistema cuyas reglas remiten a lo exportado. */
	private List<Plantilla> plantillas(Map<Long, String> claveOposicion, Map<Long, FilaTema> temaPorId,
			Set<Long> categorias, List<String> avisos) {
		List<Plantilla> plantillas = new ArrayList<>();
		List<Map<String, Object>> filas = jdbc.sql("""
				SELECT id, titulo, descripcion, duracion_minutos, puntos_acierto, puntos_fallo, puntos_blanco
				  FROM plantilla_examen WHERE autor_id = 1 AND visibilidad_id = :publica AND aleatoria = 1 AND eliminado = 0
				 ORDER BY id""").param("publica", PUBLICA).query().listOfRows();
		for (Map<String, Object> p : filas) {
			List<Regla> reglas = new ArrayList<>();
			Set<Long> categoriasRegla = new LinkedHashSet<>();
			boolean expresable = true;
			for (Map<String, Object> r : jdbc.sql("""
					SELECT r.categoria_id, r.tema_id, r.oposicion_id, r.num_preguntas, c.nombre FROM plantilla_examen_regla r
					  LEFT JOIN categoria c ON c.id = r.categoria_id
					 WHERE r.plantilla_id = ? ORDER BY r.orden, r.id""").param(largo(p.get("id"))).query().listOfRows()) {
				int n = ((Number) r.get("num_preguntas")).intValue();
				if (r.get("categoria_id") != null) {
					categoriasRegla.add(largo(r.get("categoria_id")));
					reglas.add(new Regla((String) r.get("nombre"), null, null, n));
				} else if (r.get("tema_id") != null && temaPorId.containsKey(largo(r.get("tema_id")))) {
					FilaTema t = temaPorId.get(largo(r.get("tema_id")));
					reglas.add(new Regla(null, List.of(claveOposicion.get(t.oposicionId()), t.orden() - 1), null, n));
				} else if (r.get("oposicion_id") != null && claveOposicion.containsKey(largo(r.get("oposicion_id")))) {
					reglas.add(new Regla(null, null, claveOposicion.get(largo(r.get("oposicion_id"))), n));
				} else {
					expresable = false;
				}
			}
			if (expresable && !reglas.isEmpty()) {
				categorias.addAll(categoriasRegla);
				plantillas.add(new Plantilla((String) p.get("titulo"), (String) p.get("descripcion"),
						(Integer) p.get("duracion_minutos"), (BigDecimal) p.get("puntos_acierto"),
						(BigDecimal) p.get("puntos_fallo"), (BigDecimal) p.get("puntos_blanco"), reglas));
			} else if (claveOposicion.size() > 0 && reglas.size() > 0) {
				avisos.add("La plantilla «" + p.get("titulo") + "» no se exporta: remite a oposiciones o temas que no"
						+ " están en el paquete.");
			}
		}
		return plantillas;
	}

	/**
	 * La clave registrada del elemento o, si no tiene, la propuesta (registrada para que al
	 * reimportarlo se reconozca). Sin propuesta, la norma usa su identificador del BOE.
	 */
	private String clave(String tipo, long id, String propuesta) {
		Optional<String> registrada = jdbc.sql("SELECT clave FROM clave_contenido WHERE tipo = ? AND entidad_id = ?"
				+ " ORDER BY fecha_modificacion LIMIT 1").params(tipo, id).query(String.class).optional();
		if (registrada.isPresent()) {
			return registrada.get();
		}
		String clave = propuesta != null ? propuesta
				: jdbc.sql("SELECT identificador_boe FROM norma WHERE id = ?").param(id).query(String.class).optional()
						.orElse("NORMA-" + id);
		jdbc.sql("""
				INSERT IGNORE INTO clave_contenido (tipo, clave, entidad_id, huella, fecha_modificacion)
				VALUES (?, ?, ?, '', UTC_TIMESTAMP(6))""").params(tipo, clave, id).update();
		return clave;
	}

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> lista(Map<String, Object> datos, String nombre) {
		return (List<Map<String, Object>>) datos.computeIfAbsent(nombre, k -> new ArrayList<Map<String, Object>>());
	}

	private static long largo(Object valor) {
		return ((Number) valor).longValue();
	}

	private static boolean verdadero(Object valor) {
		return valor instanceof Boolean b ? b : valor instanceof Number n && n.intValue() != 0;
	}

	/** 3.0000 → 3, para que el paquete exportado coincida con el que se cargó. */
	private static BigDecimal sinCeros(BigDecimal valor) {
		return valor == null ? null : valor.stripTrailingZeros();
	}
}
