-- Filtros de práctica con nombre («Ley 39/2015 arts. 1-30 · solo nuevas»), para volver a ellos con un clic
-- desde cualquier dispositivo.

CREATE TABLE filtro_practica (
    id         BIGINT        NOT NULL AUTO_INCREMENT COMMENT 'Clave primaria',
    usuario_id BIGINT        NOT NULL COMMENT 'Usuario (usuario)',
    nombre     VARCHAR(80)   NOT NULL COMMENT 'Nombre que le da el usuario',
    filtros    VARCHAR(4000) NOT NULL COMMENT 'Filtros del sorteo (PeticionAleatoria) en JSON',
    fecha      DATETIME(6)   NOT NULL COMMENT 'Cuándo se guardó (UTC)',
    CONSTRAINT pk_filtro_practica PRIMARY KEY (id),
    CONSTRAINT uk_filtro_practica_nombre UNIQUE (usuario_id, nombre),
    CONSTRAINT fk_filtro_practica_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
) COMMENT = 'Filtros de práctica guardados por el usuario (datos personales: sin Envers)';
