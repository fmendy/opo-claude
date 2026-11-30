-- «Mis oposiciones», plan de estudio y nota mínima de los exámenes oficiales.
-- Las dos primeras son preferencias y datos de uso personales: sin Envers (como preferencia_progreso),
-- se exportan y se borran con la cuenta.

CREATE TABLE usuario_oposicion (
    usuario_id     BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    oposicion_id   BIGINT      NOT NULL COMMENT 'Oposición que prepara (oposicion)',
    fecha_creacion DATETIME(6) NOT NULL COMMENT 'Cuándo la eligió (UTC)',
    CONSTRAINT pk_usuario_oposicion PRIMARY KEY (usuario_id, oposicion_id),
    CONSTRAINT fk_usuario_oposicion_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_usuario_oposicion_oposicion FOREIGN KEY (oposicion_id) REFERENCES oposicion (id)
) COMMENT = 'Oposiciones que prepara cada usuario: filtran por defecto la práctica, los exámenes y el inicio';

CREATE TABLE plan_estudio (
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id         BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    convocatoria_id    BIGINT      NOT NULL COMMENT 'Convocatoria cuyo temario se estudia (convocatoria)',
    fecha_inicio       DATE        NOT NULL COMMENT 'Lunes de la primera semana del plan',
    fecha_examen       DATE        NOT NULL COMMENT 'Fecha (prevista) del examen',
    semanas_repaso     INT         NOT NULL DEFAULT 2 COMMENT 'Semanas finales reservadas a repaso y simulacros',
    fecha_creacion     DATETIME(6) NOT NULL COMMENT 'Alta del plan (UTC)',
    fecha_modificacion DATETIME(6) NOT NULL COMMENT 'Último reparto de temas (UTC)',
    CONSTRAINT pk_plan_estudio PRIMARY KEY (id),
    CONSTRAINT uk_plan_estudio UNIQUE (usuario_id, convocatoria_id),
    CONSTRAINT ck_plan_estudio_fechas CHECK (fecha_examen > fecha_inicio),
    CONSTRAINT fk_plan_estudio_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_plan_estudio_convocatoria FOREIGN KEY (convocatoria_id) REFERENCES convocatoria (id)
) COMMENT = 'Plan de estudio de un usuario: el temario de una convocatoria repartido por semanas hasta el examen';

CREATE TABLE plan_estudio_tema (
    plan_id          BIGINT      NOT NULL COMMENT 'Plan (plan_estudio)',
    tema_id          BIGINT      NOT NULL COMMENT 'Tema (tema)',
    semana           INT         NOT NULL COMMENT 'Semana del plan en que toca (1 = la de fecha_inicio)',
    orden            INT         NOT NULL COMMENT 'Orden oficial del tema en la convocatoria',
    fecha_completado DATETIME(6) NULL     COMMENT 'Cuándo lo marcó como estudiado (UTC); NULL = pendiente',
    CONSTRAINT pk_plan_estudio_tema PRIMARY KEY (plan_id, tema_id),
    CONSTRAINT fk_plan_estudio_tema_plan FOREIGN KEY (plan_id) REFERENCES plan_estudio (id) ON DELETE CASCADE,
    CONSTRAINT fk_plan_estudio_tema_tema FOREIGN KEY (tema_id) REFERENCES tema (id)
) COMMENT = 'Temas de un plan de estudio con su semana y si ya se han estudiado';

CREATE INDEX ix_plan_estudio_tema_semana ON plan_estudio_tema (plan_id, semana, orden);

-- Nota mínima publicada por el tribunal para superar el ejercicio (en la escala de la aplicación:
-- aciertos descontados los errores) y, si se exige por partes, la de cada parte.
ALTER TABLE examen_oficial
    ADD COLUMN nota_minima DECIMAL(8,4) NULL COMMENT 'Nota mínima para superar el ejercicio completo (NULL = no publicada)' AFTER puntos_blanco;
ALTER TABLE examen_oficial_aud
    ADD COLUMN nota_minima DECIMAL(8,4) NULL COMMENT 'Valor en esta revisión';
ALTER TABLE examen_oficial_supuesto
    ADD COLUMN nota_minima DECIMAL(8,4) NULL COMMENT 'Nota mínima para superar esta parte (NULL = no se exige por separado)';
ALTER TABLE examen_oficial_supuesto_aud
    ADD COLUMN nota_minima DECIMAL(8,4) NULL COMMENT 'Valor en esta revisión';
