-- =============================================================================
-- V1: catálogos (tablas cat_*). Textos repetidos del dominio enlazados por FK.
-- Los id de cada valor son fijos: el código Java los referencia por constante.
-- Las FK de creado_por / modificado_por hacia usuario se añaden en V2.
-- =============================================================================

CREATE TABLE cat_nivel_oposicion (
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
    CONSTRAINT pk_cat_nivel_oposicion PRIMARY KEY (id),
    CONSTRAINT uk_cat_nivel_oposicion_codigo UNIQUE (codigo)
) COMMENT = 'Niveles (subgrupos) de las oposiciones';

INSERT INTO cat_nivel_oposicion (id, codigo, nombre, orden) VALUES
    (1, 'A1', 'Subgrupo A1', 1),
    (2, 'A2', 'Subgrupo A2', 2),
    (3, 'B', 'Grupo B', 3),
    (4, 'C1', 'Subgrupo C1', 4),
    (5, 'C2', 'Subgrupo C2', 5),
    (6, 'E', 'Agrupaciones profesionales (E)', 6);

CREATE TABLE cat_rol (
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
    CONSTRAINT pk_cat_rol PRIMARY KEY (id),
    CONSTRAINT uk_cat_rol_codigo UNIQUE (codigo)
) COMMENT = 'Roles de usuario de la aplicación';

INSERT INTO cat_rol (id, codigo, nombre, orden) VALUES
    (1, 'OPOSITOR', 'Opositor', 1),
    (2, 'EMPRESA', 'Empresa', 2),
    (3, 'ADMINISTRADOR', 'Administrador', 3);

CREATE TABLE cat_estado_usuario (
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
    CONSTRAINT pk_cat_estado_usuario PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_usuario_codigo UNIQUE (codigo)
) COMMENT = 'Estados posibles de una cuenta de usuario';

INSERT INTO cat_estado_usuario (id, codigo, nombre, orden) VALUES
    (1, 'ACTIVO', 'Activo', 1),
    (2, 'SUSPENDIDO', 'Suspendido', 2),
    (3, 'ANONIMIZADO', 'Anonimizado', 3);

CREATE TABLE cat_estado_empresa (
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
    CONSTRAINT pk_cat_estado_empresa PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_empresa_codigo UNIQUE (codigo)
) COMMENT = 'Estados de verificación de una empresa';

INSERT INTO cat_estado_empresa (id, codigo, nombre, orden) VALUES
    (1, 'PENDIENTE_VERIFICACION', 'Pendiente de verificación', 1),
    (2, 'VERIFICADA', 'Verificada', 2),
    (3, 'RECHAZADA', 'Rechazada', 3),
    (4, 'SUSPENDIDA', 'Suspendida', 4);

CREATE TABLE cat_estado_pregunta (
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
    CONSTRAINT pk_cat_estado_pregunta PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_pregunta_codigo UNIQUE (codigo)
) COMMENT = 'Estados del ciclo de vida de una pregunta';

INSERT INTO cat_estado_pregunta (id, codigo, nombre, orden) VALUES
    (1, 'BORRADOR', 'Borrador', 1),
    (2, 'PENDIENTE', 'Pendiente', 2),
    (3, 'ACTIVA', 'Activa', 3),
    (4, 'EN_REVISION', 'En revisión', 4),
    (5, 'RETIRADA', 'Retirada', 5);

CREATE TABLE cat_tipo_pregunta (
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
    CONSTRAINT pk_cat_tipo_pregunta PRIMARY KEY (id),
    CONSTRAINT uk_cat_tipo_pregunta_codigo UNIQUE (codigo)
) COMMENT = 'Tipos de pregunta';

INSERT INTO cat_tipo_pregunta (id, codigo, nombre, orden) VALUES
    (1, 'TEST', 'Test', 1),
    (2, 'DESARROLLO', 'Desarrollo', 2);

CREATE TABLE cat_visibilidad (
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
    CONSTRAINT pk_cat_visibilidad PRIMARY KEY (id),
    CONSTRAINT uk_cat_visibilidad_codigo UNIQUE (codigo)
) COMMENT = 'Niveles de visibilidad de preguntas, categorías y plantillas';

INSERT INTO cat_visibilidad (id, codigo, nombre, orden) VALUES
    (1, 'PRIVADA', 'Privada', 1),
    (2, 'EMPRESA', 'Empresa', 2),
    (3, 'PUBLICA', 'Pública', 3);

CREATE TABLE cat_origen_pregunta (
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
    CONSTRAINT pk_cat_origen_pregunta PRIMARY KEY (id),
    CONSTRAINT uk_cat_origen_pregunta_codigo UNIQUE (codigo)
) COMMENT = 'Origen o fuente de una pregunta';

INSERT INTO cat_origen_pregunta (id, codigo, nombre, orden) VALUES
    (1, 'OFICIAL', 'Examen oficial', 1),
    (2, 'PROPIA', 'Propia', 2),
    (3, 'ACADEMIA', 'Academia', 3),
    (4, 'LIBRO', 'Libro', 4),
    (5, 'OTRO', 'Otro', 5);

CREATE TABLE cat_dificultad (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    codigo             VARCHAR(40)  NOT NULL COMMENT 'Código estable usado por el código y la API',
    nombre             VARCHAR(100) NOT NULL COMMENT 'Nombre legible para mostrar',
    descripcion        VARCHAR(255) NULL     COMMENT 'Descripción opcional',
    orden              INT          NOT NULL DEFAULT 0 COMMENT 'Orden de presentación',
    activo             BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'Si el valor puede usarse en registros nuevos',
    acierto_minimo     DECIMAL(5,2) NOT NULL COMMENT 'Porcentaje de acierto mínimo (incluido) de este nivel',
    acierto_maximo     DECIMAL(5,2) NOT NULL COMMENT 'Porcentaje de acierto máximo (incluido) de este nivel',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_cat_dificultad PRIMARY KEY (id),
    CONSTRAINT uk_cat_dificultad_codigo UNIQUE (codigo)
) COMMENT = 'Niveles de dificultad calculados a partir del porcentaje de acierto';

INSERT INTO cat_dificultad (id, codigo, nombre, orden, acierto_minimo, acierto_maximo) VALUES
    (1, 'MUY_FACIL', 'Muy fácil', 1, 85.00, 100.00),
    (2, 'FACIL', 'Fácil', 2, 70.00, 84.99),
    (3, 'MEDIA', 'Media', 3, 45.00, 69.99),
    (4, 'DIFICIL', 'Difícil', 4, 25.00, 44.99),
    (5, 'MUY_DIFICIL', 'Muy difícil', 5, 0.00, 24.99);

CREATE TABLE cat_motivo_reporte (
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
    CONSTRAINT pk_cat_motivo_reporte PRIMARY KEY (id),
    CONSTRAINT uk_cat_motivo_reporte_codigo UNIQUE (codigo)
) COMMENT = 'Motivos por los que se puede reportar una pregunta';

INSERT INTO cat_motivo_reporte (id, codigo, nombre, orden) VALUES
    (1, 'MAL_FORMULADA', 'Mal formulada', 1),
    (2, 'RESPUESTA_INCORRECTA', 'Respuesta incorrecta', 2),
    (3, 'OBSOLETA', 'Obsoleta', 3),
    (4, 'DUPLICADA', 'Duplicada', 4),
    (5, 'CONTENIDO_INADECUADO', 'Contenido inadecuado', 5),
    (6, 'DERECHOS_DE_AUTOR', 'Derechos de autor', 6),
    (7, 'OTRO', 'Otro', 7);

CREATE TABLE cat_estado_reporte (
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
    CONSTRAINT pk_cat_estado_reporte PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_reporte_codigo UNIQUE (codigo)
) COMMENT = 'Estados de un reporte de pregunta';

INSERT INTO cat_estado_reporte (id, codigo, nombre, orden) VALUES
    (1, 'ABIERTO', 'Abierto', 1),
    (2, 'EN_REVISION', 'En revisión', 2),
    (3, 'RESUELTO', 'Resuelto', 3);

CREATE TABLE cat_resolucion_reporte (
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
    CONSTRAINT pk_cat_resolucion_reporte PRIMARY KEY (id),
    CONSTRAINT uk_cat_resolucion_reporte_codigo UNIQUE (codigo)
) COMMENT = 'Resoluciones posibles de un reporte';

INSERT INTO cat_resolucion_reporte (id, codigo, nombre, orden) VALUES
    (1, 'DESCARTADO', 'Descartado', 1),
    (2, 'CORREGIDA', 'Corregida', 2),
    (3, 'RETIRADA', 'Retirada', 3);

CREATE TABLE cat_tipo_enlace (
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
    CONSTRAINT pk_cat_tipo_enlace PRIMARY KEY (id),
    CONSTRAINT uk_cat_tipo_enlace_codigo UNIQUE (codigo)
) COMMENT = 'Tipos de enlace asociados a una convocatoria';

INSERT INTO cat_tipo_enlace (id, codigo, nombre, orden) VALUES
    (1, 'BOE', 'BOE', 1),
    (2, 'BASES', 'Bases', 2),
    (3, 'WEB_OFICIAL', 'Web oficial', 3),
    (4, 'TEMARIO', 'Temario', 4),
    (5, 'OTRO', 'Otro', 5);

CREATE TABLE cat_tipo_dato_convocatoria (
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
    CONSTRAINT pk_cat_tipo_dato_convocatoria PRIMARY KEY (id),
    CONSTRAINT uk_cat_tipo_dato_convocatoria_codigo UNIQUE (codigo)
) COMMENT = 'Tipos de dato de interés de una convocatoria';

INSERT INTO cat_tipo_dato_convocatoria (id, codigo, nombre, orden) VALUES
    (1, 'TITULACION', 'Titulación', 1),
    (2, 'TASA', 'Tasa', 2),
    (3, 'PLAZO_SOLICITUD', 'Plazo de solicitud', 3),
    (4, 'FASES', 'Fases', 4),
    (5, 'OTRO', 'Otro', 5);

CREATE TABLE cat_tipo_examen (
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
    CONSTRAINT pk_cat_tipo_examen PRIMARY KEY (id),
    CONSTRAINT uk_cat_tipo_examen_codigo UNIQUE (codigo)
) COMMENT = 'Tipos de examen';

INSERT INTO cat_tipo_examen (id, codigo, nombre, orden) VALUES
    (1, 'TEST', 'Test', 1),
    (2, 'DESARROLLO', 'Desarrollo', 2),
    (3, 'MIXTO', 'Mixto', 3);

CREATE TABLE cat_modo_examen (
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
    CONSTRAINT pk_cat_modo_examen PRIMARY KEY (id),
    CONSTRAINT uk_cat_modo_examen_codigo UNIQUE (codigo)
) COMMENT = 'Modos de realización de un examen';

INSERT INTO cat_modo_examen (id, codigo, nombre, orden) VALUES
    (1, 'ESTUDIO', 'Estudio', 1),
    (2, 'SIMULACRO', 'Simulacro', 2);

CREATE TABLE cat_estado_intento (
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
    CONSTRAINT pk_cat_estado_intento PRIMARY KEY (id),
    CONSTRAINT uk_cat_estado_intento_codigo UNIQUE (codigo)
) COMMENT = 'Estados de un intento de examen';

INSERT INTO cat_estado_intento (id, codigo, nombre, orden) VALUES
    (1, 'EN_CURSO', 'En curso', 1),
    (2, 'FINALIZADO', 'Finalizado', 2),
    (3, 'ABANDONADO', 'Abandonado', 3);

CREATE TABLE cat_origen_respuesta (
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
    CONSTRAINT pk_cat_origen_respuesta PRIMARY KEY (id),
    CONSTRAINT uk_cat_origen_respuesta_codigo UNIQUE (codigo)
) COMMENT = 'Contexto en el que el usuario respondió una pregunta';

INSERT INTO cat_origen_respuesta (id, codigo, nombre, orden) VALUES
    (1, 'ALEATORIA', 'Pregunta aleatoria', 1),
    (2, 'EXAMEN', 'Examen', 2),
    (3, 'REPASO', 'Repaso', 3);

CREATE TABLE cat_tipo_token (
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
    CONSTRAINT pk_cat_tipo_token PRIMARY KEY (id),
    CONSTRAINT uk_cat_tipo_token_codigo UNIQUE (codigo)
) COMMENT = 'Tipos de token de un solo uso';

INSERT INTO cat_tipo_token (id, codigo, nombre, orden) VALUES
    (1, 'VINCULACION_TELEGRAM', 'Vinculación con Telegram', 1),
    (2, 'ACCESO_UNICO', 'Enlace de acceso único', 2);

CREATE TABLE cat_origen_cambio (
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
    CONSTRAINT pk_cat_origen_cambio PRIMARY KEY (id),
    CONSTRAINT uk_cat_origen_cambio_codigo UNIQUE (codigo)
) COMMENT = 'Canal por el que se produjo un cambio auditado';

INSERT INTO cat_origen_cambio (id, codigo, nombre, orden) VALUES
    (1, 'WEB', 'Web', 1),
    (2, 'API', 'API', 2),
    (3, 'TELEGRAM', 'Telegram', 3),
    (4, 'IMPORTACION', 'Importación', 4),
    (5, 'SISTEMA', 'Sistema', 5);

CREATE TABLE cat_formato_importacion (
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
    CONSTRAINT pk_cat_formato_importacion PRIMARY KEY (id),
    CONSTRAINT uk_cat_formato_importacion_codigo UNIQUE (codigo)
) COMMENT = 'Formatos de fichero admitidos para importar preguntas';

INSERT INTO cat_formato_importacion (id, codigo, nombre, orden) VALUES
    (1, 'CSV', 'CSV', 1),
    (2, 'EXCEL', 'Excel', 2),
    (3, 'AIKEN', 'Aiken', 3),
    (4, 'GIFT', 'GIFT', 4);
