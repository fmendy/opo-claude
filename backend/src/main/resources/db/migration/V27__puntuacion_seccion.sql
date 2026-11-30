-- V27: puntuación propia de una sección de un examen oficial. En algunos ejercicios cada parte
-- puntúa distinto (en la promoción interna del Cuerpo General Administrativo, cada pregunta del
-- supuesto vale 3 puntos y cada una del cuestionario 1). Si faltan, la sección usa la del examen.
ALTER TABLE examen_oficial_supuesto
    ADD COLUMN puntos_acierto DECIMAL(8,4) NULL COMMENT 'Puntos por respuesta correcta en esta sección (NULL: los del examen)',
    ADD COLUMN puntos_fallo   DECIMAL(8,4) NULL COMMENT 'Puntos que descuenta cada fallo en esta sección (NULL: los del examen)',
    ADD COLUMN puntos_blanco  DECIMAL(8,4) NULL COMMENT 'Puntos que descuenta cada blanco en esta sección (NULL: los del examen)';

ALTER TABLE examen_oficial_supuesto_aud
    ADD COLUMN puntos_acierto DECIMAL(8,4) NULL COMMENT 'Valor en esta revisión',
    ADD COLUMN puntos_fallo   DECIMAL(8,4) NULL COMMENT 'Valor en esta revisión',
    ADD COLUMN puntos_blanco  DECIMAL(8,4) NULL COMMENT 'Valor en esta revisión';
