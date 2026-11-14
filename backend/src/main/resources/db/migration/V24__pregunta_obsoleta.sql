-- Preguntas obsoletas: su respuesta se basa en normativa que ya no está vigente. Dejan de salir
-- en la práctica, el repaso, las plantillas y los exámenes aleatorios, pero se conservan en el
-- examen oficial al que pertenecen, donde se muestran con un aviso de normativa no vigente.
ALTER TABLE pregunta
    ADD COLUMN obsoleta        BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Basada en normativa no vigente: solo sale en su examen oficial, con aviso' AFTER fecha_aviso_vigencia,
    ADD COLUMN motivo_obsoleta VARCHAR(500) NULL     COMMENT 'Por qué está obsoleta (norma derogada o modificada)' AFTER obsoleta,
    ADD COLUMN fecha_obsoleta  DATETIME(6)  NULL     COMMENT 'Cuándo se marcó como obsoleta (UTC)' AFTER motivo_obsoleta;

ALTER TABLE pregunta_aud
    ADD COLUMN obsoleta        BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    ADD COLUMN motivo_obsoleta VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    ADD COLUMN fecha_obsoleta  DATETIME(6)  NULL COMMENT 'Valor en esta revisión';
