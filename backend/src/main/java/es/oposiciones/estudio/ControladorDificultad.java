package es.oposiciones.estudio;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.estudio.ServicioDificultad.PeticionRangos;
import es.oposiciones.estudio.ServicioDificultad.Rango;
import es.oposiciones.estudio.ServicioDificultad.RespuestasPregunta;
import es.oposiciones.estudio.ServicioDificultad.ResultadoRecalculo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Dificultad automática y respuestas de cada pregunta (plan §7.5), solo administración.
 */
@RestController
@RequestMapping("/api/v1/admin/preguntas")
@Tag(name = "Administración: dificultad")
public class ControladorDificultad {

	private final ServicioDificultad servicio;

	/**
	 * @param servicio dificultad
	 */
	public ControladorDificultad(ServicioDificultad servicio) {
		this.servicio = servicio;
	}

	/**
	 * @return resumen del recálculo
	 */
	@PostMapping("/dificultad/recalcular")
	@Operation(operationId = "recalcularDificultad", summary = "Recalcula ahora la dificultad de todas las preguntas")
	public ResultadoRecalculo recalcular() {
		return servicio.recalcularAhora();
	}

	/**
	 * @return rangos de acierto de cada nivel
	 */
	@GetMapping("/dificultad/rangos")
	@Operation(operationId = "rangosDificultad", summary = "Rangos de acierto de cada nivel de dificultad")
	public List<Rango> rangos() {
		return servicio.rangos();
	}

	/**
	 * @param peticion los cinco rangos
	 * @return rangos guardados
	 */
	@PutMapping("/dificultad/rangos")
	@Operation(operationId = "cambiarRangosDificultad", summary = "Cambia los rangos de acierto de cada nivel")
	public List<Rango> cambiarRangos(@Valid @RequestBody PeticionRangos peticion) {
		return servicio.cambiarRangos(peticion);
	}

	/**
	 * @param id pregunta
	 * @return aciertos, fallos, blancos y opción más elegida
	 */
	@GetMapping("/{id}/respuestas")
	@Operation(operationId = "respuestasPregunta", summary = "Respuestas registradas de una pregunta")
	public RespuestasPregunta respuestas(@PathVariable long id) {
		return servicio.respuestas(id);
	}
}
