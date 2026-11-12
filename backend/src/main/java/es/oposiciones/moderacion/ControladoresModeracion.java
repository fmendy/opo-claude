package es.oposiciones.moderacion;

import java.net.URI;
import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.comun.web.Pagina;
import es.oposiciones.moderacion.ModeracionDtos.DetalleRevision;
import es.oposiciones.moderacion.ModeracionDtos.ElementoCola;
import es.oposiciones.moderacion.ModeracionDtos.PeticionReporte;
import es.oposiciones.moderacion.ModeracionDtos.PeticionResolucion;
import es.oposiciones.moderacion.ModeracionDtos.ReporteCreado;
import es.oposiciones.moderacion.ModeracionDtos.ReporteRecibido;
import es.oposiciones.moderacion.ModeracionDtos.ResultadoResolucion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Controladores de reportes (usuarios registrados) y de la cola de revisión (administración).
 */
public final class ControladoresModeracion {

	private ControladoresModeracion() {
	}

	/**
	 * Reportar preguntas y ver los reportes recibidos por las propias.
	 */
	@RestController
	@RequestMapping("/api/v1/preguntas")
	@Tag(name = "Reportes")
	public static class Reportes {

		private final ServicioModeracion servicio;

		/**
		 * @param servicio servicio de moderación
		 */
		public Reportes(ServicioModeracion servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param id       pregunta
		 * @param peticion motivo y comentario
		 * @return reporte creado
		 */
		@PostMapping("/{id}/reportes")
		@Operation(operationId = "reportarPregunta", summary = "Reporta una pregunta (una vez por usuario)")
		public ResponseEntity<ReporteCreado> reportar(@PathVariable long id, @Valid @RequestBody PeticionReporte peticion) {
			ReporteCreado r = servicio.reportar(id, peticion);
			return ResponseEntity.created(URI.create("/api/v1/preguntas/" + id + "/reportes")).body(r);
		}

		/**
		 * @param id pregunta propia
		 * @return reportes recibidos, sin la identidad de quien reporta
		 */
		@GetMapping("/{id}/reportes")
		@Operation(operationId = "reportesRecibidos", summary = "Reportes recibidos por una pregunta propia")
		public List<ReporteRecibido> recibidos(@PathVariable long id) {
			return servicio.recibidos(id);
		}
	}

	/**
	 * Cola de revisión del administrador.
	 */
	@RestController
	@RequestMapping("/api/v1/admin/revision")
	@Tag(name = "Administración: revisión")
	public static class Admin {

		private final ServicioModeracion servicio;

		/**
		 * @param servicio servicio de moderación
		 */
		public Admin(ServicioModeracion servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param pageable página (el orden lo fija la cola)
		 * @return preguntas con reportes pendientes
		 */
		@GetMapping
		@Operation(operationId = "adminColaRevision", summary = "Preguntas con reportes pendientes, las más urgentes primero")
		public Pagina<ElementoCola> cola(@ParameterObject Pageable pageable) {
			return servicio.cola(pageable);
		}

		/**
		 * @param id pregunta
		 * @return pregunta con la respuesta correcta y sus reportes
		 */
		@GetMapping("/preguntas/{id}")
		@Operation(operationId = "adminDetalleRevision", summary = "Pregunta reportada con todos sus reportes")
		public DetalleRevision detalle(@PathVariable long id) {
			return servicio.detalle(id);
		}

		/**
		 * @param id       pregunta
		 * @param peticion resolución
		 * @return estado final de la pregunta
		 */
		@PostMapping("/preguntas/{id}/resolver")
		@Operation(operationId = "adminResolverReportes", summary = "Resuelve los reportes pendientes: descartar, corregir o retirar")
		public ResultadoResolucion resolver(@PathVariable long id, @Valid @RequestBody PeticionResolucion peticion) {
			return servicio.resolver(id, peticion);
		}
	}
}
