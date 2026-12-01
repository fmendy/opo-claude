package es.oposiciones.examen;

import java.net.URI;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.examen.IntentoDtos.Comprobar;
import es.oposiciones.examen.IntentoDtos.EstadoGuardado;
import es.oposiciones.examen.IntentoDtos.GuardarRespuestas;
import es.oposiciones.examen.IntentoDtos.IniciarIntento;
import es.oposiciones.examen.IntentoDtos.IntentoDto;
import es.oposiciones.examen.IntentoDtos.IntentoResumen;
import es.oposiciones.examen.IntentoDtos.PreguntaIntento;
import es.oposiciones.examen.PlantillaDtos.GuardarComoPlantilla;
import es.oposiciones.examen.PlantillaDtos.PlantillaDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Intentos de examen de los usuarios registrados (plan §7.2). Cada usuario solo ve los suyos.
 */
@RestController
@RequestMapping("/api/v1/intentos")
@Tag(name = "Exámenes")
public class ControladorIntento {

	private static final int MAXIMO_CLAVE = 100;

	private final ServicioIntento servicio;
	private final ServicioPlantilla plantillas;

	/**
	 * @param servicio   realización de exámenes
	 * @param plantillas plantillas de examen
	 */
	public ControladorIntento(ServicioIntento servicio, ServicioPlantilla plantillas) {
		this.servicio = servicio;
		this.plantillas = plantillas;
	}

	/**
	 * @param peticion examen y modo
	 * @return intento empezado
	 */
	@PostMapping
	@Operation(operationId = "iniciarIntento", summary = "Empieza un intento de examen")
	public ResponseEntity<IntentoDto> iniciar(@Valid @RequestBody IniciarIntento peticion) {
		IntentoDto i = servicio.iniciar(peticion);
		return ResponseEntity.created(URI.create("/api/v1/intentos/" + i.id())).body(i);
	}

	/**
	 * @param estado          EN_CURSO, FINALIZADO o ABANDONADO (opcional)
	 * @param examenOficialId examen (opcional)
	 * @param pageable        página
	 * @return intentos propios
	 */
	@GetMapping
	@Operation(operationId = "listarIntentos", summary = "Mis intentos de examen")
	public Pagina<IntentoResumen> listar(@RequestParam(required = false) String estado,
			@RequestParam(required = false) Long examenOficialId,
			@ParameterObject @PageableDefault(size = 20, sort = "fechaInicio", direction = Sort.Direction.DESC)
			Pageable pageable) {
		return servicio.listar(estado, examenOficialId, pageable);
	}

	/**
	 * @param id intento
	 * @return intento (para reanudarlo o revisarlo)
	 */
	@GetMapping("/{id}")
	@Operation(operationId = "obtenerIntento", summary = "Un intento con sus respuestas")
	public IntentoDto obtener(@PathVariable long id) {
		return servicio.obtener(id);
	}

	/**
	 * @param id       intento en curso
	 * @param peticion respuestas que cambian
	 * @return estado del guardado
	 */
	@PutMapping("/{id}/respuestas")
	@Operation(operationId = "guardarRespuestasIntento", summary = "Guardado automático de respuestas y supuestos elegidos")
	public EstadoGuardado guardar(@PathVariable long id, @Valid @RequestBody GuardarRespuestas peticion) {
		return servicio.guardar(id, peticion);
	}

	/**
	 * @param id       intento en curso en modo estudio
	 * @param orden    pregunta
	 * @param peticion respuesta (opcional)
	 * @return pregunta con su solución
	 */
	@PostMapping("/{id}/preguntas/{orden}/comprobar")
	@Operation(operationId = "comprobarPreguntaIntento", summary = "Modo estudio: fija la respuesta y muestra la solución")
	public PreguntaIntento comprobar(@PathVariable long id, @PathVariable int orden,
			@RequestBody(required = false) Comprobar peticion) {
		return servicio.comprobar(id, orden, peticion == null ? null : peticion.opcionId(),
				peticion == null ? null : peticion.dudosa());
	}

	/**
	 * @param id       intento
	 * @param clave    Idempotency-Key: repetirla devuelve el mismo resultado
	 * @param peticion últimas respuestas (opcional)
	 * @return intento corregido
	 */
	@PostMapping("/{id}/corregir")
	@Operation(operationId = "corregirIntento", summary = "Corrige un intento (idempotente con Idempotency-Key)")
	public IntentoDto corregir(@PathVariable long id,
			@RequestHeader(name = "Idempotency-Key", required = false) String clave,
			@Valid @RequestBody(required = false) GuardarRespuestas peticion) {
		if (clave != null && (clave.isBlank() || clave.length() > MAXIMO_CLAVE)) {
			throw ErrorNegocio.reglaIncumplida("clave-idempotencia",
					"La cabecera Idempotency-Key debe tener entre 1 y " + MAXIMO_CLAVE + " caracteres.");
		}
		return servicio.corregir(id, clave, peticion);
	}

	/**
	 * @param id       intento propio de una plantilla o aleatorio
	 * @param peticion título y visibilidad
	 * @return plantilla fija con sus preguntas
	 */
	@PostMapping("/{id}/plantilla")
	@Operation(operationId = "guardarIntentoComoPlantilla", summary = "Guarda las preguntas de un intento como plantilla")
	public ResponseEntity<PlantillaDto> comoPlantilla(@PathVariable long id,
			@Valid @RequestBody GuardarComoPlantilla peticion) {
		PlantillaDto p = plantillas.desdeIntento(id, peticion);
		return ResponseEntity.created(URI.create("/api/v1/plantillas/" + p.resumen().id())).body(p);
	}

	/**
	 * @param id intento en curso
	 */
	@PostMapping("/{id}/abandonar")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "abandonarIntento", summary = "Abandona un intento en curso")
	public void abandonar(@PathVariable long id) {
		servicio.abandonar(id);
	}
}
