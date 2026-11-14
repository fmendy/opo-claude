package es.oposiciones.paquete;

import java.io.IOException;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.paquete.PaqueteDtos.PaqueteDetalle;
import es.oposiciones.paquete.PaqueteDtos.PaqueteResumen;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Paquetes de contenido: importación con vista previa y exportación (solo administradores). */
@RestController
@RequestMapping("/api/v1/admin/paquetes")
@Tag(name = "Paquetes de contenido")
public class ControladorPaquetes {

	/** Tamaño máximo del fichero, como en las importaciones. */
	private static final long MAXIMO_BYTES = 5L * 1024 * 1024;

	private final ServicioPaquetes servicio;

	/**
	 * @param servicio servicio de paquetes
	 */
	public ControladorPaquetes(ServicioPaquetes servicio) {
		this.servicio = servicio;
	}

	/**
	 * @return los últimos paquetes subidos
	 */
	@GetMapping
	@Operation(operationId = "listarPaquetes", summary = "Paquetes de contenido subidos, del más reciente al más antiguo")
	public List<PaqueteResumen> listar() {
		return servicio.listar();
	}

	/**
	 * @param fichero paquete en JSON (UTF-8, máximo 5 MB)
	 * @return vista previa: nada cambia hasta aplicarlo
	 * @throws IOException si no se puede leer el fichero subido
	 */
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@Operation(operationId = "subirPaquete", summary = "Sube un paquete de contenido y muestra lo que crearía y cambiaría, sin aplicarlo")
	public PaqueteDetalle subir(@RequestPart("fichero") MultipartFile fichero) throws IOException {
		if (fichero.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("paquete-invalido", "El fichero está vacío.");
		}
		if (fichero.getSize() > MAXIMO_BYTES) {
			throw ErrorNegocio.reglaIncumplida("fichero-demasiado-grande",
					"El paquete no puede pasar de 5 MB; exporta o divide el contenido por oposiciones.");
		}
		return servicio.subir(fichero.getOriginalFilename(), fichero.getBytes());
	}

	/**
	 * @param id paquete
	 * @return paquete con su vista previa y su resultado
	 */
	@GetMapping("/{id}")
	@Operation(operationId = "obtenerPaquete", summary = "Paquete de contenido con su vista previa y, si se aplicó, su resultado")
	public PaqueteDetalle obtener(@PathVariable long id) {
		return servicio.obtener(id);
	}

	/**
	 * @param id paquete analizado
	 * @return paquete aplicándose (consulta {@code GET /{id}} hasta que termine)
	 */
	@PostMapping("/{id}/aplicar")
	@Operation(operationId = "aplicarPaquete", summary = "Aplica un paquete analizado en segundo plano")
	public ResponseEntity<PaqueteDetalle> aplicar(@PathVariable long id) {
		return ResponseEntity.status(HttpStatus.ACCEPTED).body(servicio.aplicar(id));
	}

	/**
	 * @param id paquete analizado
	 * @return paquete descartado
	 */
	@PostMapping("/{id}/descartar")
	@Operation(operationId = "descartarPaquete", summary = "Descarta un paquete analizado sin aplicarlo")
	public PaqueteDetalle descartar(@PathVariable long id) {
		return servicio.descartar(id);
	}

	/**
	 * @param oposicionId solo el contenido de esta oposición (por defecto, todo)
	 * @return paquete en JSON; {@code X-Preguntas-Exportadas} cuenta sus preguntas y
	 *         {@code X-Avisos-Exportacion} lo que el formato no puede expresar
	 */
	@GetMapping("/exportar")
	@Operation(operationId = "exportarPaquete", summary = "Exporta el contenido institucional como paquete de contenido")
	public ResponseEntity<byte[]> exportar(@RequestParam(required = false) Long oposicionId) {
		ServicioPaquetes.Exportacion e = servicio.exportar(oposicionId);
		return ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_JSON)
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(e.nombre()).build().toString())
				.header("X-Preguntas-Exportadas", String.valueOf(e.preguntas()))
				.header("X-Avisos-Exportacion", String.valueOf(e.avisos().size()))
				.body(e.contenido());
	}
}
