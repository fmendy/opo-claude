# Guía de uso

Qué puede hacer cada persona en la aplicación y dónde está. La instalación y el mantenimiento
están en el [manual de operación](manual-operacion.md).

## Sin cuenta

- **Oposiciones** (`/oposiciones`): busca por nombre y filtra por nivel o categoría de preguntas.
  La ficha de cada oposición muestra sus convocatorias (fecha, plazas, requisitos, plazos y
  enlaces al BOE y al INAP), los exámenes oficiales, el temario y las categorías, con un acceso
  directo para practicar cada tema o categoría.
- **Practicar** (`/practicar`): preguntas al azar, con filtros de oposición, tema y categoría.
  Al corregir se ven la explicación y el fundamento legal, con enlace al artículo del BOE. Sin
  cuenta no se guarda nada.
- **Exámenes** (`/examenes`): exámenes oficiales y plantillas públicas. Se pueden hacer en el
  navegador (las respuestas solo se guardan en él) o descargar en PDF: examen, hoja de
  respuestas y soluciones, con el fundamento legal de cada respuesta.
- **Pie de página:** enlaces de interés (BOE, INAP, leyes básicas, recursos), «Contacta con
  nosotros», textos legales, solicitud de retirada por derechos de autor y número de versión.

## Opositor (con cuenta)

Se entra con Telegram (`/entrar`). La primera vez hay que aceptar la política de privacidad y
los términos.

- **Inicio:** racha, objetivo diario, últimos exámenes y progreso.
- **Practicar:** las respuestas cuentan para las estadísticas y para el repaso. Bajo cada
  pregunta se puede marcar, añadir una nota, reportar un error o pedir su retirada por derechos
  de autor.
- **Repaso** (`/repaso`): repetición espaciada (cajas de Leitner). Lo de hoy, las falladas y
  las marcadas; en `/repaso/guardadas`, las marcadas y con nota.
- **Exámenes:** en modo **estudio** (sin tiempo, se comprueba cada pregunta) o **simulacro**
  (con el tiempo oficial; la nota sale al final). Se guarda solo y se puede retomar. Se pueden
  crear plantillas propias, fijas o aleatorias (`/examenes/crear`).
- **Estadísticas** (`/estadisticas`) y **progreso** (`/progreso`): aciertos por categoría, tema
  y oposición, evolución, comparación con la media y medallas.
- **Mis preguntas** e **Importar:** escribir preguntas propias o importarlas en CSV, Excel,
  Aiken o GIFT.
- **Mis grupos** (`/mis-grupos`): invitaciones de academias, exámenes asignados y ranking.
- **Mi cuenta** (`/cuenta`): descargar todos tus datos (JSON o CSV) y borrar la cuenta.

En los exámenes oficiales, una pregunta basada en normativa ya derogada sale con el aviso
**«Normativa no vigente»**: la respuesta es la que valía en la fecha del examen. Esas preguntas
no salen en la práctica ni en el repaso.

## Empresa (academia)

Cualquier usuario solicita una empresa en `/empresa` (con su NIF o CIF); la administración la
verifica.

- **Equipo:** el propietario añade gestores por nick.
- **Grupos** (`/grupos/:id`): invitar alumnos por nick, elegir las categorías favoritas del
  grupo y asignar exámenes de la empresa con fecha de apertura y cierre. Los alumnos con
  Telegram reciben un aviso.
- **Preguntas y categorías propias** (`/empresa/:id/preguntas`): solo para la empresa y sus
  alumnos, o públicas para todos.
- **Resultados:** panel por grupo y por alumno, solo con las preguntas de la empresa y desde que
  el alumno entró en el grupo. Ranking opcional para los alumnos.

## Administración

Panel en `/admin`, con lo pendiente destacado:

- **Revisión:** preguntas reportadas.
- **Empresas:** solicitudes por verificar.
- **Derechos de autor:** solicitudes de retirada.
- **Contacto:** mensajes de «Contacta con nosotros»; se marcan como atendidos con una nota
  interna.
- **Contenido:** oposiciones, temario y convocatorias (sus datos y enlaces salen en la ficha
  pública), exámenes oficiales, preguntas, categorías, normas, dificultad y **enlaces de
  interés** del pie (por categorías, se pueden ocultar u ordenar).
- **Vigencia:** cuando cambia una norma, sus preguntas quedan «pendientes de revisar». En el
  editor de cada pregunta: corregirla, confirmar que sigue vigente o **marcarla como obsoleta**
  (con motivo; se puede deshacer).
- **Historial:** cada cambio de contenido queda auditado (quién, cuándo, desde dónde).
