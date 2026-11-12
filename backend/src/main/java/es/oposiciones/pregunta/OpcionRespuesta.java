package es.oposiciones.pregunta;

import org.hibernate.envers.Audited;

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

/**
 * Opción de una versión de pregunta test. {@code orden} es el de redacción: al usuario se
 * le muestran barajadas y la corrección se hace por id, nunca por posición.
 */
@Getter
@Entity
@Audited
@Table(name = "opcion_respuesta")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OpcionRespuesta extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pregunta_version_id", nullable = false, updatable = false)
	private PreguntaVersion versionPregunta;

	@Column(name = "orden", nullable = false, updatable = false)
	private int orden;

	@Column(name = "texto", nullable = false, updatable = false, columnDefinition = "text")
	private String texto;

	@Column(name = "es_correcta", nullable = false, updatable = false)
	private boolean correcta;

	@Column(name = "posicion_fija", nullable = false, updatable = false)
	private boolean posicionFija;

	/**
	 * @param versionPregunta versión
	 * @param orden           orden de redacción
	 * @param texto           texto
	 * @param correcta        si es la correcta
	 * @param posicionFija    si se muestra siempre al final
	 */
	OpcionRespuesta(PreguntaVersion versionPregunta, int orden, String texto, boolean correcta, boolean posicionFija) {
		this.versionPregunta = versionPregunta;
		this.orden = orden;
		this.texto = texto;
		this.correcta = correcta;
		this.posicionFija = posicionFija;
	}
}
