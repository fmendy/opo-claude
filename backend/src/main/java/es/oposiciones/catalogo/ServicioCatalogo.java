package es.oposiciones.catalogo;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import es.oposiciones.comun.config.ConfiguracionCache;
import es.oposiciones.comun.error.ErrorNegocio;

/**
 * Lectura de cualquier catálogo {@code cat_*} por nombre, con caché.
 *
 * <p>El nombre de tabla se valida contra una lista cerrada antes de construir la consulta,
 * así que no hay riesgo de inyección SQL. Así no hace falta una entidad por catálogo solo
 * para listarlo; las entidades se crean cuando un módulo necesita relacionarse con él.</p>
 */
@Service
public class ServicioCatalogo {

	/** Catálogos expuestos, por nombre en la URL (tabla sin el prefijo {@code cat_}, con guiones). */
	static final Set<String> CATALOGOS = new TreeSet<>(Set.of(
			"nivel-oposicion", "rol", "estado-usuario", "estado-empresa", "estado-pregunta", "tipo-pregunta",
			"visibilidad", "origen-pregunta", "dificultad", "motivo-reporte", "estado-reporte",
			"resolucion-reporte", "tipo-enlace", "tipo-dato-convocatoria", "tipo-examen", "modo-examen",
			"estado-intento", "origen-respuesta", "tipo-token", "origen-cambio", "formato-importacion",
			"estado-importacion"));

	private final JdbcClient jdbc;

	/**
	 * @param jdbc cliente JDBC
	 */
	public ServicioCatalogo(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @return nombres de los catálogos disponibles
	 */
	public Set<String> nombres() {
		return CATALOGOS;
	}

	/**
	 * @param nombre nombre del catálogo, p. ej. {@code nivel-oposicion}
	 * @return valores activos ordenados
	 */
	@Cacheable(ConfiguracionCache.CATALOGOS)
	public List<ValorCatalogo> valores(String nombre) {
		if (!CATALOGOS.contains(nombre)) {
			throw ErrorNegocio.noEncontrado("un catálogo llamado", nombre);
		}
		String tabla = "cat_" + nombre.replace('-', '_');
		return jdbc.sql("SELECT id, codigo, nombre, descripcion, orden FROM " + tabla
				+ " WHERE activo = 1 ORDER BY orden, nombre")
				.query(ValorCatalogo.class)
				.list();
	}
}
