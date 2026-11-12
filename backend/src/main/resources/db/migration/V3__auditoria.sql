-- =============================================================================
-- V3: auditoría con Hibernate Envers.
-- revision_auditoria responde a quién, cuándo y por qué canal; cada tabla
-- auditada tiene su espejo <tabla>_aud con los valores de cada revisión.
-- tipo_revision: 0 = alta, 1 = modificación, 2 = baja (convención de Envers).
-- Las tablas _aud de cada entidad se crean en la misma migración que la entidad.
-- =============================================================================

CREATE TABLE revision_auditoria (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Número de revisión',
    fecha            DATETIME(6)  NOT NULL COMMENT 'Instante del cambio (UTC)',
    usuario_id       BIGINT       NOT NULL COMMENT 'Quién hizo el cambio; 1 = sistema (usuario)',
    ip               VARCHAR(45)  NULL     COMMENT 'IP de la petición que originó el cambio',
    origen_cambio_id BIGINT       NOT NULL COMMENT 'Canal del cambio (cat_origen_cambio)',
    motivo           VARCHAR(500) NULL     COMMENT 'Motivo opcional indicado por quien hace el cambio',
    CONSTRAINT pk_revision_auditoria PRIMARY KEY (id),
    CONSTRAINT fk_revision_auditoria_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_revision_auditoria_origen FOREIGN KEY (origen_cambio_id) REFERENCES cat_origen_cambio (id)
) COMMENT = 'Cabecera de cada revisión de auditoría (Envers)';

CREATE INDEX ix_revision_auditoria_usuario_fecha ON revision_auditoria (usuario_id, fecha);

-- Espejos de los catálogos con entidad JPA en esta fase.
CREATE TABLE cat_nivel_oposicion_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    codigo             VARCHAR(40)  NULL COMMENT 'Valor en esta revisión',
    nombre             VARCHAR(100) NULL COMMENT 'Valor en esta revisión',
    descripcion        VARCHAR(255) NULL COMMENT 'Valor en esta revisión',
    orden              INT          NULL COMMENT 'Valor en esta revisión',
    activo             BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_cat_nivel_oposicion_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_cat_nivel_oposicion_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de cat_nivel_oposicion';

CREATE TABLE cat_rol_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    codigo             VARCHAR(40)  NULL COMMENT 'Valor en esta revisión',
    nombre             VARCHAR(100) NULL COMMENT 'Valor en esta revisión',
    descripcion        VARCHAR(255) NULL COMMENT 'Valor en esta revisión',
    orden              INT          NULL COMMENT 'Valor en esta revisión',
    activo             BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_cat_rol_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_cat_rol_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de cat_rol';

CREATE TABLE cat_estado_usuario_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    codigo             VARCHAR(40)  NULL COMMENT 'Valor en esta revisión',
    nombre             VARCHAR(100) NULL COMMENT 'Valor en esta revisión',
    descripcion        VARCHAR(255) NULL COMMENT 'Valor en esta revisión',
    orden              INT          NULL COMMENT 'Valor en esta revisión',
    activo             BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_cat_estado_usuario_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_cat_estado_usuario_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de cat_estado_usuario';

-- Espejo de usuario. hash_password y ultimo_acceso no se auditan a propósito
-- (no guardar historial de credenciales ni generar una revisión por acceso).
CREATE TABLE usuario_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    nick               VARCHAR(40)  NULL COMMENT 'Valor en esta revisión',
    email              VARCHAR(255) NULL COMMENT 'Valor en esta revisión',
    alias_telegram     VARCHAR(64)  NULL COMMENT 'Valor en esta revisión',
    telegram_chat_id   BIGINT       NULL COMMENT 'Valor en esta revisión',
    estado_id          BIGINT       NULL COMMENT 'Valor en esta revisión',
    email_verificado   BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_usuario_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_usuario_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de usuario';

CREATE TABLE usuario_rol_aud (
    revision_id   BIGINT  NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision TINYINT NULL     COMMENT '0 alta, 2 baja de la relación',
    usuario_id    BIGINT  NOT NULL COMMENT 'Usuario',
    rol_id        BIGINT  NOT NULL COMMENT 'Rol',
    CONSTRAINT pk_usuario_rol_aud PRIMARY KEY (revision_id, usuario_id, rol_id),
    CONSTRAINT fk_usuario_rol_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de usuario_rol (altas y bajas de roles)';

-- -----------------------------------------------------------------------------
-- Revisión 1: carga inicial. Los datos sembrados por migración también quedan
-- trazados; sin esta revisión Envers no podría reconstruir, por ejemplo, el nivel
-- de una oposición en una revisión antigua.
-- Regla para migraciones futuras: al crear la tabla _aud de una tabla con datos
-- sembrados, insertar sus filas con revision_id = 1 y tipo_revision = 0.
-- -----------------------------------------------------------------------------
INSERT INTO revision_auditoria (id, fecha, usuario_id, ip, origen_cambio_id, motivo)
VALUES (1, UTC_TIMESTAMP(6), 1, NULL, 5, 'Carga inicial (migraciones Flyway)');

INSERT INTO cat_nivel_oposicion_aud (id, revision_id, tipo_revision, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion)
SELECT id, 1, 0, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion FROM cat_nivel_oposicion;

INSERT INTO cat_rol_aud (id, revision_id, tipo_revision, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion)
SELECT id, 1, 0, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion FROM cat_rol;

INSERT INTO cat_estado_usuario_aud (id, revision_id, tipo_revision, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion)
SELECT id, 1, 0, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion FROM cat_estado_usuario;

INSERT INTO usuario_aud (id, revision_id, tipo_revision, nick, email, alias_telegram, telegram_chat_id, estado_id, email_verificado, creado_por, fecha_creacion, modificado_por, fecha_modificacion)
SELECT id, 1, 0, nick, email, alias_telegram, telegram_chat_id, estado_id, email_verificado, creado_por, fecha_creacion, modificado_por, fecha_modificacion FROM usuario;
