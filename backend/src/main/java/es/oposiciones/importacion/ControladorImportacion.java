package es.oposiciones.importacion;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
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
import es.oposiciones.importacion.ImportacionDtos.Lote;
import es.oposiciones.importacion.ImportacionDtos.VistaPrevia;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Importación de preguntas por CSV (plan §7.7) para opositores y administradores.
 */
@RestController
@RequestMapping("/api/v1/importaciones")
@Tag(name = "Importación")
public class ControladorImportacion {

	private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

	/** Tamaño máximo del fichero (plan §7.7). */
	private static final long MAXIMO_BYTES = 5L * 1024 * 1024;

	private final ServicioImportacion servicio;
	private final ServicioExportacion exportacion;

	/**
	 * @param servicio    servicio de importación
	 * @param exportacion servicio de exportación
	 */
	public ControladorImportacion(ServicioImportacion servicio, ServicioExportacion exportacion) {
		this.servicio = servicio;
		this.exportacion = exportacion;
	}

	/**
	 * @param formato CSV, EXCEL, AIKEN o GIFT
	 * @param todas   todas las preguntas (solo administradores); si no, las propias
	 * @return fichero; la cabecera {@code X-Preguntas-Omitidas} cuenta las que el formato no admite
	 */
	@GetMapping("/exportar")
	@Operation(operationId = "exportarPreguntas", summary = "Exporta mis preguntas (o todas, si eres administrador) en CSV, Excel, Aiken o GIFT")
	public ResponseEntity<byte[]> exportar(@RequestParam(defaultValue = "CSV") String formato,
			@RequestParam(defaultValue = "false") boolean todas) {
		ServicioExportacion.Exportacion e = exportacion.exportar(formato, todas);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(e.tipo()))
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(e.nombre()).build().toString())
				.header("X-Preguntas-Exportadas", String.valueOf(e.preguntas()))
				.header("X-Preguntas-Omitidas", String.valueOf(e.omitidas()))
				.body(e.contenido());
	}

	/**
	 * @return plantilla con la cabecera y dos ejemplos
	 */
	@GetMapping(value = "/plantilla-csv", produces = "text/csv")
	@Operation(operationId = "plantillaImportacion", summary = "Plantilla CSV para importar preguntas")
	public ResponseEntity<byte[]> plantilla() {
		return fichero("plantilla-preguntas.csv", servicio.plantilla());
	}

	/**
	 * @return ids de oposiciones, temas, categorías y normas
	 */
	@GetMapping(value = "/referencias-csv", produces = "text/csv")
	@Operation(operationId = "referenciasImportacion", summary = "CSV de apoyo con los ids que se pueden usar")
	public ResponseEntity<byte[]> referencias() {
		return fichero("referencias.csv", servicio.referencias());
	}

	/**
	 * @return mis importaciones
	 */
	@GetMapping
	@Operation(operationId = "listarImportaciones", summary = "Mis importaciones recientes")
	public List<Lote> mias() {
		return servicio.mios();
	}

	/**
	 * @param fichero      CSV en UTF-8, Excel (.xlsx), Aiken o GIFT (máximo 5 MB y 5000 filas)
	 * @param formato      CSV, EXCEL, AIKEN o GIFT (por defecto, según la extensión)
	 * @param temaIds      temas para las preguntas que no los indican
	 * @param categoriaIds categorías para las preguntas que no las indican
	 * @return vista previa: nada se crea hasta confirmar
	 * @throws IOException si no se puede leer el fichero subido
	 */
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@Operation(operationId = "subirImportacion", summary = "Sube un CSV, Excel, Aiken o GIFT y lo valida sin crear preguntas")
	public ResponseEntity<VistaPrevia> subir(@RequestPart("fichero") MultipartFile fichero,
			@RequestParam(required = false) String formato, @RequestParam(required = false) List<Long> temaIds,
			@RequestParam(required = false) List<Long> categoriaIds) throws IOException {
		// Tomcat ya corta en spring.servlet.multipart.max-file-size; esto cubre cualquier otro contenedor
		if (fichero.getSize() > MAXIMO_BYTES) {
			throw new ErrorNegocio(HttpStatus.PAYLOAD_TOO_LARGE, "fichero-demasiado-grande",
					"El fichero supera los 5 MB. Divídelo en varios.");
		}
		VistaPrevia v = servicio.subir(fichero.getOriginalFilename(), fichero.getBytes(), formato, temaIds,
				categoriaIds);
		return ResponseEntity.created(URI.create("/api/v1/importaciones/" + v.lote().id())).body(v);
	}

	/**
	 * @param id importación
	 * @return vista previa o resultado
	 */
	@GetMapping("/{id}")
	@Operation(operationId = "obtenerImportacion", summary = "Vista previa o resultado de una importación")
	public VistaPrevia obtener(@PathVariable long id) {
		return servicio.obtener(id);
	}

	/**
	 * @param id importación validada
	 * @return importación en estado IMPORTANDO (202)
	 */
	@PostMapping("/{id}/confirmar")
	@Operation(operationId = "confirmarImportacion",
			summary = "Crea en segundo plano las preguntas válidas; consulta la importación hasta que esté IMPORTADA")
	public ResponseEntity<VistaPrevia> confirmar(@PathVariable long id) {
		return ResponseEntity.accepted().body(servicio.confirmar(id));
	}

	/**
	 * @param id importación
	 * @return filas rechazadas con una columna «errores»
	 */
	@GetMapping(value = "/{id}/errores.csv", produces = "text/csv")
	@Operation(operationId = "erroresImportacion", summary = "Filas rechazadas, para corregirlas y volver a subirlas")
	public ResponseEntity<byte[]> errores(@PathVariable long id) {
		return fichero("errores-importacion-" + id + ".csv", servicio.erroresCsv(id));
	}

	private static ResponseEntity<byte[]> fichero(String nombre, byte[] contenido) {
		return ResponseEntity.ok()
				.contentType(CSV)
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nombre).build().toString())
				.body(contenido);
	}
}
