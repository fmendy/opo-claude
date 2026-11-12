package es.oposiciones.pregunta;

import java.net.URI;
import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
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

import es.oposiciones.comun.web.Pagina;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaDetalle;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaPeticion;
import es.oposiciones.pregunta.PreguntaDtos.PreguntaResumen;
import es.oposiciones.pregunta.PreguntaDtos.VersionDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Controladores REST de preguntas: gestión por su autor y búsqueda de administración.
 */
public final class ControladoresPregunta {

	private ControladoresPregunta() {
	}

	/** Preguntas propias del usuario (opositor o administrador). */
	@RestController
	@RequestMapping("/api/v1/preguntas")
	@Tag(name = "Mis preguntas")
	public static class Propias {

		private final ServicioPregunta servicio;

		/**
		 * @param servicio servicio de preguntas
		 */
		public Propias(ServicioPregunta servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param estado   filtro opcional (BORRADOR, ACTIVA...)
		 * @param pageable paginación
		 * @return mis preguntas
		 */
		@GetMapping
		@Operation(operationId = "listarMisPreguntas", summary = "Mis preguntas")
		public Pagina<PreguntaResumen> mias(@RequestParam(required = false) String estado,
				@ParameterObject @PageableDefault(size = 20, sort = "fechaCreacion", direction = Sort.Direction.DESC)
				Pageable pageable) {
			return servicio.mias(estado, pageable);
		}

		/**
		 * @param peticion datos
		 * @return 201 con la pregunta
		 */
		@PostMapping
		@Operation(operationId = "crearPregunta", summary = "Crea una pregunta (en borrador o publicada)")
		public ResponseEntity<PreguntaDetalle> crear(@Valid @RequestBody PreguntaPeticion peticion) {
			PreguntaDetalle p = servicio.crear(peticion);
			return ResponseEntity.created(URI.create("/api/v1/preguntas/" + p.id())).body(p);
		}

		/**
		 * @param id pregunta
		 * @return detalle con la respuesta correcta
		 */
		@GetMapping("/{id}")
		@Operation(operationId = "obtenerPregunta", summary = "Detalle de una pregunta propia")
		public PreguntaDetalle obtener(@PathVariable long id) {
			return servicio.obtener(id);
		}

		/**
		 * @param id       pregunta
		 * @param peticion datos con la versión leída
		 * @return pregunta modificada (con versión nueva si cambió el contenido)
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "modificarPregunta", summary = "Modifica una pregunta; el contenido crea versión nueva")
		public PreguntaDetalle modificar(@PathVariable long id, @Valid @RequestBody PreguntaPeticion peticion) {
			return servicio.modificar(id, peticion);
		}

		/**
		 * @param id      pregunta
		 * @param version versión leída (opcional)
		 */
		@DeleteMapping("/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "eliminarPregunta", summary = "Borrado lógico de una pregunta")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}

		/**
		 * @param id pregunta
		 * @return pregunta activa
		 */
		@PostMapping("/{id}/publicar")
		@Operation(operationId = "publicarPregunta", summary = "Publica una pregunta en borrador")
		public PreguntaDetalle publicar(@PathVariable long id) {
			return servicio.publicar(id);
		}

		/**
		 * @param id pregunta
		 * @return pregunta en borrador
		 */
		@PostMapping("/{id}/despublicar")
		@Operation(operationId = "despublicarPregunta", summary = "Devuelve una pregunta a borrador")
		public PreguntaDetalle despublicar(@PathVariable long id) {
			return servicio.despublicar(id);
		}

		/**
		 * @param id pregunta
		 * @return historial de versiones del contenido
		 */
		@GetMapping("/{id}/versiones")
		@Operation(operationId = "listarVersionesPregunta", summary = "Versiones del contenido de una pregunta")
		public List<VersionDto> versiones(@PathVariable long id) {
			return servicio.versiones(id);
		}
	}

	/** Búsqueda de preguntas de todos los autores: solo administradores. */
	@RestController
	@RequestMapping("/api/v1/admin/preguntas")
	@Tag(name = "Administración: preguntas")
	public static class Admin {

		private final ServicioPregunta servicio;

		/**
		 * @param servicio servicio de preguntas
		 */
		public Admin(ServicioPregunta servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param estado   filtro opcional
		 * @param texto    texto en el enunciado
		 * @param pageable paginación
		 * @return preguntas
		 */
		@GetMapping
		@Operation(operationId = "adminBuscarPreguntas", summary = "Busca preguntas de cualquier autor")
		public Pagina<PreguntaResumen> buscar(@RequestParam(required = false) String estado,
				@RequestParam(required = false) String texto,
				@ParameterObject @PageableDefault(size = 20, sort = "fechaCreacion", direction = Sort.Direction.DESC)
				Pageable pageable) {
			return servicio.buscar(estado, texto, pageable);
		}
	}
}
