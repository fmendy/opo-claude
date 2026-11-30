-- Temas del temario base que cubren cada tema del programa oficial de una convocatoria, e imágenes de
-- contenido (capturas de los cuestionarios oficiales) que los enunciados de las secciones citan por su clave.

CREATE TABLE convocatoria_programa_tema (
    convocatoria_programa_id BIGINT NOT NULL COMMENT 'Tema del programa oficial (convocatoria_programa)',
    tema_id                  BIGINT NOT NULL COMMENT 'Tema del temario base que lo cubre (tema)',
    CONSTRAINT pk_convocatoria_programa_tema PRIMARY KEY (convocatoria_programa_id, tema_id),
    CONSTRAINT fk_convocatoria_programa_tema_programa FOREIGN KEY (convocatoria_programa_id) REFERENCES convocatoria_programa (id),
    CONSTRAINT fk_convocatoria_programa_tema_tema FOREIGN KEY (tema_id) REFERENCES tema (id)
) COMMENT = 'Temas del temario base que cubren un tema del programa oficial (se guardan con él)';

CREATE TABLE convocatoria_programa_tema_aud (
    revision_id              BIGINT  NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision            TINYINT NULL     COMMENT '0 alta, 2 baja de la relación',
    convocatoria_programa_id BIGINT  NOT NULL COMMENT 'Tema del programa oficial',
    tema_id                  BIGINT  NOT NULL COMMENT 'Tema del temario base',
    CONSTRAINT pk_convocatoria_programa_tema_aud PRIMARY KEY (revision_id, convocatoria_programa_id, tema_id),
    CONSTRAINT fk_convocatoria_programa_tema_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de convocatoria_programa_tema';

CREATE TABLE imagen_contenido (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    clave             VARCHAR(100) NOT NULL COMMENT 'Clave estable con la que la citan los enunciados: ![texto](imagen:clave)',
    tipo_mime         VARCHAR(50)  NOT NULL COMMENT 'Tipo de la imagen (image/png, image/jpeg o image/webp)',
    datos             MEDIUMBLOB   NOT NULL COMMENT 'Contenido de la imagen',
    texto_alternativo TEXT         NOT NULL COMMENT 'Descripción para lectores de pantalla (lo que muestra la captura)',
    huella            CHAR(64)     NOT NULL COMMENT 'SHA-256 del contenido (para saber si cambia al cargar un paquete)',
    fecha_creacion    DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    fecha_modificacion DATETIME(6) NULL     COMMENT 'Fecha de la última sustitución (UTC)',
    CONSTRAINT pk_imagen_contenido PRIMARY KEY (id),
    CONSTRAINT uk_imagen_contenido_clave UNIQUE (clave)
) COMMENT = 'Imágenes del contenido institucional (capturas de cuestionarios oficiales); llegan con los paquetes';
