-- Fase 5: solicitud de retirada por derechos de autor (plan §6). Un formulario público, sin
-- cuenta, en el que el titular de una obra (o su representante) pide retirar una pregunta que
-- la reproduce. Un administrador la acepta (la pregunta pasa a retirada, sin tocar las
-- estadísticas) o la rechaza con un motivo. Se audita: la decisión debe poder justificarse.
CREATE TABLE cat_estado_solicitud (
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
    CONSTRAINT pk_cat_estado_solicitud PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_solicitud_codigo UNIQUE (codigo)
) COMMENT = 'Estados de una solicitud de retirada por derechos de autor';

INSERT INTO cat_estado_solicitud (id, codigo, nombre, orden) VALUES
    (1, 'PENDIENTE', 'Pendiente', 1),
    (2, 'ACEPTADA', 'Aceptada: pregunta retirada', 2),
    (3, 'RECHAZADA', 'Rechazada', 3);

CREATE TABLE solicitud_retirada (
    id                 BIGINT        NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    pregunta_id        BIGINT        NOT NULL COMMENT 'Pregunta cuya retirada se pide (pregunta)',
    nombre             VARCHAR(200)  NOT NULL COMMENT 'Nombre de quien la pide',
    email              VARCHAR(254)  NOT NULL COMMENT 'Email de contacto de quien la pide',
    relacion           VARCHAR(20)   NOT NULL COMMENT 'TITULAR de los derechos o REPRESENTANTE',
    obra               VARCHAR(500)  NOT NULL COMMENT 'Obra protegida que reproduce la pregunta',
    descripcion        TEXT          NOT NULL COMMENT 'Explicación de la infracción',
    estado_id          BIGINT        NOT NULL COMMENT 'Estado (cat_estado_solicitud)',
    nota_resolucion    VARCHAR(1000) NULL     COMMENT 'Motivo de la decisión del administrador',
    resuelta_por       BIGINT        NULL     COMMENT 'Administrador que la resolvió (usuario)',
    fecha_resolucion   DATETIME(6)   NULL     COMMENT 'Cuándo se resolvió (UTC)',
    creado_por         BIGINT        NULL     COMMENT 'Usuario que creó el registro (NULL: formulario sin cuenta)',
    fecha_creacion     DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de la solicitud (UTC)',
    modificado_por     BIGINT        NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)   NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT        NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_solicitud_retirada PRIMARY KEY (id),
    CONSTRAINT fk_solicitud_retirada_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id),
    CONSTRAINT fk_solicitud_retirada_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_solicitud (id),
    CONSTRAINT fk_solicitud_retirada_resuelta_por FOREIGN KEY (resuelta_por) REFERENCES usuario (id),
    CONSTRAINT fk_solicitud_retirada_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_solicitud_retirada_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Solicitudes de retirada de preguntas por derechos de autor';

CREATE INDEX ix_solicitud_retirada_estado ON solicitud_retirada (estado_id, fecha_creacion);
CREATE INDEX ix_solicitud_retirada_pregunta ON solicitud_retirada (pregunta_id);

CREATE TABLE solicitud_retirada_aud (
    id                 BIGINT        NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT        NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT       NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    pregunta_id        BIGINT        NULL COMMENT 'Valor en esta revisión',
    nombre             VARCHAR(200)  NULL COMMENT 'Valor en esta revisión',
    email              VARCHAR(254)  NULL COMMENT 'Valor en esta revisión',
    relacion           VARCHAR(20)   NULL COMMENT 'Valor en esta revisión',
    obra               VARCHAR(500)  NULL COMMENT 'Valor en esta revisión',
    descripcion        TEXT          NULL COMMENT 'Valor en esta revisión',
    estado_id          BIGINT        NULL COMMENT 'Valor en esta revisión',
    nota_resolucion    VARCHAR(1000) NULL COMMENT 'Valor en esta revisión',
    resuelta_por       BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha_resolucion   DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_solicitud_retirada_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_solicitud_retirada_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de solicitud_retirada';
