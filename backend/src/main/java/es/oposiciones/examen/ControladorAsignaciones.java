package es.oposiciones.examen;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.examen.PlantillaDtos.PlantillaResumen;
import es.oposiciones.examen.ServicioAsignaciones.ExamenAsignado;
import es.oposiciones.examen.ServicioAsignaciones.PeticionAsignacion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Plantillas de empresa y su asignación a grupos con plazo; exámenes asignados del alumno.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Grupos")
public class ControladorAsignaciones {

	private final ServicioAsignaciones servicio;
	private final ServicioPlantilla plantillas;

	/**
	 * @param servicio   asignaciones
	 * @param plantillas plantillas de empresa
	 */
	public ControladorAsignaciones(ServicioAsignaciones servicio, ServicioPlantilla plantillas) {
		this.servicio = servicio;
		this.plantillas = plantillas;
	}

	/**
	 * @param empresaId empresa de cuyo equipo formo parte
	 * @return sus plantillas
	 */
	@GetMapping("/empresas/{empresaId}/plantillas")
	@Operation(operationId = "plantillasDeEmpresa", summary = "Plantillas de examen de una empresa de cuyo equipo formo parte")
	public List<PlantillaResumen> deEmpresa(@PathVariable long empresaId) {
		return plantillas.deEmpresa(empresaId);
	}

	/**
	 * @param id grupo
	 * @return plantillas asignadas al grupo
	 */
	@GetMapping("/grupos/{id}/plantillas")
	@Operation(operationId = "plantillasAsignadasGrupo", summary = "Exámenes asignados al grupo con su plazo")
	public List<ExamenAsignado> delGrupo(@PathVariable long id) {
		return servicio.delGrupo(id);
	}

	/**
	 * @param id       grupo
	 * @param peticion plantilla y plazo
	 * @return 201 con la asignación
	 */
	@PostMapping("/grupos/{id}/plantillas")
	@Operation(operationId = "asignarPlantillaGrupo", summary = "Asigna una plantilla al grupo con fecha de apertura y de cierre")
	public ResponseEntity<ExamenAsignado> asignar(@PathVariable long id, @Valid @RequestBody PeticionAsignacion peticion) {
		return ResponseEntity.status(HttpStatus.CREATED).body(servicio.asignar(id, peticion));
	}

	/**
	 * @param id           grupo
	 * @param asignacionId asignación
	 */
	@DeleteMapping("/grupos/{id}/plantillas/{asignacionId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "quitarPlantillaGrupo", summary = "Retira un examen asignado al grupo")
	public void quitar(@PathVariable long id, @PathVariable long asignacionId) {
		servicio.quitar(id, asignacionId);
	}

	/**
	 * @return exámenes asignados a mis grupos
	 */
	@GetMapping("/mis-grupos/examenes")
	@Operation(operationId = "misExamenesAsignados", summary = "Exámenes asignados a los grupos en los que estoy, con su plazo")
	public List<ExamenAsignado> misExamenes() {
		return servicio.misExamenes();
	}
}
