package es.oposiciones.oposicion;

import java.time.Clock;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.TipoDatoConvocatoriaRepositorio;
import es.oposiciones.catalogo.TipoEnlaceRepositorio;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaDto;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaPeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.ConvocatoriaResumen;
import es.oposiciones.oposicion.ConvocatoriaDtos.DatoPeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.EnlacePeticion;
import es.oposiciones.oposicion.ConvocatoriaDtos.PuntoPrograma;

/**
 * Casos de uso de convocatorias. Lectura pública (solo de oposiciones activas) y
 * mantenimiento de administración.
 */
@Service
public class ServicioConvocatoria {

	private final ConvocatoriaRepositorio repositorio;
	private final ServicioOposicion oposiciones;
	private final TipoEnlaceRepositorio tiposEnlace;
	private final TipoDatoConvocatoriaRepositorio tiposDato;
	private final ConvocatoriaMapper mapper;
	private final Clock reloj;

	/**
	 * @param repositorio repositorio de convocatorias
	 * @param oposiciones servicio de oposiciones
	 * @param tiposEnlace catálogo de tipos de enlace
	 * @param tiposDato   catálogo de tipos de dato
	 * @param mapper      conversor a DTO
	 * @param reloj       reloj UTC
	 */
	public ServicioConvocatoria(ConvocatoriaRepositorio repositorio, ServicioOposicion oposiciones,
			TipoEnlaceRepositorio tiposEnlace, TipoDatoConvocatoriaRepositorio tiposDato, ConvocatoriaMapper mapper,
			Clock reloj) {
		this.repositorio = repositorio;
		this.oposiciones = oposiciones;
		this.tiposEnlace = tiposEnlace;
		this.tiposDato = tiposDato;
		this.mapper = mapper;
		this.reloj = reloj;
	}

	/**
	 * @param oposicionId oposición
	 * @param soloActiva  si la oposición debe estar activa (vista pública)
	 * @return convocatorias de la oposición
	 */
	@Transactional(readOnly = true)
	public List<ConvocatoriaResumen> listar(long oposicionId, boolean soloActiva) {
		Oposicion o = oposiciones.buscar(oposicionId);
		if (soloActiva && !o.isActiva()) {
			throw ErrorNegocio.noEncontrado("oposición", oposicionId);
		}
		return repositorio.findByOposicionIdOrderByFechaConvocatoriaDescIdDesc(oposicionId).stream()
				.map(mapper::aResumen).toList();
	}

	/**
	 * @param id         id
	 * @param soloActiva si la oposición debe estar activa (vista pública)
	 * @return convocatoria completa
	 */
	@Transactional(readOnly = true)
	public ConvocatoriaDto obtener(long id, boolean soloActiva) {
		Convocatoria c = buscar(id);
		if (soloActiva && !c.getOposicion().isActiva()) {
			throw ErrorNegocio.noEncontrado("convocatoria", id);
		}
		return mapper.aDto(c);
	}

	/**
	 * @param peticion datos (con {@code oposicionId})
	 * @return convocatoria creada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public ConvocatoriaDto crear(ConvocatoriaPeticion peticion) {
		if (peticion.oposicionId() == null) {
			throw ErrorNegocio.reglaIncumplida("oposicion-obligatoria", "Indica la oposición de la convocatoria.");
		}
		Convocatoria c = new Convocatoria(oposiciones.buscar(peticion.oposicionId()), peticion.titulo().strip());
		aplicar(c, peticion);
		return mapper.aDto(repositorio.saveAndFlush(c));
	}

	/**
	 * @param id       id
	 * @param peticion datos con la versión leída
	 * @return convocatoria modificada
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public ConvocatoriaDto modificar(long id, ConvocatoriaPeticion peticion) {
		Convocatoria c = buscar(id);
		c.comprobarVersion(peticion.version());
		c.setTitulo(peticion.titulo().strip());
		aplicar(c, peticion);
		return mapper.aDto(repositorio.saveAndFlush(c));
	}

	/**
	 * Borrado lógico.
	 *
	 * @param id      id
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminar(long id, Long version) {
		Convocatoria c = buscar(id);
		if (version != null) {
			c.comprobarVersion(version);
		}
		c.marcarEliminada(reloj.instant());
		repositorio.delete(c);
	}

	/**
	 * Entidad para otros módulos (temario de la convocatoria, exámenes oficiales).
	 *
	 * @param id id
	 * @return convocatoria no eliminada
	 */
	@Transactional(readOnly = true)
	public Convocatoria buscar(long id) {
		return repositorio.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("convocatoria", id));
	}

	private void aplicar(Convocatoria c, ConvocatoriaPeticion p) {
		if (p.plazasDiscapacidad() != null && p.plazasConvocadas() != null
				&& p.plazasDiscapacidad() > p.plazasConvocadas()) {
			throw ErrorNegocio.reglaIncumplida("plazas-incoherentes",
					"Las plazas para discapacidad no pueden superar las plazas convocadas.");
		}
		c.setFechaConvocatoria(p.fechaConvocatoria());
		c.setEnlaceBoe(Textos.limpiar(p.enlaceBoe()));
		c.setPlazasConvocadas(p.plazasConvocadas());
		c.setPlazasDiscapacidad(p.plazasDiscapacidad());
		c.setPromocionInterna(Boolean.TRUE.equals(p.promocionInterna()));

		c.getEnlaces().clear();
		List<EnlacePeticion> enlaces = p.enlaces() == null ? List.of() : p.enlaces();
		for (int i = 0; i < enlaces.size(); i++) {
			EnlacePeticion e = enlaces.get(i);
			c.getEnlaces().add(new ConvocatoriaEnlace(c, e.titulo().strip(), e.url().strip(),
					tiposEnlace.exigir(e.tipo(), "tipo de enlace"), i));
		}
		c.getDatos().clear();
		List<DatoPeticion> datos = p.datos() == null ? List.of() : p.datos();
		for (int i = 0; i < datos.size(); i++) {
			DatoPeticion d = datos.get(i);
			c.getDatos().add(new ConvocatoriaDato(c, tiposDato.exigir(d.tipo(), "tipo de dato de convocatoria"),
					d.valor().strip(), i));
		}
		if (p.programa() != null) {
			c.getPrograma().clear();
			for (int i = 0; i < p.programa().size(); i++) {
				PuntoPrograma t = p.programa().get(i);
				c.getPrograma().add(new ConvocatoriaPrograma(c, Textos.limpiar(t.bloque()), t.numero().strip(),
						t.titulo().strip(), i));
			}
		}
	}
}
