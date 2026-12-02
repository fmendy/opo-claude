-- Horas de estudio: además del tiempo respondiendo preguntas (que ya se mide), el tiempo de leer el temario,
-- hacer esquemas o repasar la ley, registrado con el temporizador de la web o a mano.

CREATE TABLE sesion_estudio (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id        BIGINT       NOT NULL COMMENT 'Usuario (usuario)',
    inicio            DATETIME(6)  NOT NULL COMMENT 'Cuándo empezó (UTC)',
    duracion_segundos INT          NOT NULL COMMENT 'Duración en segundos',
    origen            VARCHAR(20)  NOT NULL COMMENT 'TEMPORIZADOR (bloque del temporizador de la web) o MANUAL',
    tema_id           BIGINT       NULL     COMMENT 'Tema estudiado, si se indica (tema)',
    nota              VARCHAR(200) NULL     COMMENT 'Qué estudió (texto libre, sin HTML)',
    CONSTRAINT pk_sesion_estudio PRIMARY KEY (id),
    CONSTRAINT fk_sesion_estudio_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_sesion_estudio_tema FOREIGN KEY (tema_id) REFERENCES tema (id)
) COMMENT = 'Tiempo de estudio fuera de las preguntas (datos personales: sin Envers)';

CREATE INDEX ix_sesion_estudio_usuario ON sesion_estudio (usuario_id, inicio);
