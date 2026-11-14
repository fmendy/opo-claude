-- Paquetes de contenido subidos desde la administración: se analizan (vista previa de lo que
-- crearían y cambiarían), se aplican en segundo plano y quedan como historial. Sin auditoría
-- propia (es un registro de solo inserción y cambio de estado, escrito con SQL); los cambios que
-- hace un paquete en preguntas, oposiciones o exámenes sí quedan auditados, con origen
-- IMPORTACION y el paquete en el motivo.
CREATE TABLE cat_estado_paquete (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    codigo             VARCHAR(40)  NOT NULL COMMENT 'Código estable usado por el código y la API',
    nombre             VARCHAR(100) NOT NULL COMMENT 'Nombre legible para mostrar',
    descripcion        VARCHAR(255) NULL     COMMENT 'Descripción opcional',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Orden de presentación',
    activo             BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'Si el valor puede usarse en registros nuevos',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_cat_estado_paquete PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_paquete_codigo UNIQUE (codigo)
) COMMENT = 'Estados de un paquete de contenido';

INSERT INTO cat_estado_paquete (id, codigo, nombre, orden) VALUES
    (1, 'ANALIZADO', 'Analizado, pendiente de aplicar', 1),
    (2, 'APLICANDO', 'Aplicándose', 2),
    (3, 'APLICADO', 'Aplicado', 3),
    (4, 'FALLIDO', 'Interrumpido por un error', 4),
    (5, 'DESCARTADO', 'Descartado sin aplicar', 5);

CREATE TABLE paquete_contenido (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    nombre             VARCHAR(255) NOT NULL COMMENT 'Nombre del fichero subido',
    huella             CHAR(64)     NOT NULL COMMENT 'SHA-256 del fichero',
    estado_id          BIGINT       NOT NULL COMMENT 'Estado (cat_estado_paquete)',
    contenido          LONGTEXT     NULL     COMMENT 'JSON del paquete (se vacía al descartarlo)',
    diferencias        LONGTEXT     NOT NULL COMMENT 'JSON de la vista previa: lo que crearía y cambiaría al subirlo',
    resultado          LONGTEXT     NULL     COMMENT 'JSON de lo que hizo al aplicarse (creados, actualizadas, errores)',
    creado_por         BIGINT       NULL     COMMENT 'Administrador que lo subió',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de subida (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Administrador que lo aplicó o descartó',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha en que se aplicó o descartó (UTC)',
    CONSTRAINT pk_paquete_contenido PRIMARY KEY (id),
    CONSTRAINT fk_paquete_contenido_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_paquete (id),
    CONSTRAINT fk_paquete_contenido_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_paquete_contenido_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id),
    KEY idx_paquete_contenido_estado (estado_id)
) COMMENT = 'Paquetes de contenido subidos por la administración, con su vista previa y su resultado';
