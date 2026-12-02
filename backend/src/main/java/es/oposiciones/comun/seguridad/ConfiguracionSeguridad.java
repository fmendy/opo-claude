package es.oposiciones.comun.seguridad;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * Seguridad de la API: sin estado, JWT Bearer y autorización en el servidor.
 *
 * <p>Reglas por URL para lo grueso (público, registrado, {@code /admin/**}) y
 * {@code @PreAuthorize} con reglas de propiedad en los servicios para lo fino. Sin cookies
 * de sesión, así que no hace falta protección CSRF.</p>
 */
@Configuration
@EnableMethodSecurity
public class ConfiguracionSeguridad {

	/**
	 * Cadena de filtros principal.
	 *
	 * @param http      constructor de seguridad
	 * @param problemas respuestas 401/403 en problem+json
	 * @param limites   límites de peticiones
	 * @return cadena configurada
	 * @throws Exception si la configuración falla
	 */
	@Bean
	SecurityFilterChain cadenaSeguridad(HttpSecurity http, ManejadorProblemasSeguridad problemas,
			PropiedadesLimites limites) throws Exception {
		JwtGrantedAuthoritiesConverter autoridades = new JwtGrantedAuthoritiesConverter();
		autoridades.setAuthoritiesClaimName(ServicioJwt.CLAIM_ROLES);
		autoridades.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter convertidor = new JwtAuthenticationConverter();
		convertidor.setJwtGrantedAuthoritiesConverter(autoridades);

		return http
				.csrf(AbstractHttpConfigurer::disable)
				.cors(c -> { })
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(a -> a
						.requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
						// Métricas y demás endpoints de gestión: solo administración
						.requestMatchers("/actuator/**").hasRole("ADMINISTRADOR")
						.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
						.requestMatchers("/api/v1/auth/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/v1/plantillas/mias").authenticated()
						.requestMatchers(HttpMethod.GET, "/api/v1/catalogos/**", "/api/v1/oposiciones/**",
								"/api/v1/convocatorias/**", "/api/v1/categorias/**", "/api/v1/normas", "/api/v1/imagenes/*",
								"/api/v1/examenes/oficiales/**", "/api/v1/plantillas", "/api/v1/plantillas/*",
								"/api/v1/plantillas/*/preguntas", "/api/v1/plantillas/*/pdf", "/api/v1/preguntas/normas",
								"/api/v1/preguntas/normas/*/articulos").permitAll()
						// Práctica: anónimos sin guardar nada; con JWT se guardan las respuestas.
						.requestMatchers(HttpMethod.POST, "/api/v1/preguntas/aleatoria", "/api/v1/preguntas/*/corregir")
								.permitAll()
						// Exámenes sin sesión: el intento vive en el navegador y se corrige sin guardar nada
						.requestMatchers(HttpMethod.POST, "/api/v1/examenes/oficiales/*/corregir", "/api/v1/plantillas/*/corregir")
								.permitAll()
						// Telegram llama al webhook sin JWT; el controlador exige el secreto acordado
						.requestMatchers(HttpMethod.POST, "/api/v1/telegram/webhook").permitAll()
						// Solicitud de retirada por derechos de autor: formulario público (limitado por IP)
						.requestMatchers(HttpMethod.POST, "/api/v1/solicitudes-retirada").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/v1/solicitudes-retirada/pregunta/*").permitAll()
						// Portal: enlaces de interés y formulario de contacto (limitado por IP)
						.requestMatchers(HttpMethod.GET, "/api/v1/enlaces").permitAll()
						// Avisos generales vigentes (se muestran también sin sesión)
						.requestMatchers(HttpMethod.GET, "/api/v1/avisos").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/v1/contacto").permitAll()
						.requestMatchers("/api/v1/admin/**").hasRole("ADMINISTRADOR")
						.requestMatchers("/error").permitAll()
						.anyRequest().authenticated())
				.oauth2ResourceServer(o -> o
						.jwt(j -> j.jwtAuthenticationConverter(convertidor))
						.authenticationEntryPoint(problemas)
						.accessDeniedHandler(problemas))
				.exceptionHandling(e -> e.authenticationEntryPoint(problemas).accessDeniedHandler(problemas))
				// Detrás del JWT para distinguir anónimos de usuarios; no es un bean para que no se registre dos veces
				.addFilterAfter(new FiltroLimitePeticiones(limites), BearerTokenAuthenticationFilter.class)
				.build();
	}

	/**
	 * @param propiedades configuración de seguridad
	 * @return clave HMAC-SHA256 de firma
	 */
	@Bean
	SecretKey claveJwt(PropiedadesSeguridad propiedades) {
		return new SecretKeySpec(propiedades.jwtSecreto().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	/**
	 * @param clave clave HMAC
	 * @return codificador de JWT
	 */
	@Bean
	JwtEncoder codificadorJwt(SecretKey clave) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(clave));
	}

	/**
	 * Decodificador que valida firma, caducidad y emisor.
	 *
	 * @param clave       clave HMAC
	 * @param propiedades configuración de seguridad
	 * @return decodificador de JWT
	 */
	@Bean
	JwtDecoder decodificadorJwt(SecretKey clave, PropiedadesSeguridad propiedades) {
		NimbusJwtDecoder decodificador = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
		decodificador.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
				JwtValidators.createDefaultWithIssuer(propiedades.emisor())));
		return decodificador;
	}

	/**
	 * CORS restringido a los orígenes configurados.
	 *
	 * @param propiedades configuración de seguridad
	 * @return origen de configuración CORS
	 */
	@Bean
	CorsConfigurationSource configuracionCors(PropiedadesSeguridad propiedades) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(propiedades.corsOrigenes());
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Request-Id",
				"X-Origen-Cliente"));
		cors.setExposedHeaders(List.of("X-Request-Id"));
		cors.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource origen = new UrlBasedCorsConfigurationSource();
		origen.registerCorsConfiguration("/api/**", cors);
		return origen;
	}

	/**
	 * @return reloj UTC del sistema (sustituible en pruebas)
	 */
	@Bean
	Clock reloj() {
		return Clock.systemUTC();
	}
}
