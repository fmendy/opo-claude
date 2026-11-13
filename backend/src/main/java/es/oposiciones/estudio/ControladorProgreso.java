package es.oposiciones.estudio;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.estudio.ProgresoDtos.PeticionPreferencias;
import es.oposiciones.estudio.ProgresoDtos.Preferencias;
import es.oposiciones.estudio.ProgresoDtos.Progreso;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Motivación ligera (plan §9): racha, objetivo diario, medallas y progreso por oposición,
 * solo para usuarios registrados.
 */
@RestController
@RequestMapping("/api/v1/progreso")
@Tag(name = "Progreso")
public class ControladorProgreso {

	private final ServicioProgreso servicio;

	/**
	 * @param servicio progreso
	 */
	public ControladorProgreso(ServicioProgreso servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param zona zona horaria IANA del usuario (por defecto Europe/Madrid)
	 * @return racha, objetivo, medallas (marcando las recién conseguidas) y progreso
	 */
	@GetMapping
	@Operation(operationId = "miProgreso", summary = "Racha, objetivo diario, medallas y progreso por oposición")
	public Progreso progreso(@RequestParam(required = false) String zona) {
		return servicio.progreso(zona);
	}

	/**
	 * @return preferencias de motivación
	 */
	@GetMapping("/preferencias")
	@Operation(operationId = "preferenciasProgreso", summary = "Preferencias de motivación")
	public Preferencias preferencias() {
		return servicio.preferencias();
	}

	/**
	 * @param peticion activar o desactivar y objetivo diario
	 * @return preferencias guardadas
	 */
	@PutMapping("/preferencias")
	@Operation(operationId = "cambiarPreferenciasProgreso", summary = "Activa o desactiva la motivación y fija el objetivo diario")
	public Preferencias cambiarPreferencias(@Valid @RequestBody PeticionPreferencias peticion) {
		return servicio.cambiarPreferencias(peticion);
	}
}
