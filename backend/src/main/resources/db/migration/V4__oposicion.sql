-- =============================================================================
-- V4: oposición (primera entidad de negocio; ejemplo de auditoría completa).
-- =============================================================================

CREATE TABLE oposicion (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    titulo             VARCHAR(200) NOT NULL COMMENT 'Título de la oposición',
    descripcion        TEXT         NULL     COMMENT 'Descripción libre',
    nivel_id           BIGINT       NOT NULL COMMENT 'Nivel o subgrupo (cat_nivel_oposicion)',
    activa             BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'Si se muestra y admite contenido nuevo',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado          BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion  DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_oposicion PRIMARY KEY (id),
    CONSTRAINT fk_oposicion_nivel FOREIGN KEY (nivel_id) REFERENCES cat_nivel_oposicion (id),
    CONSTRAINT fk_oposicion_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_oposicion_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Oposiciones: título y nivel; de ella cuelgan temario y convocatorias';

CREATE INDEX ix_oposicion_activa ON oposicion (eliminado, activa, titulo);

CREATE TABLE oposicion_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    titulo             VARCHAR(200) NULL COMMENT 'Valor en esta revisión',
    descripcion        TEXT         NULL COMMENT 'Valor en esta revisión',
    nivel_id           BIGINT       NULL COMMENT 'Valor en esta revisión',
    activa             BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado          BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion  DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_oposicion_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_oposicion_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de oposicion';
