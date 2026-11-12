package es.oposiciones.contenido;

import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Categoría transversal (p. ej. "Constitución", "Procedimiento administrativo"),
 * independiente de temas y oposiciones. La relación con temas solo sirve para sugerir y
 * filtrar. Con {@code empresaId} solo la ven los miembros de grupos de esa empresa (fase 4).
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "categoria")
@SQLDelete(sql = "UPDATE categoria SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Categoria extends EntidadBorrable {

	@Column(name = "nombre", nullable = false, length = 150)
	private String nombre;

	@Column(name = "descripcion", columnDefinition = "text")
	private String descripcion;

	@Column(name = "empresa_id")
	private Long empresaId;

	@ManyToMany
	@JoinTable(name = "categoria_tema", joinColumns = @JoinColumn(name = "categoria_id"),
			inverseJoinColumns = @JoinColumn(name = "tema_id"))
	private Set<Tema> temas = new HashSet<>();

	/**
	 * @param nombre    nombre
	 * @param empresaId empresa propietaria ({@code null} = global)
	 */
	public Categoria(String nombre, Long empresaId) {
		this.nombre = nombre;
		this.empresaId = empresaId;
	}
}
