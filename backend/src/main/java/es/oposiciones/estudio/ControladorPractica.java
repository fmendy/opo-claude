package es.oposiciones.estudio;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.estudio.ServicioPractica.Correccion;
import es.oposiciones.pregunta.PracticaDtos.ArticuloConPreguntas;
import es.oposiciones.pregunta.PracticaDtos.Cobertura;
import es.oposiciones.pregunta.PracticaDtos.NormaConPreguntas;
import es.oposiciones.pregunta.PracticaDtos.PeticionAleatoria;
import es.oposiciones.pregunta.PracticaDtos.PreguntaPractica;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Práctica con preguntas aleatorias. Público: los anónimos practican sin guardar nada; si
 * llega un JWT válido, las respuestas se guardan para sus estadísticas.
 */
@RestController
@RequestMapping("/api/v1/preguntas")
@Tag(name = "Práctica")
public class ControladorPractica {

	private final ServicioPractica servicio;

	/**
	 * @param servicio servicio de práctica
	 */
	public ControladorPractica(ServicioPractica servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param versionId versión que se mostró
	 * @param opcionId  opción elegida ({@code null} = en blanco)
	 * @param tiempoMs  milisegundos empleados
	 * @param origen    ALEATORIA (por defecto) o REPASO
	 * @param dudosa    si el usuario marcó «Dudo» al responder (por defecto, no)
	 */
	public record PeticionCorreccion(@NotNull Long versionId, Long opcionId,
			@Min(0) @Max(86_400_000) Integer tiempoMs, String origen, Boolean dudosa) {
	}

	/**
	 * @param peticion alcance del sorteo
	 * @return pregunta con opciones barajadas y sin la respuesta correcta
	 */
	@PostMapping("/aleatoria")
	@Operation(operationId = "preguntaAleatoria", summary = "Sortea una pregunta visible dentro del alcance indicado")
	public PreguntaPractica aleatoria(@Valid @RequestBody PeticionAleatoria peticion) {
		return servicio.aleatoria(peticion);
	}

	/**
	 * @return normas citadas por preguntas que se pueden practicar, de la más citada a la menos
	 */
	@GetMapping("/normas")
	@Operation(operationId = "normasConPreguntas", summary = "Normas con preguntas para practicar")
	public List<NormaConPreguntas> normas() {
		return servicio.normas();
	}

	/**
	 * @param normaId norma
	 * @return sus artículos con preguntas, en orden
	 */
	@GetMapping("/normas/{normaId}/articulos")
	@Operation(operationId = "articulosConPreguntas", summary = "Artículos de una norma con preguntas para practicar")
	public List<ArticuloConPreguntas> articulos(@PathVariable long normaId) {
		return servicio.articulos(normaId);
	}

	/**
	 * @param peticion filtros de la práctica
	 * @return cuántas preguntas hay con esos filtros y cuántas ha respondido ya el usuario
	 */
	@PostMapping("/cobertura")
	@Operation(operationId = "coberturaPractica", summary = "Preguntas disponibles con unos filtros y cuántas ha visto el usuario")
	public Cobertura cobertura(@Valid @RequestBody PeticionAleatoria peticion) {
		return servicio.cobertura(peticion);
	}

	/**
	 * @param id       pregunta
	 * @param peticion versión y opción elegida
	 * @return corrección con explicación y fundamento
	 */
	@PostMapping("/{id}/corregir")
	@Operation(operationId = "corregirPregunta", summary = "Corrige una respuesta y la guarda si hay sesión")
	public Correccion corregir(@PathVariable long id, @Valid @RequestBody PeticionCorreccion peticion) {
		return servicio.corregir(id, peticion.versionId(), peticion.opcionId(), peticion.tiempoMs(), peticion.origen(),
				Boolean.TRUE.equals(peticion.dudosa()));
	}
}
