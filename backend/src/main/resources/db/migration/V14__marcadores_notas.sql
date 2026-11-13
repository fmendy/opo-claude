-- Fase 3: marcadores y notas personales por pregunta (plan §4.6 y §7.5). Son datos
-- privados de cada usuario: sin historial Envers (se borran con la cuenta, RGPD).
CREATE TABLE pregunta_marcada (
    usuario_id  BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    pregunta_id BIGINT      NOT NULL COMMENT 'Pregunta marcada (pregunta)',
    fecha       DATETIME(6) NOT NULL COMMENT 'Cuándo se marcó (UTC)',
    CONSTRAINT pk_pregunta_marcada PRIMARY KEY (usuario_id, pregunta_id),
    CONSTRAINT fk_pregunta_marcada_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_pregunta_marcada_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id)
) COMMENT = 'Preguntas que cada usuario ha marcado para repasarlas';

CREATE INDEX ix_pregunta_marcada_fecha ON pregunta_marcada (usuario_id, fecha);

CREATE TABLE nota_pregunta (
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id         BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    pregunta_id        BIGINT      NOT NULL COMMENT 'Pregunta (pregunta)',
    texto              TEXT        NOT NULL COMMENT 'Nota personal (texto plano o Markdown limitado, sin HTML)',
    fecha_creacion     DATETIME(6) NOT NULL COMMENT 'Creación (UTC)',
    fecha_modificacion DATETIME(6) NOT NULL COMMENT 'Última modificación (UTC)',
    CONSTRAINT pk_nota_pregunta PRIMARY KEY (id),
    CONSTRAINT uk_nota_pregunta_usuario_pregunta UNIQUE (usuario_id, pregunta_id),
    CONSTRAINT fk_nota_pregunta_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_nota_pregunta_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id)
) COMMENT = 'Nota personal de un usuario sobre una pregunta (una por pregunta)';

CREATE INDEX ix_nota_pregunta_fecha ON nota_pregunta (usuario_id, fecha_modificacion);
