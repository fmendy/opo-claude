-- Fase 3: motivación ligera (plan §9): racha de días, objetivo diario, medallas por hitos y
-- progreso por oposición, activable por usuario. La racha y el objetivo se calculan a partir
-- de respuesta_usuario; solo se guardan las preferencias y las medallas obtenidas. Son datos
-- personales sin historial Envers.
CREATE TABLE cat_medalla (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    codigo             VARCHAR(40)  NOT NULL COMMENT 'Código estable usado por el código y la API',
    nombre             VARCHAR(100) NOT NULL COMMENT 'Nombre legible para mostrar',
    descripcion        VARCHAR(255) NULL     COMMENT 'Cómo se consigue',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Orden de presentación',
    activo             BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'Si el valor puede usarse en registros nuevos',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_cat_medalla PRIMARY KEY (id),
    CONSTRAINT uk_cat_medalla_codigo UNIQUE (codigo)
) COMMENT = 'Medallas por hitos de estudio';

INSERT INTO cat_medalla (id, codigo, nombre, descripcion, orden) VALUES
    (1, 'PRIMERA_RESPUESTA', 'Primer paso', 'Responde tu primera pregunta', 1),
    (2, 'RESPUESTAS_100', 'Cien respuestas', 'Responde 100 preguntas', 2),
    (3, 'RESPUESTAS_1000', 'Mil respuestas', 'Responde 1000 preguntas', 3),
    (4, 'RESPUESTAS_5000', 'Cinco mil respuestas', 'Responde 5000 preguntas', 4),
    (5, 'RACHA_3', 'Constancia', 'Estudia 3 días seguidos', 5),
    (6, 'RACHA_7', 'Una semana', 'Estudia 7 días seguidos', 6),
    (7, 'RACHA_30', 'Un mes', 'Estudia 30 días seguidos', 7),
    (8, 'RACHA_100', 'Cien días', 'Estudia 100 días seguidos', 8),
    (9, 'OBJETIVO_1', 'Objetivo cumplido', 'Cumple tu objetivo diario', 9),
    (10, 'OBJETIVO_30', 'Treinta objetivos', 'Cumple tu objetivo diario 30 días', 10),
    (11, 'EXAMEN_1', 'Primer examen', 'Termina tu primer examen', 11),
    (12, 'EXAMEN_10', 'Diez exámenes', 'Termina 10 exámenes', 12),
    (13, 'DOMINADAS_10', 'Diez dominadas', 'Lleva 10 preguntas a la última caja del repaso', 13),
    (14, 'DOMINADAS_100', 'Cien dominadas', 'Lleva 100 preguntas a la última caja del repaso', 14);

CREATE TABLE preferencia_progreso (
    usuario_id         BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    activa             BOOLEAN     NOT NULL DEFAULT 1 COMMENT 'Si el usuario quiere ver racha, objetivo y medallas',
    objetivo_diario    INT         NOT NULL DEFAULT 20 COMMENT 'Preguntas que quiere responder cada día',
    fecha_modificacion DATETIME(6) NOT NULL COMMENT 'Último cambio (UTC)',
    CONSTRAINT pk_preferencia_progreso PRIMARY KEY (usuario_id),
    CONSTRAINT fk_preferencia_progreso_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) COMMENT = 'Preferencias de motivación de cada usuario (sin fila = valores por defecto)';

CREATE TABLE medalla_usuario (
    usuario_id      BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    medalla_id      BIGINT      NOT NULL COMMENT 'Medalla (cat_medalla)',
    fecha_obtencion DATETIME(6) NOT NULL COMMENT 'Cuándo se consiguió (UTC)',
    CONSTRAINT pk_medalla_usuario PRIMARY KEY (usuario_id, medalla_id),
    CONSTRAINT fk_medalla_usuario_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_medalla_usuario_medalla FOREIGN KEY (medalla_id) REFERENCES cat_medalla (id)
) COMMENT = 'Medallas conseguidas por cada usuario';
