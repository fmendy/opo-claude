-- =============================================================================
-- V6: preguntas versionadas.
-- pregunta = identidad estable y metadatos; pregunta_version = contenido inmutable
-- (enunciado, explicación, opciones y fundamento). Las respuestas de los usuarios
-- apuntarán a la versión contestada. La oposición se deduce de pregunta_tema.
-- =============================================================================

CREATE TABLE pregunta (
    id                       BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    tipo_id                  BIGINT       NOT NULL COMMENT 'TEST o DESARROLLO (cat_tipo_pregunta)',
    estado_id                BIGINT       NOT NULL COMMENT 'Estado del ciclo de vida (cat_estado_pregunta)',
    visibilidad_id           BIGINT       NOT NULL COMMENT 'PRIVADA, EMPRESA o PUBLICA (cat_visibilidad)',
    origen_id                BIGINT       NOT NULL COMMENT 'Origen o fuente (cat_origen_pregunta)',
    detalle_origen           VARCHAR(500) NULL     COMMENT 'Detalle de la fuente: convocatoria y año, libro...',
    autor_id                 BIGINT       NOT NULL COMMENT 'Usuario autor (usuario)',
    empresa_id               BIGINT       NULL     COMMENT 'Empresa propietaria; NULL si no es de empresa (FK en fase 4)',
    version_actual_id        BIGINT       NULL     COMMENT 'Versión vigente (pregunta_version); NULL solo durante el alta',
    dificultad_id            BIGINT       NOT NULL DEFAULT 3 COMMENT 'Dificultad calculada; MEDIA al nacer (cat_dificultad)',
    porcentaje_acierto       DECIMAL(5,2) NULL     COMMENT 'Porcentaje de acierto del último cálculo',
    total_respuestas         INT          NOT NULL DEFAULT 0 COMMENT 'Respuestas usadas en el último cálculo',
    fecha_calculo_dificultad DATETIME(6)  NULL     COMMENT 'Último recálculo de la dificultad (UTC)',
    fecha_revision_vigencia  DATE         NULL     COMMENT 'Última comprobación de vigencia legal',
    creado_por               BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion           DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por           BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion       DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version                  BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado                BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion        DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_pregunta PRIMARY KEY (id),
    CONSTRAINT fk_pregunta_tipo FOREIGN KEY (tipo_id) REFERENCES cat_tipo_pregunta (id),
    CONSTRAINT fk_pregunta_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_pregunta (id),
    CONSTRAINT fk_pregunta_visibilidad FOREIGN KEY (visibilidad_id) REFERENCES cat_visibilidad (id),
    CONSTRAINT fk_pregunta_origen FOREIGN KEY (origen_id) REFERENCES cat_origen_pregunta (id),
    CONSTRAINT fk_pregunta_autor FOREIGN KEY (autor_id) REFERENCES usuario (id),
    CONSTRAINT fk_pregunta_dificultad FOREIGN KEY (dificultad_id) REFERENCES cat_dificultad (id),
    CONSTRAINT fk_pregunta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_pregunta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Pregunta: identidad estable, estado, visibilidad y metadatos; el contenido vive en pregunta_version';

-- Índice para el sorteo de preguntas aleatorias y los listados por estado.
CREATE INDEX ix_pregunta_sorteo ON pregunta (eliminado, estado_id, visibilidad_id, id);
CREATE INDEX ix_pregunta_autor ON pregunta (autor_id, eliminado, fecha_creacion);

CREATE TABLE pregunta_version (
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    pregunta_id        BIGINT      NOT NULL COMMENT 'Pregunta (pregunta)',
    numero_version     INT         NOT NULL COMMENT 'Número correlativo de versión, desde 1',
    enunciado          TEXT        NOT NULL COMMENT 'Enunciado en Markdown limitado, sin HTML',
    explicacion        TEXT        NULL     COMMENT 'Explicación de la respuesta (Markdown limitado)',
    hash_normalizado   CHAR(64)    NOT NULL COMMENT 'SHA-256 del enunciado y las opciones normalizados (detección de duplicados)',
    creado_por         BIGINT      NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT      NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6) NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT      NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_pregunta_version PRIMARY KEY (id),
    CONSTRAINT uk_pregunta_version_numero UNIQUE (pregunta_id, numero_version),
    CONSTRAINT fk_pregunta_version_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id),
    CONSTRAINT fk_pregunta_version_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_pregunta_version_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Versiones inmutables del contenido de una pregunta';

CREATE INDEX ix_pregunta_version_hash ON pregunta_version (hash_normalizado);
CREATE FULLTEXT INDEX ft_pregunta_version_enunciado ON pregunta_version (enunciado);

ALTER TABLE pregunta
    ADD CONSTRAINT fk_pregunta_version_actual FOREIGN KEY (version_actual_id) REFERENCES pregunta_version (id);

CREATE TABLE opcion_respuesta (
    id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    pregunta_version_id BIGINT       NOT NULL COMMENT 'Versión a la que pertenece (pregunta_version)',
    orden               INT          NOT NULL COMMENT 'Orden de redacción (no el que ve el usuario, que se baraja)',
    texto               TEXT         NOT NULL COMMENT 'Texto de la opción',
    es_correcta         BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Si es la opción correcta',
    posicion_fija       BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Se muestra siempre al final (p. ej. "todas las anteriores")',
    -- Vale el id de la versión solo si la opción es correcta: el índice único impide dos correctas.
    version_correcta_id BIGINT GENERATED ALWAYS AS (IF(es_correcta, pregunta_version_id, NULL)) STORED
                        COMMENT 'Columna técnica: garantiza una sola opción correcta por versión',
    creado_por          BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion      DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por      BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion  DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version             BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_opcion_respuesta PRIMARY KEY (id),
    CONSTRAINT uk_opcion_respuesta_orden UNIQUE (pregunta_version_id, orden),
    CONSTRAINT uk_opcion_respuesta_una_correcta UNIQUE (version_correcta_id),
    CONSTRAINT fk_opcion_respuesta_version FOREIGN KEY (pregunta_version_id) REFERENCES pregunta_version (id),
    CONSTRAINT fk_opcion_respuesta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_opcion_respuesta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Opciones de una versión de pregunta test; exactamente una correcta';

CREATE TABLE pregunta_fundamento (
    id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    pregunta_version_id BIGINT       NOT NULL COMMENT 'Versión a la que da fundamento (pregunta_version)',
    norma_id            BIGINT       NOT NULL COMMENT 'Norma citada (norma)',
    articulo            VARCHAR(100) NULL     COMMENT 'Artículo o apartado, p. ej. "art. 1.3"',
    url                 VARCHAR(500) NULL     COMMENT 'Enlace directo al artículo',
    creado_por          BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion      DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por      BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion  DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version             BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_pregunta_fundamento PRIMARY KEY (id),
    CONSTRAINT fk_pregunta_fundamento_version FOREIGN KEY (pregunta_version_id) REFERENCES pregunta_version (id),
    CONSTRAINT fk_pregunta_fundamento_norma FOREIGN KEY (norma_id) REFERENCES norma (id),
    CONSTRAINT fk_pregunta_fundamento_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_pregunta_fundamento_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Fundamento legal de una versión de pregunta (norma y artículo)';

CREATE INDEX ix_pregunta_fundamento_norma ON pregunta_fundamento (norma_id);

CREATE TABLE pregunta_categoria (
    pregunta_id  BIGINT NOT NULL COMMENT 'Pregunta (pregunta)',
    categoria_id BIGINT NOT NULL COMMENT 'Categoría (categoria)',
    CONSTRAINT pk_pregunta_categoria PRIMARY KEY (pregunta_id, categoria_id),
    CONSTRAINT fk_pregunta_categoria_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id),
    CONSTRAINT fk_pregunta_categoria_categoria FOREIGN KEY (categoria_id) REFERENCES categoria (id)
) COMMENT = 'Relación N:M pregunta-categoría (0 a N)';

CREATE INDEX ix_pregunta_categoria_categoria ON pregunta_categoria (categoria_id, pregunta_id);

CREATE TABLE pregunta_tema (
    pregunta_id BIGINT NOT NULL COMMENT 'Pregunta (pregunta)',
    tema_id     BIGINT NOT NULL COMMENT 'Tema (tema); de aquí se deduce la oposición',
    CONSTRAINT pk_pregunta_tema PRIMARY KEY (pregunta_id, tema_id),
    CONSTRAINT fk_pregunta_tema_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id),
    CONSTRAINT fk_pregunta_tema_tema FOREIGN KEY (tema_id) REFERENCES tema (id)
) COMMENT = 'Relación N:M pregunta-tema (0 a N)';

CREATE INDEX ix_pregunta_tema_tema ON pregunta_tema (tema_id, pregunta_id);

-- -----------------------------------------------------------------------------
-- Historial Envers
-- -----------------------------------------------------------------------------
CREATE TABLE pregunta_aud (
    id                       BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id              BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision            TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    tipo_id                  BIGINT       NULL COMMENT 'Valor en esta revisión',
    estado_id                BIGINT       NULL COMMENT 'Valor en esta revisión',
    visibilidad_id           BIGINT       NULL COMMENT 'Valor en esta revisión',
    origen_id                BIGINT       NULL COMMENT 'Valor en esta revisión',
    detalle_origen           VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    autor_id                 BIGINT       NULL COMMENT 'Valor en esta revisión',
    empresa_id               BIGINT       NULL COMMENT 'Valor en esta revisión',
    version_actual_id        BIGINT       NULL COMMENT 'Valor en esta revisión',
    dificultad_id            BIGINT       NULL COMMENT 'Valor en esta revisión',
    porcentaje_acierto       DECIMAL(5,2) NULL COMMENT 'Valor en esta revisión',
    total_respuestas         INT          NULL COMMENT 'Valor en esta revisión',
    fecha_calculo_dificultad DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    fecha_revision_vigencia  DATE         NULL COMMENT 'Valor en esta revisión',
    creado_por               BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion           DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por           BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion       DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado                BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion        DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_pregunta_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_pregunta_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de pregunta';

CREATE TABLE pregunta_version_aud (
    id                 BIGINT      NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT      NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT     NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    pregunta_id        BIGINT      NULL COMMENT 'Valor en esta revisión',
    numero_version     INT         NULL COMMENT 'Valor en esta revisión',
    enunciado          TEXT        NULL COMMENT 'Valor en esta revisión',
    explicacion        TEXT        NULL COMMENT 'Valor en esta revisión',
    hash_normalizado   CHAR(64)    NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_pregunta_version_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_pregunta_version_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de pregunta_version';

CREATE TABLE opcion_respuesta_aud (
    id                  BIGINT      NOT NULL COMMENT 'Id del registro auditado',
    revision_id         BIGINT      NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision       TINYINT     NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    pregunta_version_id BIGINT      NULL COMMENT 'Valor en esta revisión',
    orden               INT         NULL COMMENT 'Valor en esta revisión',
    texto               TEXT        NULL COMMENT 'Valor en esta revisión',
    es_correcta         BOOLEAN     NULL COMMENT 'Valor en esta revisión',
    posicion_fija       BOOLEAN     NULL COMMENT 'Valor en esta revisión',
    creado_por          BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_creacion      DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    modificado_por      BIGINT      NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion  DATETIME(6) NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_opcion_respuesta_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_opcion_respuesta_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de opcion_respuesta';

CREATE TABLE pregunta_fundamento_aud (
    id                  BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id         BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision       TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    pregunta_version_id BIGINT       NULL COMMENT 'Valor en esta revisión',
    norma_id            BIGINT       NULL COMMENT 'Valor en esta revisión',
    articulo            VARCHAR(100) NULL COMMENT 'Valor en esta revisión',
    url                 VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    creado_por          BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion      DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por      BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion  DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_pregunta_fundamento_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_pregunta_fundamento_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de pregunta_fundamento';

CREATE TABLE pregunta_categoria_aud (
    revision_id   BIGINT  NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision TINYINT NULL     COMMENT '0 alta, 2 baja de la relación',
    pregunta_id   BIGINT  NOT NULL COMMENT 'Pregunta',
    categoria_id  BIGINT  NOT NULL COMMENT 'Categoría',
    CONSTRAINT pk_pregunta_categoria_aud PRIMARY KEY (revision_id, pregunta_id, categoria_id),
    CONSTRAINT fk_pregunta_categoria_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de pregunta_categoria';

CREATE TABLE pregunta_tema_aud (
    revision_id   BIGINT  NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision TINYINT NULL     COMMENT '0 alta, 2 baja de la relación',
    pregunta_id   BIGINT  NOT NULL COMMENT 'Pregunta',
    tema_id       BIGINT  NOT NULL COMMENT 'Tema',
    CONSTRAINT pk_pregunta_tema_aud PRIMARY KEY (revision_id, pregunta_id, tema_id),
    CONSTRAINT fk_pregunta_tema_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de pregunta_tema';
