package es.oposiciones.oposicion;

import java.util.HashSet;
import java.util.Set;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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

	/** Temas del temario base de la oposición que cubren este tema del programa (ids de {@code tema}). */
	@ElementCollection
	@CollectionTable(name = "convocatoria_programa_tema", joinColumns = @JoinColumn(name = "convocatoria_programa_id"))
	@Column(name = "tema_id", nullable = false)
	private Set<Long> temaIds = new HashSet<>();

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

	/**
	 * @param temaIds temas del temario base que cubren este tema
	 */
	public void setTemaIds(Set<Long> temaIds) {
		this.temaIds.clear();
		this.temaIds.addAll(temaIds);
	}
}
