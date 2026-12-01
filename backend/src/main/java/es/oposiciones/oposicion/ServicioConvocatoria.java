package es.oposiciones.oposicion;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.catalogo.TipoDatoConvocatoriaRepositorio;
import es.oposiciones.catalogo.TipoEnlaceRepositorio;
import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.Calendario;
import es.oposiciones.comun.web.Calendario.Evento;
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
	private final JdbcClient jdbc;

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
			Clock reloj, JdbcClient jdbc) {
		this.repositorio = repositorio;
		this.oposiciones = oposiciones;
		this.tiposEnlace = tiposEnlace;
		this.tiposDato = tiposDato;
		this.mapper = mapper;
		this.reloj = reloj;
		this.jdbc = jdbc;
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
	 * Calendario con el plazo de solicitud de una convocatoria pública.
	 *
	 * @param id          convocatoria de una oposición activa
	 * @param urlFrontend dirección de la web, para enlazar la ficha
	 * @return calendario con el plazo
	 */
	@Transactional(readOnly = true)
	public Calendario calendario(long id, String urlFrontend) {
		ConvocatoriaDto c = obtener(id, true);
		List<Evento> eventos = eventosPlazo(c.id(), c.oposicionTitulo(), c.titulo(), c.inicioSolicitud(),
				c.finSolicitud(), c.enlaceBoe(), urlFrontend + "/oposiciones/" + c.oposicionId());
		if (eventos.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("plazo-sin-fechas",
					"Aún no se conocen las fechas del plazo de solicitud de esta convocatoria.");
		}
		Calendario calendario = new Calendario(c.oposicionTitulo(), reloj.instant());
		eventos.forEach(calendario::con);
		return calendario;
	}

	/**
	 * Eventos del plazo de solicitud: el plazo completo (con aviso el día que se abre) y su último día
	 * (con aviso tres días antes y ese mismo día); si solo se conoce una fecha, solo esa.
	 *
	 * @param id               convocatoria (para los UID)
	 * @param oposicion        título de la oposición
	 * @param convocatoria     título de la convocatoria
	 * @param inicio           primer día del plazo (o {@code null})
	 * @param fin              último día del plazo (o {@code null})
	 * @param enlaceBoe        enlace a la convocatoria en el BOE (o {@code null})
	 * @param url              enlace a la ficha en la web
	 * @return eventos (vacío si no se conoce ninguna fecha)
	 */
	public static List<Evento> eventosPlazo(long id, String oposicion, String convocatoria, LocalDate inicio,
			LocalDate fin, String enlaceBoe, String url) {
		String descripcion = convocatoria + (enlaceBoe == null || enlaceBoe.isBlank() ? "" : "\nBOE: " + enlaceBoe);
		List<Evento> eventos = new ArrayList<>();
		if (inicio != null && fin != null && !fin.isBefore(inicio)) {
			eventos.add(new Evento("convocatoria-" + id + "-plazo", inicio, fin, "Plazo de solicitud: " + oposicion,
					descripcion, url, List.of(0)));
		} else if (inicio != null) {
			eventos.add(new Evento("convocatoria-" + id + "-plazo", inicio, inicio,
					"Se abre el plazo de solicitud: " + oposicion, descripcion, url, List.of(0)));
		}
		if (fin != null) {
			eventos.add(new Evento("convocatoria-" + id + "-fin", fin, fin, "Último día de solicitud: " + oposicion,
					descripcion, url, List.of(3, 0)));
		}
		return eventos;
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
		if (p.inicioSolicitud() != null && p.finSolicitud() != null && p.finSolicitud().isBefore(p.inicioSolicitud())) {
			throw ErrorNegocio.reglaIncumplida("plazo-incoherente", "El plazo de solicitud no puede acabar antes de empezar.");
		}
		c.setInicioSolicitud(p.inicioSolicitud());
		c.setFinSolicitud(p.finSolicitud());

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
			Set<Long> temasOposicion = new HashSet<>(jdbc.sql("SELECT id FROM tema WHERE oposicion_id = ? AND eliminado = 0")
					.param(c.getOposicion().getId()).query(Long.class).list());
			for (PuntoPrograma t : p.programa()) {
				if (t.temaIds() != null && !temasOposicion.containsAll(t.temaIds())) {
					throw ErrorNegocio.reglaIncumplida("tema-de-otra-oposicion",
							"El tema " + t.numero() + " del programa enlaza con temas que no son del temario de esta oposición.");
				}
			}
			c.getPrograma().clear();
			for (int i = 0; i < p.programa().size(); i++) {
				PuntoPrograma t = p.programa().get(i);
				ConvocatoriaPrograma nuevo = new ConvocatoriaPrograma(c, Textos.limpiar(t.bloque()), t.numero().strip(),
						t.titulo().strip(), i);
				nuevo.setTemaIds(t.temaIds() == null ? Set.of() : new HashSet<>(t.temaIds()));
				c.getPrograma().add(nuevo);
			}
		}
	}
}
