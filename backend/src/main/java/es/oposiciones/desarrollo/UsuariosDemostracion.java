package es.oposiciones.desarrollo;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.empresa.EmpresaDtos.PeticionEmpresa;
import es.oposiciones.empresa.ServicioEmpresa;
import es.oposiciones.usuario.ServicioUsuario;

/**
 * <b>Solo desarrollo.</b> Usuarios de prueba para entrar con un botón desde {@code /entrar}:
 * {@value #ADMIN} (administrador), {@value #EMPRESA} (propietario de la empresa verificada
 * «{@value #NOMBRE_EMPRESA}») y {@value #OPOSITOR}. Es idempotente y usa los servicios
 * normales, así que todo queda auditado con origen SISTEMA.
 *
 * <p>Se activa con {@code opo.datos-demo.habilitado=true} y el acceso de desarrollo habilitado
 * (perfil {@code dev}): sin ese acceso no se podría entrar con ellos, así que cargar el contenido
 * inicial en preproducción o producción no crea estos usuarios.</p>
 */
@Component
@Order(2)
@ConditionalOnExpression("${opo.datos-demo.habilitado:false} and ${opo.seguridad.acceso-desarrollo-habilitado:false}")
public class UsuariosDemostracion implements ApplicationRunner {

	/** Nick del administrador de prueba. */
	public static final String ADMIN = "demo-admin";
	/** Nick del propietario de la empresa de prueba. */
	public static final String EMPRESA = "demo-empresa";
	/** Nick del opositor de prueba. */
	public static final String OPOSITOR = "demo-opositor";
	static final String NOMBRE_EMPRESA = "Academia Demo";
	/** CIF ficticio con el dígito de control correcto. */
	static final String CIF_EMPRESA = "B76543214";

	private static final Logger LOG = LoggerFactory.getLogger(UsuariosDemostracion.class);

	private final ServicioUsuario usuarios;
	private final ServicioEmpresa empresas;
	private final JdbcClient jdbc;

	/**
	 * @param usuarios servicio de usuarios
	 * @param empresas servicio de empresas
	 * @param jdbc     consultas para comprobar qué existe ya
	 */
	public UsuariosDemostracion(ServicioUsuario usuarios, ServicioEmpresa empresas, JdbcClient jdbc) {
		this.usuarios = usuarios;
		this.empresas = empresas;
		this.jdbc = jdbc;
	}

	@Override
	public void run(ApplicationArguments args) {
		ContextoAuditoria.ejecutar(OrigenCambio.SISTEMA, "Usuarios de demostración", () -> {
			usuarios.obtenerOCrear(ADMIN, Set.of(CodigoRol.ADMINISTRADOR));
			usuarios.obtenerOCrear(OPOSITOR, Set.of(CodigoRol.OPOSITOR));
			long empresa = usuarios.obtenerOCrear(EMPRESA, Set.of(CodigoRol.OPOSITOR)).getId();
			boolean tieneEmpresa = jdbc.sql("SELECT COUNT(*) FROM empresa_usuario WHERE usuario_id = ?")
					.param(empresa).query(Long.class).single() > 0;
			if (!tieneEmpresa) {
				long id = como(empresa, "OPOSITOR", () -> empresas.solicitar(new PeticionEmpresa(NOMBRE_EMPRESA, CIF_EMPRESA,
						"Empresa de prueba para el desarrollo local.", null)).id());
				como(1L, "ADMINISTRADOR", () -> empresas.verificar(id));
				LOG.info("Usuarios de demostración: {}, {} (empresa «{}» verificada) y {}", ADMIN, EMPRESA, NOMBRE_EMPRESA,
						OPOSITOR);
			}
			return null;
		});
	}

	/** Ejecuta como ese usuario, con una autenticación local sin JWT real. */
	private static <T> T como(long usuarioId, String rol, java.util.function.Supplier<T> accion) {
		Jwt jwt = Jwt.withTokenValue("usuarios-demo").header("alg", "none").subject(Long.toString(usuarioId))
				.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600)).build();
		SecurityContextHolder.getContext().setAuthentication(
				new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + rol))));
		try {
			return accion.get();
		} finally {
			SecurityContextHolder.clearContext();
		}
	}
}
