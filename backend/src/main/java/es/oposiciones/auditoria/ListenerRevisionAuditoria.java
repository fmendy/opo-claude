package es.oposiciones.auditoria;

import org.hibernate.envers.RevisionListener;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import es.oposiciones.comun.seguridad.UsuarioActual;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Rellena cada revisión de Envers con el usuario, la IP, el origen y el motivo.
 *
 * <ul>
 * <li><b>Usuario:</b> el autenticado; si no hay, el usuario del sistema (id 1).</li>
 * <li><b>Origen:</b> el fijado en {@link ContextoAuditoria}; si no, {@code WEB} cuando la
 * petición trae {@code X-Origen-Cliente: WEB}, {@code API} para otras peticiones HTTP y
 * {@code SISTEMA} fuera de una petición.</li>
 * <li><b>IP:</b> la de la petición (respetando el proxy de confianza).</li>
 * </ul>
 */
public class ListenerRevisionAuditoria implements RevisionListener {

	/** Id del usuario técnico que firma los cambios automáticos. */
	public static final long USUARIO_SISTEMA = 1L;

	@Override
	public void newRevision(Object entidadRevision) {
		RevisionAuditoria revision = (RevisionAuditoria) entidadRevision;
		Long usuario = UsuarioActual.idOrNull();
		revision.setUsuarioId(usuario != null ? usuario : USUARIO_SISTEMA);

		HttpServletRequest peticion = peticionActual();
		revision.setIp(peticion != null ? peticion.getRemoteAddr() : null);

		ContextoAuditoria.Datos contexto = ContextoAuditoria.actual();
		OrigenCambio origen;
		if (contexto != null) {
			origen = contexto.origen();
			revision.setMotivo(contexto.motivo());
		} else if (peticion == null) {
			origen = OrigenCambio.SISTEMA;
		} else {
			origen = "WEB".equalsIgnoreCase(peticion.getHeader("X-Origen-Cliente")) ? OrigenCambio.WEB
					: OrigenCambio.API;
		}
		revision.setOrigenCambioId(origen.id());
	}

	private static HttpServletRequest peticionActual() {
		if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos) {
			return atributos.getRequest();
		}
		return null;
	}
}
