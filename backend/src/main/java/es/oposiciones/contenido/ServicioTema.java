package es.oposiciones.contenido;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.contenido.ContenidoDtos.TemaConvocatoriaDto;
import es.oposiciones.contenido.ContenidoDtos.TemaDto;
import es.oposiciones.contenido.ContenidoDtos.TemaNumerado;
import es.oposiciones.contenido.ContenidoDtos.TemaPeticion;
import es.oposiciones.oposicion.Convocatoria;
import es.oposiciones.oposicion.Oposicion;
import es.oposiciones.oposicion.OposicionAEliminar;
import es.oposiciones.oposicion.ServicioConvocatoria;
import es.oposiciones.oposicion.ServicioOposicion;
import jakarta.persistence.EntityManager;

/**
 * Temario base de cada oposición y temario numerado de cada convocatoria.
 */
@Service
public class ServicioTema {

	private final TemaRepositorio temas;
	private final ConvocatoriaTemaRepositorio temasConvocatoria;
	private final CategoriaRepositorio categorias;
	private final ServicioOposicion oposiciones;
	private final ServicioConvocatoria convocatorias;
	private final ContenidoMapper mapper;
	private final EntityManager em;
	private final ApplicationEventPublisher eventos;
	private final Clock reloj;

	/**
	 * @param temas             repositorio de temas
	 * @param temasConvocatoria repositorio del temario de convocatorias
	 * @param categorias        repositorio de categorías
	 * @param oposiciones       servicio de oposiciones
	 * @param convocatorias     servicio de convocatorias
	 * @param mapper            conversor a DTO
	 * @param em                gestor de entidades
	 * @param eventos           publicador de eventos (veto de borrado por otros módulos)
	 * @param reloj             reloj UTC
	 */
	public ServicioTema(TemaRepositorio temas, ConvocatoriaTemaRepositorio temasConvocatoria,
			CategoriaRepositorio categorias, ServicioOposicion oposiciones, ServicioConvocatoria convocatorias,
			ContenidoMapper mapper, EntityManager em, ApplicationEventPublisher eventos, Clock reloj) {
		this.temas = temas;
		this.temasConvocatoria = temasConvocatoria;
		this.categorias = categorias;
		this.oposiciones = oposiciones;
		this.convocatorias = convocatorias;
		this.mapper = mapper;
		this.em = em;
		this.eventos = eventos;
		this.reloj = reloj;
	}

	/**
	 * @param oposicionId oposición
	 * @param soloActiva  si la oposición debe estar activa (vista pública)
	 * @return temario base ordenado
	 */
	@Transactional(readOnly = true)
	public List<TemaDto> temario(long oposicionId, boolean soloActiva) {
		Oposicion o = oposiciones.buscar(oposicionId);
		if (soloActiva && !o.isActiva()) {
			throw ErrorNegocio.noEncontrado("oposición", oposicionId);
		}
		return temas.findByOposicionIdOrderByOrdenAscIdAsc(oposicionId).stream().map(mapper::aDto).toList();
	}

	/**
	 * @param peticion datos con {@code oposicionId}
	 * @return tema creado
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public TemaDto crear(TemaPeticion peticion) {
		if (peticion.oposicionId() == null) {
			throw ErrorNegocio.reglaIncumplida("oposicion-obligatoria", "Indica la oposición del tema.");
		}
		Tema t = new Tema(oposiciones.buscar(peticion.oposicionId()), peticion.titulo().strip());
		t.setDescripcion(Textos.limpiar(peticion.descripcion()));
		t.setOrden(peticion.orden() == null ? 0 : peticion.orden());
		return mapper.aDto(temas.saveAndFlush(t));
	}

	/**
	 * @param id       tema
	 * @param peticion datos con la versión leída
	 * @return tema modificado
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public TemaDto modificar(long id, TemaPeticion peticion) {
		Tema t = buscar(id);
		t.comprobarVersion(peticion.version());
		t.setTitulo(peticion.titulo().strip());
		t.setDescripcion(Textos.limpiar(peticion.descripcion()));
		t.setOrden(peticion.orden() == null ? 0 : peticion.orden());
		return mapper.aDto(temas.saveAndFlush(t));
	}

	/**
	 * Borrado lógico. No se permite si alguna convocatoria lo incluye; se quita de las
	 * categorías relacionadas.
	 *
	 * @param id      tema
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminar(long id, Long version) {
		Tema t = buscar(id);
		if (version != null) {
			t.comprobarVersion(version);
		}
		if (temasConvocatoria.existsByTemaId(id)) {
			throw ErrorNegocio.reglaIncumplida("tema-en-convocatoria",
					"El tema forma parte del temario de alguna convocatoria. Quítalo de ella antes de borrarlo.");
		}
		eventos.publishEvent(new EventosContenido.TemaAEliminar(id));
		categorias.deTema(id).forEach(c -> c.getTemas().remove(t));
		t.marcarEliminada(reloj.instant());
		temas.delete(t);
	}

	/**
	 * @param convocatoriaId convocatoria
	 * @param soloActiva     si la oposición debe estar activa (vista pública)
	 * @return temario numerado de la convocatoria
	 */
	@Transactional(readOnly = true)
	public List<TemaConvocatoriaDto> temarioConvocatoria(long convocatoriaId, boolean soloActiva) {
		Convocatoria c = convocatorias.buscar(convocatoriaId);
		if (soloActiva && !c.getOposicion().isActiva()) {
			throw ErrorNegocio.noEncontrado("convocatoria", convocatoriaId);
		}
		return temasConvocatoria.findByConvocatoriaIdOrderByNumeroOrdenAsc(convocatoriaId).stream()
				.map(mapper::aDto).toList();
	}

	/**
	 * Sustituye el temario de una convocatoria. Los temas deben ser del temario base de su
	 * oposición; números y temas no se pueden repetir.
	 *
	 * @param convocatoriaId convocatoria
	 * @param nuevos         temas con su número
	 * @return temario resultante
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public List<TemaConvocatoriaDto> fijarTemarioConvocatoria(long convocatoriaId, List<TemaNumerado> nuevos) {
		Convocatoria c = convocatorias.buscar(convocatoriaId);
		Set<Long> idsTema = new HashSet<>();
		Set<Integer> numeros = new HashSet<>();
		for (TemaNumerado n : nuevos) {
			if (!idsTema.add(n.temaId())) {
				throw ErrorNegocio.reglaIncumplida("tema-repetido", "El tema " + n.temaId() + " aparece dos veces.");
			}
			if (!numeros.add(n.numero())) {
				throw ErrorNegocio.reglaIncumplida("numero-repetido", "El número " + n.numero() + " aparece dos veces.");
			}
		}
		Map<Long, Tema> encontrados = temas.findByIdIn(idsTema).stream()
				.collect(Collectors.toMap(Tema::getId, Function.identity()));
		for (Long idTema : idsTema) {
			Tema t = encontrados.get(idTema);
			if (t == null || !t.getOposicion().getId().equals(c.getOposicion().getId())) {
				throw ErrorNegocio.reglaIncumplida("tema-de-otra-oposicion",
						"El tema " + idTema + " no pertenece al temario de la oposición de esta convocatoria.");
			}
		}
		// Borrar primero y vaciar a BD: Hibernate inserta antes de borrar y chocaría con los índices únicos.
		temasConvocatoria.deleteAll(temasConvocatoria.findByConvocatoriaIdOrderByNumeroOrdenAsc(convocatoriaId));
		em.flush();
		nuevos.forEach(n -> temasConvocatoria.save(new ConvocatoriaTema(c, encontrados.get(n.temaId()), n.numero())));
		em.flush();
		return temasConvocatoria.findByConvocatoriaIdOrderByNumeroOrdenAsc(convocatoriaId).stream()
				.map(mapper::aDto).toList();
	}

	/**
	 * Veta el borrado de una oposición que aún tiene temario.
	 *
	 * @param evento oposición que se va a borrar
	 */
	@EventListener
	public void alEliminarOposicion(OposicionAEliminar evento) {
		if (temas.existsByOposicionId(evento.oposicionId())) {
			throw ErrorNegocio.reglaIncumplida("oposicion-con-temario",
					"No se puede borrar una oposición con temas. Bórralos antes o desactívala.");
		}
	}

	/**
	 * Entidad para otros módulos (preguntas).
	 *
	 * @param id tema
	 * @return tema no eliminado
	 */
	@Transactional(readOnly = true)
	public Tema buscar(long id) {
		return temas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("tema", id));
	}
}
