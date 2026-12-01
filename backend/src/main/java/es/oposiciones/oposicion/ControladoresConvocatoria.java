package es.oposiciones.oposicion;

import java.net.URI;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaDto;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaPeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaResumen;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Controladores REST de convocatorias: consulta pública y mantenimiento de administración.
 */
public final class ControladoresConvocatoria {

	private ControladoresConvocatoria() {
	}

	/** Consulta pública (también anónimos). */
	@RestController
	@RequestMapping("/api/v1")
	@Tag(name = "Oposiciones")
	public static class Publico {

		private final ServicioConvocatoria servicio;
		private final String urlFrontend;

		/**
		 * @param servicio    servicio de convocatorias
		 * @param urlFrontend dirección de la web (enlaces del calendario)
		 */
		public Publico(ServicioConvocatoria servicio, @Value("${opo.seguridad.url-frontend}") String urlFrontend) {
			this.servicio = servicio;
			this.urlFrontend = urlFrontend;
		}

		/**
		 * @param id oposición
		 * @return convocatorias de una oposición activa
		 */
		@GetMapping("/oposiciones/{id}/convocatorias")
		@Operation(operationId = "listarConvocatorias", summary = "Convocatorias de una oposición")
		public List<ConvocatoriaResumen> listar(@PathVariable long id) {
			return servicio.listar(id, true);
		}

		/**
		 * @param id convocatoria
		 * @return detalle con enlaces y datos de interés
		 */
		@GetMapping("/convocatorias/{id}")
		@Operation(operationId = "obtenerConvocatoria", summary = "Detalle de una convocatoria")
		public ConvocatoriaDto obtener(@PathVariable long id) {
			return servicio.obtener(id, true);
		}

		/**
		 * @param id convocatoria
		 * @return fichero iCalendar con el plazo de solicitud
		 */
		@GetMapping("/convocatorias/{id}/calendario")
		@Operation(operationId = "calendarioConvocatoria", summary = "Plazo de solicitud en formato iCalendar (.ics)")
		public ResponseEntity<byte[]> calendario(@PathVariable long id) {
			return servicio.calendario(id, urlFrontend).respuesta("plazo-convocatoria-" + id);
		}
	}

	/** Mantenimiento: solo administradores. */
	@RestController
	@RequestMapping("/api/v1/admin")
	@Tag(name = "Administración: convocatorias")
	public static class Admin {

		private final ServicioConvocatoria servicio;

		/**
		 * @param servicio servicio de convocatorias
		 */
		public Admin(ServicioConvocatoria servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param id oposición
		 * @return convocatorias aunque la oposición esté inactiva
		 */
		@GetMapping("/oposiciones/{id}/convocatorias")
		@Operation(operationId = "adminListarConvocatorias", summary = "Convocatorias de una oposición")
		public List<ConvocatoriaResumen> listar(@PathVariable long id) {
			return servicio.listar(id, false);
		}

		/**
		 * @param id convocatoria
		 * @return detalle
		 */
		@GetMapping("/convocatorias/{id}")
		@Operation(operationId = "adminObtenerConvocatoria", summary = "Detalle de una convocatoria")
		public ConvocatoriaDto obtener(@PathVariable long id) {
			return servicio.obtener(id, false);
		}

		/**
		 * @param peticion datos con {@code oposicionId}
		 * @return 201 con la convocatoria
		 */
		@PostMapping("/convocatorias")
		@Operation(operationId = "adminCrearConvocatoria", summary = "Crea una convocatoria con enlaces y datos")
		public ResponseEntity<ConvocatoriaDto> crear(@Valid @RequestBody ConvocatoriaPeticion peticion) {
			ConvocatoriaDto c = servicio.crear(peticion);
			return ResponseEntity.created(URI.create("/api/v1/convocatorias/" + c.id())).body(c);
		}

		/**
		 * @param id       convocatoria
		 * @param peticion datos con la versión leída
		 * @return convocatoria modificada
		 */
		@PutMapping("/convocatorias/{id}")
		@Operation(operationId = "adminModificarConvocatoria", summary = "Modifica una convocatoria (sustituye enlaces y datos)")
		public ConvocatoriaDto modificar(@PathVariable long id, @Valid @RequestBody ConvocatoriaPeticion peticion) {
			return servicio.modificar(id, peticion);
		}

		/**
		 * @param id      convocatoria
		 * @param version versión leída (opcional)
		 */
		@DeleteMapping("/convocatorias/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminEliminarConvocatoria", summary = "Borrado lógico de una convocatoria")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}
	}
}
