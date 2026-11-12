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
 * Token de refresco rotatorio. Cada uso lo revoca y emite otro del mismo
 * {@code dispositivo}; si se presenta uno ya revocado se revoca todo el dispositivo.
 * Tabla técnica sin historial Envers.
 */
@Getter
@Entity
@Table(name = "token_refresco")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TokenRefresco {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "usuario_id", nullable = false)
	private Long usuarioId;

	@Column(name = "hash_token", nullable = false, length = 64, columnDefinition = "char(64)")
	private String hashToken;

	@Column(name = "dispositivo", nullable = false, length = 36, columnDefinition = "char(36)")
	private String dispositivo;

	@Column(name = "agente_usuario")
	private String agenteUsuario;

	@Column(name = "fecha_expiracion", nullable = false)
	private Instant fechaExpiracion;

	@Column(name = "revocado", nullable = false)
	private boolean revocado;

	@Column(name = "fecha_creacion", nullable = false, updatable = false)
	private Instant fechaCreacion;

	/**
	 * @param usuarioId       propietario
	 * @param hashToken       SHA-256 del token
	 * @param dispositivo     identificador del dispositivo o sesión
	 * @param agenteUsuario   User-Agent informativo
	 * @param fechaExpiracion caducidad
	 */
	public TokenRefresco(Long usuarioId, String hashToken, String dispositivo, String agenteUsuario,
			Instant fechaExpiracion) {
		this.usuarioId = usuarioId;
		this.hashToken = hashToken;
		this.dispositivo = dispositivo;
		this.agenteUsuario = agenteUsuario;
		this.fechaExpiracion = fechaExpiracion;
	}

	@PrePersist
	void alCrear() {
		fechaCreacion = Instant.now();
	}
}
