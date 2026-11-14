package es.oposiciones.privacidad;

import java.time.LocalDate;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/**
 * Derechos RGPD de la cuenta: exportar todos los datos y borrarla (anonimizarla).
 */
@RestController
@RequestMapping("/api/v1/cuenta")
@Tag(name = "Cuenta y RGPD")
public class ControladorPrivacidad {

	private final ServicioDatosPersonales datos;
	private final ServicioBajaCuenta baja;

	/**
	 * @param datos exportación
	 * @param baja  baja de la cuenta
	 */
	public ControladorPrivacidad(ServicioDatosPersonales datos, ServicioBajaCuenta baja) {
		this.datos = datos;
		this.baja = baja;
	}

	/**
	 * @param confirmacion nick del usuario, escrito para confirmar
	 */
	public record PeticionBaja(@NotBlank String confirmacion) {
	}

	/**
	 * @param formato JSON (por defecto) o CSV (ZIP con un fichero por apartado)
	 * @return fichero descargable con todos mis datos
	 */
	@GetMapping("/exportacion")
	@Operation(operationId = "exportarMisDatos", summary = "Descarga todos mis datos (JSON o ZIP de CSV)")
	public ResponseEntity<byte[]> exportar(@RequestParam(defaultValue = "JSON") String formato) {
		boolean csv = "CSV".equalsIgnoreCase(formato);
		String nombre = "mis-datos-" + LocalDate.now() + (csv ? ".zip" : ".json");
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nombre).build().toString())
				.contentType(csv ? MediaType.parseMediaType("application/zip") : MediaType.APPLICATION_JSON)
				.body(csv ? datos.csv() : datos.json());
	}

	/**
	 * @param peticion nick escrito por el usuario para confirmar
	 */
	@DeleteMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(operationId = "borrarMiCuenta", summary = "Borra mi cuenta: queda anonimizada y no se puede deshacer")
	public void borrar(@Valid @RequestBody PeticionBaja peticion) {
		baja.darDeBaja(peticion.confirmacion());
	}
}
