-- Datos para la prueba de carga (no usar en una base de datos real).
-- Se ejecuta sobre una base ya migrada y con los datos de demostración (perfil dev): copia sus
-- preguntas de test hasta llegar a @preguntas, crea @usuarios opositores y @respuestas
-- respuestas repartidas en los últimos 180 días. Tarda unos minutos.
SET @preguntas = 20000;
SET @usuarios = 2000;
SET @respuestas_por_usuario = 500;

DROP PROCEDURE IF EXISTS sembrar_carga;
DELIMITER //
CREATE PROCEDURE sembrar_carga()
BEGIN
    DECLARE i INT DEFAULT 0;
    DECLARE base BIGINT;
    DECLARE base_version BIGINT;
    DECLARE nueva BIGINT;
    DECLARE nueva_version BIGINT;
    DECLARE total_base INT;

    CREATE TEMPORARY TABLE IF NOT EXISTS base_carga (n INT AUTO_INCREMENT PRIMARY KEY, pregunta_id BIGINT, version_id BIGINT);
    TRUNCATE base_carga;
    INSERT INTO base_carga (pregunta_id, version_id)
        SELECT id, version_actual_id FROM pregunta
         WHERE tipo_id = 1 AND estado_id = 3 AND visibilidad_id = 3 AND solo_en_examen = 0 AND eliminado = 0
           AND version_actual_id IS NOT NULL;
    SELECT COUNT(*) INTO total_base FROM base_carga;

    -- Preguntas: copias de las de demostración (con su temario y sus opciones)
    WHILE (SELECT COUNT(*) FROM pregunta) < @preguntas DO
        SELECT pregunta_id, version_id INTO base, base_version FROM base_carga WHERE n = 1 + MOD(i, total_base);
        INSERT INTO pregunta (tipo_id, estado_id, visibilidad_id, origen_id, autor_id, dificultad_id, solo_en_examen)
            SELECT tipo_id, estado_id, visibilidad_id, origen_id, 1, dificultad_id, 0 FROM pregunta WHERE id = base;
        SET nueva = LAST_INSERT_ID();
        INSERT INTO pregunta_version (pregunta_id, numero_version, enunciado, explicacion, hash_normalizado)
            SELECT nueva, 1, CONCAT(enunciado, ' [', i, ']'), explicacion, SHA2(CONCAT(hash_normalizado, i), 256)
              FROM pregunta_version WHERE id = base_version;
        SET nueva_version = LAST_INSERT_ID();
        INSERT INTO opcion_respuesta (pregunta_version_id, orden, texto, es_correcta, posicion_fija)
            SELECT nueva_version, orden, texto, es_correcta, posicion_fija FROM opcion_respuesta WHERE pregunta_version_id = base_version;
        UPDATE pregunta SET version_actual_id = nueva_version WHERE id = nueva;
        INSERT INTO pregunta_tema (pregunta_id, tema_id) SELECT nueva, tema_id FROM pregunta_tema WHERE pregunta_id = base;
        INSERT INTO pregunta_categoria (pregunta_id, categoria_id) SELECT nueva, categoria_id FROM pregunta_categoria WHERE pregunta_id = base;
        SET i = i + 1;
    END WHILE;

    -- Usuarios: opositores con la política aceptada
    SET i = 0;
    WHILE i < @usuarios DO
        INSERT IGNORE INTO usuario (nick, estado_id) VALUES (CONCAT('carga-', i), 1);
        SET i = i + 1;
    END WHILE;
    INSERT IGNORE INTO usuario_rol (usuario_id, rol_id) SELECT id, 1 FROM usuario WHERE nick LIKE 'carga-%';
    INSERT INTO consentimiento (usuario_id, version_politica, fecha, aceptado)
        SELECT id, '2026-11-13', UTC_TIMESTAMP(6), 1 FROM usuario WHERE nick LIKE 'carga-%';
END //
DELIMITER ;

CALL sembrar_carga();
DROP PROCEDURE sembrar_carga;

-- Respuestas: cada usuario responde @respuestas_por_usuario versiones al azar (la primera opción)
CREATE TEMPORARY TABLE versiones_carga (n INT AUTO_INCREMENT PRIMARY KEY, version_id BIGINT, opcion_id BIGINT, correcta BOOLEAN);
INSERT INTO versiones_carga (version_id, opcion_id, correcta)
    SELECT p.version_actual_id, o.id, o.es_correcta FROM pregunta p
      JOIN opcion_respuesta o ON o.pregunta_version_id = p.version_actual_id AND o.orden = 0
     WHERE p.tipo_id = 1 AND p.eliminado = 0 ORDER BY RAND() LIMIT 2000;
CREATE TEMPORARY TABLE secuencia (n INT PRIMARY KEY);
INSERT INTO secuencia (n) SELECT n FROM versiones_carga WHERE n <= @respuestas_por_usuario;
INSERT INTO respuesta_usuario (usuario_id, pregunta_version_id, opcion_id, acierto, origen_id, tiempo_ms, fecha)
    SELECT u.id, v.version_id, v.opcion_id, v.correcta, 1, 5000 + FLOOR(RAND() * 40000),
           UTC_TIMESTAMP(6) - INTERVAL FLOOR(RAND() * 180 * 24 * 60) MINUTE
      FROM usuario u
      JOIN secuencia s
      JOIN versiones_carga v ON v.n = 1 + MOD(s.n * 7 + u.id * 13, 2000)
     WHERE u.nick LIKE 'carga-%';

SELECT (SELECT COUNT(*) FROM pregunta) AS preguntas, (SELECT COUNT(*) FROM usuario) AS usuarios,
       (SELECT COUNT(*) FROM respuesta_usuario) AS respuestas;
