package es.oposiciones.examen;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Plantilla de examen creada por un usuario (plan §7.2): o una lista fija de preguntas, o
 * reglas («N preguntas de este tema») que se sortean de nuevo en cada intento.
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "plantilla_examen")
@SQLDelete(sql = "UPDATE plantilla_examen SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlantillaExamen extends EntidadBorrable implements ConfiguracionPuntuacion {

	@Column(name = "autor_id", nullable = false, updatable = false)
	private Long autorId;

	@Column(name = "empresa_id")
	private Long empresaId;

	@Column(name = "visibilidad_id", nullable = false)
	private Visibilidad visibilidad;

	@Column(name = "titulo", nullable = false, length = 300)
	private String titulo;

	@Column(name = "descripcion", columnDefinition = "text")
	private String descripcion;

	@Column(name = "aleatoria", nullable = false)
	private boolean aleatoria;

	@Column(name = "num_preguntas", nullable = false)
	private int numPreguntas;

	@Column(name = "duracion_minutos")
	private Integer duracionMinutos;

	@Column(name = "puntos_acierto", nullable = false, precision = 8, scale = 4)
	private BigDecimal puntosAcierto;

	@Column(name = "puntos_fallo", nullable = false, precision = 8, scale = 4)
	private BigDecimal puntosFallo;

	@Column(name = "puntos_blanco", nullable = false, precision = 8, scale = 4)
	private BigDecimal puntosBlanco;

	/** Preguntas fijas, en orden (solo si no es aleatoria). */
	@ElementCollection
	@CollectionTable(name = "plantilla_examen_pregunta", joinColumns = @JoinColumn(name = "plantilla_id"))
	@OrderColumn(name = "orden")
	@Column(name = "pregunta_id", nullable = false)
	private List<Long> preguntaIds = new ArrayList<>();

	/** Reglas del sorteo (solo si es aleatoria). */
	@OrderBy("orden ASC")
	@OneToMany(mappedBy = "plantilla", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<ReglaPlantilla> reglas = new ArrayList<>();

	/**
	 * @param autorId autor
	 */
	public PlantillaExamen(Long autorId) {
		this.autorId = autorId;
	}
}
