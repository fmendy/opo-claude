package es.oposiciones.portal;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Categoría de enlaces de interés (una columna del pie de página).
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "categoria_enlace")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CategoriaEnlace extends EntidadAuditable {

	@Column(name = "nombre", nullable = false, length = 100)
	private String nombre;

	@Column(name = "orden", nullable = false)
	private int orden;

	/**
	 * @param nombre nombre
	 * @param orden  orden de presentación
	 */
	public CategoriaEnlace(String nombre, int orden) {
		this.nombre = nombre;
		this.orden = orden;
	}
}
