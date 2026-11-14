package es.oposiciones.pregunta;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
import es.oposiciones.contenido.Categoria;
import es.oposiciones.contenido.Tema;
import es.oposiciones.pregunta.CatalogosPregunta.Dificultad;
import es.oposiciones.pregunta.CatalogosPregunta.EstadoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.OrigenPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.TipoPregunta;
import es.oposiciones.pregunta.CatalogosPregunta.Visibilidad;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Pregunta: identidad estable con estado, visibilidad y metadatos. Su contenido
 * (enunciado, opciones, explicación, fundamento) vive en {@link PreguntaVersion}, que es
 * inmutable; editar el contenido crea una versión nueva y {@code versionActual} apunta a
 * ella. La oposición no se guarda: se deduce de sus temas.
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "pregunta")
@SQLDelete(sql = "UPDATE pregunta SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Pregunta extends EntidadBorrable {

	@Column(name = "tipo_id", nullable = false, updatable = false)
	private TipoPregunta tipo;

	@Column(name = "estado_id", nullable = false)
	private EstadoPregunta estado;

	@Column(name = "visibilidad_id", nullable = false)
	private Visibilidad visibilidad;

	@Column(name = "origen_id", nullable = false)
	private OrigenPregunta origen;

	@Column(name = "detalle_origen", length = 500)
	private String detalleOrigen;

	@Column(name = "autor_id", nullable = false, updatable = false)
	private Long autorId;

	@Column(name = "empresa_id")
	private Long empresaId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "version_actual_id")
	private PreguntaVersion versionActual;

	@Column(name = "dificultad_id", nullable = false)
	private Dificultad dificultad = Dificultad.MEDIA;

	@Column(name = "porcentaje_acierto", precision = 5, scale = 2)
	private BigDecimal porcentajeAcierto;

	@Column(name = "total_respuestas", nullable = false)
	private int totalRespuestas;

	@Column(name = "fecha_calculo_dificultad")
	private Instant fechaCalculoDificultad;

	@Column(name = "fecha_revision_vigencia")
	private LocalDate fechaRevisionVigencia;

	/** Pendiente de revisar porque cambió una norma que cita (plan §7.5). */
	@Column(name = "revision_vigencia", nullable = false)
	private boolean revisionVigencia;

	@Column(name = "fecha_aviso_vigencia")
	private Instant fechaAvisoVigencia;

	/**
	 * Basada en normativa no vigente: deja de salir fuera de su examen oficial, donde se
	 * muestra con un aviso.
	 */
	@Column(name = "obsoleta", nullable = false)
	private boolean obsoleta;

	@Column(name = "motivo_obsoleta", length = 500)
	private String motivoObsoleta;

	@Column(name = "fecha_obsoleta")
	private Instant fechaObsoleta;

	/** Depende del contexto de un examen (supuesto, tabla): no sale en la práctica aleatoria. */
	@Column(name = "solo_en_examen", nullable = false)
	private boolean soloEnExamen;

	@ManyToMany
	@JoinTable(name = "pregunta_categoria", joinColumns = @JoinColumn(name = "pregunta_id"),
			inverseJoinColumns = @JoinColumn(name = "categoria_id"))
	private Set<Categoria> categorias = new HashSet<>();

	@ManyToMany
	@JoinTable(name = "pregunta_tema", joinColumns = @JoinColumn(name = "pregunta_id"),
			inverseJoinColumns = @JoinColumn(name = "tema_id"))
	private Set<Tema> temas = new HashSet<>();

	/**
	 * @param tipo        TEST o DESARROLLO
	 * @param estado      estado inicial
	 * @param visibilidad visibilidad
	 * @param origen      origen de la pregunta
	 * @param autorId     usuario autor
	 */
	public Pregunta(TipoPregunta tipo, EstadoPregunta estado, Visibilidad visibilidad, OrigenPregunta origen,
			Long autorId) {
		this.tipo = tipo;
		this.estado = estado;
		this.visibilidad = visibilidad;
		this.origen = origen;
		this.autorId = autorId;
	}
}
