-- Cuaderno de errores: al fallar, el usuario anota por qué (no lo sabía, despiste, confundió conceptos o
-- leyó mal). Sirve para saber si falla por no saber o por cómo hace el examen. Una fila por usuario y
-- pregunta con el último motivo; las veces que la ha fallado salen de respuesta_usuario.

CREATE TABLE motivo_fallo (
    usuario_id  BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    pregunta_id BIGINT      NOT NULL COMMENT 'Pregunta fallada (pregunta)',
    motivo      VARCHAR(20) NOT NULL COMMENT 'NO_LO_SABIA, DESPISTE, CONFUSION o LECTURA',
    fecha       DATETIME(6) NOT NULL COMMENT 'Cuándo lo anotó o cambió (UTC)',
    CONSTRAINT pk_motivo_fallo PRIMARY KEY (usuario_id, pregunta_id),
    CONSTRAINT fk_motivo_fallo_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_motivo_fallo_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id)
) COMMENT = 'Por qué falló el usuario cada pregunta (datos personales: sin Envers)';
