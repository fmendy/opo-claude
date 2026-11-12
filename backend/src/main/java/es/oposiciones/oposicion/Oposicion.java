package es.oposiciones.oposicion;

import java.time.Instant;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.catalogo.NivelOposicion;
import es.oposiciones.comun.entidad.EntidadAuditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Oposición: título y nivel. De ella cuelgan el temario y las convocatorias (fase 1).
 *
 * <p>El borrado es lógico: {@code delete} se traduce en {@code eliminado = 1} y las consultas
 * ignoran los registros eliminados. Envers registra la baja como revisión de tipo 2.</p>
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "oposicion")
@SQLDelete(sql = "UPDATE oposicion SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Oposicion extends EntidadAuditable {

	@Column(name = "titulo", nullable = false, length = 200)
	private String titulo;

	@Column(name = "descripcion", columnDefinition = "text")
	private String descripcion;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "nivel_id", nullable = false)
	private NivelOposicion nivel;

	@Column(name = "activa", nullable = false)
	private boolean activa = true;

	@Column(name = "eliminado", nullable = false)
	private boolean eliminado;

	@Column(name = "fecha_eliminacion")
	private Instant fechaEliminacion;

	/**
	 * @param titulo      título
	 * @param descripcion descripción opcional
	 * @param nivel       nivel o subgrupo
	 */
	public Oposicion(String titulo, String descripcion, NivelOposicion nivel) {
		this.titulo = titulo;
		this.descripcion = descripcion;
		this.nivel = nivel;
	}

	/**
	 * Refleja en memoria el borrado lógico para que Envers guarde el estado final en la baja.
	 *
	 * @param ahora instante del borrado
	 */
	void marcarEliminada(Instant ahora) {
		this.eliminado = true;
		this.fechaEliminacion = ahora;
	}
}
