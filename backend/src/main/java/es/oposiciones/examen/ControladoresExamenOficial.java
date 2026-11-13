package es.oposiciones.examen;

import java.net.URI;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

import es.oposiciones.examen.ExamenDtos.AsignacionPreguntas;
import es.oposiciones.examen.ExamenDtos.ExamenOficialDto;
import es.oposiciones.examen.ExamenDtos.ExamenOficialPeticion;
import es.oposiciones.examen.ExamenDtos.ExamenOficialResumen;
import es.oposiciones.examen.ExamenDtos.PreguntaDeExamen;
import es.oposiciones.examen.IntentoDtos.CorreccionAnonima;
import es.oposiciones.examen.IntentoDtos.ExamenParaHacer;
import es.oposiciones.examen.IntentoDtos.ResultadoAnonimo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Controladores de exámenes oficiales: catálogo público y gestión.
 */
public final class ControladoresExamenOficial {

	private ControladoresExamenOficial() {
	}

	/**
	 * @param datos  ZIP
	 * @param nombre nombre del fichero
	 * @return descarga
	 */
	static ResponseEntity<byte[]> zip(byte[] datos, String nombre) {
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nombre).build().toString())
				.contentType(MediaType.parseMediaType("application/zip"))
				.body(datos);
	}

	/**
	 * Catálogo público de exámenes oficiales publicados.
	 */
	@RestController
	@RequestMapping("/api/v1/examenes/oficiales")
	@Tag(name = "Exámenes")
	public static class Publico {

		private final ServicioExamenOficial servicio;
		private final ServicioIntento intentos;
		private final ServicioPdfExamen pdf;

		/**
		 * @param servicio servicio de exámenes oficiales
		 * @param intentos realización de exámenes
		 * @param pdf      paquete PDF
		 */
		public Publico(ServicioExamenOficial servicio, ServicioIntento intentos, ServicioPdfExamen pdf) {
			this.servicio = servicio;
			this.intentos = intentos;
			this.pdf = pdf;
		}

		/**
		 * @param id examen
		 * @return ZIP con el examen, la hoja de respuestas y las soluciones (mismo orden de opciones)
		 */
		@GetMapping(value = "/{id}/pdf", produces = "application/zip")
		@Operation(operationId = "pdfExamenOficial", summary = "Examen, hoja de respuestas y soluciones en PDF (ZIP)")
		public ResponseEntity<byte[]> pdf(@PathVariable long id) {
			return ControladoresExamenOficial.zip(pdf.oficial(id), "examen-oficial-" + id + ".zip");
		}

		/**
		 * @param oposicionId oposición (opcional)
		 * @return exámenes publicados
		 */
		@GetMapping
		@Operation(operationId = "listarExamenesOficiales", summary = "Exámenes oficiales publicados")
		public List<ExamenOficialResumen> listar(@RequestParam(required = false) Long oposicionId) {
			return servicio.publicados(oposicionId);
		}

		/**
		 * @param id examen
		 * @return configuración y secciones
		 */
		@GetMapping("/{id}")
		@Operation(operationId = "obtenerExamenOficial", summary = "Configuración y secciones de un examen oficial")
		public ExamenOficialDto obtener(@PathVariable long id) {
			return servicio.obtenerPublicado(id);
		}

		/**
		 * Para hacer el examen sin sesión (con sesión, mejor {@code POST /api/v1/intentos}).
		 *
		 * @param id examen
		 * @return configuración y preguntas sin solución
		 */
		@GetMapping("/{id}/preguntas")
		@Operation(operationId = "preguntasExamenOficial", summary = "Preguntas de un examen oficial para hacerlo sin sesión")
		public ExamenParaHacer preguntas(@PathVariable long id) {
			return intentos.paraHacer(id);
		}

		/**
		 * @param id       examen
		 * @param peticion respuestas con la versión mostrada
		 * @return resultado y soluciones (no se guarda nada)
		 */
		@PostMapping("/{id}/corregir")
		@Operation(operationId = "corregirExamenOficialAnonimo", summary = "Corrige un examen hecho sin sesión, sin guardar nada")
		public ResultadoAnonimo corregir(@PathVariable long id, @Valid @RequestBody CorreccionAnonima peticion) {
			return intentos.corregirAnonimo(id, peticion);
		}
	}

	/**
	 * Gestión de exámenes oficiales (administración).
	 */
	@RestController
	@RequestMapping("/api/v1/admin/examenes-oficiales")
	@Tag(name = "Administración: exámenes")
	public static class Admin {

		private final ServicioExamenOficial servicio;

		/**
		 * @param servicio servicio de exámenes oficiales
		 */
		public Admin(ServicioExamenOficial servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param convocatoriaId convocatoria (opcional)
		 * @return todos los exámenes
		 */
		@GetMapping
		@Operation(operationId = "adminListarExamenesOficiales", summary = "Todos los exámenes oficiales")
		public List<ExamenOficialResumen> listar(@RequestParam(required = false) Long convocatoriaId) {
			return servicio.listar(convocatoriaId);
		}

		/**
		 * @param id examen
		 * @return detalle
		 */
		@GetMapping("/{id}")
		@Operation(operationId = "adminObtenerExamenOficial", summary = "Detalle de un examen oficial")
		public ExamenOficialDto obtener(@PathVariable long id) {
			return servicio.obtener(id);
		}

		/**
		 * @param peticion datos y secciones
		 * @return examen creado
		 */
		@PostMapping
		@Operation(operationId = "adminCrearExamenOficial", summary = "Crea un examen oficial")
		public ResponseEntity<ExamenOficialDto> crear(@Valid @RequestBody ExamenOficialPeticion peticion) {
			ExamenOficialDto e = servicio.crear(peticion);
			return ResponseEntity.created(URI.create("/api/v1/admin/examenes-oficiales/" + e.resumen().id())).body(e);
		}

		/**
		 * @param id       examen
		 * @param peticion datos y secciones con la versión leída
		 * @return examen modificado
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "adminModificarExamenOficial", summary = "Modifica un examen oficial")
		public ExamenOficialDto modificar(@PathVariable long id, @Valid @RequestBody ExamenOficialPeticion peticion) {
			return servicio.modificar(id, peticion);
		}

		/**
		 * @param id      examen
		 * @param version versión leída
		 */
		@DeleteMapping("/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminEliminarExamenOficial", summary = "Borrado lógico de un examen oficial")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}

		/**
		 * @param id examen
		 * @return preguntas en orden
		 */
		@GetMapping("/{id}/preguntas")
		@Operation(operationId = "adminPreguntasExamenOficial", summary = "Preguntas de un examen oficial")
		public List<PreguntaDeExamen> preguntas(@PathVariable long id) {
			return servicio.preguntas(id);
		}

		/**
		 * @param id       examen
		 * @param peticion preguntas en orden
		 * @return preguntas asignadas
		 */
		@PutMapping("/{id}/preguntas")
		@Operation(operationId = "adminAsignarPreguntasExamenOficial", summary = "Sustituye las preguntas de un examen oficial")
		public List<PreguntaDeExamen> asignar(@PathVariable long id, @Valid @RequestBody AsignacionPreguntas peticion) {
			return servicio.asignarPreguntas(id, peticion);
		}
	}
}
