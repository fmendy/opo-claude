package es.oposiciones.examen;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import es.oposiciones.examen.CatalogosExamen.EstadoIntento;
import es.oposiciones.examen.CatalogosExamen.ModoExamen;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Intento de un usuario registrado (plan §7.2). Al empezar se copian la configuración del
 * examen y la versión de cada pregunta con el orden de sus opciones, así que cambiar el
 * examen después no altera los intentos ya empezados. Sin historial Envers (ver README).
 */
@Getter
@Setter
@Entity
@Table(name = "intento_examen")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IntentoExamen implements ConfiguracionPuntuacion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "usuario_id", updatable = false)
	private Long usuarioId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "examen_oficial_id", updatable = false)
	private ExamenOficial examenOficial;

	@Column(name = "plantilla_id", updatable = false)
	private Long plantillaId;

	@Column(name = "titulo", nullable = false, length = 300, updatable = false)
	private String titulo;

	@Column(name = "modo_id", nullable = false, updatable = false)
	private ModoExamen modo;

	@Column(name = "estado_id", nullable = false)
	private EstadoIntento estado;

	@Column(name = "fecha_inicio", nullable = false, updatable = false)
	private Instant fechaInicio;

	@Column(name = "fecha_limite", updatable = false)
	private Instant fechaLimite;

	@Column(name = "fecha_fin")
	private Instant fechaFin;

	@Column(name = "duracion_minutos", updatable = false)
	private Integer duracionMinutos;

	@Column(name = "puntos_acierto", nullable = false, precision = 8, scale = 4, updatable = false)
	private BigDecimal puntosAcierto;

	@Column(name = "puntos_fallo", nullable = false, precision = 8, scale = 4, updatable = false)
	private BigDecimal puntosFallo;

	@Column(name = "puntos_blanco", nullable = false, precision = 8, scale = 4, updatable = false)
	private BigDecimal puntosBlanco;

	@Column(name = "supuestos_a_resolver", updatable = false)
	private Integer supuestosAResolver;

	@Column(name = "supuestos_elegidos", length = 200)
	private String supuestosElegidos;

	@Column(name = "aciertos")
	private Integer aciertos;

	@Column(name = "fallos")
	private Integer fallos;

	@Column(name = "blancos")
	private Integer blancos;

	@Column(name = "nota", precision = 10, scale = 4)
	private BigDecimal nota;

	@Column(name = "nota_maxima", precision = 10, scale = 4)
	private BigDecimal notaMaxima;

	@Column(name = "tiempo_usado_seg")
	private Integer tiempoUsadoSeg;

	@Column(name = "clave_idempotencia", length = 100)
	private String claveIdempotencia;

	@Version
	@Column(name = "version", nullable = false)
	private Long version;

	@OrderBy("orden ASC")
	@OneToMany(mappedBy = "intento", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<IntentoPregunta> preguntas = new ArrayList<>();

	/**
	 * Copia la configuración de puntuación y tiempo del examen.
	 *
	 * @param usuarioId usuario
	 * @param examen    examen oficial
	 * @param modo      estudio o simulacro
	 * @param ahora     inicio
	 */
	public IntentoExamen(Long usuarioId, ExamenOficial examen, ModoExamen modo, Instant ahora) {
		this(usuarioId, examen.getTitulo(), null, modo, ahora, examen.getDuracionMinutos(), examen);
		this.examenOficial = examen;
		this.supuestosAResolver = examen.getSupuestosAResolver();
	}

	/**
	 * Intento de una plantilla o de un examen aleatorio (sin secciones).
	 *
	 * @param usuarioId       usuario
	 * @param titulo          título
	 * @param plantillaId     plantilla ({@code null} = aleatorio sin guardar)
	 * @param modo            estudio o simulacro
	 * @param ahora           inicio
	 * @param duracionMinutos tiempo del simulacro
	 * @param puntuacion      puntos que se copian
	 */
	public IntentoExamen(Long usuarioId, String titulo, Long plantillaId, ModoExamen modo, Instant ahora,
			Integer duracionMinutos, ConfiguracionPuntuacion puntuacion) {
		this.usuarioId = usuarioId;
		this.titulo = titulo;
		this.plantillaId = plantillaId;
		this.modo = modo;
		this.estado = EstadoIntento.EN_CURSO;
		this.fechaInicio = ahora;
		this.duracionMinutos = duracionMinutos;
		if (modo == ModoExamen.SIMULACRO && duracionMinutos != null) {
			this.fechaLimite = ahora.plusSeconds(duracionMinutos * 60L);
		}
		this.puntosAcierto = puntuacion.getPuntosAcierto();
		this.puntosFallo = puntuacion.getPuntosFallo();
		this.puntosBlanco = puntuacion.getPuntosBlanco();
	}

	/**
	 * @return ids de las secciones optativas elegidas
	 */
	public Set<Long> elegidos() {
		if (supuestosElegidos == null || supuestosElegidos.isBlank()) {
			return new LinkedHashSet<>();
		}
		return Arrays.stream(supuestosElegidos.split(",")).map(Long::valueOf)
				.collect(Collectors.toCollection(LinkedHashSet::new));
	}

	/**
	 * @param ids secciones optativas elegidas
	 */
	public void elegir(Set<Long> ids) {
		this.supuestosElegidos = ids.isEmpty() ? null
				: ids.stream().map(String::valueOf).collect(Collectors.joining(","));
	}
}
