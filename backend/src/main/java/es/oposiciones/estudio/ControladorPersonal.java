package es.oposiciones.estudio;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.comun.web.Pagina;
import es.oposiciones.estudio.ServicioPersonal.EstadoPersonal;
import es.oposiciones.estudio.ServicioPersonal.PeticionNota;
import es.oposiciones.estudio.ServicioPersonal.PreguntaGuardada;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Marcadores y notas personales (plan §7.5), solo para usuarios registrados.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Repaso")
public class ControladorPersonal {

	private final ServicioPersonal servicio;

	/**
	 * @param servicio marcadores y notas
	 */
	public ControladorPersonal(ServicioPersonal servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param id pregunta
	 * @return si está marcada y la nota del usuario
	 */
	@GetMapping("/preguntas/{id}/personal")
	@Operation(operationId = "estadoPersonalPregunta", summary = "Marcador y nota del usuario sobre una pregunta")
	public EstadoPersonal estado(@PathVariable long id) {
		return servicio.estado(id);
	}

	/**
	 * @param id pregunta
	 * @return estado tras marcarla
	 */
	@PutMapping("/preguntas/{id}/marcador")
	@Operation(operationId = "marcarPregunta", summary = "Marca una pregunta (idempotente)")
	public EstadoPersonal marcar(@PathVariable long id) {
		return servicio.marcar(id, true);
	}

	/**
	 * @param id pregunta
	 * @return estado tras desmarcarla
	 */
	@DeleteMapping("/preguntas/{id}/marcador")
	@Operation(operationId = "desmarcarPregunta", summary = "Quita el marcador de una pregunta")
	public EstadoPersonal desmarcar(@PathVariable long id) {
		return servicio.marcar(id, false);
	}

	/**
	 * @param id       pregunta
	 * @param peticion texto (vacío = borrar la nota)
	 * @return estado tras guardar la nota
	 */
	@PutMapping("/preguntas/{id}/nota")
	@Operation(operationId = "guardarNotaPregunta", summary = "Guarda (o borra, si va vacía) la nota personal")
	public EstadoPersonal anotar(@PathVariable long id, @Valid @RequestBody PeticionNota peticion) {
		return servicio.anotar(id, peticion.texto());
	}

	/**
	 * @param filtro TODAS, MARCADAS o NOTAS
	 * @param texto  texto a buscar (opcional)
	 * @param pagina página
	 * @param tamano tamaño
	 * @return preguntas marcadas o con nota
	 */
	@GetMapping("/guardadas")
	@Operation(operationId = "listarGuardadas", summary = "Mis preguntas marcadas y con nota")
	public Pagina<PreguntaGuardada> guardadas(@RequestParam(required = false) String filtro,
			@RequestParam(required = false) String texto, @RequestParam(defaultValue = "0") int pagina,
			@RequestParam(defaultValue = "20") int tamano) {
		return servicio.guardadas(filtro, texto, pagina, tamano);
	}
}
