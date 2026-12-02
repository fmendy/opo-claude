-- Repaso a la medida de quien estudia muchas horas: un tope de preguntas de repaso al día y la opción
-- de que solo entren en el repaso las preguntas falladas o dudosas (no las acertadas en la práctica).

CREATE TABLE preferencia_repaso (
    usuario_id         BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    limite_diario      INT         NULL     COMMENT 'Preguntas de repaso al día como mucho (NULL = sin tope)',
    solo_fallos        BOOLEAN     NOT NULL DEFAULT 0 COMMENT 'Si solo entran en el repaso las falladas, en blanco o dudosas fuera del repaso',
    fecha_modificacion DATETIME(6) NOT NULL COMMENT 'Último cambio (UTC)',
    CONSTRAINT pk_preferencia_repaso PRIMARY KEY (usuario_id),
    CONSTRAINT fk_preferencia_repaso_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) COMMENT = 'Preferencias de repaso de cada usuario (sin fila = sin tope y entra todo)';
