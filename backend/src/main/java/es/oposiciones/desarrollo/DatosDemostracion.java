package es.oposiciones.desarrollo;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import es.oposiciones.auditoria.ContextoAuditoria;
import es.oposiciones.auditoria.OrigenCambio;
import es.oposiciones.paquete.CargadorPaquete;
import es.oposiciones.paquete.CargadorPaquete.ResultadoCarga;
import es.oposiciones.paquete.ContextoSistema;
import es.oposiciones.paquete.FormatoPaquete;
import es.oposiciones.paquete.FormatoPaquete.Paquete;
import tools.jackson.databind.json.JsonMapper;

/**
 * Carga al arrancar el contenido inicial incluido en la aplicación,
 * {@code demo/datos-demostracion.json}, que es un paquete de contenido (ver
 * {@link FormatoPaquete}): las oposiciones de la Administración General del Estado del INAP con
 * su temario oficial, la convocatoria de 2025 y los ejercicios del 23 de mayo de 2026; el Cuerpo
 * Técnico de Hacienda con su programa, sus preguntas propias y sus primeros ejercicios de 2026;
 * las normas citadas, las categorías y plantillas públicas de simulacro. Cada pregunta con
 * fundamento legal cita el artículo vigente y enlaza a él en el BOE.
 *
 * <p>Lo aplica {@link CargadorPaquete} como usuario sistema con origen SISTEMA: crea lo que falte
 * y actualiza, por su clave estable, las preguntas cuya entrada haya cambiado. Los mismos paquetes
 * se pueden subir desde la administración ({@code /admin/paquetes}) con vista previa.</p>
 *
 * <p>Se activa con {@code opo.datos-demo.habilitado=true}: siempre en el perfil {@code dev} y, con
 * {@code OPO_DATOS_DEMO=true}, en preproducción o para cargar el contenido inicial en
 * producción.</p>
 */
@Component
@ConditionalOnBooleanProperty("opo.datos-demo.habilitado")
public class DatosDemostracion implements ApplicationRunner {

	private static final Logger LOG = LoggerFactory.getLogger(DatosDemostracion.class);

	private final JsonMapper json;
	private final CargadorPaquete cargador;

	/**
	 * @param json     lector del fichero
	 * @param cargador aplica el paquete
	 */
	public DatosDemostracion(JsonMapper json, CargadorPaquete cargador) {
		this.json = json;
		this.cargador = cargador;
	}

	@Override
	public void run(ApplicationArguments args) {
		aplicar(leer());
	}

	/**
	 * Aplica el contenido como administrador del sistema, con origen SISTEMA.
	 *
	 * @param paquete contenido (normalmente el fichero; las pruebas pasan variantes)
	 * @return lo creado, lo actualizado y los errores
	 */
	ResultadoCarga aplicar(Paquete paquete) {
		ResultadoCarga r = ContextoSistema.comoAdministrador(() -> ContextoAuditoria.ejecutar(OrigenCambio.SISTEMA,
				"Datos de demostración", () -> cargador.aplicar(paquete)));
		if (r.creados() > 0 || r.actualizadas() > 0) {
			LOG.info("Datos de demostración: {} elementos nuevos y {} preguntas actualizadas ({} oposiciones y {}"
					+ " preguntas en el fichero)", r.creados(), r.actualizadas(), paquete.oposiciones().size(),
					paquete.preguntas().size());
		}
		r.errores().forEach(e -> LOG.warn("Datos de demostración: {}: {}", e.elemento(), e.mensaje()));
		return r;
	}

	/** @return el fichero, con su estructura comprobada */
	Paquete leer() {
		Paquete paquete;
		try (InputStream entrada = new ClassPathResource("demo/datos-demostracion.json").getInputStream()) {
			paquete = json.readValue(entrada, Paquete.class);
		} catch (IOException e) {
			throw new UncheckedIOException("No se puede leer demo/datos-demostracion.json", e);
		}
		FormatoPaquete.comprobar(paquete);
		return paquete;
	}
}
