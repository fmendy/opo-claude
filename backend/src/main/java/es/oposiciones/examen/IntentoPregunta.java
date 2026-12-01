package es.oposiciones.examen;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import es.oposiciones.pregunta.OpcionRespuesta;
import es.oposiciones.pregunta.PreguntaVersion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Pregunta dentro de un intento ({@code intento_examen_pregunta}): la versión exacta que se
 * muestra, el orden de sus opciones y la respuesta actual.
 */
@Getter
@Setter
@Entity
@Table(name = "intento_examen_pregunta")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IntentoPregunta {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "intento_id", nullable = false, updatable = false)
	private IntentoExamen intento;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "pregunta_version_id", nullable = false, updatable = false)
	private PreguntaVersion version;

	@Column(name = "orden", nullable = false, updatable = false)
	private int orden;

	@Column(name = "orden_opciones", nullable = false, length = 200, updatable = false)
	private String ordenOpciones;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "supuesto_id", updatable = false)
	private SeccionExamen seccion;

	@Column(name = "opcion_elegida_id")
	private Long opcionElegidaId;

	@Column(name = "comprobada", nullable = false)
	private boolean comprobada;

	@Column(name = "acierto")
	private Boolean acierto;

	/** El usuario la marcó como dudosa («Dudo»). */
	@Column(name = "dudosa", nullable = false)
	private boolean dudosa;

	/**
	 * @param intento  intento
	 * @param version  versión mostrada
	 * @param orden    posición (la del examen)
	 * @param opciones opciones en el orden en que se mostrarán
	 * @param seccion  sección del examen (o {@code null})
	 */
	public IntentoPregunta(IntentoExamen intento, PreguntaVersion version, int orden, List<OpcionRespuesta> opciones,
			SeccionExamen seccion) {
		this.intento = intento;
		this.version = version;
		this.orden = orden;
		this.ordenOpciones = opciones.stream().map(o -> String.valueOf(o.getId())).collect(Collectors.joining(","));
		this.seccion = seccion;
	}

	/**
	 * @return ids de las opciones en el orden mostrado
	 */
	public List<Long> idsOpciones() {
		return ordenOpciones.isEmpty() ? List.of() : Arrays.stream(ordenOpciones.split(",")).map(Long::valueOf).toList();
	}
}
