-- Fase 4: grupos de una empresa e invitaciones. La empresa crea grupos e invita a opositores
-- por su nick; el opositor acepta antes de entrar (plan §4.7) y puede salir cuando quiera.
-- Pertenecer a un grupo es lo que permite a la empresa ver los resultados del opositor
-- relacionados con ella, así que altas, bajas e invitaciones quedan en el historial Envers.
CREATE TABLE cat_estado_invitacion (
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
    CONSTRAINT pk_cat_estado_invitacion PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_invitacion_codigo UNIQUE (codigo)
) COMMENT = 'Estados de una invitación a un grupo';

INSERT INTO cat_estado_invitacion (id, codigo, nombre, orden) VALUES
    (1, 'PENDIENTE', 'Pendiente', 1),
    (2, 'ACEPTADA', 'Aceptada', 2),
    (3, 'RECHAZADA', 'Rechazada', 3),
    (4, 'CANCELADA', 'Cancelada', 4);

CREATE TABLE grupo (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    empresa_id         BIGINT       NOT NULL COMMENT 'Empresa propietaria (empresa)',
    titulo             VARCHAR(200) NOT NULL COMMENT 'Nombre del grupo',
    oposicion_id       BIGINT       NULL     COMMENT 'Oposición que prepara (opcional)',
    descripcion        TEXT         NULL     COMMENT 'Descripción opcional',
    activo             BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'Un grupo inactivo no admite invitaciones nuevas',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado          BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion  DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_grupo PRIMARY KEY (id),
    CONSTRAINT fk_grupo_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id),
    CONSTRAINT fk_grupo_oposicion FOREIGN KEY (oposicion_id) REFERENCES oposicion (id),
    CONSTRAINT fk_grupo_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_grupo_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Grupos de alumnos de una empresa';

CREATE INDEX ix_grupo_empresa ON grupo (empresa_id, eliminado, titulo);

CREATE TABLE grupo_miembro (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    grupo_id           BIGINT       NOT NULL COMMENT 'Grupo (grupo)',
    usuario_id         BIGINT       NOT NULL COMMENT 'Opositor (usuario)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de alta en el grupo (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_grupo_miembro PRIMARY KEY (id),
    CONSTRAINT uk_grupo_miembro UNIQUE (grupo_id, usuario_id),
    CONSTRAINT fk_grupo_miembro_grupo FOREIGN KEY (grupo_id) REFERENCES grupo (id),
    CONSTRAINT fk_grupo_miembro_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_grupo_miembro_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_grupo_miembro_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Opositores de cada grupo (tras aceptar la invitación)';

CREATE INDEX ix_grupo_miembro_usuario ON grupo_miembro (usuario_id);

CREATE TABLE invitacion_grupo (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    grupo_id           BIGINT       NOT NULL COMMENT 'Grupo (grupo)',
    usuario_id         BIGINT       NOT NULL COMMENT 'Opositor invitado (usuario)',
    estado_id          BIGINT       NOT NULL COMMENT 'Estado (cat_estado_invitacion)',
    fecha_respuesta    DATETIME(6)  NULL     COMMENT 'Cuándo aceptó, rechazó o se canceló (UTC)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de la invitación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_invitacion_grupo PRIMARY KEY (id),
    CONSTRAINT fk_invitacion_grupo_grupo FOREIGN KEY (grupo_id) REFERENCES grupo (id),
    CONSTRAINT fk_invitacion_grupo_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_invitacion_grupo_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_invitacion (id),
    CONSTRAINT fk_invitacion_grupo_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_invitacion_grupo_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Invitaciones de una empresa a opositores para entrar en un grupo';

CREATE INDEX ix_invitacion_grupo_usuario ON invitacion_grupo (usuario_id, estado_id);
CREATE INDEX ix_invitacion_grupo_grupo ON invitacion_grupo (grupo_id, estado_id);

CREATE TABLE grupo_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    empresa_id         BIGINT       NULL COMMENT 'Valor en esta revisión',
    titulo             VARCHAR(200) NULL COMMENT 'Valor en esta revisión',
    oposicion_id       BIGINT       NULL COMMENT 'Valor en esta revisión',
    descripcion        TEXT         NULL COMMENT 'Valor en esta revisión',
    activo             BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado          BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion  DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_grupo_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_grupo_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de grupo';

CREATE TABLE grupo_miembro_aud (
    id                 BIGINT      NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT      NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT     NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    grupo_id           BIGINT      NULL COMMENT 'Valor en esta revisión',
    usuario_id         BIGINT      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_grupo_miembro_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_grupo_miembro_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de grupo_miembro (entradas y salidas de alumnos)';

CREATE TABLE invitacion_grupo_aud (
    id                 BIGINT      NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT      NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT     NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    grupo_id           BIGINT      NULL COMMENT 'Valor en esta revisión',
    usuario_id         BIGINT      NULL COMMENT 'Valor en esta revisión',
    estado_id          BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_respuesta    DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_invitacion_grupo_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_invitacion_grupo_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de invitacion_grupo';
