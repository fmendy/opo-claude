package es.oposiciones.examen;

import java.net.URI;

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
import es.oposiciones.examen.IntentoDtos.IntentoDto;
import es.oposiciones.examen.IntentoDtos.ResultadoAnonimo;
import es.oposiciones.examen.PlantillaDtos.CorreccionPlantilla;
import es.oposiciones.examen.PlantillaDtos.ExamenAleatorio;
import es.oposiciones.examen.PlantillaDtos.PlantillaDto;
import es.oposiciones.examen.PlantillaDtos.PlantillaParaHacer;
import es.oposiciones.examen.PlantillaDtos.PlantillaPeticion;
import es.oposiciones.examen.PlantillaDtos.PlantillaResumen;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Plantillas de examen y exámenes aleatorios (plan §7.2).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Exámenes")
public class ControladorPlantilla {

	private final ServicioPlantilla servicio;
	private final ServicioIntento intentos;
	private final ServicioPdfExamen pdf;

	/**
	 * @param servicio plantillas
	 * @param intentos realización de exámenes
	 * @param pdf      paquete PDF
	 */
	public ControladorPlantilla(ServicioPlantilla servicio, ServicioIntento intentos, ServicioPdfExamen pdf) {
		this.servicio = servicio;
		this.intentos = intentos;
		this.pdf = pdf;
	}

	/**
	 * @param id plantilla pública o propia
	 * @return ZIP con el examen, la hoja de respuestas y las soluciones (si es aleatoria, sorteo nuevo)
	 */
	@GetMapping(value = "/plantillas/{id}/pdf", produces = "application/zip")
	@Operation(operationId = "pdfPlantilla", summary = "Examen, hoja de respuestas y soluciones en PDF (ZIP)")
	public ResponseEntity<byte[]> pdf(@PathVariable long id) {
		return ControladoresExamenOficial.zip(pdf.plantilla(id), "plantilla-" + id + ".zip");
	}

	/**
	 * @param texto    texto del título (opcional)
	 * @param pageable página
	 * @return plantillas públicas
	 */
	@GetMapping("/plantillas")
	@Operation(operationId = "listarPlantillas", summary = "Plantillas de examen públicas")
	public Pagina<PlantillaResumen> publicas(@RequestParam(required = false) String texto,
			@ParameterObject @PageableDefault(size = 20, sort = "titulo", direction = Sort.Direction.ASC) Pageable pageable) {
		return servicio.publicas(texto, pageable);
	}

	/**
	 * @param pageable página
	 * @return plantillas propias
	 */
	@GetMapping("/plantillas/mias")
	@Operation(operationId = "listarMisPlantillas", summary = "Mis plantillas de examen")
	public Pagina<PlantillaResumen> mias(
			@ParameterObject @PageableDefault(size = 20, sort = "titulo", direction = Sort.Direction.ASC) Pageable pageable) {
		return servicio.mias(pageable);
	}

	/**
	 * @param id plantilla pública o propia
	 * @return detalle
	 */
	@GetMapping("/plantillas/{id}")
	@Operation(operationId = "obtenerPlantilla", summary = "Detalle de una plantilla")
	public PlantillaDto obtener(@PathVariable long id) {
		return servicio.obtener(id);
	}

	/**
	 * @param peticion datos y preguntas o reglas
	 * @return plantilla creada
	 */
	@PostMapping("/plantillas")
	@Operation(operationId = "crearPlantilla", summary = "Crea una plantilla de examen")
	public ResponseEntity<PlantillaDto> crear(@Valid @RequestBody PlantillaPeticion peticion) {
		PlantillaDto p = servicio.crear(peticion);
		return ResponseEntity.created(URI.create("/api/v1/plantillas/" + p.resumen().id())).body(p);
	}

	/**
	 * @param id       plantilla propia
	 * @param peticion datos con la versión leída
	 * @return plantilla modificada
	 */
	@PutMapping("/plantillas/{id}")
	@Operation(operationId = "modificarPlantilla", summary = "Modifica una plantilla propia")
	public PlantillaDto modificar(@PathVariable long id, @Valid @RequestBody PlantillaPeticion peticion) {
		return servicio.modificar(id, peticion);
	}

	/**
	 * @param id      plantilla propia
	 * @param version versión leída
	 */
	@DeleteMapping("/plantillas/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "eliminarPlantilla", summary = "Borrado lógico de una plantilla propia")
	public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
		servicio.eliminar(id, version);
	}

	/**
	 * @param id plantilla pública
	 * @return preguntas sin solución (si es aleatoria, un sorteo nuevo)
	 */
	@GetMapping("/plantillas/{id}/preguntas")
	@Operation(operationId = "preguntasPlantilla", summary = "Preguntas de una plantilla para hacerla sin sesión")
	public PlantillaParaHacer preguntas(@PathVariable long id) {
		return intentos.paraHacerPlantilla(id);
	}

	/**
	 * @param id       plantilla pública
	 * @param peticion todas las preguntas mostradas con su respuesta
	 * @return resultado y soluciones (no se guarda nada)
	 */
	@PostMapping("/plantillas/{id}/corregir")
	@Operation(operationId = "corregirPlantillaAnonima", summary = "Corrige una plantilla hecha sin sesión, sin guardar nada")
	public ResultadoAnonimo corregir(@PathVariable long id, @Valid @RequestBody CorreccionPlantilla peticion) {
		return intentos.corregirPlantilla(id, peticion);
	}

	/**
	 * @param id       ejercicio oficial publicado
	 * @param peticion modo (por defecto, simulacro)
	 * @return intento empezado
	 */
	@PostMapping("/examenes/oficiales/{id}/simulacro")
	@Operation(operationId = "iniciarSimulacroOficial",
			summary = "Genera con preguntas del banco un simulacro con la estructura de un ejercicio oficial y lo empieza")
	public ResponseEntity<IntentoDto> simulacro(@PathVariable long id,
			@RequestBody(required = false) IntentoDtos.PeticionSimulacro peticion) {
		IntentoDto i = intentos.iniciarSimulacro(id, peticion);
		return ResponseEntity.created(URI.create("/api/v1/intentos/" + i.id())).body(i);
	}

	/**
	 * @param peticion reglas, puntuación y modo
	 * @return intento empezado
	 */
	@PostMapping("/examenes/aleatorio")
	@Operation(operationId = "iniciarExamenAleatorio", summary = "Genera un examen aleatorio y lo empieza")
	public ResponseEntity<IntentoDto> aleatorio(@Valid @RequestBody ExamenAleatorio peticion) {
		IntentoDto i = intentos.iniciarAleatorio(peticion);
		return ResponseEntity.created(URI.create("/api/v1/intentos/" + i.id())).body(i);
	}
}
