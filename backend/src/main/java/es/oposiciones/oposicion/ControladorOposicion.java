package es.oposiciones.oposicion;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springdoc.core.annotations.ParameterObject;

import es.oposiciones.comun.web.Pagina;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Consulta pública de oposiciones (también para anónimos).
 */
@RestController
@RequestMapping("/api/v1/oposiciones")
@Tag(name = "Oposiciones")
public class ControladorOposicion {

	private final ServicioOposicion servicio;

	/**
	 * @param servicio servicio de oposiciones
	 */
	public ControladorOposicion(ServicioOposicion servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param pageable {@code ?pagina=&tamano=&orden=titulo,asc}
	 * @return página de oposiciones activas
	 */
	@GetMapping
	@Operation(operationId = "listarOposiciones", summary = "Oposiciones activas")
	public Pagina<OposicionDto> listar(@ParameterObject @PageableDefault(size = 20, sort = "titulo", direction = Sort.Direction.ASC)
			Pageable pageable) {
		return servicio.listarActivas(pageable);
	}

	/**
	 * @param id id
	 * @return oposición activa
	 */
	@GetMapping("/{id}")
	@Operation(operationId = "obtenerOposicion", summary = "Detalle de una oposición activa")
	public OposicionDto obtener(@PathVariable long id) {
		return servicio.obtener(id, true);
	}
}
