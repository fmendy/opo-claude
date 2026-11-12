package es.oposiciones.catalogo;

import org.hibernate.envers.Audited;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Estado de una cuenta (ACTIVO, SUSPENDIDO, ANONIMIZADO). Tabla {@code cat_estado_usuario}.
 * Los id fijos están en {@link CodigoEstadoUsuario}.
 */
@Entity
@Audited
@Table(name = "cat_estado_usuario")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EstadoUsuario extends CatalogoBase {
}
