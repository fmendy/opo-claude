-- Marca «Dudo» al responder: el usuario indica que no está seguro de su respuesta. Sirve para medir
-- cuánto acierta cuando duda (y decidir si le compensa arriesgar con la penalización por error), para
-- que un acierto dudoso no suba de caja en el repaso y para calcular la nota de un examen dejando en
-- blanco las dudosas.

ALTER TABLE respuesta_usuario
    ADD COLUMN dudosa BOOLEAN NULL COMMENT 'Si el usuario marcó que dudaba (NULL = respuesta anterior a la marca, no cuenta en la calibración)' AFTER acierto;

ALTER TABLE intento_examen_pregunta
    ADD COLUMN dudosa BOOLEAN NOT NULL DEFAULT 0 COMMENT 'Si el usuario la marcó como dudosa durante el examen';
