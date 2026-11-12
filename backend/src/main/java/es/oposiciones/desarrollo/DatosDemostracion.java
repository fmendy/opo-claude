package es.oposiciones.desarrollo;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.contenido.ContenidoDtos.CategoriaPeticion;
import es.oposiciones.contenido.ContenidoDtos.NormaPeticion;
import es.oposiciones.contenido.ContenidoDtos.TemaPeticion;
import es.oposiciones.contenido.ServicioCategoria;
import es.oposiciones.contenido.ServicioNorma;
import es.oposiciones.contenido.ServicioTema;
import es.oposiciones.oposicion.OposicionPeticion;
import es.oposiciones.oposicion.OposicionRepositorio;
import es.oposiciones.oposicion.ServicioOposicion;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoPeticion;
import es.oposiciones.pregunta.PreguntaDtos.OpcionPeticion;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaPeticion;
import es.oposiciones.pregunta.ServicioPregunta;

/**
 * <b>Solo desarrollo.</b> Si la base de datos no tiene oposiciones, carga una de ejemplo
 * con temario, una categoría, la Constitución como norma y preguntas reales sobre ella,
 * para poder practicar desde el primer arranque.
 *
 * <p>Se activa con {@code opo.datos-demo.habilitado=true} (perfil {@code dev}). Usa los
 * servicios normales, así que pasa por todas las validaciones y queda auditado como
 * cambio del sistema.</p>
 */
@Component
@ConditionalOnBooleanProperty("opo.datos-demo.habilitado")
public class DatosDemostracion implements ApplicationRunner {

	private static final Logger LOG = LoggerFactory.getLogger(DatosDemostracion.class);

	private final OposicionRepositorio oposicionesExistentes;
	private final ServicioOposicion oposiciones;
	private final ServicioTema temas;
	private final ServicioCategoria categorias;
	private final ServicioNorma normas;
	private final ServicioPregunta preguntas;

	/**
	 * @param oposicionesExistentes repositorio, para saber si ya hay datos
	 * @param oposiciones           servicio de oposiciones
	 * @param temas                 servicio de temas
	 * @param categorias            servicio de categorías
	 * @param normas                servicio de normas
	 * @param preguntas             servicio de preguntas
	 */
	public DatosDemostracion(OposicionRepositorio oposicionesExistentes, ServicioOposicion oposiciones,
			ServicioTema temas, ServicioCategoria categorias, ServicioNorma normas, ServicioPregunta preguntas) {
		this.oposicionesExistentes = oposicionesExistentes;
		this.oposiciones = oposiciones;
		this.temas = temas;
		this.categorias = categorias;
		this.normas = normas;
		this.preguntas = preguntas;
	}

	/** Pregunta test de ejemplo: la primera opción es la correcta. */
	private record Demo(String enunciado, String explicacion, String articulo, List<String> opciones) {
	}

	@Override
	public void run(ApplicationArguments args) {
		if (oposicionesExistentes.count() > 0) {
			return;
		}
		comoSistemaAdministrador(() -> ContextoAuditoria.ejecutar(OrigenCambio.SISTEMA, "Datos de demostración", () -> {
			cargar();
			return null;
		}));
		LOG.info("Cargados datos de demostración: 1 oposición, 3 temas y 9 preguntas sobre la Constitución");
	}

	private void cargar() {
		long opo = oposiciones.crear(new OposicionPeticion("Auxiliar Administrativo del Estado (demostración)",
				"Cuerpo General Auxiliar de la Administración del Estado. Datos de ejemplo para desarrollo.", "C2",
				true, null)).id();
		long titPreliminar = temas.crear(new TemaPeticion(opo, "La Constitución Española de 1978: título preliminar",
				null, 1, null)).id();
		long derechos = temas.crear(new TemaPeticion(opo, "Derechos y deberes fundamentales", null, 2, null)).id();
		long instituciones = temas.crear(new TemaPeticion(opo, "Las Cortes Generales y el Tribunal Constitucional",
				null, 3, null)).id();
		long categoria = categorias.crear(new CategoriaPeticion("Derecho constitucional",
				"Constitución Española y jurisprudencia constitucional", Set.of(titPreliminar, derechos, instituciones),
				null)).id();
		long ce = normas.crear(new NormaPeticion("Constitución Española", "BOE-A-1978-31229",
				"https://www.boe.es/buscar/act.php?id=BOE-A-1978-31229", true, null, null)).id();

		Map<Long, List<Demo>> porTema = Map.of(
				titPreliminar, List.of(
						new Demo("Según la Constitución, la forma política del Estado español es:",
								"El artículo 1.3 establece que la forma política del Estado español es la Monarquía "
										+ "parlamentaria. \"Estado social y democrático de Derecho\" es cómo se constituye "
										+ "España (art. 1.1), no su forma política.",
								"art. 1.3", List.of("La Monarquía parlamentaria", "La Monarquía constitucional",
										"El Estado social y democrático de Derecho", "La República parlamentaria")),
						new Demo("¿Cuáles son los valores superiores del ordenamiento jurídico según el artículo 1.1?",
								"El artículo 1.1 propugna como valores superiores la libertad, la justicia, la igualdad y "
										+ "el pluralismo político.",
								"art. 1.1", List.of("La libertad, la justicia, la igualdad y el pluralismo político",
										"La libertad, la seguridad, la igualdad y la solidaridad",
										"La justicia, la paz, la igualdad y la dignidad")),
						new Demo("¿En quién reside la soberanía nacional?",
								"Según el artículo 1.2, la soberanía nacional reside en el pueblo español, del que "
										+ "emanan los poderes del Estado.",
								"art. 1.2", List.of("En el pueblo español", "En las Cortes Generales", "En el Rey",
										"En el Gobierno")),
						new Demo("¿Cuál es la capital del Estado según la Constitución?",
								"El artículo 5 dispone que la capital del Estado es la villa de Madrid.",
								"art. 5", List.of("La villa de Madrid", "La fija una ley orgánica",
										"La deciden las Cortes Generales en cada legislatura"))),
				derechos, List.of(
						new Demo("¿A qué edad son mayores de edad los españoles según la Constitución?",
								"El artículo 12 establece que los españoles son mayores de edad a los dieciocho años.",
								"art. 12", List.of("A los 18 años", "A los 16 años", "A los 21 años",
										"La Constitución no lo fija")),
						new Demo("¿Quién designa al Defensor del Pueblo?",
								"El artículo 54 configura al Defensor del Pueblo como alto comisionado de las Cortes "
										+ "Generales, designado por estas.",
								"art. 54", List.of("Las Cortes Generales", "El Gobierno", "El Rey",
										"El Consejo General del Poder Judicial"))),
				instituciones, List.of(
						new Demo("¿Entre cuántos diputados está compuesto el Congreso según la Constitución?",
								"El artículo 68.1 establece un mínimo de 300 y un máximo de 400 diputados.",
								"art. 68.1", List.of("Un mínimo de 300 y un máximo de 400",
										"Un mínimo de 350 y un máximo de 400", "Exactamente 350",
										"Un mínimo de 250 y un máximo de 350")),
						new Demo("¿Cuántos miembros componen el Tribunal Constitucional?",
								"El artículo 159.1 dispone que el Tribunal Constitucional se compone de 12 miembros "
										+ "nombrados por el Rey.",
								"art. 159.1", List.of("12", "15", "9", "20"))));

		porTema.forEach((tema, lista) -> lista.forEach(d -> preguntas.crear(new PreguntaPeticion("TEST", d.enunciado(),
				d.explicacion(),
				java.util.stream.IntStream.range(0, d.opciones().size())
						.mapToObj(i -> new OpcionPeticion(d.opciones().get(i), i == 0, false)).toList(),
				Set.of(categoria), Set.of(tema), "PROPIA", "Datos de demostración",
				List.of(new FundamentoPeticion(ce, d.articulo(), null)), true, null))));

		preguntas.crear(new PreguntaPeticion("DESARROLLO",
				"Desarrolla los valores superiores del ordenamiento jurídico y su función (art. 1.1 CE).",
				"Conviene explicar que son la libertad, la justicia, la igualdad y el pluralismo político; su carácter "
						+ "de principios inspiradores de todo el ordenamiento y su relación con el Estado social y "
						+ "democrático de Derecho.",
				List.of(), Set.of(categoria), Set.of(titPreliminar), "PROPIA", "Datos de demostración",
				List.of(new FundamentoPeticion(ce, "art. 1.1", null)), true, null));
	}

	/** Ejecuta con una identidad de administrador del usuario sistema (id 1), sin JWT real. */
	private static void comoSistemaAdministrador(Runnable accion) {
		Jwt jwt = Jwt.withTokenValue("datos-demo").header("alg", "none").subject("1")
				.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
		SecurityContextHolder.getContext().setAuthentication(
				new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
		try {
			accion.run();
		} finally {
			SecurityContextHolder.clearContext();
		}
	}
}
