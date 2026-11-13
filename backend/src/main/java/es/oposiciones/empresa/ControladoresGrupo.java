package es.oposiciones.empresa;

import java.net.URI;
import java.time.Instant;
import java.util.List;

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

import es.oposiciones.empresa.EstadisticasGrupoDtos.EstadisticasAlumno;
import es.oposiciones.empresa.EstadisticasGrupoDtos.EstadisticasGrupo;
import es.oposiciones.empresa.EstadisticasGrupoDtos.PuestoRanking;
import es.oposiciones.empresa.GrupoDtos.GrupoDto;
import es.oposiciones.empresa.GrupoDtos.InvitacionDto;
import es.oposiciones.empresa.GrupoDtos.MiGrupoDto;
import es.oposiciones.empresa.GrupoDtos.MiembroGrupoDto;
import es.oposiciones.empresa.GrupoDtos.PeticionGrupo;
import es.oposiciones.empresa.GrupoDtos.PeticionInvitacion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * API de grupos: la empresa los gestiona e invita; el opositor responde a las invitaciones y
 * ve en qué grupos está.
 */
public final class ControladoresGrupo {

	private ControladoresGrupo() {
	}

	/** Gestión de grupos por los miembros de una empresa verificada. */
	@RestController
	@RequestMapping("/api/v1")
	@Tag(name = "Grupos")
	public static class Gestion {

		private final ServicioGrupo servicio;
		private final ServicioEstadisticasGrupo estadisticas;

		/**
		 * @param servicio     servicio de grupos
		 * @param estadisticas panel de estadísticas
		 */
		public Gestion(ServicioGrupo servicio, ServicioEstadisticasGrupo estadisticas) {
			this.servicio = servicio;
			this.estadisticas = estadisticas;
		}

		/**
		 * @param id    grupo
		 * @param desde desde (opcional, ISO-8601)
		 * @param hasta hasta, excluido (opcional)
		 * @return panel del grupo: total, alumnos y categorías
		 */
		@GetMapping("/grupos/{id}/estadisticas")
		@Operation(operationId = "estadisticasGrupo",
				summary = "Resultados de los alumnos del grupo en preguntas de la empresa, desde que entraron")
		public EstadisticasGrupo estadisticas(@PathVariable long id, @RequestParam(required = false) Instant desde,
				@RequestParam(required = false) Instant hasta) {
			return estadisticas.deGrupo(id, desde, hasta);
		}

		/**
		 * @param id        grupo
		 * @param usuarioId alumno
		 * @param desde     desde (opcional)
		 * @param hasta     hasta, excluido (opcional)
		 * @return cifras del alumno por categoría
		 */
		@GetMapping("/grupos/{id}/miembros/{usuarioId}/estadisticas")
		@Operation(operationId = "estadisticasAlumnoGrupo", summary = "Resultados de un alumno del grupo, por categoría")
		public EstadisticasAlumno estadisticasAlumno(@PathVariable long id, @PathVariable long usuarioId,
				@RequestParam(required = false) Instant desde, @RequestParam(required = false) Instant hasta) {
			return estadisticas.deAlumno(id, usuarioId, desde, hasta);
		}

		/**
		 * @param empresaId empresa
		 * @return sus grupos
		 */
		@GetMapping("/empresas/{empresaId}/grupos")
		@Operation(operationId = "gruposEmpresa", summary = "Grupos de una empresa de la que soy miembro")
		public List<GrupoDto> listar(@PathVariable long empresaId) {
			return servicio.listar(empresaId);
		}

		/**
		 * @param empresaId empresa
		 * @param peticion  datos
		 * @return 201 con el grupo
		 */
		@PostMapping("/empresas/{empresaId}/grupos")
		@Operation(operationId = "crearGrupo", summary = "Crea un grupo en la empresa")
		public ResponseEntity<GrupoDto> crear(@PathVariable long empresaId, @Valid @RequestBody PeticionGrupo peticion) {
			GrupoDto g = servicio.crear(empresaId, peticion);
			return ResponseEntity.created(URI.create("/api/v1/grupos/" + g.id())).body(g);
		}

		/**
		 * @param id grupo
		 * @return grupo
		 */
		@GetMapping("/grupos/{id}")
		@Operation(operationId = "obtenerGrupo", summary = "Detalle de un grupo de mi empresa")
		public GrupoDto obtener(@PathVariable long id) {
			return servicio.obtener(id);
		}

		/**
		 * @param id       grupo
		 * @param peticion datos con la versión leída
		 * @return grupo modificado
		 */
		@PutMapping("/grupos/{id}")
		@Operation(operationId = "modificarGrupo", summary = "Modifica un grupo (requiere la versión leída)")
		public GrupoDto modificar(@PathVariable long id, @Valid @RequestBody PeticionGrupo peticion) {
			return servicio.modificar(id, peticion);
		}

		/**
		 * @param id      grupo
		 * @param version versión leída (opcional)
		 */
		@DeleteMapping("/grupos/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "eliminarGrupo", summary = "Borra un grupo: saca a sus alumnos y cancela las invitaciones")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}

		/**
		 * @param id       grupo
		 * @param peticion categorías favoritas
		 * @return grupo con sus favoritas
		 */
		@PutMapping("/grupos/{id}/favoritas")
		@Operation(operationId = "fijarFavoritasGrupo", summary = "Fija las categorías favoritas del grupo")
		public GrupoDto favoritas(@PathVariable long id, @Valid @RequestBody GrupoDtos.PeticionFavoritas peticion) {
			return servicio.fijarFavoritas(id, peticion.categoriaIds());
		}

		/**
		 * @param id grupo
		 * @return alumnos
		 */
		@GetMapping("/grupos/{id}/miembros")
		@Operation(operationId = "miembrosGrupo", summary = "Alumnos del grupo")
		public List<MiembroGrupoDto> miembros(@PathVariable long id) {
			return servicio.miembros(id);
		}

		/**
		 * @param id        grupo
		 * @param usuarioId alumno
		 */
		@DeleteMapping("/grupos/{id}/miembros/{usuarioId}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "expulsarDeGrupo", summary = "Saca a un alumno del grupo")
		public void expulsar(@PathVariable long id, @PathVariable long usuarioId) {
			servicio.expulsar(id, usuarioId);
		}

		/**
		 * @param id grupo
		 * @return invitaciones
		 */
		@GetMapping("/grupos/{id}/invitaciones")
		@Operation(operationId = "invitacionesGrupo", summary = "Invitaciones del grupo, de la más reciente a la más antigua")
		public List<InvitacionDto> invitaciones(@PathVariable long id) {
			return servicio.invitaciones(id);
		}

		/**
		 * @param id       grupo
		 * @param peticion nick del opositor
		 * @return 201 con la invitación
		 */
		@PostMapping("/grupos/{id}/invitaciones")
		@Operation(operationId = "invitarAGrupo", summary = "Invita a un opositor por su nick")
		public ResponseEntity<InvitacionDto> invitar(@PathVariable long id, @Valid @RequestBody PeticionInvitacion peticion) {
			return ResponseEntity.status(HttpStatus.CREATED).body(servicio.invitar(id, peticion.nick()));
		}

		/**
		 * @param id           grupo
		 * @param invitacionId invitación pendiente
		 */
		@DeleteMapping("/grupos/{id}/invitaciones/{invitacionId}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "cancelarInvitacionGrupo", summary = "Retira una invitación pendiente")
		public void cancelar(@PathVariable long id, @PathVariable long invitacionId) {
			servicio.cancelarInvitacion(id, invitacionId);
		}
	}

	/** Invitaciones y grupos del opositor. */
	@RestController
	@RequestMapping("/api/v1")
	@Tag(name = "Mis grupos")
	public static class Alumno {

		private final ServicioGrupo servicio;
		private final ServicioEstadisticasGrupo estadisticas;

		/**
		 * @param servicio     servicio de grupos
		 * @param estadisticas ranking
		 */
		public Alumno(ServicioGrupo servicio, ServicioEstadisticasGrupo estadisticas) {
			this.servicio = servicio;
			this.estadisticas = estadisticas;
		}

		/**
		 * @param grupoId grupo con el ranking activado
		 * @return clasificación del grupo
		 */
		@GetMapping("/mis-grupos/{grupoId}/ranking")
		@Operation(operationId = "rankingDeMiGrupo", summary = "Clasificación del grupo, si la empresa la ha activado")
		public List<PuestoRanking> ranking(@PathVariable long grupoId) {
			return estadisticas.ranking(grupoId);
		}

		/**
		 * @return invitaciones pendientes
		 */
		@GetMapping("/invitaciones")
		@Operation(operationId = "misInvitaciones", summary = "Invitaciones pendientes a grupos de empresas")
		public List<InvitacionDto> invitaciones() {
			return servicio.misInvitaciones();
		}

		/**
		 * @param id invitación
		 * @return grupo en el que entro
		 */
		@PostMapping("/invitaciones/{id}/aceptar")
		@Operation(operationId = "aceptarInvitacion", summary = "Acepta una invitación y entra en el grupo")
		public MiGrupoDto aceptar(@PathVariable long id) {
			return servicio.aceptar(id);
		}

		/**
		 * @param id invitación
		 */
		@PostMapping("/invitaciones/{id}/rechazar")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "rechazarInvitacion", summary = "Rechaza una invitación")
		public void rechazar(@PathVariable long id) {
			servicio.rechazar(id);
		}

		/**
		 * @return grupos en los que estoy y su empresa
		 */
		@GetMapping("/mis-grupos")
		@Operation(operationId = "misGrupos", summary = "Grupos en los que estoy: con qué empresas comparto resultados")
		public List<MiGrupoDto> misGrupos() {
			return servicio.misGrupos();
		}

		/**
		 * @param grupoId grupo
		 */
		@DeleteMapping("/mis-grupos/{grupoId}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "salirDeGrupo", summary = "Salgo de un grupo; la empresa deja de ver mis resultados")
		public void salir(@PathVariable long grupoId) {
			servicio.salir(grupoId);
		}
	}
}
