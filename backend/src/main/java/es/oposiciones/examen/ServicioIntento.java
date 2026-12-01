package es.oposiciones.examen;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.estudio.RespuestaUsuario;
import es.oposiciones.estudio.ServicioRespuestas;
import es.oposiciones.examen.Calificador.Calificacion;
import es.oposiciones.examen.Calificador.Item;
import es.oposiciones.examen.CatalogosExamen.EstadoIntento;
import es.oposiciones.examen.CatalogosExamen.ModoExamen;
import es.oposiciones.examen.ExamenDtos.SeccionDto;
import es.oposiciones.examen.IntentoDtos.AnalisisDudas;
import es.oposiciones.examen.IntentoDtos.CorreccionAnonima;
import es.oposiciones.examen.IntentoDtos.EstadoGuardado;
import es.oposiciones.examen.IntentoDtos.ExamenParaHacer;
import es.oposiciones.examen.IntentoDtos.GuardarRespuestas;
import es.oposiciones.examen.IntentoDtos.IniciarIntento;
import es.oposiciones.examen.IntentoDtos.PeticionSimulacro;
import es.oposiciones.examen.IntentoDtos.IntentoDto;
import es.oposiciones.examen.IntentoDtos.IntentoResumen;
import es.oposiciones.examen.IntentoDtos.PreguntaIntento;
import es.oposiciones.examen.IntentoDtos.RespuestaAnonima;
import es.oposiciones.examen.IntentoDtos.RespuestaPeticion;
import es.oposiciones.examen.IntentoDtos.ResultadoAnonimo;
import es.oposiciones.examen.IntentoDtos.Solucion;
import es.oposiciones.examen.PlantillaDtos.CorreccionPlantilla;
import es.oposiciones.examen.PlantillaDtos.ExamenAleatorio;
import es.oposiciones.examen.PlantillaDtos.PlantillaParaHacer;
import es.oposiciones.examen.PlantillaDtos.PlantillaPeticion;
import es.oposiciones.examen.PlantillaDtos.RespuestaLibre;
import es.oposiciones.pregunta.ServicioPreguntaAleatoria;
import es.oposiciones.pregunta.BarajadorOpciones;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
import es.oposiciones.pregunta.OpcionRespuesta;
import es.oposiciones.pregunta.PracticaDtos.OpcionPractica;
import es.oposiciones.pregunta.PreguntaDtos.FundamentoDto;
import es.oposiciones.pregunta.PreguntaVersion;
import es.oposiciones.pregunta.PreguntaVersionRepositorio;

/**
 * Realización de exámenes (plan §7.2): intentos guardados de los usuarios registrados
 * (empezar, guardado automático, comprobar en modo estudio, corregir y abandonar) y
 * corrección sin guardar nada para los anónimos, cuyo intento vive en el navegador.
 */
@Service
public class ServicioIntento {

	/** Margen tras el fin del tiempo de un simulacro para aceptar el último guardado. */
	static final Duration GRACIA = Duration.ofSeconds(30);

	private final IntentoExamenRepositorio intentos;
	private final ServicioExamenOficial examenes;
	private final PreguntaVersionRepositorio versiones;
	private final ServicioRespuestas respuestas;
	private final ServicioPlantilla plantillas;
	private final ServicioPreguntaAleatoria sorteo;
	private final Clock reloj;

	private static final java.util.Random ALEATORIO = new java.security.SecureRandom();

	/**
	 * @param intentos   repositorio de intentos
	 * @param examenes   exámenes oficiales
	 * @param versiones  versiones de pregunta
	 * @param respuestas respuestas de los usuarios (estadísticas)
	 * @param plantillas plantillas de examen
	 * @param sorteo     preguntas utilizables
	 * @param reloj      reloj UTC
	 */
	public ServicioIntento(IntentoExamenRepositorio intentos, ServicioExamenOficial examenes,
			PreguntaVersionRepositorio versiones, ServicioRespuestas respuestas, ServicioPlantilla plantillas,
			ServicioPreguntaAleatoria sorteo, Clock reloj) {
		this.intentos = intentos;
		this.examenes = examenes;
		this.versiones = versiones;
		this.respuestas = respuestas;
		this.plantillas = plantillas;
		this.sorteo = sorteo;
		this.reloj = reloj;
	}

	/**
	 * Empieza un intento: copia la configuración y fija versión y orden de opciones de cada
	 * pregunta (los exámenes oficiales conservan el orden del cuestionario salvo que se indique).
	 *
	 * @param peticion examen y modo
	 * @return intento sin soluciones
	 */
	@Transactional
	public IntentoDto iniciar(IniciarIntento peticion) {
		if ((peticion.examenOficialId() == null) == (peticion.plantillaId() == null)) {
			throw ErrorNegocio.reglaIncumplida("examen-o-plantilla", "Indica un examen oficial o una plantilla (solo uno).");
		}
		ModoExamen modo = modo(peticion.modo());
		if (peticion.plantillaId() != null) {
			PlantillaExamen p = plantillas.visible(peticion.plantillaId());
			return empezar(new IntentoExamen(UsuarioActual.id(), p.getTitulo(), p.getId(), modo, reloj.instant(),
					p.getDuracionMinutos(), p), plantillas.preguntasPara(p));
		}
		ExamenOficial e = examenes.publicado(peticion.examenOficialId());
		if (e.getPreguntas().isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("examen-sin-preguntas", "El examen todavía no tiene preguntas.");
		}
		IntentoExamen i = new IntentoExamen(UsuarioActual.id(), e, modo, reloj.instant());
		for (PreguntaExamenOficial pe : e.getPreguntas()) {
			PreguntaVersion v = pe.getPregunta().getVersionActual();
			i.getPreguntas().add(new IntentoPregunta(i, v, pe.getNumeroOrden(), opciones(e, v), pe.getSeccion()));
		}
		return dto(intentos.save(i));
	}

	/**
	 * Genera un examen aleatorio con las reglas y lo empieza. Si se pide, las reglas se guardan
	 * como plantilla aleatoria y el intento queda asociado a ella.
	 *
	 * @param peticion reglas, puntuación y modo
	 * @return intento empezado
	 */
	@Transactional
	public IntentoDto iniciarAleatorio(ExamenAleatorio peticion) {
		ModoExamen modo = modo(peticion.modo());
		String titulo = peticion.titulo() == null || peticion.titulo().isBlank() ? "Examen aleatorio" : peticion.titulo().strip();
		if (Boolean.TRUE.equals(peticion.guardarComoPlantilla())) {
			PlantillaExamen p = plantillas.crearEntidad(new PlantillaPeticion(titulo, null, peticion.visibilidad(), true,
					null, peticion.reglas(), peticion.duracionMinutos(), peticion.puntosAcierto(), peticion.puntosFallo(),
					peticion.puntosBlanco(), null, null));
			return empezar(new IntentoExamen(UsuarioActual.id(), p.getTitulo(), p.getId(), modo, reloj.instant(),
					p.getDuracionMinutos(), p), plantillas.preguntasPara(p));
		}
		plantillas.validarReglas(peticion.reglas());
		ConfiguracionPuntuacion puntos = puntuacion(peticion.puntosAcierto(), peticion.puntosFallo(),
				peticion.puntosBlanco());
		IntentoExamen i = new IntentoExamen(UsuarioActual.id(), es.oposiciones.comun.web.TextoSeguro.exigir(titulo, "titulo"),
				null, modo, reloj.instant(), peticion.duracionMinutos(), puntos);
		return empezar(i, plantillas.versiones(plantillas.sortear(peticion.reglas())));
	}

	/**
	 * Simulacro «como el oficial»: un examen nuevo con la misma estructura que un ejercicio oficial
	 * publicado. Cada pregunta de test de sus partes obligatorias se sustituye por otra del banco del
	 * mismo tema (si el tema no tiene bastantes, de la misma oposición), en el mismo orden y sin
	 * repetir las del propio ejercicio. Los supuestos optativos y las preguntas que solo tienen
	 * sentido con su enunciado (tablas, supuestos) no se pueden generar: se omiten y el tiempo se
	 * reduce en proporción. La puntuación es la del ejercicio.
	 *
	 * @param examenOficialId ejercicio oficial publicado
	 * @param peticion        modo
	 * @return intento empezado
	 */
	@Transactional
	public IntentoDto iniciarSimulacro(long examenOficialId, PeticionSimulacro peticion) {
		ExamenOficial e = examenes.publicado(examenOficialId);
		ModoExamen modo = ServicioExamenOficial.enumerado(ModoExamen.class, peticion == null ? null : peticion.modo(),
				ModoExamen.SIMULACRO, "modo de examen");
		long oposicionId = e.getConvocatoria().getOposicion().getId();
		Set<Long> excluir = new LinkedHashSet<>();
		e.getPreguntas().forEach(pe -> excluir.add(pe.getPregunta().getId()));
		// Posiciones del ejercicio que se pueden generar, agrupadas por tema (null = sin tema)
		Map<Long, List<Integer>> porTema = new java.util.LinkedHashMap<>();
		int evaluables = 0;
		int posicion = 0;
		for (PreguntaExamenOficial pe : e.getPreguntas()) {
			SeccionExamen s = pe.getSeccion();
			if (s != null && !s.isObligatorio()) {
				continue;
			}
			evaluables++;
			var p = pe.getPregunta();
			if (p.isSoloEnExamen() || p.getTipo() != TipoPregunta.TEST) {
				continue;
			}
			Long tema = p.getTemas().stream().map(t -> t.getId()).min(Long::compare).orElse(null);
			porTema.computeIfAbsent(tema, k -> new ArrayList<>()).add(posicion++);
		}
		evaluables += optativasEvaluables(e);
		Long[] elegidas = new Long[posicion];
		List<Integer> pendientes = new ArrayList<>();
		for (Map.Entry<Long, List<Integer>> t : porTema.entrySet()) {
			List<Long> sorteadas = sortear(t.getKey() == null ? List.of() : sorteo.candidatas(null, t.getKey(), null, excluir),
					t.getValue().size());
			for (int k = 0; k < t.getValue().size(); k++) {
				if (k < sorteadas.size()) {
					elegidas[t.getValue().get(k)] = sorteadas.get(k);
					excluir.add(sorteadas.get(k));
				} else {
					pendientes.add(t.getValue().get(k));
				}
			}
		}
		// Lo que su tema no cubre sale de toda la oposición
		List<Long> resto = sortear(sorteo.candidatas(null, null, oposicionId, excluir), pendientes.size());
		for (int k = 0; k < resto.size(); k++) {
			elegidas[pendientes.get(k)] = resto.get(k);
		}
		List<Long> ids = java.util.Arrays.stream(elegidas).filter(Objects::nonNull).toList();
		if (ids.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("simulacro-sin-preguntas",
					"No hay preguntas en el banco para generar un simulacro de este ejercicio.");
		}
		Integer duracion = e.getDuracionMinutos() == null || evaluables == 0 ? e.getDuracionMinutos()
				: Math.max(1, (int) Math.round(e.getDuracionMinutos() * (double) ids.size() / evaluables));
		IntentoExamen i = new IntentoExamen(UsuarioActual.id(), recortar("Simulacro como el ejercicio: " + e.getTitulo()),
				null, modo, reloj.instant(), duracion, e);
		return empezar(i, plantillas.versiones(ids));
	}

	/** Preguntas de los supuestos optativos que se resuelven (las de los primeros que haya que elegir). */
	private static int optativasEvaluables(ExamenOficial e) {
		int aResolver = e.getSupuestosAResolver() == null ? 0 : e.getSupuestosAResolver();
		return e.getSecciones().stream().filter(s -> !s.isObligatorio()).limit(aResolver)
				.mapToInt(s -> (int) e.getPreguntas().stream().filter(p -> p.getSeccion() == s).count()).sum();
	}

	/** Las primeras {@code cuantas} de una permutación aleatoria (con generador seguro) de las candidatas. */
	private static List<Long> sortear(List<Long> candidatas, int cuantas) {
		List<Long> lista = new ArrayList<>(candidatas);
		java.util.Collections.shuffle(lista, ALEATORIO);
		return lista.subList(0, Math.min(cuantas, lista.size()));
	}

	private static String recortar(String titulo) {
		return titulo.length() <= 300 ? titulo : titulo.substring(0, 299) + "…";
	}

	private IntentoDto empezar(IntentoExamen i, List<PreguntaVersion> preguntas) {
		if (preguntas.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("examen-sin-preguntas", "El examen no tiene preguntas disponibles.");
		}
		for (int n = 0; n < preguntas.size(); n++) {
			PreguntaVersion v = preguntas.get(n);
			i.getPreguntas().add(new IntentoPregunta(i, v, n + 1, BarajadorOpciones.barajar(v.getOpciones()), null));
		}
		return dto(intentos.save(i));
	}

	private static ModoExamen modo(String modo) {
		return ServicioExamenOficial.enumerado(ModoExamen.class, modo, ModoExamen.ESTUDIO, "modo de examen");
	}

	private static ConfiguracionPuntuacion puntuacion(BigDecimal acierto, BigDecimal fallo, BigDecimal blanco) {
		BigDecimal pa = acierto == null ? BigDecimal.ONE : acierto;
		BigDecimal pf = fallo == null ? BigDecimal.ZERO : fallo;
		BigDecimal pb = blanco == null ? BigDecimal.ZERO : blanco;
		if (pa.signum() <= 0) {
			throw ErrorNegocio.reglaIncumplida("puntos-acierto", "Los puntos por acierto deben ser mayores que cero.");
		}
		return new ConfiguracionPuntuacion() {
			@Override
			public BigDecimal getPuntosAcierto() {
				return pa;
			}

			@Override
			public BigDecimal getPuntosFallo() {
				return pf;
			}

			@Override
			public BigDecimal getPuntosBlanco() {
				return pb;
			}
		};
	}

	/**
	 * Plantilla para hacerla sin sesión (si es aleatoria, sortea en cada petición).
	 *
	 * @param plantillaId plantilla pública (o propia)
	 * @return configuración y preguntas sin solución
	 */
	@Transactional(readOnly = true)
	public PlantillaParaHacer paraHacerPlantilla(long plantillaId) {
		PlantillaExamen p = plantillas.visible(plantillaId);
		List<PreguntaVersion> vs = plantillas.preguntasPara(p);
		List<PreguntaIntento> lista = new ArrayList<>();
		for (int n = 0; n < vs.size(); n++) {
			PreguntaVersion v = vs.get(n);
			lista.add(new PreguntaIntento(n + 1, null, null, v.getPregunta().getId(), v.getId(),
					v.getPregunta().getTipo().name(), v.getEnunciado(), opcionesDto(BarajadorOpciones.barajar(v.getOpciones())),
					null, false, null, v.getPregunta()));
		}
		return new PlantillaParaHacer(plantillas.obtener(plantillaId), lista);
	}

	/**
	 * Corrige sin guardar nada una plantilla hecha sin sesión. Hay que enviar todas las
	 * preguntas mostradas (las de en blanco sin opción) con la versión que se vio.
	 *
	 * @param plantillaId plantilla pública (o propia)
	 * @param peticion    respuestas
	 * @return resultado y soluciones
	 */
	@Transactional(readOnly = true)
	public ResultadoAnonimo corregirPlantilla(long plantillaId, CorreccionPlantilla peticion) {
		PlantillaExamen p = plantillas.visible(plantillaId);
		Set<Long> ids = new LinkedHashSet<>();
		peticion.respuestas().forEach(r -> ids.add(r.preguntaId()));
		if (ids.size() != peticion.respuestas().size()) {
			throw ErrorNegocio.reglaIncumplida("preguntas-repetidas", "Hay preguntas repetidas.");
		}
		Set<Long> validas = p.isAleatoria() ? sorteo.utilizables(ids, null)
				: sorteo.utilizables(ids, ServicioPlantilla.autorDePreguntas(p));
		List<Item> items = new ArrayList<>();
		List<RespuestaLibre> ordenadas = peticion.respuestas().stream()
				.sorted(java.util.Comparator.comparing(RespuestaLibre::orden)).toList();
		for (RespuestaLibre r : ordenadas) {
			boolean dePlantilla = p.isAleatoria() || p.getPreguntaIds().contains(r.preguntaId());
			PreguntaVersion v = versiones.findById(r.versionId()).filter(x -> x.getPregunta().getId().equals(r.preguntaId()))
					.orElse(null);
			if (v == null || !dePlantilla || !validas.contains(r.preguntaId())) {
				throw ErrorNegocio.reglaIncumplida("pregunta-inexistente",
						"La pregunta " + r.orden() + " no pertenece a este examen.");
			}
			exigirOpcion(v, r.opcionId());
			items.add(new Item(null, v, r.opcionId()));
		}
		Calificacion c = Calificador.calificar(List.of(), null, Set.of(), items, p, null, null);
		List<PreguntaIntento> lista = new ArrayList<>();
		for (int n = 0; n < items.size(); n++) {
			PreguntaVersion v = items.get(n).version();
			lista.add(new PreguntaIntento(ordenadas.get(n).orden(), null, null, v.getPregunta().getId(), v.getId(),
					v.getPregunta().getTipo().name(), v.getEnunciado(), opcionesDto(v.getOpciones()), items.get(n).elegida(),
					false, solucion(v, c.aciertos().get(n)), v.getPregunta()));
		}
		return new ResultadoAnonimo(c.resultado(), List.of(), lista);
	}

	/**
	 * @param estado   estado (opcional)
	 * @param examenId examen oficial (opcional)
	 * @param pageable página
	 * @return intentos del usuario, del más reciente al más antiguo
	 */
	@Transactional(readOnly = true)
	public Pagina<IntentoResumen> listar(String estado, Long examenId, Pageable pageable) {
		EstadoIntento filtro = estado == null || estado.isBlank() ? null
				: ServicioExamenOficial.enumerado(EstadoIntento.class, estado, null, "estado del intento");
		return Pagina.de(intentos.delUsuario(UsuarioActual.id(), filtro, examenId, pageable), this::resumen);
	}

	/**
	 * @param id intento propio
	 * @return intento con las soluciones que ya se pueden ver
	 */
	@Transactional(readOnly = true)
	public IntentoDto obtener(long id) {
		return dto(propio(id, false));
	}

	/**
	 * Guardado automático. En un simulacro, pasado el tiempo (con {@link #GRACIA}) ya no se
	 * aceptan cambios.
	 *
	 * @param id       intento propio en curso
	 * @param peticion respuestas que cambian y supuestos elegidos
	 * @return cuántas hay respondidas
	 */
	@Transactional
	public EstadoGuardado guardar(long id, GuardarRespuestas peticion) {
		IntentoExamen i = propio(id, true);
		exigirEnCurso(i);
		if (fueraDeTiempo(i)) {
			throw ErrorNegocio.reglaIncumplida("tiempo-agotado", "Se ha acabado el tiempo del simulacro: corrígelo.");
		}
		aplicar(i, peticion);
		long respondidas = i.getPreguntas().stream().filter(p -> p.getOpcionElegidaId() != null).count();
		return new EstadoGuardado((int) respondidas, i.getPreguntas().size(), reloj.instant());
	}

	/**
	 * Modo estudio: fija la respuesta de una pregunta y devuelve su solución. Después ya no se
	 * puede cambiar. La respuesta cuenta en las estadísticas en ese momento.
	 *
	 * @param id       intento propio en curso, en modo estudio
	 * @param orden    pregunta
	 * @param opcionId opción elegida ({@code null} = la guardada)
	 * @param dudosa   si el usuario duda de ella ({@code null} = la marca guardada)
	 * @return pregunta con su solución
	 */
	@Transactional
	public PreguntaIntento comprobar(long id, int orden, Long opcionId, Boolean dudosa) {
		IntentoExamen i = propio(id, true);
		exigirEnCurso(i);
		if (i.getModo() != ModoExamen.ESTUDIO) {
			throw ErrorNegocio.reglaIncumplida("solo-modo-estudio", "En un simulacro no se ven las soluciones hasta corregir.");
		}
		IntentoPregunta p = pregunta(i, orden);
		if (!p.isComprobada()) {
			if (opcionId != null) {
				elegir(p, opcionId);
			}
			if (dudosa != null) {
				p.setDudosa(dudosa);
			}
			p.setComprobada(true);
			Boolean acierto = acierto(p.getVersion(), p.getOpcionElegidaId());
			if (p.getOpcionElegidaId() != null && acierto != null) {
				respuestas.registrar(RespuestaUsuario.deExamen(i.getUsuarioId(), p.getVersion().getId(), p.getOpcionElegidaId(),
						acierto, p.isDudosa(), i.getId(), reloj.instant()), p.getVersion().getPregunta().getId());
			}
		}
		return pregunta(p, numeros(i.getExamenOficial()), true, acierto(p.getVersion(), p.getOpcionElegidaId()));
	}

	/**
	 * Corrige el intento. Repetir la petición con la misma {@code Idempotency-Key} devuelve el
	 * mismo resultado; corregir otra vez un intento ya corregido con otra clave es un 409.
	 *
	 * @param id       intento propio
	 * @param clave    Idempotency-Key (opcional)
	 * @param peticion últimas respuestas (opcional; fuera de tiempo se ignoran)
	 * @return intento corregido con soluciones y resultado
	 */
	@Transactional
	public IntentoDto corregir(long id, String clave, GuardarRespuestas peticion) {
		IntentoExamen i = propio(id, true);
		if (i.getEstado() == EstadoIntento.FINALIZADO) {
			if (clave != null && clave.equals(i.getClaveIdempotencia())) {
				return dto(i);
			}
			throw new ErrorNegocio(HttpStatus.CONFLICT, "intento-ya-corregido", "Este intento ya está corregido.");
		}
		exigirEnCurso(i);
		Instant ahora = reloj.instant();
		if (peticion != null && !fueraDeTiempo(i)) {
			aplicar(i, peticion);
		}
		Calificacion c = calificar(i, tiempoUsado(i, ahora));
		for (int n = 0; n < i.getPreguntas().size(); n++) {
			IntentoPregunta p = i.getPreguntas().get(n);
			Boolean acierto = c.aciertos().get(n);
			p.setAcierto(acierto);
			if (acierto != null && p.getOpcionElegidaId() != null && !p.isComprobada()) {
				respuestas.registrar(RespuestaUsuario.deExamen(i.getUsuarioId(), p.getVersion().getId(), p.getOpcionElegidaId(),
						acierto, p.isDudosa(), i.getId(), ahora), p.getVersion().getPregunta().getId());
			}
		}
		i.elegir(c.evaluadas());
		i.setAciertos(c.resultado().aciertos());
		i.setFallos(c.resultado().fallos());
		i.setBlancos(c.resultado().blancos());
		i.setNota(c.resultado().nota());
		i.setNotaMaxima(c.resultado().notaMaxima());
		i.setTiempoUsadoSeg(c.resultado().tiempoUsadoSeg());
		i.setClaveIdempotencia(clave);
		i.setEstado(EstadoIntento.FINALIZADO);
		i.setFechaFin(ahora);
		return dto(i);
	}

	/**
	 * @param id intento propio en curso
	 */
	@Transactional
	public void abandonar(long id) {
		IntentoExamen i = propio(id, true);
		exigirEnCurso(i);
		i.setEstado(EstadoIntento.ABANDONADO);
		i.setFechaFin(reloj.instant());
	}

	/**
	 * Examen para hacerlo sin sesión: preguntas sin solución (si el examen baraja, cada
	 * petición trae un orden distinto y el navegador conserva el suyo).
	 *
	 * @param examenId examen oficial publicado
	 * @return configuración y preguntas
	 */
	@Transactional(readOnly = true)
	public ExamenParaHacer paraHacer(long examenId) {
		ExamenOficial e = examenes.publicado(examenId);
		Map<Integer, String> numeros = numeros(e);
		List<PreguntaIntento> preguntas = e.getPreguntas().stream().map(pe -> {
			PreguntaVersion v = pe.getPregunta().getVersionActual();
			return new PreguntaIntento(pe.getNumeroOrden(), numeros.get(pe.getNumeroOrden()), seccionId(pe.getSeccion()),
					v.getPregunta().getId(), v.getId(), v.getPregunta().getTipo().name(), v.getEnunciado(),
					opcionesDto(opciones(e, v)), null, false, null, v.getPregunta());
		}).toList();
		return new ExamenParaHacer(ServicioExamenOficial.aDto(e), preguntas);
	}

	/**
	 * Corrige sin guardar nada (anónimos). Cada respuesta indica la versión que se mostró.
	 *
	 * @param examenId examen oficial publicado
	 * @param peticion respuestas y supuestos elegidos
	 * @return resultado y soluciones
	 */
	@Transactional(readOnly = true)
	public ResultadoAnonimo corregirAnonimo(long examenId, CorreccionAnonima peticion) {
		ExamenOficial e = examenes.publicado(examenId);
		Map<Integer, RespuestaAnonima> porOrden = new HashMap<>();
		peticion.respuestas().forEach(r -> porOrden.put(r.orden(), r));
		List<Item> items = new ArrayList<>();
		for (PreguntaExamenOficial pe : e.getPreguntas()) {
			RespuestaAnonima r = porOrden.remove(pe.getNumeroOrden());
			PreguntaVersion v = pe.getPregunta().getVersionActual();
			Long elegida = null;
			if (r != null) {
				if (!r.versionId().equals(v.getId())) {
					v = versiones.findById(r.versionId())
							.filter(x -> x.getPregunta().getId().equals(pe.getPregunta().getId()))
							.orElseThrow(() -> ErrorNegocio.reglaIncumplida("version-de-otra-pregunta",
									"La versión enviada para la pregunta " + pe.getNumeroOrden() + " no es suya."));
				}
				elegida = r.opcionId();
				exigirOpcion(v, elegida);
			}
			items.add(new Item(pe.getSeccion(), v, elegida));
		}
		if (!porOrden.isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("pregunta-inexistente",
					"El examen no tiene la pregunta " + porOrden.keySet().iterator().next() + ".");
		}
		Set<Long> elegidos = supuestos(e, peticion.supuestosElegidos());
		Calificacion c = Calificador.calificar(e.getSecciones(), e.getSupuestosAResolver(), elegidos, items, e, null,
				e.getNotaMinima());
		Map<Integer, String> numeros = numeros(e);
		List<PreguntaIntento> preguntas = new ArrayList<>();
		for (int n = 0; n < items.size(); n++) {
			Item it = items.get(n);
			int orden = e.getPreguntas().get(n).getNumeroOrden();
			PreguntaVersion v = it.version();
			preguntas.add(new PreguntaIntento(orden, numeros.get(orden), seccionId(it.seccion()), v.getPregunta().getId(),
					v.getId(), v.getPregunta().getTipo().name(), v.getEnunciado(), opcionesDto(v.getOpciones()),
					it.elegida(), false, solucion(v, c.aciertos().get(n)), v.getPregunta()));
		}
		return new ResultadoAnonimo(c.resultado(), List.copyOf(c.evaluadas()), preguntas);
	}

	// --- Reglas comunes ---

	private IntentoExamen propio(long id, boolean bloquear) {
		IntentoExamen i = (bloquear ? intentos.bloquear(id) : intentos.findById(id))
				.orElseThrow(() -> ErrorNegocio.noEncontrado("intento", id));
		if (!Objects.equals(i.getUsuarioId(), UsuarioActual.id())) {
			throw ErrorNegocio.noEncontrado("intento", id);
		}
		return i;
	}

	private static void exigirEnCurso(IntentoExamen i) {
		if (i.getEstado() != EstadoIntento.EN_CURSO) {
			throw ErrorNegocio.reglaIncumplida("intento-cerrado", "El intento ya está "
					+ (i.getEstado() == EstadoIntento.FINALIZADO ? "corregido." : "abandonado."));
		}
	}

	private boolean fueraDeTiempo(IntentoExamen i) {
		return i.getFechaLimite() != null && reloj.instant().isAfter(i.getFechaLimite().plus(GRACIA));
	}

	private static Integer tiempoUsado(IntentoExamen i, Instant ahora) {
		long segundos = Duration.between(i.getFechaInicio(), ahora).toSeconds();
		if (i.getFechaLimite() != null) {
			segundos = Math.min(segundos, Duration.between(i.getFechaInicio(), i.getFechaLimite()).toSeconds());
		}
		return (int) Math.max(0, segundos);
	}

	private void aplicar(IntentoExamen i, GuardarRespuestas peticion) {
		if (peticion.respuestas() != null) {
			for (RespuestaPeticion r : peticion.respuestas()) {
				IntentoPregunta p = pregunta(i, r.orden());
				if (r.dudosa() != null && !p.isComprobada()) {
					p.setDudosa(r.dudosa());
				}
				if (p.isComprobada()) {
					if (!Objects.equals(p.getOpcionElegidaId(), r.opcionId())) {
						throw ErrorNegocio.reglaIncumplida("pregunta-comprobada",
								"La pregunta " + r.orden() + " ya está comprobada y su respuesta no se puede cambiar.");
					}
					continue;
				}
				elegir(p, r.opcionId());
			}
		}
		if (peticion.supuestosElegidos() != null && i.getExamenOficial() != null) {
			i.elegir(supuestos(i.getExamenOficial(), peticion.supuestosElegidos()));
		}
	}

	private static void elegir(IntentoPregunta p, Long opcionId) {
		if (opcionId != null && !p.idsOpciones().contains(opcionId)) {
			throw ErrorNegocio.reglaIncumplida("opcion-de-otra-version",
					"La opción elegida no pertenece a la pregunta " + p.getOrden() + ".");
		}
		p.setOpcionElegidaId(opcionId);
	}

	private static void exigirOpcion(PreguntaVersion v, Long opcionId) {
		if (opcionId != null && v.getOpciones().stream().noneMatch(o -> o.getId().equals(opcionId))) {
			throw ErrorNegocio.reglaIncumplida("opcion-de-otra-version",
					"La opción elegida no pertenece a la pregunta mostrada.");
		}
	}

	private static Set<Long> supuestos(ExamenOficial e, List<Long> ids) {
		Set<Long> elegidos = new LinkedHashSet<>(ids == null ? List.of() : ids);
		for (Long id : elegidos) {
			if (e.getSecciones().stream().noneMatch(s -> s.getId().equals(id) && !s.isObligatorio())) {
				throw ErrorNegocio.reglaIncumplida("supuesto-inexistente", "La sección " + id + " no es un supuesto optativo de este examen.");
			}
		}
		int maximo = e.getSupuestosAResolver() == null ? 0 : e.getSupuestosAResolver();
		if (elegidos.size() > maximo) {
			throw ErrorNegocio.reglaIncumplida("demasiados-supuestos",
					"Solo se pueden elegir " + maximo + " supuestos de este examen.");
		}
		return elegidos;
	}

	private static IntentoPregunta pregunta(IntentoExamen i, int orden) {
		return i.getPreguntas().stream().filter(p -> p.getOrden() == orden).findFirst()
				.orElseThrow(() -> ErrorNegocio.reglaIncumplida("pregunta-inexistente",
						"El intento no tiene la pregunta " + orden + "."));
	}

	private static Calificacion calificar(IntentoExamen i, Integer tiempoSeg) {
		List<Item> items = i.getPreguntas().stream()
				.map(p -> new Item(p.getSeccion(), p.getVersion(), p.getOpcionElegidaId())).toList();
		List<SeccionExamen> secciones = i.getExamenOficial() == null ? List.of() : i.getExamenOficial().getSecciones();
		BigDecimal notaMinima = i.getExamenOficial() == null ? null : i.getExamenOficial().getNotaMinima();
		return Calificador.calificar(secciones, i.getSupuestosAResolver(), i.elegidos(), items, i, tiempoSeg, notaMinima);
	}

	private static List<OpcionRespuesta> opciones(ExamenOficial e, PreguntaVersion v) {
		return e.isBarajarOpciones() ? BarajadorOpciones.barajar(v.getOpciones()) : v.getOpciones();
	}

	private static Boolean acierto(PreguntaVersion v, Long elegida) {
		if (v.getPregunta().getTipo() == TipoPregunta.DESARROLLO) {
			return null;
		}
		return v.opcionCorrecta().getId().equals(elegida);
	}

	// --- Conversión a DTO ---

	private IntentoDto dto(IntentoExamen i) {
		ExamenOficial e = i.getExamenOficial();
		boolean corregido = i.getEstado() == EstadoIntento.FINALIZADO;
		Map<Integer, String> numeros = numeros(e);
		List<PreguntaIntento> preguntas = i.getPreguntas().stream()
				.map(p -> pregunta(p, numeros, corregido || p.isComprobada(),
						corregido ? p.getAcierto() : acierto(p.getVersion(), p.getOpcionElegidaId())))
				.toList();
		List<SeccionDto> secciones = e == null ? List.of() : ServicioExamenOficial.aDto(e).secciones();
		Long restantes = null;
		if (i.getEstado() == EstadoIntento.EN_CURSO && i.getFechaLimite() != null) {
			restantes = Math.max(0, Duration.between(reloj.instant(), i.getFechaLimite()).toSeconds());
		}
		return new IntentoDto(i.getId(), e == null ? null : e.getId(), i.getPlantillaId(), i.getTitulo(), i.getModo().name(),
				i.getEstado().name(), i.getFechaInicio(), i.getFechaLimite(), i.getFechaFin(), restantes,
				i.getDuracionMinutos(), i.getPuntosAcierto(), i.getPuntosFallo(), i.getPuntosBlanco(),
				i.getSupuestosAResolver(), List.copyOf(i.elegidos()), secciones, preguntas,
				corregido ? calificar(i, i.getTiempoUsadoSeg()).resultado() : null,
				i.getPreguntas().stream().filter(IntentoPregunta::isDudosa).map(IntentoPregunta::getOrden).toList(),
				corregido ? analisisDudas(i) : null);
	}

	/**
	 * Qué pasó con las dudosas contestadas que cuentan para la nota y qué nota habría salido dejándolas
	 * en blanco (con las mismas secciones optativas evaluadas).
	 */
	private static AnalisisDudas analisisDudas(IntentoExamen i) {
		int acertadas = 0;
		int falladas = 0;
		List<Item> sinDudosas = new ArrayList<>();
		for (IntentoPregunta p : i.getPreguntas()) {
			boolean cuenta = p.isDudosa() && p.getOpcionElegidaId() != null && p.getAcierto() != null;
			if (cuenta) {
				if (p.getAcierto()) {
					acertadas++;
				} else {
					falladas++;
				}
			}
			sinDudosas.add(new Item(p.getSeccion(), p.getVersion(), cuenta ? null : p.getOpcionElegidaId()));
		}
		if (acertadas + falladas == 0) {
			return null;
		}
		List<SeccionExamen> secciones = i.getExamenOficial() == null ? List.of() : i.getExamenOficial().getSecciones();
		BigDecimal nota = Calificador.calificar(secciones, i.getSupuestosAResolver(), i.elegidos(), sinDudosas, i, null, null)
				.resultado().nota();
		return new AnalisisDudas(acertadas + falladas, acertadas, falladas, nota);
	}

	private static PreguntaIntento pregunta(IntentoPregunta p, Map<Integer, String> numeros, boolean conSolucion,
			Boolean acierto) {
		PreguntaVersion v = p.getVersion();
		Map<Long, OpcionRespuesta> porId = new HashMap<>();
		v.getOpciones().forEach(o -> porId.put(o.getId(), o));
		List<OpcionRespuesta> enOrden = p.idsOpciones().stream().map(porId::get).filter(Objects::nonNull).toList();
		return new PreguntaIntento(p.getOrden(), numeros.get(p.getOrden()), seccionId(p.getSeccion()),
				v.getPregunta().getId(), v.getId(), v.getPregunta().getTipo().name(), v.getEnunciado(),
				opcionesDto(enOrden), p.getOpcionElegidaId(), p.isComprobada(), conSolucion ? solucion(v, acierto) : null,
				v.getPregunta());
	}

	private static Solucion solucion(PreguntaVersion v, Boolean acierto) {
		boolean test = v.getPregunta().getTipo() != TipoPregunta.DESARROLLO;
		return new Solucion(test ? v.opcionCorrecta().getId() : null, acierto, v.getExplicacion(),
				v.getFundamentos().stream().map(FundamentoDto::de).toList());
	}

	private IntentoResumen resumen(IntentoExamen i) {
		ExamenOficial e = i.getExamenOficial();
		long respondidas = i.getPreguntas().stream().filter(p -> p.getOpcionElegidaId() != null).count();
		return new IntentoResumen(i.getId(), e == null ? null : e.getId(), i.getPlantillaId(), i.getTitulo(),
				e == null ? null : e.getConvocatoria().getOposicion().getTitulo(), i.getModo().name(), i.getEstado().name(),
				i.getFechaInicio(), i.getFechaLimite(), i.getFechaFin(), (int) respondidas, i.getPreguntas().size(),
				i.getNota(), i.getNotaMaxima());
	}

	private static Map<Integer, String> numeros(ExamenOficial e) {
		Map<Integer, String> numeros = new HashMap<>();
		if (e != null) {
			e.getPreguntas().forEach(p -> {
				if (p.getNumeroOriginal() != null) {
					numeros.put(p.getNumeroOrden(), p.getNumeroOriginal());
				}
			});
		}
		return numeros;
	}

	private static Long seccionId(SeccionExamen s) {
		return s == null ? null : s.getId();
	}

	private static List<OpcionPractica> opcionesDto(List<OpcionRespuesta> opciones) {
		return opciones.stream().map(o -> new OpcionPractica(o.getId(), o.getTexto())).toList();
	}
}
