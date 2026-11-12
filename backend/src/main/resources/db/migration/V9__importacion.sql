-- =============================================================================
-- V9: importación de preguntas por CSV (plan §7.7).
-- Flujo: subir (se valida sin guardar preguntas) -> vista previa -> confirmar.
-- El fichero original se guarda aparte (importacion_fichero) para volver a leerlo al
-- confirmar y para generar el informe de filas rechazadas, sin cargarlo en el historial.
-- =============================================================================

CREATE TABLE cat_estado_importacion (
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
    CONSTRAINT pk_cat_estado_importacion PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_importacion_codigo UNIQUE (codigo)
) COMMENT = 'Estados de un lote de importación';

INSERT INTO cat_estado_importacion (id, codigo, nombre, orden) VALUES
    (1, 'VALIDADA', 'Validada, pendiente de confirmar', 1),
    (2, 'IMPORTANDO', 'Importando', 2),
    (3, 'IMPORTADA', 'Importada', 3);

CREATE TABLE importacion_lote (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    formato_id         BIGINT       NOT NULL COMMENT 'Formato del fichero (cat_formato_importacion)',
    usuario_id         BIGINT       NOT NULL COMMENT 'Usuario que importa y será autor de las preguntas (usuario)',
    nombre_fichero     VARCHAR(255) NOT NULL COMMENT 'Nombre del fichero subido',
    separador          CHAR(1)      NOT NULL COMMENT 'Separador detectado (; o ,)',
    estado_id          BIGINT       NOT NULL COMMENT 'VALIDADA, IMPORTANDO o IMPORTADA (cat_estado_importacion)',
    filas_totales      INT          NOT NULL COMMENT 'Filas de datos (sin la cabecera)',
    filas_correctas    INT          NOT NULL COMMENT 'Filas sin errores ni duplicados exactos',
    filas_erroneas     INT          NOT NULL COMMENT 'Filas que no se importan (errores o duplicados exactos)',
    filas_importadas   INT          NOT NULL DEFAULT 0 COMMENT 'Preguntas creadas al confirmar',
    fecha_confirmacion DATETIME(6)  NULL     COMMENT 'Instante de la confirmación (UTC)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_importacion_lote PRIMARY KEY (id),
    CONSTRAINT fk_importacion_lote_formato FOREIGN KEY (formato_id) REFERENCES cat_formato_importacion (id),
    CONSTRAINT fk_importacion_lote_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_importacion_lote_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_importacion (id),
    CONSTRAINT fk_importacion_lote_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_importacion_lote_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Lotes de importación de preguntas';

CREATE INDEX ix_importacion_lote_usuario ON importacion_lote (usuario_id, fecha_creacion);

CREATE TABLE importacion_fichero (
    lote_id   BIGINT     NOT NULL COMMENT 'Lote (importacion_lote)',
    contenido MEDIUMTEXT NOT NULL COMMENT 'Texto del fichero original, ya decodificado en UTF-8 (máximo 5 MB)',
    CONSTRAINT pk_importacion_fichero PRIMARY KEY (lote_id),
    CONSTRAINT fk_importacion_fichero_lote FOREIGN KEY (lote_id) REFERENCES importacion_lote (id)
) COMMENT = 'Fichero original de cada lote; sin historial (no aporta trazabilidad y pesaría mucho)';

CREATE TABLE importacion_error (
    id                      BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    lote_id                 BIGINT       NOT NULL COMMENT 'Lote (importacion_lote)',
    fila                    INT          NOT NULL COMMENT 'Fila del fichero (la cabecera es la fila 1)',
    columna                 VARCHAR(40)  NULL     COMMENT 'Columna afectada; NULL si afecta a toda la fila',
    mensaje                 VARCHAR(500) NOT NULL COMMENT 'Explicación en español',
    bloqueante              BOOLEAN      NOT NULL COMMENT 'TRUE = la fila no se importa; FALSE = aviso (p. ej. pregunta parecida)',
    pregunta_relacionada_id BIGINT       NULL     COMMENT 'Pregunta igual o parecida ya existente (pregunta)',
    CONSTRAINT pk_importacion_error PRIMARY KEY (id),
    CONSTRAINT fk_importacion_error_lote FOREIGN KEY (lote_id) REFERENCES importacion_lote (id),
    CONSTRAINT fk_importacion_error_pregunta FOREIGN KEY (pregunta_relacionada_id) REFERENCES pregunta (id)
) COMMENT = 'Errores y avisos de cada fila de un lote; se sustituyen al confirmar';

CREATE INDEX ix_importacion_error_lote ON importacion_error (lote_id, fila);

CREATE TABLE importacion_lote_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    formato_id         BIGINT       NULL COMMENT 'Valor en esta revisión',
    usuario_id         BIGINT       NULL COMMENT 'Valor en esta revisión',
    nombre_fichero     VARCHAR(255) NULL COMMENT 'Valor en esta revisión',
    separador          CHAR(1)      NULL COMMENT 'Valor en esta revisión',
    estado_id          BIGINT       NULL COMMENT 'Valor en esta revisión',
    filas_totales      INT          NULL COMMENT 'Valor en esta revisión',
    filas_correctas    INT          NULL COMMENT 'Valor en esta revisión',
    filas_erroneas     INT          NULL COMMENT 'Valor en esta revisión',
    filas_importadas   INT          NULL COMMENT 'Valor en esta revisión',
    fecha_confirmacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_importacion_lote_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_importacion_lote_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de importacion_lote';
