package es.oposiciones.empresa;

import java.time.Instant;

import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;

import es.oposiciones.comun.entidad.EntidadBorrable;
import es.oposiciones.empresa.CatalogosEmpresa.EstadoEmpresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Empresa (academia o preparador). Se registra desde la web y queda pendiente hasta que un
 * administrador la verifica; solo entonces sus miembros actúan como empresa.
 */
@Getter
@Setter
@Entity
@Audited
@Table(name = "empresa")
@SQLDelete(sql = "UPDATE empresa SET eliminado = 1, fecha_eliminacion = UTC_TIMESTAMP(6), version = version + 1"
		+ " WHERE id = ? AND version = ?")
@SQLRestriction("eliminado = 0")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Empresa extends EntidadBorrable {

	@Column(name = "nombre", nullable = false, length = 200)
	private String nombre;

	@Column(name = "identificador_fiscal", nullable = false, length = 9)
	private String identificadorFiscal;

	@Column(name = "descripcion", columnDefinition = "text")
	private String descripcion;

	@Column(name = "estado_id", nullable = false)
	private EstadoEmpresa estado = EstadoEmpresa.PENDIENTE_VERIFICACION;

	@Column(name = "motivo_estado", length = 500)
	private String motivoEstado;

	@Column(name = "verificada_por")
	private Long verificadaPor;

	@Column(name = "fecha_verificacion")
	private Instant fechaVerificacion;

	/**
	 * @param nombre              nombre comercial
	 * @param identificadorFiscal NIF, NIE o CIF ya normalizado
	 * @param descripcion         descripción opcional
	 */
	public Empresa(String nombre, String identificadorFiscal, String descripcion) {
		this.nombre = nombre;
		this.identificadorFiscal = identificadorFiscal;
		this.descripcion = descripcion;
	}

	/**
	 * @return si sus miembros pueden actuar como empresa
	 */
	public boolean estaVerificada() {
		return estado == EstadoEmpresa.VERIFICADA;
	}
}
