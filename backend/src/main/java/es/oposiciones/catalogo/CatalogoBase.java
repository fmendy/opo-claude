package es.oposiciones.catalogo;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Columnas comunes de todas las tablas {@code cat_*}: código estable, nombre legible,
 * descripción, orden de presentación y si está activo.
 */
@Getter
@Audited
@MappedSuperclass
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class CatalogoBase extends EntidadAuditable {

	@Column(name = "codigo", nullable = false, length = 40)
	private String codigo;

	@Column(name = "nombre", nullable = false, length = 100)
	private String nombre;

	@Column(name = "descripcion")
	private String descripcion;

	@Column(name = "orden", nullable = false)
	private int orden;

	@Column(name = "activo", nullable = false)
	private boolean activo;
}
