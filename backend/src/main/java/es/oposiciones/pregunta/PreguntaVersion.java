package es.oposiciones.pregunta;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadAuditable;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Versión inmutable del contenido de una pregunta. Una vez creada no se modifica: las
 * respuestas de los usuarios y los intentos de examen apuntan a la versión que vieron.
 */
@Getter
@Entity
@Audited
@Table(name = "pregunta_version")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PreguntaVersion extends EntidadAuditable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pregunta_id", nullable = false, updatable = false)
	private Pregunta pregunta;

	@Column(name = "numero_version", nullable = false, updatable = false)
	private int numeroVersion;

	@Column(name = "enunciado", nullable = false, updatable = false, columnDefinition = "text")
	private String enunciado;

	@Column(name = "explicacion", updatable = false, columnDefinition = "text")
	private String explicacion;

	@Column(name = "hash_normalizado", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
	private String hashNormalizado;

	@OrderBy("orden ASC")
	@OneToMany(mappedBy = "versionPregunta", cascade = CascadeType.PERSIST)
	private List<OpcionRespuesta> opciones = new ArrayList<>();

	@OrderBy("id ASC")
	@OneToMany(mappedBy = "versionPregunta", cascade = CascadeType.PERSIST)
	private List<PreguntaFundamento> fundamentos = new ArrayList<>();

	/**
	 * @param pregunta        pregunta
	 * @param numeroVersion   número correlativo
	 * @param enunciado       enunciado
	 * @param explicacion     explicación
	 * @param hashNormalizado hash para detectar duplicados
	 */
	PreguntaVersion(Pregunta pregunta, int numeroVersion, String enunciado, String explicacion,
			String hashNormalizado) {
		this.pregunta = pregunta;
		this.numeroVersion = numeroVersion;
		this.enunciado = enunciado;
		this.explicacion = explicacion;
		this.hashNormalizado = hashNormalizado;
	}

	/**
	 * @return opción correcta, o {@code null} en preguntas de desarrollo
	 */
	public OpcionRespuesta opcionCorrecta() {
		return opciones.stream().filter(OpcionRespuesta::isCorrecta).findFirst().orElse(null);
	}
}
