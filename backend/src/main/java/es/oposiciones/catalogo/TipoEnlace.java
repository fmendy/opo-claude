package es.oposiciones.catalogo;

import org.hibernate.envers.Audited;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Tipo de enlace de una convocatoria (BOE, BASES, WEB_OFICIAL...). Tabla {@code cat_tipo_enlace}.
 */
@Entity
@Audited
@Table(name = "cat_tipo_enlace")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TipoEnlace extends CatalogoBase {
}
