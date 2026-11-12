package es.oposiciones.usuario.acceso;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Token de un solo uso: enlace de acceso (10 min) o vinculación con Telegram (5 min).
 * Solo se guarda el SHA-256 del token. Tabla técnica sin historial Envers.
 */
@Getter
@Entity
@Table(name = "token_acceso")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TokenAcceso {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "usuario_id")
	private Long usuarioId;

	@Column(name = "tipo_id", nullable = false)
	private Long tipoId;

	@Column(name = "hash_token", nullable = false, length = 64, columnDefinition = "char(64)")
	private String hashToken;

	@Column(name = "fecha_expiracion", nullable = false)
	private Instant fechaExpiracion;

	@Column(name = "usado", nullable = false)
	private boolean usado;

	@Column(name = "fecha_uso")
	private Instant fechaUso;

	@Column(name = "fecha_confirmacion")
	private Instant fechaConfirmacion;

	@Column(name = "ip_origen", length = 45)
	private String ipOrigen;

	@Column(name = "fecha_creacion", nullable = false, updatable = false)
	private Instant fechaCreacion;

	/**
	 * @param usuarioId       usuario al que da acceso
	 * @param tipo            tipo de token
	 * @param hashToken       SHA-256 del token
	 * @param fechaExpiracion caducidad
	 * @param ipOrigen        IP que lo solicitó
	 */
	public TokenAcceso(Long usuarioId, TipoToken tipo, String hashToken, Instant fechaExpiracion, String ipOrigen) {
		this.usuarioId = usuarioId;
		this.tipoId = tipo.id();
		this.hashToken = hashToken;
		this.fechaExpiracion = fechaExpiracion;
		this.ipOrigen = ipOrigen;
	}

	/**
	 * Vinculación de Telegram: el usuario ha abierto el bot con este token.
	 *
	 * @param usuario usuario del chat
	 */
	void vincular(Long usuario) {
		this.usuarioId = usuario;
	}

	/**
	 * Vinculación de Telegram: el usuario ha confirmado en el bot que es él quien entra.
	 *
	 * @param ahora instante
	 */
	void confirmar(Instant ahora) {
		this.fechaConfirmacion = ahora;
	}

	@PrePersist
	void alCrear() {
		fechaCreacion = Instant.now();
	}
}
