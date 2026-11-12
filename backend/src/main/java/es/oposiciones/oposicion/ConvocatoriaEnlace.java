package es.oposiciones.oposicion;

import org.hibernate.envers.Audited;

import es.oposiciones.catalogo.TipoEnlace;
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
 * Enlace de interés de una convocatoria. Parte del agregado {@link Convocatoria}.
 */
@Getter
@Entity
@Audited
@Table(name = "convocatoria_enlace")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConvocatoriaEnlace extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "convocatoria_id", nullable = false, updatable = false)
	private Convocatoria convocatoria;

	@Column(name = "titulo", nullable = false, length = 200)
	private String titulo;

	@Column(name = "url", nullable = false, length = 500)
	private String url;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "tipo_enlace_id", nullable = false)
	private TipoEnlace tipo;

	@Column(name = "orden", nullable = false)
	private int orden;

	/**
	 * @param convocatoria convocatoria propietaria
	 * @param titulo       texto del enlace
	 * @param url          dirección
	 * @param tipo         tipo de enlace
	 * @param orden        posición
	 */
	public ConvocatoriaEnlace(Convocatoria convocatoria, String titulo, String url, TipoEnlace tipo, int orden) {
		this.convocatoria = convocatoria;
		this.titulo = titulo;
		this.url = url;
		this.tipo = tipo;
		this.orden = orden;
	}
}
