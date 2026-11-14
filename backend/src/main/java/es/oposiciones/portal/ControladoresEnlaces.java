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

import es.oposiciones.portal.ServicioEnlaces.CategoriaEnlaceDto;
import es.oposiciones.portal.ServicioEnlaces.EnlaceInteresDto;
import es.oposiciones.portal.ServicioEnlaces.GrupoEnlacesInteres;
import es.oposiciones.portal.ServicioEnlaces.PeticionCategoriaEnlace;
import es.oposiciones.portal.ServicioEnlaces.PeticionEnlaceInteres;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Enlaces de interés: consulta pública y mantenimiento de administración.
 */
public final class ControladoresEnlaces {

	private ControladoresEnlaces() {
	}

	/** Pie de página (también anónimos). */
	@RestController
	@RequestMapping("/api/v1/enlaces")
	@Tag(name = "Portal")
	public static class Publico {

		private final ServicioEnlaces servicio;

		/**
		 * @param servicio enlaces
		 */
		public Publico(ServicioEnlaces servicio) {
			this.servicio = servicio;
		}

		/**
		 * @return enlaces activos por categoría
		 */
		@GetMapping
		@Operation(operationId = "enlacesInteres", summary = "Enlaces de interés agrupados por categoría")
		public List<GrupoEnlacesInteres> listar() {
			return servicio.publicos();
		}
	}

	/** Mantenimiento: solo administradores. */
	@RestController
	@RequestMapping("/api/v1/admin/enlaces")
	@Tag(name = "Administración: enlaces")
	public static class Admin {

		private final ServicioEnlaces servicio;

		/**
		 * @param servicio enlaces
		 */
		public Admin(ServicioEnlaces servicio) {
			this.servicio = servicio;
		}

		/**
		 * @return todos los enlaces
		 */
		@GetMapping
		@Operation(operationId = "adminListarEnlaces", summary = "Todos los enlaces de interés")
		public List<EnlaceInteresDto> listar() {
			return servicio.todos();
		}

		/**
		 * @param p datos
		 * @return enlace creado
		 */
		@PostMapping
		@ResponseStatus(HttpStatus.CREATED)
		@Operation(operationId = "adminCrearEnlace", summary = "Crea un enlace de interés")
		public EnlaceInteresDto crear(@Valid @RequestBody PeticionEnlaceInteres p) {
			return servicio.crear(p);
		}

		/**
		 * @param id enlace
		 * @param p  datos con la versión leída
		 * @return enlace modificado
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "adminModificarEnlace", summary = "Modifica un enlace de interés")
		public EnlaceInteresDto modificar(@PathVariable long id, @Valid @RequestBody PeticionEnlaceInteres p) {
			return servicio.modificar(id, p);
		}

		/**
		 * @param id      enlace
		 * @param version versión leída
		 */
		@DeleteMapping("/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminEliminarEnlace", summary = "Borra un enlace de interés")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}

		/**
		 * @return categorías
		 */
		@GetMapping("/categorias")
		@Operation(operationId = "adminListarCategoriasEnlace", summary = "Categorías de enlaces")
		public List<CategoriaEnlaceDto> categorias() {
			return servicio.categorias();
		}

		/**
		 * @param p datos
		 * @return categoría creada
		 */
		@PostMapping("/categorias")
		@ResponseStatus(HttpStatus.CREATED)
		@Operation(operationId = "adminCrearCategoriaEnlace", summary = "Crea una categoría de enlaces")
		public CategoriaEnlaceDto crearCategoria(@Valid @RequestBody PeticionCategoriaEnlace p) {
			return servicio.crearCategoria(p);
		}

		/**
		 * @param id categoría
		 * @param p  datos con la versión leída
		 * @return categoría modificada
		 */
		@PutMapping("/categorias/{id}")
		@Operation(operationId = "adminModificarCategoriaEnlace", summary = "Modifica una categoría de enlaces")
		public CategoriaEnlaceDto modificarCategoria(@PathVariable long id, @Valid @RequestBody PeticionCategoriaEnlace p) {
			return servicio.modificarCategoria(id, p);
		}

		/**
		 * @param id      categoría sin enlaces
		 * @param version versión leída
		 */
		@DeleteMapping("/categorias/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminEliminarCategoriaEnlace", summary = "Borra una categoría de enlaces vacía")
		public void eliminarCategoria(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminarCategoria(id, version);
		}
	}
}
