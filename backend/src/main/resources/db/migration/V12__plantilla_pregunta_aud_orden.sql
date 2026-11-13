-- Envers guarda las preguntas de una plantilla como (pregunta, posición): al reordenarlas, la
-- misma pregunta se da de baja en una posición y de alta en otra dentro de la misma revisión,
-- así que la posición tiene que formar parte de la clave del historial.
ALTER TABLE plantilla_examen_pregunta_aud
    MODIFY orden INT NOT NULL COMMENT 'Posición',
    DROP PRIMARY KEY,
    ADD CONSTRAINT pk_plantilla_examen_pregunta_aud PRIMARY KEY (revision_id, plantilla_id, pregunta_id, orden);
