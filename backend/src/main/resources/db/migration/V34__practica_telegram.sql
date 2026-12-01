-- Practicar desde el bot de Telegram: las respuestas cuentan igual que las de la web (estadísticas,
-- repaso, racha...) y llevan el canal por el que llegaron. Cada pregunta enviada por el bot se guarda
-- para corregirla al pulsar un botón (el callback_data de Telegram solo admite 64 bytes).

CREATE TABLE cat_canal_respuesta (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    codigo             VARCHAR(40)  NOT NULL COMMENT 'Código estable usado por el código y la API',
    nombre             VARCHAR(100) NOT NULL COMMENT 'Nombre legible para mostrar',
    descripcion        VARCHAR(255) NULL     COMMENT 'Descripción opcional',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Orden de presentación',
    activo             BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'Si el valor puede usarse en registros nuevos',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_cat_canal_respuesta PRIMARY KEY (id),
    CONSTRAINT uk_cat_canal_respuesta_codigo UNIQUE (codigo),
    CONSTRAINT fk_cat_canal_respuesta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_cat_canal_respuesta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Por dónde llegó una respuesta: la web o el bot de Telegram';

INSERT INTO cat_canal_respuesta (id, codigo, nombre, orden) VALUES
    (1, 'WEB', 'Web', 1),
    (2, 'TELEGRAM', 'Bot de Telegram', 2);

ALTER TABLE respuesta_usuario
    ADD COLUMN canal_id BIGINT NOT NULL DEFAULT 1 COMMENT 'Canal por el que llegó (cat_canal_respuesta)' AFTER origen_id,
    ADD CONSTRAINT fk_respuesta_usuario_canal FOREIGN KEY (canal_id) REFERENCES cat_canal_respuesta (id);

CREATE TABLE pregunta_bot (
    id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria (va en los botones)',
    usuario_id          BIGINT       NOT NULL COMMENT 'Usuario al que se envió (usuario)',
    chat_id             BIGINT       NOT NULL COMMENT 'Chat de Telegram al que se envió',
    mensaje_id          BIGINT       NULL     COMMENT 'Mensaje de Telegram con la pregunta (para editarlo al corregir)',
    pregunta_id         BIGINT       NOT NULL COMMENT 'Pregunta enviada (pregunta)',
    pregunta_version_id BIGINT       NOT NULL COMMENT 'Versión mostrada, contra la que se corrige (pregunta_version)',
    orden_opciones      VARCHAR(200) NOT NULL COMMENT 'Ids de las opciones en el orden mostrado (A, B, C...), separados por comas',
    modo                VARCHAR(20)  NOT NULL COMMENT 'REPASO o PRACTICA: de dónde sale la siguiente',
    oposicion_id        BIGINT       NULL     COMMENT 'Oposición de la práctica, para la siguiente (oposicion)',
    dudosa              BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Si el usuario marcó «Dudo»',
    fecha_envio         DATETIME(6)  NOT NULL COMMENT 'Cuándo se envió (UTC)',
    opcion_id           BIGINT       NULL     COMMENT 'Opción elegida (NULL = en blanco o sin responder)',
    fecha_respuesta     DATETIME(6)  NULL     COMMENT 'Cuándo respondió (NULL = aún no)',
    CONSTRAINT pk_pregunta_bot PRIMARY KEY (id),
    CONSTRAINT fk_pregunta_bot_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_pregunta_bot_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id),
    CONSTRAINT fk_pregunta_bot_version FOREIGN KEY (pregunta_version_id) REFERENCES pregunta_version (id),
    CONSTRAINT fk_pregunta_bot_oposicion FOREIGN KEY (oposicion_id) REFERENCES oposicion (id)
) COMMENT = 'Preguntas enviadas por el bot de Telegram, pendientes o respondidas (datos personales: sin Envers)';

CREATE INDEX ix_pregunta_bot_usuario ON pregunta_bot (usuario_id, fecha_envio);
