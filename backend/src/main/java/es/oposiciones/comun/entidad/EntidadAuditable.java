package es.oposiciones.comun.entidad;

import java.time.Instant;

import org.hibernate.envers.Audited;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import lombok.Getter;

/**
 * Superclase de toda entidad de negocio: clave primaria, columnas de auditoría y versión.
 *
 * <p>Las columnas {@code creado_por}, {@code fecha_creacion}, {@code modificado_por} y
 * {@code fecha_modificacion} las rellena {@link AuditingEntityListener}; el historial completo
 * lo guarda Envers en la tabla espejo {@code <tabla>_aud}. {@code version} da control de
 * concurrencia optimista y Envers no la audita.</p>
 */
@Getter
@Audited
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class EntidadAuditable {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@CreatedBy
	@Column(name = "creado_por", updatable = false)
	private Long creadoPor;

	@CreatedDate
	@Column(name = "fecha_creacion", nullable = false, updatable = false)
	private Instant fechaCreacion;

	@LastModifiedBy
	@Column(name = "modificado_por")
	private Long modificadoPor;

	@LastModifiedDate
	@Column(name = "fecha_modificacion")
	private Instant fechaModificacion;

	@Version
	@Column(name = "version", nullable = false)
	private Long version;
}
