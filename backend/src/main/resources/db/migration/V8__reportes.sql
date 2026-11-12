-- =============================================================================
-- V8: reportes de preguntas y su moderación (plan §2 "Reportes" y §7.4).
-- Solo usuarios registrados, una vez por pregunta. Con 3 reportes sin resolver la
-- pregunta pasa a EN_REVISION y un administrador resuelve: descartar, corregir o
-- retirar. Motivo y resolución quedan registrados (y en el historial Envers).
-- =============================================================================

CREATE TABLE reporte_pregunta (
    id                  BIGINT        NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    pregunta_id         BIGINT        NOT NULL COMMENT 'Pregunta reportada (pregunta)',
    pregunta_version_id BIGINT        NOT NULL COMMENT 'Versión que vio el usuario al reportar (pregunta_version)',
    usuario_id          BIGINT        NULL     COMMENT 'Usuario que reporta; NULL tras anonimizar la cuenta (usuario)',
    motivo_id           BIGINT        NOT NULL COMMENT 'Motivo del reporte (cat_motivo_reporte)',
    comentario          VARCHAR(1000) NULL     COMMENT 'Explicación opcional del usuario',
    estado_id           BIGINT        NOT NULL COMMENT 'ABIERTO, EN_REVISION o RESUELTO (cat_estado_reporte)',
    resolucion_id       BIGINT        NULL     COMMENT 'Cómo se resolvió (cat_resolucion_reporte); NULL hasta resolver',
    nota_resolucion     VARCHAR(1000) NULL     COMMENT 'Nota del administrador al resolver',
    resuelto_por        BIGINT        NULL     COMMENT 'Administrador que resolvió (usuario)',
    fecha_resolucion    DATETIME(6)   NULL     COMMENT 'Instante de la resolución (UTC)',
    creado_por          BIGINT        NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion      DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por      BIGINT        NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion  DATETIME(6)   NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version             BIGINT        NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_reporte_pregunta PRIMARY KEY (id),
    CONSTRAINT uk_reporte_pregunta_usuario UNIQUE (usuario_id, pregunta_id),
    CONSTRAINT fk_reporte_pregunta_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id),
    CONSTRAINT fk_reporte_pregunta_version FOREIGN KEY (pregunta_version_id) REFERENCES pregunta_version (id),
    CONSTRAINT fk_reporte_pregunta_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_reporte_pregunta_motivo FOREIGN KEY (motivo_id) REFERENCES cat_motivo_reporte (id),
    CONSTRAINT fk_reporte_pregunta_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_reporte (id),
    CONSTRAINT fk_reporte_pregunta_resolucion FOREIGN KEY (resolucion_id) REFERENCES cat_resolucion_reporte (id),
    CONSTRAINT fk_reporte_pregunta_resuelto_por FOREIGN KEY (resuelto_por) REFERENCES usuario (id),
    CONSTRAINT fk_reporte_pregunta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_reporte_pregunta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Reportes de usuarios sobre preguntas (uno por usuario y pregunta)';

-- Cola de revisión y recuento de reportes sin resolver de una pregunta.
CREATE INDEX ix_reporte_pregunta_estado ON reporte_pregunta (estado_id, pregunta_id);
CREATE INDEX ix_reporte_pregunta_pregunta ON reporte_pregunta (pregunta_id, estado_id);

CREATE TABLE reporte_pregunta_aud (
    id                  BIGINT        NOT NULL COMMENT 'Id del registro auditado',
    revision_id         BIGINT        NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision       TINYINT       NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    pregunta_id         BIGINT        NULL COMMENT 'Valor en esta revisión',
    pregunta_version_id BIGINT        NULL COMMENT 'Valor en esta revisión',
    usuario_id          BIGINT        NULL COMMENT 'Valor en esta revisión',
    motivo_id           BIGINT        NULL COMMENT 'Valor en esta revisión',
    comentario          VARCHAR(1000) NULL COMMENT 'Valor en esta revisión',
    estado_id           BIGINT        NULL COMMENT 'Valor en esta revisión',
    resolucion_id       BIGINT        NULL COMMENT 'Valor en esta revisión',
    nota_resolucion     VARCHAR(1000) NULL COMMENT 'Valor en esta revisión',
    resuelto_por        BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha_resolucion    DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    creado_por          BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha_creacion      DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    modificado_por      BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion  DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_reporte_pregunta_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_reporte_pregunta_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de reporte_pregunta';
