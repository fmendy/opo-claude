package es.oposiciones.estudio;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.estudio.ServicioCuadernoErrores.CuadernoErrores;
import es.oposiciones.estudio.ServicioCuadernoErrores.PeticionMotivoFallo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Cuaderno de errores: por qué falló el usuario cada pregunta.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Estudio")
public class ControladorCuadernoErrores {

	private final ServicioCuadernoErrores servicio;

	/**
	 * @param servicio cuaderno de errores
	 */
	public ControladorCuadernoErrores(ServicioCuadernoErrores servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param id pregunta fallada
	 * @param p  motivo
	 */
	@PutMapping("/preguntas/{id}/motivo-fallo")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "anotarMotivoFallo", summary = "Anota por qué se falló una pregunta")
	public void anotar(@PathVariable long id, @Valid @RequestBody PeticionMotivoFallo p) {
		servicio.anotar(id, p);
	}

	/**
	 * @param id pregunta
	 */
	@DeleteMapping("/preguntas/{id}/motivo-fallo")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "quitarMotivoFallo", summary = "Quita el motivo anotado de un fallo")
	public void quitar(@PathVariable long id) {
		servicio.quitar(id);
	}

	/**
	 * @param motivo      NO_LO_SABIA, DESPISTE, CONFUSION, LECTURA o SIN (sin clasificar); vacío = todas
	 * @param oposicionId solo las de esta oposición
	 * @return recuento por motivo y preguntas falladas
	 */
	@GetMapping("/cuaderno-errores")
	@Operation(operationId = "cuadernoErrores", summary = "Preguntas falladas con su motivo y el recuento por motivo")
	public CuadernoErrores cuaderno(@RequestParam(required = false) String motivo,
			@RequestParam(required = false) Long oposicionId) {
		return servicio.cuaderno(motivo, oposicionId);
	}
}
