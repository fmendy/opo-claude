package es.oposiciones.examen;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.oposiciones.comun.error.ErrorNegocio;
import es.oposiciones.comun.seguridad.UsuarioActual;
import es.oposiciones.comun.web.Pagina;
import es.oposiciones.comun.web.TextoSeguro;
import es.oposiciones.comun.web.Textos;
import es.oposiciones.empresa.AccesoEmpresas;
import es.oposiciones.examen.PlantillaDtos.GuardarComoPlantilla;
import es.oposiciones.examen.PlantillaDtos.PlantillaDto;
import es.oposiciones.examen.PlantillaDtos.PlantillaPeticion;
import es.oposiciones.examen.PlantillaDtos.PlantillaResumen;
import es.oposiciones.examen.PlantillaDtos.PreguntaPlantilla;
import es.oposiciones.examen.PlantillaDtos.ReglaDto;
import es.oposiciones.examen.PlantillaDtos.ReglaPeticion;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;
import es.oposiciones.pregunta.Pregunta;
import es.oposiciones.pregunta.PreguntaRepositorio;
import es.oposiciones.pregunta.PreguntaVersion;
import es.oposiciones.pregunta.ServicioPreguntaAleatoria;

/**
 * Plantillas de examen de los usuarios (plan §7.2): fijas (lista de preguntas) o aleatorias
 * (reglas que se sortean en cada intento). Las privadas solo las ve su autor; las públicas,
 * cualquiera, también sin sesión. Una plantilla pública solo puede llevar preguntas públicas.
 */
@Service
public class ServicioPlantilla {

	private static final Random ALEATORIO = new SecureRandom();
	private static final String ADMINISTRADOR = "ADMINISTRADOR";

	private final PlantillaExamenRepositorio plantillas;
	private final IntentoExamenRepositorio intentos;
	private final PreguntaRepositorio preguntas;
	private final ServicioPreguntaAleatoria sorteo;
	private final JdbcClient jdbc;
	private final java.time.Clock reloj;
	private final AccesoEmpresas accesoEmpresas;

	/**
	 * @param plantillas repositorio de plantillas
	 * @param intentos   repositorio de intentos (guardar uno como plantilla)
	 * @param preguntas  repositorio de preguntas
	 * @param sorteo     candidatas y preguntas utilizables
	 * @param jdbc       nombres de categorías, temas y oposiciones
	 * @param reloj      reloj UTC
	 * @param accesoEmpresas equipo de cada empresa (plantillas de empresa)
	 */
	public ServicioPlantilla(PlantillaExamenRepositorio plantillas, IntentoExamenRepositorio intentos,
			PreguntaRepositorio preguntas, ServicioPreguntaAleatoria sorteo, JdbcClient jdbc, java.time.Clock reloj,
			AccesoEmpresas accesoEmpresas) {
		this.plantillas = plantillas;
		this.intentos = intentos;
		this.preguntas = preguntas;
		this.sorteo = sorteo;
		this.jdbc = jdbc;
		this.reloj = reloj;
		this.accesoEmpresas = accesoEmpresas;
	}

	// --- Consulta ---

	/**
	 * @param texto    texto del título (opcional)
	 * @param pageable página
	 * @return plantillas públicas
	 */
	@Transactional(readOnly = true)
	public Pagina<PlantillaResumen> publicas(String texto, Pageable pageable) {
		String t = texto == null || texto.isBlank() ? null : texto.strip();
		return Pagina.de(plantillas.conVisibilidad(Visibilidad.PUBLICA, t, pageable), ServicioPlantilla::resumen);
	}

	/**
	 * @param pageable página
	 * @return plantillas del usuario
	 */
	@Transactional(readOnly = true)
	public Pagina<PlantillaResumen> mias(Pageable pageable) {
		return Pagina.de(plantillas.findByAutorId(UsuarioActual.id(), pageable), ServicioPlantilla::resumen);
	}

	/**
	 * @param id plantilla pública o propia
	 * @return detalle
	 */
	@Transactional(readOnly = true)
	public PlantillaDto obtener(long id) {
		return dto(visible(id));
	}

	/**
	 * @param id plantilla
	 * @return la plantilla si es pública, la gestiona el usuario (autor, equipo de su empresa o
	 *         administrador) o es de una empresa y está asignada, con el plazo abierto, a un grupo
	 *         del que el usuario es alumno
	 * @throws ErrorNegocio 404 en otro caso
	 */
	@Transactional(readOnly = true)
	public PlantillaExamen visible(long id) {
		PlantillaExamen p = plantillas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("plantilla", id));
		if (p.getVisibilidad() != Visibilidad.PUBLICA && !gestionable(p) && !asignadaAbierta(p)) {
			throw ErrorNegocio.noEncontrado("plantilla", id);
		}
		return p;
	}

	/**
	 * El PDF lleva las soluciones: de una plantilla de empresa solo lo descarga su equipo.
	 *
	 * @param id plantilla
	 * @return la plantilla si se puede descargar
	 */
	@Transactional(readOnly = true)
	public PlantillaExamen paraPdf(long id) {
		PlantillaExamen p = visible(id);
		if (p.getVisibilidad() == Visibilidad.EMPRESA && !gestionable(p)) {
			throw ErrorNegocio.noEncontrado("plantilla", id);
		}
		return p;
	}

	/**
	 * @param empresaId empresa de cuyo equipo forma parte el usuario (si no, 404)
	 * @return plantillas de la empresa
	 */
	@Transactional(readOnly = true)
	public List<PlantillaResumen> deEmpresa(long empresaId) {
		if (!accesoEmpresas.gestiona(UsuarioActual.idOrNull(), empresaId)) {
			throw ErrorNegocio.noEncontrado("empresa", empresaId);
		}
		return plantillas.findByEmpresaIdOrderByTitulo(empresaId).stream().map(ServicioPlantilla::resumen).toList();
	}

	/** De una empresa y asignada, con el plazo abierto, a un grupo del que el usuario es alumno. */
	private boolean asignadaAbierta(PlantillaExamen p) {
		Long usuario = UsuarioActual.idOrNull();
		if (usuario == null || p.getVisibilidad() != Visibilidad.EMPRESA) {
			return false;
		}
		return jdbc.sql("""
				SELECT COUNT(*) FROM grupo_plantilla_examen gp
				  JOIN grupo g ON g.id = gp.grupo_id AND g.eliminado = 0 AND g.empresa_id = :empresa
				  JOIN grupo_miembro gm ON gm.grupo_id = g.id AND gm.usuario_id = :usuario
				  JOIN empresa e ON e.id = g.empresa_id AND e.estado_id = 2 AND e.eliminado = 0
				 WHERE gp.plantilla_id = :plantilla
				   AND (gp.fecha_apertura IS NULL OR gp.fecha_apertura <= :ahora)
				   AND (gp.fecha_cierre IS NULL OR gp.fecha_cierre > :ahora)""")
				.param("empresa", p.getEmpresaId()).param("usuario", usuario).param("plantilla", p.getId())
				.param("ahora", java.time.LocalDateTime.ofInstant(reloj.instant(), java.time.ZoneOffset.UTC))
				.query(Long.class).single() > 0;
	}

	// --- Gestión ---

	/**
	 * @param peticion datos y preguntas o reglas
	 * @return plantilla creada
	 */
	@Transactional
	public PlantillaDto crear(PlantillaPeticion peticion) {
		PlantillaExamen p = new PlantillaExamen(UsuarioActual.id());
		if (peticion.empresaId() != null) {
			if (!accesoEmpresas.gestiona(UsuarioActual.id(), peticion.empresaId())) {
				throw ErrorNegocio.noEncontrado("empresa", peticion.empresaId());
			}
			p.setEmpresaId(peticion.empresaId());
		}
		aplicar(p, peticion);
		return dto(plantillas.save(p));
	}

	/**
	 * @param id       plantilla propia
	 * @param peticion datos con la versión leída
	 * @return plantilla modificada
	 */
	@Transactional
	public PlantillaDto modificar(long id, PlantillaPeticion peticion) {
		PlantillaExamen p = propia(id);
		p.comprobarVersion(peticion.version());
		aplicar(p, peticion);
		return dto(plantillas.saveAndFlush(p));
	}

	/**
	 * @param id      plantilla propia
	 * @param version versión leída
	 */
	@Transactional
	public void eliminar(long id, Long version) {
		PlantillaExamen p = propia(id);
		if (version != null) {
			p.comprobarVersion(version);
		}
		p.marcarEliminada(reloj.instant());
		plantillas.delete(p);
	}

	/**
	 * Guarda las preguntas de un intento propio (de una plantilla o aleatorio) como plantilla fija.
	 *
	 * @param intentoId intento
	 * @param peticion  título y visibilidad
	 * @return plantilla creada
	 */
	@Transactional
	public PlantillaDto desdeIntento(long intentoId, GuardarComoPlantilla peticion) {
		IntentoExamen i = intentos.findById(intentoId)
				.filter(x -> Objects.equals(x.getUsuarioId(), UsuarioActual.id()))
				.orElseThrow(() -> ErrorNegocio.noEncontrado("intento", intentoId));
		if (i.getExamenOficial() != null) {
			throw ErrorNegocio.reglaIncumplida("solo-examenes-propios",
					"Un examen oficial ya se puede repetir tal cual: solo se guardan como plantilla los aleatorios y los de plantillas.");
		}
		List<Long> ids = i.getPreguntas().stream().map(p -> p.getVersion().getPregunta().getId()).distinct().toList();
		return crear(new PlantillaPeticion(peticion.titulo(), null, peticion.visibilidad(), false, ids, null,
				i.getDuracionMinutos(), i.getPuntosAcierto(), i.getPuntosFallo(), i.getPuntosBlanco(), null, null));
	}

	/**
	 * Crea una plantilla aleatoria con las reglas de un examen aleatorio que se va a empezar.
	 *
	 * @param peticion datos de la plantilla
	 * @return plantilla creada
	 */
	PlantillaExamen crearEntidad(PlantillaPeticion peticion) {
		PlantillaExamen p = new PlantillaExamen(UsuarioActual.id());
		aplicar(p, peticion);
		return plantillas.save(p);
	}

	// --- Preguntas de un intento ---

	/**
	 * Preguntas para un intento: las fijas que sigan disponibles, o un sorteo nuevo.
	 *
	 * @param p plantilla
	 * @return versiones actuales en orden
	 */
	@Transactional(readOnly = true)
	public List<PreguntaVersion> preguntasPara(PlantillaExamen p) {
		List<Long> ids;
		if (p.isAleatoria()) {
			ids = sortear(p.getReglas().stream()
					.map(r -> new ReglaPeticion(r.getCategoriaId(), r.getTemaId(), r.getOposicionId(), r.getNumPreguntas()))
					.toList());
		} else {
			Set<Long> utiles = sorteo.utilizables(p.getPreguntaIds(), autorDePreguntas(p));
			ids = p.getPreguntaIds().stream().filter(utiles::contains).toList();
		}
		return versiones(ids);
	}

	/**
	 * Sortea con un generador seguro las preguntas de cada regla, sin repetir entre reglas.
	 *
	 * @param reglas reglas validadas
	 * @return ids en el orden de las reglas
	 * @throws ErrorNegocio 422 si alguna regla no tiene bastantes preguntas
	 */
	List<Long> sortear(List<ReglaPeticion> reglas) {
		List<Long> elegidas = new ArrayList<>();
		for (int n = 0; n < reglas.size(); n++) {
			ReglaPeticion r = reglas.get(n);
			List<Long> candidatas = new ArrayList<>(r.personal() == null
					? sorteo.candidatas(r.categoriaId(), r.temaId(), r.oposicionId(), elegidas)
					: personales(Personal.valueOf(r.personal()), r.oposicionId(), elegidas));
			if (candidatas.isEmpty() && r.personal() != null) {
				throw ErrorNegocio.reglaIncumplida("preguntas-insuficientes", "La regla " + (n + 1) + " ("
						+ Personal.valueOf(r.personal()).nombre + ") no tiene ninguna pregunta todavía.");
			}
			if (candidatas.size() < r.numPreguntas() && r.personal() == null) {
				throw ErrorNegocio.reglaIncumplida("preguntas-insuficientes", "La regla " + (n + 1) + " ("
						+ ambito(r.categoriaId(), r.temaId(), r.oposicionId()).orElse("?") + ") pide " + r.numPreguntas()
						+ " preguntas y solo hay " + candidatas.size() + ".");
			}
			// Con las preguntas propias, si hay menos de las pedidas salen todas las que hay
			int cuantas = Math.min(r.numPreguntas(), candidatas.size());
			// Fisher-Yates parcial: las primeras numPreguntas posiciones quedan al azar
			for (int k = 0; k < cuantas; k++) {
				int j = k + ALEATORIO.nextInt(candidatas.size() - k);
				Long x = candidatas.get(k);
				candidatas.set(k, candidatas.get(j));
				candidatas.set(j, x);
			}
			elegidas.addAll(candidatas.subList(0, cuantas));
		}
		return elegidas;
	}

	/**
	 * @param reglas reglas de un examen aleatorio
	 * @throws ErrorNegocio 422 si alguna no tiene exactamente un ámbito existente o se pasan del máximo
	 */
	void validarReglas(List<ReglaPeticion> reglas) {
		int total = 0;
		for (int n = 0; n < reglas.size(); n++) {
			ReglaPeticion r = reglas.get(n);
			if (r.personal() != null) {
				validarPersonal(r, n);
				total += r.numPreguntas();
				continue;
			}
			long ambitos = Arrays.asList(r.categoriaId(), r.temaId(), r.oposicionId()).stream().filter(Objects::nonNull)
					.count();
			if (ambitos != 1) {
				throw ErrorNegocio.reglaIncumplida("regla-un-ambito",
						"La regla " + (n + 1) + " debe indicar una sola categoría, tema u oposición.");
			}
			if (ambito(r.categoriaId(), r.temaId(), r.oposicionId()).isEmpty()) {
				throw ErrorNegocio.reglaIncumplida("ambito-inexistente",
						"La categoría, tema u oposición de la regla " + (n + 1) + " no existe.");
			}
			total += r.numPreguntas();
		}
		if (total > PlantillaDtos.MAXIMO_PREGUNTAS) {
			throw ErrorNegocio.reglaIncumplida("demasiadas-preguntas",
					"Un examen puede tener como mucho " + PlantillaDtos.MAXIMO_PREGUNTAS + " preguntas.");
		}
	}

	/**
	 * @param ids preguntas
	 * @return versiones actuales, en el mismo orden
	 */
	List<PreguntaVersion> versiones(List<Long> ids) {
		Map<Long, Pregunta> porId = new HashMap<>();
		preguntas.findAllById(ids).forEach(p -> porId.put(p.getId(), p));
		return ids.stream().map(porId::get).filter(Objects::nonNull).map(Pregunta::getVersionActual).toList();
	}

	/**
	 * @param p plantilla
	 * @return autor cuyas preguntas propias valen (solo en las privadas)
	 */
	static Long autorDePreguntas(PlantillaExamen p) {
		return p.getVisibilidad() == Visibilidad.PUBLICA ? null : p.getAutorId();
	}

	// --- Reglas internas ---

	private PlantillaExamen propia(long id) {
		PlantillaExamen p = plantillas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("plantilla", id));
		if (!gestionable(p)) {
			throw ErrorNegocio.noEncontrado("plantilla", id);
		}
		return p;
	}

	private boolean gestionable(PlantillaExamen p) {
		Long usuario = UsuarioActual.idOrNull();
		return usuario != null && (usuario.equals(p.getAutorId()) || UsuarioActual.tieneRol(ADMINISTRADOR)
				|| (p.getEmpresaId() != null && accesoEmpresas.gestiona(usuario, p.getEmpresaId())));
	}

	private void aplicar(PlantillaExamen p, PlantillaPeticion peticion) {
		Visibilidad visibilidad = ServicioExamenOficial.enumerado(Visibilidad.class, peticion.visibilidad(),
				Visibilidad.PRIVADA, "visibilidad");
		// Una plantilla de empresa lo es siempre; para crear una hay que indicar la empresa
		if (p.getEmpresaId() != null) {
			visibilidad = Visibilidad.EMPRESA;
		} else if (visibilidad == Visibilidad.EMPRESA) {
			throw ErrorNegocio.reglaIncumplida("plantilla-sin-empresa", "Indica la empresa a la que pertenece la plantilla.");
		}
		boolean aleatoria = Boolean.TRUE.equals(peticion.aleatoria());
		List<ReglaPeticion> reglas = peticion.reglas() == null ? List.of() : peticion.reglas();
		List<Long> ids = peticion.preguntaIds() == null ? List.of() : peticion.preguntaIds();
		if (aleatoria) {
			if (reglas.isEmpty() || !ids.isEmpty()) {
				throw ErrorNegocio.reglaIncumplida("plantilla-aleatoria",
						"Una plantilla aleatoria lleva reglas y no preguntas fijas.");
			}
			validarReglas(reglas);
			if (reglas.stream().anyMatch(r -> r.personal() != null)) {
				throw ErrorNegocio.reglaIncumplida("regla-personal",
						"Las reglas con tus fallos, dudas o temas flojos no se pueden guardar como plantilla: cambian con lo que respondes.");
			}
		} else {
			if (ids.isEmpty() || !reglas.isEmpty()) {
				throw ErrorNegocio.reglaIncumplida("plantilla-fija", "Una plantilla fija lleva preguntas y no reglas.");
			}
			if (new HashSet<>(ids).size() != ids.size()) {
				throw ErrorNegocio.reglaIncumplida("preguntas-repetidas", "Hay preguntas repetidas.");
			}
			Long autor = visibilidad == Visibilidad.PUBLICA ? null : p.getAutorId();
			Set<Long> utiles = sorteo.utilizables(ids, autor);
			List<Long> malas = ids.stream().filter(id -> !utiles.contains(id)).toList();
			if (!malas.isEmpty()) {
				Map<Long, String> enunciados = sorteo.enunciadosVisibles(malas);
				String cuales = malas.stream()
						.map(id -> enunciados.containsKey(id) ? "«" + enunciados.get(id) + "» (nº " + id + ")" : "nº " + id)
						.collect(java.util.stream.Collectors.joining("; "));
				throw ErrorNegocio.reglaIncumplida("pregunta-no-disponible", (malas.size() == 1 ? "No se puede usar la pregunta "
						: "No se pueden usar estas preguntas: ") + cuales
						+ (visibilidad == Visibilidad.PUBLICA
								? " en una plantilla pública: solo valen preguntas públicas y activas. Quítala o haz privada la plantilla."
								: ". No existe, está retirada o solo tiene sentido en su examen oficial."));
			}
		}
		p.setTitulo(TextoSeguro.exigir(peticion.titulo().strip(), "titulo"));
		p.setDescripcion(TextoSeguro.exigir(Textos.limpiar(peticion.descripcion()), "descripcion"));
		p.setVisibilidad(visibilidad);
		p.setAleatoria(aleatoria);
		p.setDuracionMinutos(peticion.duracionMinutos());
		p.setPuntosAcierto(o(peticion.puntosAcierto(), BigDecimal.ONE));
		p.setPuntosFallo(o(peticion.puntosFallo(), BigDecimal.ZERO));
		p.setPuntosBlanco(o(peticion.puntosBlanco(), BigDecimal.ZERO));
		if (p.getPuntosAcierto().signum() <= 0) {
			throw ErrorNegocio.reglaIncumplida("puntos-acierto", "Los puntos por acierto deben ser mayores que cero.");
		}
		// La clave primaria (plantilla, pregunta) choca si se reordena fila a fila: se vacía antes
		if (p.getId() != null && !p.getPreguntaIds().isEmpty()) {
			p.getPreguntaIds().clear();
			plantillas.saveAndFlush(p);
		}
		p.getPreguntaIds().clear();
		p.getPreguntaIds().addAll(ids);
		p.getReglas().clear();
		for (int n = 0; n < reglas.size(); n++) {
			ReglaPeticion r = reglas.get(n);
			p.getReglas().add(new ReglaPlantilla(p, r.categoriaId(), r.temaId(), r.oposicionId(), r.numPreguntas(), n));
		}
		p.setNumPreguntas(aleatoria ? reglas.stream().mapToInt(ReglaPeticion::numPreguntas).sum() : ids.size());
	}

	/** Preguntas propias del usuario de las que se puede sortear un examen. */
	enum Personal {
		/** Su última respuesta fue un fallo o en blanco. */
		FALLADAS("tus falladas"),
		/** Alguna vez las respondió marcando «Dudo». */
		DUDOSAS("tus dudosas"),
		/** De sus tres temas con menos acierto (con al menos cinco respuestas). */
		FLOJAS("tus temas más flojos");

		private final String nombre;

		Personal(String nombre) {
			this.nombre = nombre;
		}
	}

	/** Respuestas de un tema necesarias para considerarlo entre los más flojos. */
	static final int MINIMO_RESPUESTAS_TEMA = 5;

	private void validarPersonal(ReglaPeticion r, int n) {
		try {
			Personal.valueOf(r.personal());
		} catch (IllegalArgumentException e) {
			throw ErrorNegocio.reglaIncumplida("valor-catalogo-desconocido",
					"La regla " + (n + 1) + " usa FALLADAS, DUDOSAS o FLOJAS.");
		}
		if (r.categoriaId() != null || r.temaId() != null) {
			throw ErrorNegocio.reglaIncumplida("regla-un-ambito",
					"La regla " + (n + 1) + " con tus preguntas solo admite una oposición.");
		}
		if (r.oposicionId() != null && ambito(null, null, r.oposicionId()).isEmpty()) {
			throw ErrorNegocio.reglaIncumplida("ambito-inexistente", "La oposición de la regla " + (n + 1) + " no existe.");
		}
	}

	/**
	 * Preguntas propias del usuario actual que además puede sortear (visibles, sueltas, de test), dentro de
	 * una oposición si se indica. Lee el repaso y las respuestas por SQL.
	 */
	private List<Long> personales(Personal tipo, Long oposicionId, List<Long> elegidas) {
		long usuario = UsuarioActual.id();
		if (tipo == Personal.FLOJAS) {
			List<Long> temas = jdbc.sql("""
					SELECT pt.tema_id FROM respuesta_usuario r
					  JOIN pregunta_version v ON v.id = r.pregunta_version_id
					  JOIN pregunta_tema pt ON pt.pregunta_id = v.pregunta_id
					  JOIN tema t ON t.id = pt.tema_id AND t.eliminado = 0
					 WHERE r.usuario_id = ? AND (? IS NULL OR t.oposicion_id = ?)
					 GROUP BY pt.tema_id HAVING COUNT(*) >= ?
					 ORDER BY AVG(r.acierto), COUNT(*) DESC, pt.tema_id LIMIT 3""")
					.params(usuario, oposicionId, oposicionId, MINIMO_RESPUESTAS_TEMA).query(Long.class).list();
			java.util.LinkedHashSet<Long> ids = new java.util.LinkedHashSet<>();
			temas.forEach(t -> ids.addAll(sorteo.candidatas(null, t, null, elegidas)));
			return new ArrayList<>(ids);
		}
		String sql = tipo == Personal.FALLADAS
				? "SELECT pregunta_id FROM repaso_pregunta WHERE usuario_id = ? AND ultimo_acierto = 0"
				: """
						SELECT DISTINCT v.pregunta_id FROM respuesta_usuario r JOIN pregunta_version v ON v.id = r.pregunta_version_id
						 WHERE r.usuario_id = ? AND r.dudosa = 1""";
		return sorteo.candidatasEntre(jdbc.sql(sql).param(usuario).query(Long.class).list(), oposicionId, elegidas);
	}

	private Optional<String> ambito(Long categoriaId, Long temaId, Long oposicionId) {
		if (categoriaId != null) {
			return nombre("SELECT nombre FROM categoria WHERE id = ? AND eliminado = 0", categoriaId);
		}
		if (temaId != null) {
			return nombre("SELECT t.titulo FROM tema t JOIN oposicion o ON o.id = t.oposicion_id"
					+ " WHERE t.id = ? AND t.eliminado = 0 AND o.eliminado = 0", temaId);
		}
		return nombre("SELECT titulo FROM oposicion WHERE id = ? AND eliminado = 0", oposicionId);
	}

	private Optional<String> nombre(String sql, Long id) {
		return jdbc.sql(sql).param(id).query(String.class).optional();
	}

	private static BigDecimal o(BigDecimal valor, BigDecimal porDefecto) {
		return valor == null ? porDefecto : valor;
	}

	// --- DTO ---

	private static PlantillaResumen resumen(PlantillaExamen p) {
		return new PlantillaResumen(p.getId(), p.getTitulo(), p.getAutorId(), p.getVisibilidad().name(), p.isAleatoria(),
				p.getNumPreguntas(), p.getDuracionMinutos(), Objects.equals(p.getAutorId(), UsuarioActual.idOrNull()));
	}

	private PlantillaDto dto(PlantillaExamen p) {
		List<ReglaDto> reglas = p.getReglas().stream().map(r -> new ReglaDto(r.getCategoriaId(), r.getTemaId(),
				r.getOposicionId(), ambito(r.getCategoriaId(), r.getTemaId(), r.getOposicionId()).orElse(null),
				r.getNumPreguntas(), sorteo.candidatas(r.getCategoriaId(), r.getTemaId(), r.getOposicionId(), List.of()).size()))
				.toList();
		List<PreguntaPlantilla> fijas = List.of();
		if (!p.getPreguntaIds().isEmpty()) {
			Set<Long> utiles = sorteo.utilizables(p.getPreguntaIds(), autorDePreguntas(p));
			Map<Long, PreguntaPlantilla> porId = new HashMap<>();
			jdbc.sql("SELECT p.id, p.tipo_id, v.enunciado FROM pregunta p JOIN pregunta_version v ON v.id = p.version_actual_id"
					+ " WHERE p.id IN (:ids)").param("ids", p.getPreguntaIds())
					.query((rs, n) -> new PreguntaPlantilla(rs.getLong(1),
							rs.getLong(2) == TipoPregunta.DESARROLLO.id() ? "DESARROLLO" : "TEST", rs.getString(3),
							utiles.contains(rs.getLong(1))))
					.list().forEach(x -> porId.put(x.preguntaId(), x));
			fijas = p.getPreguntaIds().stream().map(porId::get).filter(Objects::nonNull).toList();
		}
		return new PlantillaDto(resumen(p), p.getDescripcion(), p.getPuntosAcierto(), p.getPuntosFallo(),
				p.getPuntosBlanco(), reglas, fijas, p.getVersion());
	}
}
