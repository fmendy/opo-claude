package es.oposiciones.examen;

import java.math.BigDecimal;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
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
 * Sección de un examen oficial ({@code examen_oficial_supuesto}): una parte del ejercicio o
 * un supuesto práctico, con su enunciado común. Las optativas se eligen hasta
 * {@code supuestos_a_resolver}.
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "examen_oficial_supuesto")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SeccionExamen extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "examen_oficial_id", nullable = false, updatable = false)
	private ExamenOficial examen;

	@Column(name = "numero", nullable = false)
	private int numero;

	@Column(name = "titulo", nullable = false, length = 200)
	private String titulo;

	@Column(name = "enunciado", columnDefinition = "text")
	private String enunciado;

	@Column(name = "tipo_id", nullable = false)
	private TipoPregunta tipo;

	@Column(name = "obligatorio", nullable = false)
	private boolean obligatorio;

	/** Puntos por acierto de esta sección; {@code null}: los del examen. */
	@Column(name = "puntos_acierto", precision = 8, scale = 4)
	private BigDecimal puntosAcierto;

	/** Puntos que descuenta cada fallo; {@code null}: los del examen. */
	@Column(name = "puntos_fallo", precision = 8, scale = 4)
	private BigDecimal puntosFallo;

	/** Puntos que descuenta cada blanco; {@code null}: los del examen. */
	@Column(name = "puntos_blanco", precision = 8, scale = 4)
	private BigDecimal puntosBlanco;

	/** Nota mínima para superar esta parte; {@code null}: no se exige por separado. */
	@Column(name = "nota_minima", precision = 8, scale = 4)
	private BigDecimal notaMinima;

	/**
	 * @param examen      examen
	 * @param numero      orden
	 * @param titulo      título
	 * @param enunciado   enunciado o contexto común
	 * @param tipo        test o desarrollo
	 * @param obligatorio si hay que resolverla siempre
	 */
	public SeccionExamen(ExamenOficial examen, int numero, String titulo, String enunciado, TipoPregunta tipo,
			boolean obligatorio) {
		this.examen = examen;
		this.numero = numero;
		this.titulo = titulo;
		this.enunciado = enunciado;
		this.tipo = tipo;
		this.obligatorio = obligatorio;
	}

	/**
	 * @param examen puntuación del examen (o del intento, que la copia al empezar)
	 * @return la de la sección, con los valores que no tenga tomados de {@code examen}
	 */
	public ConfiguracionPuntuacion puntuacion(ConfiguracionPuntuacion examen) {
		if (puntosAcierto == null && puntosFallo == null && puntosBlanco == null) {
			return examen;
		}
		BigDecimal acierto = puntosAcierto != null ? puntosAcierto : examen.getPuntosAcierto();
		BigDecimal fallo = puntosFallo != null ? puntosFallo : examen.getPuntosFallo();
		BigDecimal blanco = puntosBlanco != null ? puntosBlanco : examen.getPuntosBlanco();
		return new ConfiguracionPuntuacion() {
			@Override
			public BigDecimal getPuntosAcierto() {
				return acierto;
			}

			@Override
			public BigDecimal getPuntosFallo() {
				return fallo;
			}

			@Override
			public BigDecimal getPuntosBlanco() {
				return blanco;
			}
		};
	}
}
