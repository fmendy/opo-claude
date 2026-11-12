package es.oposiciones.comun.seguridad;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Emite los JWT de acceso de corta duración.
 *
 * <p>Claims: {@code sub} = id del usuario, {@code nick} y {@code roles} (códigos de
 * {@code cat_rol}). El servidor los valida sin estado; la revocación se hace sobre el token
 * de refresco.</p>
 */
@Service
public class ServicioJwt {

	/** Claim con la lista de códigos de rol. */
	public static final String CLAIM_ROLES = "roles";

	private final JwtEncoder codificador;
	private final PropiedadesSeguridad propiedades;
	private final Clock reloj;

	/**
	 * @param codificador codificador JWT configurado con la clave HMAC
	 * @param propiedades configuración de seguridad
	 * @param reloj       reloj del sistema (UTC)
	 */
	public ServicioJwt(JwtEncoder codificador, PropiedadesSeguridad propiedades, Clock reloj) {
		this.codificador = codificador;
		this.propiedades = propiedades;
		this.reloj = reloj;
	}

	/**
	 * @param usuarioId id del usuario
	 * @param nick      nick del usuario
	 * @param roles     códigos de rol
	 * @return JWT firmado
	 */
	public String emitir(Long usuarioId, String nick, Collection<String> roles) {
		Instant ahora = reloj.instant();
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(propiedades.emisor())
				.subject(String.valueOf(usuarioId))
				.issuedAt(ahora)
				.expiresAt(ahora.plus(propiedades.duracionAcceso()))
				.claim("nick", nick)
				.claim(CLAIM_ROLES, roles)
				.build();
		JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
		return codificador.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
	}

	/**
	 * @return segundos de validez del JWT de acceso
	 */
	public long segundosValidez() {
		return propiedades.duracionAcceso().toSeconds();
	}
}
