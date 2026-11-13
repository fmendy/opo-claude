package es.oposiciones.empresa;

import java.net.URI;
import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import es.oposiciones.empresa.CatalogosEmpresa.EstadoEmpresa;
import es.oposiciones.empresa.EmpresaDtos.EmpresaDto;
import es.oposiciones.empresa.EmpresaDtos.PeticionEmpresa;
import es.oposiciones.empresa.EmpresaDtos.PeticionGestor;
import es.oposiciones.empresa.EmpresaDtos.PeticionMotivo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * API de empresas: alta y gestión por sus miembros, y verificación por administradores.
 */
public final class ControladoresEmpresa {

	private ControladoresEmpresa() {
	}

	/** Empresas del usuario registrado. */
	@RestController
	@RequestMapping("/api/v1/empresas")
	@Tag(name = "Empresas")
	public static class Miembros {

		private final ServicioEmpresa servicio;

		/**
		 * @param servicio servicio de empresas
		 */
		public Miembros(ServicioEmpresa servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param peticion datos de la empresa
		 * @return 201 con la empresa pendiente de verificación
		 */
		@PostMapping
		@Operation(operationId = "solicitarEmpresa", summary = "Solicita el alta de una empresa (queda pendiente de verificación)")
		public ResponseEntity<EmpresaDto> solicitar(@Valid @RequestBody PeticionEmpresa peticion) {
			EmpresaDto e = servicio.solicitar(peticion);
			return ResponseEntity.created(URI.create("/api/v1/empresas/" + e.id())).body(e);
		}

		/**
		 * @return empresas a las que pertenezco
		 */
		@GetMapping("/mias")
		@Operation(operationId = "misEmpresas", summary = "Empresas a las que pertenezco, con mi rol")
		public List<EmpresaDto> mias() {
			return servicio.mias();
		}

		/**
		 * @param id id
		 * @return empresa (miembros o administradores; si no, 404)
		 */
		@GetMapping("/{id}")
		@Operation(operationId = "obtenerEmpresa", summary = "Detalle de una empresa de la que soy miembro")
		public EmpresaDto obtener(@PathVariable long id) {
			return servicio.obtener(id);
		}

		/**
		 * @param id       id
		 * @param peticion datos con la versión leída
		 * @return empresa modificada
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "modificarEmpresa", summary = "El propietario corrige los datos (si estaba rechazada, se reenvía)")
		public EmpresaDto modificar(@PathVariable long id, @Valid @RequestBody PeticionEmpresa peticion) {
			return servicio.modificar(id, peticion);
		}

		/**
		 * @param id       empresa
		 * @param peticion nick del gestor
		 * @return empresa con sus miembros
		 */
		@PostMapping("/{id}/gestores")
		@Operation(operationId = "anadirGestorEmpresa", summary = "El propietario añade un gestor por su nick")
		public EmpresaDto anadirGestor(@PathVariable long id, @Valid @RequestBody PeticionGestor peticion) {
			return servicio.anadirGestor(id, peticion.nick());
		}

		/**
		 * @param id        empresa
		 * @param usuarioId gestor que sale
		 */
		@DeleteMapping("/{id}/miembros/{usuarioId}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "quitarMiembroEmpresa", summary = "Quita un gestor (el propietario o el propio gestor)")
		public void quitarMiembro(@PathVariable long id, @PathVariable long usuarioId) {
			servicio.quitarMiembro(id, usuarioId);
		}
	}

	/** Verificación de empresas. Solo administradores (regla de URL y {@code @PreAuthorize}). */
	@RestController
	@RequestMapping("/api/v1/admin/empresas")
	@Tag(name = "Administración: empresas")
	public static class Administracion {

		private final ServicioEmpresa servicio;

		/**
		 * @param servicio servicio de empresas
		 */
		public Administracion(ServicioEmpresa servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param estado   filtro opcional por estado
		 * @param pageable paginación
		 * @return empresas
		 */
		@GetMapping
		@Operation(operationId = "adminListarEmpresas", summary = "Empresas, filtrables por estado (las más antiguas primero)")
		public Pagina<EmpresaDto> listar(@RequestParam(required = false) EstadoEmpresa estado,
				@ParameterObject @PageableDefault(size = 20, sort = "fechaCreacion", direction = Sort.Direction.ASC)
				Pageable pageable) {
			return servicio.listar(estado, pageable);
		}

		/**
		 * @param id id
		 * @return empresa verificada
		 */
		@PostMapping("/{id}/verificar")
		@Operation(operationId = "adminVerificarEmpresa", summary = "Verifica una empresa pendiente o reactiva una suspendida")
		public EmpresaDto verificar(@PathVariable long id) {
			return servicio.verificar(id);
		}

		/**
		 * @param id       id
		 * @param peticion motivo
		 * @return empresa rechazada
		 */
		@PostMapping("/{id}/rechazar")
		@Operation(operationId = "adminRechazarEmpresa", summary = "Rechaza una empresa pendiente con un motivo")
		public EmpresaDto rechazar(@PathVariable long id, @Valid @RequestBody PeticionMotivo peticion) {
			return servicio.rechazar(id, peticion.motivo());
		}

		/**
		 * @param id       id
		 * @param peticion motivo
		 * @return empresa suspendida
		 */
		@PostMapping("/{id}/suspender")
		@Operation(operationId = "adminSuspenderEmpresa", summary = "Suspende una empresa verificada con un motivo")
		public EmpresaDto suspender(@PathVariable long id, @Valid @RequestBody PeticionMotivo peticion) {
			return servicio.suspender(id, peticion.motivo());
		}
	}
}
