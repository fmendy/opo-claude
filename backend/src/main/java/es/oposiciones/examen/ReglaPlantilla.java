package es.oposiciones.examen;

import org.hibernate.envers.Audited;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Regla de una plantilla aleatoria ({@code plantilla_examen_regla}): cuántas preguntas sortear
 * de una categoría, un tema o una oposición (exactamente uno de los tres).
 */
@Getter
@Entity
@Audited
@Table(name = "plantilla_examen_regla")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReglaPlantilla {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "plantilla_id", nullable = false, updatable = false)
	private PlantillaExamen plantilla;

	@Column(name = "categoria_id")
	private Long categoriaId;

	@Column(name = "tema_id")
	private Long temaId;

	@Column(name = "oposicion_id")
	private Long oposicionId;

	@Column(name = "num_preguntas", nullable = false)
	private int numPreguntas;

	@Column(name = "orden", nullable = false)
	private int orden;

	/**
	 * @param plantilla    plantilla
	 * @param categoriaId  categoría
	 * @param temaId       tema
	 * @param oposicionId  oposición
	 * @param numPreguntas preguntas a sortear
	 * @param orden        posición
	 */
	public ReglaPlantilla(PlantillaExamen plantilla, Long categoriaId, Long temaId, Long oposicionId, int numPreguntas,
			int orden) {
		this.plantilla = plantilla;
		this.categoriaId = categoriaId;
		this.temaId = temaId;
		this.oposicionId = oposicionId;
		this.numPreguntas = numPreguntas;
		this.orden = orden;
	}
}
