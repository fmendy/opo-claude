-- Claves estables del contenido inicial (paquetes de contenido): cada elemento del paquete lleva
-- una clave que no depende de su texto, así que al volver a cargar el paquete se actualiza el
-- mismo elemento (nueva versión de la pregunta) en lugar de crear otro. La huella permite saltarse
-- lo que no ha cambiado desde la última carga. Sin auditoría (es un índice de carga, sin datos de
-- usuarios); los cambios en los elementos sí quedan auditados en sus propias tablas.
CREATE TABLE clave_contenido (
    tipo               VARCHAR(20)  NOT NULL COMMENT 'Tipo de elemento: PREGUNTA',
    clave              VARCHAR(100) NOT NULL COMMENT 'Clave estable del elemento en el paquete (p. ej. CTH-irpf-01-007)',
    entidad_id         BIGINT       NOT NULL COMMENT 'Id del elemento en la tabla de su tipo',
    huella             CHAR(64)     NOT NULL COMMENT 'SHA-256 de la entrada del paquete aplicada por última vez (vacía: aplicar en la próxima carga)',
    fecha_modificacion DATETIME(6)  NOT NULL COMMENT 'Última vez que se aplicó la entrada (UTC)',
    PRIMARY KEY (tipo, clave),
    KEY idx_clave_contenido_entidad (tipo, entidad_id)
) COMMENT = 'Correspondencia entre las claves del paquete de contenido y los elementos cargados';
