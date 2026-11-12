-- =============================================================================
-- V10: acceso por Telegram (plan §8, "Flujo de acceso por Telegram").
-- El token de vinculación se asocia al usuario cuando abre el bot (/start <token>) y
-- solo da sesión a la web que lo pidió cuando el usuario confirma en el bot que es él.
-- =============================================================================

ALTER TABLE token_acceso
    ADD COLUMN fecha_confirmacion DATETIME(6) NULL
        COMMENT 'Vinculación de Telegram: cuándo confirmó el usuario en el bot que es él quien entra (UTC)'
        AFTER fecha_uso;
