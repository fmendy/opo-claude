package es.oposiciones.estudio;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.estudio.ServicioFiltrosPractica.FiltroPractica;
import es.oposiciones.estudio.ServicioFiltrosPractica.PeticionFiltro;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Filtros de práctica guardados por el usuario.
 */
@RestController
@RequestMapping("/api/v1/filtros-practica")
@Tag(name = "Práctica")
public class ControladorFiltrosPractica {

	private final ServicioFiltrosPractica servicio;

	/**
	 * @param servicio filtros guardados
	 */
	public ControladorFiltrosPractica(ServicioFiltrosPractica servicio) {
		this.servicio = servicio;
	}

	/**
	 * @return filtros del usuario, por nombre
	 */
	@GetMapping
	@Operation(operationId = "misFiltrosPractica", summary = "Filtros de práctica guardados por el usuario")
	public List<FiltroPractica> mios() {
		return servicio.mios();
	}

	/**
	 * @param p nombre y filtros (si el nombre ya existe, se sustituye)
	 * @return filtro guardado
	 */
	@PutMapping
	@Operation(operationId = "guardarFiltroPractica", summary = "Guarda unos filtros de práctica con un nombre")
	public FiltroPractica guardar(@Valid @RequestBody PeticionFiltro p) {
		return servicio.guardar(p);
	}

	/**
	 * @param id filtro propio
	 */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "borrarFiltroPractica", summary = "Borra un filtro de práctica guardado")
	public void borrar(@PathVariable long id) {
		servicio.borrar(id);
	}
}
