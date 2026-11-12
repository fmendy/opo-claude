package es.oposiciones.usuario;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;

import es.oposiciones.catalogo.CodigoEstadoUsuario;
import es.oposiciones.catalogo.EstadoUsuario;
import es.oposiciones.catalogo.Rol;
import es.oposiciones.comun.entidad.EntidadAuditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Usuario registrado. Se identifica por {@code telegram_chat_id} (acceso por Telegram) o,
 * cuando se active, por email. Puede acumular varios roles.
 *
 * <p>{@code hash_password} y {@code ultimo_acceso} no se auditan: no se guarda historial de
 * credenciales ni se genera una revisión en cada acceso.</p>
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "usuario")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Usuario extends EntidadAuditable {

	@Column(name = "nick", nullable = false, length = 40)
	private String nick;

	@Column(name = "email")
	private String email;

	@Column(name = "alias_telegram", length = 64)
	private String aliasTelegram;

	@Column(name = "telegram_chat_id")
	private Long telegramChatId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "estado_id", nullable = false)
	private EstadoUsuario estado;

	@NotAudited
	@Column(name = "hash_password")
	private String hashPassword;

	@Column(name = "email_verificado", nullable = false)
	private boolean emailVerificado;

	@NotAudited
	@Column(name = "ultimo_acceso")
	private Instant ultimoAcceso;

	@ManyToMany(fetch = FetchType.EAGER)
	@JoinTable(name = "usuario_rol", joinColumns = @JoinColumn(name = "usuario_id"),
			inverseJoinColumns = @JoinColumn(name = "rol_id"))
	private Set<Rol> roles = new HashSet<>();

	/**
	 * @param nick   nick único
	 * @param estado estado inicial
	 */
	public Usuario(String nick, EstadoUsuario estado) {
		this.nick = nick;
		this.estado = estado;
	}

	/**
	 * @return si la cuenta puede iniciar sesión
	 */
	public boolean estaActivo() {
		return estado.getId() == CodigoEstadoUsuario.ACTIVO.id();
	}

	/**
	 * @return códigos de los roles del usuario, ordenados
	 */
	public Set<String> codigosRol() {
		Set<String> codigos = new java.util.TreeSet<>();
		roles.forEach(r -> codigos.add(r.getCodigo()));
		return codigos;
	}
}
