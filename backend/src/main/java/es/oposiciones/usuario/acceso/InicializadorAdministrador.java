package es.oposiciones.usuario.acceso;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.catalogo.CodigoRol;
import es.oposiciones.usuario.ServicioUsuario;
import es.oposiciones.usuario.Usuario;

/**
 * Crea un administrador desde el backend, que es la única vía prevista para hacerlo.
 *
 * <p>Si se define {@code opo.admin.inicial.nick} (variable {@code OPO_ADMIN_NICK}), al
 * arrancar se asegura de que ese usuario exista con rol ADMINISTRADOR y escribe en el
 * registro un enlace de acceso de un solo uso (caduca en 10 minutos). Quitar la variable
 * tras el primer acceso.</p>
 */
@Component
public class InicializadorAdministrador implements ApplicationRunner {

	private static final Logger LOG = LoggerFactory.getLogger(InicializadorAdministrador.class);

	private final ServicioUsuario usuarios;
	private final ServicioAcceso acceso;
	private final String nick;

	/**
	 * @param usuarios servicio de usuarios
	 * @param acceso   casos de uso de acceso
	 * @param nick     nick del administrador inicial (vacío = no hacer nada)
	 */
	public InicializadorAdministrador(ServicioUsuario usuarios, ServicioAcceso acceso,
			@Value("${opo.admin.inicial.nick:}") String nick) {
		this.usuarios = usuarios;
		this.acceso = acceso;
		this.nick = nick;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!StringUtils.hasText(nick)) {
			return;
		}
		Usuario admin = ContextoAuditoria.ejecutar(OrigenCambio.SISTEMA, "Administrador inicial",
				() -> usuarios.obtenerOCrear(nick, Set.of(CodigoRol.ADMINISTRADOR)));
		String token = acceso.emitirEnlace(admin.getId(), null);
		LOG.warn("Enlace de acceso de un solo uso para el administrador '{}' (caduca en 10 min): {}", nick,
				acceso.urlEnlace(token));
	}
}
