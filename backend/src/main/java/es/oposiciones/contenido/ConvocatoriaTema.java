package es.oposiciones.contenido;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.oposicion.Convocatoria;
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
 * Tema incluido en una convocatoria, con el número que tiene en ella.
 */
@Getter
@Entity
@Audited
@Table(name = "convocatoria_tema")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConvocatoriaTema extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "convocatoria_id", nullable = false, updatable = false)
	private Convocatoria convocatoria;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "tema_id", nullable = false, updatable = false)
	private Tema tema;

	@Column(name = "numero_orden", nullable = false)
	private int numeroOrden;

	/**
	 * @param convocatoria convocatoria
	 * @param tema         tema del temario base
	 * @param numeroOrden  número del tema en la convocatoria
	 */
	public ConvocatoriaTema(Convocatoria convocatoria, Tema tema, int numeroOrden) {
		this.convocatoria = convocatoria;
		this.tema = tema;
		this.numeroOrden = numeroOrden;
	}
}
