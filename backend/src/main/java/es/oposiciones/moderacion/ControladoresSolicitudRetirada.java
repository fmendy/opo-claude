package es.oposiciones.moderacion;

import java.util.Map;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.comun.web.Pagina;
import es.oposiciones.moderacion.CatalogosModeracion.EstadoSolicitud;
import es.oposiciones.moderacion.ServicioSolicitudRetirada.PeticionDecisionRetirada;
import es.oposiciones.moderacion.ServicioSolicitudRetirada.PeticionSolicitud;
import es.oposiciones.moderacion.ServicioSolicitudRetirada.SolicitudDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Solicitudes de retirada por derechos de autor: formulario público y su revisión.
 */
public final class ControladoresSolicitudRetirada {

	private ControladoresSolicitudRetirada() {
	}

	/** Formulario público (sin cuenta). */
	@RestController
	@RequestMapping("/api/v1/solicitudes-retirada")
	@Tag(name = "Derechos de autor")
	public static class Publico {

		private final ServicioSolicitudRetirada servicio;

		/**
		 * @param servicio solicitudes de retirada
		 */
		public Publico(ServicioSolicitudRetirada servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param id pregunta
		 * @return su enunciado, para mostrarlo en el formulario
		 */
		@GetMapping("/pregunta/{id}")
		@Operation(operationId = "preguntaReclamable", summary = "Enunciado de una pregunta pública para el formulario de retirada")
		public ServicioSolicitudRetirada.PreguntaReclamable pregunta(@PathVariable long id) {
			return servicio.reclamable(id);
		}

		/**
		 * @param peticion datos de la solicitud
		 * @return 201 con el número de la solicitud
		 */
		@PostMapping
		@Operation(operationId = "solicitarRetirada", summary = "Pide retirar una pregunta que reproduce una obra protegida")
		public ResponseEntity<Map<String, Long>> solicitar(@Valid @RequestBody PeticionSolicitud peticion) {
			return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", servicio.solicitar(peticion)));
		}
	}

	/** Revisión de las solicitudes. Solo administradores (regla de URL y {@code @PreAuthorize}). */
	@RestController
	@RequestMapping("/api/v1/admin/solicitudes-retirada")
	@Tag(name = "Administración: derechos de autor")
	public static class Administracion {

		private final ServicioSolicitudRetirada servicio;

		/**
		 * @param servicio solicitudes de retirada
		 */
		public Administracion(ServicioSolicitudRetirada servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param estado   PENDIENTE (por defecto), ACEPTADA o RECHAZADA
		 * @param pageable paginación
		 * @return solicitudes, las más antiguas primero
		 */
		@GetMapping
		@Operation(operationId = "adminListarSolicitudesRetirada", summary = "Solicitudes de retirada por estado")
		public Pagina<SolicitudDto> listar(@RequestParam(required = false) EstadoSolicitud estado,
				@ParameterObject @PageableDefault(size = 20, sort = "fechaCreacion", direction = Sort.Direction.ASC)
				Pageable pageable) {
			return servicio.listar(estado, pageable);
		}

		/**
		 * @param id       solicitud
		 * @param peticion aceptar o rechazar
		 * @return solicitud resuelta
		 */
		@PostMapping("/{id}/resolver")
		@Operation(operationId = "adminResolverSolicitudRetirada",
				summary = "Acepta (retira la pregunta) o rechaza con motivo una solicitud")
		public SolicitudDto resolver(@PathVariable long id, @Valid @RequestBody PeticionDecisionRetirada peticion) {
			return servicio.resolver(id, peticion);
		}
	}
}
