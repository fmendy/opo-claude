package es.oposiciones.contenido;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Imágenes del contenido institucional (capturas de los cuestionarios oficiales). Los enunciados de
 * las secciones las citan en una línea propia con {@code ![texto alternativo](imagen:clave)}; llegan
 * con los paquetes de contenido y se sirven sin sesión. Tabla {@code imagen_contenido}, sin Envers
 * (contenido binario que solo sustituye un paquete; la huella dice si ha cambiado).
 */
@Service
public class ServicioImagenes {

	/** Referencia a una imagen en un enunciado, en una línea propia. */
	public static final Pattern REFERENCIA = Pattern.compile("^!\\[([^\\]]*)\\]\\(imagen:([a-z0-9][a-z0-9-]{0,99})\\)$");

	/** Formato de una clave de imagen. */
	public static final Pattern CLAVE = Pattern.compile("^[a-z0-9][a-z0-9-]{0,99}$");

	/** Tipos admitidos. */
	public static final Set<String> TIPOS = Set.of("image/png", "image/jpeg", "image/webp");

	/** Tamaño máximo de una imagen (bytes). */
	public static final int MAXIMO = 2 * 1024 * 1024;

	/**
	 * @param clave             clave estable
	 * @param tipo              tipo MIME
	 * @param datos             contenido
	 * @param textoAlternativo  descripción
	 * @param huella            SHA-256 del contenido
	 */
	public record Imagen(String clave, String tipo, byte[] datos, String textoAlternativo, String huella) {
	}

	private final JdbcClient jdbc;

	/**
	 * @param jdbc acceso a la base de datos
	 */
	public ServicioImagenes(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param clave clave de la imagen
	 * @return la imagen, si existe
	 */
	public Optional<Imagen> leer(String clave) {
		return jdbc.sql("SELECT clave, tipo_mime, datos, texto_alternativo, huella FROM imagen_contenido WHERE clave = ?")
				.param(clave).query((rs, n) -> new Imagen(rs.getString(1), rs.getString(2), rs.getBytes(3), rs.getString(4),
						rs.getString(5)))
				.optional();
	}

	/**
	 * @param claves claves de imagen
	 * @return contenido de las que existen, por clave
	 */
	public Map<String, byte[]> datos(Collection<String> claves) {
		Map<String, byte[]> r = new HashMap<>();
		if (!claves.isEmpty()) {
			jdbc.sql("SELECT clave, datos FROM imagen_contenido WHERE clave IN (:claves)").param("claves", claves)
					.query((rs, n) -> Map.entry(rs.getString(1), rs.getBytes(2))).list()
					.forEach(e -> r.put(e.getKey(), e.getValue()));
		}
		return r;
	}

	/**
	 * @param claves claves de imagen
	 * @return las imágenes que existen, en el orden pedido
	 */
	public List<Imagen> leer(Collection<String> claves) {
		return claves.stream().distinct().map(this::leer).flatMap(Optional::stream).toList();
	}

	/**
	 * Crea la imagen o, si existe con otro contenido o descripción, la sustituye.
	 *
	 * @param clave            clave estable
	 * @param tipo             tipo MIME (uno de {@link #TIPOS})
	 * @param datos            contenido
	 * @param textoAlternativo descripción
	 * @return 1 si se creó, 0 si no cambió, -1 si se sustituyó
	 */
	public int guardar(String clave, String tipo, byte[] datos, String textoAlternativo) {
		String huella = huella(datos);
		Optional<Imagen> actual = leer(clave);
		if (actual.isEmpty()) {
			jdbc.sql("""
					INSERT INTO imagen_contenido (clave, tipo_mime, datos, texto_alternativo, huella)
					VALUES (?, ?, ?, ?, ?)""").params(clave, tipo, datos, textoAlternativo, huella).update();
			return 1;
		}
		Imagen i = actual.get();
		if (i.huella().equals(huella) && i.tipo().equals(tipo) && i.textoAlternativo().equals(textoAlternativo)) {
			return 0;
		}
		jdbc.sql("""
				UPDATE imagen_contenido SET tipo_mime = ?, datos = ?, texto_alternativo = ?, huella = ?,
				       fecha_modificacion = UTC_TIMESTAMP(6) WHERE clave = ?""")
				.params(tipo, datos, textoAlternativo, huella, clave).update();
		return -1;
	}

	/**
	 * @param datos contenido
	 * @return SHA-256 en hexadecimal
	 */
	public static String huella(byte[] datos) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/**
	 * @param textos enunciados
	 * @return claves de las imágenes que citan, en orden de aparición
	 */
	public static Set<String> referencias(Collection<String> textos) {
		Set<String> claves = new LinkedHashSet<>();
		for (String t : textos) {
			if (t == null) {
				continue;
			}
			for (String linea : t.split("\n")) {
				Matcher m = REFERENCIA.matcher(linea.strip());
				if (m.matches()) {
					claves.add(m.group(2));
				}
			}
		}
		return claves;
	}
}
