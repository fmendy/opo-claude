# Guía de usuario

Versión 0.15.0 · 2 de diciembre de 2026. Generada con `npm run guia` (`frontend/e2e/guia-usuario.gen.ts`): no la edites a mano. También se descarga en PDF desde el pie de la web.

1. [Primeros pasos](#primeros-pasos)
2. [Sin cuenta](#sin-cuenta)
3. [Opositor](#opositor)
4. [Empresa (academia)](#empresa-academia)
5. [Administración](#administracion)
6. [En el móvil](#en-el-movil)

## Primeros pasos

### Qué es

Una aplicación web para preparar oposiciones: un banco de preguntas con su explicación y su fundamento legal, exámenes oficiales y de práctica, repaso inteligente de lo que fallas y estadísticas de tu progreso. Funciona en el ordenador y en el móvil, donde se puede instalar como una aplicación más.

Hay cuatro formas de usarla:

- **Sin cuenta:** consultar las oposiciones, practicar y hacer exámenes. No se guarda nada.
- **Opositor:** con cuenta, tus respuestas alimentan el repaso, las estadísticas y tu progreso.
- **Empresa (academia):** gestiona grupos de alumnos, preguntas propias y exámenes con plazo.
- **Administración:** mantiene el contenido oficial y atiende reportes, solicitudes y mensajes.

![Página de inicio sin cuenta.](capturas/01-inicio.jpg)
*Página de inicio sin cuenta.*

### Entrar

Se entra con **Telegram**, sin contraseñas: en «Entrar», pulsa «Entrar con Telegram», abre el bot, confirma con «Sí, soy yo» y la web entra sola. Si el ordenador no tiene Telegram, escanea el código QR con el móvil.

![Pantalla de entrada.](capturas/02-entrar.jpg)
*Pantalla de entrada.*

La primera vez (y cada vez que cambien) hay que aceptar la **política de privacidad** y los **términos de uso**. Se pueden leer en todo momento desde el pie de página.

## Sin cuenta

### Oposiciones

En el menú **Oposiciones** están todas las oposiciones de la aplicación. Busca por nombre y filtra por nivel (subgrupo A1, A2, C1…) o por categoría de preguntas. Cada tarjeta indica cuántas preguntas, convocatorias y exámenes oficiales tiene.

![Catálogo de oposiciones filtrado por nivel.](capturas/03-oposiciones.jpg)
*Catálogo de oposiciones filtrado por nivel.*

La **ficha** de una oposición reúne sus convocatorias (fecha, plazas, requisitos, plazos y enlaces al BOE y al INAP), sus exámenes oficiales, el temario y las categorías. El número de preguntas de cada tema o categoría lleva a la práctica ya filtrada; los temas que aún no tienen preguntas, o tienen pocas, aparecen señalados. Si se conocen las fechas del plazo de solicitud, **Añadir el plazo al calendario** descarga un fichero .ics con un aviso antes de que cierre.

![Ficha de una oposición con su convocatoria.](capturas/04-ficha.jpg)
*Ficha de una oposición con su convocatoria.*

### Practicar

En **Practicar** salen preguntas al azar. Elige una respuesta (con el ratón o con las teclas 1–4 / A–D) y pulsa **Corregir**: verás si has acertado, la explicación y el fundamento legal con enlace al artículo del BOE. Con **Filtros** eliges oposición, temas y categorías.

![Pregunta corregida, con su explicación y su fundamento legal.](capturas/05-practicar.jpg)
*Pregunta corregida, con su explicación y su fundamento legal.*

### Exámenes

En **Exámenes** están los exámenes oficiales de convocatorias anteriores y las plantillas públicas. Desde cada examen puedes hacerlo en el navegador o **descargarlo en PDF**: el examen, una hoja de respuestas en blanco y las soluciones con el fundamento legal de cada respuesta.

![Catálogo de exámenes.](capturas/06-examenes.jpg)
*Catálogo de exámenes.*

![Un examen oficial: modos, puntuación y descarga en PDF.](capturas/07-examen-oficial.jpg)
*Un examen oficial: modos, puntuación y descarga en PDF.*

Sin cuenta, las respuestas solo se guardan en tu navegador. Al corregir verás la nota y la solución de cada pregunta. Si una pregunta de un examen oficial se basa en una norma que ya no está vigente, aparece con el aviso **«Normativa no vigente»**: la respuesta es la que valía en la fecha del examen.

![Haciendo un examen oficial.](capturas/08-hacer-examen.jpg)
*Haciendo un examen oficial.*

### Pie de página y contacto

En el pie están los **enlaces de interés** (BOE, INAP, leyes básicas, recursos), esta **guía en PDF**, el formulario **Contacta con nosotros**, los textos legales, la solicitud de retirada por derechos de autor y el número de versión.

![Pie de página.](capturas/09-pie.jpg)
*Pie de página.*

En **Contacta con nosotros** puedes enviar dudas, sugerencias o errores. Sin cuenta hay que indicar un email para poder responderte.

![Formulario de contacto.](capturas/10-contacto.jpg)
*Formulario de contacto.*

## Opositor

### Tu panel

Con cuenta, el inicio es tu panel. La tarjeta **Hoy** te dice qué toca ahora, por orden: terminar un examen a medias, el repaso del día (hasta tu tope), los temas de esta semana de tu plan, tu objetivo diario, clasificar tus fallos y estudiar con el temporizador; cada cosa con su botón, y lo hecho pasa al final. Debajo están tu plan, tu **racha** y tu **objetivo diario**, tus últimos exámenes y tu progreso por oposición.

La primera vez verás unos **primeros pasos**: elegir tu oposición, poner la fecha del examen para crear tu plan (o dejarlo para más tarde), responder tus primeras 10 preguntas y una visita rápida por la aplicación. Se pueden saltar con «Ya conozco la aplicación».

Arriba, **Estudiar** reúne el repaso, el plan, el tiempo de estudio, el cuaderno de errores y tus guardadas, y **Mi progreso** las estadísticas y tus medallas. En el móvil, la barra de abajo tiene Inicio, Practicar, Estudiar, Exámenes y Más.

En la ficha de cada oposición y en el inicio verás si el **plazo de solicitud** de su convocatoria está abierto y cuántos días quedan.

La primera vez te pregunta **qué oposición preparas** (se puede cambiar en «Mi cuenta» o con el botón «La preparo» de cada ficha). Con eso, la práctica empieza por tu oposición, el catálogo de exámenes muestra solo los tuyos y tus oposiciones salen primero en el inicio.

![Panel del opositor.](capturas/11-panel.jpg)
*Panel del opositor.*

Al practicar con cuenta, bajo cada pregunta puedes **marcarla**, escribir una **nota** personal, **reportar** un error (tres reportes la mandan a revisión) o pedir su **retirada** si reproduce una obra tuya.

### Repaso

El **repaso** usa repetición espaciada: cada pregunta que respondes entra en una caja; si la aciertas, vuelve a salir cada vez más tarde (1, 3, 7, 14 y 30 días) y, si la fallas, vuelve a la primera. Cada día te esperan las que tocan; también puedes repasar solo las falladas, las marcadas o **las que más te cuestan** (en las que tardas al menos una vez y media tu tiempo medio). Las estadísticas por tema dan también tu tiempo medio por pregunta. En **Guardadas** están tus marcadas y tus notas.

Si estudias muchas horas, en **Ajustes del repaso** puedes poner un **tope diario** (el repaso de hoy acaba al llegar a él, empezando por las cajas bajas y las más atrasadas, y te dice en cuántos días te pondrás al día) y elegir que **solo entren tus fallos y tus dudas**: lo que aciertes seguro practicando no llenará el repaso. En **Practicar** puedes estudiar en **bloques** de 10, 20, 30 o 50 preguntas con un resumen al final (acierto, tiempo y las falladas con su respuesta correcta), ver cuántas preguntas has visto con los filtros que tienes y practicar **solo las que no has visto nunca**. Puedes **guardar tus filtros** con un nombre (por ejemplo, «Ley 39/2015 arts. 1-30») y volver a ellos con un clic desde cualquier dispositivo; la práctica recuerda además los últimos que usaste. En los filtros también puedes practicar **por norma y artículo** (por ejemplo, la Ley 39/2015 del artículo 1 al 30): se ve cuántas preguntas tiene cada artículo.

Cuando fallas una pregunta (practicando, en el repaso o al revisar un examen) puedes anotar **por qué**: no lo sabía, despiste, confundí conceptos o leí mal. En el **Cuaderno de errores** (desde el repaso) ves cuántos fallos hay de cada tipo, con un consejo según el que más pesa, y la lista de preguntas falladas. Desde allí, o en **Crear examen → Mis falladas, Mis dudosas o Mis temas más flojos**, generas un examen con tus propias preguntas y la puntuación que quieras.

En **Tiempo de estudio** (desde tu racha o «Mi cuenta») tienes un **temporizador** por bloques de 15 a 90 minutos con descanso: al terminar un bloque se anota solo, con el tema si lo eliges, y sigue contando aunque cambies de página. También puedes anotar a mano un rato de biblioteca. Allí ves tus horas de cada día de las dos últimas semanas, separando el estudio del tiempo respondiendo preguntas, y en el plan de estudio cuánto has estudiado cada tema.

Si no estás seguro de una respuesta, pulsa **Dudo** antes de corregir (en la práctica, en el repaso y en los exámenes). Un acierto dudoso no sube de caja: vuelve a salir pronto. En **Estadísticas → Cuando dudas** ves cuánto aciertas cuando dudas y, con la puntuación del último ejercicio oficial de tu oposición, si te compensa contestar esas preguntas o dejarlas en blanco.

![Repaso de hoy.](capturas/12-repaso.jpg)
*Repaso de hoy.*

### Plan de estudio

En **Plan de estudio** (desde el inicio o «Mi cuenta») eliges una convocatoria y la fecha del examen, y el temario se reparte por semanas desde la actual, dejando las últimas para **repasar y hacer simulacros**. Cada semana muestra sus temas, cuántas preguntas tiene cada uno y cuántas has visto, y un botón para practicarlos juntos; márcalos cuando los estudies. Los temas que aún no tienen preguntas en la aplicación aparecen marcados: estúdialos con el temario oficial y la normativa. Si te retrasas, el plan te avisa de los temas pendientes de semanas pasadas, y si cambia la fecha del examen, lo que no has marcado se vuelve a repartir. El inicio te recuerda los temas de la semana. Con **Añadir al calendario** descargas un fichero .ics con las semanas, el examen y el plazo de solicitud para Google Calendar, Outlook o el móvil (si cambias la fecha, vuelve a importarlo y se actualiza); desde la ficha de cada convocatoria puedes añadir solo su plazo.

En **Mi cuenta → Avisos por Telegram** puedes pedir que te avisemos cuando se abra el plazo de solicitud de tus oposiciones (y tres días antes de que cierre y el último día) y que cada lunes te recordemos los temas de la semana de tu plan. Por defecto no se envía ninguno; necesitas tener Telegram vinculado.

También puedes **practicar desde el bot de Telegram** con el que entras: `/repaso` te envía las preguntas que te tocan hoy, `/practicar` preguntas al azar de tus oposiciones y `/hoy` tu repaso pendiente, tu racha y los temas de la semana. Respondes con los botones (también **Dudo** y **En blanco**) y ves la explicación y el fundamento al momento. Lo que respondes allí cuenta igual que en la web. Solo funciona si ya tienes cuenta (la creas entrando en la web con Telegram) y has aceptado la política de privacidad. Las preguntas con tablas o imágenes solo salen en la web. En **Mi cuenta → Avisos por Telegram** puedes pedir además **una pregunta al día** a la hora que elijas (del repaso si te toca alguna) y **un resumen de tu semana** cada domingo por la tarde: respuestas, acierto, días practicados, tu tema más flojo y cuánto aciertas cuando dudas.

### Exámenes con cuenta

Con cuenta, un examen se puede hacer en modo **estudio** (sin tiempo; compruebas cada pregunta al momento) o **simulacro** (con el tiempo oficial y sin ayudas; la nota sale al final). Se guarda solo mientras respondes, puedes salir y seguir después, y queda en **Mis exámenes**. Las que marques con **Dudo** salen señaladas en el índice para revisarlas antes de entregar y, al corregir, verás qué nota habrías sacado dejándolas en blanco.

En **Crear examen** generas uno al azar o una plantilla propia: fija (eliges las preguntas buscándolas por su texto) o aleatoria (por categorías, temas u oposición).

En la ficha de un ejercicio oficial, **Simulacro como este ejercicio** genera un examen nuevo con preguntas del banco: los mismos temas en el mismo orden, sin repetir las del ejercicio, y la misma puntuación. Los supuestos prácticos y las tablas no se pueden generar, así que el tiempo se ajusta a las preguntas que quedan.

Si el tribunal publicó la **nota mínima** de un ejercicio (por ejemplo, el del Administrativo de 2025), al corregirlo verás si con tu nota lo habrías superado y, si se exige por partes, cómo vas en cada una. Es orientativo: en el proceso real cuentan además los méritos o los demás ejercicios.

![Crear un examen.](capturas/13-crear-examen.jpg)
*Crear un examen.*

### Estadísticas y progreso

En **Estadísticas** ves tus aciertos por categoría, tema y oposición, su evolución en el tiempo y la comparación con la media de todos los usuarios. Desde cada fila se puede practicar justo eso.

![Estadísticas.](capturas/14-estadisticas.jpg)
*Estadísticas.*

En **Progreso** están tu racha, tu objetivo diario (lo puedes cambiar o desactivar) y tus medallas.

![Progreso y medallas.](capturas/15-progreso.jpg)
*Progreso y medallas.*

### Tus preguntas, tus grupos y tu cuenta

En **Mis preguntas** puedes escribir preguntas propias (con opciones, explicación, temas, categorías y fundamento legal) o **importarlas** desde CSV, Excel, Aiken o GIFT. Mientras están en borrador solo las ves tú.

![Mis preguntas.](capturas/16-mis-preguntas.jpg)
*Mis preguntas.*

En **Mis grupos** aceptas las invitaciones de tu academia, ves los exámenes que te ha asignado (con su plazo), practicas sus categorías favoritas y, si el grupo lo tiene activado, ves el ranking.

![Mis grupos.](capturas/17-mis-grupos.jpg)
*Mis grupos.*

En **Mi cuenta** puedes descargar todos tus datos (JSON o CSV) y borrar la cuenta. La descarga es un ZIP con tus datos y una página, `index.html`, que los muestra ordenados y con buscador al abrirla en el navegador, sin conexión. Al borrarla se eliminan tus datos personales y se conservan, sin tu nombre, las respuestas que alimentan las estadísticas generales.

![Mi cuenta: tus datos y borrar la cuenta.](capturas/18-cuenta.jpg)
*Mi cuenta: tus datos y borrar la cuenta.*

## Empresa (academia)

### Tu empresa

Cualquier usuario puede solicitar una empresa en **Mi cuenta → Empresa**, con su NIF o CIF. Cuando la administración la verifica, el propietario puede añadir **gestores** por nick y crear **grupos**.

![Mi empresa: equipo y grupos.](capturas/19-empresa.jpg)
*Mi empresa: equipo y grupos.*

### Grupos

En cada grupo:

- Invitas alumnos por su nick; ellos aceptan desde «Mis grupos».
- Eliges las **categorías favoritas** que los alumnos practicarán.
- Asignas **exámenes** de la empresa con fecha de apertura y cierre (los alumnos con Telegram reciben un aviso).
- Ves los **resultados** del grupo y de cada alumno, solo con las preguntas de tu empresa y desde que el alumno entró.
- Activas, si quieres, un **ranking** para los alumnos.

Las **preguntas y categorías propias** de la empresa se crean desde su página de preguntas: pueden ser solo para la empresa y sus alumnos o públicas para todos.

## Administración

### Panel

El panel de **Administración** da acceso a cada sección y marca lo pendiente: preguntas en revisión, empresas por verificar, solicitudes de retirada y mensajes de contacto.

![Panel de administración.](capturas/21-admin.jpg)
*Panel de administración.*

### Atender lo pendiente

- **Revisión:** preguntas con varios reportes. Se descartan los reportes, se corrige la pregunta o se retira.
- **Empresas:** verificar, rechazar con motivo o suspender.
- **Usuarios:** buscar una cuenta por nick y suspenderla (con un motivo) o reactivarla. Una cuenta suspendida no puede entrar.
- **Avisos generales:** un mensaje para todos (por ejemplo, «El sábado de 8:00 a 10:00 el servidor estará en mantenimiento») que se muestra encima de todas las páginas entre las fechas que indiques. Cada visitante puede cerrarlo.
- **Derechos de autor:** aceptar la retirada (la pregunta deja de salir) o rechazarla con motivo.
- **Contacto:** leer los mensajes, responder por email si lo dejaron y marcarlos como atendidos con una nota.

![Cola de revisión.](capturas/22-revision.jpg)
*Cola de revisión.*

### Contenido

La administración mantiene las oposiciones con su temario y sus convocatorias (sus datos y enlaces se ven en la ficha pública), los exámenes oficiales (con la nota mínima publicada para superarlos, del ejercicio o de cada parte, si se conoce), las preguntas, las categorías, las normas y los **enlaces de interés** del pie, que se agrupan por categorías y se pueden ordenar u ocultar.

![Enlaces de interés.](capturas/23-enlaces.jpg)
*Enlaces de interés.*

Cuando cambia una ley, **Registrar modificación** en la norma pone en revisión las preguntas que la citan. En el editor de cada pregunta se corrige, se confirma que sigue vigente o se **marca como obsoleta**: deja de salir en la práctica, el repaso y las plantillas, y en su examen oficial sale con el aviso de normativa no vigente. Se puede deshacer.

![Editor de una pregunta, con la opción de marcarla como obsoleta.](capturas/24-editor.jpg)
*Editor de una pregunta, con la opción de marcarla como obsoleta.*

En **Paquetes de contenido** se importa contenido preparado fuera de la aplicación (oposiciones, temarios, normas, categorías, preguntas, exámenes oficiales y plantillas) y se exporta el actual, completo o de una oposición. Al subir un paquete se ve qué crearía y qué cambiaría, pregunta a pregunta y campo a campo, sin modificar nada; después se **aplica** o se **descarta**. Cada pregunta lleva una clave estable, así que una corrección actualiza la misma pregunta con una versión nueva en lugar de duplicarla.

![Paquetes de contenido: importación con vista previa y exportación.](capturas/25-paquetes.jpg)
*Paquetes de contenido: importación con vista previa y exportación.*

## En el móvil

### Aplicación instalable

En el móvil la navegación pasa a una barra inferior. Desde el menú del navegador, «Añadir a pantalla de inicio» (o «Instalar aplicación») la deja como una aplicación más. Las oposiciones, el contacto y la guía están en el pie.

![Practicar en el móvil.](capturas/26-movil.jpg)
*Practicar en el móvil.*

