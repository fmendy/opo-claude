package es.oposiciones.portal;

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
 * Aviso general de la administración («Mantenimiento del servidor el día X»), visible para todos
 * entre {@link #fechaInicio} (incluida) y {@link #fechaFin} (excluida).
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "aviso_general")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AvisoGeneral extends EntidadAuditable {

	@Column(name = "texto", nullable = false, length = 500)
	private String texto;

	@Column(name = "importante", nullable = false)
	private boolean importante;

	@Column(name = "fecha_inicio", nullable = false)
	private Instant fechaInicio;

	@Column(name = "fecha_fin", nullable = false)
	private Instant fechaFin;

	/**
	 * @param texto       texto
	 * @param fechaInicio desde cuándo se muestra
	 * @param fechaFin    hasta cuándo
	 */
	public AvisoGeneral(String texto, Instant fechaInicio, Instant fechaFin) {
		this.texto = texto;
		this.fechaInicio = fechaInicio;
		this.fechaFin = fechaFin;
	}
}
