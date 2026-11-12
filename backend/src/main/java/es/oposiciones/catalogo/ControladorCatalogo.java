package es.oposiciones.catalogo;

import java.util.List;
import java.util.Set;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Lectura pública de los catálogos (niveles, estados, motivos...).
 */
@RestController
@RequestMapping("/api/v1/catalogos")
@Tag(name = "Catálogos")
public class ControladorCatalogo {

	private final ServicioCatalogo servicio;

	/**
	 * @param servicio servicio de catálogos
	 */
	public ControladorCatalogo(ServicioCatalogo servicio) {
		this.servicio = servicio;
	}

	/**
	 * @return nombres de catálogo disponibles
	 */
	@GetMapping
	@Operation(summary = "Lista los catálogos disponibles")
	public Set<String> catalogos() {
		return servicio.nombres();
	}

	/**
	 * @param nombre nombre del catálogo
	 * @return valores activos
	 */
	@GetMapping("/{nombre}")
	@Operation(summary = "Valores activos de un catálogo")
	public List<ValorCatalogo> valores(@PathVariable String nombre) {
		return servicio.valores(nombre);
	}
}
