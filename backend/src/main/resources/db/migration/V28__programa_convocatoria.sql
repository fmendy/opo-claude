-- Programa oficial de una convocatoria tal como se publica (bloque, número y título de cada tema).
-- Es independiente del temario numerado (convocatoria_tema): en promoción interna un tema del programa
-- puede corresponder a varios temas del temario base y al revés, así que no cabe en una fila por tema.

CREATE TABLE convocatoria_programa (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    convocatoria_id    BIGINT       NOT NULL COMMENT 'Convocatoria (convocatoria)',
    bloque             VARCHAR(300) NULL     COMMENT 'Bloque o parte del programa al que pertenece el tema (si lo tiene)',
    numero             VARCHAR(20)  NOT NULL COMMENT 'Número del tema en el programa oficial (texto: «1», «12 bis»...)',
    titulo             TEXT         NOT NULL COMMENT 'Título oficial del tema, tal como se publica en el programa',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Orden de presentación',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_convocatoria_programa PRIMARY KEY (id),
    CONSTRAINT fk_convocatoria_programa_convocatoria FOREIGN KEY (convocatoria_id) REFERENCES convocatoria (id),
    CONSTRAINT fk_convocatoria_programa_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_convocatoria_programa_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id),
    INDEX ix_convocatoria_programa_convocatoria (convocatoria_id, orden)
) COMMENT = 'Programa oficial de una convocatoria, tema a tema, tal como se publica';

CREATE TABLE convocatoria_programa_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    convocatoria_id    BIGINT       NULL COMMENT 'Valor en esta revisión',
    bloque             VARCHAR(300) NULL COMMENT 'Valor en esta revisión',
    numero             VARCHAR(20)  NULL COMMENT 'Valor en esta revisión',
    titulo             TEXT         NULL COMMENT 'Valor en esta revisión',
    orden              INT          NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_convocatoria_programa_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_convocatoria_programa_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial (Envers) de convocatoria_programa';
