package es.oposiciones.portal;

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
import lombok.Setter;

/**
 * Enlace de interés del pie de página (BOE, INAP, recursos...).
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "enlace_interes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EnlaceInteres extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "categoria_id", nullable = false)
	private CategoriaEnlace categoria;

	@Column(name = "titulo", nullable = false, length = 200)
	private String titulo;

	@Column(name = "url", nullable = false, length = 500)
	private String url;

	@Column(name = "descripcion", length = 500)
	private String descripcion;

	@Column(name = "orden", nullable = false)
	private int orden;

	@Column(name = "activo", nullable = false)
	private boolean activo = true;

	/**
	 * @param categoria categoría
	 * @param titulo    texto del enlace
	 * @param url       dirección
	 */
	public EnlaceInteres(CategoriaEnlace categoria, String titulo, String url) {
		this.categoria = categoria;
		this.titulo = titulo;
		this.url = url;
	}
}
