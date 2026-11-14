package es.oposiciones.usuario;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;

/**
 * Aceptación versionada de la política de privacidad y los términos (plan §6, RGPD). Cada
 * aceptación se guarda en {@code consentimiento} con la versión vigente; al publicar una
 * versión nueva ({@code opo.privacidad.version-politica}) todos los usuarios vuelven a
 * aceptarla en su siguiente acceso.
 */
@Service
public class ServicioConsentimiento {

	private final JdbcClient jdbc;
	private final Clock reloj;
	private final String versionVigente;

	/**
	 * @param jdbc           consultas
	 * @param reloj          reloj UTC
	 * @param versionVigente versión vigente de la política
	 */
	public ServicioConsentimiento(JdbcClient jdbc, Clock reloj,
			@Value("${opo.privacidad.version-politica}") String versionVigente) {
		this.jdbc = jdbc;
		this.reloj = reloj;
		this.versionVigente = versionVigente;
	}

	/**
	 * @return versión vigente de la política de privacidad y los términos
	 */
	public String versionVigente() {
		return versionVigente;
	}

	/**
	 * @param usuarioId usuario
	 * @return si aún no ha aceptado la versión vigente
	 */
	@Transactional(readOnly = true)
	public boolean pendiente(long usuarioId) {
		return jdbc.sql("SELECT COUNT(*) FROM consentimiento WHERE usuario_id = ? AND version_politica = ? AND aceptado = 1")
				.params(usuarioId, versionVigente).query(Long.class).single() == 0;
	}

	/**
	 * Registra que el usuario acepta la versión que ha leído.
	 *
	 * @param version versión que se le mostró; debe ser la vigente
	 */
	@Transactional
	@PreAuthorize("isAuthenticated()")
	public void aceptar(String version) {
		if (!versionVigente.equals(version)) {
			throw ErrorNegocio.reglaIncumplida("version-politica-obsoleta",
					"La política ha cambiado mientras la leías. Recarga la página y revísala de nuevo.");
		}
		long usuario = UsuarioActual.id();
		if (!pendiente(usuario)) {
			return;
		}
		jdbc.sql("""
				INSERT INTO consentimiento (usuario_id, version_politica, fecha, aceptado, creado_por, fecha_creacion)
				VALUES (:usuario, :version, :fecha, 1, :usuario, :fecha)""")
				.param("usuario", usuario).param("version", versionVigente)
				.param("fecha", LocalDateTime.ofInstant(reloj.instant(), ZoneOffset.UTC)).update();
	}
}
