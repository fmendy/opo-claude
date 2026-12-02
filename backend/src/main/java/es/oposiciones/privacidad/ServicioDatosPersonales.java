package es.oposiciones.privacidad;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.seguridad.UsuarioActual;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Derecho de acceso y portabilidad (plan §6): todos los datos del usuario en JSON o en CSV
 * (un fichero por apartado dentro de un ZIP). Consultas de solo lectura en SQL sobre las
 * tablas de cada módulo; los tokens no se incluyen (solo guardan resúmenes criptográficos).
 */
@Service
public class ServicioDatosPersonales {

	/** Apartado del fichero y consulta que lo llena (parámetro {@code :usuario}). */
	private static final Map<String, String> APARTADOS = new LinkedHashMap<>();

	static {
		APARTADOS.put("cuenta", """
				SELECT u.id, u.nick, u.email, u.alias_telegram, u.telegram_chat_id IS NOT NULL AS telegram_vinculado,
				       u.fecha_creacion, u.ultimo_acceso,
				       (SELECT GROUP_CONCAT(r.codigo ORDER BY r.codigo) FROM usuario_rol ur JOIN cat_rol r ON r.id = ur.rol_id
				         WHERE ur.usuario_id = u.id) AS roles
				  FROM usuario u WHERE u.id = :usuario""");
		APARTADOS.put("consentimientos", """
				SELECT version_politica, fecha, aceptado FROM consentimiento WHERE usuario_id = :usuario ORDER BY fecha""");
		APARTADOS.put("respuestas", """
				SELECT r.fecha, v.pregunta_id, r.pregunta_version_id, r.opcion_id, r.acierto, r.dudosa, r.tiempo_ms, o.codigo AS origen,
				       (SELECT k.codigo FROM cat_canal_respuesta k WHERE k.id = r.canal_id) AS canal,
				       r.intento_id
				  FROM respuesta_usuario r JOIN pregunta_version v ON v.id = r.pregunta_version_id
				  JOIN cat_origen_respuesta o ON o.id = r.origen_id
				 WHERE r.usuario_id = :usuario ORDER BY r.fecha""");
		APARTADOS.put("examenes", """
				SELECT i.id, i.titulo, i.examen_oficial_id, i.plantilla_id, i.fecha_inicio, i.fecha_fin, i.aciertos, i.fallos,
				       i.blancos, i.nota, i.nota_maxima
				  FROM intento_examen i WHERE i.usuario_id = :usuario ORDER BY i.fecha_inicio""");
		APARTADOS.put("repaso", """
				SELECT pregunta_id, caja, proxima_revision, aciertos, fallos, fecha_ultima_respuesta FROM repaso_pregunta WHERE usuario_id = :usuario
				 ORDER BY pregunta_id""");
		APARTADOS.put("marcadores", """
				SELECT pregunta_id, fecha FROM pregunta_marcada WHERE usuario_id = :usuario ORDER BY fecha""");
		APARTADOS.put("notas", """
				SELECT pregunta_id, texto, fecha_modificacion FROM nota_pregunta WHERE usuario_id = :usuario ORDER BY pregunta_id""");
		APARTADOS.put("progreso", """
				SELECT activa, objetivo_diario FROM preferencia_progreso WHERE usuario_id = :usuario""");
		APARTADOS.put("mis_oposiciones", """
				SELECT o.id, o.titulo, uo.fecha_creacion FROM usuario_oposicion uo JOIN oposicion o ON o.id = uo.oposicion_id
				 WHERE uo.usuario_id = :usuario ORDER BY o.titulo""");
		APARTADOS.put("planes_estudio", """
				SELECT p.id, c.titulo AS convocatoria, p.fecha_inicio, p.fecha_examen, p.semanas_repaso, t.titulo AS tema,
				       e.semana, e.fecha_completado
				  FROM plan_estudio p JOIN convocatoria c ON c.id = p.convocatoria_id
				  JOIN plan_estudio_tema e ON e.plan_id = p.id JOIN tema t ON t.id = e.tema_id
				 WHERE p.usuario_id = :usuario ORDER BY p.id, e.semana, e.orden""");
		APARTADOS.put("avisos", """
				SELECT plazos, plan_semanal, fecha_modificacion FROM preferencia_aviso WHERE usuario_id = :usuario""");
		APARTADOS.put("preferencias_repaso", """
				SELECT limite_diario, solo_fallos, fecha_modificacion FROM preferencia_repaso WHERE usuario_id = :usuario""");
		APARTADOS.put("filtros_practica", """
				SELECT nombre, filtros, fecha FROM filtro_practica WHERE usuario_id = :usuario ORDER BY nombre""");
		APARTADOS.put("sesiones_estudio", """
				SELECT inicio, duracion_segundos, origen, tema_id, nota FROM sesion_estudio WHERE usuario_id = :usuario
				 ORDER BY inicio""");
		APARTADOS.put("cuaderno_errores", """
				SELECT pregunta_id, motivo, fecha FROM motivo_fallo WHERE usuario_id = :usuario ORDER BY fecha""");
		APARTADOS.put("preguntas_telegram", """
				SELECT b.fecha_envio, b.pregunta_id, b.modo, b.dudosa, b.opcion_id, b.fecha_respuesta FROM pregunta_bot b
				 WHERE b.usuario_id = :usuario ORDER BY b.fecha_envio""");
		APARTADOS.put("medallas", """
				SELECT m.codigo, mu.fecha_obtencion FROM medalla_usuario mu JOIN cat_medalla m ON m.id = mu.medalla_id
				 WHERE mu.usuario_id = :usuario ORDER BY mu.fecha_obtencion""");
		APARTADOS.put("preguntas_propias", """
				SELECT p.id, v.enunciado, p.fecha_creacion, p.empresa_id FROM pregunta p
				  LEFT JOIN pregunta_version v ON v.id = p.version_actual_id
				 WHERE p.autor_id = :usuario AND p.eliminado = 0 ORDER BY p.id""");
		APARTADOS.put("plantillas", """
				SELECT id, titulo, aleatoria, num_preguntas, fecha_creacion FROM plantilla_examen
				 WHERE autor_id = :usuario AND eliminado = 0 ORDER BY id""");
		APARTADOS.put("reportes", """
				SELECT pregunta_id, comentario, fecha_creacion FROM reporte_pregunta WHERE usuario_id = :usuario
				 ORDER BY fecha_creacion""");
		APARTADOS.put("importaciones", """
				SELECT id, nombre_fichero, fecha_creacion FROM importacion_lote WHERE usuario_id = :usuario ORDER BY id""");
		APARTADOS.put("empresas", """
				SELECT e.nombre, r.codigo AS rol, eu.fecha_creacion AS desde FROM empresa_usuario eu
				  JOIN empresa e ON e.id = eu.empresa_id JOIN cat_rol_empresa r ON r.id = eu.rol_id
				 WHERE eu.usuario_id = :usuario""");
		APARTADOS.put("grupos", """
				SELECT g.titulo AS grupo, e.nombre AS empresa, gm.fecha_creacion AS desde FROM grupo_miembro gm
				  JOIN grupo g ON g.id = gm.grupo_id JOIN empresa e ON e.id = g.empresa_id
				 WHERE gm.usuario_id = :usuario""");
		APARTADOS.put("invitaciones", """
				SELECT g.titulo AS grupo, e.nombre AS empresa, s.codigo AS estado, i.fecha_creacion, i.fecha_respuesta
				  FROM invitacion_grupo i JOIN grupo g ON g.id = i.grupo_id JOIN empresa e ON e.id = g.empresa_id
				  JOIN cat_estado_invitacion s ON s.id = i.estado_id
				 WHERE i.usuario_id = :usuario ORDER BY i.fecha_creacion""");
		APARTADOS.put("contacto", """
				SELECT nombre, email, asunto, mensaje, fecha_creacion, atendido FROM mensaje_contacto
				 WHERE usuario_id = :usuario ORDER BY fecha_creacion""");
	}

	private final JdbcClient jdbc;
	private final JsonMapper json;

	/**
	 * @param jdbc consultas
	 * @param json serializador JSON
	 */
	public ServicioDatosPersonales(JdbcClient jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	/**
	 * @return datos del usuario actual por apartado
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public Map<String, List<Map<String, Object>>> datos() {
		long usuario = UsuarioActual.id();
		Map<String, List<Map<String, Object>>> datos = new LinkedHashMap<>();
		APARTADOS.forEach((nombre, sql) -> datos.put(nombre, jdbc.sql(sql).param("usuario", usuario).query().listOfRows()));
		return datos;
	}

	/**
	 * @return datos del usuario actual en JSON legible
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public byte[] json() {
		return json.rebuild().enable(SerializationFeature.INDENT_OUTPUT).build().writeValueAsBytes(datos());
	}

	/**
	 * @return ZIP con un CSV (UTF-8 con BOM, separado por {@code ;}) por apartado
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public byte[] csv() {
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(salida, StandardCharsets.UTF_8)) {
			escribirCsv(zip, datos());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return salida.toByteArray();
	}

	/**
	 * Los datos (en JSON o en un CSV por apartado) y, junto a ellos, {@code index.html}: una página que
	 * se abre sin conexión y los muestra por apartados, con buscador. La página lleva los datos dentro
	 * (un navegador no deja que un fichero local lea otro), escapados para que ningún texto del usuario
	 * pueda cerrar el bloque en que van, y los pinta siempre como texto.
	 *
	 * @param csv si los datos van en CSV (si no, en JSON)
	 * @return ZIP con los datos y el visor
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("isAuthenticated()")
	public byte[] conVisor(boolean csv) {
		Map<String, List<Map<String, Object>>> datos = datos();
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(salida, StandardCharsets.UTF_8)) {
			if (csv) {
				escribirCsv(zip, datos);
			} else {
				zip.putNextEntry(new ZipEntry("mis-datos.json"));
				zip.write(json.rebuild().enable(SerializationFeature.INDENT_OUTPUT).build().writeValueAsBytes(datos));
				zip.closeEntry();
			}
			zip.putNextEntry(new ZipEntry("index.html"));
			zip.write(visor(datos).getBytes(StandardCharsets.UTF_8));
			zip.closeEntry();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return salida.toByteArray();
	}

	/** Página del visor con los datos incrustados. */
	String visor(Map<String, List<Map<String, Object>>> datos) {
		String plantilla;
		try (var entrada = new org.springframework.core.io.ClassPathResource("privacidad/visor-datos.html").getInputStream()) {
			plantilla = new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		// «<» escapado: ningún texto puede cerrar el <script> que contiene los datos
		String incrustado = json.writeValueAsString(datos).replace("<", "\\u003c");
		return plantilla.replace("/*DATOS*/", incrustado);
	}

	private void escribirCsv(ZipOutputStream zip, Map<String, List<Map<String, Object>>> datos) throws IOException {
		for (var apartado : datos.entrySet()) {
			zip.putNextEntry(new ZipEntry(apartado.getKey() + ".csv"));
			zip.write(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF });
			OutputStreamWriter escritor = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
			List<String> columnas = columnas(apartado.getKey(), apartado.getValue());
			CSVPrinter csv = new CSVPrinter(escritor, CSVFormat.DEFAULT.builder().setDelimiter(';')
					.setHeader(columnas.toArray(String[]::new)).get());
			for (Map<String, Object> fila : apartado.getValue()) {
				csv.printRecord(columnas.stream().map(fila::get).toList());
			}
			csv.flush();
			zip.closeEntry();
		}
	}

	/** Columnas del apartado: las de la primera fila o, si está vacío, las que devuelve la consulta. */
	private List<String> columnas(String apartado, List<Map<String, Object>> filas) {
		if (!filas.isEmpty()) {
			return List.copyOf(filas.getFirst().keySet());
		}
		return jdbc.sql("SELECT * FROM (" + APARTADOS.get(apartado) + ") x LIMIT 0").param("usuario", -1L)
				.query((org.springframework.jdbc.core.ResultSetExtractor<List<String>>) rs -> {
					List<String> nombres = new java.util.ArrayList<>();
					var meta = rs.getMetaData();
					for (int c = 1; c <= meta.getColumnCount(); c++) {
						nombres.add(meta.getColumnLabel(c));
					}
					return nombres;
				});
	}
}
