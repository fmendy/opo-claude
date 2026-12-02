package es.oposiciones.estudio;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.estudio.ServicioSesionesEstudio.PeticionSesion;
import es.oposiciones.estudio.ServicioSesionesEstudio.ResumenEstudio;
import es.oposiciones.estudio.ServicioSesionesEstudio.SesionEstudio;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Horas de estudio del usuario: sesiones del temporizador o añadidas a mano y el resumen por día.
 */
@RestController
@RequestMapping("/api/v1/sesiones-estudio")
@Tag(name = "Estudio")
public class ControladorSesionesEstudio {

	private final ServicioSesionesEstudio servicio;

	/**
	 * @param servicio sesiones de estudio
	 */
	public ControladorSesionesEstudio(ServicioSesionesEstudio servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param p minutos, inicio, origen, tema y nota
	 * @return sesión guardada
	 */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(operationId = "registrarSesionEstudio", summary = "Anota un rato de estudio (temporizador o a mano)")
	public SesionEstudio registrar(@Valid @RequestBody PeticionSesion p) {
		return servicio.registrar(p);
	}

	/**
	 * @param id sesión propia
	 */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "borrarSesionEstudio", summary = "Borra una sesión de estudio")
	public void borrar(@PathVariable long id) {
		servicio.borrar(id);
	}

	/**
	 * @param dias días hasta hoy (1 a 90; por defecto 14)
	 * @param zona zona horaria IANA
	 * @return minutos por día, totales y sesiones
	 */
	@GetMapping("/resumen")
	@Operation(operationId = "resumenEstudio", summary = "Horas de estudio por día (sesiones y preguntas)")
	public ResumenEstudio resumen(@RequestParam(required = false) Integer dias, @RequestParam(required = false) String zona) {
		return servicio.resumen(dias, zona);
	}
}
