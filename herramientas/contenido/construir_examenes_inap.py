"""Añade a datos-demostracion.json los ejercicios oficiales de 2025 de Auxiliar, TAI, Gestión y GSI que publica
la sede del INAP con su plantilla definitiva (fuentes de extraer_examen_inap.py). Los del Cuerpo General
Administrativo los genera construir_advo.py, con temas revisados a mano.

- Cada ejercicio cuelga de su convocatoria de 2025 (ingreso libre o promoción interna, de construir_inap.py).
- Las anuladas se sustituyen por las de reserva, por orden; las reservas sobrantes de la primera parte van al
  banco; las preguntas de los supuestos son solo de examen.
- El tema de cada pregunta es el revisado a mano en fuentes/temas/<fuente> («sección» o «sección R» para las
  reservas → número → índice del temario base). Si falta, se asigna por parecido de su texto (raíces de palabras, tf-idf) con cada tema de esa
  convocatoria: su epígrafe y las preguntas del fichero que ya tienen ese tema. Es una asignación automática, no
  revisada a mano: medida contra las preguntas del banco acierta el tema exacto en torno al 60 % de las veces.
- En el ejercicio de promoción interna de Auxiliar, las preguntas 21 a 40 se refieren a capturas de Word, Excel,
  Access y Outlook del cuestionario: van en bloques cuyo enunciado incluye la captura (fuentes/imagenes, extraídas
  del PDF oficial, en la sección «imagenes» del paquete) y son solo de examen.
- Una pregunta que ya está en el fichero (de otro ejercicio o del banco) se reutiliza con sus temas.
- Las preguntas de HTML o XML citan etiquetas («<div>»), que la aplicación rechaza como HTML: tras cada «<» que
  abriría una etiqueta se inserta un separador invisible (U+2060, WORD JOINER), de modo que se ve igual pero ningún
  navegador lo interpreta como HTML (el PDF lo quita). Un enunciado de menos de 10 caracteres se amplía (ENUNCIADOS).

Se puede repetir: quita los exámenes que genera y los vuelve a añadir. Va después de construir_advo.py."""
import base64
import json
import math
import re
import unicodedata
from collections import Counter
from pathlib import Path

S = Path(__file__).resolve().parent
DESTINO = S.parents[1] / 'backend' / 'src' / 'main' / 'resources' / 'demo' / 'datos-demostracion.json'
datos = json.load(open(DESTINO, encoding='utf-8'))
SEDE = 'https://sede.inap.gob.es/sites/sede/files/public/'
LIBRE_25 = 'Ingreso libre. Convocatoria 2025'
PI_25 = 'Promoción interna. Convocatoria 2025'
BOE_25 = 'Resolución de 18 de diciembre de 2025, BOE-A-2025-26262'
NOTA = 'En el proceso real cada parte se califica por separado; aquí la nota es la suma.'


def ejercicio_unico(parte, supuesto, minutos, error):
    return (f'{minutos} minutos: un cuestionario de {parte} preguntas y un supuesto práctico de {supuesto} preguntas a '
            f'elegir entre dos. Cada error descuenta {error} de un acierto. {NOTA}')


EXAMENES = [
    {'oposicion': 'TAILI', 'fuente': 'tai25_libre.json', 'clave': 'TAILI-2026-', 'convocatoria': LIBRE_25,
     'titulo': 'Ejercicio único del 23 de mayo de 2026 (modelo A)', 'fecha': '2026-05-23', 'duracion': 120, 'fallo': 0.3333,
     'detalle': 'INAP · TAI · ingreso libre, convocatoria 2025 · ejercicio del 23/05/2026, modelo A',
     'descripcion': f'Ejercicio único de la convocatoria de ingreso libre de 2025 ({BOE_25}), modelo A, con la plantilla '
                    'definitiva del INAP. ' + ejercicio_unico(80, 20, 120, 'un tercio'),
     'cuestionario': SEDE + '2026-05/Cuestionario%20TAI-L-ModeloA.pdf',
     'plantilla': SEDE + '2026-10/PlantillarespuestasDefTAI-L-A_G4WN8WY1M8_154AB89SD658.pdf'},
    {'oposicion': 'TAILI', 'fuente': 'tai25_libre_extraordinario.json', 'clave': 'TAILI-2026EX-', 'convocatoria': LIBRE_25,
     'titulo': 'Llamamiento extraordinario del 24 de julio de 2026', 'fecha': '2026-07-24', 'duracion': 120, 'fallo': 0.3333,
     'detalle': 'INAP · TAI · ingreso libre, convocatoria 2025 · llamamiento extraordinario del 24/07/2026',
     'descripcion': f'Ejercicio único del llamamiento extraordinario de la convocatoria de ingreso libre de 2025 ({BOE_25}), '
                    'con la plantilla definitiva del INAP. ' + ejercicio_unico(80, 20, 120, 'un tercio'),
     'cuestionario': SEDE + '2026-07/cuestionario_TAI-L_ext_9QVS9NM8ER_154AB89SD658.pdf',
     'plantilla': SEDE + '2026-10/PlantillarespuestasDefTAI-L-EXTRAORDINARIO_1E0IFRJ3RK_154AB89SD658.pdf'},
    {'oposicion': 'TAILI', 'fuente': 'tai25_pi.json', 'clave': 'TAILI-2025PI-', 'convocatoria': PI_25,
     'titulo': 'Ejercicio único de promoción interna del 23 de mayo de 2026 (modelo A)', 'fecha': '2026-05-23',
     'duracion': 90, 'fallo': 0.25,
     'detalle': 'INAP · TAI · promoción interna, convocatoria 2025 · ejercicio del 23/05/2026, modelo A',
     'descripcion': f'Ejercicio único de la convocatoria de promoción interna de 2025 ({BOE_25}, anexo VI), modelo A, con la '
                    'plantilla definitiva del INAP. ' + ejercicio_unico(50, 12, 90, 'un cuarto'),
     'cuestionario': SEDE + '2026-05/Cuestionario%20TAI-P-ModeloA.pdf',
     'plantilla': SEDE + '2026-10/Plantilla%20respuestas%20Def%20TAI-P-A.pdf'},
    {'oposicion': 'GACELI', 'fuente': 'gace25_libre.json', 'clave': 'GACELI-2026-', 'convocatoria': LIBRE_25,
     'titulo': 'Primer ejercicio del 23 de mayo de 2026', 'fecha': '2026-05-23', 'duracion': 90, 'fallo': 0.3333,
     'detalle': 'INAP · Gestión de la Administración Civil · ingreso libre, convocatoria 2025 · primer ejercicio del 23/05/2026',
     'descripcion': f'Primer ejercicio de la convocatoria de ingreso libre de 2025 ({BOE_25}), con la plantilla definitiva '
                    'del INAP: cuestionario de 100 preguntas sobre el programa en 90 minutos. Cada error descuenta un tercio de '
                    'un acierto. El segundo ejercicio (supuesto práctico de desarrollo) no se incluye.',
     'cuestionario': SEDE + '2026-05/Cuestionario%20GACE-L%201ej.pdf',
     'plantilla': SEDE + '2026-09/Plantilla%20respuestas%20GACE-L_DEFINITIVA.pdf'},
    {'oposicion': 'GACELI', 'fuente': 'gace25_libre_extraordinario.json', 'clave': 'GACELI-2026EX-', 'convocatoria': LIBRE_25,
     'titulo': 'Primer ejercicio: llamamiento extraordinario del 24 de julio de 2026', 'fecha': '2026-07-24', 'duracion': 90,
     'fallo': 0.3333,
     'detalle': 'INAP · Gestión de la Administración Civil · ingreso libre, convocatoria 2025 · llamamiento extraordinario del 24/07/2026',
     'descripcion': f'Primer ejercicio del llamamiento extraordinario de la convocatoria de ingreso libre de 2025 ({BOE_25}), '
                    'con la plantilla definitiva del INAP: cuestionario de 100 preguntas en 90 minutos. Cada error descuenta un '
                    'tercio de un acierto.',
     'cuestionario': SEDE + '2026-07/cuestionario_GACE-L_ext1ej_KPY9EHK646_154AB89SD658.pdf',
     'plantilla': SEDE + '2026-09/Plantilla%20respuestas%20GACE-L%20extra%20-DEFINITIVA.pdf'},
    {'oposicion': 'GACELI', 'fuente': 'gace25_pi.json', 'clave': 'GACELI-2025PI-', 'convocatoria': PI_25,
     'titulo': 'Primer ejercicio de promoción interna del 23 de mayo de 2026', 'fecha': '2026-05-23', 'duracion': 90,
     'fallo': 0.25,
     'detalle': 'INAP · Gestión de la Administración Civil · promoción interna, convocatoria 2025 · primer ejercicio del 23/05/2026',
     'descripcion': f'Primer ejercicio de la convocatoria de promoción interna de 2025 ({BOE_25}, anexo VIII), con la '
                    'plantilla definitiva del INAP: cuestionario de 100 preguntas en 90 minutos. Cada error descuenta un cuarto '
                    'de un acierto.',
     'cuestionario': SEDE + '2026-05/Cuestionario%20GACE-P%201ej.pdf',
     'plantilla': SEDE + '2026-09/Plantilla%20respuestas%20GACE-P_DEFINITIVA.pdf'},
    {'oposicion': 'GSILI', 'fuente': 'gsi25_libre.json', 'clave': 'GSILI-2026-', 'convocatoria': LIBRE_25,
     'titulo': 'Primer ejercicio del 23 de mayo de 2026', 'fecha': '2026-05-23', 'duracion': 90, 'fallo': 0.3333,
     'detalle': 'INAP · Gestión de Sistemas e Informática · ingreso libre, convocatoria 2025 · primer ejercicio del 23/05/2026',
     'descripcion': f'Primer ejercicio de la convocatoria de ingreso libre de 2025 ({BOE_25}), con la plantilla definitiva '
                    'del INAP: cuestionario de 100 preguntas en 90 minutos. Cada error descuenta un tercio de un acierto. El '
                    'segundo ejercicio (supuesto práctico de desarrollo) no se incluye.',
     'cuestionario': SEDE + '2026-05/Cuestionario-GSI-L%201ej.pdf',
     'plantilla': SEDE + '2026-09/Plantilla%20DEFINITIVA%20respuestas%20GSI-L%20OEP2025.pdf'},
    {'oposicion': 'GSILI', 'fuente': 'gsi25_pi.json', 'clave': 'GSILI-2025PI-', 'convocatoria': PI_25,
     'titulo': 'Primer ejercicio de promoción interna del 23 de mayo de 2026', 'fecha': '2026-05-23', 'duracion': 90,
     'fallo': 0.25,
     'detalle': 'INAP · Gestión de Sistemas e Informática · promoción interna, convocatoria 2025 · primer ejercicio del 23/05/2026',
     'descripcion': f'Primer ejercicio de la convocatoria de promoción interna de 2025 ({BOE_25}, anexo X), con la plantilla '
                    'definitiva del INAP: cuestionario de 100 preguntas en 90 minutos. Cada error descuenta un cuarto de un '
                    'acierto.',
     'cuestionario': SEDE + '2026-05/Cuestionario-GSI-PI%201ej.pdf',
     'plantilla': SEDE + '2026-09/Plantilla%20DEFINITIVA%20respuestas%20GSI-PI%20OEP2025.pdf'},
    {'oposicion': 'AUXLI', 'fuente': 'aux25_pi.json', 'clave': 'AUXLI-2025PI-', 'convocatoria': PI_25,
     'titulo': 'Ejercicio único de promoción interna del 23 de mayo de 2026 (modelo A)', 'fecha': '2026-05-23',
     'duracion': 60, 'fallo': 0.25,
     'detalle': 'INAP · Auxiliar · promoción interna, convocatoria 2025 · ejercicio del 23/05/2026, modelo A',
     'descripcion': f'Ejercicio único de la convocatoria de promoción interna de 2025 ({BOE_25}, anexo II), modelo A, con la '
                    'plantilla definitiva del INAP: cuestionario de 40 preguntas de informática básica y ofimática en 60 '
                    'minutos. Cada error descuenta un cuarto de un acierto.',
     'bloques': [(1, 20, 'Informática básica', None), (21, 25, 'Microsoft Word 365', 'aux25-pi-word'),
                 (26, 30, 'Microsoft Excel 365', 'aux25-pi-excel'),
                 (31, 35, 'Microsoft Access 365', 'aux25-pi-access'),
                 (36, 40, 'Microsoft Outlook 365', 'aux25-pi-outlook')],
     'cuestionario': SEDE + '2026-05/Cuestionario%20AUX-P%20MODELO%20A.pdf',
     'plantilla': SEDE + '2026-10/PLANTILLA%20RESPUESTAS%20DEFINITIVA%20AUX-PI-ModeloA.pdf'},
]


ETIQUETA = re.compile(r'<(?=[/!?]?[a-zA-Z!?])')
INVISIBLE = '\u2060'
# Enunciados oficiales demasiado cortos para la aplicación (mínimo 10 caracteres)
ENUNCIADOS = {'LDIF es:': 'El formato LDIF es:'}


def sin_etiquetas(t):
    return ETIQUETA.sub('<' + INVISIBLE, t)


# Capturas de los cuestionarios: fichero en fuentes/imagenes, qué muestran (frase del enunciado) y texto alternativo
IMAGENES = {
    'aux25-pi-word': ('aux25-pi-word.png', 'un documento de Word 365', (
        'Captura de Word 365 con la pestaña Inicio de la cinta de opciones. El documento tiene, a la izquierda, una '
        'flecha negra gruesa y, centrado, el título «Luxación», separado del texto por más espacio que el resto de '
        'párrafos. El primer párrafo empieza con una «E» grande que ocupa tres líneas: «Es posible que sea difícil '
        'diferenciar entre un hueso dislocado y un hueso fracturado. Ambos se consideran situaciones de emergencia y '
        'los primeros auxilios para tratarlos son los mismos.» A su derecha, un cuadro con borde: «La recuperación de '
        'lesiones (en cursiva y subrayado) en los ligamentos circundantes de una articulación dislocada toma '
        'generalmente entre 3 y 6 semanas.» Segundo párrafo: «En medicina, una dislocación es una separación de dos '
        'huesos en el lugar donde se encuentran en la articulación. Un hueso dislocado es un hueso que ya no está en '
        'su posición normal. Las dislocaciones generalmente son causadas por un impacto súbito a la articulación y con '
        'frecuencia se presentan después de un golpe, una caída u otro trauma.», donde «articulación» aparece '
        'subrayada y en azul.')),
    'aux25-pi-excel': ('aux25-pi-excel.png', 'una hoja de cálculo de Excel 365', (
        'Captura de Excel 365, hoja «Precio y coste», con la celda C10 seleccionada. Rango A1:F6 con bordes: '
        'cabeceras Num, Precio, Coste, Pedido, Entregado y Demora. Fila 2: 1; 2.384,07; 1.481,94; 18/01/2024; '
        '22-ene.-24; 4 días. Fila 3: 2; 54,99; 20,57; 05/08/2024; 11/ago/24; 6 días. Fila 4: 3; 742,35; 461,44; '
        '13/02/2024; 14-feb.-24; 1 días. Fila 5: 4; 1.000,44; 605,65; 10/11/2024; 12-nov.-24; 2 días. Fila 6, en '
        'negrita y con borde superior: 4; «€ 4.181,85»; «1.481,94 €»; celdas vacías; 13 días.')),
    'aux25-pi-access': ('aux25-pi-access.jpg', 'la vista Diseño de una tabla de Access 365', (
        'Captura de Access 365: base de datos «administración de contactos», tabla Contactos en vista Diseño (pestaña '
        'Diseño de tabla). Panel de navegación «Todos los objetos» con Tablas (Configuración, Contactos), Consultas '
        '(Contactos totales), Formularios (Detalles del contacto, Lista de contactos), Informes (Agenda de teléfonos, '
        'Directorio), Macros y Módulos. Campos y tipos: ID Autonumeración (clave principal); Empresa Sí/No; Nombre, '
        'Dirección de correo electrónico y Puesto Texto corto; Teléfono del trabajo, Teléfono particular y Teléfono '
        'móvil Número; Número de fax, Dirección, Ciudad, Estado o provincia, Código Postal y País o región Texto corto; '
        'Página web Hipervínculo; Notas Texto largo; Datos adjuntos Datos adjuntos; Categoría Objeto OLE; Soporte '
        'Calculado (seleccionado). Propiedades del campo Soporte: Expresión SiInm([Empresa]=Verdadero;"Disponible";'
        '"Consultar"); Tipo de resultado Texto corto; Formato «>»; Título Soporte; Alineación del texto Izquierda.')),
    'aux25-pi-outlook': ('aux25-pi-outlook.png', 'la ficha de un contacto de Outlook 365', (
        'Captura de Outlook 365 en Contactos: abierta la ficha del contacto «MANUEL SÁNCHEZ SÁNCHEZ», con la pestaña '
        'Contacto de su cinta de opciones (grupos Acciones: Guardar y cerrar, Eliminar, Guardar y nuevo, Reenviar, '
        'Enviar a OneNote; Mostrar: General, Detalles, Certificados, Todos los campos; Comunicar: Correo electrónico, '
        'Reunión, Más; Nombres; Opciones; Etiquetas; Inmersivo; Actualizar; Zoom) y las pestañas Archivo, Contacto, '
        'Insertar, Formato de texto, Revisar y Ayuda. Datos: puesto Auxiliar Administrativo, correo '
        'manuel.sanchez@correo.es, teléfono del trabajo 911231234 y particular 666777888, y su tarjeta de '
        'presentación a la derecha. Detrás, la ventana principal con la pestaña Inicio y el panel «Mis contactos».')),
}


def normal(t):
    t = ''.join(c for c in unicodedata.normalize('NFD', t.replace(INVISIBLE, ''))
                if not unicodedata.category(c).startswith('M'))
    t = re.sub(r"""[.,;:¡!¿?"'«»“”‘’()\[\]{}…·]+""", ' ', t.lower())
    return re.sub(r'\s+', ' ', t).strip()


def huella(p):
    """Igual que NormalizadorPregunta.hash del backend."""
    return normal(p['enunciado']) + '\0' + '\0'.join(sorted(normal(o) for o in p['opciones']))


VACIAS = set('para como entre sobre segun cual cuales donde desde hasta este esta estos estas siguiente siguientes '
             'opcion opciones respuesta correcta indique afirmacion afirmaciones todas ninguna anteriores dicho dicha '
             'tiene puede deben debe sera seran parte caso articulo apartado conforme acuerdo establece dispuesto '
             'ley real decreto tema'.split())


def raices(t):
    t = ''.join(c for c in unicodedata.normalize('NFD', t) if not unicodedata.category(c).startswith('M')).lower()
    return [w[:6] for w in re.findall(r'[a-z0-9]+', t) if len(w) > 3 and w not in VACIAS]


def texto_pregunta(p):
    return p['enunciado'] + ' ' + ' '.join(p['opciones'])


def clasificador(oposicion, indices, entrenamiento):
    """Función texto -> índice del tema más parecido de entre `indices`. Cada tema se describe con su epígrafe
    (con más peso) y las palabras de las preguntas de `entrenamiento` [(texto, temas)] que ya lo tienen."""
    tf = {i: Counter() for i in indices}
    for i in indices:
        for w in raices(oposicion['temario'][i]['descripcion']):
            tf[i][w] += 4
    for txt, temas in entrenamiento:
        ws = set(raices(txt))
        for c, i in temas:
            if c == oposicion['clave'] and i in tf:
                tf[i].update(ws)
    df = Counter(w for t in tf.values() for w in t)
    idf = {w: math.log(len(tf) / n) for w, n in df.items()}
    norma = {i: math.sqrt(sum((idf[w] * (1 + math.log(n))) ** 2 for w, n in t.items())) or 1 for i, t in tf.items()}

    def tema(txt):
        ws = set(raices(txt))
        puntos = {i: sum(idf[w] * (1 + math.log(tf[i][w])) for w in ws if w in tf[i]) / norma[i] for i in indices}
        return max(indices, key=lambda i: (puntos[i], -indices.index(i)))
    return tema


por_clave = {o['clave']: o for o in datos['oposiciones']}
categoria_de = {}
for c in datos['categorias']:
    for o, i in c['temas']:
        categoria_de.setdefault((o, i), c['nombre'])
titulos = {(x['oposicion'], x['titulo']) for x in EXAMENES}
datos['imagenes'] = [i for i in datos.get('imagenes', []) if i['clave'] not in IMAGENES]
datos['examenes'] = [e for e in datos['examenes'] if (e['oposicion'], e['titulo']) not in titulos]
claves_banco = {x['clave'] for x in EXAMENES}
datos['preguntas'] = [p for p in datos['preguntas'] if not any(p['clave'].startswith(x) for x in claves_banco)]
por_huella = {}
for p in datos['preguntas']:
    por_huella.setdefault(huella(p), p)
for e in datos['examenes']:
    for s in e['secciones']:
        for pn in s['preguntas']:
            por_huella.setdefault(huella(pn['pregunta']), pn['pregunta'])
# Lo que ya hay en el fichero, antes de añadir nada: así la clasificación no depende del orden de los ejercicios
ENTRENAMIENTO = [(texto_pregunta(p), [list(t) for t in p['temas']]) for p in por_huella.values()]


def opciones_repetidas(q):
    vistas = [normal(o) for o in q['opciones']]
    return len(set(vistas)) != len(vistas)


resumen = []
for cfg in EXAMENES:
    o = por_clave[cfg['oposicion']]
    convocatoria = next(c for c in o['convocatorias'] if c['titulo'] == cfg['convocatoria'])
    tema_de = clasificador(o, list(convocatoria['temas']), ENTRENAMIENTO)
    fichero_revisado = S / 'fuentes' / 'temas' / cfg['fuente']
    revisados = json.load(open(fichero_revisado, encoding='utf-8')) if fichero_revisado.exists() else {}

    def oficial(seccion, numero, q, clave, solo, texto_extra='', reserva=False):
        i = revisados.get(seccion + (' R' if reserva else ''), {}).get(str(q['numero']))
        if i is None:
            i = tema_de(q['enunciado'] + ' ' + ' '.join(q['opciones']) + ' ' + texto_extra)
        assert i in convocatoria['temas'], (clave, i)
        enunciado = sin_etiquetas(ENUNCIADOS.get(q['enunciado'], q['enunciado']))
        nueva = {'clave': clave, 'tipo': 'TEST', 'enunciado': enunciado, 'opciones': [sin_etiquetas(x) for x in q['opciones']],
                 'correcta': q['correcta'],
                 'explicacion': 'Respuesta oficial según la plantilla definitiva de respuestas publicada por el INAP.',
                 'origen': 'OFICIAL', 'detalleOrigen': f"{cfg['detalle']} · {seccion}, pregunta {numero}",
                 'categorias': [categoria_de[(o['clave'], i)]] if (o['clave'], i) in categoria_de else [],
                 'temas': [[o['clave'], i]]}
        if solo:
            nueva['soloEnExamen'] = True
        igual = por_huella.get(huella(nueva))
        if igual is not None:
            assert normal(igual['opciones'][igual.get('correcta') or 0]) == normal(q['opciones'][q['correcta']]), clave
            if not any(t[0] == o['clave'] for t in igual['temas']):
                igual['temas'].append([o['clave'], i])
            return igual
        por_huella[huella(nueva)] = nueva
        return nueva

    fuente = json.load(open(S / 'fuentes' / cfg['fuente'], encoding='utf-8'))
    secciones, reservas, anuladas, repetidas = [], [], [], []
    for s_, prefijo in zip(fuente, ['', 'S1-', 'S2-']):
        solo = s_['titulo'] != 'Primera parte'
        validas = [r for r in s_['reservas'] if not r['anulada']]
        preguntas_s = []
        for q in s_['preguntas']:
            numero, reserva = q['numero'], False
            if q['anulada'] or opciones_repetidas(q):
                r = validas.pop(0)
                donde = f"{q['numero']} " + ('de la primera parte' if not solo else 'del ' + s_['titulo'].replace('Supuesto', 'supuesto'))
                (anuladas if q['anulada'] else repetidas).append(donde)
                numero, q = (f"R{r['numero']} (anulada la {q['numero']})" if q['anulada']
                             else f"R{r['numero']} (por la {q['numero']})"), r
                reserva = True
            clave = f"{cfg['clave']}{prefijo}{q['numero'] if isinstance(numero, int) else 'R' + str(q['numero'])}"
            preguntas_s.append({'numeroOriginal': str(numero),
                                'pregunta': oficial(s_['titulo'], numero, q, clave, solo, s_['enunciado'] or '', reserva)})
        if not solo:
            reservas += [oficial(s_['titulo'], f"R{r['numero']}", r, f"{cfg['clave']}R{r['numero']}", False, reserva=True)
                         for r in validas]
        if 'bloques' in cfg:
            for desde, hasta, titulo, captura in cfg['bloques']:
                bloque = preguntas_s[desde - 1:hasta]
                if captura:
                    for pn in bloque:
                        pn['pregunta']['soloEnExamen'] = True
                if captura:
                    fichero, que, alternativo = IMAGENES[captura]
                    datos['imagenes'].append({
                        'clave': captura, 'tipo': 'image/png' if fichero.endswith('.png') else 'image/jpeg',
                        'texto': alternativo,
                        'datos': base64.b64encode((S / 'fuentes' / 'imagenes' / fichero).read_bytes()).decode('ascii')})
                secciones.append({'titulo': titulo, 'obligatorio': True, 'preguntas': bloque, 'enunciado': (
                    f'Las preguntas {desde} a {hasta} se refieren a esta captura de {que} del cuestionario oficial:\n\n'
                    f"![{alternativo.replace('[', '(').replace(']', ')')}](imagen:{captura})") if captura else None})
            continue
        secciones.append({'titulo': s_['titulo'] if len(fuente) > 1 else 'Cuestionario',
                          'enunciado': sin_etiquetas(s_['enunciado']) if solo and s_['enunciado'] else None, 'obligatorio': not solo, 'preguntas': preguntas_s})
    descripcion = (cfg['descripcion']
                   + ((' Según la plantilla definitiva se anularon: ' + '; '.join(anuladas)
                       + ', que se sustituyen por las de reserva.') if anuladas else '')
                   + ((' En el cuestionario oficial, la pregunta ' + '; '.join(repetidas) + ' tiene dos opciones con el '
                       'mismo texto, lo que la aplicación no admite: se sustituye por la primera de reserva.') if repetidas else ''))
    datos['examenes'].append({
        'oposicion': o['clave'], 'convocatoria': cfg['convocatoria'], 'titulo': cfg['titulo'], 'descripcion': descripcion,
        'tipo': 'TEST', 'fecha': cfg['fecha'], 'duracionMinutos': cfg['duracion'], 'puntosAcierto': 1,
        'puntosFallo': cfg['fallo'], 'puntosBlanco': 0, 'supuestosAResolver': 1 if any(not x['obligatorio'] for x in secciones) else None,
        'enlaceCuestionario': cfg['cuestionario'], 'enlacePlantilla': cfg['plantilla'],
        'secciones': secciones, 'reservas': reservas})
    total = sum(len(s['preguntas']) for s in secciones)
    temas = Counter(next(t[1] for t in pn['pregunta']['temas'] if t[0] == o['clave'])
                    for s in secciones for pn in s['preguntas'])
    resumen.append(f"{o['clave']} «{cfg['titulo']}»: {total} preguntas, {len(reservas)} de reserva al banco, "
                   f"{len(temas)} temas distintos; anuladas {anuladas or 'ninguna'}")

DESTINO.write_text(json.dumps(datos, ensure_ascii=False, indent=1) + '\n', encoding='utf-8', newline='\n')
print('\n'.join(resumen))
