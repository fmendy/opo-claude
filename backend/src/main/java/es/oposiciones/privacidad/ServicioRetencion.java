package es.oposiciones.privacidad;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plazos de conservación configurables (plan §6): solo se guarda lo necesario el tiempo
 * necesario.
 *
 * <ul>
 * <li>Tokens de acceso y de refresco caducados, usados o revocados: se borran pasados
 * {@code opo.retencion.tokens-dias}.</li>
 * <li>Exámenes empezados y nunca corregidos: pasan a ABANDONADO pasados
 * {@code opo.retencion.intentos-dias} desde su inicio (sus respuestas no se borran).</li>
 * <li>Auditoría: se conserva el historial, pero la IP de cada revisión se borra pasados
 * {@code opo.retencion.ip-auditoria-dias}; la traza sigue sin ese dato personal.</li>
 * </ul>
 *
 * <p>Se ejecuta cada noche ({@code opo.retencion.cron}; {@code "-"} lo desactiva, como en las
 * pruebas).</p>
 */
@Service
public class ServicioRetencion {

	private static final Logger LOG = LoggerFactory.getLogger(ServicioRetencion.class);

	/**
	 * Lo hecho en una pasada.
	 *
	 * @param tokensAcceso      enlaces de un solo uso borrados
	 * @param tokensRefresco    sesiones borradas
	 * @param intentos          exámenes marcados como abandonados
	 * @param ipsAnonimizadas   revisiones de auditoría sin IP desde ahora
	 */
	public record Resultado(int tokensAcceso, int tokensRefresco, int intentos, int ipsAnonimizadas) {
	}

	private final JdbcClient jdbc;
	private final Clock reloj;
	private final Duration tokens;
	private final Duration intentos;
	private final Duration ipAuditoria;

	/**
	 * @param jdbc            sentencias de limpieza
	 * @param reloj           reloj UTC
	 * @param tokensDias      días que se guardan los tokens ya inservibles
	 * @param intentosDias    días tras los que un examen sin corregir se da por abandonado
	 * @param ipAuditoriaDias días que se guarda la IP en la auditoría
	 */
	public ServicioRetencion(JdbcClient jdbc, Clock reloj,
			@Value("${opo.retencion.tokens-dias:30}") int tokensDias,
			@Value("${opo.retencion.intentos-dias:30}") int intentosDias,
			@Value("${opo.retencion.ip-auditoria-dias:365}") int ipAuditoriaDias) {
		this.jdbc = jdbc;
		this.reloj = reloj;
		this.tokens = Duration.ofDays(tokensDias);
		this.intentos = Duration.ofDays(intentosDias);
		this.ipAuditoria = Duration.ofDays(ipAuditoriaDias);
	}

	/** Tarea nocturna. */
	@Scheduled(cron = "${opo.retencion.cron:0 15 4 * * *}")
	public void programada() {
		Resultado r = aplicar();
		LOG.info("Retención: {} enlaces, {} sesiones, {} exámenes abandonados, {} IPs de auditoría borradas",
				r.tokensAcceso(), r.tokensRefresco(), r.intentos(), r.ipsAnonimizadas());
	}

	/**
	 * @return lo que se ha limpiado
	 */
	@Transactional
	public Resultado aplicar() {
		LocalDateTime ahora = LocalDateTime.ofInstant(reloj.instant(), ZoneOffset.UTC);
		LocalDateTime limiteTokens = ahora.minus(tokens);
		int acceso = jdbc.sql("DELETE FROM token_acceso WHERE fecha_expiracion < :limite OR (usado = 1 AND fecha_uso < :limite)")
				.param("limite", limiteTokens).update();
		int refresco = jdbc.sql("""
				DELETE FROM token_refresco WHERE fecha_expiracion < :limite OR (revocado = 1 AND fecha_creacion < :limite)""")
				.param("limite", limiteTokens).update();
		int abandonados = jdbc.sql("UPDATE intento_examen SET estado_id = 3 WHERE estado_id = 1 AND fecha_inicio < ?")
				.param(ahora.minus(intentos)).update();
		int ips = jdbc.sql("UPDATE revision_auditoria SET ip = NULL WHERE ip IS NOT NULL AND fecha < ?")
				.param(ahora.minus(ipAuditoria)).update();
		return new Resultado(acceso, refresco, abandonados, ips);
	}
}
