package es.oposiciones.oposicion;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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

import org.springdoc.core.annotations.ParameterObject;

import es.oposiciones.comun.web.Pagina;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Mantenimiento de oposiciones. Solo administradores (regla de URL y {@code @PreAuthorize}).
 */
@RestController
@RequestMapping("/api/v1/admin/oposiciones")
@Tag(name = "Administración: oposiciones")
public class ControladorAdminOposicion {

	private final ServicioOposicion servicio;

	/**
	 * @param servicio servicio de oposiciones
	 */
	public ControladorAdminOposicion(ServicioOposicion servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param pageable paginación
	 * @return todas las oposiciones (activas e inactivas)
	 */
	@GetMapping
	@Operation(operationId = "adminListarOposiciones", summary = "Todas las oposiciones no eliminadas")
	public Pagina<OposicionDto> listar(@ParameterObject @PageableDefault(size = 20, sort = "titulo", direction = Sort.Direction.ASC)
			Pageable pageable) {
		return servicio.listarTodas(pageable);
	}

	/**
	 * @param id id
	 * @return oposición, aunque esté inactiva
	 */
	@GetMapping("/{id}")
	@Operation(operationId = "adminObtenerOposicion", summary = "Detalle de una oposición")
	public OposicionDto obtener(@PathVariable long id) {
		return servicio.obtener(id, false);
	}

	/**
	 * @param peticion datos
	 * @return 201 con la oposición creada
	 */
	@PostMapping
	@Operation(operationId = "adminCrearOposicion", summary = "Crea una oposición")
	public ResponseEntity<OposicionDto> crear(@Valid @RequestBody OposicionPeticion peticion) {
		OposicionDto creada = servicio.crear(peticion);
		return ResponseEntity.created(URI.create("/api/v1/oposiciones/" + creada.id())).body(creada);
	}

	/**
	 * @param id       id
	 * @param peticion datos con la versión leída
	 * @return oposición modificada
	 */
	@PutMapping("/{id}")
	@Operation(operationId = "adminModificarOposicion", summary = "Modifica una oposición (requiere la versión leída)")
	public OposicionDto modificar(@PathVariable long id, @Valid @RequestBody OposicionPeticion peticion) {
		return servicio.modificar(id, peticion);
	}

	/**
	 * @param id      id
	 * @param version versión leída (opcional)
	 */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "adminEliminarOposicion", summary = "Borrado lógico de una oposición")
	public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
		servicio.eliminar(id, version);
	}
}
