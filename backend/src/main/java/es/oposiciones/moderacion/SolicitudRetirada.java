package es.oposiciones.moderacion;

import java.time.Instant;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.moderacion.CatalogosModeracion.EstadoSolicitud;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Solicitud de retirada de una pregunta por derechos de autor (plan §6), enviada desde un
 * formulario público. Queda en el historial: la decisión debe poder justificarse.
 */
@Getter
@Entity
@Audited
@Table(name = "solicitud_retirada")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SolicitudRetirada extends EntidadAuditable {

	/** Quién la pide respecto a la obra. */
	public enum Relacion {
		/** Titular de los derechos. */
		TITULAR,
		/** Representa al titular (editorial, agencia, abogado...). */
		REPRESENTANTE
	}

	@Column(name = "pregunta_id", nullable = false, updatable = false)
	private Long preguntaId;

	@Column(name = "nombre", nullable = false, length = 200, updatable = false)
	private String nombre;

	@Column(name = "email", nullable = false, length = 254, updatable = false)
	private String email;

	@Enumerated(EnumType.STRING)
	@Column(name = "relacion", nullable = false, length = 20, updatable = false)
	private Relacion relacion;

	@Column(name = "obra", nullable = false, length = 500, updatable = false)
	private String obra;

	@Column(name = "descripcion", nullable = false, columnDefinition = "text", updatable = false)
	private String descripcion;

	@Column(name = "estado_id", nullable = false)
	private EstadoSolicitud estado = EstadoSolicitud.PENDIENTE;

	@Column(name = "nota_resolucion", length = 1000)
	private String notaResolucion;

	@Column(name = "resuelta_por")
	private Long resueltaPor;

	@Column(name = "fecha_resolucion")
	private Instant fechaResolucion;

	/**
	 * @param preguntaId  pregunta
	 * @param nombre      nombre de quien la pide
	 * @param email       email de contacto
	 * @param relacion    titular o representante
	 * @param obra        obra protegida
	 * @param descripcion explicación
	 */
	public SolicitudRetirada(Long preguntaId, String nombre, String email, Relacion relacion, String obra, String descripcion) {
		this.preguntaId = preguntaId;
		this.nombre = nombre;
		this.email = email;
		this.relacion = relacion;
		this.obra = obra;
		this.descripcion = descripcion;
	}

	/**
	 * @param nuevo   ACEPTADA o RECHAZADA
	 * @param nota    motivo
	 * @param admin   administrador
	 * @param ahora   instante
	 */
	public void resolver(EstadoSolicitud nuevo, String nota, long admin, Instant ahora) {
		this.estado = nuevo;
		this.notaResolucion = nota;
		this.resueltaPor = admin;
		this.fechaResolucion = ahora;
	}
}
