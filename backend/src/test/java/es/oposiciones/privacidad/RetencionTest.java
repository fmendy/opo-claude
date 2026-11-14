package es.oposiciones.privacidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;

import es.oposiciones.PruebaIntegracion;
import es.oposiciones.catalogo.CodigoRol;

/**
 * Plazos de conservación (plan §6) y endurecimiento de la configuración (plan §10).
 */
class RetencionTest extends PruebaIntegracion {

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private ServicioRetencion retencion;

	@Test
	void borra_tokens_viejos_cierra_examenes_olvidados_y_quita_ips_antiguas() throws Exception {
		String s = Long.toString(System.nanoTime(), 36);
		Sesion ana = iniciarSesion("ret-ana-" + s, CodigoRol.OPOSITOR);
		long u = ana.usuarioId();
		// Un enlace caducado hace 40 días, una sesión revocada hace 40 días y otra vigente
		jdbc.sql("""
				INSERT INTO token_acceso (usuario_id, tipo_id, hash_token, fecha_expiracion, usado, fecha_creacion)
				VALUES (?, 1, ?, UTC_TIMESTAMP(6) - INTERVAL 40 DAY, 0, UTC_TIMESTAMP(6) - INTERVAL 41 DAY)""")
				.params(u, "viejo-" + s).update();
		jdbc.sql("""
				INSERT INTO token_refresco (usuario_id, hash_token, dispositivo, fecha_expiracion, revocado, fecha_creacion)
				VALUES (?, ?, 'd', UTC_TIMESTAMP(6) + INTERVAL 1 DAY, 1, UTC_TIMESTAMP(6) - INTERVAL 40 DAY)""")
				.params(u, "revocado-" + s).update();
		// Un examen empezado hace 40 días y nunca corregido
		jdbc.sql("""
				INSERT INTO intento_examen (usuario_id, titulo, modo_id, estado_id, fecha_inicio, puntos_acierto, puntos_fallo,
				                            puntos_blanco, version)
				VALUES (?, 'Olvidado', 1, 1, UTC_TIMESTAMP(6) - INTERVAL 40 DAY, 1, 0, 0, 0)""").param(u).update();
		// Una revisión de auditoría de hace dos años con IP
		jdbc.sql("""
				INSERT INTO revision_auditoria (fecha, usuario_id, ip, origen_cambio_id)
				VALUES (UTC_TIMESTAMP(6) - INTERVAL 730 DAY, ?, '203.0.113.7', 1)""").param(u).update();

		ServicioRetencion.Resultado r = retencion.aplicar();

		assertThat(r.tokensAcceso()).isGreaterThanOrEqualTo(1);
		assertThat(contar("SELECT COUNT(*) FROM token_acceso WHERE hash_token = ?", "viejo-" + s)).isZero();
		assertThat(contar("SELECT COUNT(*) FROM token_refresco WHERE hash_token = ?", "revocado-" + s)).isZero();
		// La sesión con la que entró sigue viva
		assertThat(contar("SELECT COUNT(*) FROM token_refresco WHERE usuario_id = ? AND revocado = 0", u)).isEqualTo(1);
		assertThat(contar("SELECT estado_id FROM intento_examen WHERE usuario_id = ? AND titulo = 'Olvidado'", u)).isEqualTo(3);
		assertThat(contar("SELECT COUNT(*) FROM revision_auditoria WHERE ip = '203.0.113.7'")).isZero();
	}

	@Test
	void la_gestion_de_la_aplicacion_no_es_publica() throws Exception {
		String opositor = iniciarSesion("ret-opo", CodigoRol.OPOSITOR).bearer();
		mvc.perform(get("/actuator/health")).andExpect(status().isOk());
		mvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
		mvc.perform(get("/actuator/metrics").header(HttpHeaders.AUTHORIZATION, opositor)).andExpect(status().isForbidden());
		// Cabeceras de seguridad de Spring en las respuestas de la API
		mvc.perform(get("/api/v1/oposiciones"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"));
	}

	private long contar(String sql, Object... parametros) {
		return jdbc.sql(sql).params(parametros).query(Long.class).single();
	}
}
