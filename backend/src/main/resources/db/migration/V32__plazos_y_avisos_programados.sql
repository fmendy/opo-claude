-- Plazo de solicitud con fechas y avisos programados por Telegram (plazos de las convocatorias de mis
-- oposiciones y recordatorio semanal del plan de estudio), que cada usuario activa si quiere.

ALTER TABLE convocatoria
    ADD COLUMN inicio_solicitud DATE NULL COMMENT 'Primer día del plazo de solicitud (NULL = no se conoce)' AFTER promocion_interna,
    ADD COLUMN fin_solicitud    DATE NULL COMMENT 'Último día del plazo de solicitud, incluido (NULL = no se conoce)' AFTER inicio_solicitud;
ALTER TABLE convocatoria_aud
    ADD COLUMN inicio_solicitud DATE NULL COMMENT 'Valor en esta revisión',
    ADD COLUMN fin_solicitud    DATE NULL COMMENT 'Valor en esta revisión';

CREATE TABLE preferencia_aviso (
    usuario_id         BIGINT      NOT NULL COMMENT 'Usuario (usuario)',
    plazos             BOOLEAN     NOT NULL DEFAULT 0 COMMENT 'Avisar cuando se abre o va a cerrar el plazo de una convocatoria de sus oposiciones',
    plan_semanal       BOOLEAN     NOT NULL DEFAULT 0 COMMENT 'Recordar cada lunes los temas de la semana de su plan de estudio',
    fecha_modificacion DATETIME(6) NOT NULL COMMENT 'Último cambio (UTC)',
    CONSTRAINT pk_preferencia_aviso PRIMARY KEY (usuario_id),
    CONSTRAINT fk_preferencia_aviso_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) COMMENT = 'Avisos programados por Telegram que quiere cada usuario (sin fila = ninguno)';

CREATE TABLE aviso_enviado (
    usuario_id BIGINT       NOT NULL COMMENT 'Usuario avisado (usuario)',
    clave      VARCHAR(100) NOT NULL COMMENT 'Qué se avisó (p. ej. PLAZO_ABRE:12, PLAN:3:2026-12-07): no se repite',
    fecha      DATETIME(6)  NOT NULL COMMENT 'Cuándo se envió (UTC)',
    CONSTRAINT pk_aviso_enviado PRIMARY KEY (usuario_id, clave),
    CONSTRAINT fk_aviso_enviado_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) COMMENT = 'Avisos programados ya enviados, para no repetirlos si la tarea se ejecuta dos veces';
