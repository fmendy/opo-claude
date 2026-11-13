package es.oposiciones.contenido;

import java.time.LocalDate;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Ley o norma citada como fundamento legal. Si se marca como no vigente, sus preguntas
 * pasan a revisión de vigencia (fase 3).
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "norma")
@SQLDelete(sql = "UPDATE norma SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Norma extends EntidadBorrable {

	@Column(name = "titulo", nullable = false, length = 400)
	private String titulo;

	@Column(name = "identificador_boe", length = 40)
	private String identificadorBoe;

	@Column(name = "url", length = 500)
	private String url;

	@Column(name = "vigente", nullable = false)
	private boolean vigente = true;

	@Column(name = "fecha_ultima_revision")
	private LocalDate fechaUltimaRevision;

	@Column(name = "fecha_ultima_modificacion")
	private LocalDate fechaUltimaModificacion;

	/**
	 * @param titulo título de la norma
	 */
	public Norma(String titulo) {
		this.titulo = titulo;
	}
}
