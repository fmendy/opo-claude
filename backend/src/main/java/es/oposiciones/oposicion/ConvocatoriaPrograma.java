package es.oposiciones.oposicion;

import org.hibernate.envers.Audited;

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
 * Tema del programa oficial de una convocatoria, con su bloque, número y título tal como se
 * publican. Parte del agregado {@link Convocatoria}; no sustituye al temario numerado
 * ({@code convocatoria_tema}), que enlaza con el temario base.
 */
@Getter
@Entity
@Audited
@Table(name = "convocatoria_programa")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConvocatoriaPrograma extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "convocatoria_id", nullable = false, updatable = false)
	private Convocatoria convocatoria;

	@Column(name = "bloque", length = 300)
	private String bloque;

	@Column(name = "numero", nullable = false, length = 20)
	private String numero;

	@Column(name = "titulo", nullable = false, columnDefinition = "text")
	private String titulo;

	@Column(name = "orden", nullable = false)
	private int orden;

	/**
	 * @param convocatoria convocatoria propietaria
	 * @param bloque       bloque del programa (o {@code null})
	 * @param numero       número del tema en el programa
	 * @param titulo       título oficial
	 * @param orden        posición
	 */
	public ConvocatoriaPrograma(Convocatoria convocatoria, String bloque, String numero, String titulo, int orden) {
		this.convocatoria = convocatoria;
		this.bloque = bloque;
		this.numero = numero;
		this.titulo = titulo;
		this.orden = orden;
	}
}
