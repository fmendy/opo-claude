package es.oposiciones.telegram;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.telegram.ServicioAvisosProgramados.PeticionPreferenciasAvisos;
import es.oposiciones.telegram.ServicioAvisosProgramados.PreferenciasAvisos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Avisos programados por Telegram que quiere recibir el usuario.
 */
@RestController
@RequestMapping("/api/v1/preferencias-avisos")
@Tag(name = "Cuenta")
public class ControladorPreferenciasAvisos {

	private final ServicioAvisosProgramados servicio;

	/**
	 * @param servicio avisos programados
	 */
	public ControladorPreferenciasAvisos(ServicioAvisosProgramados servicio) {
		this.servicio = servicio;
	}

	/**
	 * @return avisos que quiere y si tiene Telegram vinculado
	 */
	@GetMapping
	@Operation(operationId = "preferenciasAvisos", summary = "Avisos por Telegram que quiere recibir el usuario")
	public PreferenciasAvisos obtener() {
		return servicio.preferencias();
	}

	/**
	 * @param p avisos que quiere
	 * @return preferencias guardadas
	 */
	@PutMapping
	@Operation(operationId = "fijarPreferenciasAvisos", summary = "Cambia los avisos por Telegram que quiere recibir")
	public PreferenciasAvisos fijar(@Valid @RequestBody PeticionPreferenciasAvisos p) {
		return servicio.fijar(p);
	}
}
