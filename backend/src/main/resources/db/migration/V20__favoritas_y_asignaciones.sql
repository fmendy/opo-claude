-- Fase 4: categorías favoritas de cada grupo (se aplican al practicar en el momento de la
-- consulta) y plantillas de examen asignadas a un grupo con fecha de apertura y de cierre.
-- Las plantillas de empresa (visibilidad EMPRESA, con empresa_id) las gestiona su equipo; sus
-- alumnos solo las ven a través de una asignación abierta.
CREATE TABLE grupo_categoria_favorita (
    grupo_id     BIGINT NOT NULL COMMENT 'Grupo (grupo)',
    categoria_id BIGINT NOT NULL COMMENT 'Categoría favorita (categoria): global o de la empresa del grupo',
    CONSTRAINT pk_grupo_categoria_favorita PRIMARY KEY (grupo_id, categoria_id),
    CONSTRAINT fk_grupo_categoria_favorita_grupo FOREIGN KEY (grupo_id) REFERENCES grupo (id),
    CONSTRAINT fk_grupo_categoria_favorita_categoria FOREIGN KEY (categoria_id) REFERENCES categoria (id)
) COMMENT = 'Categorías favoritas de un grupo (se guardan con el grupo)';

CREATE TABLE grupo_categoria_favorita_aud (
    revision_id   BIGINT  NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision TINYINT NULL     COMMENT '0 alta, 2 baja de la relación',
    grupo_id      BIGINT  NOT NULL COMMENT 'Grupo',
    categoria_id  BIGINT  NOT NULL COMMENT 'Categoría',
    CONSTRAINT pk_grupo_categoria_favorita_aud PRIMARY KEY (revision_id, grupo_id, categoria_id),
    CONSTRAINT fk_grupo_categoria_favorita_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de grupo_categoria_favorita';

CREATE TABLE grupo_plantilla_examen (
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    grupo_id           BIGINT      NOT NULL COMMENT 'Grupo (grupo)',
    plantilla_id       BIGINT      NOT NULL COMMENT 'Plantilla asignada (plantilla_examen)',
    fecha_apertura     DATETIME(6) NULL     COMMENT 'Desde cuándo pueden hacerla los alumnos (UTC; NULL = ya)',
    fecha_cierre       DATETIME(6) NULL     COMMENT 'Hasta cuándo (UTC, excluido; NULL = sin cierre)',
    creado_por         BIGINT      NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT      NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6) NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT      NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_grupo_plantilla_examen PRIMARY KEY (id),
    CONSTRAINT uk_grupo_plantilla_examen UNIQUE (grupo_id, plantilla_id),
    CONSTRAINT fk_grupo_plantilla_examen_grupo FOREIGN KEY (grupo_id) REFERENCES grupo (id),
    CONSTRAINT fk_grupo_plantilla_examen_plantilla FOREIGN KEY (plantilla_id) REFERENCES plantilla_examen (id),
    CONSTRAINT fk_grupo_plantilla_examen_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_grupo_plantilla_examen_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Plantillas de examen asignadas a un grupo con plazo';

CREATE INDEX ix_grupo_plantilla_examen_plantilla ON grupo_plantilla_examen (plantilla_id);

CREATE TABLE grupo_plantilla_examen_aud (
    id                 BIGINT      NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT      NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT     NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    grupo_id           BIGINT      NULL COMMENT 'Valor en esta revisión',
    plantilla_id       BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_apertura     DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    fecha_cierre       DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_grupo_plantilla_examen_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_grupo_plantilla_examen_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de grupo_plantilla_examen';
