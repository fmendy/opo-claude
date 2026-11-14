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
import es.oposiciones.comun.seguridad.Tokens;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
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
 * identificador del BOE, categorías por nombre, exámenes por convocatoria y título y plantillas
 * por título), así que también completa una base de datos que ya tenga datos. Cada pregunta
 * lleva una clave estable ({@code clave_contenido}): si su entrada del fichero cambia, se
 * modifica la misma pregunta (versión nueva si cambia el contenido) en lugar de crear otra, y si
 * no cambia no se toca. Usa los servicios normales: pasa por todas las validaciones y queda
 * auditado con origen SISTEMA.</p>
 *
 * <p>Incluye también la oposición al Cuerpo Técnico de Hacienda (convocatoria de la AEAT de 2025,
 * BOE-A-2025-27149) con su programa completo, sus preguntas propias de Derecho civil, mercantil,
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
	record Pregunta(String clave, String tipo, String enunciado, List<String> opciones, Integer correcta,
			String explicacion, String norma, String articulo, String url, String origen, String detalleOrigen,
			List<String> categorias, List<List<Object>> temas, Boolean soloEnExamen) {
	}

	/** Lo que hizo una carga: elementos creados y preguntas actualizadas por su clave. */
	record Resumen(int creados, int actualizadas) {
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
		aplicar(leer());
	}

	/**
	 * Carga el contenido como administrador del sistema, con origen SISTEMA.
	 *
	 * @param datos contenido (normalmente el fichero; las pruebas pasan variantes)
	 * @return lo creado y lo actualizado
	 */
	Resumen aplicar(Datos datos) {
		Recuento recuento = new Recuento();
		comoSistemaAdministrador(() -> ContextoAuditoria.ejecutar(OrigenCambio.SISTEMA, "Datos de demostración", () -> {
			cargar(datos, recuento);
			return null;
		}));
		if (recuento.creados > 0 || recuento.actualizadas > 0) {
			LOG.info("Datos de demostración: {} elementos nuevos y {} preguntas actualizadas ({} oposiciones y {}"
					+ " preguntas en el fichero)", recuento.creados, recuento.actualizadas, datos.oposiciones().size(),
					datos.preguntas().size());
		}
		return new Resumen(recuento.creados, recuento.actualizadas);
	}

	/** @return el fichero, con sus claves comprobadas */
	Datos leer() {
		Datos datos;
		try (InputStream entrada = new ClassPathResource("demo/datos-demostracion.json").getInputStream()) {
			datos = json.readValue(entrada, Datos.class);
		} catch (IOException e) {
			throw new UncheckedIOException("No se puede leer demo/datos-demostracion.json", e);
		}
		comprobarClaves(datos);
		return datos;
	}

	/**
	 * Cada pregunta (del banco, de un examen o de reserva) tiene clave; si una clave se repite, la
	 * entrada es idéntica (es la misma pregunta usada en dos sitios), y dos claves distintas no
	 * tienen el mismo contenido (serían la misma pregunta en la base de datos).
	 */
	static void comprobarClaves(Datos datos) {
		Map<String, Pregunta> porClave = new HashMap<>();
		Map<String, String> clavePorHash = new HashMap<>();
		for (Pregunta p : todas(datos)) {
			if (p.clave() == null || p.clave().isBlank()) {
				throw new IllegalStateException("Pregunta sin clave en el contenido inicial: " + p.enunciado());
			}
			Pregunta anterior = porClave.putIfAbsent(p.clave(), p);
			if (anterior != null && !anterior.equals(p)) {
				throw new IllegalStateException("La clave " + p.clave() + " tiene dos preguntas distintas");
			}
			String otra = clavePorHash.putIfAbsent(NormalizadorPregunta.hash(p.enunciado(), p.opciones()), p.clave());
			if (otra != null && !otra.equals(p.clave())) {
				throw new IllegalStateException("Las claves " + otra + " y " + p.clave() + " tienen el mismo contenido");
			}
		}
	}

	private static List<Pregunta> todas(Datos datos) {
		List<Pregunta> todas = new ArrayList<>(datos.preguntas());
		for (Examen e : datos.examenes() == null ? List.<Examen>of() : datos.examenes()) {
			e.secciones().forEach(s -> s.preguntas().forEach(pn -> todas.add(pn.pregunta())));
			todas.addAll(e.reservas() == null ? List.of() : e.reservas());
		}
		return todas;
	}

	/** Contadores de una carga. */
	private static final class Recuento {
		private int creados;
		private int actualizadas;

		private void contar(Cambio cambio) {
			if (cambio == Cambio.NUEVA) {
				creados++;
			} else if (cambio == Cambio.ACTUALIZADA) {
				actualizadas++;
			}
		}
	}

	private void cargar(Datos datos, Recuento recuento) {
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
			recuento.contar(pregunta(p, refs).cambio());
		}

		Map<String, Oposicion> porClave = new HashMap<>();
		datos.oposiciones().forEach(o -> porClave.put(o.clave(), o));
		for (Examen e : datos.examenes() == null ? List.<Examen>of() : datos.examenes()) {
			creadas += examen(e, porClave.get(e.oposicion()), refs, recuento);
		}

		Map<String, Long> idOposicion = new HashMap<>();
		datos.oposiciones().forEach(o -> idOposicion.put(o.clave(),
				id("SELECT id FROM oposicion WHERE titulo = ? AND eliminado = 0", o.titulo()).orElseThrow()));
		for (Plantilla p : datos.plantillas() == null ? List.<Plantilla>of() : datos.plantillas()) {
			creadas += plantilla(p, refs, idOposicion);
		}
		recuento.creados += creadas;
	}

	/** Ids de normas (por clave), categorías (por nombre) y temas ({@code clave#índice}). */
	private record Referencias(Map<String, Long> normas, Map<String, Long> categorias, Map<String, Long> temas) {
	}

	/** Qué le pasó a una pregunta del fichero en esta carga. */
	enum Cambio {
		NUEVA, ACTUALIZADA, IGUAL
	}

	private record Resultado(long id, Cambio cambio) {
	}

	private record Registro(long id, String huella) {
	}

	private record Estado(long version, long estadoId) {
	}

	/**
	 * Aplica una pregunta del fichero por su clave estable:
	 * <ul>
	 * <li>clave conocida y entrada sin cambios (misma huella): nada;</li>
	 * <li>clave conocida y entrada cambiada: se modifica la misma pregunta con el servicio normal
	 * (versión nueva si cambia el contenido, metadatos si no; auditado). Las eliminadas y las
	 * retiradas por moderación no se tocan;</li>
	 * <li>clave nueva: se adopta la pregunta del sistema con el mismo contenido que aún no tenga
	 * clave (las cargadas antes de existir las claves) o, si no hay, se crea.</li>
	 * </ul>
	 */
	private Resultado pregunta(Pregunta p, Referencias refs) {
		String huella = Tokens.hash(json.writeValueAsString(p));
		Optional<Registro> registro = jdbc.sql("SELECT entidad_id, huella FROM clave_contenido WHERE tipo = 'PREGUNTA'"
				+ " AND clave = ?").param(p.clave())
				.query((rs, n) -> new Registro(rs.getLong(1), rs.getString(2))).optional();
		if (registro.isEmpty()) {
			Optional<Long> adoptable = id("""
					SELECT p.id FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
					 WHERE v.hash_normalizado = ? AND p.eliminado = 0 AND p.autor_id = 1
					   AND NOT EXISTS (SELECT 1 FROM clave_contenido k WHERE k.tipo = 'PREGUNTA' AND k.entidad_id = p.id)
					 ORDER BY p.id LIMIT 1""", NormalizadorPregunta.hash(p.enunciado(), p.opciones()));
			if (adoptable.isEmpty()) {
				long id = preguntas.crear(peticion(p, refs, null)).id();
				guardarClave(p.clave(), id, huella);
				return new Resultado(id, Cambio.NUEVA);
			}
			// Huella vacía: la pregunta adoptada se pone al día con el fichero a continuación
			registro = Optional.of(new Registro(adoptable.get(), ""));
			guardarClave(p.clave(), adoptable.get(), "");
		}
		long id = registro.get().id();
		if (registro.get().huella().equals(huella)) {
			return new Resultado(id, Cambio.IGUAL);
		}
		Optional<Estado> estado = jdbc.sql("SELECT version, estado_id FROM pregunta WHERE id = ? AND eliminado = 0")
				.param(id).query((rs, n) -> new Estado(rs.getLong(1), rs.getLong(2))).optional();
		if (estado.isEmpty() || estado.get().estadoId() == EstadoPregunta.RETIRADA.id()) {
			LOG.info("Contenido inicial: la pregunta {} ({}) está eliminada o retirada; no se actualiza", id, p.clave());
			guardarClave(p.clave(), id, huella);
			return new Resultado(id, Cambio.IGUAL);
		}
		long version = preguntas.modificar(id, peticion(p, refs, estado.get().version())).version();
		guardarClave(p.clave(), id, huella);
		// El servicio no toca nada si la pregunta ya coincide con el fichero (p. ej. al adoptarla)
		return new Resultado(id, version == estado.get().version() ? Cambio.IGUAL : Cambio.ACTUALIZADA);
	}

	private void guardarClave(String clave, long id, String huella) {
		jdbc.sql("""
				INSERT INTO clave_contenido (tipo, clave, entidad_id, huella, fecha_modificacion)
				VALUES ('PREGUNTA', ?, ?, ?, UTC_TIMESTAMP(6)) AS n
				ON DUPLICATE KEY UPDATE entidad_id = n.entidad_id, huella = n.huella,
				                        fecha_modificacion = n.fecha_modificacion""")
				.params(clave, id, huella).update();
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
				temasDe(p.temas(), refs.temas(), MAXIMO_TEMAS_POR_PREGUNTA), p.origen(), p.detalleOrigen(), fundamentos,
				true, version, Boolean.TRUE.equals(p.soloEnExamen()), null, null);
	}

	/**
	 * Aplica las preguntas del examen (también si el examen ya existe, para que lleguen sus
	 * correcciones) y crea el examen si aún no está en la convocatoria del fichero.
	 */
	private int examen(Examen e, Oposicion o, Referencias refs, Recuento recuento) {
		Optional<Long> conv = id("SELECT c.id FROM convocatoria c JOIN oposicion o ON o.id = c.oposicion_id"
				+ " WHERE o.titulo = ? AND c.titulo = ? AND o.eliminado = 0 AND c.eliminado = 0 LIMIT 1",
				o.titulo(), o.convocatoria().titulo());
		if (conv.isEmpty()) {
			return 0;
		}
		List<PreguntaAsignada> asignadas = new ArrayList<>();
		for (int s = 0; s < e.secciones().size(); s++) {
			for (PreguntaNumerada pn : e.secciones().get(s).preguntas()) {
				Resultado r = pregunta(pn.pregunta(), refs);
				recuento.contar(r.cambio());
				asignadas.add(new PreguntaAsignada(r.id(), s + 1, pn.numeroOriginal()));
			}
		}
		for (Pregunta r : e.reservas() == null ? List.<Pregunta>of() : e.reservas()) {
			recuento.contar(pregunta(r, refs).cambio());
		}
		if (id("SELECT id FROM examen_oficial WHERE convocatoria_id = ? AND titulo = ? AND eliminado = 0", conv.get(),
				e.titulo()).isPresent()) {
			return 0;
		}
		int creadas = 1;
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
