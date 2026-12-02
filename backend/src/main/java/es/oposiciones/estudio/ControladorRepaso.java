package es.oposiciones.estudio;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.estudio.RepasoDtos.PeticionPreferenciasRepaso;
import es.oposiciones.estudio.RepasoDtos.PeticionRepaso;
import es.oposiciones.estudio.RepasoDtos.PreferenciasRepaso;
import es.oposiciones.estudio.RepasoDtos.PreguntaRepaso;
import es.oposiciones.estudio.RepasoDtos.ResumenRepaso;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Repaso con repetición espaciada (plan §7.5), solo para usuarios registrados. Las
 * respuestas se corrigen con {@code POST /api/v1/preguntas/{id}/corregir} y
 * {@code "origen":"REPASO"}.
 */
@RestController
@RequestMapping("/api/v1/repaso")
@Tag(name = "Repaso")
public class ControladorRepaso {

	private final ServicioRepaso servicio;

	/**
	 * @param servicio repaso
	 */
	public ControladorRepaso(ServicioRepaso servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param zona zona horaria IANA del usuario (por defecto Europe/Madrid)
	 * @return pendientes de hoy, falladas, cajas y previsión
	 */
	@GetMapping("/hoy")
	@Operation(operationId = "resumenRepaso", summary = "Lo que toca repasar hoy y la previsión de la semana")
	public ResumenRepaso hoy(@RequestParam(required = false) String zona) {
		return servicio.hoy(zona);
	}

	/**
	 * @return tope diario y si solo entran los fallos
	 */
	@GetMapping("/preferencias")
	@Operation(operationId = "preferenciasRepaso", summary = "Tope diario del repaso y qué entra en él")
	public PreferenciasRepaso preferencias() {
		return servicio.preferencias();
	}

	/**
	 * @param p tope diario y si solo entran los fallos
	 * @return preferencias guardadas
	 */
	@PutMapping("/preferencias")
	@Operation(operationId = "fijarPreferenciasRepaso", summary = "Cambia el tope diario del repaso y qué entra en él")
	public PreferenciasRepaso fijarPreferencias(@Valid @RequestBody PeticionPreferenciasRepaso p) {
		return servicio.fijarPreferencias(p);
	}

	/**
	 * @param peticion modo (HOY, FALLADAS, MARCADAS o LENTAS), alcance y preguntas ya vistas
	 * @return siguiente pregunta, sin la respuesta correcta
	 */
	@PostMapping("/siguiente")
	@Operation(operationId = "siguienteRepaso", summary = "Siguiente pregunta que toca repasar")
	public PreguntaRepaso siguiente(@Valid @RequestBody PeticionRepaso peticion) {
		return servicio.siguiente(peticion);
	}
}
