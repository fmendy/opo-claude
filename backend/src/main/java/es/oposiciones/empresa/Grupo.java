package es.oposiciones.empresa;

import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Grupo de alumnos de una empresa. Sus miembros entran aceptando una invitación.
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "grupo")
@SQLDelete(sql = "UPDATE grupo SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Grupo extends EntidadBorrable {

	@Column(name = "empresa_id", nullable = false, updatable = false)
	private Long empresaId;

	@Column(name = "titulo", nullable = false, length = 200)
	private String titulo;

	@Column(name = "oposicion_id")
	private Long oposicionId;

	@Column(name = "descripcion", columnDefinition = "text")
	private String descripcion;

	@Column(name = "activo", nullable = false)
	private boolean activo = true;

	@Column(name = "ranking_activo", nullable = false)
	private boolean rankingActivo;

	/** Categorías favoritas: el alumno puede practicarlas de una vez; se aplican al consultar. */
	@ElementCollection
	@CollectionTable(name = "grupo_categoria_favorita", joinColumns = @JoinColumn(name = "grupo_id"))
	@Column(name = "categoria_id", nullable = false)
	private Set<Long> categoriaFavoritaIds = new HashSet<>();

	/**
	 * @param empresaId empresa propietaria
	 * @param titulo    nombre del grupo
	 */
	public Grupo(Long empresaId, String titulo) {
		this.empresaId = empresaId;
		this.titulo = titulo;
	}
}
