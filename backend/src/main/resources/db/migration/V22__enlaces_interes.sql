-- Enlaces de interés del pie de página (BOE, INAP, normativa, recursos), agrupados en
-- categorías que mantiene la administración. Auditados como el resto del contenido.
CREATE TABLE categoria_enlace (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    nombre             VARCHAR(100) NOT NULL COMMENT 'Nombre de la categoría (título de la columna en el pie)',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Orden de presentación',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_categoria_enlace PRIMARY KEY (id),
    CONSTRAINT uk_categoria_enlace_nombre UNIQUE (nombre),
    CONSTRAINT fk_categoria_enlace_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_categoria_enlace_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Categorías de los enlaces de interés';

CREATE TABLE enlace_interes (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    categoria_id       BIGINT       NOT NULL COMMENT 'Categoría (categoria_enlace)',
    titulo             VARCHAR(200) NOT NULL COMMENT 'Texto del enlace',
    url                VARCHAR(500) NOT NULL COMMENT 'Dirección http o https',
    descripcion        VARCHAR(500) NULL     COMMENT 'Explicación breve (se muestra como ayuda)',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Orden dentro de la categoría',
    activo             BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'Si se muestra en el pie',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_enlace_interes PRIMARY KEY (id),
    CONSTRAINT fk_enlace_interes_categoria FOREIGN KEY (categoria_id) REFERENCES categoria_enlace (id),
    CONSTRAINT fk_enlace_interes_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_enlace_interes_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Enlaces de interés del pie de página';

CREATE INDEX ix_enlace_interes_categoria ON enlace_interes (categoria_id, activo, orden);

CREATE TABLE categoria_enlace_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    nombre             VARCHAR(100) NULL COMMENT 'Valor en esta revisión',
    orden              INT          NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_categoria_enlace_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_categoria_enlace_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de categoria_enlace';

CREATE TABLE enlace_interes_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    categoria_id       BIGINT       NULL COMMENT 'Valor en esta revisión',
    titulo             VARCHAR(200) NULL COMMENT 'Valor en esta revisión',
    url                VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    descripcion        VARCHAR(500) NULL COMMENT 'Valor en esta revisión',
    orden              INT          NULL COMMENT 'Valor en esta revisión',
    activo             BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_enlace_interes_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_enlace_interes_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de enlace_interes';

INSERT INTO categoria_enlace (id, nombre, orden) VALUES
    (1, 'Boletines y normativa', 1),
    (2, 'Convocatorias y empleo público', 2),
    (3, 'Recursos', 3);

INSERT INTO enlace_interes (id, categoria_id, titulo, url, descripcion, orden) VALUES
    (1, 1, 'Boletín Oficial del Estado', 'https://www.boe.es/', 'Convocatorias, listas de admitidos, nombramientos y normativa.', 1),
    (2, 1, 'Códigos electrónicos del BOE', 'https://www.boe.es/biblioteca_juridica/', 'Normativa consolidada agrupada por materias, en PDF y ePub.', 2),
    (3, 1, 'Constitución Española', 'https://www.boe.es/buscar/act.php?id=BOE-A-1978-31229', 'Texto consolidado.', 3),
    (4, 1, 'Ley 39/2015, del Procedimiento Administrativo Común', 'https://www.boe.es/buscar/act.php?id=BOE-A-2015-10565', 'Texto consolidado.', 4),
    (5, 1, 'Ley 40/2015, de Régimen Jurídico del Sector Público', 'https://www.boe.es/buscar/act.php?id=BOE-A-2015-10566', 'Texto consolidado.', 5),
    (6, 1, 'Estatuto Básico del Empleado Público', 'https://www.boe.es/buscar/act.php?id=BOE-A-2015-11719', 'Real Decreto Legislativo 5/2015, texto consolidado.', 6),
    (7, 2, 'INAP: selección', 'https://www.inap.es/es/seleccion', 'Procesos selectivos que gestiona el Instituto Nacional de Administración Pública.', 1),
    (8, 2, 'INAP: procesos selectivos en vigor', 'https://www.inap.es/es/seleccion/procesos-selectivos-de-cuerposescalas-generales', 'Convocatorias abiertas de cuerpos y escalas generales.', 2),
    (9, 2, 'Empleo público (administracion.gob.es)', 'https://administracion.gob.es/empleopublico', 'Buscador de convocatorias de todas las administraciones.', 3),
    (10, 3, 'INAP: material de apoyo para oposiciones', 'https://www.inap.es/es/seleccion/material-de-apoyo-para-oposiciones', 'Exámenes y plantillas de convocatorias anteriores.', 1),
    (11, 3, 'Diccionario panhispánico del español jurídico', 'https://dpej.rae.es/', 'Definiciones de términos jurídicos.', 2);

INSERT INTO categoria_enlace_aud (id, revision_id, tipo_revision, nombre, orden, fecha_creacion)
SELECT id, 1, 0, nombre, orden, fecha_creacion FROM categoria_enlace;

INSERT INTO enlace_interes_aud (id, revision_id, tipo_revision, categoria_id, titulo, url, descripcion, orden, activo, fecha_creacion)
SELECT id, 1, 0, categoria_id, titulo, url, descripcion, orden, activo, fecha_creacion FROM enlace_interes;
