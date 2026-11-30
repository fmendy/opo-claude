package es.oposiciones.importacion;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.importacion.ImportacionDtos.Incidencia;
import es.oposiciones.importacion.ImportacionDtos.Lote;
import es.oposiciones.importacion.ImportacionDtos.VistaPrevia;
import es.oposiciones.importacion.ImportacionLote.EstadoImportacion;
import es.oposiciones.importacion.ImportacionLote.FormatoImportacion;
import es.oposiciones.importacion.LectorCsv.Fichero;
import es.oposiciones.importacion.LectorCsv.Fila;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaPeticion;
import es.oposiciones.pregunta.ServicioDuplicados;
import es.oposiciones.pregunta.ServicioPregunta;

/**
 * Importación de preguntas por CSV (plan §7.7).
 *
 * <ol>
 * <li><b>Subir:</b> se lee y valida cada fila con las mismas reglas que el alta manual, sin
 * crear nada; se guardan el fichero y los errores y avisos por fila.</li>
 * <li><b>Vista previa:</b> filas válidas, errores (fila, columna y motivo) y duplicados:
 * los idénticos (mismo hash normalizado que una pregunta existente o que otra fila) no se
 * importan; los parecidos (índice de texto completo) solo se avisan.</li>
 * <li><b>Confirmar:</b> en segundo plano, se vuelve a validar (el contenido pudo cambiar
 * entretanto) y cada pregunta se crea en su propia transacción, activa, con el importador
 * como autor y origen IMPORTACION en la auditoría. Un fallo en una fila no deshace las
 * demás.</li>
 * </ol>
 */
@Service
public class ServicioImportacion {

	/** Incidencias que se devuelven en la vista previa; el resto, en el CSV de errores. */
	static final int MAXIMO_INCIDENCIAS = 500;


	private static final Logger LOG = LoggerFactory.getLogger(ServicioImportacion.class);

	/** Excel en español necesita el BOM para reconocer UTF-8. */
	private static final String BOM = "﻿";

	/**
	 * Resultado de analizar una fila.
	 *
	 * @param fila        fila
	 * @param peticion    alta a crear, o {@code null} si no se importa
	 * @param incidencias errores y avisos
	 */
	private record Analisis(Fila fila, PreguntaPeticion peticion, List<Incidencia> incidencias) {
	}

	private final ImportacionLoteRepositorio lotes;
	private final ServicioPregunta preguntas;
	private final ServicioDuplicados duplicados;
	private final JdbcClient jdbc;
	private final JdbcTemplate plantillaJdbc;
	private final TransactionTemplate transaccion;
	private final Clock reloj;
	private final TaskExecutor ejecutor;

	/**
	 * @param lotes         repositorio de lotes
	 * @param preguntas     alta y validación de preguntas
	 * @param duplicados    detección de preguntas parecidas
	 * @param jdbc          consultas
	 * @param plantillaJdbc inserciones por lotes
	 * @param transaccion   transacciones explícitas al confirmar
	 * @param reloj         reloj UTC
	 * @param ejecutor      hilos (virtuales) para importar en segundo plano
	 */
	public ServicioImportacion(ImportacionLoteRepositorio lotes, ServicioPregunta preguntas,
			ServicioDuplicados duplicados, JdbcClient jdbc,
			JdbcTemplate plantillaJdbc, TransactionTemplate transaccion, Clock reloj,
			@Qualifier("applicationTaskExecutor") TaskExecutor ejecutor) {
		this.lotes = lotes;
		this.preguntas = preguntas;
		this.duplicados = duplicados;
		this.jdbc = jdbc;
		this.plantillaJdbc = plantillaJdbc;
		this.transaccion = transaccion;
		this.reloj = reloj;
		this.ejecutor = ejecutor;
	}

	/**
	 * @return plantilla CSV con la cabecera y dos ejemplos
	 */
	@PreAuthorize("hasAnyRole('OPOSITOR','ADMINISTRADOR')")
	public byte[] plantilla() {
		return csv(';', LectorCsv.COLUMNAS, List.of(
				List.of("TEST", "Según el artículo 1.3 de la Constitución, la forma política del Estado español es:",
						"La Monarquía parlamentaria", "La República federal", "La Monarquía absoluta",
						"Ninguna de las anteriores", "", "", "1", "Artículo 1.3 de la Constitución Española.", "", "",
						"OFICIAL", "Ejemplo: convocatoria 2024", "", ""),
				List.of("DESARROLLO", "Desarrolla el contenido del Título Preliminar de la Constitución.", "", "", "",
						"", "", "", "", "Guion orientativo: principios, símbolos, partidos y sindicatos...", "", "",
						"PROPIA", "", "", "")));
	}

	/**
	 * @return CSV con los ids de oposiciones, temas, categorías y normas que se pueden usar
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasAnyRole('OPOSITOR','ADMINISTRADOR')")
	public byte[] referencias() {
		List<List<String>> filas = new ArrayList<>();
		jdbc.sql("SELECT id, titulo FROM oposicion WHERE eliminado = 0 ORDER BY titulo").query().listOfRows()
				.forEach(f -> filas.add(List.of("OPOSICION", texto(f.get("id")), texto(f.get("titulo")), "", "")));
		jdbc.sql("""
				SELECT t.id, t.titulo, o.id AS oposicion_id, o.titulo AS oposicion FROM tema t
				  JOIN oposicion o ON o.id = t.oposicion_id AND o.eliminado = 0
				 WHERE t.eliminado = 0 ORDER BY o.titulo, t.orden, t.titulo""").query().listOfRows()
				.forEach(f -> filas.add(List.of("TEMA", texto(f.get("id")), texto(f.get("titulo")),
						texto(f.get("oposicion_id")), texto(f.get("oposicion")))));
		jdbc.sql("SELECT id, nombre FROM categoria WHERE eliminado = 0 AND empresa_id IS NULL ORDER BY nombre")
				.query().listOfRows()
				.forEach(f -> filas.add(List.of("CATEGORIA", texto(f.get("id")), texto(f.get("nombre")), "", "")));
		jdbc.sql("SELECT id, titulo FROM norma WHERE eliminado = 0 ORDER BY titulo").query().listOfRows()
				.forEach(f -> filas.add(List.of("NORMA", texto(f.get("id")), texto(f.get("titulo")), "", "")));
		return csv(';', List.of("tipo", "id", "nombre", "oposicion_id", "oposicion"), filas);
	}

	/**
	 * @return lotes del usuario, del más reciente al más antiguo
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasAnyRole('OPOSITOR','ADMINISTRADOR')")
	public List<Lote> mios() {
		return lotes.findTop50ByUsuarioIdOrderByIdDesc(UsuarioActual.id()).stream().map(ServicioImportacion::aDto)
				.toList();
	}

	/**
	 * Lee y valida el fichero sin crear preguntas. La validación de cada fila va en su
	 * propia transacción de lectura (un error de negocio no debe anular las demás); solo se
	 * guarda el lote al final.
	 *
	 * Excel, Aiken y GIFT se traducen antes al CSV canónico, que es lo que se guarda.
	 *
	 * @param nombreFichero nombre original
	 * @param contenido     bytes del fichero
	 * @param formato       CSV, EXCEL, AIKEN o GIFT ({@code null}: según la extensión)
	 * @param temaIds       temas para las filas que no los indican (Aiken y GIFT no los tienen)
	 * @param categoriaIds  categorías para las filas que no las indican
	 * @return vista previa
	 */
	@PreAuthorize("hasAnyRole('OPOSITOR','ADMINISTRADOR')")
	public VistaPrevia subir(String nombreFichero, byte[] contenido, String formato, List<Long> temaIds,
			List<Long> categoriaIds) {
		long usuario = UsuarioActual.id();
		FormatoImportacion f = FormatosImportacion.detectar(nombreFichero, formato);
		FormatosImportacion.Comunes comunes = new FormatosImportacion.Comunes(ids(temaIds), ids(categoriaIds));
		String texto = f == FormatoImportacion.CSV && comunes.equals(FormatosImportacion.Comunes.NINGUNO)
				? LectorCsv.decodificar(contenido)
				: FormatosImportacion.aCsv(f, contenido, comunes);
		Fichero fichero = LectorCsv.leer(texto);
		if (fichero.filas().isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("sin-filas", "El fichero solo tiene la cabecera.");
		}
		List<Analisis> analisis = analizar(fichero, usuario);
		return transaccion.execute(s -> {
			ImportacionLote lote = new ImportacionLote(f, usuario, nombreLimpio(nombreFichero), fichero.separador());
			lote.fijarRecuento(analisis.size(), (int) analisis.stream().filter(a -> a.peticion() != null).count());
			lotes.saveAndFlush(lote);
			jdbc.sql("INSERT INTO importacion_fichero (lote_id, contenido) VALUES (?, ?)").params(lote.getId(), texto)
					.update();
			guardarIncidencias(lote.getId(), analisis);
			return vista(lote);
		});
	}

	/**
	 * @param id lote propio
	 * @return vista previa o resultado
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasAnyRole('OPOSITOR','ADMINISTRADOR')")
	public VistaPrevia obtener(long id) {
		return vista(propio(lotes.findById(id), id));
	}

	/**
	 * Confirma la importación: pasa el lote a IMPORTANDO y crea las preguntas en segundo
	 * plano (1000 preguntas tardan del orden de medio minuto), con la misma identidad del
	 * usuario. El cliente consulta {@link #obtener} hasta que el estado sea IMPORTADA.
	 *
	 * @param id lote propio en estado VALIDADA
	 * @return lote en estado IMPORTANDO
	 */
	@PreAuthorize("hasAnyRole('OPOSITOR','ADMINISTRADOR')")
	public VistaPrevia confirmar(long id) {
		VistaPrevia vista = transaccion.execute(s -> {
			ImportacionLote l = propio(lotes.bloquear(id), id);
			if (l.getEstado() != EstadoImportacion.VALIDADA) {
				throw ErrorNegocio.reglaIncumplida("importacion-ya-confirmada", "Esta importación ya se confirmó.");
			}
			l.empezar();
			return vista(lotes.saveAndFlush(l));
		});
		long usuario = UsuarioActual.id();
		ejecutor.execute(new DelegatingSecurityContextRunnable(() -> importar(id, usuario)));
		return vista;
	}

	/**
	 * Crea las preguntas válidas, cada una en su transacción. No es transaccional en
	 * conjunto a propósito: un fallo en una fila no deshace las anteriores. Pase lo que
	 * pase, el lote termina en IMPORTADA con el recuento real.
	 */
	private void importar(long id, long usuario) {
		List<Analisis> analisis = new ArrayList<>();
		int creadas = 0;
		try {
			analisis.addAll(analizar(LectorCsv.leer(contenido(id)), usuario));
			for (int i = 0; i < analisis.size(); i++) {
				Analisis a = analisis.get(i);
				if (a.peticion() == null) {
					continue;
				}
				int fila = a.fila().numero();
				try {
					ContextoAuditoria.ejecutar(OrigenCambio.IMPORTACION, "Importación " + id + ", fila " + fila,
							() -> preguntas.crear(a.peticion()));
					creadas++;
				} catch (ErrorNegocio e) {
					analisis.set(i, conError(a, ConversorFila.error(fila, ConversorFila.columnaDe(e), e.getMessage())));
				} catch (RuntimeException e) {
					LOG.error("Error inesperado importando la fila {} del lote {}", fila, id, e);
					analisis.set(i, conError(a, ConversorFila.error(fila, null, "Error inesperado al guardar la fila.")));
				}
			}
		} catch (RuntimeException e) {
			LOG.error("La importación {} se ha interrumpido tras crear {} preguntas", id, creadas, e);
		} finally {
			int importadas = creadas;
			transaccion.executeWithoutResult(s -> {
				ImportacionLote l = lotes.findById(id).orElseThrow();
				l.fijarRecuento(analisis.isEmpty() ? l.getFilasTotales() : analisis.size(), importadas);
				l.terminar(importadas, reloj.instant());
				lotes.saveAndFlush(l);
				if (!analisis.isEmpty()) {
					jdbc.sql("DELETE FROM importacion_error WHERE lote_id = ?").param(id).update();
					guardarIncidencias(id, analisis);
				}
			});
			LOG.info("Importación {} terminada: {} preguntas creadas", id, importadas);
		}
	}

	/**
	 * Una importación que se estaba haciendo cuando se paró el servidor no terminará: queda
	 * IMPORTADA con las preguntas que llegaron a crearse (las que tienen en su revisión de alta el
	 * motivo de ese lote). Al volver a subir el fichero, esas se detectan como duplicadas y solo se
	 * importa el resto.
	 */
	@EventListener(ApplicationReadyEvent.class)
	void cerrarInterrumpidas() {
		List<Long> ids = jdbc.sql("SELECT id FROM importacion_lote WHERE estado_id = ?")
				.param(EstadoImportacion.IMPORTANDO.id()).query(Long.class).list();
		for (long id : ids) {
			int creadas = jdbc.sql("""
					SELECT COUNT(DISTINCT pa.id) FROM pregunta_aud pa
					  JOIN revision_auditoria r ON r.id = pa.revision_id
					 WHERE pa.tipo_revision = 0 AND r.motivo LIKE ?""")
					.param("Importación " + id + ", fila %").query(Integer.class).single();
			ContextoAuditoria.ejecutar(OrigenCambio.SISTEMA, "Importación " + id + " interrumpida por un reinicio",
					() -> transaccion.execute(s -> {
						ImportacionLote l = lotes.findById(id).orElseThrow();
						l.terminar(creadas, reloj.instant());
						return lotes.saveAndFlush(l);
					}));
			LOG.warn("La importación {} se interrumpió por un reinicio: queda IMPORTADA con {} preguntas creadas", id,
					creadas);
		}
	}

	/**
	 * Informe con solo las filas que no se importan (o no se importaron), con sus valores
	 * originales y una columna «errores», para corregirlas y volver a subirlas.
	 *
	 * @param id lote propio
	 * @return CSV
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasAnyRole('OPOSITOR','ADMINISTRADOR')")
	public byte[] erroresCsv(long id) {
		ImportacionLote lote = propio(lotes.findById(id), id);
		Map<Integer, String> mensajes = new LinkedHashMap<>();
		jdbc.sql("""
				SELECT fila, columna, mensaje FROM importacion_error
				 WHERE lote_id = ? AND bloqueante ORDER BY fila, id""").param(id).query().listOfRows()
				.forEach(f -> mensajes.merge(((Number) f.get("fila")).intValue(),
						(f.get("columna") == null ? "" : f.get("columna") + ": ") + f.get("mensaje"),
						(x, y) -> x + " | " + y));
		Fichero fichero = LectorCsv.leer(contenido(id));
		// La columna interna de los formatos traducidos no se devuelve: su motivo va en «errores»
		int interna = fichero.cabecera().indexOf(FormatosImportacion.ERROR_FORMATO);
		List<String> cabecera = new ArrayList<>(fichero.cabecera());
		if (interna >= 0) {
			cabecera.remove(interna);
		}
		cabecera.add("errores");
		List<List<String>> filas = fichero.filas().stream().filter(f -> mensajes.containsKey(f.numero())).map(f -> {
			List<String> valores = new ArrayList<>(f.originales());
			while (valores.size() < fichero.cabecera().size()) {
				valores.add("");
			}
			if (interna >= 0) {
				valores.remove(interna);
			}
			valores.add(mensajes.get(f.numero()));
			return (List<String>) valores;
		}).toList();
		return csv(lote.getSeparador().charAt(0), cabecera, filas);
	}

	private List<Analisis> analizar(Fichero fichero, long usuario) {
		Map<String, Integer> hashes = new HashMap<>();
		List<Analisis> resultado = new ArrayList<>();
		for (Fila fila : fichero.filas()) {
			ConversorFila.Conversion c = ConversorFila.convertir(fila);
			if (c.peticion() == null) {
				resultado.add(new Analisis(fila, null, c.errores()));
				continue;
			}
			int n = fila.numero();
			String hash;
			try {
				hash = preguntas.validar(c.peticion());
			} catch (ErrorNegocio e) {
				resultado.add(new Analisis(fila, null,
						List.of(ConversorFila.error(n, ConversorFila.columnaDe(e), e.getMessage()))));
				continue;
			}
			Integer repetida = hashes.putIfAbsent(hash, n);
			if (repetida != null) {
				resultado.add(new Analisis(fila, null, List.of(ConversorFila.error(n, "enunciado",
						"Repite la fila " + repetida + " (mismo enunciado y opciones): no se importará."))));
				continue;
			}
			Long igual = igual(hash, usuario);
			if (igual != null) {
				resultado.add(new Analisis(fila, null, List.of(new Incidencia(n, "enunciado",
						"Ya existe una pregunta idéntica (id " + igual + "): no se importará.", true, igual))));
				continue;
			}
			Long parecida = duplicados.parecida(c.peticion().enunciado(), usuario);
			resultado.add(new Analisis(fila, c.peticion(), parecida == null ? List.of()
					: List.of(new Incidencia(n, "enunciado", "Se parece a la pregunta " + parecida
							+ ". Revisa que no sea la misma; si lo es, quítala del fichero.", false, parecida))));
		}
		return resultado;
	}

	/** Pregunta con el mismo contenido normalizado que el importador puede ver. */
	private Long igual(String hash, long usuario) {
		return jdbc.sql("""
				SELECT p.id FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id
				 WHERE v.hash_normalizado = :hash AND p.eliminado = 0
				   AND (p.autor_id = :usuario OR (p.estado_id = 3 AND p.visibilidad_id = 3))
				 ORDER BY p.id LIMIT 1""").param("hash", hash).param("usuario", usuario)
				.query(Long.class).optional().orElse(null);
	}

	private static Analisis conError(Analisis a, Incidencia error) {
		List<Incidencia> incidencias = new ArrayList<>(a.incidencias());
		incidencias.add(error);
		return new Analisis(a.fila(), null, incidencias);
	}

	private void guardarIncidencias(long loteId, List<Analisis> analisis) {
		List<Incidencia> todas = analisis.stream().flatMap(a -> a.incidencias().stream()).toList();
		plantillaJdbc.batchUpdate("""
				INSERT INTO importacion_error (lote_id, fila, columna, mensaje, bloqueante, pregunta_relacionada_id)
				VALUES (?, ?, ?, ?, ?, ?)""", todas, 500, (ps, i) -> {
			ps.setLong(1, loteId);
			ps.setInt(2, i.fila());
			ps.setString(3, i.columna());
			ps.setString(4, i.mensaje().length() > 500 ? i.mensaje().substring(0, 497) + "..." : i.mensaje());
			ps.setBoolean(5, i.bloqueante());
			ps.setObject(6, i.preguntaRelacionadaId());
		});
	}

	private VistaPrevia vista(ImportacionLote lote) {
		long total = jdbc.sql("SELECT COUNT(*) FROM importacion_error WHERE lote_id = ?").param(lote.getId())
				.query(Long.class).single();
		List<Incidencia> incidencias = jdbc.sql("""
				SELECT fila, columna, mensaje, bloqueante, pregunta_relacionada_id FROM importacion_error
				 WHERE lote_id = ? ORDER BY fila, bloqueante DESC, id LIMIT ?""")
				.params(lote.getId(), MAXIMO_INCIDENCIAS).query((rs, i) -> new Incidencia(rs.getInt("fila"),
						rs.getString("columna"), rs.getString("mensaje"), rs.getBoolean("bloqueante"),
						rs.getObject("pregunta_relacionada_id", Long.class)))
				.list();
		return new VistaPrevia(aDto(lote), incidencias, (int) (total - incidencias.size()));
	}

	private String contenido(long loteId) {
		return jdbc.sql("SELECT contenido FROM importacion_fichero WHERE lote_id = ?").param(loteId)
				.query(String.class).single();
	}

	/** Solo el importador (o un administrador) ve su lote; a los demás, 404. */
	private static ImportacionLote propio(Optional<ImportacionLote> lote, long id) {
		return lote.filter(l -> l.getUsuarioId().equals(UsuarioActual.id()) || UsuarioActual.tieneRol("ADMINISTRADOR"))
				.orElseThrow(() -> ErrorNegocio.noEncontrado("importación", id));
	}

	private static Lote aDto(ImportacionLote l) {
		return new Lote(l.getId(), l.getNombreFichero(), l.getFormato().name(), l.getEstado().name(), l.getFilasTotales(),
				l.getFilasCorrectas(), l.getFilasErroneas(), l.getFilasImportadas(), l.getFechaCreacion(),
				l.getFechaConfirmacion());
	}

	private static String nombreLimpio(String nombre) {
		String limpio = nombre == null ? "" : Path.of(nombre.replace('\\', '/')).getFileName().toString().strip();
		if (limpio.isEmpty()) {
			return "importacion.csv";
		}
		return limpio.length() > 255 ? limpio.substring(0, 255) : limpio;
	}

	private static String ids(List<Long> ids) {
		return ids == null ? "" : String.join("|", ids.stream().distinct().map(String::valueOf).toList());
	}

	private static String texto(Object valor) {
		return valor == null ? "" : valor.toString();
	}

	private static byte[] csv(char separador, List<String> cabecera, List<List<String>> filas) {
		StringWriter salida = new StringWriter().append(BOM);
		CSVFormat formato = CSVFormat.DEFAULT.builder().setDelimiter(separador).setRecordSeparator("\r\n").get();
		try (CSVPrinter impresora = new CSVPrinter(salida, formato)) {
			impresora.printRecord(cabecera);
			for (List<String> f : filas) {
				impresora.printRecord(f);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return salida.toString().getBytes(StandardCharsets.UTF_8);
	}
}
