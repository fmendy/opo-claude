-- Fase 3: repetición espaciada (plan §4.6 y §7.5). Datos de uso de gran volumen, como
-- respuesta_usuario: sin columnas de auditoría ni historial Envers.
CREATE TABLE repaso_pregunta (
    id                     BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id             BIGINT       NOT NULL COMMENT 'Usuario (usuario)',
    pregunta_id            BIGINT       NOT NULL COMMENT 'Pregunta (pregunta)',
    caja                   INT          NOT NULL COMMENT 'Caja de Leitner, de 1 a 5 (intervalos base 1, 3, 7, 14 y 30 días)',
    facilidad              DECIMAL(4,2) NOT NULL COMMENT 'Factor de facilidad SM-2 (entre 1,30 y 3,00; empieza en 2,50)',
    intervalo_dias         INT          NOT NULL COMMENT 'Días hasta la próxima revisión',
    proxima_revision       DATETIME(6)  NOT NULL COMMENT 'Cuándo toca repasarla (UTC)',
    aciertos_consecutivos  INT          NOT NULL DEFAULT 0 COMMENT 'Aciertos seguidos desde el último fallo',
    aciertos               INT          NOT NULL DEFAULT 0 COMMENT 'Aciertos totales',
    fallos                 INT          NOT NULL DEFAULT 0 COMMENT 'Fallos totales (incluye en blanco)',
    ultimo_acierto         BOOLEAN      NOT NULL COMMENT 'Si la última respuesta fue correcta («Mis falladas» = no)',
    fecha_ultima_respuesta DATETIME(6)  NOT NULL COMMENT 'Última respuesta (UTC)',
    CONSTRAINT pk_repaso_pregunta PRIMARY KEY (id),
    CONSTRAINT uk_repaso_pregunta_usuario_pregunta UNIQUE (usuario_id, pregunta_id),
    CONSTRAINT fk_repaso_pregunta_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_repaso_pregunta_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id),
    CONSTRAINT ck_repaso_pregunta_caja CHECK (caja BETWEEN 1 AND 5)
) COMMENT = 'Estado de repetición espaciada de cada pregunta para cada usuario';

CREATE INDEX ix_repaso_pregunta_pendientes ON repaso_pregunta (usuario_id, proxima_revision);
CREATE INDEX ix_repaso_pregunta_falladas ON repaso_pregunta (usuario_id, ultimo_acierto, fecha_ultima_respuesta);
