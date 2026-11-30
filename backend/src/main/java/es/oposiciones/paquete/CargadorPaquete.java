package es.oposiciones.paquete;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.Tokens;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.contenido.ServicioImagenes;
import es.oposiciones.contenido.ContenidoDtos.CategoriaPeticion;
import es.oposiciones.contenido.ContenidoDtos.NormaPeticion;
import es.oposiciones.contenido.ContenidoDtos.TemaNumerado;
import es.oposiciones.contenido.ContenidoDtos.TemaPeticion;
import es.oposiciones.contenido.ServicioCategoria;
import es.oposiciones.contenido.ServicioNorma;
import es.oposiciones.contenido.ServicioTema;
import es.oposiciones.examen.ExamenDtos.AsignacionPreguntas;
import es.oposiciones.examen.ExamenDtos.ExamenOficialDto;
import es.oposiciones.examen.ExamenDtos.ExamenOficialPeticion;
import es.oposiciones.examen.ExamenDtos.PreguntaAsignada;
import es.oposiciones.examen.ExamenDtos.PuntuacionSeccion;
import es.oposiciones.examen.ExamenDtos.SeccionPeticion;
import es.oposiciones.examen.PlantillaDtos.PlantillaPeticion;
import es.oposiciones.examen.PlantillaDtos.ReglaPeticion;
import es.oposiciones.examen.ServicioExamenOficial;
import es.oposiciones.examen.ServicioPlantilla;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaDto;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaPeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.PuntoPrograma;
import es.oposiciones.oposicion.OposicionPeticion;
import es.oposiciones.oposicion.ServicioConvocatoria;
import es.oposiciones.oposicion.ServicioOposicion;
import es.oposiciones.paquete.FormatoPaquete.Categoria;
import es.oposiciones.paquete.FormatoPaquete.TemaPrograma;
import es.oposiciones.paquete.FormatoPaquete.Convocatoria;
import es.oposiciones.paquete.FormatoPaquete.Examen;
import es.oposiciones.paquete.FormatoPaquete.Norma;
import es.oposiciones.paquete.FormatoPaquete.Oposicion;
import es.oposiciones.paquete.FormatoPaquete.Paquete;
import es.oposiciones.paquete.FormatoPaquete.Plantilla;
import es.oposiciones.paquete.FormatoPaquete.Pregunta;
import es.oposiciones.paquete.FormatoPaquete.PreguntaNumerada;
import es.oposiciones.paquete.FormatoPaquete.Tema;
import es.oposiciones.paquete.PaqueteDtos.IncidenciaPaquete;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import es.oposiciones.pregunta.NormalizadorPregunta;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoPeticion;
import es.oposiciones.pregunta.PreguntaDtos.OpcionPeticion;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaPeticion;
import es.oposiciones.pregunta.ServicioPregunta;
import tools.jackson.databind.json.JsonMapper;

/**
 * Aplica un paquete de contenido con los servicios normales (todas las validaciones, auditado con
 * el origen y el motivo que fije quien llama). Es idempotente: crea solo lo que falte
 * (oposiciones por título, temas por su posición, convocatorias por título dentro de su oposición,
 * normas por su identificador del BOE, categorías por nombre, exámenes por convocatoria y título y
 * plantillas por título) y no modifica lo que ya existe, salvo las preguntas, los temas y las
 * convocatorias, que se identifican por su clave estable ({@code clave_contenido}): si su entrada
 * del paquete cambia, se modifica el mismo elemento (la pregunta, con versión nueva si cambia el
 * contenido) en lugar de crear otro; si no cambia, no se toca, así que las ediciones hechas en la
 * aplicación se respetan hasta que el paquete traiga otra entrada. Las oposiciones y normas también
 * guardan su clave del paquete, para exportarlas con la misma.
 *
 * <p>Un error en un elemento no detiene la carga: se anota y se sigue con el siguiente (cada
 * llamada a un servicio es su propia transacción). Quien llama debe actuar como administrador
 * (ver {@link ContextoSistema}).</p>
 */
@Component
public class CargadorPaquete {

	private static final Logger LOG = LoggerFactory.getLogger(CargadorPaquete.class);

	/** Tipos de {@code clave_contenido}. */
	static final String PREGUNTA = "PREGUNTA";
	static final String OPOSICION = "OPOSICION";
	static final String NORMA = "NORMA";
	static final String TEMA = "TEMA";
	static final String CONVOCATORIA = "CONVOCATORIA";

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final ServicioOposicion oposiciones;
	private final ServicioConvocatoria convocatorias;
	private final ServicioTema temas;
	private final ServicioCategoria categorias;
	private final ServicioNorma normas;
	private final ServicioPregunta preguntas;
	private final ServicioExamenOficial examenes;
	private final ServicioPlantilla plantillas;
	private final ServicioImagenes imagenes;

	/**
	 * @param jdbc          consultas para saber qué existe ya
	 * @param json          huella de cada entrada
	 * @param oposiciones   servicio de oposiciones
	 * @param convocatorias servicio de convocatorias
	 * @param temas         servicio de temas
	 * @param categorias    servicio de categorías
	 * @param normas        servicio de normas
	 * @param preguntas     servicio de preguntas
	 * @param examenes      servicio de exámenes oficiales
	 * @param plantillas    servicio de plantillas de examen
	 * @param imagenes      imágenes del contenido
	 */
	public CargadorPaquete(JdbcClient jdbc, JsonMapper json, ServicioOposicion oposiciones,
			ServicioConvocatoria convocatorias, ServicioTema temas, ServicioCategoria categorias, ServicioNorma normas,
			ServicioPregunta preguntas, ServicioExamenOficial examenes, ServicioPlantilla plantillas,
			ServicioImagenes imagenes) {
		this.jdbc = jdbc;
		this.json = json;
		this.oposiciones = oposiciones;
		this.convocatorias = convocatorias;
		this.temas = temas;
		this.categorias = categorias;
		this.normas = normas;
		this.preguntas = preguntas;
		this.examenes = examenes;
		this.plantillas = plantillas;
		this.imagenes = imagenes;
	}

	/**
	 * Lo que hizo una carga.
	 *
	 * @param creados      elementos creados
	 * @param actualizadas preguntas, temas y convocatorias modificados
	 * @param errores      elementos que no se pudieron aplicar
	 */
	public record ResultadoCarga(int creados, int actualizadas, List<IncidenciaPaquete> errores) {
	}

	/** Qué le pasó a una pregunta del paquete en esta carga. */
	enum Cambio {
		NUEVA, ACTUALIZADA, IGUAL, ERROR
	}

	private record Resultado(Long id, Cambio cambio) {
	}

	record Registro(long id, String huella) {
	}

	private record Estado(long version, long estadoId) {
	}

	/**
	 * Ids de normas (por clave), categorías (por nombre) y temas ({@code clave#índice}); las claves de
	 * pregunta ya registradas, leídas una vez al empezar y puestas al día durante la carga, y si hay
	 * preguntas del sistema sin clave que adoptar (en una instalación nueva no las hay y no se buscan).
	 */
	private record Referencias(Map<String, Long> normas, Map<String, Long> categorias, Map<String, Long> temas,
			Map<String, Registro> claves, boolean hayAdoptables) {
	}

	/** Contadores y errores de una carga. */
	private static final class Recuento {
		private int creados;
		private int actualizadas;
		private final List<IncidenciaPaquete> errores = new ArrayList<>();

		private void contar(Cambio cambio) {
			if (cambio == Cambio.NUEVA) {
				creados++;
			} else if (cambio == Cambio.ACTUALIZADA) {
				actualizadas++;
			}
		}

		private void error(String elemento, String mensaje) {
			errores.add(new IncidenciaPaquete(elemento, mensaje));
		}
	}

	/**
	 * @param paquete paquete con la estructura ya comprobada ({@link FormatoPaquete#comprobar})
	 * @return lo creado, lo actualizado y los errores
	 */
	public ResultadoCarga aplicar(Paquete paquete) {
		FormatoPaquete.comprobar(paquete);
		Recuento recuento = new Recuento();
		ReglasPaquete reglas = new ReglasPaquete(paquete);

		for (FormatoPaquete.Imagen i : paquete.imagenes()) {
			try {
				int cambio = imagenes.guardar(i.clave(), i.tipo(), i.bytes(), i.texto().strip());
				recuento.creados += cambio > 0 ? 1 : 0;
				recuento.actualizadas += cambio < 0 ? 1 : 0;
			} catch (DataAccessException e) {
				recuento.error("Imagen " + i.clave(), "No se pudo guardar: " + e.getMostSpecificCause().getMessage());
			}
		}

		Map<String, Long> idNorma = new HashMap<>();
		for (Norma n : paquete.normas()) {
			try {
				Optional<Long> id = id("SELECT id FROM norma WHERE identificador_boe = ? AND eliminado = 0", n.boe());
				long norma = id.orElseGet(() -> normas.crear(new NormaPeticion(n.titulo(), n.boe(), n.url(), true, null, null)).id());
				recuento.creados += id.isEmpty() ? 1 : 0;
				idNorma.put(n.clave(), norma);
				guardarClave(NORMA, n.clave(), norma, "");
			} catch (ErrorNegocio e) {
				recuento.error("Norma " + n.clave(), e.getMessage());
			}
		}

		Map<String, Long> idTema = new HashMap<>();
		Map<String, Long> idOposicion = new HashMap<>();
		for (Oposicion o : paquete.oposiciones()) {
			try {
				oposicion(o, idTema, idOposicion, recuento);
			} catch (ErrorNegocio e) {
				recuento.error("Oposición " + o.clave(), e.getMessage());
			}
		}

		Map<String, Long> idCategoria = new HashMap<>();
		for (Categoria c : paquete.categorias()) {
			try {
				Optional<Long> id = id("SELECT id FROM categoria WHERE LOWER(nombre) = LOWER(?) AND empresa_id IS NULL"
						+ " AND eliminado = 0", c.nombre());
				recuento.creados += id.isEmpty() ? 1 : 0;
				idCategoria.put(c.nombre(), id.orElseGet(() -> categorias.crear(
						new CategoriaPeticion(c.nombre(), c.descripcion(), temasDe(c.temas(), idTema, 200), null)).id()));
			} catch (ErrorNegocio e) {
				recuento.error("Categoría " + c.nombre(), e.getMessage());
			}
		}

		Map<String, Registro> claves = new HashMap<>();
		jdbc.sql("SELECT clave, entidad_id, huella FROM clave_contenido WHERE tipo = 'PREGUNTA'")
				.query((rs, n) -> claves.put(rs.getString(1), new Registro(rs.getLong(2), rs.getString(3)))).list();
		boolean hayAdoptables = id("""
				SELECT p.id FROM pregunta p WHERE p.autor_id = 1 AND p.eliminado = 0
				   AND NOT EXISTS (SELECT 1 FROM clave_contenido k WHERE k.tipo = 'PREGUNTA' AND k.entidad_id = p.id)
				 LIMIT 1""").isPresent();
		Referencias refs = new Referencias(idNorma, idCategoria, idTema, claves, hayAdoptables);
		for (Pregunta p : paquete.preguntas()) {
			recuento.contar(pregunta(p, refs, reglas, recuento).cambio());
		}

		Map<String, Oposicion> porClave = new HashMap<>();
		paquete.oposiciones().forEach(o -> porClave.put(o.clave(), o));
		for (Examen e : paquete.examenes()) {
			try {
				// En dos pasos: examen() también suma al recuento (sus preguntas) y «creados += examen()»
				// leería el valor anterior y perdería esas sumas
				int examenNuevo = examen(e, porClave.get(e.oposicion()), refs, reglas, recuento);
				recuento.creados += examenNuevo;
			} catch (ErrorNegocio ex) {
				recuento.error("Examen «" + e.titulo() + "»", ex.getMessage());
			}
		}

		for (Plantilla p : paquete.plantillas()) {
			List<String> problemas = reglas.problemas(p);
			if (!problemas.isEmpty()) {
				recuento.error("Plantilla «" + p.titulo() + "»", String.join(" ", problemas));
				continue;
			}
			try {
				recuento.creados += plantilla(p, refs, idOposicion);
			} catch (ErrorNegocio e) {
				recuento.error("Plantilla «" + p.titulo() + "»", e.getMessage());
			}
		}
		return new ResultadoCarga(recuento.creados, recuento.actualizadas, List.copyOf(recuento.errores));
	}

	private void oposicion(Oposicion o, Map<String, Long> idTema, Map<String, Long> idOposicion, Recuento recuento) {
		Optional<Long> existente = id("SELECT id FROM oposicion WHERE titulo = ? AND eliminado = 0", o.titulo());
		long opo = existente.orElseGet(
				() -> oposiciones.crear(new OposicionPeticion(o.titulo(), o.descripcion(), o.nivel(), true, null)).id());
		recuento.creados += existente.isEmpty() ? 1 : 0;
		idOposicion.put(o.clave(), opo);
		guardarClave(OPOSICION, o.clave(), opo, "");
		List<Tema> temario = o.temario() == null ? List.of() : o.temario();
		for (int i = 0; i < temario.size(); i++) {
			try {
				tema(o, opo, i, temario.get(i), idTema, recuento);
			} catch (ErrorNegocio e) {
				recuento.error("Tema " + (i + 1) + " de " + o.clave(), e.getMessage());
			}
		}
		for (Convocatoria c : o.todasLasConvocatorias()) {
			try {
				convocatoria(o, opo, c, idTema, recuento);
			} catch (ErrorNegocio e) {
				recuento.error("Convocatoria «" + c.titulo() + "» de " + o.clave(), e.getMessage());
			}
		}
	}

	/**
	 * Crea el tema que falte en su posición o, si existe y su entrada del paquete cambió desde la
	 * última carga, le pone el título y la descripción del paquete (las ediciones hechas después en
	 * la aplicación se respetan mientras el paquete no cambie).
	 */
	private void tema(Oposicion o, long opo, int i, Tema t, Map<String, Long> idTema, Recuento recuento) {
		int orden = i + 1;
		String clave = o.clave() + "#" + i;
		String huella = Tokens.hash(json.writeValueAsString(t));
		Optional<FilaTema> actual = jdbc.sql("SELECT id, titulo, descripcion, version FROM tema"
				+ " WHERE oposicion_id = ? AND orden = ? AND eliminado = 0 ORDER BY id LIMIT 1").params(opo, orden)
				.query((rs, n) -> new FilaTema(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getLong(4))).optional();
		if (actual.isEmpty()) {
			long id = temas.crear(new TemaPeticion(opo, t.titulo(), t.descripcion(), orden, null)).id();
			recuento.creados++;
			idTema.put(clave, id);
			guardarClave(TEMA, clave, id, huella);
			return;
		}
		FilaTema fila = actual.get();
		idTema.put(clave, fila.id());
		if (registro(TEMA, clave).filter(r -> r.id() == fila.id() && r.huella().equals(huella)).isPresent()) {
			return;
		}
		if (temaDistinto(fila.titulo(), fila.descripcion(), t)) {
			temas.modificar(fila.id(), new TemaPeticion(opo, t.titulo(), t.descripcion(), orden, fila.version()));
			recuento.actualizadas++;
		}
		guardarClave(TEMA, clave, fila.id(), huella);
	}

	private record FilaTema(long id, String titulo, String descripcion, long version) {
	}

	/**
	 * @param titulo      título del tema en la base de datos
	 * @param descripcion descripción en la base de datos
	 * @param t           tema del paquete
	 * @return si aplicar el tema del paquete lo cambiaría
	 */
	static boolean temaDistinto(String titulo, String descripcion, Tema t) {
		return !t.titulo().strip().equals(titulo) || !Objects.equals(Textos.limpiar(t.descripcion()), descripcion);
	}

	/**
	 * @param tipo  tipo de elemento
	 * @param clave clave del paquete
	 * @param id    elemento en la base de datos
	 * @param valor entrada del paquete
	 * @return si la entrada es la misma que se aplicó la última vez a ese elemento
	 */
	boolean yaAplicada(String tipo, String clave, long id, Object valor) {
		String huella = Tokens.hash(json.writeValueAsString(valor));
		return registro(tipo, clave).filter(r -> r.id() == id && r.huella().equals(huella)).isPresent();
	}

	/**
	 * @param actual convocatoria de la base de datos
	 * @param c      convocatoria del paquete
	 * @return si aplicar la convocatoria del paquete cambiaría sus datos o enlaces
	 */
	boolean datosDistintos(ConvocatoriaDto actual, Convocatoria c) {
		return !Objects.equals(actual.fechaConvocatoria(), c.fecha())
				|| !Objects.equals(actual.enlaceBoe(), Textos.limpiar(c.enlaceBoe()))
				|| !Objects.equals(actual.plazasConvocadas(), c.plazas())
				|| !Objects.equals(actual.plazasDiscapacidad(), c.plazasDiscapacidad())
				|| actual.promocionInterna() != Boolean.TRUE.equals(c.promocionInterna())
				|| !Objects.equals(actual.inicioSolicitud(), c.inicioSolicitud())
				|| !Objects.equals(actual.finSolicitud(), c.finSolicitud())
				|| !actual.enlaces().stream().map(e -> List.of(e.titulo(), e.url(), e.tipo())).toList()
						.equals(lista(c.enlaces()).stream().map(e -> List.of(e.titulo().strip(), e.url().strip(), e.tipo())).toList())
				|| !actual.datos().stream().map(d -> List.of(d.tipo(), d.valor())).toList()
						.equals(lista(c.datos()).stream().map(d -> List.of(d.tipo(), d.valor().strip())).toList())
				|| !programaActual(jdbc, actual.id()).equals(lista(c.programa()).stream()
						.map(t -> new TemaPrograma(Textos.limpiar(t.bloque()), t.numero().strip(), t.titulo().strip(),
								lista(t.temas()).stream().sorted().toList()))
						.toList());
	}

	/**
	 * @param jdbc acceso a la base de datos
	 * @param conv convocatoria
	 * @return su programa oficial con los temas que cubre cada punto como índices del temario base
	 */
	static List<TemaPrograma> programaActual(JdbcClient jdbc, long conv) {
		Map<Long, List<Integer>> temasPorPunto = new HashMap<>();
		jdbc.sql("""
				SELECT pt.convocatoria_programa_id, t.orden - 1 FROM convocatoria_programa_tema pt
				  JOIN convocatoria_programa p ON p.id = pt.convocatoria_programa_id JOIN tema t ON t.id = pt.tema_id
				 WHERE p.convocatoria_id = ? ORDER BY t.orden""").param(conv)
				.query((rs, n) -> Map.entry(rs.getLong(1), rs.getInt(2))).list()
				.forEach(e -> temasPorPunto.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(e.getValue()));
		return jdbc.sql("SELECT id, bloque, numero, titulo FROM convocatoria_programa WHERE convocatoria_id = ? ORDER BY orden, id")
				.param(conv).query((rs, n) -> new TemaPrograma(rs.getString(2), rs.getString(3), rs.getString(4),
						temasPorPunto.getOrDefault(rs.getLong(1), List.of())))
				.list();
	}

	/**
	 * @param conv    convocatoria de la base de datos
	 * @param indices índices de sus temas en el temario base del paquete, en orden
	 * @return si su temario no es ese (por posición en el temario base y numerado de 1 en 1)
	 */
	boolean temarioDistinto(long conv, List<Integer> indices) {
		List<List<Integer>> actual = jdbc.sql("""
				SELECT ct.numero_orden, t.orden FROM convocatoria_tema ct JOIN tema t ON t.id = ct.tema_id
				 WHERE ct.convocatoria_id = ? ORDER BY ct.numero_orden, ct.id""").param(conv)
				.query((rs, n) -> List.of(rs.getInt(1), rs.getInt(2))).list();
		List<List<Integer>> esperado = IntStream.range(0, indices.size()).mapToObj(n -> List.of(n + 1, indices.get(n) + 1)).toList();
		return !actual.equals(esperado);
	}

	/**
	 * @param opo    oposición
	 * @param titulo título de la convocatoria
	 * @return convocatoria no borrada con ese título
	 */
	Optional<Long> idConvocatoria(long opo, String titulo) {
		return id("SELECT id FROM convocatoria WHERE oposicion_id = ? AND titulo = ? AND eliminado = 0 ORDER BY id LIMIT 1",
				opo, titulo);
	}

	/**
	 * @param oposicion clave de la oposición en el paquete
	 * @param titulo    título de la convocatoria
	 * @return clave de la convocatoria en {@code clave_contenido}
	 */
	static String claveConvocatoria(String oposicion, String titulo) {
		return oposicion + "|" + titulo;
	}

	/**
	 * Crea la convocatoria que falte (por título dentro de su oposición) con su temario o, si existe
	 * y su entrada cambió desde la última carga, la pone al día (datos, enlaces y temario). No
	 * vuelve a crear una convocatoria del paquete que se haya borrado en la aplicación.
	 */
	private void convocatoria(Oposicion o, long opo, Convocatoria c, Map<String, Long> idTema, Recuento recuento) {
		String clave = claveConvocatoria(o.clave(), c.titulo());
		String huella = Tokens.hash(json.writeValueAsString(c));
		int temario = o.temario() == null ? 0 : o.temario().size();
		List<Integer> indices = c.indicesTemas(temario);
		List<TemaNumerado> numerados = IntStream.range(0, indices.size())
				.mapToObj(n -> new TemaNumerado(idTema.get(o.clave() + "#" + indices.get(n)), n + 1)).toList();
		boolean interna = Boolean.TRUE.equals(c.promocionInterna());
		Optional<Registro> registro = registro(CONVOCATORIA, clave);
		Optional<Long> existente = idConvocatoria(opo, c.titulo());
		if (existente.isEmpty()) {
			if (registro.isPresent()) {
				LOG.info("Paquete de contenido: la convocatoria «{}» de {} se borró; no se vuelve a crear", c.titulo(), o.clave());
				return;
			}
			long conv = convocatorias.crear(new ConvocatoriaPeticion(opo, c.titulo(), c.fecha(), c.enlaceBoe(),
					c.plazas(), c.plazasDiscapacidad(), interna, c.inicioSolicitud(), c.finSolicitud(), c.enlaces(), c.datos(),
					programa(o, c, idTema), null)).id();
			temas.fijarTemarioConvocatoria(conv, numerados);
			recuento.creados++;
			guardarClave(CONVOCATORIA, clave, conv, huella);
			return;
		}
		long conv = existente.get();
		if (registro.filter(r -> r.id() == conv && r.huella().equals(huella)).isPresent()) {
			return;
		}
		ConvocatoriaDto actual = convocatorias.obtener(conv, false);
		boolean cambia = datosDistintos(actual, c);
		if (cambia) {
			convocatorias.modificar(conv, new ConvocatoriaPeticion(opo, c.titulo(), c.fecha(), c.enlaceBoe(), c.plazas(),
					c.plazasDiscapacidad(), interna, c.inicioSolicitud(), c.finSolicitud(), c.enlaces(), c.datos(),
					programa(o, c, idTema), actual.version()));
		}
		if (temarioDistinto(conv, indices)) {
			temas.fijarTemarioConvocatoria(conv, numerados);
			cambia = true;
		}
		recuento.actualizadas += cambia ? 1 : 0;
		guardarClave(CONVOCATORIA, clave, conv, huella);
	}

	/** Programa oficial del paquete con los índices del temario base convertidos en ids de tema. */
	private static List<PuntoPrograma> programa(Oposicion o, Convocatoria c, Map<String, Long> idTema) {
		return lista(c.programa()).stream().map(t -> new PuntoPrograma(t.bloque(), t.numero(), t.titulo(),
				lista(t.temas()).stream().map(i -> idTema.get(o.clave() + "#" + i)).filter(Objects::nonNull).toList()))
				.toList();
	}

	private static <T> List<T> lista(List<T> valores) {
		return valores == null ? List.of() : valores;
	}

	/**
	 * Aplica una pregunta del paquete por su clave estable:
	 * <ul>
	 * <li>clave conocida y entrada sin cambios (misma huella): nada;</li>
	 * <li>clave conocida y entrada cambiada: se modifica la misma pregunta con el servicio normal
	 * (versión nueva si cambia el contenido, metadatos si no; auditado). Las eliminadas y las
	 * retiradas por moderación no se tocan;</li>
	 * <li>clave nueva: se adopta la pregunta del sistema con el mismo contenido que aún no tenga
	 * clave (las cargadas antes de existir las claves) o, si no hay, se crea.</li>
	 * </ul>
	 */
	private Resultado pregunta(Pregunta p, Referencias refs, ReglasPaquete reglas, Recuento recuento) {
		List<String> problemas = reglas.problemas(p);
		if (!problemas.isEmpty()) {
			recuento.error("Pregunta " + p.clave(), String.join(" ", problemas));
			return new Resultado(null, Cambio.ERROR);
		}
		try {
			return aplicarPregunta(p, refs);
		} catch (ErrorNegocio e) {
			recuento.error("Pregunta " + p.clave(), e.getMessage());
			return new Resultado(null, Cambio.ERROR);
		} catch (RuntimeException e) {
			LOG.error("Error inesperado aplicando la pregunta {} del paquete", p.clave(), e);
			recuento.error("Pregunta " + p.clave(), "Error inesperado al guardar la pregunta.");
			return new Resultado(null, Cambio.ERROR);
		}
	}

	private Resultado aplicarPregunta(Pregunta p, Referencias refs) {
		String huella = huella(p);
		Optional<Registro> registro = Optional.ofNullable(refs.claves().get(p.clave()));
		if (registro.isEmpty()) {
			Optional<Long> adoptable = refs.hayAdoptables() ? adoptable(p) : Optional.empty();
			if (adoptable.isEmpty()) {
				long id = preguntas.crear(peticion(p, refs, null)).id();
				registrar(refs, p.clave(), id, huella);
				return new Resultado(id, Cambio.NUEVA);
			}
			// Huella vacía: la pregunta adoptada se pone al día con el paquete a continuación
			registro = Optional.of(new Registro(adoptable.get(), ""));
			registrar(refs, p.clave(), adoptable.get(), "");
		}
		long id = registro.get().id();
		if (registro.get().huella().equals(huella)) {
			return new Resultado(id, Cambio.IGUAL);
		}
		Optional<Estado> estado = jdbc.sql("SELECT version, estado_id FROM pregunta WHERE id = ? AND eliminado = 0")
				.param(id).query((rs, n) -> new Estado(rs.getLong(1), rs.getLong(2))).optional();
		if (estado.isEmpty() || estado.get().estadoId() == EstadoPregunta.RETIRADA.id()) {
			LOG.info("Paquete de contenido: la pregunta {} ({}) está eliminada o retirada; no se actualiza", id, p.clave());
			registrar(refs, p.clave(), id, huella);
			return new Resultado(id, Cambio.IGUAL);
		}
		long version = preguntas.modificar(id, peticion(p, refs, estado.get().version())).version();
		registrar(refs, p.clave(), id, huella);
		// El servicio no toca nada si la pregunta ya coincide con el paquete (p. ej. al adoptarla)
		return new Resultado(id, version == estado.get().version() ? Cambio.IGUAL : Cambio.ACTUALIZADA);
	}

	/**
	 * @param p pregunta del paquete
	 * @return SHA-256 de la entrada tal como está en el paquete
	 */
	String huella(Pregunta p) {
		return Tokens.hash(json.writeValueAsString(p));
	}


	Optional<Registro> registro(String tipo, String clave) {
		return jdbc.sql("SELECT entidad_id, huella FROM clave_contenido WHERE tipo = ? AND clave = ?")
				.params(tipo, clave).query((rs, n) -> new Registro(rs.getLong(1), rs.getString(2))).optional();
	}

	/**
	 * @param p pregunta del paquete
	 * @return pregunta del sistema con el mismo contenido y todavía sin clave
	 */
	Optional<Long> adoptable(Pregunta p) {
		return id("""
				SELECT p.id FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
				 WHERE v.hash_normalizado = ? AND p.eliminado = 0 AND p.autor_id = 1
				   AND NOT EXISTS (SELECT 1 FROM clave_contenido k WHERE k.tipo = 'PREGUNTA' AND k.entidad_id = p.id)
				 ORDER BY p.id LIMIT 1""", NormalizadorPregunta.hash(p.enunciado(), p.opciones()));
	}

	/** Guarda la clave de una pregunta y la anota en el índice de la carga en curso. */
	private void registrar(Referencias refs, String clave, long id, String huella) {
		guardarClave(PREGUNTA, clave, id, huella);
		refs.claves().put(clave, new Registro(id, huella));
	}

	private void guardarClave(String tipo, String clave, long id, String huella) {
		jdbc.sql("""
				INSERT INTO clave_contenido (tipo, clave, entidad_id, huella, fecha_modificacion)
				VALUES (?, ?, ?, ?, UTC_TIMESTAMP(6)) AS n
				ON DUPLICATE KEY UPDATE entidad_id = n.entidad_id, huella = n.huella,
				                        fecha_modificacion = n.fecha_modificacion""")
				.params(tipo, clave, id, huella).update();
	}

	private static PreguntaPeticion peticion(Pregunta p, Referencias refs, Long version) {
		int correcta = p.correcta() == null ? 0 : p.correcta();
		List<OpcionPeticion> opciones = IntStream.range(0, p.opciones().size())
				.mapToObj(i -> new OpcionPeticion(p.opciones().get(i), i == correcta,
						NormalizadorPregunta.seRefiereAOtras(p.opciones().get(i))))
				.toList();
		List<FundamentoPeticion> fundamentos = p.norma() == null ? List.of()
				: List.of(new FundamentoPeticion(refs.normas().get(p.norma()), p.articulo(), p.url()));
		Set<Long> cats = new LinkedHashSet<>();
		p.categorias().forEach(n -> cats.add(refs.categorias().get(n)));
		return new PreguntaPeticion(p.tipo(), p.enunciado(), p.explicacion(), opciones, cats,
				temasDe(p.temas(), refs.temas(), ReglasPaquete.MAXIMO_TEMAS_POR_PREGUNTA), p.origen(), p.detalleOrigen(),
				fundamentos, true, version, Boolean.TRUE.equals(p.soloEnExamen()), null, null);
	}

	/**
	 * Aplica las preguntas del examen (también si el examen ya existe, para que lleguen sus
	 * correcciones) y crea el examen si aún no está en la convocatoria de su oposición.
	 */
	private int examen(Examen e, Oposicion o, Referencias refs, ReglasPaquete reglas, Recuento recuento) {
		Optional<Convocatoria> convocatoria = o == null ? Optional.empty() : o.convocatoria(e.convocatoria());
		if (convocatoria.isEmpty()) {
			recuento.error("Examen «" + e.titulo() + "»", "Su oposición o su convocatoria no está en el paquete.");
			return 0;
		}
		Optional<Long> conv = id("SELECT c.id FROM convocatoria c JOIN oposicion o ON o.id = c.oposicion_id"
				+ " WHERE o.titulo = ? AND c.titulo = ? AND o.eliminado = 0 AND c.eliminado = 0 LIMIT 1",
				o.titulo(), convocatoria.get().titulo());
		if (conv.isEmpty()) {
			recuento.error("Examen «" + e.titulo() + "»", "No existe la convocatoria «" + convocatoria.get().titulo() + "».");
			return 0;
		}
		List<PreguntaAsignada> asignadas = new ArrayList<>();
		boolean completo = true;
		for (int s = 0; s < e.secciones().size(); s++) {
			for (PreguntaNumerada pn : e.secciones().get(s).preguntas()) {
				Resultado r = pregunta(pn.pregunta(), refs, reglas, recuento);
				recuento.contar(r.cambio());
				if (r.id() == null) {
					completo = false;
				} else {
					asignadas.add(new PreguntaAsignada(r.id(), s + 1, pn.numeroOriginal()));
				}
			}
		}
		for (Pregunta r : e.reservas()) {
			recuento.contar(pregunta(r, refs, reglas, recuento).cambio());
		}
		Optional<Long> existente = id("SELECT id FROM examen_oficial WHERE convocatoria_id = ? AND titulo = ? AND eliminado = 0",
				conv.get(), e.titulo());
		if (existente.isPresent()) {
			// El examen no se vuelve a crear, pero el enunciado y la puntuación de sus secciones sí se ponen al día
			List<PuntuacionSeccion> puntuacion = IntStream.range(0, e.secciones().size())
					.mapToObj(n -> new PuntuacionSeccion(n + 1, e.secciones().get(n).enunciado(), e.secciones().get(n).puntosAcierto(),
							e.secciones().get(n).puntosFallo(), e.secciones().get(n).puntosBlanco(),
							e.secciones().get(n).notaMinima()))
					.toList();
			if (examenes.fijarPuntuacionSecciones(existente.get(), e.notaMinima(), puntuacion)) {
				recuento.actualizadas++;
			}
			return 0;
		}
		if (!completo) {
			recuento.error("Examen «" + e.titulo() + "»", "No se crea porque alguna de sus preguntas tiene errores.");
			return 0;
		}
		List<SeccionPeticion> secciones = e.secciones().stream()
				.map(s -> new SeccionPeticion(s.titulo(), s.enunciado(), "TEST", s.obligatorio(), s.puntosAcierto(),
						s.puntosFallo(), s.puntosBlanco(), s.notaMinima())).toList();
		ExamenOficialDto creado = examenes.crear(new ExamenOficialPeticion(conv.get(), e.titulo(), e.descripcion(),
				e.tipo(), e.fecha(), e.duracionMinutos(), e.puntosAcierto(), e.puntosFallo(), e.puntosBlanco(),
				e.notaMinima(), e.supuestosAResolver(), false, e.enlaceCuestionario(), e.enlacePlantilla(), true, secciones, null));
		examenes.asignarPreguntas(creado.resumen().id(), new AsignacionPreguntas(asignadas, creado.version()));
		return 1;
	}

	/** Crea la plantilla pública (si no hay ya una del usuario sistema con ese título). */
	private int plantilla(Plantilla p, Referencias refs, Map<String, Long> idOposicion) {
		if (id("SELECT id FROM plantilla_examen WHERE titulo = ? AND autor_id = 1 AND eliminado = 0", p.titulo()).isPresent()) {
			return 0;
		}
		List<ReglaPeticion> reglas = p.reglas().stream().map(r -> new ReglaPeticion(
				r.categoria() == null ? null : refs.categorias().get(r.categoria()),
				r.tema() == null ? null : refs.temas().get(r.tema().get(0) + "#" + ((Number) r.tema().get(1)).intValue()),
				r.oposicion() == null ? null : idOposicion.get(r.oposicion()),
				r.numPreguntas())).toList();
		plantillas.crear(new PlantillaPeticion(p.titulo(), p.descripcion(), "PUBLICA", true, null, reglas,
				p.duracionMinutos(), p.puntosAcierto(), p.puntosFallo(), p.puntosBlanco(), null, null));
		return 1;
	}

	/** Referencias {@code [claveOposicion, índiceDelTema]} del paquete a ids de tema. */
	private static Set<Long> temasDe(List<List<Object>> refs, Map<String, Long> idTema, int maximo) {
		Set<Long> ids = new LinkedHashSet<>();
		for (List<Object> r : refs == null ? List.<List<Object>>of() : refs) {
			Long id = idTema.get(r.get(0) + "#" + ((Number) r.get(1)).intValue());
			if (id != null && ids.size() < maximo) {
				ids.add(id);
			}
		}
		return ids;
	}

	private Optional<Long> id(String sql, Object... parametros) {
		return jdbc.sql(sql).params(parametros).query(Long.class).optional();
	}
}
