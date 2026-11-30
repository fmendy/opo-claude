-- Avisos generales de la administración (p. ej. «Mantenimiento del servidor el día X»): se muestran a
-- todos los visitantes, con o sin sesión, entre su fecha de inicio y la de fin. Auditados.
CREATE TABLE aviso_general (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    texto              VARCHAR(500) NOT NULL COMMENT 'Texto del aviso (sin HTML)',
    importante         BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Si se destaca como importante (color de alerta)',
    fecha_inicio       DATETIME(6)  NOT NULL COMMENT 'Desde cuándo se muestra (UTC)',
    fecha_fin          DATETIME(6)  NOT NULL COMMENT 'Hasta cuándo se muestra (UTC, excluida)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_aviso_general PRIMARY KEY (id),
    CONSTRAINT ck_aviso_general_fechas CHECK (fecha_fin > fecha_inicio),
    CONSTRAINT fk_aviso_general_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_aviso_general_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Avisos generales que la administración publica entre dos fechas';

CREATE INDEX ix_aviso_general_fechas ON aviso_general (fecha_fin, fecha_inicio);

CREATE TABLE aviso_general_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    texto              VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    importante         BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_inicio       DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    fecha_fin          DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_aviso_general_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_aviso_general_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de aviso_general';
