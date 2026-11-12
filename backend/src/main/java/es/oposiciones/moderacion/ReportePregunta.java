package es.oposiciones.moderacion;

import java.time.Instant;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.moderacion.CatalogosModeracion.EstadoReporte;
import es.oposiciones.moderacion.CatalogosModeracion.MotivoReporte;
import es.oposiciones.moderacion.CatalogosModeracion.ResolucionReporte;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Reporte de un usuario registrado sobre una pregunta (uno por usuario y pregunta). Guarda
 * la versión que vio, para que el administrador sepa qué contenido se reportó.
 */
@Getter
@Entity
@Audited
@Table(name = "reporte_pregunta")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReportePregunta extends EntidadAuditable {

	@Column(name = "pregunta_id", nullable = false, updatable = false)
	private Long preguntaId;

	@Column(name = "pregunta_version_id", nullable = false, updatable = false)
	private Long preguntaVersionId;

	@Column(name = "usuario_id")
	private Long usuarioId;

	@Column(name = "motivo_id", nullable = false, updatable = false)
	private MotivoReporte motivo;

	@Column(name = "comentario", updatable = false)
	private String comentario;

	@Column(name = "estado_id", nullable = false)
	private EstadoReporte estado;

	@Column(name = "resolucion_id")
	private ResolucionReporte resolucion;

	@Column(name = "nota_resolucion")
	private String notaResolucion;

	@Column(name = "resuelto_por")
	private Long resueltoPor;

	@Column(name = "fecha_resolucion")
	private Instant fechaResolucion;

	/**
	 * @param preguntaId        pregunta
	 * @param preguntaVersionId versión que vio el usuario
	 * @param usuarioId         quien reporta
	 * @param motivo            motivo
	 * @param comentario        explicación opcional
	 */
	public ReportePregunta(Long preguntaId, Long preguntaVersionId, Long usuarioId, MotivoReporte motivo,
			String comentario) {
		this.preguntaId = preguntaId;
		this.preguntaVersionId = preguntaVersionId;
		this.usuarioId = usuarioId;
		this.motivo = motivo;
		this.comentario = comentario;
		this.estado = EstadoReporte.ABIERTO;
	}

	/** La pregunta ha llegado al umbral y pasa a revisión. */
	void pasarARevision() {
		if (estado == EstadoReporte.ABIERTO) {
			estado = EstadoReporte.EN_REVISION;
		}
	}

	/**
	 * @param resolucion cómo se resuelve
	 * @param nota       nota del administrador
	 * @param admin      administrador
	 * @param fecha      instante
	 */
	void resolver(ResolucionReporte resolucion, String nota, Long admin, Instant fecha) {
		this.estado = EstadoReporte.RESUELTO;
		this.resolucion = resolucion;
		this.notaResolucion = nota;
		this.resueltoPor = admin;
		this.fechaResolucion = fecha;
	}
}
