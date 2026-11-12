package es.oposiciones.comun.seguridad;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Generación y hash de tokens opacos (enlaces de un solo uso y tokens de refresco).
 *
 * <p>Los tokens tienen 256 bits aleatorios de {@link SecureRandom} y en base de datos solo se
 * guarda su SHA-256, de modo que una fuga de la tabla no permite suplantar a nadie.</p>
 */
public final class Tokens {

	private static final SecureRandom ALEATORIO = new SecureRandom();

	private Tokens() {
	}

	/**
	 * @return token nuevo de 256 bits en Base64 URL sin relleno (43 caracteres)
	 */
	public static String generar() {
		byte[] bytes = new byte[32];
		ALEATORIO.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/**
	 * @param token token en claro
	 * @return SHA-256 del token en hexadecimal (64 caracteres)
	 */
	public static String hash(String token) {
		try {
			MessageDigest sha = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(sha.digest(token.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 no disponible", e);
		}
	}
}
