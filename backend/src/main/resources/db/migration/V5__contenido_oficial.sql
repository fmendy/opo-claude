-- =============================================================================
-- V5: contenido oficial. Temario base de cada oposición, convocatorias (con
-- enlaces, datos de interés y temas numerados), categorías transversales y normas.
-- Enlaces, datos y temas de una convocatoria forman parte de ella: se sustituyen
-- al editarla (borrado físico) y su historial queda en las tablas _aud.
-- categoria.empresa_id recibe su FK en la fase 4, al crear la tabla empresa.
-- =============================================================================

CREATE TABLE tema (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    oposicion_id       BIGINT       NOT NULL COMMENT 'Oposición a cuyo temario base pertenece (oposicion)',
    titulo             VARCHAR(300) NOT NULL COMMENT 'Título del tema',
    descripcion        TEXT         NULL     COMMENT 'Descripción o epígrafes del tema',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Posición en el temario base (la numeración oficial va en convocatoria_tema)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado          BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion  DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_tema PRIMARY KEY (id),
    CONSTRAINT fk_tema_oposicion FOREIGN KEY (oposicion_id) REFERENCES oposicion (id),
    CONSTRAINT fk_tema_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_tema_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Temas del temario base de una oposición';

CREATE INDEX ix_tema_oposicion ON tema (oposicion_id, eliminado, orden);

CREATE TABLE convocatoria (
    id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    oposicion_id        BIGINT       NOT NULL COMMENT 'Oposición convocada (oposicion)',
    titulo              VARCHAR(300) NOT NULL COMMENT 'Título de la convocatoria',
    fecha_convocatoria  DATE         NULL     COMMENT 'Fecha de publicación de la convocatoria',
    enlace_boe          VARCHAR(500) NULL     COMMENT 'URL de la publicación en el BOE',
    plazas_convocadas   INT          NULL     COMMENT 'Número de plazas convocadas',
    plazas_discapacidad INT          NULL     COMMENT 'Plazas reservadas a personas con discapacidad',
    promocion_interna   BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Si es una convocatoria de promoción interna',
    creado_por          BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion      DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por      BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion  DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version             BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado           BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion   DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_convocatoria PRIMARY KEY (id),
    CONSTRAINT fk_convocatoria_oposicion FOREIGN KEY (oposicion_id) REFERENCES oposicion (id),
    CONSTRAINT fk_convocatoria_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_convocatoria_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Convocatorias de una oposición (una por proceso selectivo)';

CREATE INDEX ix_convocatoria_oposicion ON convocatoria (oposicion_id, eliminado, fecha_convocatoria);

CREATE TABLE convocatoria_enlace (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    convocatoria_id    BIGINT       NOT NULL COMMENT 'Convocatoria (convocatoria)',
    titulo             VARCHAR(200) NOT NULL COMMENT 'Texto del enlace',
    url                VARCHAR(500) NOT NULL COMMENT 'Dirección del enlace (http o https)',
    tipo_enlace_id     BIGINT       NOT NULL COMMENT 'Tipo de enlace (cat_tipo_enlace)',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Orden de presentación',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_convocatoria_enlace PRIMARY KEY (id),
    CONSTRAINT fk_convocatoria_enlace_convocatoria FOREIGN KEY (convocatoria_id) REFERENCES convocatoria (id),
    CONSTRAINT fk_convocatoria_enlace_tipo FOREIGN KEY (tipo_enlace_id) REFERENCES cat_tipo_enlace (id),
    CONSTRAINT fk_convocatoria_enlace_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_convocatoria_enlace_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Enlaces de interés de una convocatoria (bases, web oficial, temario...)';

CREATE TABLE convocatoria_dato (
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    convocatoria_id    BIGINT      NOT NULL COMMENT 'Convocatoria (convocatoria)',
    tipo_dato_id       BIGINT      NOT NULL COMMENT 'Tipo de dato (cat_tipo_dato_convocatoria)',
    valor              TEXT        NOT NULL COMMENT 'Valor del dato (texto libre)',
    orden              INT         NOT NULL DEFAULT 0 COMMENT 'Orden de presentación',
    creado_por         BIGINT      NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT      NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6) NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT      NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_convocatoria_dato PRIMARY KEY (id),
    CONSTRAINT fk_convocatoria_dato_convocatoria FOREIGN KEY (convocatoria_id) REFERENCES convocatoria (id),
    CONSTRAINT fk_convocatoria_dato_tipo FOREIGN KEY (tipo_dato_id) REFERENCES cat_tipo_dato_convocatoria (id),
    CONSTRAINT fk_convocatoria_dato_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_convocatoria_dato_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Datos de interés de una convocatoria que cambian cada año (titulación, tasa, plazos...)';

CREATE TABLE convocatoria_tema (
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    convocatoria_id    BIGINT      NOT NULL COMMENT 'Convocatoria (convocatoria)',
    tema_id            BIGINT      NOT NULL COMMENT 'Tema del temario base (tema)',
    numero_orden       INT         NOT NULL COMMENT 'Número que tiene el tema en esta convocatoria',
    creado_por         BIGINT      NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT      NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6) NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT      NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_convocatoria_tema PRIMARY KEY (id),
    CONSTRAINT uk_convocatoria_tema UNIQUE (convocatoria_id, tema_id),
    CONSTRAINT uk_convocatoria_tema_numero UNIQUE (convocatoria_id, numero_orden),
    CONSTRAINT fk_convocatoria_tema_convocatoria FOREIGN KEY (convocatoria_id) REFERENCES convocatoria (id),
    CONSTRAINT fk_convocatoria_tema_tema FOREIGN KEY (tema_id) REFERENCES tema (id),
    CONSTRAINT fk_convocatoria_tema_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_convocatoria_tema_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Temas que incluye cada convocatoria, con su número de orden en ella (N:M)';

CREATE TABLE categoria (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    nombre             VARCHAR(150) NOT NULL COMMENT 'Nombre de la categoría',
    descripcion        TEXT         NULL     COMMENT 'Descripción opcional',
    empresa_id         BIGINT       NULL     COMMENT 'NULL = categoría global; con valor, solo visible para esa empresa (FK en fase 4)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado          BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion  DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_categoria PRIMARY KEY (id),
    CONSTRAINT fk_categoria_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_categoria_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Categorías transversales, independientes de temas y oposiciones';

CREATE INDEX ix_categoria_empresa ON categoria (empresa_id, eliminado, nombre);

CREATE TABLE categoria_tema (
    categoria_id BIGINT NOT NULL COMMENT 'Categoría (categoria)',
    tema_id      BIGINT NOT NULL COMMENT 'Tema relacionado (tema)',
    CONSTRAINT pk_categoria_tema PRIMARY KEY (categoria_id, tema_id),
    CONSTRAINT fk_categoria_tema_categoria FOREIGN KEY (categoria_id) REFERENCES categoria (id),
    CONSTRAINT fk_categoria_tema_tema FOREIGN KEY (tema_id) REFERENCES tema (id)
) COMMENT = 'Relación N:M categoría-tema; solo sirve para sugerir y filtrar';

CREATE TABLE norma (
    id                    BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    titulo                VARCHAR(400) NOT NULL COMMENT 'Título de la ley o norma',
    identificador_boe     VARCHAR(40)  NULL     COMMENT 'Identificador en el BOE, p. ej. BOE-A-1978-31229',
    url                   VARCHAR(500) NULL     COMMENT 'Enlace al texto consolidado',
    vigente               BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'Si la norma está vigente',
    fecha_ultima_revision DATE         NULL     COMMENT 'Última vez que se comprobó su vigencia',
    creado_por            BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion        DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por        BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion    DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version               BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado             BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion     DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_norma PRIMARY KEY (id),
    CONSTRAINT uk_norma_identificador_boe UNIQUE (identificador_boe),
    CONSTRAINT fk_norma_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_norma_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Leyes y normas citadas como fundamento legal de las preguntas';

-- -----------------------------------------------------------------------------
-- Historial Envers
-- -----------------------------------------------------------------------------
CREATE TABLE tema_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    oposicion_id       BIGINT       NULL COMMENT 'Valor en esta revisión',
    titulo             VARCHAR(300) NULL COMMENT 'Valor en esta revisión',
    descripcion        TEXT         NULL COMMENT 'Valor en esta revisión',
    orden              INT          NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado          BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion  DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_tema_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_tema_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de tema';

CREATE TABLE convocatoria_aud (
    id                  BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id         BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision       TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    oposicion_id        BIGINT       NULL COMMENT 'Valor en esta revisión',
    titulo              VARCHAR(300) NULL COMMENT 'Valor en esta revisión',
    fecha_convocatoria  DATE         NULL COMMENT 'Valor en esta revisión',
    enlace_boe          VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    plazas_convocadas   INT          NULL COMMENT 'Valor en esta revisión',
    plazas_discapacidad INT          NULL COMMENT 'Valor en esta revisión',
    promocion_interna   BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por          BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion      DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por      BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion  DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado           BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion   DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_convocatoria_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_convocatoria_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de convocatoria';

CREATE TABLE convocatoria_enlace_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    convocatoria_id    BIGINT       NULL COMMENT 'Valor en esta revisión',
    titulo             VARCHAR(200) NULL COMMENT 'Valor en esta revisión',
    url                VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    tipo_enlace_id     BIGINT       NULL COMMENT 'Valor en esta revisión',
    orden              INT          NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_convocatoria_enlace_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_convocatoria_enlace_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de convocatoria_enlace';

CREATE TABLE convocatoria_dato_aud (
    id                 BIGINT      NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT      NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT     NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    convocatoria_id    BIGINT      NULL COMMENT 'Valor en esta revisión',
    tipo_dato_id       BIGINT      NULL COMMENT 'Valor en esta revisión',
    valor              TEXT        NULL COMMENT 'Valor en esta revisión',
    orden              INT         NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_convocatoria_dato_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_convocatoria_dato_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de convocatoria_dato';

CREATE TABLE convocatoria_tema_aud (
    id                 BIGINT      NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT      NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT     NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    convocatoria_id    BIGINT      NULL COMMENT 'Valor en esta revisión',
    tema_id            BIGINT      NULL COMMENT 'Valor en esta revisión',
    numero_orden       INT         NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_convocatoria_tema_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_convocatoria_tema_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de convocatoria_tema';

CREATE TABLE categoria_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    nombre             VARCHAR(150) NULL COMMENT 'Valor en esta revisión',
    descripcion        TEXT         NULL COMMENT 'Valor en esta revisión',
    empresa_id         BIGINT       NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado          BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion  DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_categoria_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_categoria_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de categoria';

CREATE TABLE categoria_tema_aud (
    revision_id   BIGINT  NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision TINYINT NULL     COMMENT '0 alta, 2 baja de la relación',
    categoria_id  BIGINT  NOT NULL COMMENT 'Categoría',
    tema_id       BIGINT  NOT NULL COMMENT 'Tema',
    CONSTRAINT pk_categoria_tema_aud PRIMARY KEY (revision_id, categoria_id, tema_id),
    CONSTRAINT fk_categoria_tema_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de categoria_tema';

CREATE TABLE norma_aud (
    id                    BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id           BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision         TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    titulo                VARCHAR(400) NULL COMMENT 'Valor en esta revisión',
    identificador_boe     VARCHAR(40)  NULL COMMENT 'Valor en esta revisión',
    url                   VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    vigente               BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_ultima_revision DATE         NULL COMMENT 'Valor en esta revisión',
    creado_por            BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion        DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por        BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion    DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado             BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_norma_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_norma_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de norma';

-- Catálogos que pasan a tener entidad JPA: espejo + filas de la carga inicial (revisión 1).
CREATE TABLE cat_tipo_enlace_aud (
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
    CONSTRAINT pk_cat_tipo_enlace_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_cat_tipo_enlace_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de cat_tipo_enlace';

CREATE TABLE cat_tipo_dato_convocatoria_aud (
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
    CONSTRAINT pk_cat_tipo_dato_convocatoria_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_cat_tipo_dato_convocatoria_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de cat_tipo_dato_convocatoria';

INSERT INTO cat_tipo_enlace_aud (id, revision_id, tipo_revision, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion)
SELECT id, 1, 0, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion FROM cat_tipo_enlace;

INSERT INTO cat_tipo_dato_convocatoria_aud (id, revision_id, tipo_revision, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion)
SELECT id, 1, 0, codigo, nombre, descripcion, orden, activo, creado_por, fecha_creacion, modificado_por, fecha_modificacion FROM cat_tipo_dato_convocatoria;
