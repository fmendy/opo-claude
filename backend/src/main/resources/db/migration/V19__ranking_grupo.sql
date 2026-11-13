-- Fase 4: ranking opcional por grupo (plan §7.5). Si la empresa lo activa, los alumnos del
-- grupo ven la clasificación de sus compañeros (nick, respuestas y aciertos) en las preguntas
-- de la empresa respondidas desde que entraron en el grupo.
ALTER TABLE grupo ADD COLUMN ranking_activo BOOLEAN NOT NULL DEFAULT 0
    COMMENT 'Si los alumnos del grupo ven la clasificación de sus compañeros' AFTER activo;
ALTER TABLE grupo_aud ADD COLUMN ranking_activo BOOLEAN NULL COMMENT 'Valor en esta revisión' AFTER activo;
