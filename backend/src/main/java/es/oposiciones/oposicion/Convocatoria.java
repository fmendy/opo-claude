package es.oposiciones.oposicion;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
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
import lombok.Setter;

/**
 * Convocatoria de una oposición. Sus enlaces, datos de interés y programa oficial forman parte de ella y se
 * sustituyen completos al editarla; el temario numerado se gestiona en el módulo
 * {@code contenido} ({@code convocatoria_tema}).
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "convocatoria")
@SQLDelete(sql = "UPDATE convocatoria SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Convocatoria extends EntidadBorrable {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "oposicion_id", nullable = false, updatable = false)
	private Oposicion oposicion;

	@Column(name = "titulo", nullable = false, length = 300)
	private String titulo;

	@Column(name = "fecha_convocatoria")
	private LocalDate fechaConvocatoria;

	@Column(name = "enlace_boe", length = 500)
	private String enlaceBoe;

	@Column(name = "plazas_convocadas")
	private Integer plazasConvocadas;

	@Column(name = "plazas_discapacidad")
	private Integer plazasDiscapacidad;

	@Column(name = "promocion_interna", nullable = false)
	private boolean promocionInterna;

	/** Primer día del plazo de solicitud; {@code null}: no se conoce. */
	@Column(name = "inicio_solicitud")
	private LocalDate inicioSolicitud;

	/** Último día del plazo de solicitud (incluido); {@code null}: no se conoce. */
	@Column(name = "fin_solicitud")
	private LocalDate finSolicitud;

	@OrderBy("orden ASC, id ASC")
	@OneToMany(mappedBy = "convocatoria", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<ConvocatoriaEnlace> enlaces = new ArrayList<>();

	@OrderBy("orden ASC, id ASC")
	@OneToMany(mappedBy = "convocatoria", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<ConvocatoriaDato> datos = new ArrayList<>();

	@OrderBy("orden ASC, id ASC")
	@OneToMany(mappedBy = "convocatoria", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<ConvocatoriaPrograma> programa = new ArrayList<>();

	/**
	 * @param oposicion oposición convocada
	 * @param titulo    título
	 */
	public Convocatoria(Oposicion oposicion, String titulo) {
		this.oposicion = oposicion;
		this.titulo = titulo;
	}
}
