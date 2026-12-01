-- Más avisos por Telegram que cada usuario activa si quiere: una pregunta al día a la hora que elija
-- (en su zona horaria) y un resumen de la semana el domingo.

ALTER TABLE preferencia_aviso
    ADD COLUMN pregunta_diaria BOOLEAN     NOT NULL DEFAULT 0 COMMENT 'Enviar cada día una pregunta para responder en el bot' AFTER plan_semanal,
    ADD COLUMN hora_pregunta   TIME        NOT NULL DEFAULT '09:00:00' COMMENT 'Hora local a partir de la cual se envía la pregunta del día' AFTER pregunta_diaria,
    ADD COLUMN zona            VARCHAR(64) NOT NULL DEFAULT 'Europe/Madrid' COMMENT 'Zona horaria IANA del usuario, para la hora de la pregunta' AFTER hora_pregunta,
    ADD COLUMN resumen_semanal BOOLEAN     NOT NULL DEFAULT 0 COMMENT 'Enviar el domingo un resumen de la semana' AFTER zona;
