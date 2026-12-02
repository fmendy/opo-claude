import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, test, type Page } from '@playwright/test'
import { entrarComo } from './ayuda'

/**
 * Genera la guía de usuario con capturas reales de la aplicación (`npm run guia`):
 * - `docs/capturas/*.jpg` y `docs/guia-usuario.md` (para leer en el repositorio);
 * - `public/guia-usuario.pdf`, que se descarga desde el pie de la web.
 *
 * Se ejecuta contra la pila de desarrollo (`docker compose up`) con sus datos de demostración.
 * El texto de la guía está aquí, junto a las capturas que comenta: al cambiar una pantalla,
 * se actualiza este fichero y se vuelve a generar.
 */

const DOCS = join(process.cwd(), '..', 'docs')
const CAPTURAS = join(DOCS, 'capturas')
const PDF = join(process.cwd(), 'public', 'guia-usuario.pdf')
const VERSION = (JSON.parse(readFileSync(join(process.cwd(), 'package.json'), 'utf-8')) as { version: string }).version

interface Bloque {
  /** Párrafo (texto con **negritas**) o lista de puntos. */
  texto?: string
  puntos?: string[]
  captura?: string
  pie?: string
}

interface Seccion {
  titulo: string
  subsecciones: { titulo: string; bloques: Bloque[] }[]
}

const GUIA: Seccion[] = [
  {
    titulo: 'Primeros pasos',
    subsecciones: [
      {
        titulo: 'Qué es',
        bloques: [
          {
            texto:
              'Una aplicación web para preparar oposiciones: un banco de preguntas con su explicación y su fundamento legal, exámenes oficiales y de práctica, repaso inteligente de lo que fallas y estadísticas de tu progreso. Funciona en el ordenador y en el móvil, donde se puede instalar como una aplicación más.',
          },
          {
            texto: 'Hay cuatro formas de usarla:',
            puntos: [
              '**Sin cuenta:** consultar las oposiciones, practicar y hacer exámenes. No se guarda nada.',
              '**Opositor:** con cuenta, tus respuestas alimentan el repaso, las estadísticas y tu progreso.',
              '**Empresa (academia):** gestiona grupos de alumnos, preguntas propias y exámenes con plazo.',
              '**Administración:** mantiene el contenido oficial y atiende reportes, solicitudes y mensajes.',
            ],
          },
          { captura: '01-inicio', pie: 'Página de inicio sin cuenta.' },
        ],
      },
      {
        titulo: 'Entrar',
        bloques: [
          {
            texto:
              'Se entra con **Telegram**, sin contraseñas: en «Entrar», pulsa «Entrar con Telegram», abre el bot, confirma con «Sí, soy yo» y la web entra sola. Si el ordenador no tiene Telegram, escanea el código QR con el móvil.',
          },
          { captura: '02-entrar', pie: 'Pantalla de entrada.' },
          {
            texto:
              'La primera vez (y cada vez que cambien) hay que aceptar la **política de privacidad** y los **términos de uso**. Se pueden leer en todo momento desde el pie de página.',
          },
        ],
      },
    ],
  },
  {
    titulo: 'Sin cuenta',
    subsecciones: [
      {
        titulo: 'Oposiciones',
        bloques: [
          {
            texto:
              'En el menú **Oposiciones** están todas las oposiciones de la aplicación. Busca por nombre y filtra por nivel (subgrupo A1, A2, C1…) o por categoría de preguntas. Cada tarjeta indica cuántas preguntas, convocatorias y exámenes oficiales tiene.',
          },
          { captura: '03-oposiciones', pie: 'Catálogo de oposiciones filtrado por nivel.' },
          {
            texto:
              'La **ficha** de una oposición reúne sus convocatorias (fecha, plazas, requisitos, plazos y enlaces al BOE y al INAP), sus exámenes oficiales, el temario y las categorías. El número de preguntas de cada tema o categoría lleva a la práctica ya filtrada; los temas que aún no tienen preguntas, o tienen pocas, aparecen señalados. Si se conocen las fechas del plazo de solicitud, **Añadir el plazo al calendario** descarga un fichero .ics con un aviso antes de que cierre.',
          },
          { captura: '04-ficha', pie: 'Ficha de una oposición con su convocatoria.' },
        ],
      },
      {
        titulo: 'Practicar',
        bloques: [
          {
            texto:
              'En **Practicar** salen preguntas al azar. Elige una respuesta (con el ratón o con las teclas 1–4 / A–D) y pulsa **Corregir**: verás si has acertado, la explicación y el fundamento legal con enlace al artículo del BOE. Con **Filtros** eliges oposición, temas y categorías.',
          },
          { captura: '05-practicar', pie: 'Pregunta corregida, con su explicación y su fundamento legal.' },
        ],
      },
      {
        titulo: 'Exámenes',
        bloques: [
          {
            texto:
              'En **Exámenes** están los exámenes oficiales de convocatorias anteriores y las plantillas públicas. Desde cada examen puedes hacerlo en el navegador o **descargarlo en PDF**: el examen, una hoja de respuestas en blanco y las soluciones con el fundamento legal de cada respuesta.',
          },
          { captura: '06-examenes', pie: 'Catálogo de exámenes.' },
          { captura: '07-examen-oficial', pie: 'Un examen oficial: modos, puntuación y descarga en PDF.' },
          {
            texto:
              'Sin cuenta, las respuestas solo se guardan en tu navegador. Al corregir verás la nota y la solución de cada pregunta. Si una pregunta de un examen oficial se basa en una norma que ya no está vigente, aparece con el aviso **«Normativa no vigente»**: la respuesta es la que valía en la fecha del examen.',
          },
          { captura: '08-hacer-examen', pie: 'Haciendo un examen oficial.' },
        ],
      },
      {
        titulo: 'Pie de página y contacto',
        bloques: [
          {
            texto:
              'En el pie están los **enlaces de interés** (BOE, INAP, leyes básicas, recursos), esta **guía en PDF**, el formulario **Contacta con nosotros**, los textos legales, la solicitud de retirada por derechos de autor y el número de versión.',
          },
          { captura: '09-pie', pie: 'Pie de página.' },
          {
            texto:
              'En **Contacta con nosotros** puedes enviar dudas, sugerencias o errores. Sin cuenta hay que indicar un email para poder responderte.',
          },
          { captura: '10-contacto', pie: 'Formulario de contacto.' },
        ],
      },
    ],
  },
  {
    titulo: 'Opositor',
    subsecciones: [
      {
        titulo: 'Tu panel',
        bloques: [
          {
            texto:
              'Con cuenta, el inicio es tu panel. La tarjeta **Hoy** te dice qué toca ahora, por orden: terminar un examen a medias, el repaso del día (hasta tu tope), los temas de esta semana de tu plan, tu objetivo diario, clasificar tus fallos y estudiar con el temporizador; cada cosa con su botón, y lo hecho pasa al final. Debajo están tu plan, tu **racha** y tu **objetivo diario**, tus últimos exámenes y tu progreso por oposición.',
          },
          {
            texto:
              'La primera vez verás unos **primeros pasos**: elegir tu oposición, poner la fecha del examen para crear tu plan (o dejarlo para más tarde), responder tus primeras 10 preguntas y una visita rápida por la aplicación. Se pueden saltar con «Ya conozco la aplicación».',
          },
          {
            texto:
              'Arriba, **Estudiar** reúne el repaso, el plan, el tiempo de estudio, el cuaderno de errores y tus guardadas, y **Mi progreso** las estadísticas y tus medallas. En el móvil, la barra de abajo tiene Inicio, Practicar, Estudiar, Exámenes y Más.',
          },
          {
            texto:
              'En la ficha de cada oposición y en el inicio verás si el **plazo de solicitud** de su convocatoria está abierto y cuántos días quedan.',
          },
          {
            texto:
              'La primera vez te pregunta **qué oposición preparas** (se puede cambiar en «Mi cuenta» o con el botón «La preparo» de cada ficha). Con eso, la práctica empieza por tu oposición, el catálogo de exámenes muestra solo los tuyos y tus oposiciones salen primero en el inicio.',
          },
          { captura: '11-panel', pie: 'Panel del opositor.' },
          {
            texto:
              'Al practicar con cuenta, bajo cada pregunta puedes **marcarla**, escribir una **nota** personal, **reportar** un error (tres reportes la mandan a revisión) o pedir su **retirada** si reproduce una obra tuya.',
          },
        ],
      },
      {
        titulo: 'Repaso',
        bloques: [
          {
            texto:
              'El **repaso** usa repetición espaciada: cada pregunta que respondes entra en una caja; si la aciertas, vuelve a salir cada vez más tarde (1, 3, 7, 14 y 30 días) y, si la fallas, vuelve a la primera. Cada día te esperan las que tocan; también puedes repasar solo las falladas, las marcadas o **las que más te cuestan** (en las que tardas al menos una vez y media tu tiempo medio). Las estadísticas por tema dan también tu tiempo medio por pregunta. En **Guardadas** están tus marcadas y tus notas.',
          },
          {
            texto:
              'Si estudias muchas horas, en **Ajustes del repaso** puedes poner un **tope diario** (el repaso de hoy acaba al llegar a él, empezando por las cajas bajas y las más atrasadas, y te dice en cuántos días te pondrás al día) y elegir que **solo entren tus fallos y tus dudas**: lo que aciertes seguro practicando no llenará el repaso. En **Practicar** puedes estudiar en **bloques** de 10, 20, 30 o 50 preguntas con un resumen al final (acierto, tiempo y las falladas con su respuesta correcta), ver cuántas preguntas has visto con los filtros que tienes y practicar **solo las que no has visto nunca**. Puedes **guardar tus filtros** con un nombre (por ejemplo, «Ley 39/2015 arts. 1-30») y volver a ellos con un clic desde cualquier dispositivo; la práctica recuerda además los últimos que usaste. En los filtros también puedes practicar **por norma y artículo** (por ejemplo, la Ley 39/2015 del artículo 1 al 30): se ve cuántas preguntas tiene cada artículo.',
          },
          {
            texto:
              'Cuando fallas una pregunta (practicando, en el repaso o al revisar un examen) puedes anotar **por qué**: no lo sabía, despiste, confundí conceptos o leí mal. En el **Cuaderno de errores** (desde el repaso) ves cuántos fallos hay de cada tipo, con un consejo según el que más pesa, y la lista de preguntas falladas. Desde allí, o en **Crear examen → Mis falladas, Mis dudosas o Mis temas más flojos**, generas un examen con tus propias preguntas y la puntuación que quieras.',
          },
          {
            texto:
              'En **Tiempo de estudio** (desde tu racha o «Mi cuenta») tienes un **temporizador** por bloques de 15 a 90 minutos con descanso: al terminar un bloque se anota solo, con el tema si lo eliges, y sigue contando aunque cambies de página. También puedes anotar a mano un rato de biblioteca. Allí ves tus horas de cada día de las dos últimas semanas, separando el estudio del tiempo respondiendo preguntas, y en el plan de estudio cuánto has estudiado cada tema.',
          },
          {
            texto:
              'Si no estás seguro de una respuesta, pulsa **Dudo** antes de corregir (en la práctica, en el repaso y en los exámenes). Un acierto dudoso no sube de caja: vuelve a salir pronto. En **Estadísticas → Cuando dudas** ves cuánto aciertas cuando dudas y, con la puntuación del último ejercicio oficial de tu oposición, si te compensa contestar esas preguntas o dejarlas en blanco.',
          },
          { captura: '12-repaso', pie: 'Repaso de hoy.' },
        ],
      },
      {
        titulo: 'Plan de estudio',
        bloques: [
          {
            texto:
              'En **Plan de estudio** (desde el inicio o «Mi cuenta») eliges una convocatoria y la fecha del examen, y el temario se reparte por semanas desde la actual, dejando las últimas para **repasar y hacer simulacros**. Cada semana muestra sus temas, cuántas preguntas tiene cada uno y cuántas has visto, y un botón para practicarlos juntos; márcalos cuando los estudies. Los temas que aún no tienen preguntas en la aplicación aparecen marcados: estúdialos con el temario oficial y la normativa. Si te retrasas, el plan te avisa de los temas pendientes de semanas pasadas, y si cambia la fecha del examen, lo que no has marcado se vuelve a repartir. El inicio te recuerda los temas de la semana. Con **Añadir al calendario** descargas un fichero .ics con las semanas, el examen y el plazo de solicitud para Google Calendar, Outlook o el móvil (si cambias la fecha, vuelve a importarlo y se actualiza); desde la ficha de cada convocatoria puedes añadir solo su plazo.',
          },
          {
            texto:
              'En **Mi cuenta → Avisos por Telegram** puedes pedir que te avisemos cuando se abra el plazo de solicitud de tus oposiciones (y tres días antes de que cierre y el último día) y que cada lunes te recordemos los temas de la semana de tu plan. Por defecto no se envía ninguno; necesitas tener Telegram vinculado.',
          },
          {
            texto:
              'También puedes **practicar desde el bot de Telegram** con el que entras: `/repaso` te envía las preguntas que te tocan hoy, `/practicar` preguntas al azar de tus oposiciones y `/hoy` tu repaso pendiente, tu racha y los temas de la semana. Respondes con los botones (también **Dudo** y **En blanco**) y ves la explicación y el fundamento al momento. Lo que respondes allí cuenta igual que en la web. Solo funciona si ya tienes cuenta (la creas entrando en la web con Telegram) y has aceptado la política de privacidad. Las preguntas con tablas o imágenes solo salen en la web. En **Mi cuenta → Avisos por Telegram** puedes pedir además **una pregunta al día** a la hora que elijas (del repaso si te toca alguna) y **un resumen de tu semana** cada domingo por la tarde: respuestas, acierto, días practicados, tu tema más flojo y cuánto aciertas cuando dudas.',
          },
        ],
      },
      {
        titulo: 'Exámenes con cuenta',
        bloques: [
          {
            texto:
              'Con cuenta, un examen se puede hacer en modo **estudio** (sin tiempo; compruebas cada pregunta al momento) o **simulacro** (con el tiempo oficial y sin ayudas; la nota sale al final). Se guarda solo mientras respondes, puedes salir y seguir después, y queda en **Mis exámenes**. Las que marques con **Dudo** salen señaladas en el índice para revisarlas antes de entregar y, al corregir, verás qué nota habrías sacado dejándolas en blanco.',
          },
          {
            texto:
              'En **Crear examen** generas uno al azar o una plantilla propia: fija (eliges las preguntas buscándolas por su texto) o aleatoria (por categorías, temas u oposición).',
          },
          {
            texto:
              'En la ficha de un ejercicio oficial, **Simulacro como este ejercicio** genera un examen nuevo con preguntas del banco: los mismos temas en el mismo orden, sin repetir las del ejercicio, y la misma puntuación. Los supuestos prácticos y las tablas no se pueden generar, así que el tiempo se ajusta a las preguntas que quedan.',
          },
          {
            texto:
              'Si el tribunal publicó la **nota mínima** de un ejercicio (por ejemplo, el del Administrativo de 2025), al corregirlo verás si con tu nota lo habrías superado y, si se exige por partes, cómo vas en cada una. Es orientativo: en el proceso real cuentan además los méritos o los demás ejercicios.',
          },
          { captura: '13-crear-examen', pie: 'Crear un examen.' },
        ],
      },
      {
        titulo: 'Estadísticas y progreso',
        bloques: [
          {
            texto:
              'En **Estadísticas** ves tus aciertos por categoría, tema y oposición, su evolución en el tiempo y la comparación con la media de todos los usuarios. Desde cada fila se puede practicar justo eso.',
          },
          { captura: '14-estadisticas', pie: 'Estadísticas.' },
          {
            texto: 'En **Progreso** están tu racha, tu objetivo diario (lo puedes cambiar o desactivar) y tus medallas.',
          },
          { captura: '15-progreso', pie: 'Progreso y medallas.' },
        ],
      },
      {
        titulo: 'Tus preguntas, tus grupos y tu cuenta',
        bloques: [
          {
            texto:
              'En **Mis preguntas** puedes escribir preguntas propias (con opciones, explicación, temas, categorías y fundamento legal) o **importarlas** desde CSV, Excel, Aiken o GIFT. Mientras están en borrador solo las ves tú.',
          },
          { captura: '16-mis-preguntas', pie: 'Mis preguntas.' },
          {
            texto:
              'En **Mis grupos** aceptas las invitaciones de tu academia, ves los exámenes que te ha asignado (con su plazo), practicas sus categorías favoritas y, si el grupo lo tiene activado, ves el ranking.',
          },
          { captura: '17-mis-grupos', pie: 'Mis grupos.' },
          {
            texto:
              'En **Mi cuenta** puedes descargar todos tus datos (JSON o CSV) y borrar la cuenta. La descarga es un ZIP con tus datos y una página, `index.html`, que los muestra ordenados y con buscador al abrirla en el navegador, sin conexión. Al borrarla se eliminan tus datos personales y se conservan, sin tu nombre, las respuestas que alimentan las estadísticas generales.',
          },
          { captura: '18-cuenta', pie: 'Mi cuenta: tus datos y borrar la cuenta.' },
        ],
      },
    ],
  },
  {
    titulo: 'Empresa (academia)',
    subsecciones: [
      {
        titulo: 'Tu empresa',
        bloques: [
          {
            texto:
              'Cualquier usuario puede solicitar una empresa en **Mi cuenta → Empresa**, con su NIF o CIF. Cuando la administración la verifica, el propietario puede añadir **gestores** por nick y crear **grupos**.',
          },
          { captura: '19-empresa', pie: 'Mi empresa: equipo y grupos.' },
        ],
      },
      {
        titulo: 'Grupos',
        bloques: [
          {
            texto: 'En cada grupo:',
            puntos: [
              'Invitas alumnos por su nick; ellos aceptan desde «Mis grupos».',
              'Eliges las **categorías favoritas** que los alumnos practicarán.',
              'Asignas **exámenes** de la empresa con fecha de apertura y cierre (los alumnos con Telegram reciben un aviso).',
              'Ves los **resultados** del grupo y de cada alumno, solo con las preguntas de tu empresa y desde que el alumno entró.',
              'Activas, si quieres, un **ranking** para los alumnos.',
            ],
          },
          { captura: '20-grupo', pie: 'Un grupo: alumnos, exámenes asignados y resultados.' },
          {
            texto:
              'Las **preguntas y categorías propias** de la empresa se crean desde su página de preguntas: pueden ser solo para la empresa y sus alumnos o públicas para todos.',
          },
        ],
      },
    ],
  },
  {
    titulo: 'Administración',
    subsecciones: [
      {
        titulo: 'Panel',
        bloques: [
          {
            texto:
              'El panel de **Administración** da acceso a cada sección y marca lo pendiente: preguntas en revisión, empresas por verificar, solicitudes de retirada y mensajes de contacto.',
          },
          { captura: '21-admin', pie: 'Panel de administración.' },
        ],
      },
      {
        titulo: 'Atender lo pendiente',
        bloques: [
          {
            puntos: [
              '**Revisión:** preguntas con varios reportes. Se descartan los reportes, se corrige la pregunta o se retira.',
              '**Empresas:** verificar, rechazar con motivo o suspender.',
              '**Usuarios:** buscar una cuenta por nick y suspenderla (con un motivo) o reactivarla. Una cuenta suspendida no puede entrar.',
              '**Avisos generales:** un mensaje para todos (por ejemplo, «El sábado de 8:00 a 10:00 el servidor estará en mantenimiento») que se muestra encima de todas las páginas entre las fechas que indiques. Cada visitante puede cerrarlo.',
              '**Derechos de autor:** aceptar la retirada (la pregunta deja de salir) o rechazarla con motivo.',
              '**Contacto:** leer los mensajes, responder por email si lo dejaron y marcarlos como atendidos con una nota.',
            ],
          },
          { captura: '22-revision', pie: 'Cola de revisión.' },
        ],
      },
      {
        titulo: 'Contenido',
        bloques: [
          {
            texto:
              'La administración mantiene las oposiciones con su temario y sus convocatorias (sus datos y enlaces se ven en la ficha pública), los exámenes oficiales (con la nota mínima publicada para superarlos, del ejercicio o de cada parte, si se conoce), las preguntas, las categorías, las normas y los **enlaces de interés** del pie, que se agrupan por categorías y se pueden ordenar u ocultar.',
          },
          { captura: '23-enlaces', pie: 'Enlaces de interés.' },
          {
            texto:
              'Cuando cambia una ley, **Registrar modificación** en la norma pone en revisión las preguntas que la citan. En el editor de cada pregunta se corrige, se confirma que sigue vigente o se **marca como obsoleta**: deja de salir en la práctica, el repaso y las plantillas, y en su examen oficial sale con el aviso de normativa no vigente. Se puede deshacer.',
          },
          { captura: '24-editor', pie: 'Editor de una pregunta, con la opción de marcarla como obsoleta.' },
          {
            texto:
              'En **Paquetes de contenido** se importa contenido preparado fuera de la aplicación (oposiciones, temarios, normas, categorías, preguntas, exámenes oficiales y plantillas) y se exporta el actual, completo o de una oposición. Al subir un paquete se ve qué crearía y qué cambiaría, pregunta a pregunta y campo a campo, sin modificar nada; después se **aplica** o se **descarta**. Cada pregunta lleva una clave estable, así que una corrección actualiza la misma pregunta con una versión nueva en lugar de duplicarla.',
          },
          { captura: '25-paquetes', pie: 'Paquetes de contenido: importación con vista previa y exportación.' },
        ],
      },
    ],
  },
  {
    titulo: 'En el móvil',
    subsecciones: [
      {
        titulo: 'Aplicación instalable',
        bloques: [
          {
            texto:
              'En el móvil la navegación pasa a una barra inferior. Desde el menú del navegador, «Añadir a pantalla de inicio» (o «Instalar aplicación») la deja como una aplicación más. Las oposiciones, el contacto y la guía están en el pie.',
          },
          { captura: '26-movil', pie: 'Practicar en el móvil.' },
        ],
      },
    ],
  },
]

const capturadas = new Set<string>()

async function capturar(page: Page, nombre: string, opciones: { elemento?: string } = {}) {
  await page.waitForLoadState('networkidle')
  await page.evaluate(() => document.fonts.ready)
  const ruta = join(CAPTURAS, `${nombre}.jpg`)
  if (opciones.elemento) await page.locator(opciones.elemento).screenshot({ path: ruta, type: 'jpeg', quality: 80 })
  else await page.screenshot({ path: ruta, type: 'jpeg', quality: 80 })
  capturadas.add(nombre)
}

test('genera la guía de usuario', async ({ browser, request }) => {
  test.setTimeout(240_000)
  mkdirSync(CAPTURAS, { recursive: true })
  const examenes = (await (await request.get('/api/v1/examenes/oficiales')).json()) as { id: number }[]
  const oposiciones = (await (await request.get('/api/v1/oposiciones/catalogo')).json()) as { id: number; convocatorias: number; preguntas: number }[]
  const oposicion = [...oposiciones].sort((a, b) => b.convocatorias - a.convocatorias || b.preguntas - a.preguntas)[0]
  // Los avisos generales son coyunturales: la guía se captura sin ellos
  const sinAvisos = async (c: import('@playwright/test').BrowserContext) => {
    await c.route('**/api/v1/avisos', (r) => r.fulfill({ json: [] }))
    return c.newPage()
  }
  const nuevo = async () => sinAvisos(await browser.newContext({ viewport: { width: 1280, height: 800 }, locale: 'es-ES' }))

  // Sin cuenta
  const anonimo = await nuevo()
  await anonimo.goto('/')
  await capturar(anonimo, '01-inicio')
  await anonimo.goto('/entrar')
  // El acceso de desarrollo solo existe en local: no sale en la guía
  await anonimo.getByRole('heading', { name: 'Acceso de desarrollo' }).waitFor()
  await anonimo.evaluate(() => {
    const titulo = [...document.querySelectorAll('h2')].find((h) => h.textContent === 'Acceso de desarrollo')
    titulo?.parentElement?.remove()
  })
  await capturar(anonimo, '02-entrar')
  await anonimo.goto('/oposiciones?nivel=A2')
  await capturar(anonimo, '03-oposiciones')
  await anonimo.goto(`/oposiciones/${oposicion.id}`)
  await capturar(anonimo, '04-ficha')
  await anonimo.goto('/practicar')
  await anonimo.getByRole('radiogroup').getByRole('radio').first().click()
  await anonimo.getByRole('button', { name: 'Corregir' }).click()
  await expect(anonimo.getByText(/^(¡Correcta!|No es correcta)$/)).toBeVisible()
  await anonimo.getByText(/^(¡Correcta!|No es correcta)$/).scrollIntoViewIfNeeded()
  // Que termine la animación del acierto
  await anonimo.waitForTimeout(2500)
  await capturar(anonimo, '05-practicar')
  await anonimo.goto('/examenes')
  await capturar(anonimo, '06-examenes')
  await anonimo.goto(`/examenes/oficiales/${examenes[0].id}`)
  await capturar(anonimo, '07-examen-oficial')
  await anonimo.goto(`/examenes/sin-sesion/oficial/${examenes[0].id}`)
  await anonimo.locator('fieldset').nth(1).getByRole('radio').first().check({ force: true })
  await capturar(anonimo, '08-hacer-examen')
  await anonimo.goto('/')
  await capturar(anonimo, '09-pie', { elemento: 'footer' })
  await anonimo.goto('/contacto')
  await capturar(anonimo, '10-contacto')

  // Opositor
  const opositor = await nuevo()
  await entrarComo(opositor, 'opositor')
  await opositor.goto('/')
  await capturar(opositor, '11-panel')
  await opositor.goto('/repaso')
  await capturar(opositor, '12-repaso')
  await opositor.goto('/examenes/crear')
  await capturar(opositor, '13-crear-examen')
  await opositor.goto('/estadisticas')
  await capturar(opositor, '14-estadisticas')
  await opositor.goto('/progreso')
  await capturar(opositor, '15-progreso')
  await opositor.goto('/mis-preguntas')
  await capturar(opositor, '16-mis-preguntas')
  await opositor.goto('/mis-grupos')
  await capturar(opositor, '17-mis-grupos')
  await opositor.goto('/cuenta')
  await capturar(opositor, '18-cuenta')

  // Empresa
  const empresa = await nuevo()
  await entrarComo(empresa, 'empresa')
  await empresa.goto('/empresa')
  await capturar(empresa, '19-empresa')
  const grupo = empresa.locator('a[href^="/grupos/"]').first()
  if ((await grupo.count()) > 0) {
    await grupo.click()
    await capturar(empresa, '20-grupo')
  }

  // Administración
  const admin = await nuevo()
  await entrarComo(admin, 'administrador')
  await admin.goto('/admin')
  await capturar(admin, '21-admin')
  await admin.goto('/admin/revision')
  await capturar(admin, '22-revision')
  await admin.goto('/admin/enlaces')
  await capturar(admin, '23-enlaces')
  await admin.goto('/admin/preguntas')
  // La primera pregunta de la lista (el primer enlace es «Nueva pregunta»)
  await expect(admin.locator('a[href^="/admin/preguntas/"]').nth(1)).toBeVisible()
  const pregunta = await admin.evaluate(() => [...document.querySelectorAll('a')].map((a) => a.getAttribute('href') ?? '').find((h) => /^\/admin\/preguntas\/\d+$/.test(h)))
  await admin.goto(pregunta!)
  await expect(admin.getByRole('button', { name: /Marcar como obsoleta/ })).toBeVisible()
  await capturar(admin, '24-editor')
  await admin.goto('/admin/paquetes')
  await expect(admin.getByRole('heading', { name: 'Paquetes de contenido' })).toBeVisible()
  await capturar(admin, '25-paquetes')

  // Móvil
  const movil = await sinAvisos(await browser.newContext({ viewport: { width: 412, height: 860 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true, locale: 'es-ES' }))
  await movil.goto('/practicar')
  await expect(movil.getByRole('radiogroup')).toBeVisible()
  await capturar(movil, '26-movil')

  // Documentos
  writeFileSync(join(DOCS, 'guia-usuario.md'), markdown())
  await anonimo.setContent(html(), { waitUntil: 'load' })
  await anonimo.pdf({
    path: PDF,
    format: 'A4',
    printBackground: true,
    margin: { top: '18mm', bottom: '18mm', left: '16mm', right: '16mm' },
    displayHeaderFooter: true,
    headerTemplate: '<span></span>',
    footerTemplate: `<div style="font-size:8px;width:100%;text-align:center;color:#777">Guía de usuario · versión ${VERSION} · página <span class="pageNumber"></span> de <span class="totalPages"></span></div>`,
  })
})

// --- Salidas ---

const fecha = new Date().toLocaleDateString('es-ES', { dateStyle: 'long', timeZone: 'Europe/Madrid' })

function bloques(cb: (b: Bloque) => string) {
  return (s: { bloques: Bloque[] }) => s.bloques.filter((b) => !b.captura || capturadas.has(b.captura)).map(cb).join('')
}

function markdown() {
  let md = `# Guía de usuario\n\nVersión ${VERSION} · ${fecha}. Generada con \`npm run guia\` (\`frontend/e2e/guia-usuario.gen.ts\`): no la edites a mano. También se descarga en PDF desde el pie de la web.\n\n`
  md += GUIA.map((s, i) => `${i + 1}. [${s.titulo}](#${ancla(s.titulo)})`).join('\n') + '\n\n'
  for (const s of GUIA) {
    md += `## ${s.titulo}\n\n`
    for (const sub of s.subsecciones) {
      md += `### ${sub.titulo}\n\n`
      md += bloques((b) => {
        let t = ''
        if (b.texto) t += `${b.texto}\n\n`
        if (b.puntos) t += b.puntos.map((p) => `- ${p}`).join('\n') + '\n\n'
        if (b.captura) t += `![${b.pie ?? ''}](capturas/${b.captura}.jpg)\n*${b.pie ?? ''}*\n\n`
        return t
      })(sub)
    }
  }
  return md
}

function ancla(texto: string) {
  return texto.toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/[^a-z0-9 -]/g, '').trim().replace(/ +/g, '-')
}

const negritas = (t: string) => t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')

function html() {
  const imagen = (n: string) => `data:image/jpeg;base64,${readFileSync(join(CAPTURAS, `${n}.jpg`)).toString('base64')}`
  const cuerpo = GUIA.map(
    (s, i) =>
      `<section><h2 id="s${i}">${i + 1}. ${negritas(s.titulo)}</h2>` +
      s.subsecciones
        .map(
          (sub) =>
            `<h3>${negritas(sub.titulo)}</h3>` +
            bloques((b) => {
              let t = ''
              if (b.texto) t += `<p>${negritas(b.texto)}</p>`
              if (b.puntos) t += `<ul>${b.puntos.map((p) => `<li>${negritas(p)}</li>`).join('')}</ul>`
              if (b.captura)
                t += `<figure class="${b.captura === '26-movil' ? 'movil' : ''}"><img src="${imagen(b.captura)}" alt=""><figcaption>${negritas(b.pie ?? '')}</figcaption></figure>`
              return t
            })(sub),
        )
        .join('') +
      '</section>',
  ).join('')
  return `<!doctype html><html lang="es"><head><meta charset="utf-8"><title>Guía de usuario</title><style>
    body{font-family:'Segoe UI',Inter,Arial,sans-serif;color:#1b1d2a;font-size:11pt;line-height:1.5}
    .portada{height:240mm;display:flex;flex-direction:column;justify-content:center;page-break-after:always}
    .portada .logo{width:56px;height:56px;border-radius:14px;background:#2b3bb0;color:#fff;font-size:32px;font-weight:800;display:grid;place-items:center}
    .portada h1{font-size:34pt;margin:18px 0 4px} .portada p{color:#555;margin:2px 0}
    .indice{page-break-after:always} .indice li{margin:6px 0;font-size:13pt}
    section{page-break-before:always} section:first-of-type{page-break-before:auto}
    h2{color:#2b3bb0;font-size:20pt;margin:0 0 8px} h3{font-size:13pt;margin:18px 0 6px}
    p,li{margin:6px 0} figure{margin:10px 0 16px;page-break-inside:avoid;text-align:center}
    figure img{max-width:100%;max-height:150mm;border:1px solid #ddd;border-radius:6px}
    figure.movil img{max-width:45%} figcaption{font-size:9pt;color:#666;margin-top:4px}
  </style></head><body>
    <div class="portada"><div class="logo">O</div><h1>Guía de usuario</h1><p>Aplicación de preparación de oposiciones</p><p>Versión ${VERSION} · ${fecha}</p></div>
    <div class="indice"><h2>Contenido</h2><ol>${GUIA.map((s) => `<li>${negritas(s.titulo)}</li>`).join('')}</ol></div>
    ${cuerpo}
  </body></html>`
}
