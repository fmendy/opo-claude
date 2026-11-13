package es.oposiciones.contenido;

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
import es.oposiciones.contenido.ContenidoDtos.CategoriaDto;
import es.oposiciones.contenido.ContenidoDtos.CategoriaPeticion;
import es.oposiciones.contenido.ContenidoDtos.NormaDto;
import es.oposiciones.contenido.ContenidoDtos.NormaPeticion;
import es.oposiciones.contenido.ContenidoDtos.TemaConvocatoriaDto;
import es.oposiciones.contenido.ContenidoDtos.TemaDto;
import es.oposiciones.contenido.ContenidoDtos.TemaPeticion;
import es.oposiciones.contenido.ContenidoDtos.TemarioPeticion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Controladores REST del contenido oficial: temario, categorías y normas.
 */
public final class ControladoresContenido {

	private ControladoresContenido() {
	}

	/** Consulta pública (también anónimos). */
	@RestController
	@RequestMapping("/api/v1")
	@Tag(name = "Temario y categorías")
	public static class Publico {

		private final ServicioTema temas;
		private final ServicioCategoria categorias;
		private final ServicioNorma normas;

		/**
		 * @param temas      servicio de temas
		 * @param categorias servicio de categorías
		 * @param normas     servicio de normas
		 */
		public Publico(ServicioTema temas, ServicioCategoria categorias, ServicioNorma normas) {
			this.temas = temas;
			this.categorias = categorias;
			this.normas = normas;
		}

		/**
		 * @param texto    filtro por título o identificador del BOE
		 * @param pageable paginación
		 * @return normas, para citarlas como fundamento de una pregunta
		 */
		@GetMapping("/normas")
		@Operation(operationId = "listarNormas", summary = "Busca normas (público)")
		public Pagina<NormaDto> normas(@RequestParam(required = false) String texto,
				@ParameterObject @PageableDefault(size = 20, sort = "titulo", direction = Sort.Direction.ASC)
				Pageable pageable) {
			return normas.buscar(texto, pageable);
		}

		/**
		 * @param id oposición
		 * @return temario base
		 */
		@GetMapping("/oposiciones/{id}/temas")
		@Operation(operationId = "listarTemas", summary = "Temario base de una oposición")
		public List<TemaDto> temario(@PathVariable long id) {
			return temas.temario(id, true);
		}

		/**
		 * @param id convocatoria
		 * @return temas numerados de la convocatoria
		 */
		@GetMapping("/convocatorias/{id}/temas")
		@Operation(operationId = "listarTemasConvocatoria", summary = "Temario numerado de una convocatoria")
		public List<TemaConvocatoriaDto> temarioConvocatoria(@PathVariable long id) {
			return temas.temarioConvocatoria(id, true);
		}

		/**
		 * @param tema si se indica, solo las relacionadas con ese tema
		 * @return categorías globales
		 */
		@GetMapping("/categorias")
		@Operation(operationId = "listarCategorias", summary = "Categorías (opcionalmente las de un tema)")
		public List<CategoriaDto> categorias(@RequestParam(required = false) Long tema) {
			return categorias.listarVisibles(tema);
		}

		/**
		 * @param id categoría
		 * @return categoría
		 */
		@GetMapping("/categorias/{id}")
		@Operation(operationId = "obtenerCategoria", summary = "Detalle de una categoría")
		public CategoriaDto categoria(@PathVariable long id) {
			return categorias.obtener(id);
		}
	}

	/** Mantenimiento de temario: solo administradores. */
	@RestController
	@RequestMapping("/api/v1/admin")
	@Tag(name = "Administración: temario")
	public static class AdminTemas {

		private final ServicioTema servicio;

		/**
		 * @param servicio servicio de temas
		 */
		public AdminTemas(ServicioTema servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param id oposición
		 * @return temario aunque la oposición esté inactiva
		 */
		@GetMapping("/oposiciones/{id}/temas")
		@Operation(operationId = "adminListarTemas", summary = "Temario base de una oposición")
		public List<TemaDto> temario(@PathVariable long id) {
			return servicio.temario(id, false);
		}

		/**
		 * @param peticion datos con {@code oposicionId}
		 * @return 201 con el tema
		 */
		@PostMapping("/temas")
		@Operation(operationId = "adminCrearTema", summary = "Crea un tema del temario base")
		public ResponseEntity<TemaDto> crear(@Valid @RequestBody TemaPeticion peticion) {
			TemaDto t = servicio.crear(peticion);
			return ResponseEntity.created(URI.create("/api/v1/admin/temas/" + t.id())).body(t);
		}

		/**
		 * @param id       tema
		 * @param peticion datos con la versión leída
		 * @return tema modificado
		 */
		@PutMapping("/temas/{id}")
		@Operation(operationId = "adminModificarTema", summary = "Modifica un tema")
		public TemaDto modificar(@PathVariable long id, @Valid @RequestBody TemaPeticion peticion) {
			return servicio.modificar(id, peticion);
		}

		/**
		 * @param id      tema
		 * @param version versión leída (opcional)
		 */
		@DeleteMapping("/temas/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminEliminarTema", summary = "Borrado lógico de un tema")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}

		/**
		 * @param id convocatoria
		 * @return temario numerado
		 */
		@GetMapping("/convocatorias/{id}/temas")
		@Operation(operationId = "adminListarTemasConvocatoria", summary = "Temario numerado de una convocatoria")
		public List<TemaConvocatoriaDto> temarioConvocatoria(@PathVariable long id) {
			return servicio.temarioConvocatoria(id, false);
		}

		/**
		 * @param id       convocatoria
		 * @param peticion temario completo
		 * @return temario resultante
		 */
		@PutMapping("/convocatorias/{id}/temas")
		@Operation(operationId = "adminFijarTemasConvocatoria", summary = "Sustituye el temario numerado de una convocatoria")
		public List<TemaConvocatoriaDto> fijarTemario(@PathVariable long id,
				@Valid @RequestBody TemarioPeticion peticion) {
			return servicio.fijarTemarioConvocatoria(id, peticion.temas());
		}
	}

	/** Mantenimiento de categorías: solo administradores. */
	@RestController
	@RequestMapping("/api/v1/admin/categorias")
	@Tag(name = "Administración: categorías")
	public static class AdminCategorias {

		private final ServicioCategoria servicio;

		/**
		 * @param servicio servicio de categorías
		 */
		public AdminCategorias(ServicioCategoria servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param peticion datos
		 * @return 201 con la categoría
		 */
		@PostMapping
		@Operation(operationId = "adminCrearCategoria", summary = "Crea una categoría global")
		public ResponseEntity<CategoriaDto> crear(@Valid @RequestBody CategoriaPeticion peticion) {
			CategoriaDto c = servicio.crear(peticion);
			return ResponseEntity.created(URI.create("/api/v1/categorias/" + c.id())).body(c);
		}

		/**
		 * @param id       categoría
		 * @param peticion datos con la versión leída
		 * @return categoría modificada
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "adminModificarCategoria", summary = "Modifica una categoría")
		public CategoriaDto modificar(@PathVariable long id, @Valid @RequestBody CategoriaPeticion peticion) {
			return servicio.modificar(id, peticion);
		}

		/**
		 * @param id      categoría
		 * @param version versión leída (opcional)
		 */
		@DeleteMapping("/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminEliminarCategoria", summary = "Borrado lógico de una categoría")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}
	}

	/** Categorías privadas de una empresa: las mantiene su equipo. */
	@RestController
	@RequestMapping("/api/v1/empresas/{empresaId}/categorias")
	@Tag(name = "Empresas")
	public static class CategoriasEmpresa {

		private final ServicioCategoria servicio;

		/**
		 * @param servicio servicio de categorías
		 */
		public CategoriasEmpresa(ServicioCategoria servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param empresaId empresa
		 * @return sus categorías
		 */
		@GetMapping
		@Operation(operationId = "categoriasDeEmpresa", summary = "Categorías propias de una empresa de cuyo equipo formo parte")
		public List<CategoriaDto> listar(@PathVariable long empresaId) {
			return servicio.listarDeEmpresa(empresaId);
		}

		/**
		 * @param empresaId empresa
		 * @param peticion  datos
		 * @return 201 con la categoría
		 */
		@PostMapping
		@Operation(operationId = "crearCategoriaDeEmpresa", summary = "Crea una categoría solo visible para la empresa y sus alumnos")
		public ResponseEntity<CategoriaDto> crear(@PathVariable long empresaId, @Valid @RequestBody CategoriaPeticion peticion) {
			return ResponseEntity.status(HttpStatus.CREATED).body(servicio.crearDeEmpresa(empresaId, peticion));
		}

		/**
		 * @param empresaId empresa
		 * @param id        categoría
		 * @param peticion  datos con la versión leída
		 * @return categoría modificada
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "modificarCategoriaDeEmpresa", summary = "Modifica una categoría de la empresa")
		public CategoriaDto modificar(@PathVariable long empresaId, @PathVariable long id,
				@Valid @RequestBody CategoriaPeticion peticion) {
			return servicio.modificarDeEmpresa(empresaId, id, peticion);
		}

		/**
		 * @param empresaId empresa
		 * @param id        categoría
		 * @param version   versión leída (opcional)
		 */
		@DeleteMapping("/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "eliminarCategoriaDeEmpresa", summary = "Borra una categoría de la empresa (si ninguna pregunta la usa)")
		public void eliminar(@PathVariable long empresaId, @PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminarDeEmpresa(empresaId, id, version);
		}
	}

	/** Mantenimiento de normas: solo administradores. */
	@RestController
	@RequestMapping("/api/v1/admin/normas")
	@Tag(name = "Administración: normas")
	public static class AdminNormas {

		private final ServicioNorma servicio;

		/**
		 * @param servicio servicio de normas
		 */
		public AdminNormas(ServicioNorma servicio) {
			this.servicio = servicio;
		}

		/**
		 * @param texto    filtro por título o identificador BOE
		 * @param pageable paginación
		 * @return normas
		 */
		@GetMapping
		@Operation(operationId = "adminListarNormas", summary = "Busca normas")
		public Pagina<NormaDto> listar(@RequestParam(required = false) String texto,
				@ParameterObject @PageableDefault(size = 20, sort = "titulo", direction = Sort.Direction.ASC)
				Pageable pageable) {
			return servicio.buscar(texto, pageable);
		}

		/**
		 * @param id norma
		 * @return norma
		 */
		@GetMapping("/{id}")
		@Operation(operationId = "adminObtenerNorma", summary = "Detalle de una norma")
		public NormaDto obtener(@PathVariable long id) {
			return servicio.obtener(id);
		}

		/**
		 * @param peticion datos
		 * @return 201 con la norma
		 */
		@PostMapping
		@Operation(operationId = "adminCrearNorma", summary = "Crea una norma")
		public ResponseEntity<NormaDto> crear(@Valid @RequestBody NormaPeticion peticion) {
			NormaDto n = servicio.crear(peticion);
			return ResponseEntity.created(URI.create("/api/v1/admin/normas/" + n.id())).body(n);
		}

		/**
		 * @param id       norma
		 * @param peticion datos con la versión leída
		 * @return norma modificada
		 */
		@PutMapping("/{id}")
		@Operation(operationId = "adminModificarNorma", summary = "Modifica una norma")
		public NormaDto modificar(@PathVariable long id, @Valid @RequestBody NormaPeticion peticion) {
			return servicio.modificar(id, peticion);
		}

		/**
		 * @param id      norma
		 * @param version versión leída (opcional)
		 */
		@DeleteMapping("/{id}")
		@ResponseStatus(HttpStatus.NO_CONTENT)
		@Operation(operationId = "adminEliminarNorma", summary = "Borrado lógico de una norma")
		public void eliminar(@PathVariable long id, @RequestParam(required = false) Long version) {
			servicio.eliminar(id, version);
		}

		/**
		 * @param id    norma
		 * @param fecha fecha de la modificación (por defecto hoy)
		 * @return norma y preguntas que quedan pendientes de revisar su vigencia
		 */
		@PostMapping("/{id}/modificada")
		@Operation(operationId = "adminMarcarNormaModificada", summary = "Registra una modificación de la norma: sus preguntas pasan a revisión de vigencia")
		public ServicioNorma.NormaModificadaDto modificada(@PathVariable long id,
				@RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate fecha) {
			return servicio.marcarModificada(id, fecha);
		}
	}
}
