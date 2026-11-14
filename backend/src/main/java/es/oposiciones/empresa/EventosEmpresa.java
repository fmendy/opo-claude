package es.oposiciones.empresa;

/**
 * Eventos del módulo de empresas para otros módulos (avisos por Telegram).
 */
public final class EventosEmpresa {

	private EventosEmpresa() {
	}

	/**
	 * Una empresa ha invitado a un opositor a uno de sus grupos.
	 *
	 * @param usuarioId opositor invitado
	 * @param empresa   nombre de la empresa
	 * @param grupo     nombre del grupo
	 */
	public record InvitacionEnviada(long usuarioId, String empresa, String grupo) {
	}
}
