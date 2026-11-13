-- Fase 4: empresas (academias o preparadores). Un usuario registrado solicita el alta de su
-- empresa, que queda pendiente de verificación; un administrador la verifica, la rechaza o
-- la suspende. Los miembros (propietario y gestores) reciben el rol EMPRESA mientras la
-- empresa esté verificada. Aquí también reciben su FK las columnas empresa_id que ya
-- existían en categoria, pregunta y plantilla_examen.
CREATE TABLE cat_rol_empresa (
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
    CONSTRAINT pk_cat_rol_empresa PRIMARY KEY (id),
    CONSTRAINT uk_cat_rol_empresa_codigo UNIQUE (codigo)
) COMMENT = 'Rol de un usuario dentro de una empresa';

INSERT INTO cat_rol_empresa (id, codigo, nombre, descripcion, orden) VALUES
    (1, 'PROPIETARIO', 'Propietario', 'Dio de alta la empresa y gestiona sus gestores', 1),
    (2, 'GESTOR', 'Gestor', 'Gestiona grupos, preguntas y plantillas de la empresa', 2);

CREATE TABLE empresa (
    id                   BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    nombre               VARCHAR(200) NOT NULL COMMENT 'Nombre comercial',
    identificador_fiscal VARCHAR(9)   NOT NULL COMMENT 'NIF, NIE o CIF normalizado (mayúsculas, sin guiones)',
    descripcion          TEXT         NULL     COMMENT 'Descripción opcional',
    estado_id            BIGINT       NOT NULL COMMENT 'Estado de verificación (cat_estado_empresa)',
    motivo_estado        VARCHAR(500) NULL     COMMENT 'Motivo del rechazo o la suspensión',
    verificada_por       BIGINT       NULL     COMMENT 'Administrador que la verificó (usuario)',
    fecha_verificacion   DATETIME(6)  NULL     COMMENT 'Instante de la verificación (UTC)',
    creado_por           BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion       DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por       BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion   DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version              BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado            BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion    DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_empresa PRIMARY KEY (id),
    CONSTRAINT fk_empresa_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_empresa (id),
    CONSTRAINT fk_empresa_verificada_por FOREIGN KEY (verificada_por) REFERENCES usuario (id),
    CONSTRAINT fk_empresa_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_empresa_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Empresas (academias o preparadores) registradas';

CREATE INDEX ix_empresa_estado ON empresa (estado_id, eliminado, fecha_creacion);
CREATE INDEX ix_empresa_identificador ON empresa (identificador_fiscal, eliminado);

CREATE TABLE empresa_usuario (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    empresa_id         BIGINT       NOT NULL COMMENT 'Empresa (empresa)',
    usuario_id         BIGINT       NOT NULL COMMENT 'Miembro (usuario)',
    rol_id             BIGINT       NOT NULL COMMENT 'Rol en la empresa (cat_rol_empresa)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_empresa_usuario PRIMARY KEY (id),
    CONSTRAINT uk_empresa_usuario UNIQUE (empresa_id, usuario_id),
    CONSTRAINT fk_empresa_usuario_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id),
    CONSTRAINT fk_empresa_usuario_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_empresa_usuario_rol FOREIGN KEY (rol_id) REFERENCES cat_rol_empresa (id),
    CONSTRAINT fk_empresa_usuario_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_empresa_usuario_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Miembros de cada empresa con su rol (propietario o gestor)';

CREATE INDEX ix_empresa_usuario_usuario ON empresa_usuario (usuario_id);

CREATE TABLE empresa_aud (
    id                   BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id          BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision        TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    nombre               VARCHAR(200) NULL COMMENT 'Valor en esta revisión',
    identificador_fiscal VARCHAR(9)   NULL COMMENT 'Valor en esta revisión',
    descripcion          TEXT         NULL COMMENT 'Valor en esta revisión',
    estado_id            BIGINT       NULL COMMENT 'Valor en esta revisión',
    motivo_estado        VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    verificada_por       BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_verificacion   DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    creado_por           BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion       DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por       BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion   DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado            BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion    DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_empresa_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_empresa_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de empresa';

CREATE TABLE empresa_usuario_aud (
    id                 BIGINT      NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT      NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT     NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    empresa_id         BIGINT      NULL COMMENT 'Valor en esta revisión',
    usuario_id         BIGINT      NULL COMMENT 'Valor en esta revisión',
    rol_id             BIGINT      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_empresa_usuario_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_empresa_usuario_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de empresa_usuario (altas y bajas de gestores)';

ALTER TABLE categoria ADD CONSTRAINT fk_categoria_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id);
ALTER TABLE pregunta ADD CONSTRAINT fk_pregunta_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id);
ALTER TABLE plantilla_examen ADD CONSTRAINT fk_plantilla_examen_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id);
