package es.oposiciones.comun.entidad;

import java.time.Instant;
import java.util.Objects;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.error.ErrorNegocio;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;

/**
 * Entidad auditada con borrado lógico ({@code eliminado}, {@code fecha_eliminacion}).
 *
 * <p>Cada entidad concreta declara su {@code @SQLDelete} (con el nombre de su tabla) y
 * {@code @SQLRestriction("eliminado = 0")}, y el servicio llama a {@link #marcarEliminada}
 * antes de {@code delete} para que Envers guarde el estado final en la revisión de baja.</p>
 */
@Getter
@Audited
@MappedSuperclass
public abstract class EntidadBorrable extends EntidadAuditable {

	@Column(name = "eliminado", nullable = false)
	private boolean eliminado;

	@Column(name = "fecha_eliminacion")
	private Instant fechaEliminacion;

	/**
	 * @param ahora instante del borrado
	 */
	public void marcarEliminada(Instant ahora) {
		this.eliminado = true;
		this.fechaEliminacion = ahora;
	}

	/**
	 * Comprueba la concurrencia optimista con la versión que leyó el cliente.
	 *
	 * @param version versión leída; obligatoria
	 */
	public void comprobarVersion(Long version) {
		if (version == null) {
			throw ErrorNegocio.reglaIncumplida("version-obligatoria",
					"Indica la versión que has leído para modificar el registro.");
		}
		if (!Objects.equals(getVersion(), version)) {
			throw ErrorNegocio.versionObsoleta();
		}
	}
}
