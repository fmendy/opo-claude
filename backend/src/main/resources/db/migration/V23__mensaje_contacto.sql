-- Formulario «Contacta con nosotros» del pie de página: el mensaje queda en una bandeja de la
-- administración (aviso en el panel, como la cola de revisión). No se audita con Envers: es
-- un dato personal que se borra con la cuenta (ServicioBajaCuenta) y se exporta (RGPD).
CREATE TABLE mensaje_contacto (
    id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id       BIGINT        NULL     COMMENT 'Usuario que lo envía con sesión (usuario); NULL sin cuenta',
    nombre           VARCHAR(200)  NULL     COMMENT 'Nombre que indica quien escribe',
    email            VARCHAR(254)  NULL     COMMENT 'Email para responder (opcional)',
    asunto           VARCHAR(200)  NOT NULL COMMENT 'Asunto',
    mensaje          TEXT          NOT NULL COMMENT 'Texto del mensaje',
    atendido         BOOLEAN       NOT NULL DEFAULT 0 COMMENT 'Si la administración ya lo ha atendido',
    nota             VARCHAR(1000) NULL     COMMENT 'Nota interna de la administración al atenderlo',
    atendido_por     BIGINT        NULL     COMMENT 'Administrador que lo atendió (usuario)',
    fecha_atencion   DATETIME(6)   NULL     COMMENT 'Cuándo se atendió (UTC)',
    fecha_creacion   DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha del mensaje (UTC)',
    CONSTRAINT pk_mensaje_contacto PRIMARY KEY (id),
    CONSTRAINT fk_mensaje_contacto_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_mensaje_contacto_atendido_por FOREIGN KEY (atendido_por) REFERENCES usuario (id)
) COMMENT = 'Mensajes del formulario de contacto';

CREATE INDEX ix_mensaje_contacto_atendido ON mensaje_contacto (atendido, fecha_creacion);
CREATE INDEX ix_mensaje_contacto_usuario ON mensaje_contacto (usuario_id);
