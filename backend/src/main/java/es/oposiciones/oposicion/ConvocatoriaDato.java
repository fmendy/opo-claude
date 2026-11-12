package es.oposiciones.oposicion;

import org.hibernate.envers.Audited;

import es.oposiciones.catalogo.TipoDatoConvocatoria;
import es.oposiciones.comun.entidad.EntidadAuditable;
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
 * Dato de interés de una convocatoria que cambia cada año. Parte del agregado {@link Convocatoria}.
 */
@Getter
@Entity
@Audited
@Table(name = "convocatoria_dato")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConvocatoriaDato extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "convocatoria_id", nullable = false, updatable = false)
	private Convocatoria convocatoria;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "tipo_dato_id", nullable = false)
	private TipoDatoConvocatoria tipo;

	@Column(name = "valor", nullable = false, columnDefinition = "text")
	private String valor;

	@Column(name = "orden", nullable = false)
	private int orden;

	/**
	 * @param convocatoria convocatoria propietaria
	 * @param tipo         tipo de dato
	 * @param valor        valor
	 * @param orden        posición
	 */
	public ConvocatoriaDato(Convocatoria convocatoria, TipoDatoConvocatoria tipo, String valor, int orden) {
		this.convocatoria = convocatoria;
		this.tipo = tipo;
		this.valor = valor;
		this.orden = orden;
	}
}
