package es.oposiciones.portal;

import java.util.List;

import org.springframework.http.HttpStatus;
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
import es.oposiciones.portal.ServicioAvisos.AvisoAdminDto;
import es.oposiciones.portal.ServicioAvisos.AvisoPublico;
import es.oposiciones.portal.ServicioAvisos.PeticionAviso;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Avisos generales: consulta pública de los vigentes y gestión por la administración.
 */
public final class ControladoresAvisos {

	private ControladoresAvisos() {
	}

	/** Avisos vigentes, para cualquiera (también sin sesión). */
	@RestController
	@RequestMapping("/api/v1/avisos")
	@Tag(name = "Portal")
	public static class Publico {

		private final ServicioAvisos servicio;

		/**
		 * @param servicio avisos
		 */
		public Publico(ServicioAvisos servicio) {
			this.servicio = servicio;
		}

		/**
		 * @return avisos vigentes ahora
		 */
		@GetMapping
		@Operation(operationId = "avisosVigentes", summary = "Avisos generales vigentes")
		public List<AvisoPublico> vigentes() {
			return servicio.vigentes();
		}
	}

	/** Gestión de avisos: solo administradores. */
	@RestController
	@RequestMapping("/api/v1/admin/avisos")
	@Tag(name = "Administración: avisos")
	public static class Admin {

		private final ServicioAvisos servicio;

		/**
		 * @param servicio avisos
		 */
		public Admin(ServicioAvisos servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param pagina página
		 * @param tamano tamaño
		 * @return todos los avisos, los más recientes primero
		 */
		@GetMapping
		@Operation(operationId = "adminListarAvisos", summary = "Todos los avisos generales")
		public Pagina<AvisoAdminDto> listar(@RequestParam(defaultValue = "0") int pagina,
				@RequestParam(defaultValue = "20") int tamano) {
			return servicio.listar(pagina, tamano);
		}

		/**
		 * @param p datos
		 * @return aviso creado
		 */
		@PostMapping
		@ResponseStatus(HttpStatus.CREATED)
		@Operation(operationId = "adminCrearAviso", summary = "Crea un aviso general")
		public AvisoAdminDto crear(@Valid @RequestBody PeticionAviso p) {
			return servicio.crear(p);
		}

		/**
		 * @param id aviso
		 * @param p  datos con la versión leída
		 * @return aviso modificado
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "adminModificarAviso", summary = "Modifica un aviso general")
		public AvisoAdminDto modificar(@PathVariable long id, @Valid @RequestBody PeticionAviso p) {
			return servicio.modificar(id, p);
		}

		/**
		 * @param id      aviso
		 * @param version versión leída
		 */
		@DeleteMapping("/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminEliminarAviso", summary = "Borra un aviso general")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}
	}
}
