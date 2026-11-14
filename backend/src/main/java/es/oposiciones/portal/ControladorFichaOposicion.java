package es.oposiciones.portal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.portal.ServicioFichaOposicion.FichaOposicion;
import es.oposiciones.portal.ServicioFichaOposicion.OposicionCatalogo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Catálogo público de oposiciones con su ficha (también para anónimos).
 */
@RestController
@RequestMapping("/api/v1/oposiciones")
@Tag(name = "Oposiciones")
public class ControladorFichaOposicion {

	private final ServicioFichaOposicion servicio;

	/**
	 * @param servicio catálogo y fichas
	 */
	public ControladorFichaOposicion(ServicioFichaOposicion servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param texto       parte del título o la descripción
	 * @param nivel       código del nivel (A1, A2, C1...)
	 * @param categoriaId solo las que tienen preguntas de esa categoría
	 * @return oposiciones activas con sus cifras
	 */
	@GetMapping("/catalogo")
	@Operation(operationId = "catalogoOposiciones", summary = "Catálogo de oposiciones con filtros")
	public List<OposicionCatalogo> catalogo(@RequestParam(required = false) String texto,
			@RequestParam(required = false) String nivel, @RequestParam(required = false) Long categoriaId) {
		return servicio.catalogo(texto, nivel, categoriaId);
	}

	/**
	 * @param id oposición activa
	 * @return convocatorias, temario, categorías y exámenes
	 */
	@GetMapping("/{id}/ficha")
	@Operation(operationId = "fichaOposicion", summary = "Ficha completa de una oposición")
	public FichaOposicion ficha(@PathVariable long id) {
		return servicio.ficha(id);
	}
}
