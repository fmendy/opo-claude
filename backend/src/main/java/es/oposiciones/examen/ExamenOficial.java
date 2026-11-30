package es.oposiciones.examen;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
import es.oposiciones.examen.CatalogosExamen.TipoExamen;
import es.oposiciones.oposicion.Convocatoria;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Examen oficial de una convocatoria (plan §7.2): reproduce su configuración real. Sus
 * secciones ({@link SeccionExamen}: partes y supuestos) y sus preguntas forman parte de él.
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "examen_oficial")
@SQLDelete(sql = "UPDATE examen_oficial SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExamenOficial extends EntidadBorrable implements ConfiguracionPuntuacion {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "convocatoria_id", nullable = false, updatable = false)
	private Convocatoria convocatoria;

	@Column(name = "titulo", nullable = false, length = 300)
	private String titulo;

	@Column(name = "descripcion", columnDefinition = "text")
	private String descripcion;

	@Column(name = "tipo_examen_id", nullable = false)
	private TipoExamen tipo;

	@Column(name = "fecha")
	private LocalDate fecha;

	@Column(name = "duracion_minutos")
	private Integer duracionMinutos;

	@Column(name = "puntos_acierto", nullable = false, precision = 8, scale = 4)
	private BigDecimal puntosAcierto;

	@Column(name = "puntos_fallo", nullable = false, precision = 8, scale = 4)
	private BigDecimal puntosFallo;

	@Column(name = "puntos_blanco", nullable = false, precision = 8, scale = 4)
	private BigDecimal puntosBlanco;

	/** Nota mínima publicada para superar el ejercicio; {@code null}: no publicada. */
	@Column(name = "nota_minima", precision = 8, scale = 4)
	private BigDecimal notaMinima;

	@Column(name = "supuestos_a_resolver")
	private Integer supuestosAResolver;

	@Column(name = "barajar_opciones", nullable = false)
	private boolean barajarOpciones;

	@Column(name = "enlace_cuestionario", length = 500)
	private String enlaceCuestionario;

	@Column(name = "enlace_plantilla", length = 500)
	private String enlacePlantilla;

	@Column(name = "publicado", nullable = false)
	private boolean publicado;

	@OrderBy("numero ASC")
	@OneToMany(mappedBy = "examen", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<SeccionExamen> secciones = new ArrayList<>();

	@OrderBy("numeroOrden ASC")
	@OneToMany(mappedBy = "examen", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<PreguntaExamenOficial> preguntas = new ArrayList<>();

	/**
	 * @param convocatoria convocatoria
	 * @param titulo       título
	 */
	public ExamenOficial(Convocatoria convocatoria, String titulo) {
		this.convocatoria = convocatoria;
		this.titulo = titulo;
	}
}
