-- =============================================================================
-- V7: respuestas de los usuarios. Fuente de todas las estadísticas.
-- Registro de solo inserción y gran volumen: sin historial Envers ni columnas de
-- auditoría (quién y cuándo son usuario_id y fecha). usuario_id admite NULL para
-- romper el vínculo al anonimizar una cuenta (RGPD) sin perder las estadísticas
-- agregadas de cada pregunta.
-- =============================================================================

CREATE TABLE respuesta_usuario (
    id                  BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id          BIGINT      NULL     COMMENT 'Usuario que respondió; NULL tras anonimizar la cuenta (usuario)',
    pregunta_version_id BIGINT      NOT NULL COMMENT 'Versión exacta que se contestó (pregunta_version)',
    opcion_id           BIGINT      NULL     COMMENT 'Opción elegida; NULL = en blanco (opcion_respuesta)',
    acierto             BOOLEAN     NOT NULL COMMENT 'Si la opción elegida era la correcta',
    origen_id           BIGINT      NOT NULL COMMENT 'Contexto: ALEATORIA, EXAMEN o REPASO (cat_origen_respuesta)',
    intento_id          BIGINT      NULL     COMMENT 'Intento de examen, si lo hay (FK en la fase 2)',
    tiempo_ms           INT         NULL     COMMENT 'Tiempo que tardó en responder, en milisegundos',
    fecha               DATETIME(6) NOT NULL COMMENT 'Instante de la respuesta (UTC)',
    CONSTRAINT pk_respuesta_usuario PRIMARY KEY (id),
    CONSTRAINT fk_respuesta_usuario_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_respuesta_usuario_version FOREIGN KEY (pregunta_version_id) REFERENCES pregunta_version (id),
    CONSTRAINT fk_respuesta_usuario_opcion FOREIGN KEY (opcion_id) REFERENCES opcion_respuesta (id),
    CONSTRAINT fk_respuesta_usuario_origen FOREIGN KEY (origen_id) REFERENCES cat_origen_respuesta (id)
) COMMENT = 'Respuestas de los usuarios registrados (los anónimos no se guardan)';

-- Índices pensados desde el inicio para estadísticas y para evitar repeticiones (plan §11).
CREATE INDEX ix_respuesta_usuario_fecha ON respuesta_usuario (usuario_id, fecha);
CREATE INDEX ix_respuesta_usuario_version ON respuesta_usuario (usuario_id, pregunta_version_id);
CREATE INDEX ix_respuesta_version ON respuesta_usuario (pregunta_version_id, acierto);
