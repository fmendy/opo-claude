package es.oposiciones.moderacion;

import java.time.Clock;
import java.time.Instant;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.moderacion.CatalogosModeracion.EstadoSolicitud;
import es.oposiciones.moderacion.CatalogosModeracion.ResolucionReporte;
import es.oposiciones.moderacion.EventosModeracion.PreguntaModerada;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;
import es.oposiciones.pregunta.Pregunta;
import es.oposiciones.pregunta.PreguntaRepositorio;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Solicitudes de retirada por derechos de autor (plan §6): cualquiera, sin cuenta, puede pedir
 * que se retire una pregunta pública que reproduce una obra suya; un administrador la acepta
 * (la pregunta pasa a retirada, se conservan sus estadísticas y se avisa al autor) o la
 * rechaza con un motivo.
 */
@Service
public class ServicioSolicitudRetirada {

	/**
	 * @param preguntaId  pregunta que se pide retirar
	 * @param nombre      nombre de quien la pide
	 * @param email       email de contacto
	 * @param relacion    TITULAR o REPRESENTANTE
	 * @param obra        obra protegida que reproduce
	 * @param descripcion explicación de la infracción
	 * @param declaracion declara de buena fe que la información es exacta y que tiene derecho a pedirlo
	 */
	public record PeticionSolicitud(
			@NotNull Long preguntaId,
			@NotBlank @Size(max = 200) String nombre,
			@NotBlank @Email @Size(max = 254) String email,
			@NotNull SolicitudRetirada.Relacion relacion,
			@NotBlank @Size(max = 500) String obra,
			@NotBlank @Size(min = 20, max = 5000) String descripcion,
			@NotNull @AssertTrue Boolean declaracion) {
	}

	/**
	 * @param aceptar si se acepta (la pregunta se retira) o se rechaza
	 * @param nota    motivo de la decisión (obligatorio al rechazar)
	 */
	public record PeticionDecisionRetirada(@NotNull Boolean aceptar, @Size(max = 1000) String nota) {
	}

	/**
	 * Solicitud vista por la administración.
	 *
	 * @param id              id
	 * @param preguntaId      pregunta
	 * @param enunciado       enunciado actual de la pregunta
	 * @param estadoPregunta  estado actual de la pregunta
	 * @param nombre          quien la pide
	 * @param email           contacto
	 * @param relacion        TITULAR o REPRESENTANTE
	 * @param obra            obra protegida
	 * @param descripcion     explicación
	 * @param estado          PENDIENTE, ACEPTADA o RECHAZADA
	 * @param notaResolucion  motivo de la decisión
	 * @param fechaCreacion   fecha de la solicitud
	 * @param fechaResolucion fecha de la decisión
	 */
	public record SolicitudDto(long id, long preguntaId, String enunciado, String estadoPregunta, String nombre, String email,
			String relacion, String obra, String descripcion, String estado, String notaResolucion, Instant fechaCreacion,
			Instant fechaResolucion) {
	}

	/**
	 * @param id        pregunta
	 * @param enunciado enunciado actual (sin opciones ni respuesta)
	 */
	public record PreguntaReclamable(long id, String enunciado) {
	}

	private final SolicitudRetiradaRepositorio solicitudes;
	private final PreguntaRepositorio preguntas;
	private final ApplicationEventPublisher eventos;
	private final Clock reloj;

	/**
	 * @param solicitudes repositorio de solicitudes
	 * @param preguntas   repositorio de preguntas
	 * @param eventos     aviso al autor cuando se retira su pregunta
	 * @param reloj       reloj UTC
	 */
	public ServicioSolicitudRetirada(SolicitudRetiradaRepositorio solicitudes, PreguntaRepositorio preguntas,
			ApplicationEventPublisher eventos, Clock reloj) {
		this.solicitudes = solicitudes;
		this.preguntas = preguntas;
		this.eventos = eventos;
		this.reloj = reloj;
	}

	/**
	 * Para mostrar en el formulario la pregunta de la que se viene, sin opciones ni respuesta.
	 *
	 * @param id pregunta pública y activa (o en revisión)
	 * @return su enunciado
	 */
	@Transactional(readOnly = true)
	public PreguntaReclamable reclamable(long id) {
		Pregunta p = publica(id);
		return new PreguntaReclamable(p.getId(), p.getVersionActual().getEnunciado());
	}

	private Pregunta publica(long id) {
		return preguntas.findById(id)
				.filter(x -> x.getVisibilidad() == Visibilidad.PUBLICA && x.getVersionActual() != null)
				.filter(x -> x.getEstado() == EstadoPregunta.ACTIVA || x.getEstado() == EstadoPregunta.EN_REVISION)
				.orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", id));
	}

	/**
	 * Formulario público (también sin cuenta).
	 *
	 * @param p datos de la solicitud
	 * @return número de la solicitud
	 */
	@Transactional
	public long solicitar(PeticionSolicitud p) {
		Pregunta pregunta = publica(p.preguntaId());
		SolicitudRetirada s = new SolicitudRetirada(pregunta.getId(), TextoSeguro.exigir(p.nombre(), "nombre"),
				p.email().strip(), p.relacion(), TextoSeguro.exigir(p.obra(), "obra"),
				TextoSeguro.exigir(p.descripcion(), "descripcion"));
		return solicitudes.saveAndFlush(s).getId();
	}

	/**
	 * @param estado   estado (por defecto, pendientes)
	 * @param pageable paginación
	 * @return solicitudes
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Pagina<SolicitudDto> listar(EstadoSolicitud estado, Pageable pageable) {
		return Pagina.de(solicitudes.findByEstado(estado == null ? EstadoSolicitud.PENDIENTE : estado, pageable), this::aDto);
	}

	/**
	 * @param id       solicitud pendiente
	 * @param peticion aceptar o rechazar, con su motivo
	 * @return solicitud resuelta
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public SolicitudDto resolver(long id, PeticionDecisionRetirada peticion) {
		SolicitudRetirada s = solicitudes.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("solicitud", id));
		if (s.getEstado() != EstadoSolicitud.PENDIENTE) {
			throw ErrorNegocio.reglaIncumplida("solicitud-resuelta", "Esa solicitud ya está resuelta.");
		}
		String nota = peticion.nota() == null || peticion.nota().isBlank() ? null : TextoSeguro.exigir(peticion.nota(), "nota");
		boolean aceptar = Boolean.TRUE.equals(peticion.aceptar());
		if (!aceptar && nota == null) {
			throw ErrorNegocio.reglaIncumplida("motivo-obligatorio", "Indica el motivo del rechazo.");
		}
		if (aceptar) {
			Pregunta p = preguntas.bloquear(s.getPreguntaId()).orElseThrow(() -> ErrorNegocio.noEncontrado("pregunta", s.getPreguntaId()));
			if (p.getEstado() != EstadoPregunta.RETIRADA) {
				p.setEstado(EstadoPregunta.RETIRADA);
				preguntas.saveAndFlush(p);
				eventos.publishEvent(new PreguntaModerada(p.getId(), p.getAutorId(), ResolucionReporte.RETIRADA,
						"Retirada por una solicitud del titular de los derechos de autor." + (nota == null ? "" : " " + nota)));
			}
		}
		s.resolver(aceptar ? EstadoSolicitud.ACEPTADA : EstadoSolicitud.RECHAZADA, nota, UsuarioActual.id(), reloj.instant());
		return aDto(solicitudes.saveAndFlush(s));
	}

	private SolicitudDto aDto(SolicitudRetirada s) {
		Pregunta p = preguntas.findById(s.getPreguntaId()).orElse(null);
		return new SolicitudDto(s.getId(), s.getPreguntaId(),
				p == null || p.getVersionActual() == null ? null : p.getVersionActual().getEnunciado(),
				p == null ? null : p.getEstado().name(), s.getNombre(), s.getEmail(), s.getRelacion().name(), s.getObra(),
				s.getDescripcion(), s.getEstado().name(), s.getNotaResolucion(), s.getFechaCreacion(), s.getFechaResolucion());
	}
}
