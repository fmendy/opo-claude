package es.oposiciones.auditoria;

import java.time.LocalDateTime;

import org.hibernate.envers.RevisionEntity;
import org.hibernate.envers.RevisionNumber;
import org.hibernate.envers.RevisionTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Cabecera de una revisión de auditoría de Envers: quién, cuándo, desde qué IP, por qué
 * canal y, opcionalmente, por qué motivo. Cada fila de las tablas {@code _aud} apunta a una.
 *
 * <p>{@code fecha} se guarda en UTC (la JVM corre en UTC).</p>
 */
@Getter
@Setter
@Entity
@Table(name = "revision_auditoria")
@RevisionEntity(ListenerRevisionAuditoria.class)
public class RevisionAuditoria {

	@Id
	@RevisionNumber
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@RevisionTimestamp
	@Column(name = "fecha", nullable = false)
	private LocalDateTime fecha;

	@Column(name = "usuario_id", nullable = false)
	private Long usuarioId;

	@Column(name = "ip", length = 45)
	private String ip;

	@Column(name = "origen_cambio_id", nullable = false)
	private Long origenCambioId;

	@Column(name = "motivo", length = 500)
	private String motivo;
}
