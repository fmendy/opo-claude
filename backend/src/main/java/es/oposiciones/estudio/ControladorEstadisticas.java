package es.oposiciones.estudio;

import java.time.Instant;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.estudio.EstadisticasDtos.Agrupacion;
import es.oposiciones.estudio.EstadisticasDtos.Evolucion;
import es.oposiciones.estudio.EstadisticasDtos.Grupo;
import es.oposiciones.estudio.EstadisticasDtos.Resumen;
import es.oposiciones.estudio.EstadisticasDtos.Seguridad;
import es.oposiciones.estudio.ServicioEstadisticas.Alcance;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Estadísticas del usuario autenticado (plan §7.3). Cada usuario solo ve las suyas y la
 * media agregada de todos.
 */
@RestController
@RequestMapping("/api/v1/estadisticas")
@Tag(name = "Estadísticas")
public class ControladorEstadisticas {

	private final ServicioEstadisticas servicio;

	/**
	 * @param servicio servicio de estadísticas
	 */
	public ControladorEstadisticas(ServicioEstadisticas servicio) {
		this.servicio = servicio;
	}

	/**
	 * @param desde       desde este instante (ISO 8601, incluido)
	 * @param hasta       hasta este instante (ISO 8601, excluido)
	 * @param oposicionId solo preguntas de esta oposición
	 * @return resumen general
	 */
	@GetMapping("/resumen")
	@Operation(operationId = "estadisticasResumen", summary = "Cifras generales del usuario y media de todos")
	public Resumen resumen(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant desde,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant hasta,
			@RequestParam(required = false) Long oposicionId) {
		return servicio.resumen(new Alcance(desde, hasta, oposicionId));
	}

	/**
	 * @param desde       desde este instante (ISO 8601, incluido)
	 * @param hasta       hasta este instante (ISO 8601, excluido)
	 * @param oposicionId solo preguntas de esta oposición
	 * @return cifras por categoría
	 */
	@GetMapping("/categorias")
	@Operation(operationId = "estadisticasCategorias", summary = "Cifras del usuario por categoría")
	public List<Grupo> categorias(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant desde,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant hasta,
			@RequestParam(required = false) Long oposicionId) {
		return servicio.porCategoria(new Alcance(desde, hasta, oposicionId));
	}

	/**
	 * @param desde       desde este instante (ISO 8601, incluido)
	 * @param hasta       hasta este instante (ISO 8601, excluido)
	 * @param oposicionId solo temas de esta oposición
	 * @return cifras por tema
	 */
	@GetMapping("/temas")
	@Operation(operationId = "estadisticasTemas", summary = "Cifras del usuario por tema")
	public List<Grupo> temas(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant desde,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant hasta,
			@RequestParam(required = false) Long oposicionId) {
		return servicio.porTema(new Alcance(desde, hasta, oposicionId));
	}

	/**
	 * @param desde desde este instante (ISO 8601, incluido)
	 * @param hasta hasta este instante (ISO 8601, excluido)
	 * @return cifras por oposición
	 */
	@GetMapping("/oposiciones")
	@Operation(operationId = "estadisticasOposiciones", summary = "Cifras del usuario por oposición")
	public List<Grupo> oposiciones(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant desde,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant hasta) {
		return servicio.porOposicion(new Alcance(desde, hasta, null));
	}

	/**
	 * @param desde       desde este instante (ISO 8601, incluido)
	 * @param hasta       hasta este instante (ISO 8601, excluido)
	 * @param oposicionId solo preguntas de esta oposición (y la puntuación de su último ejercicio oficial)
	 * @return acierto con y sin la marca «Dudo» y si compensa contestar las dudosas
	 */
	@GetMapping("/seguridad")
	@Operation(operationId = "estadisticasSeguridad", summary = "Cuánto acierta el usuario cuando duda y si le compensa arriesgar")
	public Seguridad seguridad(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant desde,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant hasta,
			@RequestParam(required = false) Long oposicionId) {
		return servicio.seguridad(new Alcance(desde, hasta, oposicionId));
	}

	/**
	 * @param desde       desde este instante (ISO 8601, incluido)
	 * @param hasta       hasta este instante (ISO 8601, excluido)
	 * @param oposicionId solo preguntas de esta oposición
	 * @param agrupacion  día, semana o mes
	 * @param zona        zona horaria IANA en la que se cortan los días
	 * @return evolución temporal
	 */
	@GetMapping("/evolucion")
	@Operation(operationId = "estadisticasEvolucion", summary = "Evolución del usuario en el tiempo")
	public Evolucion evolucion(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant desde,
			@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE_TIME) Instant hasta,
			@RequestParam(required = false) Long oposicionId,
			@RequestParam(defaultValue = "DIA") Agrupacion agrupacion,
			@Parameter(example = "Europe/Madrid") @RequestParam(defaultValue = "Europe/Madrid") String zona) {
		return servicio.evolucion(new Alcance(desde, hasta, oposicionId), agrupacion, zona);
	}
}
