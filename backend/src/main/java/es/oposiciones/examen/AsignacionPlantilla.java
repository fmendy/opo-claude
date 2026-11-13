package es.oposiciones.examen;

import java.time.Instant;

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
 * Plantilla de examen asignada a un grupo de una empresa con un plazo (tabla
 * {@code grupo_plantilla_examen}). Mientras está abierta, los alumnos del grupo pueden hacerla
 * aunque sea una plantilla privada de la empresa.
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "grupo_plantilla_examen")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AsignacionPlantilla extends EntidadAuditable {

	@Column(name = "grupo_id", nullable = false, updatable = false)
	private Long grupoId;

	@Column(name = "plantilla_id", nullable = false, updatable = false)
	private Long plantillaId;

	@Column(name = "fecha_apertura")
	private Instant fechaApertura;

	@Column(name = "fecha_cierre")
	private Instant fechaCierre;

	/**
	 * @param grupoId     grupo
	 * @param plantillaId plantilla
	 */
	public AsignacionPlantilla(Long grupoId, Long plantillaId) {
		this.grupoId = grupoId;
		this.plantillaId = plantillaId;
	}

	/**
	 * @param ahora instante
	 * @return si los alumnos pueden hacerla ahora
	 */
	public boolean abierta(Instant ahora) {
		return (fechaApertura == null || !fechaApertura.isAfter(ahora)) && (fechaCierre == null || fechaCierre.isAfter(ahora));
	}
}
