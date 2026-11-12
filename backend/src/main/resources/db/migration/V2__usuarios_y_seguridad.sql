-- =============================================================================
-- V2: usuarios, roles, tokens y consentimientos.
-- Incluye los usuarios fijos del sistema y las FK de auditoría de los catálogos.
-- =============================================================================

CREATE TABLE usuario (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    nick               VARCHAR(40)  NOT NULL COMMENT 'Nombre público del usuario, único',
    email              VARCHAR(255) NULL     COMMENT 'Correo electrónico opcional y único',
    alias_telegram     VARCHAR(64)  NULL     COMMENT 'Alias de Telegram en el último acceso (solo informativo)',
    telegram_chat_id   BIGINT       NULL     COMMENT 'Identificador del chat de Telegram, único; identifica al usuario',
    estado_id          BIGINT       NOT NULL COMMENT 'Estado de la cuenta (cat_estado_usuario)',
    hash_password      VARCHAR(255) NULL     COMMENT 'Hash Argon2id de la contraseña (solo con registro por email)',
    email_verificado   BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Si el email ha sido verificado',
    ultimo_acceso      DATETIME(6)  NULL     COMMENT 'Fecha del último acceso (UTC)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_usuario PRIMARY KEY (id),
    CONSTRAINT uk_usuario_nick UNIQUE (nick),
    CONSTRAINT uk_usuario_email UNIQUE (email),
    CONSTRAINT uk_usuario_telegram_chat_id UNIQUE (telegram_chat_id),
    CONSTRAINT fk_usuario_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_usuario (id),
    CONSTRAINT fk_usuario_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_usuario_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Usuarios registrados (opositores, empresas y administradores). Los anónimos no se guardan';

-- Usuarios fijos: 1 = proceso automático del sistema, 2 = autor genérico tras anonimizar (RGPD).
INSERT INTO usuario (id, nick, estado_id) VALUES
    (1, 'sistema', 1),
    (2, 'usuario-eliminado', 3);

CREATE TABLE usuario_rol (
    usuario_id BIGINT NOT NULL COMMENT 'Usuario (usuario)',
    rol_id     BIGINT NOT NULL COMMENT 'Rol asignado (cat_rol)',
    CONSTRAINT pk_usuario_rol PRIMARY KEY (usuario_id, rol_id),
    CONSTRAINT fk_usuario_rol_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_usuario_rol_rol FOREIGN KEY (rol_id) REFERENCES cat_rol (id)
) COMMENT = 'Relación N:M entre usuarios y roles; un usuario puede acumular varios';

CREATE TABLE token_acceso (
    id               BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id       BIGINT      NULL     COMMENT 'Usuario al que da acceso (NULL en la vinculación de Telegram aún no completada)',
    tipo_id          BIGINT      NOT NULL COMMENT 'Tipo de token (cat_tipo_token)',
    hash_token       CHAR(64)    NOT NULL COMMENT 'SHA-256 en hexadecimal del token; el token en claro nunca se guarda',
    fecha_expiracion DATETIME(6) NOT NULL COMMENT 'Instante de caducidad (UTC)',
    usado            BOOLEAN     NOT NULL DEFAULT 0 COMMENT 'Si el token ya se ha canjeado',
    fecha_uso        DATETIME(6) NULL     COMMENT 'Instante en que se canjeó (UTC)',
    ip_origen        VARCHAR(45) NULL     COMMENT 'IP desde la que se solicitó el token',
    fecha_creacion   DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    CONSTRAINT pk_token_acceso PRIMARY KEY (id),
    CONSTRAINT uk_token_acceso_hash UNIQUE (hash_token),
    CONSTRAINT fk_token_acceso_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_token_acceso_tipo FOREIGN KEY (tipo_id) REFERENCES cat_tipo_token (id)
) COMMENT = 'Tokens de un solo uso (enlaces de acceso y vinculación con Telegram). Tabla técnica: sin historial Envers';

CREATE INDEX ix_token_acceso_expiracion ON token_acceso (fecha_expiracion);

CREATE TABLE token_refresco (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id       BIGINT       NOT NULL COMMENT 'Usuario propietario (usuario)',
    hash_token       CHAR(64)     NOT NULL COMMENT 'SHA-256 en hexadecimal del token de refresco',
    dispositivo      CHAR(36)     NOT NULL COMMENT 'Identificador de la sesión/dispositivo; agrupa la cadena de rotaciones',
    agente_usuario   VARCHAR(255) NULL     COMMENT 'User-Agent del cliente al iniciar sesión (informativo)',
    fecha_expiracion DATETIME(6)  NOT NULL COMMENT 'Instante de caducidad (UTC)',
    revocado         BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Si el token ya se ha rotado o revocado',
    fecha_creacion   DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    CONSTRAINT pk_token_refresco PRIMARY KEY (id),
    CONSTRAINT uk_token_refresco_hash UNIQUE (hash_token),
    CONSTRAINT fk_token_refresco_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) COMMENT = 'Tokens de refresco rotatorios. Reutilizar uno revocado revoca todo el dispositivo. Tabla técnica: sin historial Envers';

CREATE INDEX ix_token_refresco_dispositivo ON token_refresco (dispositivo);

CREATE TABLE consentimiento (
    id                 BIGINT      NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id         BIGINT      NOT NULL COMMENT 'Usuario que acepta o rechaza (usuario)',
    version_politica   VARCHAR(20) NOT NULL COMMENT 'Versión de la política de privacidad y términos',
    fecha              DATETIME(6) NOT NULL COMMENT 'Instante de la aceptación (UTC)',
    aceptado           BOOLEAN     NOT NULL COMMENT 'Si el usuario aceptó',
    creado_por         BIGINT      NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT      NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6) NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT      NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_consentimiento PRIMARY KEY (id),
    CONSTRAINT fk_consentimiento_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_consentimiento_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_consentimiento_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Aceptaciones versionadas de la política de privacidad y los términos (RGPD)';

-- FK de auditoría de los catálogos creados en V1.
ALTER TABLE cat_nivel_oposicion        ADD CONSTRAINT fk_cat_nivel_oposicion_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_nivel_oposicion_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_rol                    ADD CONSTRAINT fk_cat_rol_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_rol_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_estado_usuario         ADD CONSTRAINT fk_cat_estado_usuario_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_estado_usuario_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_estado_empresa         ADD CONSTRAINT fk_cat_estado_empresa_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_estado_empresa_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_estado_pregunta        ADD CONSTRAINT fk_cat_estado_pregunta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_estado_pregunta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_tipo_pregunta          ADD CONSTRAINT fk_cat_tipo_pregunta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_tipo_pregunta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_visibilidad            ADD CONSTRAINT fk_cat_visibilidad_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_visibilidad_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_origen_pregunta        ADD CONSTRAINT fk_cat_origen_pregunta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_origen_pregunta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_dificultad             ADD CONSTRAINT fk_cat_dificultad_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_dificultad_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_motivo_reporte         ADD CONSTRAINT fk_cat_motivo_reporte_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_motivo_reporte_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_estado_reporte         ADD CONSTRAINT fk_cat_estado_reporte_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_estado_reporte_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_resolucion_reporte     ADD CONSTRAINT fk_cat_resolucion_reporte_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_resolucion_reporte_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_tipo_enlace            ADD CONSTRAINT fk_cat_tipo_enlace_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_tipo_enlace_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_tipo_dato_convocatoria ADD CONSTRAINT fk_cat_tipo_dato_convocatoria_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_tipo_dato_convocatoria_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_tipo_examen            ADD CONSTRAINT fk_cat_tipo_examen_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_tipo_examen_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_modo_examen            ADD CONSTRAINT fk_cat_modo_examen_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_modo_examen_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_estado_intento         ADD CONSTRAINT fk_cat_estado_intento_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_estado_intento_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_origen_respuesta       ADD CONSTRAINT fk_cat_origen_respuesta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_origen_respuesta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_tipo_token             ADD CONSTRAINT fk_cat_tipo_token_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_tipo_token_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_origen_cambio          ADD CONSTRAINT fk_cat_origen_cambio_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_origen_cambio_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
ALTER TABLE cat_formato_importacion    ADD CONSTRAINT fk_cat_formato_importacion_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id), ADD CONSTRAINT fk_cat_formato_importacion_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id);
