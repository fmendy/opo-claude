package es.oposiciones.desarrollo;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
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
 * del BOE, con enlace al artículo exacto.
 *
 * <p>Es idempotente: crea solo lo que falte (oposiciones por título, normas por su
 * identificador del BOE, categorías por nombre y preguntas por su contenido normalizado), así
 * que también completa una base de datos que ya tenga datos. Usa los servicios normales: pasa
 * por todas las validaciones y queda auditado con origen SISTEMA.</p>
 *
 * <p>Se activa con {@code opo.datos-demo.habilitado=true} (perfil {@code dev}).</p>
 */
@Component
@ConditionalOnBooleanProperty("opo.datos-demo.habilitado")
public class DatosDemostracion implements ApplicationRunner {

	private static final Logger LOG = LoggerFactory.getLogger(DatosDemostracion.class);
	private static final int MAXIMO_TEMAS_POR_PREGUNTA = 20;

	/** Estructura del fichero. */
	record Datos(List<Norma> normas, List<Categoria> categorias, List<Oposicion> oposiciones, List<Pregunta> preguntas) {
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

	/** Pregunta: en las de test la primera opción es la correcta (se barajan al mostrarlas). */
	record Pregunta(String tipo, String enunciado, List<String> opciones, String explicacion, String norma,
			String articulo, String url, String origen, String detalleOrigen, List<String> categorias,
			List<List<Object>> temas) {
	}

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final ServicioOposicion oposiciones;
	private final ServicioConvocatoria convocatorias;
	private final ServicioTema temas;
	private final ServicioCategoria categorias;
	private final ServicioNorma normas;
	private final ServicioPregunta preguntas;

	/**
	 * @param jdbc          consultas para saber qué existe ya
	 * @param json          lector del fichero
	 * @param oposiciones   servicio de oposiciones
	 * @param convocatorias servicio de convocatorias
	 * @param temas         servicio de temas
	 * @param categorias    servicio de categorías
	 * @param normas        servicio de normas
	 * @param preguntas     servicio de preguntas
	 */
	public DatosDemostracion(JdbcClient jdbc, JsonMapper json, ServicioOposicion oposiciones,
			ServicioConvocatoria convocatorias, ServicioTema temas, ServicioCategoria categorias, ServicioNorma normas,
			ServicioPregunta preguntas) {
		this.jdbc = jdbc;
		this.json = json;
		this.oposiciones = oposiciones;
		this.convocatorias = convocatorias;
		this.temas = temas;
		this.categorias = categorias;
		this.normas = normas;
		this.preguntas = preguntas;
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

		for (Pregunta p : datos.preguntas()) {
			String hash = NormalizadorPregunta.hash(p.enunciado(), p.opciones());
			if (id("SELECT p.id FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id"
					+ " WHERE v.hash_normalizado = ? AND p.eliminado = 0 LIMIT 1", hash).isPresent()) {
				continue;
			}
			List<OpcionPeticion> opciones = IntStream.range(0, p.opciones().size())
					.mapToObj(i -> new OpcionPeticion(p.opciones().get(i), i == 0,
							NormalizadorPregunta.seRefiereAOtras(p.opciones().get(i))))
					.toList();
			List<FundamentoPeticion> fundamentos = p.norma() == null ? List.of()
					: List.of(new FundamentoPeticion(idNorma.get(p.norma()), p.articulo(), p.url()));
			Set<Long> cats = new LinkedHashSet<>();
			p.categorias().forEach(n -> cats.add(idCategoria.get(n)));
			preguntas.crear(new PreguntaPeticion(p.tipo(), p.enunciado(), p.explicacion(), opciones, cats,
					temasDe(p.temas(), idTema, MAXIMO_TEMAS_POR_PREGUNTA), p.origen(), p.detalleOrigen(), fundamentos,
					true, null));
			creadas++;
		}
		return creadas;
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
