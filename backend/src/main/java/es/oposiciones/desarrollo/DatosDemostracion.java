package es.oposiciones.desarrollo;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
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
import es.oposiciones.examen.ExamenDtos.SeccionPeticion;
import es.oposiciones.examen.PlantillaDtos.PlantillaPeticion;
import es.oposiciones.examen.PlantillaDtos.ReglaPeticion;
import es.oposiciones.examen.ServicioExamenOficial;
import es.oposiciones.examen.ServicioPlantilla;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaPeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.DatoPeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.EnlacePeticion;
import es.oposiciones.oposicion.OposicionPeticion;
import es.oposiciones.oposicion.ServicioConvocatoria;
import es.oposiciones.oposicion.ServicioOposicion;
import es.oposiciones.pregunta.NormalizadorPregunta;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoPeticion;
import es.oposiciones.pregunta.PreguntaDtos.OpcionPeticion;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaPeticion;
import es.oposiciones.pregunta.ServicioPregunta;
import tools.jackson.databind.json.JsonMapper;

/**
 * <b>Solo desarrollo.</b> Carga {@code demo/datos-demostracion.json}: cinco oposiciones de la
 * Administración General del Estado con su temario oficial y la convocatoria de ingreso libre
 * de 2025 (fuente: normas específicas del INAP y BOE-A-2025-26262), las normas citadas, varias
 * categorías y unas 175 preguntas cuya respuesta se ha comprobado contra el texto consolidado
 * del BOE, con enlace al artículo exacto. Incluye además los ejercicios oficiales del INAP del
 * 23 de mayo de 2026 (Auxiliar y Administrativo, modelo A) con la plantilla definitiva de
 * respuestas: anuladas sustituidas por las de reserva y opciones en el orden del cuestionario.
 *
 * <p>Es idempotente: crea solo lo que falte (oposiciones por título, normas por su
 * identificador del BOE, categorías por nombre y preguntas por su contenido normalizado), así
 * que también completa una base de datos que ya tenga datos; los exámenes, por convocatoria y título. Usa los servicios normales: pasa
 * por todas las validaciones y queda auditado con origen SISTEMA.</p>
 *
 * <p>Incluye también la oposición al Cuerpo Técnico de Hacienda (convocatoria de la AEAT de 2025,
 * BOE-A-2025-27149) con su programa completo, 756 preguntas propias de Derecho civil, mercantil,
 * constitucional, administrativo, tributario (general y especial), Economía y Contabilidad comprobadas contra el texto consolidado del
 * BOE, sus primeros ejercicios de 11 de abril de 2026 (libre y promoción interna) con la plantilla definitiva, y plantillas públicas de
 * simulacro.</p>
 *
 * <p>Se activa con {@code opo.datos-demo.habilitado=true}: siempre en el perfil {@code dev} y, con
 * {@code OPO_DATOS_DEMO=true}, en preproducción o para cargar el contenido inicial en
 * producción.</p>
 */
@Component
@ConditionalOnBooleanProperty("opo.datos-demo.habilitado")
public class DatosDemostracion implements ApplicationRunner {

	private static final Logger LOG = LoggerFactory.getLogger(DatosDemostracion.class);
	private static final int MAXIMO_TEMAS_POR_PREGUNTA = 20;

	/** Estructura del fichero. */
	record Datos(List<Norma> normas, List<Categoria> categorias, List<Oposicion> oposiciones, List<Pregunta> preguntas,
			List<Examen> examenes, List<Plantilla> plantillas) {
	}

	/** Plantilla pública aleatoria: cada intento sortea sus preguntas según las reglas. */
	record Plantilla(String titulo, String descripcion, Integer duracionMinutos, BigDecimal puntosAcierto,
			BigDecimal puntosFallo, BigDecimal puntosBlanco, List<Regla> reglas) {
	}

	/** Exactamente uno de categoría (por nombre), tema ({@code [clave, índice]}) u oposición (por clave). */
	record Regla(String categoria, List<Object> tema, String oposicion, int numPreguntas) {
	}

	record Norma(String clave, String titulo, String boe, String url) {
	}

	record Categoria(String nombre, String descripcion, List<List<Object>> temas) {
	}

	record Oposicion(String clave, String titulo, String nivel, String descripcion, List<Tema> temario,
			Convocatoria convocatoria) {
	}

	record Tema(String bloque, int numero, String titulo, String descripcion) {
	}

	record Convocatoria(String titulo, LocalDate fecha, String enlaceBoe, Integer plazas, Integer plazasDiscapacidad,
			List<EnlacePeticion> enlaces, List<DatoPeticion> datos) {
	}

	/**
	 * Pregunta: en las de test la correcta es la de índice {@code correcta} (la primera si falta). Las
	 * del banco se barajan al mostrarlas; las de examen oficial conservan el orden del cuestionario.
	 */
	record Pregunta(String tipo, String enunciado, List<String> opciones, Integer correcta, String explicacion,
			String norma, String articulo, String url, String origen, String detalleOrigen, List<String> categorias,
			List<List<Object>> temas, Boolean soloEnExamen) {
	}

	/** Examen oficial de la convocatoria del fichero de su oposición; las reservas no usadas van al banco. */
	record Examen(String oposicion, String titulo, String descripcion, String tipo, LocalDate fecha,
			Integer duracionMinutos, BigDecimal puntosAcierto, BigDecimal puntosFallo, BigDecimal puntosBlanco,
			Integer supuestosAResolver, String enlaceCuestionario, String enlacePlantilla, List<Seccion> secciones,
			List<Pregunta> reservas) {
	}

	record Seccion(String titulo, String enunciado, Boolean obligatorio, List<PreguntaNumerada> preguntas) {
	}

	record PreguntaNumerada(String numeroOriginal, Pregunta pregunta) {
	}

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

	/**
	 * @param jdbc          consultas para saber qué existe ya
	 * @param json          lector del fichero
	 * @param oposiciones   servicio de oposiciones
	 * @param convocatorias servicio de convocatorias
	 * @param temas         servicio de temas
	 * @param categorias    servicio de categorías
	 * @param normas        servicio de normas
	 * @param preguntas     servicio de preguntas
	 * @param examenes      servicio de exámenes oficiales
	 * @param plantillas    servicio de plantillas de examen
	 */
	public DatosDemostracion(JdbcClient jdbc, JsonMapper json, ServicioOposicion oposiciones,
			ServicioConvocatoria convocatorias, ServicioTema temas, ServicioCategoria categorias, ServicioNorma normas,
			ServicioPregunta preguntas, ServicioExamenOficial examenes, ServicioPlantilla plantillas) {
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
	}

	@Override
	public void run(ApplicationArguments args) {
		Datos datos = leer();
		int[] creadas = new int[1];
		comoSistemaAdministrador(() -> ContextoAuditoria.ejecutar(OrigenCambio.SISTEMA, "Datos de demostración", () -> {
			creadas[0] = cargar(datos);
			return null;
		}));
		if (creadas[0] > 0) {
			LOG.info("Datos de demostración: {} elementos nuevos ({} oposiciones y {} preguntas en el fichero)",
					creadas[0], datos.oposiciones().size(), datos.preguntas().size());
		}
	}

	private Datos leer() {
		try (InputStream entrada = new ClassPathResource("demo/datos-demostracion.json").getInputStream()) {
			return json.readValue(entrada, Datos.class);
		} catch (IOException e) {
			throw new UncheckedIOException("No se puede leer demo/datos-demostracion.json", e);
		}
	}

	private int cargar(Datos datos) {
		int creadas = 0;
		Map<String, Long> idNorma = new HashMap<>();
		for (Norma n : datos.normas()) {
			Optional<Long> id = id("SELECT id FROM norma WHERE identificador_boe = ? AND eliminado = 0", n.boe());
			if (id.isEmpty()) {
				creadas++;
			}
			idNorma.put(n.clave(), id.orElseGet(
					() -> normas.crear(new NormaPeticion(n.titulo(), n.boe(), n.url(), true, null, null)).id()));
		}

		Map<String, Long> idTema = new HashMap<>();
		for (Oposicion o : datos.oposiciones()) {
			Optional<Long> existente = id("SELECT id FROM oposicion WHERE titulo = ? AND eliminado = 0", o.titulo());
			long opo;
			if (existente.isPresent()) {
				opo = existente.get();
			} else {
				opo = oposiciones.crear(new OposicionPeticion(o.titulo(), o.descripcion(), o.nivel(), true, null)).id();
				creadas++;
			}
			for (int i = 0; i < o.temario().size(); i++) {
				Tema t = o.temario().get(i);
				int orden = i + 1;
				long tema = id("SELECT id FROM tema WHERE oposicion_id = ? AND orden = ? AND eliminado = 0", opo, orden)
						.orElseGet(() -> temas.crear(new TemaPeticion(opo, t.titulo(), t.descripcion(), orden, null)).id());
				idTema.put(o.clave() + "#" + i, tema);
			}
			if (existente.isEmpty() && o.convocatoria() != null) {
				Convocatoria c = o.convocatoria();
				long conv = convocatorias.crear(new ConvocatoriaPeticion(opo, c.titulo(), c.fecha(), c.enlaceBoe(),
						c.plazas(), c.plazasDiscapacidad(), false, c.enlaces(), c.datos(), null)).id();
				temas.fijarTemarioConvocatoria(conv, IntStream.range(0, o.temario().size())
						.mapToObj(i -> new TemaNumerado(idTema.get(o.clave() + "#" + i), i + 1)).toList());
			}
		}

		Map<String, Long> idCategoria = new HashMap<>();
		for (Categoria c : datos.categorias()) {
			Optional<Long> id = id("SELECT id FROM categoria WHERE LOWER(nombre) = LOWER(?) AND empresa_id IS NULL"
					+ " AND eliminado = 0", c.nombre());
			if (id.isEmpty()) {
				creadas++;
			}
			idCategoria.put(c.nombre(), id.orElseGet(() -> categorias.crear(
					new CategoriaPeticion(c.nombre(), c.descripcion(), temasDe(c.temas(), idTema, 200), null)).id()));
		}

		Referencias refs = new Referencias(idNorma, idCategoria, idTema);
		for (Pregunta p : datos.preguntas()) {
			if (pregunta(p, refs).nueva()) {
				creadas++;
			}
		}

		Map<String, Oposicion> porClave = new HashMap<>();
		datos.oposiciones().forEach(o -> porClave.put(o.clave(), o));
		for (Examen e : datos.examenes() == null ? List.<Examen>of() : datos.examenes()) {
			creadas += examen(e, porClave.get(e.oposicion()), refs);
		}

		Map<String, Long> idOposicion = new HashMap<>();
		datos.oposiciones().forEach(o -> idOposicion.put(o.clave(),
				id("SELECT id FROM oposicion WHERE titulo = ? AND eliminado = 0", o.titulo()).orElseThrow()));
		for (Plantilla p : datos.plantillas() == null ? List.<Plantilla>of() : datos.plantillas()) {
			creadas += plantilla(p, refs, idOposicion);
		}
		return creadas;
	}

	/** Ids de normas (por clave), categorías (por nombre) y temas ({@code clave#índice}). */
	private record Referencias(Map<String, Long> normas, Map<String, Long> categorias, Map<String, Long> temas) {
	}

	private record Creada(long id, boolean nueva) {
	}

	/** Busca la pregunta por su contenido normalizado y, si no está, la crea. */
	private Creada pregunta(Pregunta p, Referencias refs) {
		String hash = NormalizadorPregunta.hash(p.enunciado(), p.opciones());
		Optional<Long> existente = id("SELECT p.id FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id"
				+ " WHERE v.hash_normalizado = ? AND p.eliminado = 0 LIMIT 1", hash);
		if (existente.isPresent()) {
			return new Creada(existente.get(), false);
		}
		int correcta = p.correcta() == null ? 0 : p.correcta();
		List<OpcionPeticion> opciones = IntStream.range(0, p.opciones().size())
				.mapToObj(i -> new OpcionPeticion(p.opciones().get(i), i == correcta,
						NormalizadorPregunta.seRefiereAOtras(p.opciones().get(i))))
				.toList();
		List<FundamentoPeticion> fundamentos = p.norma() == null ? List.of()
				: List.of(new FundamentoPeticion(refs.normas().get(p.norma()), p.articulo(), p.url()));
		Set<Long> cats = new LinkedHashSet<>();
		p.categorias().forEach(n -> cats.add(refs.categorias().get(n)));
		long id = preguntas.crear(new PreguntaPeticion(p.tipo(), p.enunciado(), p.explicacion(), opciones, cats,
				temasDe(p.temas(), refs.temas(), MAXIMO_TEMAS_POR_PREGUNTA), p.origen(), p.detalleOrigen(), fundamentos,
				true, null, p.soloEnExamen(), null, null)).id();
		return new Creada(id, true);
	}

	/** Crea el examen (si no existe ya en la convocatoria del fichero) con sus preguntas en orden. */
	private int examen(Examen e, Oposicion o, Referencias refs) {
		Optional<Long> conv = id("SELECT c.id FROM convocatoria c JOIN oposicion o ON o.id = c.oposicion_id"
				+ " WHERE o.titulo = ? AND c.titulo = ? AND o.eliminado = 0 AND c.eliminado = 0 LIMIT 1",
				o.titulo(), o.convocatoria().titulo());
		if (conv.isEmpty() || id("SELECT id FROM examen_oficial WHERE convocatoria_id = ? AND titulo = ?"
				+ " AND eliminado = 0", conv.get(), e.titulo()).isPresent()) {
			return 0;
		}
		int creadas = 1;
		List<PreguntaAsignada> asignadas = new ArrayList<>();
		for (int s = 0; s < e.secciones().size(); s++) {
			for (PreguntaNumerada pn : e.secciones().get(s).preguntas()) {
				Creada c = pregunta(pn.pregunta(), refs);
				creadas += c.nueva() ? 1 : 0;
				asignadas.add(new PreguntaAsignada(c.id(), s + 1, pn.numeroOriginal()));
			}
		}
		for (Pregunta r : e.reservas()) {
			creadas += pregunta(r, refs).nueva() ? 1 : 0;
		}
		List<SeccionPeticion> secciones = e.secciones().stream()
				.map(s -> new SeccionPeticion(s.titulo(), s.enunciado(), "TEST", s.obligatorio())).toList();
		ExamenOficialDto creado = examenes.crear(new ExamenOficialPeticion(conv.get(), e.titulo(), e.descripcion(),
				e.tipo(), e.fecha(), e.duracionMinutos(), e.puntosAcierto(), e.puntosFallo(), e.puntosBlanco(),
				e.supuestosAResolver(), false, e.enlaceCuestionario(), e.enlacePlantilla(), true, secciones, null));
		examenes.asignarPreguntas(creado.resumen().id(), new AsignacionPreguntas(asignadas, creado.version()));
		return creadas;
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

	/** Referencias {@code [claveOposicion, índiceDelTema]} del fichero a ids de tema. */
	private static Set<Long> temasDe(List<List<Object>> refs, Map<String, Long> idTema, int maximo) {
		Set<Long> ids = new LinkedHashSet<>();
		for (List<Object> r : refs) {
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

	/** Ejecuta con una identidad de administrador del usuario sistema (id 1), sin JWT real. */
	private static void comoSistemaAdministrador(Runnable accion) {
		Jwt jwt = Jwt.withTokenValue("datos-demo").header("alg", "none").subject("1")
				.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
		SecurityContextHolder.getContext().setAuthentication(
				new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
		try {
			accion.run();
		} finally {
			SecurityContextHolder.clearContext();
		}
	}
}
