package es.oposiciones.comun.seguridad;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Límites de peticiones por IP (anónimos) o por usuario (con sesión), con Bucket4j en
 * memoria (plan §10): evita el volcado del banco de preguntas por anónimos y el abuso de
 * los enlaces de acceso, los reportes, las importaciones y los paquetes de contenido. Al superar el límite responde
 * 429 con {@code Retry-After}.
 *
 * <p>Va detrás del filtro del JWT para saber si hay usuario. La IP es la que deja el
 * {@code ForwardedHeaderFilter} a partir de {@code X-Forwarded-For}, que Nginx fija con la
 * IP real del cliente (no la que este envíe). Con varias instancias del backend habría que
 * pasar los contadores a Redis (Bucket4j lo admite sin cambiar las reglas).</p>
 */
public class FiltroLimitePeticiones extends OncePerRequestFilter {

	private static final Duration MINUTO = Duration.ofMinutes(1);
	private static final Duration HORA = Duration.ofHours(1);

	/**
	 * Una regla de límite.
	 *
	 * @param nombre   nombre (forma parte de la clave del contador)
	 * @param metodo   método HTTP
	 * @param patrones rutas (patrones Ant)
	 * @param anonimo  límite por IP sin sesión ({@code 0} = sin límite)
	 * @param usuario  límite por usuario con sesión ({@code 0} = sin límite)
	 * @param porIp    contar siempre por IP aunque haya sesión
	 * @param periodo  periodo en el que se recarga el límite
	 */
	record Regla(String nombre, HttpMethod metodo, List<String> patrones, int anonimo, int usuario, boolean porIp,
			Duration periodo) {
	}

	private final AntPathMatcher rutas = new AntPathMatcher();
	private final List<Regla> reglas;
	private final boolean habilitado;
	private final Cache<String, Bucket> cubos = Caffeine.newBuilder()
			.maximumSize(200_000)
			.expireAfterAccess(Duration.ofHours(2))
			.build();

	/**
	 * @param p límites configurados
	 */
	public FiltroLimitePeticiones(PropiedadesLimites p) {
		this.habilitado = p.habilitado();
		this.reglas = List.of(
				new Regla("aleatoria", HttpMethod.POST, List.of("/api/v1/preguntas/aleatoria"),
						p.aleatoriaAnonimo(), p.aleatoriaUsuario(), false, MINUTO),
				new Regla("corregir", HttpMethod.POST, List.of("/api/v1/preguntas/*/corregir"),
						p.corregirAnonimo(), p.corregirUsuario(), false, MINUTO),
				new Regla("acceso", HttpMethod.POST,
						List.of("/api/v1/auth/enlace/**", "/api/v1/auth/desarrollo/**", "/api/v1/auth/telegram/iniciar"),
						p.acceso(), p.acceso(), true, MINUTO),
				// La web consulta el estado cada 2 s mientras el usuario abre el bot
				new Regla("estado-telegram", HttpMethod.POST, List.of("/api/v1/auth/telegram/estado"),
						p.estadoTelegram(), p.estadoTelegram(), true, MINUTO),
				// Cada examen completo es un volcado de 100 preguntas: límite por hora
				new Regla("examenes", HttpMethod.GET, List.of("/api/v1/examenes/oficiales/*/preguntas", "/api/v1/plantillas/*/preguntas",
						"/api/v1/examenes/oficiales/*/pdf", "/api/v1/plantillas/*/pdf"),
						p.examenesAnonimo(), p.examenesUsuario(), false, HORA),
				new Regla("intentos", HttpMethod.POST, List.of("/api/v1/intentos", "/api/v1/examenes/aleatorio",
						"/api/v1/examenes/oficiales/*/simulacro"),
						0, p.examenesUsuario(), false, HORA),
				new Regla("corregir-examen", HttpMethod.POST, List.of("/api/v1/examenes/oficiales/*/corregir", "/api/v1/plantillas/*/corregir"),
						p.examenesAnonimo(), p.examenesUsuario(), false, HORA),
				new Regla("reportes", HttpMethod.POST, List.of("/api/v1/preguntas/*/reportes"),
						0, p.reportes(), false, HORA),
				new Regla("importaciones", HttpMethod.POST, List.of("/api/v1/importaciones"),
						0, p.importaciones(), false, HORA),
				new Regla("paquetes", HttpMethod.POST, List.of("/api/v1/admin/paquetes"),
						0, p.importaciones(), false, HORA),
				new Regla("exportacion-paquetes", HttpMethod.GET, List.of("/api/v1/admin/paquetes/exportar"),
						0, p.importaciones(), false, HORA),
				new Regla("exportacion-datos", HttpMethod.GET, List.of("/api/v1/cuenta/exportacion"),
						0, p.exportaciones(), false, HORA),
				new Regla("solicitudes-retirada", HttpMethod.POST, List.of("/api/v1/solicitudes-retirada"),
						p.retiradas(), p.retiradas(), false, HORA),
				new Regla("contacto", HttpMethod.POST, List.of("/api/v1/contacto"),
						p.contactos(), p.contactos(), false, HORA));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
			throws ServletException, IOException {
		Regla regla = habilitado ? regla(peticion) : null;
		if (regla == null) {
			cadena.doFilter(peticion, respuesta);
			return;
		}
		Long usuario = UsuarioActual.idOrNull();
		boolean conIp = usuario == null || regla.porIp();
		int limite = usuario == null ? regla.anonimo() : regla.usuario();
		if (limite <= 0) {
			cadena.doFilter(peticion, respuesta);
			return;
		}
		String clave = regla.nombre() + (conIp ? ":ip:" + peticion.getRemoteAddr() : ":u:" + usuario);
		Bucket cubo = cubos.get(clave, k -> Bucket.builder()
				.addLimit(l -> l.capacity(limite).refillGreedy(limite, regla.periodo()))
				.build());
		ConsumptionProbe intento = cubo.tryConsumeAndReturnRemaining(1);
		if (intento.isConsumed()) {
			respuesta.setHeader("X-RateLimit-Remaining", String.valueOf(intento.getRemainingTokens()));
			cadena.doFilter(peticion, respuesta);
			return;
		}
		long segundos = Math.max(1, Duration.ofNanos(intento.getNanosToWaitForRefill()).toSeconds() + 1);
		respuesta.setHeader("Retry-After", String.valueOf(segundos));
		ManejadorProblemasSeguridad.escribir(respuesta, HttpStatus.TOO_MANY_REQUESTS, "demasiadas-peticiones",
				"Has hecho demasiadas peticiones seguidas. Espera " + segundos + " s y vuelve a intentarlo.",
				peticion.getRequestURI());
	}

	private Regla regla(HttpServletRequest peticion) {
		String ruta = peticion.getRequestURI().substring(peticion.getContextPath().length());
		for (Regla r : reglas) {
			if (r.metodo().matches(peticion.getMethod()) && r.patrones().stream().anyMatch(p -> rutas.match(p, ruta))) {
				return r;
			}
		}
		return null;
	}
}
