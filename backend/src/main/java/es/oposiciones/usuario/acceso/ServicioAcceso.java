package es.oposiciones.usuario.acceso;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.PropiedadesSeguridad;
import es.oposiciones.comun.seguridad.ServicioJwt;
import es.oposiciones.comun.seguridad.Tokens;
import es.oposiciones.usuario.ServicioUsuario;
import es.oposiciones.usuario.Usuario;

/**
 * Casos de uso de acceso, independientes del transporte (web, app o bot):
 * emitir y canjear enlaces de un solo uso, refrescar con rotación y cerrar sesión.
 */
@Service
public class ServicioAcceso {

	private static final Logger LOG = LoggerFactory.getLogger(ServicioAcceso.class);

	private final TokenAccesoRepositorio tokensAcceso;
	private final TokenRefrescoRepositorio tokensRefresco;
	private final ServicioUsuario usuarios;
	private final ServicioJwt jwt;
	private final PropiedadesSeguridad propiedades;
	private final Clock reloj;

	/**
	 * @param tokensAcceso   repositorio de enlaces de un solo uso
	 * @param tokensRefresco repositorio de tokens de refresco
	 * @param usuarios       servicio de usuarios
	 * @param jwt            emisor de JWT
	 * @param propiedades    configuración de seguridad
	 * @param reloj          reloj UTC
	 */
	public ServicioAcceso(TokenAccesoRepositorio tokensAcceso, TokenRefrescoRepositorio tokensRefresco,
			ServicioUsuario usuarios, ServicioJwt jwt, PropiedadesSeguridad propiedades, Clock reloj) {
		this.tokensAcceso = tokensAcceso;
		this.tokensRefresco = tokensRefresco;
		this.usuarios = usuarios;
		this.jwt = jwt;
		this.propiedades = propiedades;
		this.reloj = reloj;
	}

	/**
	 * Par de tokens entregado al iniciar sesión o refrescar.
	 *
	 * @param tokenAcceso    JWT de acceso
	 * @param tokenRefresco  token de refresco opaco
	 * @param expiraEn       segundos de validez del JWT
	 * @param tipo           siempre {@code Bearer}
	 */
	public record ParTokens(String tokenAcceso, String tokenRefresco, long expiraEn, String tipo) {
	}

	/**
	 * Crea un enlace de acceso de un solo uso para un usuario.
	 *
	 * @param usuarioId usuario
	 * @param ip        IP que lo solicita (puede ser {@code null})
	 * @return token en claro; solo se devuelve aquí, en BD queda su hash
	 */
	@Transactional
	public String emitirEnlace(long usuarioId, String ip) {
		String token = Tokens.generar();
		Instant caduca = reloj.instant().plus(propiedades.duracionEnlace());
		tokensAcceso.save(new TokenAcceso(usuarioId, TipoToken.ACCESO_UNICO, Tokens.hash(token), caduca, ip));
		return token;
	}

	/**
	 * @param token token en claro
	 * @return URL del frontend que canjea el enlace
	 */
	public String urlEnlace(String token) {
		return propiedades.urlFrontend() + "/acceso?token=" + token;
	}

	/**
	 * Canjea un enlace de un solo uso. Falla igual si no existe, caducó o ya se usó, para no
	 * dar pistas a quien prueba tokens.
	 *
	 * @param token         token en claro
	 * @param agenteUsuario User-Agent del cliente
	 * @return par de tokens de la nueva sesión
	 */
	@Transactional(noRollbackFor = ErrorNegocio.class)
	public ParTokens canjearEnlace(String token, String agenteUsuario) {
		Instant ahora = reloj.instant();
		TokenAcceso enlace = tokensAcceso.findByHashTokenAndTipoId(Tokens.hash(token), TipoToken.ACCESO_UNICO.id())
				.orElseThrow(ErrorNegocio::credencialesInvalidas);
		if (enlace.isUsado() || enlace.getFechaExpiracion().isBefore(ahora) || enlace.getUsuarioId() == null
				|| tokensAcceso.marcarUsado(enlace.getId(), ahora) != 1) {
			throw ErrorNegocio.credencialesInvalidas();
		}
		Usuario usuario = usuarios.obtener(enlace.getUsuarioId());
		if (!usuario.estaActivo()) {
			throw ErrorNegocio.credencialesInvalidas();
		}
		usuarios.registrarAcceso(usuario);
		return emitirPar(usuario, UUID.randomUUID().toString(), agenteUsuario);
	}

	/**
	 * Rota el token de refresco. Si se presenta uno ya revocado se asume robo y se revoca
	 * la sesión completa de ese dispositivo.
	 *
	 * @param tokenRefresco token de refresco en claro
	 * @param agenteUsuario User-Agent del cliente
	 * @return nuevo par de tokens
	 */
	@Transactional(noRollbackFor = ErrorNegocio.class)
	public ParTokens refrescar(String tokenRefresco, String agenteUsuario) {
		TokenRefresco actual = tokensRefresco.findByHashToken(Tokens.hash(tokenRefresco))
				.orElseThrow(ErrorNegocio::credencialesInvalidas);
		if (actual.isRevocado() || tokensRefresco.revocar(actual.getId()) != 1) {
			int revocados = tokensRefresco.revocarDispositivo(actual.getDispositivo());
			LOG.warn("Reutilización de token de refresco: usuario {}, dispositivo {}, {} tokens revocados",
					actual.getUsuarioId(), actual.getDispositivo(), revocados);
			throw ErrorNegocio.credencialesInvalidas();
		}
		if (actual.getFechaExpiracion().isBefore(reloj.instant())) {
			throw ErrorNegocio.credencialesInvalidas();
		}
		Usuario usuario = usuarios.obtener(actual.getUsuarioId());
		if (!usuario.estaActivo()) {
			tokensRefresco.revocarDispositivo(actual.getDispositivo());
			throw ErrorNegocio.credencialesInvalidas();
		}
		return emitirPar(usuario, actual.getDispositivo(), agenteUsuario);
	}

	/**
	 * Cierra la sesión del dispositivo al que pertenece el token. No informa de si el token
	 * existía.
	 *
	 * @param tokenRefresco token de refresco en claro
	 */
	@Transactional(propagation = Propagation.REQUIRED)
	public void salir(String tokenRefresco) {
		tokensRefresco.findByHashToken(Tokens.hash(tokenRefresco))
				.ifPresent(t -> tokensRefresco.revocarDispositivo(t.getDispositivo()));
	}

	/**
	 * Abre una sesión nueva (dispositivo nuevo) para un usuario ya verificado por otra vía,
	 * como la confirmación en el bot de Telegram.
	 *
	 * @param usuario       usuario activo
	 * @param agenteUsuario User-Agent del cliente
	 * @return par de tokens
	 */
	@Transactional
	public ParTokens abrirSesion(Usuario usuario, String agenteUsuario) {
		usuarios.registrarAcceso(usuario);
		return emitirPar(usuario, UUID.randomUUID().toString(), agenteUsuario);
	}

	private ParTokens emitirPar(Usuario usuario, String dispositivo, String agenteUsuario) {
		String refresco = Tokens.generar();
		String agente = agenteUsuario == null ? null
				: agenteUsuario.substring(0, Math.min(agenteUsuario.length(), 255));
		tokensRefresco.save(new TokenRefresco(usuario.getId(), Tokens.hash(refresco), dispositivo, agente,
				reloj.instant().plus(propiedades.duracionRefresco())));
		String acceso = jwt.emitir(usuario.getId(), usuario.getNick(), usuario.codigosRol());
		return new ParTokens(acceso, refresco, jwt.segundosValidez(), "Bearer");
	}
}
