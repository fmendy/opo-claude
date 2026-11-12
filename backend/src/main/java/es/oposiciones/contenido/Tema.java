package es.oposiciones.contenido;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
import es.oposiciones.oposicion.Oposicion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Tema del temario base de una oposición. Cada convocatoria lo incluye con su propia
 * numeración ({@link ConvocatoriaTema}); las preguntas se relacionan con temas y de ahí se
 * deduce su oposición.
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "tema")
@SQLDelete(sql = "UPDATE tema SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tema extends EntidadBorrable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "oposicion_id", nullable = false, updatable = false)
	private Oposicion oposicion;

	@Column(name = "titulo", nullable = false, length = 300)
	private String titulo;

	@Column(name = "descripcion", columnDefinition = "text")
	private String descripcion;

	@Column(name = "orden", nullable = false)
	private int orden;

	/**
	 * @param oposicion oposición del temario
	 * @param titulo    título
	 */
	public Tema(Oposicion oposicion, String titulo) {
		this.oposicion = oposicion;
		this.titulo = titulo;
	}
}
