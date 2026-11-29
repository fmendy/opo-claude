package es.oposiciones.paquete;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import es.oposiciones.comun.web.Textos;
import es.oposiciones.oposicion.ServicioConvocatoria;
import es.oposiciones.paquete.FormatoPaquete.Categoria;
import es.oposiciones.paquete.FormatoPaquete.Examen;
import es.oposiciones.paquete.FormatoPaquete.Norma;
import es.oposiciones.paquete.FormatoPaquete.Oposicion;
import es.oposiciones.paquete.FormatoPaquete.Paquete;
import es.oposiciones.paquete.FormatoPaquete.Plantilla;
import es.oposiciones.paquete.FormatoPaquete.Pregunta;
import es.oposiciones.paquete.FormatoPaquete.PreguntaNumerada;
import es.oposiciones.paquete.PaqueteDtos.CambioCampoPaquete;
import es.oposiciones.paquete.PaqueteDtos.CambioPreguntaPaquete;
import es.oposiciones.paquete.PaqueteDtos.DiferenciasPaquete;
import es.oposiciones.paquete.PaqueteDtos.IncidenciaPaquete;
import es.oposiciones.paquete.PaqueteDtos.ResumenPaquete;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import es.oposiciones.pregunta.NormalizadorPregunta;

/**
 * Vista previa de un paquete: qué crearía y qué cambiaría al aplicarlo, sin escribir nada. Sigue
 * las mismas reglas que {@link CargadorPaquete}; para las preguntas compara la entrada del paquete
 * con el estado real de la pregunta en la base de datos, campo a campo, de modo que una pregunta
 * cuya entrada difiere de la última aplicada pero que ya coincide con la base de datos (porque se
 * corrigió también en la aplicación, o porque el paquete se exportó de esta instalación) cuenta
 * como sin cambios.
 */
@Component
class AnalizadorPaquete {

	private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}&&[^\\t\\n\\r]]");
	private static final int BLOQUE = 500;

	private final JdbcClient jdbc;
	private final CargadorPaquete cargador;
	private final ServicioConvocatoria convocatorias;

	AnalizadorPaquete(JdbcClient jdbc, CargadorPaquete cargador, ServicioConvocatoria convocatorias) {
		this.jdbc = jdbc;
		this.cargador = cargador;
		this.convocatorias = convocatorias;
	}

	/** Una pregunta reducida a lo que el cargador puede cambiar, para compararla. */
	private record Vista(String tipo, String enunciado, List<String> opciones, int correcta, String explicacion,
			List<String> fundamentos, Set<String> categorias, Set<String> temas, boolean soloEnExamen, String origen,
			String detalleOrigen) {
	}

	/** Estado de una pregunta en la base de datos. */
	private record Actual(Vista vista, boolean eliminada, long estadoId) {
	}

	/** Lo que se va acumulando. */
	private static final class Informe {
		private final List<String> normas = new ArrayList<>();
		private final List<String> oposiciones = new ArrayList<>();
		private final List<String> categorias = new ArrayList<>();
		private final List<String> examenes = new ArrayList<>();
		private final List<String> plantillas = new ArrayList<>();
		private final List<String> convocatoriasNuevas = new ArrayList<>();
		private final List<String> convocatoriasModificadas = new ArrayList<>();
		private int temasModificados;
		private final List<CambioPreguntaPaquete> preguntas = new ArrayList<>();
		private final List<IncidenciaPaquete> errores = new ArrayList<>();
		private final List<IncidenciaPaquete> avisos = new ArrayList<>();
		private int temas;
		private int nuevas;
		private int modificadas;
		private int adoptadas;
		private int sinCambios;
		private int omitidas;
	}

	/**
	 * @param paquete paquete con la estructura ya comprobada ({@link FormatoPaquete#comprobar})
	 * @return diferencias con la base de datos actual
	 */
	DiferenciasPaquete analizar(Paquete paquete) {
		Informe informe = new Informe();
		ReglasPaquete reglas = new ReglasPaquete(paquete);

		Map<String, String> boePorClave = new HashMap<>();
		for (Norma n : paquete.normas()) {
			boePorClave.put(n.clave(), n.boe());
			if (contar("SELECT COUNT(*) FROM norma WHERE identificador_boe = ? AND eliminado = 0", n.boe()) == 0) {
				informe.normas.add(n.clave() + ": " + n.titulo());
			}
		}

		Map<String, String> tituloPorClave = new HashMap<>();
		Set<String> oposicionesNuevas = new LinkedHashSet<>();
		for (Oposicion o : paquete.oposiciones()) {
			tituloPorClave.put(o.clave(), o.titulo());
			int temario = o.temario() == null ? 0 : o.temario().size();
			Optional<Long> id = id("SELECT id FROM oposicion WHERE titulo = ? AND eliminado = 0", o.titulo());
			if (id.isEmpty()) {
				oposicionesNuevas.add(o.clave());
				informe.oposiciones.add(o.titulo());
				informe.temas += temario;
				o.todasLasConvocatorias().forEach(c -> informe.convocatoriasNuevas.add(o.titulo() + ": " + c.titulo()));
			} else {
				informe.temas += temario - (int) contar("SELECT COUNT(DISTINCT orden) FROM tema WHERE oposicion_id = ?"
						+ " AND orden BETWEEN 1 AND ? AND eliminado = 0", id.get(), temario);
				temasYConvocatorias(o, id.get(), informe);
			}
		}

		for (Categoria c : paquete.categorias()) {
			if (contar("SELECT COUNT(*) FROM categoria WHERE LOWER(nombre) = LOWER(?) AND empresa_id IS NULL"
					+ " AND eliminado = 0", c.nombre()) == 0) {
				informe.categorias.add(c.nombre());
			}
		}

		Contexto contexto = new Contexto(boePorClave, tituloPorClave);
		Map<String, Pregunta> unicas = new LinkedHashMap<>();
		FormatoPaquete.todas(paquete).forEach(p -> unicas.putIfAbsent(p.clave(), p));
		Set<String> conErrores = preguntas(new ArrayList<>(unicas.values()), reglas, contexto, informe);

		Map<String, Oposicion> porClave = new HashMap<>();
		paquete.oposiciones().forEach(o -> porClave.put(o.clave(), o));
		for (Examen e : paquete.examenes()) {
			examen(e, porClave.get(e.oposicion()), oposicionesNuevas, conErrores, informe);
		}

		for (Plantilla p : paquete.plantillas()) {
			List<String> problemas = reglas.problemas(p);
			if (!problemas.isEmpty()) {
				informe.errores.add(new IncidenciaPaquete("Plantilla «" + p.titulo() + "»", String.join(" ", problemas)));
			} else if (contar("SELECT COUNT(*) FROM plantilla_examen WHERE titulo = ? AND autor_id = 1 AND eliminado = 0",
					p.titulo()) == 0) {
				informe.plantillas.add(p.titulo());
			}
		}

		ResumenPaquete resumen = new ResumenPaquete(informe.normas.size(), informe.oposiciones.size(), informe.temas,
				informe.categorias.size(), informe.nuevas, informe.modificadas, informe.adoptadas, informe.sinCambios,
				informe.omitidas, informe.examenes.size(), informe.plantillas.size(), informe.errores.size(),
				informe.avisos.size(), informe.temasModificados, informe.convocatoriasNuevas.size(),
				informe.convocatoriasModificadas.size());
		return new DiferenciasPaquete(resumen, informe.normas, informe.oposiciones, informe.categorias,
				informe.examenes, informe.plantillas, informe.preguntas, informe.errores, informe.avisos,
				informe.convocatoriasNuevas, informe.convocatoriasModificadas);
	}

	/**
	 * Temas existentes que cambiarían y convocatorias que se crearían o pondrían al día, con las
	 * mismas reglas que el cargador (solo si la entrada cambió desde la última carga y difiere de la
	 * base de datos).
	 */
	private void temasYConvocatorias(Oposicion o, long opo, Informe informe) {
		List<FormatoPaquete.Tema> temario = o.temario() == null ? List.of() : o.temario();
		for (int i = 0; i < temario.size(); i++) {
			FormatoPaquete.Tema t = temario.get(i);
			String clave = o.clave() + "#" + i;
			jdbc.sql("SELECT id, titulo, descripcion FROM tema WHERE oposicion_id = ? AND orden = ? AND eliminado = 0"
					+ " ORDER BY id LIMIT 1").params(opo, i + 1).query().listOfRows().stream().findFirst().ifPresent(f -> {
						long id = ((Number) f.get("id")).longValue();
						if (!cargador.yaAplicada(CargadorPaquete.TEMA, clave, id, t)
								&& CargadorPaquete.temaDistinto((String) f.get("titulo"), (String) f.get("descripcion"), t)) {
							informe.temasModificados++;
						}
					});
		}
		for (FormatoPaquete.Convocatoria c : o.todasLasConvocatorias()) {
			String nombre = o.titulo() + ": " + c.titulo();
			String clave = CargadorPaquete.claveConvocatoria(o.clave(), c.titulo());
			Optional<Long> conv = cargador.idConvocatoria(opo, c.titulo());
			if (conv.isEmpty()) {
				if (cargador.registro(CargadorPaquete.CONVOCATORIA, clave).isEmpty()) {
					informe.convocatoriasNuevas.add(nombre);
				}
			} else if (!cargador.yaAplicada(CargadorPaquete.CONVOCATORIA, clave, conv.get(), c)
					&& (cargador.datosDistintos(convocatorias.obtener(conv.get(), false), c)
							|| cargador.temarioDistinto(conv.get(), c.indicesTemas(temario.size())))) {
				informe.convocatoriasModificadas.add(nombre);
			}
		}
	}

	/** Correspondencias del paquete para comparar sus preguntas con la base de datos. */
	private record Contexto(Map<String, String> boePorClave, Map<String, String> tituloPorClave) {
	}

	/** @return claves de las preguntas con errores (no se aplicarán) */
	private Set<String> preguntas(List<Pregunta> preguntas, ReglasPaquete reglas, Contexto contexto, Informe informe) {
		Map<String, Long> idPorClave = new HashMap<>();
		Map<String, String> huellaPorClave = new HashMap<>();
		jdbc.sql("SELECT clave, entidad_id, huella FROM clave_contenido WHERE tipo = 'PREGUNTA'").query().listOfRows()
				.forEach(f -> {
					idPorClave.put((String) f.get("clave"), ((Number) f.get("entidad_id")).longValue());
					huellaPorClave.put((String) f.get("clave"), (String) f.get("huella"));
				});

		Set<String> conErrores = new LinkedHashSet<>();
		Map<String, Long> aComparar = new LinkedHashMap<>();
		List<Pregunta> sinClave = new ArrayList<>();
		for (Pregunta p : preguntas) {
			List<String> problemas = reglas.problemas(p);
			if (!problemas.isEmpty()) {
				conErrores.add(p.clave());
				informe.errores.add(new IncidenciaPaquete("Pregunta " + p.clave(), String.join(" ", problemas)));
			} else if (!idPorClave.containsKey(p.clave())) {
				sinClave.add(p);
			} else if (cargador.huella(p).equals(huellaPorClave.get(p.clave()))) {
				informe.sinCambios++;
			} else {
				aComparar.put(p.clave(), idPorClave.get(p.clave()));
			}
		}
		Map<String, Long> adoptadas = new LinkedHashMap<>();
		for (Pregunta p : sinClave) {
			Optional<Long> adoptable = cargador.adoptable(p);
			if (adoptable.isPresent() && !adoptadas.containsValue(adoptable.get())) {
				adoptadas.put(p.clave(), adoptable.get());
			} else {
				informe.nuevas++;
				informe.preguntas.add(new CambioPreguntaPaquete(p.clave(), "NUEVA", null, p.enunciado(), List.of(), null));
			}
		}

		Map<Long, Actual> actuales = actuales(new ArrayList<>(
				java.util.stream.Stream.concat(aComparar.values().stream(), adoptadas.values().stream()).toList()));
		for (Pregunta p : preguntas) {
			Long id = aComparar.containsKey(p.clave()) ? aComparar.get(p.clave()) : adoptadas.get(p.clave());
			if (id == null) {
				continue;
			}
			boolean adoptada = adoptadas.containsKey(p.clave());
			Actual actual = actuales.get(id);
			if (actual == null || actual.eliminada() || actual.estadoId() == EstadoPregunta.RETIRADA.id()) {
				informe.omitidas++;
				informe.preguntas.add(new CambioPreguntaPaquete(p.clave(), "OMITIDA", id, p.enunciado(), List.of(),
						actual == null || actual.eliminada() ? "La pregunta está eliminada." : "La pregunta está retirada."));
				continue;
			}
			Vista nueva = vista(p, contexto);
			if (!Objects.equals(nueva.tipo(), actual.vista().tipo())) {
				conErrores.add(p.clave());
				informe.errores.add(new IncidenciaPaquete("Pregunta " + p.clave(),
						"El tipo de una pregunta no se puede cambiar (" + actual.vista().tipo() + " → " + nueva.tipo() + ")."));
				continue;
			}
			List<CambioCampoPaquete> campos = campos(actual.vista(), nueva);
			if (adoptada) {
				informe.adoptadas++;
				if (!campos.isEmpty()) {
					informe.preguntas.add(new CambioPreguntaPaquete(p.clave(), "ADOPTADA", id, p.enunciado(), campos, null));
				}
			} else if (campos.isEmpty()) {
				informe.sinCambios++;
			} else {
				informe.modificadas++;
				informe.preguntas.add(new CambioPreguntaPaquete(p.clave(), "MODIFICADA", id, p.enunciado(), campos, null));
			}
		}
		return conErrores;
	}

	private void examen(Examen e, Oposicion o, Set<String> oposicionesNuevas, Set<String> conErrores, Informe informe) {
		String elemento = "Examen «" + e.titulo() + "»";
		Optional<FormatoPaquete.Convocatoria> convocatoria = o == null ? Optional.empty() : o.convocatoria(e.convocatoria());
		if (convocatoria.isEmpty()) {
			informe.errores.add(new IncidenciaPaquete(elemento, "Su oposición o su convocatoria no está en el paquete."));
			return;
		}
		String titulo = convocatoria.get().titulo();
		boolean existe = false;
		if (!oposicionesNuevas.contains(o.clave()) && !informe.convocatoriasNuevas.contains(o.titulo() + ": " + titulo)) {
			Optional<Long> conv = id("SELECT c.id FROM convocatoria c JOIN oposicion o ON o.id = c.oposicion_id"
					+ " WHERE o.titulo = ? AND c.titulo = ? AND o.eliminado = 0 AND c.eliminado = 0 LIMIT 1",
					o.titulo(), titulo);
			if (conv.isEmpty()) {
				informe.errores.add(new IncidenciaPaquete(elemento,
						"No existe la convocatoria «" + titulo + "» de «" + o.titulo() + "»."));
				return;
			}
			existe = contar("SELECT COUNT(*) FROM examen_oficial WHERE convocatoria_id = ? AND titulo = ? AND eliminado = 0",
					conv.get(), e.titulo()) > 0;
		}
		if (existe) {
			return;
		}
		boolean completo = e.secciones().stream().flatMap(s -> s.preguntas().stream()).map(PreguntaNumerada::pregunta)
				.noneMatch(p -> conErrores.contains(p.clave()));
		if (completo) {
			informe.examenes.add(o.titulo() + ": " + e.titulo());
		} else {
			informe.errores.add(new IncidenciaPaquete(elemento, "No se creará porque alguna de sus preguntas tiene errores."));
		}
	}

	private Vista vista(Pregunta p, Contexto contexto) {
		List<String> fundamentos = p.norma() == null ? List.of()
				: List.of(fundamento(contexto.boePorClave().get(p.norma()), Textos.limpiar(p.articulo()), Textos.limpiar(p.url())));
		Set<String> temas = new TreeSet<>();
		for (List<Object> t : p.temas()) {
			if (temas.size() < ReglasPaquete.MAXIMO_TEMAS_POR_PREGUNTA) {
				temas.add(tema(contexto.tituloPorClave().get(String.valueOf(t.get(0))), ((Number) t.get(1)).intValue() + 1));
			}
		}
		return new Vista(p.tipo() == null ? "TEST" : p.tipo(), limpio(p.enunciado()),
				p.opciones().stream().map(AnalizadorPaquete::limpio).toList(), p.correcta() == null ? 0 : p.correcta(),
				Textos.limpiar(limpio(p.explicacion())), fundamentos,
				p.categorias().stream().map(c -> c.toLowerCase(Locale.ROOT)).collect(Collectors.toCollection(TreeSet::new)),
				temas, Boolean.TRUE.equals(p.soloEnExamen()), p.origen(), Textos.limpiar(limpio(p.detalleOrigen())));
	}

	/** Estado actual de las preguntas, en pocas consultas por bloques de ids. */
	private Map<Long, Actual> actuales(List<Long> ids) {
		Map<Long, Actual> actuales = new HashMap<>();
		for (int desde = 0; desde < ids.size(); desde += BLOQUE) {
			List<Long> bloque = ids.subList(desde, Math.min(ids.size(), desde + BLOQUE));
			Map<Long, List<String>> opciones = new HashMap<>();
			Map<Long, Integer> correctas = new HashMap<>();
			jdbc.sql("""
					SELECT p.id, o.texto, o.es_correcta FROM pregunta p
					  JOIN opcion_respuesta o ON o.pregunta_version_id = p.version_actual_id
					 WHERE p.id IN (:ids) ORDER BY p.id, o.orden""").param("ids", bloque).query().listOfRows()
					.forEach(f -> {
						long id = ((Number) f.get("id")).longValue();
						List<String> lista = opciones.computeIfAbsent(id, k -> new ArrayList<>());
						if (Boolean.TRUE.equals(booleano(f.get("es_correcta")))) {
							correctas.put(id, lista.size());
						}
						lista.add((String) f.get("texto"));
					});
			Map<Long, List<String>> fundamentos = new HashMap<>();
			jdbc.sql("""
					SELECT p.id, n.identificador_boe, f.articulo, f.url FROM pregunta p
					  JOIN pregunta_fundamento f ON f.pregunta_version_id = p.version_actual_id
					  JOIN norma n ON n.id = f.norma_id
					 WHERE p.id IN (:ids) ORDER BY p.id, f.id""").param("ids", bloque).query().listOfRows()
					.forEach(f -> fundamentos.computeIfAbsent(((Number) f.get("id")).longValue(), k -> new ArrayList<>())
							.add(fundamento((String) f.get("identificador_boe"), (String) f.get("articulo"), (String) f.get("url"))));
			Map<Long, Set<String>> categorias = new HashMap<>();
			jdbc.sql("""
					SELECT pc.pregunta_id, c.nombre FROM pregunta_categoria pc JOIN categoria c ON c.id = pc.categoria_id
					 WHERE pc.pregunta_id IN (:ids)""").param("ids", bloque).query().listOfRows()
					.forEach(f -> categorias.computeIfAbsent(((Number) f.get("pregunta_id")).longValue(), k -> new TreeSet<>())
							.add(((String) f.get("nombre")).toLowerCase(Locale.ROOT)));
			Map<Long, Set<String>> temas = new HashMap<>();
			jdbc.sql("""
					SELECT pt.pregunta_id, o.titulo, t.orden FROM pregunta_tema pt
					  JOIN tema t ON t.id = pt.tema_id JOIN oposicion o ON o.id = t.oposicion_id
					 WHERE pt.pregunta_id IN (:ids)""").param("ids", bloque).query().listOfRows()
					.forEach(f -> temas.computeIfAbsent(((Number) f.get("pregunta_id")).longValue(), k -> new TreeSet<>())
							.add(tema((String) f.get("titulo"), ((Number) f.get("orden")).intValue())));
			jdbc.sql("""
					SELECT p.id, p.eliminado, p.estado_id, p.solo_en_examen, p.detalle_origen, t.codigo AS tipo,
					       o.codigo AS origen, v.enunciado, v.explicacion
					  FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
					  JOIN cat_tipo_pregunta t ON t.id = p.tipo_id JOIN cat_origen_pregunta o ON o.id = p.origen_id
					 WHERE p.id IN (:ids)""").param("ids", bloque).query().listOfRows()
					.forEach(f -> {
						long id = ((Number) f.get("id")).longValue();
						Vista v = new Vista((String) f.get("tipo"), (String) f.get("enunciado"),
								opciones.getOrDefault(id, List.of()), correctas.getOrDefault(id, 0), (String) f.get("explicacion"),
								fundamentos.getOrDefault(id, List.of()), categorias.getOrDefault(id, new TreeSet<>()),
								temas.getOrDefault(id, new TreeSet<>()), Boolean.TRUE.equals(booleano(f.get("solo_en_examen"))),
								(String) f.get("origen"), (String) f.get("detalle_origen"));
						actuales.put(id, new Actual(v, Boolean.TRUE.equals(booleano(f.get("eliminado"))),
								((Number) f.get("estado_id")).longValue()));
					});
		}
		return actuales;
	}

	/** Los campos que cambiarían, con su valor antes y después. */
	private static List<CambioCampoPaquete> campos(Vista antes, Vista despues) {
		List<CambioCampoPaquete> campos = new ArrayList<>();
		comparar(campos, "Enunciado", antes.enunciado(), despues.enunciado());
		comparar(campos, "Opciones", opciones(antes), opciones(despues));
		comparar(campos, "Explicación", antes.explicacion(), despues.explicacion());
		comparar(campos, "Fundamento legal", String.join("\n", antes.fundamentos()), String.join("\n", despues.fundamentos()));
		comparar(campos, "Categorías", String.join(", ", antes.categorias()), String.join(", ", despues.categorias()));
		comparar(campos, "Temas", String.join("\n", antes.temas()), String.join("\n", despues.temas()));
		comparar(campos, "Solo en examen", antes.soloEnExamen() ? "Sí" : "No", despues.soloEnExamen() ? "Sí" : "No");
		if (despues.origen() != null) {
			comparar(campos, "Origen", antes.origen(), despues.origen());
		}
		comparar(campos, "Detalle del origen", antes.detalleOrigen(), despues.detalleOrigen());
		return campos;
	}

	private static void comparar(List<CambioCampoPaquete> campos, String campo, String antes, String despues) {
		String a = antes == null ? "" : antes;
		String d = despues == null ? "" : despues;
		if (!a.equals(d)) {
			campos.add(new CambioCampoPaquete(campo, a, d));
		}
	}

	private static String opciones(Vista v) {
		List<String> lineas = new ArrayList<>();
		for (int i = 0; i < v.opciones().size(); i++) {
			lineas.add((i == v.correcta() ? "✔ " : "· ") + v.opciones().get(i));
		}
		return String.join("\n", lineas);
	}

	private static String fundamento(String boe, String articulo, String url) {
		return (boe == null ? "?" : boe) + (articulo == null ? "" : ", " + articulo) + (url == null ? "" : " (" + url + ")");
	}

	private static String tema(String oposicion, int orden) {
		return oposicion + ", tema " + orden;
	}

	/** Como guarda el texto el servicio de preguntas: sin caracteres de control y sin espacios en los extremos. */
	private static String limpio(String texto) {
		return texto == null ? null : CONTROL.matcher(texto).replaceAll("").strip();
	}

	private static Boolean booleano(Object valor) {
		return valor instanceof Boolean b ? b : valor instanceof Number n ? n.intValue() != 0 : null;
	}

	private long contar(String sql, Object... parametros) {
		return jdbc.sql(sql).params(parametros).query(Long.class).single();
	}

	private Optional<Long> id(String sql, Object... parametros) {
		return jdbc.sql(sql).params(parametros).query(Long.class).optional();
	}
}
