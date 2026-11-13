package es.oposiciones.examen;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.pregunta.Pregunta;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Pregunta de un examen oficial, en su posición. Una pregunta puede haber salido en varios
 * exámenes.
 */
@Getter
@Entity
@Audited
@Table(name = "examen_oficial_pregunta")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PreguntaExamenOficial extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "examen_oficial_id", nullable = false, updatable = false)
	private ExamenOficial examen;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pregunta_id", nullable = false)
	private Pregunta pregunta;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "supuesto_id")
	private SeccionExamen seccion;

	@Column(name = "numero_orden", nullable = false)
	private int numeroOrden;

	@Column(name = "numero_original", length = 20)
	private String numeroOriginal;

	/**
	 * @param examen         examen
	 * @param pregunta       pregunta
	 * @param seccion        sección (o {@code null})
	 * @param numeroOrden    posición
	 * @param numeroOriginal número en el cuestionario oficial
	 */
	public PreguntaExamenOficial(ExamenOficial examen, Pregunta pregunta, SeccionExamen seccion, int numeroOrden,
			String numeroOriginal) {
		this.examen = examen;
		this.pregunta = pregunta;
		this.seccion = seccion;
		this.numeroOrden = numeroOrden;
		this.numeroOriginal = numeroOriginal;
	}
}
