-- =============================================================================
-- V11: exámenes (plan §2 "Exámenes", §4.5 y §7.2).
-- - Examen oficial: cuelga de una convocatoria y reproduce su configuración real.
--   Sus secciones (partes y supuestos) pueden ser obligatorias u optativas
--   ("resuelve N de M"), de test o de desarrollo.
-- - Plantilla de examen: la crea un usuario (o una empresa en la fase 4), con
--   preguntas fijas o reglas para un examen aleatorio.
-- - Intento: instantánea de las preguntas (versión exacta y orden de opciones),
--   respuestas, modo (estudio o simulacro) y nota.
-- Puntuación común: nota = aciertos·p_acierto − fallos·p_fallo − blancos·p_blanco.
-- =============================================================================

-- Preguntas que solo tienen sentido dentro de su examen (dependen del enunciado de
-- un supuesto o de una tabla): no salen en la práctica aleatoria.
ALTER TABLE pregunta
    ADD COLUMN solo_en_examen BOOLEAN NOT NULL DEFAULT 0
        COMMENT 'Depende del contexto de un examen (supuesto, tabla): no sale en la práctica aleatoria'
        AFTER fecha_revision_vigencia;
ALTER TABLE pregunta_aud
    ADD COLUMN solo_en_examen BOOLEAN NULL COMMENT 'Valor en esta revisión' AFTER fecha_revision_vigencia;

CREATE TABLE examen_oficial (
    id                    BIGINT        NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    convocatoria_id       BIGINT        NOT NULL COMMENT 'Convocatoria a la que pertenece (convocatoria)',
    titulo                VARCHAR(300)  NOT NULL COMMENT 'Título, p. ej. «Ejercicio único (modelo A)»',
    descripcion           TEXT          NULL     COMMENT 'Notas: preguntas anuladas, reservas, fuente...',
    tipo_examen_id        BIGINT        NOT NULL COMMENT 'TEST, DESARROLLO o MIXTO (cat_tipo_examen)',
    fecha                 DATE          NULL     COMMENT 'Fecha en que se celebró',
    duracion_minutos      INT           NULL     COMMENT 'Tiempo oficial del ejercicio',
    puntos_acierto        DECIMAL(8,4)  NOT NULL COMMENT 'Puntos por respuesta correcta',
    puntos_fallo          DECIMAL(8,4)  NOT NULL COMMENT 'Puntos que descuenta cada respuesta errónea',
    puntos_blanco         DECIMAL(8,4)  NOT NULL COMMENT 'Puntos que descuenta cada pregunta en blanco',
    supuestos_a_resolver  INT           NULL     COMMENT 'Cuántas secciones optativas hay que resolver (NULL = todas)',
    barajar_opciones      BOOLEAN       NOT NULL DEFAULT 0 COMMENT 'Si se barajan las opciones; por defecto se respeta el orden del cuestionario oficial',
    enlace_cuestionario   VARCHAR(500)  NULL     COMMENT 'URL del cuestionario original (PDF)',
    enlace_plantilla      VARCHAR(500)  NULL     COMMENT 'URL de la plantilla oficial de respuestas',
    publicado             BOOLEAN       NOT NULL DEFAULT 0 COMMENT 'Si lo ven los usuarios',
    creado_por            BIGINT        NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion        DATETIME(6)   NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por        BIGINT        NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion    DATETIME(6)   NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version               BIGINT        NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado             BOOLEAN       NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion     DATETIME(6)   NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_examen_oficial PRIMARY KEY (id),
    CONSTRAINT fk_examen_oficial_convocatoria FOREIGN KEY (convocatoria_id) REFERENCES convocatoria (id),
    CONSTRAINT fk_examen_oficial_tipo FOREIGN KEY (tipo_examen_id) REFERENCES cat_tipo_examen (id),
    CONSTRAINT fk_examen_oficial_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_examen_oficial_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Exámenes oficiales de una convocatoria';

CREATE INDEX ix_examen_oficial_convocatoria ON examen_oficial (convocatoria_id, eliminado);

CREATE TABLE examen_oficial_supuesto (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    examen_oficial_id  BIGINT       NOT NULL COMMENT 'Examen (examen_oficial)',
    numero             INT          NOT NULL COMMENT 'Orden de la sección en el examen',
    titulo             VARCHAR(200) NOT NULL COMMENT 'Título: «Primera parte», «Supuesto I»...',
    enunciado          TEXT         NULL     COMMENT 'Enunciado del supuesto o contexto común (tabla) de sus preguntas',
    tipo_id            BIGINT       NOT NULL COMMENT 'TEST o DESARROLLO (cat_tipo_pregunta)',
    obligatorio        BOOLEAN      NOT NULL DEFAULT 1 COMMENT 'FALSE = optativo: se eligen supuestos_a_resolver entre los optativos',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_examen_oficial_supuesto PRIMARY KEY (id),
    CONSTRAINT uk_examen_oficial_supuesto_numero UNIQUE (examen_oficial_id, numero),
    CONSTRAINT fk_examen_oficial_supuesto_examen FOREIGN KEY (examen_oficial_id) REFERENCES examen_oficial (id),
    CONSTRAINT fk_examen_oficial_supuesto_tipo FOREIGN KEY (tipo_id) REFERENCES cat_tipo_pregunta (id),
    CONSTRAINT fk_examen_oficial_supuesto_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_examen_oficial_supuesto_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Secciones de un examen oficial: partes y supuestos (de test o de desarrollo)';

CREATE TABLE examen_oficial_pregunta (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    examen_oficial_id  BIGINT       NOT NULL COMMENT 'Examen (examen_oficial)',
    pregunta_id        BIGINT       NOT NULL COMMENT 'Pregunta (pregunta); puede haber salido en varios exámenes',
    supuesto_id        BIGINT       NULL     COMMENT 'Sección a la que pertenece (examen_oficial_supuesto)',
    numero_orden       INT          NOT NULL COMMENT 'Posición en el examen',
    numero_original    VARCHAR(20)  NULL     COMMENT 'Número en el cuestionario oficial (p. ej. «13» o «R1» si es de reserva)',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_examen_oficial_pregunta PRIMARY KEY (id),
    CONSTRAINT uk_examen_oficial_pregunta_orden UNIQUE (examen_oficial_id, numero_orden),
    CONSTRAINT fk_examen_oficial_pregunta_examen FOREIGN KEY (examen_oficial_id) REFERENCES examen_oficial (id),
    CONSTRAINT fk_examen_oficial_pregunta_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id),
    CONSTRAINT fk_examen_oficial_pregunta_supuesto FOREIGN KEY (supuesto_id) REFERENCES examen_oficial_supuesto (id),
    CONSTRAINT fk_examen_oficial_pregunta_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_examen_oficial_pregunta_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Preguntas de cada examen oficial, en orden';

CREATE INDEX ix_examen_oficial_pregunta_pregunta ON examen_oficial_pregunta (pregunta_id);

CREATE TABLE plantilla_examen (
    id                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    autor_id           BIGINT       NOT NULL COMMENT 'Usuario que la creó (usuario)',
    empresa_id         BIGINT       NULL     COMMENT 'Empresa propietaria (FK en la fase 4)',
    visibilidad_id     BIGINT       NOT NULL COMMENT 'PRIVADA, EMPRESA o PUBLICA (cat_visibilidad)',
    titulo             VARCHAR(300) NOT NULL COMMENT 'Título',
    descripcion        TEXT         NULL     COMMENT 'Descripción opcional',
    aleatoria          BOOLEAN      NOT NULL COMMENT 'TRUE = genera las preguntas con sus reglas en cada intento',
    num_preguntas      INT          NOT NULL COMMENT 'Número de preguntas del examen',
    duracion_minutos   INT          NULL     COMMENT 'Tiempo del simulacro (NULL = sin límite)',
    puntos_acierto     DECIMAL(8,4) NOT NULL COMMENT 'Puntos por respuesta correcta',
    puntos_fallo       DECIMAL(8,4) NOT NULL COMMENT 'Puntos que descuenta cada respuesta errónea',
    puntos_blanco      DECIMAL(8,4) NOT NULL COMMENT 'Puntos que descuenta cada pregunta en blanco',
    creado_por         BIGINT       NULL     COMMENT 'Usuario que creó el registro (NULL si lo hizo el sistema)',
    fecha_creacion     DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)) COMMENT 'Fecha de creación (UTC)',
    modificado_por     BIGINT       NULL     COMMENT 'Usuario que hizo la última modificación',
    fecha_modificacion DATETIME(6)  NULL     COMMENT 'Fecha de la última modificación (UTC)',
    version            BIGINT       NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    eliminado          BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'Borrado lógico',
    fecha_eliminacion  DATETIME(6)  NULL     COMMENT 'Instante del borrado lógico (UTC)',
    CONSTRAINT pk_plantilla_examen PRIMARY KEY (id),
    CONSTRAINT fk_plantilla_examen_autor FOREIGN KEY (autor_id) REFERENCES usuario (id),
    CONSTRAINT fk_plantilla_examen_visibilidad FOREIGN KEY (visibilidad_id) REFERENCES cat_visibilidad (id),
    CONSTRAINT fk_plantilla_examen_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT fk_plantilla_examen_modificado_por FOREIGN KEY (modificado_por) REFERENCES usuario (id)
) COMMENT = 'Plantillas de examen de usuarios (o empresas): preguntas fijas o reglas aleatorias';

CREATE INDEX ix_plantilla_examen_autor ON plantilla_examen (autor_id, eliminado);
CREATE INDEX ix_plantilla_examen_visibilidad ON plantilla_examen (visibilidad_id, eliminado);

CREATE TABLE plantilla_examen_pregunta (
    plantilla_id BIGINT NOT NULL COMMENT 'Plantilla (plantilla_examen)',
    pregunta_id  BIGINT NOT NULL COMMENT 'Pregunta (pregunta)',
    orden        INT    NOT NULL COMMENT 'Posición en el examen',
    CONSTRAINT pk_plantilla_examen_pregunta PRIMARY KEY (plantilla_id, pregunta_id),
    CONSTRAINT fk_plantilla_examen_pregunta_plantilla FOREIGN KEY (plantilla_id) REFERENCES plantilla_examen (id),
    CONSTRAINT fk_plantilla_examen_pregunta_pregunta FOREIGN KEY (pregunta_id) REFERENCES pregunta (id)
) COMMENT = 'Preguntas fijas de una plantilla';

CREATE TABLE plantilla_examen_regla (
    id            BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    plantilla_id  BIGINT NOT NULL COMMENT 'Plantilla (plantilla_examen)',
    categoria_id  BIGINT NULL     COMMENT 'Sortear de esta categoría (categoria)',
    tema_id       BIGINT NULL     COMMENT 'Sortear de este tema (tema)',
    oposicion_id  BIGINT NULL     COMMENT 'Sortear de esta oposición (oposicion)',
    num_preguntas INT    NOT NULL COMMENT 'Cuántas preguntas sortear con esta regla',
    orden         INT    NOT NULL DEFAULT 0 COMMENT 'Orden de las reglas',
    CONSTRAINT pk_plantilla_examen_regla PRIMARY KEY (id),
    CONSTRAINT ck_plantilla_examen_regla_un_ambito CHECK (
        (categoria_id IS NOT NULL) + (tema_id IS NOT NULL) + (oposicion_id IS NOT NULL) = 1),
    CONSTRAINT fk_plantilla_examen_regla_plantilla FOREIGN KEY (plantilla_id) REFERENCES plantilla_examen (id),
    CONSTRAINT fk_plantilla_examen_regla_categoria FOREIGN KEY (categoria_id) REFERENCES categoria (id),
    CONSTRAINT fk_plantilla_examen_regla_tema FOREIGN KEY (tema_id) REFERENCES tema (id),
    CONSTRAINT fk_plantilla_examen_regla_oposicion FOREIGN KEY (oposicion_id) REFERENCES oposicion (id)
) COMMENT = 'Reglas de un examen aleatorio: cuántas preguntas de cada categoría, tema u oposición';

-- Envers de las tablas de configuración (las de intentos son datos de uso: sin historial)
CREATE TABLE examen_oficial_aud (
    id                    BIGINT        NOT NULL COMMENT 'Id del registro auditado',
    revision_id           BIGINT        NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision         TINYINT       NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    convocatoria_id       BIGINT        NULL COMMENT 'Valor en esta revisión',
    titulo                VARCHAR(300)  NULL COMMENT 'Valor en esta revisión',
    descripcion           TEXT          NULL COMMENT 'Valor en esta revisión',
    tipo_examen_id        BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha                 DATE          NULL COMMENT 'Valor en esta revisión',
    duracion_minutos      INT           NULL COMMENT 'Valor en esta revisión',
    puntos_acierto        DECIMAL(8,4)  NULL COMMENT 'Valor en esta revisión',
    puntos_fallo          DECIMAL(8,4)  NULL COMMENT 'Valor en esta revisión',
    puntos_blanco         DECIMAL(8,4)  NULL COMMENT 'Valor en esta revisión',
    supuestos_a_resolver  INT           NULL COMMENT 'Valor en esta revisión',
    barajar_opciones      BOOLEAN       NULL COMMENT 'Valor en esta revisión',
    enlace_cuestionario   VARCHAR(500)  NULL COMMENT 'Valor en esta revisión',
    enlace_plantilla      VARCHAR(500)  NULL COMMENT 'Valor en esta revisión',
    publicado             BOOLEAN       NULL COMMENT 'Valor en esta revisión',
    creado_por            BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha_creacion        DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    modificado_por        BIGINT        NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion    DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    eliminado             BOOLEAN       NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion     DATETIME(6)   NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_examen_oficial_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_examen_oficial_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de examen_oficial';

CREATE TABLE examen_oficial_supuesto_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    examen_oficial_id  BIGINT       NULL COMMENT 'Valor en esta revisión',
    numero             INT          NULL COMMENT 'Valor en esta revisión',
    titulo             VARCHAR(200) NULL COMMENT 'Valor en esta revisión',
    enunciado          TEXT         NULL COMMENT 'Valor en esta revisión',
    tipo_id            BIGINT       NULL COMMENT 'Valor en esta revisión',
    obligatorio        BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_examen_oficial_supuesto_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_examen_oficial_supuesto_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de examen_oficial_supuesto';

CREATE TABLE examen_oficial_pregunta_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    examen_oficial_id  BIGINT       NULL COMMENT 'Valor en esta revisión',
    pregunta_id        BIGINT       NULL COMMENT 'Valor en esta revisión',
    supuesto_id        BIGINT       NULL COMMENT 'Valor en esta revisión',
    numero_orden       INT          NULL COMMENT 'Valor en esta revisión',
    numero_original    VARCHAR(20)  NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_examen_oficial_pregunta_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_examen_oficial_pregunta_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de examen_oficial_pregunta';

CREATE TABLE plantilla_examen_aud (
    id                 BIGINT       NOT NULL COMMENT 'Id del registro auditado',
    revision_id        BIGINT       NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision      TINYINT      NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    autor_id           BIGINT       NULL COMMENT 'Valor en esta revisión',
    empresa_id         BIGINT       NULL COMMENT 'Valor en esta revisión',
    visibilidad_id     BIGINT       NULL COMMENT 'Valor en esta revisión',
    titulo             VARCHAR(300) NULL COMMENT 'Valor en esta revisión',
    descripcion        TEXT         NULL COMMENT 'Valor en esta revisión',
    aleatoria          BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    num_preguntas      INT          NULL COMMENT 'Valor en esta revisión',
    duracion_minutos   INT          NULL COMMENT 'Valor en esta revisión',
    puntos_acierto     DECIMAL(8,4) NULL COMMENT 'Valor en esta revisión',
    puntos_fallo       DECIMAL(8,4) NULL COMMENT 'Valor en esta revisión',
    puntos_blanco      DECIMAL(8,4) NULL COMMENT 'Valor en esta revisión',
    creado_por         BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_creacion     DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    modificado_por     BIGINT       NULL COMMENT 'Valor en esta revisión',
    fecha_modificacion DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    eliminado          BOOLEAN      NULL COMMENT 'Valor en esta revisión',
    fecha_eliminacion  DATETIME(6)  NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_plantilla_examen_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_plantilla_examen_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de plantilla_examen (sus preguntas y reglas se guardan con ella)';

CREATE TABLE plantilla_examen_pregunta_aud (
    revision_id   BIGINT  NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision TINYINT NULL     COMMENT '0 alta, 2 baja de la relación',
    plantilla_id  BIGINT  NOT NULL COMMENT 'Plantilla',
    pregunta_id   BIGINT  NOT NULL COMMENT 'Pregunta',
    orden         INT     NULL     COMMENT 'Posición',
    CONSTRAINT pk_plantilla_examen_pregunta_aud PRIMARY KEY (revision_id, plantilla_id, pregunta_id),
    CONSTRAINT fk_plantilla_examen_pregunta_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de plantilla_examen_pregunta';

CREATE TABLE plantilla_examen_regla_aud (
    id            BIGINT  NOT NULL COMMENT 'Id del registro auditado',
    revision_id   BIGINT  NOT NULL COMMENT 'Revisión (revision_auditoria)',
    tipo_revision TINYINT NULL     COMMENT '0 alta, 1 modificación, 2 baja',
    plantilla_id  BIGINT  NULL COMMENT 'Valor en esta revisión',
    categoria_id  BIGINT  NULL COMMENT 'Valor en esta revisión',
    tema_id       BIGINT  NULL COMMENT 'Valor en esta revisión',
    oposicion_id  BIGINT  NULL COMMENT 'Valor en esta revisión',
    num_preguntas INT     NULL COMMENT 'Valor en esta revisión',
    orden         INT     NULL COMMENT 'Valor en esta revisión',
    CONSTRAINT pk_plantilla_examen_regla_aud PRIMARY KEY (id, revision_id),
    CONSTRAINT fk_plantilla_examen_regla_aud_rev FOREIGN KEY (revision_id) REFERENCES revision_auditoria (id)
) COMMENT = 'Historial Envers de plantilla_examen_regla';

CREATE TABLE intento_examen (
    id                   BIGINT        NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id           BIGINT        NULL     COMMENT 'Usuario; NULL tras anonimizar la cuenta (usuario)',
    examen_oficial_id    BIGINT        NULL     COMMENT 'Examen oficial realizado (examen_oficial)',
    plantilla_id         BIGINT        NULL     COMMENT 'Plantilla realizada (plantilla_examen); ambos NULL = aleatorio sin guardar',
    titulo               VARCHAR(300)  NOT NULL COMMENT 'Título del examen en el momento de empezar',
    modo_id              BIGINT        NOT NULL COMMENT 'ESTUDIO o SIMULACRO (cat_modo_examen)',
    estado_id            BIGINT        NOT NULL COMMENT 'EN_CURSO, FINALIZADO o ABANDONADO (cat_estado_intento)',
    fecha_inicio         DATETIME(6)   NOT NULL COMMENT 'Inicio (UTC)',
    fecha_limite         DATETIME(6)   NULL     COMMENT 'En simulacro: fin del tiempo (UTC)',
    fecha_fin            DATETIME(6)   NULL     COMMENT 'Corrección o abandono (UTC)',
    duracion_minutos     INT           NULL     COMMENT 'Tiempo disponible (copiado del examen)',
    puntos_acierto       DECIMAL(8,4)  NOT NULL COMMENT 'Copiado del examen al empezar',
    puntos_fallo         DECIMAL(8,4)  NOT NULL COMMENT 'Copiado del examen al empezar',
    puntos_blanco        DECIMAL(8,4)  NOT NULL COMMENT 'Copiado del examen al empezar',
    supuestos_a_resolver INT           NULL     COMMENT 'Copiado del examen al empezar',
    supuestos_elegidos   VARCHAR(200)  NULL     COMMENT 'Ids de las secciones optativas elegidas, separados por comas',
    aciertos             INT           NULL     COMMENT 'Al corregir',
    fallos               INT           NULL     COMMENT 'Al corregir',
    blancos              INT           NULL     COMMENT 'Al corregir',
    nota                 DECIMAL(10,4) NULL     COMMENT 'Al corregir: aciertos·p_acierto − fallos·p_fallo − blancos·p_blanco',
    nota_maxima          DECIMAL(10,4) NULL     COMMENT 'Nota con todo acertado',
    tiempo_usado_seg     INT           NULL     COMMENT 'Segundos desde el inicio hasta la corrección',
    clave_idempotencia   VARCHAR(100)  NULL     COMMENT 'Idempotency-Key de la corrección (repetirla devuelve el mismo resultado)',
    version              BIGINT        NOT NULL DEFAULT 0 COMMENT 'Control de concurrencia optimista',
    CONSTRAINT pk_intento_examen PRIMARY KEY (id),
    CONSTRAINT fk_intento_examen_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_intento_examen_oficial FOREIGN KEY (examen_oficial_id) REFERENCES examen_oficial (id),
    CONSTRAINT fk_intento_examen_plantilla FOREIGN KEY (plantilla_id) REFERENCES plantilla_examen (id),
    CONSTRAINT fk_intento_examen_modo FOREIGN KEY (modo_id) REFERENCES cat_modo_examen (id),
    CONSTRAINT fk_intento_examen_estado FOREIGN KEY (estado_id) REFERENCES cat_estado_intento (id)
) COMMENT = 'Intentos de examen. Datos de uso de gran volumen: sin historial Envers (como respuesta_usuario)';

CREATE INDEX ix_intento_examen_usuario ON intento_examen (usuario_id, estado_id, fecha_inicio);

CREATE TABLE intento_examen_pregunta (
    id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    intento_id          BIGINT       NOT NULL COMMENT 'Intento (intento_examen)',
    pregunta_version_id BIGINT       NOT NULL COMMENT 'Versión exacta mostrada (pregunta_version)',
    orden               INT          NOT NULL COMMENT 'Posición en el intento',
    orden_opciones      VARCHAR(200) NOT NULL COMMENT 'Ids de las opciones en el orden mostrado, separados por comas',
    supuesto_id         BIGINT       NULL     COMMENT 'Sección del examen oficial (examen_oficial_supuesto)',
    opcion_elegida_id   BIGINT       NULL     COMMENT 'Respuesta actual; NULL = en blanco (opcion_respuesta)',
    comprobada          BOOLEAN      NOT NULL DEFAULT 0 COMMENT 'En modo estudio: ya se vio la solución y la respuesta no se puede cambiar',
    acierto             BOOLEAN      NULL     COMMENT 'Al corregir; NULL si no se evalúa (desarrollo, supuesto no elegido)',
    CONSTRAINT pk_intento_examen_pregunta PRIMARY KEY (id),
    CONSTRAINT uk_intento_examen_pregunta_orden UNIQUE (intento_id, orden),
    CONSTRAINT fk_intento_examen_pregunta_intento FOREIGN KEY (intento_id) REFERENCES intento_examen (id),
    CONSTRAINT fk_intento_examen_pregunta_version FOREIGN KEY (pregunta_version_id) REFERENCES pregunta_version (id),
    CONSTRAINT fk_intento_examen_pregunta_supuesto FOREIGN KEY (supuesto_id) REFERENCES examen_oficial_supuesto (id),
    CONSTRAINT fk_intento_examen_pregunta_opcion FOREIGN KEY (opcion_elegida_id) REFERENCES opcion_respuesta (id)
) COMMENT = 'Instantánea de cada pregunta de un intento: versión, orden de opciones y respuesta';

-- La FK que quedó pendiente en V7
ALTER TABLE respuesta_usuario
    ADD CONSTRAINT fk_respuesta_usuario_intento FOREIGN KEY (intento_id) REFERENCES intento_examen (id);
