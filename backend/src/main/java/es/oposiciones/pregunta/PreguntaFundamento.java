package es.oposiciones.pregunta;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.contenido.Norma;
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
 * Fundamento legal de una versión de pregunta: norma y artículo.
 */
@Getter
@Entity
@Audited
@Table(name = "pregunta_fundamento")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PreguntaFundamento extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pregunta_version_id", nullable = false, updatable = false)
	private PreguntaVersion versionPregunta;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "norma_id", nullable = false, updatable = false)
	private Norma norma;

	@Column(name = "articulo", length = 100, updatable = false)
	private String articulo;

	@Column(name = "url", length = 500, updatable = false)
	private String url;

	/**
	 * @param versionPregunta versión
	 * @param norma           norma citada
	 * @param articulo        artículo
	 * @param url             enlace directo
	 */
	PreguntaFundamento(PreguntaVersion versionPregunta, Norma norma, String articulo, String url) {
		this.versionPregunta = versionPregunta;
		this.norma = norma;
		this.articulo = articulo;
		this.url = url;
	}
}
