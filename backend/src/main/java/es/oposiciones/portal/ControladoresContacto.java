package es.oposiciones.portal;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.oposiciones.comun.web.Pagina;
import es.oposiciones.portal.ServicioContacto.MensajeContactoDto;
import es.oposiciones.portal.ServicioContacto.PeticionAtencion;
import es.oposiciones.portal.ServicioContacto.PeticionContacto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Formulario de contacto y bandeja de la administración.
 */
public final class ControladoresContacto {

	private ControladoresContacto() {
	}

	/** Formulario público (también sin cuenta). */
	@RestController
	@RequestMapping("/api/v1/contacto")
	@Tag(name = "Portal")
	public static class Publico {

		private final ServicioContacto servicio;

		/**
		 * @param servicio contacto
		 */
		public Publico(ServicioContacto servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param p mensaje
		 * @return número del mensaje
		 */
		@PostMapping
		@ResponseStatus(HttpStatus.CREATED)
		@Operation(operationId = "enviarContacto", summary = "Envía un mensaje a la administración")
		public Map<String, Long> enviar(@Valid @RequestBody PeticionContacto p) {
			return Map.of("id", servicio.enviar(p));
		}
	}

	/** Bandeja: solo administradores. */
	@RestController
	@RequestMapping("/api/v1/admin/contacto")
	@Tag(name = "Administración: contacto")
	public static class Admin {

		private final ServicioContacto servicio;

		/**
		 * @param servicio contacto
		 */
		public Admin(ServicioContacto servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param atendidos atendidos o pendientes (por defecto)
		 * @param pagina    página
		 * @param tamano    tamaño
		 * @return mensajes
		 */
		@GetMapping
		@Operation(operationId = "adminListarContacto", summary = "Mensajes de contacto")
		public Pagina<MensajeContactoDto> listar(@RequestParam(defaultValue = "false") boolean atendidos,
				@RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "20") int tamano) {
			return servicio.listar(atendidos, pagina, tamano);
		}

		/**
		 * @param id mensaje pendiente
		 * @param p  nota interna
		 */
		@PostMapping("/{id}/atender")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminAtenderContacto", summary = "Marca un mensaje como atendido")
		public void atender(@PathVariable long id, @Valid @RequestBody(required = false) PeticionAtencion p) {
			servicio.atender(id, p);
		}
	}
}
