package es.oposiciones.catalogo;

import org.hibernate.envers.Audited;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Nivel o subgrupo de una oposición (A1, A2, B, C1, C2, E). Tabla {@code cat_nivel_oposicion}.
 */
@Entity
@Audited
@Table(name = "cat_nivel_oposicion")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NivelOposicion extends CatalogoBase {
}
