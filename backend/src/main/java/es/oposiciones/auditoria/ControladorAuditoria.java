package es.oposiciones.auditoria;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Consulta del historial de auditoría. Solo administradores (regla {@code /api/v1/admin/**}).
 */
@RestController
@RequestMapping("/api/v1/admin/auditoria")
@Tag(name = "Administración: auditoría")
public class ControladorAuditoria {

	private final ServicioHistorial servicio;

	/**
	 * @param servicio servicio de historial
	 */
	public ControladorAuditoria(ServicioHistorial servicio) {
		this.servicio = servicio;
	}

	/**
	 * @return entidades cuyo historial puede consultarse
	 */
	@GetMapping
	@Operation(summary = "Entidades con historial consultable")
	public List<String> entidades() {
		return servicio.entidades();
	}

	/**
	 * @param entidad nombre de la entidad
	 * @param id      id del registro
	 * @return historial completo del registro
	 */
	@GetMapping("/{entidad}/{id}")
	@Operation(summary = "Historial completo de un registro: quién, cuándo, cómo y qué")
	public List<EntradaHistorial> historial(@PathVariable String entidad, @PathVariable long id) {
		return servicio.historial(entidad, id);
	}
}
