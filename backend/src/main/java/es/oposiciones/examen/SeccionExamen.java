package es.oposiciones.examen;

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
}
