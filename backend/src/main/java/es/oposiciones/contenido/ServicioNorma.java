package es.oposiciones.contenido;

import java.time.Clock;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.contenido.ContenidoDtos.NormaDto;
import es.oposiciones.contenido.ContenidoDtos.NormaPeticion;

/**
 * Normas citadas como fundamento legal. Mantenimiento de administración; los usuarios ven
 * el fundamento junto a la pregunta al corregir.
 */
@Service
public class ServicioNorma {

	private final NormaRepositorio repositorio;
	private final ContenidoMapper mapper;
	private final org.springframework.context.ApplicationEventPublisher eventos;
	private final Clock reloj;

	/**
	 * @param repositorio repositorio de normas
	 * @param mapper      conversor a DTO
	 * @param eventos     aviso a las preguntas que la citan
	 * @param reloj       reloj UTC
	 */
	public ServicioNorma(NormaRepositorio repositorio, ContenidoMapper mapper,
			org.springframework.context.ApplicationEventPublisher eventos, Clock reloj) {
		this.repositorio = repositorio;
		this.mapper = mapper;
		this.eventos = eventos;
		this.reloj = reloj;
	}

	/**
	 * @param texto    filtro por título o identificador
	 * @param pageable paginación
	 * @return normas
	 */
	@Transactional(readOnly = true)
	// Lectura pública: las normas son textos oficiales y los autores las citan como fundamento
	public Pagina<NormaDto> buscar(String texto, Pageable pageable) {
		return Pagina.de(repositorio.buscar(Textos.limpiar(texto), pageable), mapper::aDto);
	}

	/**
	 * @param id norma
	 * @return norma
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public NormaDto obtener(long id) {
		return mapper.aDto(buscarEntidad(id));
	}

	/**
	 * @param peticion datos
	 * @return norma creada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public NormaDto crear(NormaPeticion peticion) {
		Norma n = new Norma(peticion.titulo().strip());
		aplicar(n, peticion);
		return mapper.aDto(repositorio.saveAndFlush(n));
	}

	/**
	 * @param id       norma
	 * @param peticion datos con la versión leída
	 * @return norma modificada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public NormaDto modificar(long id, NormaPeticion peticion) {
		Norma n = buscarEntidad(id);
		n.comprobarVersion(peticion.version());
		boolean eraVigente = n.isVigente();
		n.setTitulo(peticion.titulo().strip());
		aplicar(n, peticion);
		NormaDto dto = mapper.aDto(repositorio.saveAndFlush(n));
		if (eraVigente && !n.isVigente()) {
			// Derogada: sus preguntas quedan pendientes de revisar
			eventos.publishEvent(new EventosContenido.NormaModificada(id, new java.util.concurrent.atomic.AtomicInteger()));
		}
		return dto;
	}

	/**
	 * @param norma     norma
	 * @param afectadas preguntas que han quedado pendientes de revisar su vigencia
	 */
	public record NormaModificadaDto(NormaDto norma, int afectadas) {
	}

	/**
	 * Registra que la norma ha cambiado: las preguntas cuya versión actual la citan quedan
	 * pendientes de revisar su vigencia (plan §7.5).
	 *
	 * @param id    norma
	 * @param fecha fecha de la modificación (por defecto hoy)
	 * @return norma y número de preguntas afectadas
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public NormaModificadaDto marcarModificada(long id, java.time.LocalDate fecha) {
		Norma n = buscarEntidad(id);
		n.setFechaUltimaModificacion(fecha != null ? fecha : java.time.LocalDate.ofInstant(reloj.instant(), java.time.ZoneOffset.UTC));
		repositorio.saveAndFlush(n);
		var afectadas = new java.util.concurrent.atomic.AtomicInteger();
		eventos.publishEvent(new EventosContenido.NormaModificada(id, afectadas));
		return new NormaModificadaDto(mapper.aDto(n), afectadas.get());
	}

	/**
	 * @param id      norma
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminar(long id, Long version) {
		Norma n = buscarEntidad(id);
		if (version != null) {
			n.comprobarVersion(version);
		}
		n.marcarEliminada(reloj.instant());
		repositorio.delete(n);
	}

	/**
	 * Entidad para otros módulos (fundamento legal de preguntas).
	 *
	 * @param id norma
	 * @return norma no eliminada
	 */
	@Transactional(readOnly = true)
	public Norma buscarEntidad(long id) {
		return repositorio.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("norma", id));
	}

	private void aplicar(Norma n, NormaPeticion p) {
		String identificador = Textos.limpiar(p.identificadorBoe());
		if (identificador != null && !identificador.equals(n.getIdentificadorBoe())
				&& repositorio.existsByIdentificadorBoe(identificador)) {
			throw new ErrorNegocio(HttpStatus.CONFLICT, "norma-repetida",
					"Ya existe una norma con el identificador " + identificador + ".");
		}
		n.setIdentificadorBoe(identificador);
		n.setUrl(Textos.limpiar(p.url()));
		if (p.vigente() != null) {
			n.setVigente(p.vigente());
		}
		n.setFechaUltimaRevision(p.fechaUltimaRevision());
	}
}
