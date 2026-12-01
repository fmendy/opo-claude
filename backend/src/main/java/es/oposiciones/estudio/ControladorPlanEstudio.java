package es.oposiciones.estudio;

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

import es.oposiciones.estudio.ServicioMisOposiciones.OposicionElegida;
import es.oposiciones.estudio.ServicioMisOposiciones.PeticionMisOposiciones;
import es.oposiciones.estudio.ServicioPlanEstudio.PeticionCambioPlan;
import es.oposiciones.estudio.ServicioPlanEstudio.PeticionPlan;
import es.oposiciones.estudio.ServicioPlanEstudio.PeticionTemaPlan;
import es.oposiciones.estudio.ServicioPlanEstudio.PlanDto;
import es.oposiciones.estudio.ServicioPlanEstudio.PlanResumen;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * «Mis oposiciones» y plan de estudio del usuario.
 */
public final class ControladorPlanEstudio {

	private ControladorPlanEstudio() {
	}

	/** Oposiciones que prepara el usuario. */
	@RestController
	@RequestMapping("/api/v1/mis-oposiciones")
	@Tag(name = "Estudio")
	public static class MisOposiciones {

		private final ServicioMisOposiciones servicio;

		/**
		 * @param servicio mis oposiciones
		 */
		public MisOposiciones(ServicioMisOposiciones servicio) {
			this.servicio = servicio;
		}

		/**
		 * @return oposiciones del usuario
		 */
		@GetMapping
		@Operation(operationId = "misOposiciones", summary = "Oposiciones que prepara el usuario")
		public List<OposicionElegida> mias() {
			return servicio.mias();
		}

		/**
		 * @param p oposiciones elegidas
		 * @return las guardadas
		 */
		@PutMapping
		@Operation(operationId = "fijarMisOposiciones", summary = "Cambia las oposiciones que prepara el usuario")
		public List<OposicionElegida> fijar(@Valid @RequestBody PeticionMisOposiciones p) {
			return servicio.fijar(p);
		}
	}

	/** Planes de estudio del usuario. */
	@RestController
	@RequestMapping("/api/v1/planes-estudio")
	@Tag(name = "Estudio")
	public static class Planes {

		private final ServicioPlanEstudio servicio;
		private final String urlFrontend;

		/**
		 * @param servicio    planes
		 * @param urlFrontend dirección de la web (enlaces del calendario)
		 */
		public Planes(ServicioPlanEstudio servicio, @Value("${opo.seguridad.url-frontend}") String urlFrontend) {
			this.servicio = servicio;
			this.urlFrontend = urlFrontend;
		}

		/**
		 * @param id   plan
		 * @param zona zona horaria
		 * @return fichero iCalendar con las semanas, el examen y el plazo de solicitud
		 */
		@GetMapping("/{id}/calendario")
		@Operation(operationId = "calendarioPlanEstudio", summary = "El plan de estudio en formato iCalendar (.ics)")
		public ResponseEntity<byte[]> calendario(@PathVariable long id, @RequestParam(required = false) String zona) {
			return servicio.calendario(id, zona, urlFrontend).respuesta("plan-de-estudio-" + id);
		}

		/**
		 * @param zona zona horaria IANA (por defecto Europe/Madrid)
		 * @return planes del usuario
		 */
		@GetMapping
		@Operation(operationId = "misPlanesEstudio", summary = "Planes de estudio del usuario")
		public List<PlanResumen> mios(@RequestParam(required = false) String zona) {
			return servicio.mios(zona);
		}

		/**
		 * @param id   plan
		 * @param zona zona horaria
		 * @return plan con sus semanas
		 */
		@GetMapping("/{id}")
		@Operation(operationId = "obtenerPlanEstudio", summary = "Un plan de estudio con sus semanas")
		public PlanDto obtener(@PathVariable long id, @RequestParam(required = false) String zona) {
			return servicio.obtener(id, zona);
		}

		/**
		 * @param p    convocatoria, fecha del examen y semanas de repaso
		 * @param zona zona horaria
		 * @return plan creado
		 */
		@PostMapping
		@ResponseStatus(HttpStatus.CREATED)
		@Operation(operationId = "crearPlanEstudio", summary = "Crea un plan repartiendo el temario hasta el examen")
		public PlanDto crear(@Valid @RequestBody PeticionPlan p, @RequestParam(required = false) String zona) {
			return servicio.crear(p, zona);
		}

		/**
		 * @param id   plan
		 * @param p    nueva fecha y semanas de repaso
		 * @param zona zona horaria
		 * @return plan repartido de nuevo
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "cambiarPlanEstudio", summary = "Cambia la fecha del examen y reparte los temas pendientes")
		public PlanDto cambiar(@PathVariable long id, @Valid @RequestBody PeticionCambioPlan p,
				@RequestParam(required = false) String zona) {
			return servicio.cambiar(id, p, zona);
		}

		/**
		 * @param id     plan
		 * @param temaId tema
		 * @param p      si queda estudiado
		 * @param zona   zona horaria
		 * @return plan actualizado
		 */
		@PutMapping("/{id}/temas/{temaId}")
		@Operation(operationId = "marcarTemaPlan", summary = "Marca un tema del plan como estudiado o pendiente")
		public PlanDto marcar(@PathVariable long id, @PathVariable long temaId, @Valid @RequestBody PeticionTemaPlan p,
				@RequestParam(required = false) String zona) {
			return servicio.marcarTema(id, temaId, p, zona);
		}

		/**
		 * @param id plan
		 */
		@DeleteMapping("/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "eliminarPlanEstudio", summary = "Borra un plan de estudio")
		public void eliminar(@PathVariable long id) {
			servicio.eliminar(id);
		}
	}
}
