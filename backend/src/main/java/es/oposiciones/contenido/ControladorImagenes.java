package es.oposiciones.contenido;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.comun.error.ErrorNegocio;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Imágenes del contenido (capturas de los cuestionarios oficiales), públicas: las citan los
 * enunciados de las secciones de los exámenes.
 */
@RestController
@RequestMapping("/api/v1/imagenes")
@Tag(name = "Imágenes")
public class ControladorImagenes {

	private final ServicioImagenes imagenes;

	/**
	 * @param imagenes servicio de imágenes
	 */
	public ControladorImagenes(ServicioImagenes imagenes) {
		this.imagenes = imagenes;
	}

	/**
	 * @param clave       clave de la imagen
	 * @param siNoCoincide ETag que ya tiene el navegador
	 * @return la imagen (o 304 si no ha cambiado)
	 */
	@GetMapping("/{clave}")
	@Operation(operationId = "obtenerImagen", summary = "Imagen del contenido por su clave")
	public ResponseEntity<byte[]> obtener(@PathVariable String clave,
			@RequestHeader(value = "If-None-Match", required = false) String siNoCoincide) {
		ServicioImagenes.Imagen i = imagenes.leer(clave).orElseThrow(() -> ErrorNegocio.noEncontrado("imagen", clave));
		String etag = "\"" + i.huella() + "\"";
		CacheControl cache = CacheControl.maxAge(Duration.ofDays(1)).cachePublic();
		if (etag.equals(siNoCoincide)) {
			return ResponseEntity.status(304).eTag(etag).cacheControl(cache).build();
		}
		return ResponseEntity.ok().contentType(MediaType.parseMediaType(i.tipo())).eTag(etag).cacheControl(cache)
				.header("X-Content-Type-Options", "nosniff").body(i.datos());
	}
}
