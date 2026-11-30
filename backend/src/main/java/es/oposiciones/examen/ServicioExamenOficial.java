package es.oposiciones.examen;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Map;

import org.springframework.context.event.EventListener;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.examen.CatalogosExamen.TipoExamen;
import es.oposiciones.examen.ExamenDtos.AsignacionPreguntas;
import es.oposiciones.examen.ExamenDtos.ExamenOficialDto;
import es.oposiciones.examen.ExamenDtos.ExamenOficialPeticion;
import es.oposiciones.examen.ExamenDtos.ExamenOficialResumen;
import es.oposiciones.examen.ExamenDtos.PreguntaAsignada;
import es.oposiciones.examen.ExamenDtos.PreguntaDeExamen;
import es.oposiciones.examen.ExamenDtos.SeccionDto;
import es.oposiciones.examen.ExamenDtos.SeccionPeticion;
import es.oposiciones.oposicion.ServicioConvocatoria;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
import es.oposiciones.pregunta.EventosPregunta.PreguntaAEliminar;
import es.oposiciones.pregunta.Pregunta;
import es.oposiciones.pregunta.PreguntaRepositorio;

/**
 * Exámenes oficiales: gestión (administración) y catálogo público de los publicados.
 */
@Service
public class ServicioExamenOficial {

	private final ExamenOficialRepositorio examenes;
	private final ServicioConvocatoria convocatorias;
	private final PreguntaRepositorio preguntas;
	private final Clock reloj;

	/**
	 * @param examenes      repositorio de exámenes
	 * @param convocatorias convocatorias
	 * @param preguntas     repositorio de preguntas
	 * @param reloj         reloj UTC
	 */
	public ServicioExamenOficial(ExamenOficialRepositorio examenes, ServicioConvocatoria convocatorias,
			PreguntaRepositorio preguntas, Clock reloj) {
		this.examenes = examenes;
		this.convocatorias = convocatorias;
		this.preguntas = preguntas;
		this.reloj = reloj;
	}

	/**
	 * @param oposicionId oposición ({@code null} = todas)
	 * @return exámenes publicados
	 */
	@Transactional(readOnly = true)
	public List<ExamenOficialResumen> publicados(Long oposicionId) {
		return examenes.publicados(oposicionId).stream().map(ServicioExamenOficial::resumen).toList();
	}

	/**
	 * @param id examen publicado
	 * @return configuración y secciones (sin preguntas: se sirven al empezar un intento)
	 */
	@Transactional(readOnly = true)
	public ExamenOficialDto obtenerPublicado(long id) {
		return aDto(publicado(id));
	}

	/**
	 * @param id examen
	 * @return examen publicado de una oposición activa
	 * @throws ErrorNegocio 404 si no existe o no está publicado
	 */
	@Transactional(readOnly = true)
	public ExamenOficial publicado(long id) {
		ExamenOficial e = examenes.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("examen", id));
		if (!e.isPublicado() || !e.getConvocatoria().getOposicion().isActiva()) {
			throw ErrorNegocio.noEncontrado("examen", id);
		}
		return e;
	}

	/**
	 * @param convocatoriaId convocatoria ({@code null} = todas)
	 * @return todos los exámenes
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public List<ExamenOficialResumen> listar(Long convocatoriaId) {
		return examenes.todos(convocatoriaId).stream().map(ServicioExamenOficial::resumen).toList();
	}

	/**
	 * @param id examen
	 * @return detalle
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public ExamenOficialDto obtener(long id) {
		return aDto(buscar(id));
	}

	/**
	 * @param peticion datos y secciones
	 * @return examen creado
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public ExamenOficialDto crear(ExamenOficialPeticion peticion) {
		if (peticion.convocatoriaId() == null) {
			throw ErrorNegocio.reglaIncumplida("convocatoria-obligatoria", "Indica la convocatoria del examen.");
		}
		ExamenOficial e = new ExamenOficial(convocatorias.buscar(peticion.convocatoriaId()), peticion.titulo());
		aplicar(e, peticion);
		return aDto(examenes.saveAndFlush(e));
	}

	/**
	 * @param id       examen
	 * @param peticion datos y secciones (las secciones sin preguntas pueden desaparecer)
	 * @return examen modificado
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public ExamenOficialDto modificar(long id, ExamenOficialPeticion peticion) {
		ExamenOficial e = buscar(id);
		e.comprobarVersion(peticion.version());
		aplicar(e, peticion);
		return aDto(examenes.saveAndFlush(e));
	}

	/**
	 * Cambia solo la nota mínima del examen y el enunciado, la puntuación propia y la nota mínima de
	 * las secciones indicadas (los paquetes de contenido los ponen al día en exámenes ya creados). Lo
	 * que no cambia no se toca.
	 *
	 * @param id         examen
	 * @param notaMinima nota mínima del ejercicio completo
	 * @param puntuacion por sección
	 * @return si cambió algo
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public boolean fijarPuntuacionSecciones(long id, BigDecimal notaMinima, List<ExamenDtos.PuntuacionSeccion> puntuacion) {
		ExamenOficial e = buscar(id);
		boolean cambia = false;
		if (!igual(e.getNotaMinima(), notaMinima)) {
			e.setNotaMinima(notaMinima);
			cambia = true;
		}
		for (ExamenDtos.PuntuacionSeccion p : puntuacion) {
			SeccionExamen s = e.getSecciones().stream().filter(x -> x.getNumero() == p.numero()).findFirst()
					.orElseThrow(() -> ErrorNegocio.reglaIncumplida("seccion-inexistente",
							"El examen no tiene la sección " + p.numero() + "."));
			if (p.puntosAcierto() != null && p.puntosAcierto().compareTo(BigDecimal.ZERO) <= 0) {
				throw ErrorNegocio.reglaIncumplida("puntos-acierto", "Los puntos por acierto deben ser mayores que cero.");
			}
			String enunciado = TextoSeguro.exigir(Textos.limpiar(p.enunciado()), "enunciado");
			if (!Objects.equals(s.getEnunciado(), enunciado)) {
				s.setEnunciado(enunciado);
				cambia = true;
			}
			if (!igual(s.getPuntosAcierto(), p.puntosAcierto()) || !igual(s.getPuntosFallo(), p.puntosFallo())
					|| !igual(s.getPuntosBlanco(), p.puntosBlanco())) {
				s.setPuntosAcierto(p.puntosAcierto());
				s.setPuntosFallo(p.puntosFallo());
				s.setPuntosBlanco(p.puntosBlanco());
				cambia = true;
			}
			if (!igual(s.getNotaMinima(), p.notaMinima())) {
				s.setNotaMinima(p.notaMinima());
				cambia = true;
			}
		}
		if (cambia) {
			examenes.saveAndFlush(e);
		}
		return cambia;
	}

	/** Igualdad de importes sin tener en cuenta la escala (3 y 3.0000). */
	static boolean igual(BigDecimal a, BigDecimal b) {
		return a == null ? b == null : b != null && a.compareTo(b) == 0;
	}

	/**
	 * @param id      examen
	 * @param version versión leída (opcional)
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public void eliminar(long id, Long version) {
		ExamenOficial e = buscar(id);
		if (version != null) {
			e.comprobarVersion(version);
		}
		e.marcarEliminada(reloj.instant());
		examenes.delete(e);
	}

	/**
	 * @param id examen
	 * @return preguntas asignadas, en orden
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public List<PreguntaDeExamen> preguntas(long id) {
		return buscar(id).getPreguntas().stream().map(p -> new PreguntaDeExamen(p.getNumeroOrden(), p.getNumeroOriginal(),
				p.getSeccion() == null ? null : p.getSeccion().getNumero(), p.getPregunta().getId(),
				p.getPregunta().getVersionActual().getEnunciado(), p.getPregunta().getEstado().name())).toList();
	}

	/**
	 * Sustituye las preguntas del examen, en el orden indicado.
	 *
	 * @param id       examen
	 * @param peticion preguntas y versión leída
	 * @return preguntas asignadas
	 */
	@Transactional
	@PreAuthorize("hasRole('ADMINISTRADOR')")
	public List<PreguntaDeExamen> asignarPreguntas(long id, AsignacionPreguntas peticion) {
		ExamenOficial e = buscar(id);
		if (peticion.version() != null) {
			e.comprobarVersion(peticion.version());
		}
		Map<Integer, SeccionExamen> secciones = new HashMap<>();
		e.getSecciones().forEach(s -> secciones.put(s.getNumero(), s));
		e.getPreguntas().clear();
		// Sin esto, la clave única (examen, orden) choca con las filas aún no borradas
		examenes.saveAndFlush(e);
		int orden = 1;
		for (PreguntaAsignada a : peticion.preguntas()) {
			Pregunta p = preguntas.findById(a.preguntaId())
					.orElseThrow(() -> ErrorNegocio.reglaIncumplida("pregunta-inexistente",
							"La pregunta " + a.preguntaId() + " no existe."));
			SeccionExamen s = null;
			if (a.seccion() != null) {
				s = secciones.get(a.seccion());
				if (s == null) {
					throw ErrorNegocio.reglaIncumplida("seccion-inexistente", "El examen no tiene la sección " + a.seccion() + ".");
				}
			}
			e.getPreguntas().add(new PreguntaExamenOficial(e, p, s, orden++, Textos.limpiar(a.numeroOriginal())));
		}
		examenes.saveAndFlush(e);
		return preguntas(id);
	}

	/**
	 * No se puede borrar una pregunta que forma parte de un examen oficial: el examen dejaría
	 * de reproducir el original.
	 *
	 * @param evento pregunta que se va a borrar
	 */
	@EventListener
	public void alEliminarPregunta(PreguntaAEliminar evento) {
		if (examenes.usaPregunta(evento.preguntaId())) {
			throw ErrorNegocio.reglaIncumplida("pregunta-en-examen-oficial",
					"La pregunta forma parte de un examen oficial: quítala del examen antes de borrarla.");
		}
	}

	private void aplicar(ExamenOficial e, ExamenOficialPeticion p) {
		e.setTitulo(TextoSeguro.exigir(p.titulo().strip(), "titulo"));
		e.setDescripcion(TextoSeguro.exigir(Textos.limpiar(p.descripcion()), "descripcion"));
		e.setTipo(enumerado(TipoExamen.class, p.tipo(), TipoExamen.TEST, "tipo de examen"));
		e.setFecha(p.fecha());
		e.setDuracionMinutos(p.duracionMinutos());
		e.setPuntosAcierto(p.puntosAcierto());
		e.setPuntosFallo(p.puntosFallo());
		e.setPuntosBlanco(p.puntosBlanco());
		e.setNotaMinima(p.notaMinima());
		if (p.puntosAcierto().compareTo(BigDecimal.ZERO) <= 0) {
			throw ErrorNegocio.reglaIncumplida("puntos-acierto", "Los puntos por acierto deben ser mayores que cero.");
		}
		e.setBarajarOpciones(Boolean.TRUE.equals(p.barajarOpciones()));
		e.setEnlaceCuestionario(Textos.limpiar(p.enlaceCuestionario()));
		e.setEnlacePlantilla(Textos.limpiar(p.enlacePlantilla()));
		e.setPublicado(Boolean.TRUE.equals(p.publicado()));

		List<SeccionPeticion> nuevas = p.secciones() == null ? List.of() : p.secciones();
		long optativas = nuevas.stream().filter(s -> Boolean.FALSE.equals(s.obligatorio())).count();
		if (p.supuestosAResolver() != null && p.supuestosAResolver() > optativas) {
			throw ErrorNegocio.reglaIncumplida("supuestos-a-resolver",
					"Hay que resolver más supuestos optativos (" + p.supuestosAResolver() + ") de los que tiene el examen ("
							+ optativas + ").");
		}
		e.setSupuestosAResolver(optativas == 0 ? null : (p.supuestosAResolver() == null ? 1 : p.supuestosAResolver()));
		// Se actualizan por número para no perder las preguntas asignadas a cada sección
		Map<Integer, SeccionExamen> actuales = new HashMap<>();
		e.getSecciones().forEach(s -> actuales.put(s.getNumero(), s));
		List<SeccionExamen> resultado = new ArrayList<>();
		for (int i = 0; i < nuevas.size(); i++) {
			SeccionPeticion n = nuevas.get(i);
			TipoPregunta tipo = enumerado(TipoPregunta.class, n.tipo(), TipoPregunta.TEST, "tipo de sección");
			String enunciado = TextoSeguro.exigir(Textos.limpiar(n.enunciado()), "enunciado");
			boolean obligatorio = !Boolean.FALSE.equals(n.obligatorio());
			SeccionExamen s = actuales.remove(i + 1);
			if (s == null) {
				s = new SeccionExamen(e, i + 1, n.titulo().strip(), enunciado, tipo, obligatorio);
			} else {
				s.setTitulo(n.titulo().strip());
				s.setEnunciado(enunciado);
				s.setTipo(tipo);
				s.setObligatorio(obligatorio);
			}
			if (n.puntosAcierto() != null && n.puntosAcierto().compareTo(BigDecimal.ZERO) <= 0) {
				throw ErrorNegocio.reglaIncumplida("puntos-acierto",
						"Los puntos por acierto de la sección «" + n.titulo().strip() + "» deben ser mayores que cero.");
			}
			s.setPuntosAcierto(n.puntosAcierto());
			s.setPuntosFallo(n.puntosFallo());
			s.setPuntosBlanco(n.puntosBlanco());
			s.setNotaMinima(n.notaMinima());
			resultado.add(s);
		}
		for (SeccionExamen sobrante : actuales.values()) {
			if (e.getPreguntas().stream().anyMatch(x -> x.getSeccion() == sobrante)) {
				throw ErrorNegocio.reglaIncumplida("seccion-con-preguntas",
						"La sección «" + sobrante.getTitulo() + "» tiene preguntas: quítalas antes de borrarla.");
			}
		}
		e.getSecciones().clear();
		e.getSecciones().addAll(resultado);
	}

	private ExamenOficial buscar(long id) {
		return examenes.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("examen", id));
	}

	private static ExamenOficialResumen resumen(ExamenOficial e) {
		var c = e.getConvocatoria();
		return new ExamenOficialResumen(e.getId(), e.getTitulo(), c.getId(), c.getTitulo(), c.getOposicion().getId(),
				c.getOposicion().getTitulo(), e.getFecha(), e.getDuracionMinutos(), e.getPreguntas().size(),
				e.getTipo().name(), e.isPublicado());
	}

	static ExamenOficialDto aDto(ExamenOficial e) {
		List<SeccionDto> secciones = e.getSecciones().stream().map(s -> new SeccionDto(s.getId(), s.getNumero(),
				s.getTitulo(), s.getEnunciado(), s.getTipo().name(), s.isObligatorio(),
				(int) e.getPreguntas().stream().filter(p -> p.getSeccion() == s).count(), s.getPuntosAcierto(),
				s.getPuntosFallo(), s.getPuntosBlanco(), s.getNotaMinima())).toList();
		return new ExamenOficialDto(resumen(e), e.getDescripcion(), e.getPuntosAcierto(), e.getPuntosFallo(),
				e.getPuntosBlanco(), e.getNotaMinima(), e.getSupuestosAResolver(), e.isBarajarOpciones(), e.getEnlaceCuestionario(),
				e.getEnlacePlantilla(), secciones, e.getVersion());
	}

	static <E extends Enum<E>> E enumerado(Class<E> tipo, String codigo, E porDefecto, String nombre) {
		if (codigo == null || codigo.isBlank()) {
			return porDefecto;
		}
		try {
			return Enum.valueOf(tipo, codigo.strip());
		} catch (IllegalArgumentException ex) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido",
					"'" + codigo + "' no es un valor válido de " + nombre + ".");
		}
	}
}
