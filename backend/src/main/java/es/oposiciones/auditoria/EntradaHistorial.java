package es.oposiciones.auditoria;

import java.time.Instant;

/**
 * Una revisión del historial de un registro, tal y como se muestra al administrador.
 *
 * @param revision  número de revisión
 * @param fecha     instante del cambio (UTC)
 * @param usuarioId quién hizo el cambio
 * @param ip        IP de origen
 * @param origen    canal del cambio
 * @param operacion ALTA, MODIFICACION o BAJA
 * @param motivo    motivo opcional
 * @param valores   estado completo del registro tras el cambio
 */
public record EntradaHistorial(long revision, Instant fecha, Long usuarioId, String ip, OrigenCambio origen,
		String operacion, String motivo, Object valores) {
}
