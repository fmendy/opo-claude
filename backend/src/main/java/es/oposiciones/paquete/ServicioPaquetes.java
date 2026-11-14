package es.oposiciones.paquete;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.Tokens;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.paquete.CargadorPaquete.ResultadoCarga;
import es.oposiciones.paquete.FormatoPaquete.Paquete;
import es.oposiciones.paquete.PaqueteDtos.DiferenciasPaquete;
import es.oposiciones.paquete.PaqueteDtos.PaqueteDetalle;
import es.oposiciones.paquete.PaqueteDtos.PaqueteResumen;
import es.oposiciones.paquete.PaqueteDtos.ResultadoPaquete;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Paquetes de contenido desde la administración: subir un paquete lo analiza y guarda la vista
 * previa sin cambiar nada; aplicarlo lo carga en segundo plano con {@link CargadorPaquete} como
 * usuario sistema (origen IMPORTACION, con el paquete y el administrador en el motivo); y la
 * exportación genera un paquete con el contenido actual. Solo se aplica un paquete a la vez; si el
 * servidor se reinicia mientras se aplica, el paquete queda como FALLIDO.
 */
@Service
public class ServicioPaquetes {

	private static final Logger LOG = LoggerFactory.getLogger(ServicioPaquetes.class);

	/** Estados de {@code cat_estado_paquete} (ids del seed de V26). */
	enum EstadoPaquete {
		ANALIZADO(1), APLICANDO(2), APLICADO(3), FALLIDO(4), DESCARTADO(5);

		private final long id;

		EstadoPaquete(long id) {
			this.id = id;
		}

		static EstadoPaquete de(long id) {
			for (EstadoPaquete e : values()) {
				if (e.id == id) {
					return e;
				}
			}
			throw new IllegalArgumentException("Estado de paquete desconocido: " + id);
		}
	}

	private static final String COLUMNAS = """
			SELECT p.id, p.nombre, p.estado_id, p.fecha_creacion, c.nick AS creado, p.fecha_modificacion,
			       m.nick AS modificado, p.diferencias, p.resultado
			  FROM paquete_contenido p
			  LEFT JOIN usuario c ON c.id = p.creado_por LEFT JOIN usuario m ON m.id = p.modificado_por""";

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final AnalizadorPaquete analizador;
	private final CargadorPaquete cargador;
	private final ExportadorPaquete exportador;
	private final TransactionTemplate transaccion;
	private final Clock reloj;
	private final TaskExecutor ejecutor;
	private final AtomicBoolean aplicando = new AtomicBoolean();

	/**
	 * @param jdbc        tabla de paquetes
	 * @param json        lectura del paquete y de su vista previa
	 * @param analizador  vista previa
	 * @param cargador    aplicación
	 * @param exportador  exportación
	 * @param transaccion cambio de estado con bloqueo
	 * @param reloj       reloj UTC
	 * @param ejecutor    hilos (virtuales) para aplicar en segundo plano
	 */
	ServicioPaquetes(JdbcClient jdbc, JsonMapper json, AnalizadorPaquete analizador, CargadorPaquete cargador,
			ExportadorPaquete exportador, TransactionTemplate transaccion, Clock reloj,
			@Qualifier("applicationTaskExecutor") TaskExecutor ejecutor) {
		this.jdbc = jdbc;
		this.json = json;
		this.analizador = analizador;
		this.cargador = cargador;
		this.exportador = exportador;
		this.transaccion = transaccion;
		this.reloj = reloj;
		this.ejecutor = ejecutor;
	}

	/**
	 * Lee el paquete, comprueba su estructura y guarda lo que cambiaría. No modifica el contenido.
	 *
	 * @param nombre    nombre del fichero
	 * @param contenido JSON en UTF-8
	 * @return paquete ANALIZADO con su vista previa
	 * @throws ErrorNegocio 422 {@code paquete-invalido} si no es un paquete válido
	 */
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public PaqueteDetalle subir(String nombre, byte[] contenido) {
		Paquete paquete = leer(contenido);
		DiferenciasPaquete diferencias = analizador.analizar(paquete);
		GeneratedKeyHolder clave = new GeneratedKeyHolder();
		jdbc.sql("""
				INSERT INTO paquete_contenido (nombre, huella, estado_id, contenido, diferencias, creado_por, fecha_creacion)
				VALUES (?, ?, ?, ?, ?, ?, ?)""")
				.params(nombre == null || nombre.isBlank() ? "paquete.json" : nombre.strip(),
						Tokens.hash(new String(contenido, StandardCharsets.UTF_8)), EstadoPaquete.ANALIZADO.id,
						new String(contenido, StandardCharsets.UTF_8), json.writeValueAsString(diferencias),
						UsuarioActual.id(), reloj.instant())
				.update(clave);
		return obtener(clave.getKey().longValue());
	}

	/** @return los últimos 50 paquetes, del más reciente al más antiguo */
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public List<PaqueteResumen> listar() {
		return jdbc.sql(COLUMNAS + " ORDER BY p.id DESC LIMIT 50").query((rs, n) -> detalle(rs).paquete()).list();
	}

	/**
	 * @param id paquete
	 * @return paquete con su vista previa y, si ya se aplicó, su resultado
	 */
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public PaqueteDetalle obtener(long id) {
		return jdbc.sql(COLUMNAS + " WHERE p.id = ?").param(id).query((rs, n) -> detalle(rs)).optional()
				.orElseThrow(() -> ErrorNegocio.noEncontrado("paquete", id));
	}

	/**
	 * Empieza a aplicar el paquete en segundo plano; el cliente consulta {@link #obtener} hasta que
	 * el estado sea APLICADO o FALLIDO.
	 *
	 * @param id paquete ANALIZADO
	 * @return paquete APLICANDO
	 */
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public PaqueteDetalle aplicar(long id) {
		if (!aplicando.compareAndSet(false, true)) {
			throw new ErrorNegocio(HttpStatus.CONFLICT, "paquete-en-curso", "Ya se está aplicando otro paquete.");
		}
		try {
			transaccion.executeWithoutResult(s -> {
				EstadoPaquete estado = estado(jdbc.sql("SELECT estado_id FROM paquete_contenido WHERE id = ? FOR UPDATE")
						.param(id).query(Long.class).optional(), id);
				if (estado != EstadoPaquete.ANALIZADO) {
					throw ErrorNegocio.reglaIncumplida("paquete-no-aplicable",
							"Solo se puede aplicar un paquete analizado que no se haya aplicado ni descartado.");
				}
				cambiarEstado(id, EstadoPaquete.APLICANDO, null);
			});
		} catch (RuntimeException e) {
			aplicando.set(false);
			throw e;
		}
		String nick = jdbc.sql("SELECT nick FROM usuario WHERE id = ?").param(UsuarioActual.id()).query(String.class).single();
		ejecutor.execute(() -> ejecutar(id, nick));
		return obtener(id);
	}

	/**
	 * @param id paquete ANALIZADO
	 * @return paquete DESCARTADO (sin su contenido, que deja de guardarse)
	 */
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public PaqueteDetalle descartar(long id) {
		transaccion.executeWithoutResult(s -> {
			EstadoPaquete estado = estado(jdbc.sql("SELECT estado_id FROM paquete_contenido WHERE id = ? FOR UPDATE")
					.param(id).query(Long.class).optional(), id);
			if (estado != EstadoPaquete.ANALIZADO) {
				throw ErrorNegocio.reglaIncumplida("paquete-no-descartable",
						"Solo se puede descartar un paquete analizado que no se haya aplicado.");
			}
			cambiarEstado(id, EstadoPaquete.DESCARTADO, null);
			jdbc.sql("UPDATE paquete_contenido SET contenido = NULL WHERE id = ?").param(id).update();
		});
		return obtener(id);
	}

	/**
	 * Exportación del contenido actual en formato de paquete.
	 *
	 * @param nombre    nombre del fichero
	 * @param contenido JSON
	 * @param preguntas preguntas exportadas
	 * @param avisos    lo que el formato no puede expresar
	 */
	public record Exportacion(String nombre, byte[] contenido, int preguntas, List<String> avisos) {
	}

	/**
	 * @param oposicionId solo esta oposición (null: todo el contenido)
	 * @return el paquete
	 */
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Exportacion exportar(Long oposicionId) {
		if (oposicionId != null && jdbc.sql("SELECT COUNT(*) FROM oposicion WHERE id = ? AND eliminado = 0")
				.param(oposicionId).query(Long.class).single() == 0) {
			throw ErrorNegocio.noEncontrado("oposicion", oposicionId);
		}
		try {
			ExportadorPaquete.Exportacion e = exportador.exportar(oposicionId);
			return new Exportacion(e.nombre(), e.contenido(), e.preguntas(), e.avisos());
		} catch (IllegalArgumentException e) {
			throw ErrorNegocio.reglaIncumplida("exportacion-incoherente",
					"El contenido actual no se puede exportar como paquete: " + e.getMessage());
		}
	}

	/** Un paquete que se estaba aplicando cuando se paró el servidor no terminará: queda FALLIDO. */
	@EventListener(ApplicationReadyEvent.class)
	void marcarInterrumpidos() {
		int n = jdbc.sql("UPDATE paquete_contenido SET estado_id = ?, resultado = ? WHERE estado_id = ?")
				.params(EstadoPaquete.FALLIDO.id, json.writeValueAsString(new ResultadoPaquete(0, 0, List.of(),
						"Se interrumpió al reiniciarse el servidor. Parte del paquete puede haberse aplicado: vuelve a"
								+ " subirlo para ver qué falta.")), EstadoPaquete.APLICANDO.id)
				.update();
		if (n > 0) {
			LOG.warn("{} paquetes de contenido interrumpidos por el reinicio quedan como FALLIDO", n);
		}
	}

	private void ejecutar(long id, String nick) {
		ResultadoPaquete resultado;
		EstadoPaquete fin;
		try {
			Paquete paquete = leer(jdbc.sql("SELECT contenido FROM paquete_contenido WHERE id = ?").param(id)
					.query(String.class).single().getBytes(StandardCharsets.UTF_8));
			String nombre = jdbc.sql("SELECT nombre FROM paquete_contenido WHERE id = ?").param(id).query(String.class).single();
			ResultadoCarga r = ContextoSistema.comoAdministrador(() -> ContextoAuditoria.ejecutar(OrigenCambio.IMPORTACION,
					"Paquete de contenido " + id + " (" + nombre + "), aplicado por " + nick, () -> cargador.aplicar(paquete)));
			resultado = new ResultadoPaquete(r.creados(), r.actualizadas(), r.errores(), null);
			fin = EstadoPaquete.APLICADO;
			LOG.info("Paquete de contenido {} aplicado: {} elementos nuevos, {} preguntas actualizadas, {} errores",
					id, r.creados(), r.actualizadas(), r.errores().size());
		} catch (RuntimeException e) {
			LOG.error("El paquete de contenido {} se ha interrumpido", id, e);
			resultado = new ResultadoPaquete(0, 0, List.of(), "Se interrumpió por un error inesperado. Parte del paquete"
					+ " puede haberse aplicado: vuelve a subirlo para ver qué falta.");
			fin = EstadoPaquete.FALLIDO;
		}
		try {
			jdbc.sql("UPDATE paquete_contenido SET estado_id = ?, resultado = ? WHERE id = ?")
					.params(fin.id, json.writeValueAsString(resultado), id).update();
		} finally {
			aplicando.set(false);
		}
	}

	private Paquete leer(byte[] contenido) {
		Paquete paquete;
		try {
			paquete = json.readValue(contenido, Paquete.class);
		} catch (JacksonException e) {
			throw ErrorNegocio.reglaIncumplida("paquete-invalido",
					"El fichero no es un paquete de contenido válido: " + e.getOriginalMessage());
		}
		if (paquete == null) {
			throw ErrorNegocio.reglaIncumplida("paquete-invalido", "El fichero está vacío.");
		}
		try {
			FormatoPaquete.comprobar(paquete);
		} catch (IllegalArgumentException e) {
			throw ErrorNegocio.reglaIncumplida("paquete-invalido", e.getMessage());
		}
		return paquete;
	}

	private void cambiarEstado(long id, EstadoPaquete estado, String resultado) {
		jdbc.sql("""
				UPDATE paquete_contenido SET estado_id = ?, resultado = COALESCE(?, resultado), modificado_por = ?,
				       fecha_modificacion = ? WHERE id = ?""")
				.params(estado.id, resultado, UsuarioActual.id(), reloj.instant(), id).update();
	}

	private static EstadoPaquete estado(Optional<Long> estado, long id) {
		return EstadoPaquete.de(estado.orElseThrow(() -> ErrorNegocio.noEncontrado("paquete", id)));
	}

	private PaqueteDetalle detalle(ResultSet rs) throws SQLException {
		DiferenciasPaquete diferencias = json.readValue(rs.getString("diferencias"), DiferenciasPaquete.class);
		String resultado = rs.getString("resultado");
		PaqueteResumen resumen = new PaqueteResumen(rs.getLong("id"), rs.getString("nombre"),
				EstadoPaquete.de(rs.getLong("estado_id")).name(), rs.getTimestamp("fecha_creacion").toInstant(),
				rs.getString("creado"),
				rs.getTimestamp("fecha_modificacion") == null ? null : rs.getTimestamp("fecha_modificacion").toInstant(),
				rs.getString("modificado"), diferencias.resumen());
		return new PaqueteDetalle(resumen, diferencias,
				resultado == null ? null : json.readValue(resultado, ResultadoPaquete.class));
	}
}
