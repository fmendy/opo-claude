package es.oposiciones.catalogo;

import org.hibernate.envers.Audited;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Rol de usuario (OPOSITOR, EMPRESA, ADMINISTRADOR). Tabla {@code cat_rol}.
 * Los id fijos están en {@link CodigoRol}.
 */
@Entity
@Audited
@Table(name = "cat_rol")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Rol extends CatalogoBase {
}
