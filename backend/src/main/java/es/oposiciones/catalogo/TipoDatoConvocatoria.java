package es.oposiciones.catalogo;

import org.hibernate.envers.Audited;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Tipo de dato de interés de una convocatoria (TITULACION, TASA...). Tabla
 * {@code cat_tipo_dato_convocatoria}.
 */
@Entity
@Audited
@Table(name = "cat_tipo_dato_convocatoria")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TipoDatoConvocatoria extends CatalogoBase {
}
