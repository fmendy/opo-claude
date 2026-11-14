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
import es.oposiciones.pregunta.PracticaDtos.PreguntaEncontrada;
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
		private final ServicioDuplicados duplicados;
		private final ServicioPreguntaAleatoria aleatorias;

		/**
		 * @param servicio   servicio de preguntas
		 * @param duplicados detección de duplicados
		 * @param aleatorias búsqueda de preguntas visibles
		 */
		public Propias(ServicioPregunta servicio, ServicioDuplicados duplicados, ServicioPreguntaAleatoria aleatorias) {
			this.servicio = servicio;
			this.duplicados = duplicados;
			this.aleatorias = aleatorias;
		}

		/**
		 * @param estado   filtro opcional (BORRADOR, ACTIVA...)
		 * @param pageable paginación
		 * @return mis preguntas
		 */
		@GetMapping
		@Operation(operationId = "listarMisPreguntas", summary = "Mis preguntas")
		public Pagina<PreguntaResumen> mias(@RequestParam(required = false) String estado,
				@RequestParam(defaultValue = "false") boolean vigencia,
				@ParameterObject @PageableDefault(size = 20, sort = "fechaCreacion", direction = Sort.Direction.DESC)
				Pageable pageable) {
			return servicio.mias(estado, vigencia, pageable);
		}

		/**
		 * @param texto        parte del enunciado (3 caracteres como mínimo) o número de la pregunta
		 * @param soloPublicas si es para una plantilla pública (solo preguntas públicas y activas)
		 * @return hasta 20 preguntas que puedo poner en una plantilla fija
		 */
		@GetMapping("/buscar")
		@Operation(operationId = "buscarPreguntasParaPlantilla",
				summary = "Busca por texto preguntas que puedo añadir a una plantilla fija (sin respuestas)")
		public List<PreguntaEncontrada> buscar(@RequestParam String texto,
				@RequestParam(defaultValue = "false") boolean soloPublicas) {
			return aleatorias.buscar(texto, soloPublicas);
		}

		/**
		 * @param empresaId empresa de cuyo equipo formo parte
		 * @param estado    filtro opcional (BORRADOR, ACTIVA...)
		 * @param vigencia  solo las pendientes de revisar su vigencia
		 * @param pageable  paginación
		 * @return preguntas de la empresa
		 */
		@GetMapping("/empresa/{empresaId}")
		@Operation(operationId = "preguntasDeEmpresa", summary = "Preguntas de una empresa de cuyo equipo formo parte")
		public Pagina<PreguntaResumen> deEmpresa(@PathVariable long empresaId, @RequestParam(required = false) String estado,
				@RequestParam(defaultValue = "false") boolean vigencia,
				@ParameterObject @PageableDefault(size = 20, sort = "fechaCreacion", direction = Sort.Direction.DESC)
				Pageable pageable) {
			return servicio.deEmpresa(empresaId, estado, vigencia, pageable);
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
		 * @param id pregunta pendiente de revisar su vigencia
		 * @return pregunta revisada
		 */
		@PostMapping("/{id}/vigencia")
		@Operation(operationId = "confirmarVigenciaPregunta", summary = "Confirma que la pregunta sigue vigente tras un cambio normativo")
		public PreguntaDetalle confirmarVigencia(@PathVariable long id) {
			return servicio.confirmarVigencia(id);
		}

		/**
		 * @param id       pregunta propia (o cualquiera, para administración)
		 * @param peticion si queda obsoleta y por qué
		 * @return pregunta modificada
		 */
		@PostMapping("/{id}/obsoleta")
		@Operation(operationId = "marcarPreguntaObsoleta", summary = "Marca (o desmarca) una pregunta basada en normativa no vigente")
		public PreguntaDetalle marcarObsoleta(@PathVariable long id,
				@jakarta.validation.Valid @RequestBody ServicioPregunta.PeticionObsoleta peticion) {
			return servicio.marcarObsoleta(id, peticion);
		}

		/**
		 * @param peticion enunciado y opciones de la pregunta que se escribe
		 * @return preguntas idénticas o parecidas que ya existen
		 */
		@PostMapping("/similares")
		@Operation(operationId = "preguntasSimilares", summary = "Preguntas idénticas o parecidas que ya existen")
		public java.util.List<ServicioDuplicados.Similar> similares(@Valid @RequestBody ServicioDuplicados.PeticionSimilares peticion) {
			return duplicados.similares(peticion.enunciado(), peticion.opciones(), peticion.excluirId(),
					es.oposiciones.comun.seguridad.UsuarioActual.id());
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
		 * @param id       pregunta de empresa
		 * @param peticion PUBLICA o EMPRESA
		 * @return pregunta modificada
		 */
		@PostMapping("/{id}/visibilidad")
		@Operation(operationId = "cambiarVisibilidadPregunta",
				summary = "Una pregunta de empresa pasa a pública o solo para la empresa y sus alumnos")
		public PreguntaDetalle cambiarVisibilidad(@PathVariable long id,
				@Valid @RequestBody PreguntaDtos.PeticionVisibilidad peticion) {
			return servicio.cambiarVisibilidad(id, peticion.visibilidad());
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
				@RequestParam(defaultValue = "false") boolean vigencia,
				@ParameterObject @PageableDefault(size = 20, sort = "fechaCreacion", direction = Sort.Direction.DESC)
				Pageable pageable) {
			return servicio.buscar(estado, texto, vigencia, pageable);
		}
	}
}
