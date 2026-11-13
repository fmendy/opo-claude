-- Fase 3: vigencia (plan §7.5). Si una norma se marca como modificada (o se deroga), las
-- preguntas cuya versión actual la citan como fundamento quedan pendientes de revisar.
ALTER TABLE pregunta
    ADD COLUMN revision_vigencia    BOOLEAN     NOT NULL DEFAULT 0 COMMENT 'Pendiente de revisar porque cambió una norma que cita' AFTER fecha_revision_vigencia,
    ADD COLUMN fecha_aviso_vigencia DATETIME(6) NULL     COMMENT 'Cuándo quedó pendiente de revisar la vigencia (UTC)' AFTER revision_vigencia;

ALTER TABLE pregunta_aud
    ADD COLUMN revision_vigencia    BOOLEAN     NULL COMMENT 'Valor en esta revisión',
    ADD COLUMN fecha_aviso_vigencia DATETIME(6) NULL COMMENT 'Valor en esta revisión';

CREATE INDEX ix_pregunta_revision_vigencia ON pregunta (revision_vigencia, eliminado);

ALTER TABLE norma
    ADD COLUMN fecha_ultima_modificacion DATE NULL COMMENT 'Fecha de la última modificación de la norma que se ha registrado' AFTER fecha_ultima_revision;

ALTER TABLE norma_aud
    ADD COLUMN fecha_ultima_modificacion DATE NULL COMMENT 'Valor en esta revisión';
