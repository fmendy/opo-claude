package es.oposiciones.oposicion;

import java.time.Clock;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.NivelOposicion;
import es.oposiciones.catalogo.NivelOposicionRepositorio;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.comun.web.Pagina;

/**
 * Casos de uso de oposiciones. La lectura es pública; el mantenimiento es de administración.
 */
@Service
public class ServicioOposicion {

	private final OposicionRepositorio repositorio;
	private final NivelOposicionRepositorio niveles;
	private final ConvocatoriaRepositorio convocatorias;
	private final OposicionMapper mapper;
	private final ApplicationEventPublisher eventos;
	private final Clock reloj;

	/**
	 * @param repositorio   repositorio de oposiciones
	 * @param niveles       repositorio de niveles
	 * @param convocatorias repositorio de convocatorias
	 * @param mapper        conversor a DTO
	 * @param eventos       publicador de eventos (veto de borrado por otros módulos)
	 * @param reloj         reloj UTC
	 */
	public ServicioOposicion(OposicionRepositorio repositorio, NivelOposicionRepositorio niveles,
			ConvocatoriaRepositorio convocatorias, OposicionMapper mapper, ApplicationEventPublisher eventos,
			Clock reloj) {
		this.repositorio = repositorio;
		this.niveles = niveles;
		this.convocatorias = convocatorias;
		this.mapper = mapper;
		this.eventos = eventos;
		this.reloj = reloj;
	}

	/**
	 * @param pageable paginación
	 * @return oposiciones activas
	 */
	@Transactional(readOnly = true)
	public Pagina<OposicionDto> listarActivas(Pageable pageable) {
		return Pagina.de(repositorio.findByActivaTrue(pageable), mapper::aDto);
	}

	/**
	 * @param pageable paginación
	 * @return todas las oposiciones no eliminadas
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public Pagina<OposicionDto> listarTodas(Pageable pageable) {
		return Pagina.de(repositorio.findAllBy(pageable), mapper::aDto);
	}

	/**
	 * @param id         id
	 * @param soloActiva si se debe ocultar cuando está inactiva (vista pública)
	 * @return oposición
	 */
	@Transactional(readOnly = true)
	public OposicionDto obtener(long id, boolean soloActiva) {
		Oposicion o = buscar(id);
		if (soloActiva && !o.isActiva()) {
			throw ErrorNegocio.noEncontrado("oposición", id);
		}
		return mapper.aDto(o);
	}

	/**
	 * @param peticion datos
	 * @return oposición creada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public OposicionDto crear(OposicionPeticion peticion) {
		Oposicion o = new Oposicion(peticion.titulo().strip(), Textos.limpiar(peticion.descripcion()),
				nivel(peticion.nivel()));
		if (peticion.activa() != null) {
			o.setActiva(peticion.activa());
		}
		return mapper.aDto(repositorio.saveAndFlush(o));
	}

	/**
	 * @param id       id
	 * @param peticion datos con la versión leída
	 * @return oposición modificada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public OposicionDto modificar(long id, OposicionPeticion peticion) {
		Oposicion o = buscar(id);
		o.comprobarVersion(peticion.version());
		o.setTitulo(peticion.titulo().strip());
		o.setDescripcion(Textos.limpiar(peticion.descripcion()));
		o.setNivel(nivel(peticion.nivel()));
		if (peticion.activa() != null) {
			o.setActiva(peticion.activa());
		}
		return mapper.aDto(repositorio.saveAndFlush(o));
	}

	/**
	 * Borrado lógico.
	 *
	 * @param id      id
	 * @param version versión leída (opcional; si se envía debe coincidir)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminar(long id, Long version) {
		Oposicion o = buscar(id);
		if (version != null) {
			o.comprobarVersion(version);
		}
		if (convocatorias.existsByOposicionId(id)) {
			throw ErrorNegocio.reglaIncumplida("oposicion-con-convocatorias",
					"No se puede borrar una oposición con convocatorias. Bórralas antes o desactívala.");
		}
		eventos.publishEvent(new OposicionAEliminar(id));
		o.marcarEliminada(reloj.instant());
		repositorio.delete(o);
	}

	/**
	 * Entidad para que otros módulos (temario, convocatorias) se relacionen con ella.
	 *
	 * @param id id de la oposición
	 * @return oposición no eliminada
	 */
	@Transactional(readOnly = true)
	public Oposicion buscar(long id) {
		return repositorio.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("oposición", id));
	}

	private NivelOposicion nivel(String codigo) {
		return niveles.exigir(codigo, "nivel de oposición");
	}


}
