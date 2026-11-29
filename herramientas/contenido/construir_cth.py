"""Añade a datos-demostracion.json el Cuerpo Técnico de Hacienda (convocatoria AEAT 2025), las
normas citadas, las preguntas verificadas (cth/verificadas.json), su primer ejercicio oficial con
la plantilla definitiva y plantillas públicas de simulacro (también para las oposiciones del INAP).
Se puede repetir: antes de añadir, quita lo que generó la ejecución anterior (la oposición CTH, las
preguntas con clave CTH-…, los temas CTH añadidos a otras preguntas, sus exámenes y todas las
plantillas); esos apartados se editan aquí, no en el JSON. Cada pregunta lleva su clave estable
(«c» en las fuentes; CTH-TL2026-NNN y CTH-PI2026-NNN en los exámenes): con ella el cargador
actualiza la misma pregunta al corregirla. Si una pregunta repite el contenido de otra ya presente,
no se duplica: se le añaden sus temas (y, entre exámenes, sus categorías) y se usa esa misma."""
import json
import re
import unicodedata
from collections import Counter
from pathlib import Path

S = Path(__file__).resolve().parent
DESTINO = S.parents[1] / 'backend' / 'src' / 'main' / 'resources' / 'demo' / 'datos-demostracion.json'
datos = json.load(open(DESTINO, encoding='utf-8'))
programa = json.load(open(S / 'fuentes' / 'cth_programa.json', encoding='utf-8'))
preguntas = json.load(open(S / 'preguntas' / 'verificadas.json', encoding='utf-8'))
examen = json.load(open(S / 'fuentes' / 'cth_examen.json', encoding='utf-8'))

# --- Quita lo generado por la ejecución anterior ---
datos['preguntas'] = [p for p in datos['preguntas'] if not p.get('clave', 'CTH-').startswith('CTH-')]
for p in datos['preguntas']:
    p['temas'] = [t for t in p['temas'] if t[0] != 'CTH']
for c in datos['categorias']:
    c['temas'] = [t for t in c['temas'] if t[0] != 'CTH']
datos['plantillas'] = []

# --- Normas ---
NORMAS = {
    'CC': ('Real Decreto de 24 de julio de 1889 por el que se publica el Código Civil', 'BOE-A-1889-4763', 'del Código Civil'),
    'CCOM': ('Real Decreto de 22 de agosto de 1885 por el que se publica el Código de Comercio', 'BOE-A-1885-6627', 'del Código de Comercio'),
    'LSC': ('Texto refundido de la Ley de Sociedades de Capital (Real Decreto Legislativo 1/2010)', 'BOE-A-2010-10544', 'de la Ley de Sociedades de Capital'),
    'LCCH': ('Ley 19/1985, de 16 de julio, Cambiaria y del Cheque', 'BOE-A-1985-14880', 'de la Ley Cambiaria y del Cheque'),
    'TRLC': ('Texto refundido de la Ley Concursal (Real Decreto Legislativo 1/2020)', 'BOE-A-2020-4859', 'del texto refundido de la Ley Concursal'),
    'LGT': ('Ley 58/2003, de 17 de diciembre, General Tributaria', 'BOE-A-2003-23186', 'de la Ley General Tributaria'),
    'LH': ('Decreto de 8 de febrero de 1946 por el que se aprueba la nueva redacción oficial de la Ley Hipotecaria', 'BOE-A-1946-2453', 'de la Ley Hipotecaria'),
    'LAU': ('Ley 29/1994, de 24 de noviembre, de Arrendamientos Urbanos', 'BOE-A-1994-26003', 'de la Ley de Arrendamientos Urbanos'),
    'LPAP': ('Ley 33/2003, de 3 de noviembre, del Patrimonio de las Administraciones Públicas', 'BOE-A-2003-20254', 'de la Ley 33/2003, del Patrimonio de las Administraciones Públicas'),
    'LCSP': ('Ley 9/2017, de 8 de noviembre, de Contratos del Sector Público', 'BOE-A-2017-12902', 'de la Ley 9/2017, de Contratos del Sector Público'),
    'LHM': ('Ley de 16 de diciembre de 1954 sobre hipoteca mobiliaria y prenda sin desplazamiento de posesión', 'BOE-A-1954-15448', 'de la Ley de hipoteca mobiliaria y prenda sin desplazamiento'),
    'LIRPF': ('Ley 35/2006, de 28 de noviembre, del Impuesto sobre la Renta de las Personas Físicas', 'BOE-A-2006-20764', 'de la Ley del IRPF'),
    'LIVA': ('Ley 37/1992, de 28 de diciembre, del Impuesto sobre el Valor Añadido', 'BOE-A-1992-28740', 'de la Ley del IVA'),
    'LIS': ('Ley 27/2014, de 27 de noviembre, del Impuesto sobre Sociedades', 'BOE-A-2014-12328', 'de la Ley del Impuesto sobre Sociedades'),
    'LITP': ('Texto refundido de la Ley del Impuesto sobre Transmisiones Patrimoniales y Actos Jurídicos Documentados (Real Decreto Legislativo 1/1993)', 'BOE-A-1993-25359', 'del texto refundido de la Ley del ITPAJD'),
    'LISD': ('Ley 29/1987, de 18 de diciembre, del Impuesto sobre Sucesiones y Donaciones', 'BOE-A-1987-28141', 'de la Ley del Impuesto sobre Sucesiones y Donaciones'),
    'LIP': ('Ley 19/1991, de 6 de junio, del Impuesto sobre el Patrimonio', 'BOE-A-1991-14392', 'de la Ley del Impuesto sobre el Patrimonio'),
    'LGP': ('Ley 47/2003, de 26 de noviembre, General Presupuestaria', 'BOE-A-2003-21614', 'de la Ley General Presupuestaria'),
    'LTPP': ('Ley 8/1989, de 13 de abril, de Tasas y Precios Públicos', 'BOE-A-1989-8508', 'de la Ley de Tasas y Precios Públicos'),
    'CE': ('Constitución Española', 'BOE-A-1978-31229', 'de la Constitución'),
    'L39': ('Ley 39/2015', 'BOE-A-2015-10565', 'de la Ley 39/2015, del Procedimiento Administrativo Común'),
    'L40': ('Ley 40/2015', 'BOE-A-2015-10566', 'de la Ley 40/2015, de Régimen Jurídico del Sector Público'),
    'EBEP': ('EBEP', 'BOE-A-2015-11719', 'del Estatuto Básico del Empleado Público'),
    'LJCA': ('Ley 29/1998', 'BOE-A-1998-16718', 'de la Ley 29/1998, reguladora de la Jurisdicción Contencioso-administrativa'),
}
ya = {n['clave'] for n in datos['normas']}
assert {'CE', 'L39', 'L40', 'EBEP', 'LJCA'} <= ya
for clave, (titulo, boe, _) in NORMAS.items():
    if clave not in ya:
        datos['normas'].append({'clave': clave, 'titulo': titulo, 'boe': boe,
                                'url': f'https://www.boe.es/buscar/act.php?id={boe}'})




def huella(p):
    """Igual que NormalizadorPregunta.hash del backend: sin tildes, minúsculas, sin puntuación
    blanda, espacios unidos y opciones en cualquier orden."""
    def normal(texto):
        texto = ''.join(c for c in unicodedata.normalize('NFD', texto) if not unicodedata.category(c).startswith('M'))
        texto = re.sub(r"""[.,;:¡!¿?"'«»“”‘’()\[\]{}…·]+""", ' ', texto.lower())
        return re.sub(r'\s+', ' ', texto).strip()
    return normal(p['enunciado']) + '\0' + '\0'.join(sorted(normal(o) for o in p['opciones']))


def fusionar(destino, otra, categorias=False):
    for t in otra['temas']:
        if t not in destino['temas']:
            destino['temas'].append(t)
    if categorias:
        for c in otra['categorias']:
            if c not in destino['categorias']:
                destino['categorias'].append(c)


# --- Oposición y temario ---
def corto(t, n=300):
    t = t.strip()
    if len(t) <= n:
        return t
    corte = t.rfind('. ', 0, n - 1)
    return (t[:corte + 1] if corte > 60 else t[:n - 1].rstrip() + '…')


BLOQUES = {0: 'Derecho Civil y Mercantil. Economía', 1: 'Derecho Constitucional y Administrativo',
           2: 'Contabilidad y Matemática Financiera', 3: 'Derecho Financiero y Tributario Español'}
temario, indice = [], {}  # indice[(bloque, numero)] = posición
for b, bloque in enumerate(programa):
    subapartado = None
    for t in bloque['temas']:
        m = re.match(r'1\.(\d) (\d) (.*)', t['numero'] + ' ' + t['titulo']) if t['numero'].startswith('1.') else None
        if m:
            subapartado = t['titulo'].split(' ', 1)[1] if ' ' in t['titulo'] else t['titulo']
            continue
        numero = int(t['numero'])
        etiqueta = BLOQUES[b] + (f' ({subapartado})' if b == 2 and subapartado else '')
        titulo = (f'{subapartado}: ' if b == 2 and subapartado else '') + t['titulo']
        clave = (b, numero) if b != 2 else (b, f'{subapartado}-{numero}')
        indice[clave] = len(temario)
        temario.append({'bloque': etiqueta, 'numero': numero, 'titulo': corto(titulo),
                        'descripcion': f'{etiqueta}. Tema {numero}. {titulo}'})


def tema(b, n):
    return ['CTH', indice[(b, n)]]


DESC = ('Cuerpo de la Agencia Estatal de Administración Tributaria (subgrupo A2): gestión, inspección, recaudación '
        'y aduanas. Proceso selectivo convocado por la AEAT, con fase de oposición de tres ejercicios y curso selectivo.')
BOE_CONV = 'https://www.boe.es/diario_boe/txt.php?id=BOE-A-2025-27149'
SEDE = 'https://sede.agenciatributaria.gob.es/Sede/trabajar-agencia-tributaria/convocatorias-ofertas-empleo-publico-2025/cuerpo-tecnico-hacienda-turno-libre.html'
datos['oposiciones'] = [o for o in datos['oposiciones'] if o['clave'] != 'CTH']
datos['oposiciones'].append({
    'clave': 'CTH', 'titulo': 'Cuerpo Técnico de Hacienda', 'nivel': 'A2', 'descripcion': DESC, 'temario': temario,
    'convocatoria': {
        'titulo': 'Ingreso libre y promoción interna. Convocatoria 2025', 'fecha': '2025-12-31', 'enlaceBoe': BOE_CONV,
        'plazas': 446, 'plazasDiscapacidad': 36,
        'enlaces': [
            {'titulo': 'Resolución de 22 de diciembre de 2025 (BOE-A-2025-27149)', 'url': BOE_CONV, 'tipo': 'BOE'},
            {'titulo': 'Modificación y corrección de errores (BOE-A-2026-2494)', 'url': 'https://www.boe.es/diario_boe/txt.php?id=BOE-A-2026-2494', 'tipo': 'BOE'},
            {'titulo': 'Página del proceso selectivo en la sede de la Agencia Tributaria', 'url': SEDE, 'tipo': 'WEB_OFICIAL'},
            {'titulo': 'Trabajar en la Agencia Tributaria', 'url': 'https://sede.agenciatributaria.gob.es/Sede/trabajar-agencia-tributaria.html', 'tipo': 'WEB_OFICIAL'},
        ],
        'datos': [
            {'tipo': 'TITULACION', 'valor': 'Título de Diplomado Universitario, Ingeniero Técnico, Arquitecto Técnico o Graduado (base 3.7).'},
            {'tipo': 'PLAZO_SOLICITUD', 'valor': 'Veinte días hábiles desde el día siguiente a la publicación de la convocatoria en el BOE (31 de diciembre de 2025).'},
            {'tipo': 'FASES', 'valor': 'Turno libre: 446 plazas (410 de acceso general y 36 para personas con discapacidad); promoción interna: 220. '
                                       'Fase de oposición con tres ejercicios eliminatorios: 1) cuestionario de 100 preguntas sobre Derecho civil y mercantil, Economía y Derecho constitucional y administrativo (1 hora y 40 minutos; cada error descuenta un cuarto; de 0 a 20 puntos, 10 para aprobar); '
                                       '2) cinco supuestos prácticos de Contabilidad y Matemática Financiera (4 horas; de 0 a 30 puntos); '
                                       '3) Derecho Financiero y Tributario: cuestionario de hasta 20 preguntas con supuestos (2 horas y media) y desarrollo escrito de un tema leído ante el tribunal (1 hora y media); de 0 a 40 puntos. '
                                       'Después, curso selectivo. Primer ejercicio celebrado el 11 de abril de 2026.'},
        ],
    },
})

# --- Categorías ---
categoria_de_tema = {}
for n in range(1, 11):
    categoria_de_tema[(0, n)] = 'Derecho civil'
for n in range(11, 19):
    categoria_de_tema[(0, n)] = 'Derecho mercantil'
for n in range(19, 33):
    categoria_de_tema[(0, n)] = 'Economía'
for n, c in {1: 'Derecho constitucional', 2: 'Organización del Estado', 3: 'Igualdad', 12: 'Empleo público',
             13: 'Unión Europea'}.items():
    categoria_de_tema[(1, n)] = c
for n in [4, 5, 6, 7, 9, 10, 11, 14]:
    categoria_de_tema[(1, n)] = 'Derecho administrativo'
categoria_de_tema[(1, 8)] = 'Contratación pública y subvenciones'
for n in range(1, 39):
    categoria_de_tema[(3, n)] = 'Derecho tributario'
for clave in [k for k in indice if k[0] == 2]:
    categoria_de_tema[clave] = 'Contabilidad y matemática financiera'
NUEVAS = {
    'Derecho civil': 'Persona, familia, derechos reales, obligaciones y contratos, donaciones y sucesiones (Código Civil y legislación hipotecaria).',
    'Derecho mercantil': 'Empresario, contabilidad mercantil, sociedades, títulos valores, contratos mercantiles y concurso de acreedores.',
    'Economía': 'Macroeconomía, dinero y sistema financiero, comercio internacional, microeconomía y economía de la empresa.',
    'Derecho tributario': 'Ley General Tributaria: tributos, obligados tributarios, cuantificación, gestión, recaudación, sanciones y revisión.',
    'Unión Europea': 'Instituciones y ordenamiento jurídico de la Unión Europea.',
    'Contabilidad y matemática financiera': 'Plan General de Contabilidad, operaciones societarias, capitalización, rentas y préstamos.',
}
por_nombre = {c['nombre']: c for c in datos['categorias']}
for nombre, desc in NUEVAS.items():
    if nombre not in por_nombre:
        por_nombre[nombre] = {'nombre': nombre, 'descripcion': desc, 'materias': [], 'temas': []}
        datos['categorias'].append(por_nombre[nombre])
for (b, n), nombre in categoria_de_tema.items():
    ref = tema(b, n)
    if ref not in por_nombre[nombre]['temas']:
        por_nombre[nombre]['temas'].append(ref)

# --- Preguntas propias verificadas ---
DETALLE = 'Banco propio basado en el texto consolidado del BOE y en el programa del Cuerpo Técnico de Hacienda'
previas = {huella(p): p for p in datos['preguntas']}
for p in preguntas:
    if 't' in p:
        b, n = 0, p['t']
    elif 't2' in p:
        b, n = 1, p['t2']
    elif 't3' in p:
        b, n = 2, p['t3']
    else:
        b, n = 3, p['t4']
    q = {'clave': p['c'], 'tipo': 'TEST', 'enunciado': p['e'], 'opciones': p['o'], 'origen': 'PROPIA', 'detalleOrigen': DETALLE,
         'categorias': [categoria_de_tema[(b, n)]], 'temas': [tema(b, n)]}
    if 'l' in p:
        _, boe, de = NORMAS[p['l']]
        a = str(p['a'])
        q.update({'explicacion': f'Lo establece el artículo {a} {de}: «{p["ev"].strip().rstrip(".")}».',
                  'norma': p['l'], 'articulo': f'art. {a}', 'url': f'https://www.boe.es/buscar/act.php?id={boe}#{p["an"]}'})
    else:
        q['explicacion'] = p['x']
    if huella(q) in previas:
        fusionar(previas[huella(q)], q)
        continue
    datos['preguntas'].append(q)

# --- Primer ejercicio oficial 2025 (modelo A, plantilla definitiva) ---
TEMA_EXAMEN = {}
for i, n in enumerate([1, 2, 3, 3, 5, 5, 5, 6, 6, 7, 7, 8, 9, 9, 10, 9, 10], start=1):
    TEMA_EXAMEN[i] = (0, n)
for i, n in zip(range(18, 35), [11, 12, 12, 13, 13, 14, 14, 15, 15, 14, 16, 16, 17, 17, 18, 18, 17]):
    TEMA_EXAMEN[i] = (0, n)
admin = {35: 1, 36: 1, 37: 12, 38: 7, 39: 7, 40: 11, 41: 10, 42: 7, 43: 13, 44: 13, 45: 12, 46: 7, 47: 10, 48: 13,
         49: 13, 50: 12, 51: 13, 52: 13, 53: 7, 54: 7, 55: 10, 56: 13, 58: 9, 59: 8, 60: 11, 61: 10, 62: 13, 63: 10,
         64: 13, 65: 13, 66: 8, 67: 7, 68: 2, 69: 14, 70: 14, 71: 8, 72: 14, 73: 14, 74: 14}
for i, n in admin.items():
    TEMA_EXAMEN[i] = (1, n)
TEMA_EXAMEN[57] = (0, 5)
eco = {75: 20, 76: 23, 77: 22, 78: 22, 79: 21, 80: 23, 81: 23, 82: 24, 83: 24, 84: 24, 85: 25, 86: 25, 87: 26, 88: 26,
       89: 27, 90: 27, 91: 31, 92: 28, 93: 29, 94: 29, 95: 29, 96: 30, 97: 30, 98: 31, 99: 32, 100: 32}
for i, n in eco.items():
    TEMA_EXAMEN[i] = (0, n)
assert sorted(TEMA_EXAMEN) == list(range(1, 101))

PDF = 'https://sede.agenciatributaria.gob.es/static_files/Sede/Tema/Agencia_tributaria/Trabajar_AEAT/NoIx/OEP_2025/A2/CTH/TL/1Ej/'
validas = [q for q in examen if not q['anulada']]
anuladas = [str(q['numero']) for q in examen if q['anulada']]
datos['examenes'] = [e for e in datos.get('examenes', []) if e['oposicion'] != 'CTH']
datos['examenes'].append({
    'oposicion': 'CTH', 'titulo': 'Primer ejercicio del 11 de abril de 2026 (tipo A)',
    'descripcion': ('Cuestionario oficial del primer ejercicio del proceso selectivo de ingreso libre en el Cuerpo Técnico '
                    'de Hacienda (convocatoria de 22 de diciembre de 2025), con las respuestas de la plantilla definitiva '
                    f'publicada por la Agencia Tributaria. Se omiten las preguntas anuladas por el tribunal ({", ".join(anuladas)}). '
                    'Cada respuesta errónea descuenta un cuarto del valor de una correcta; las respuestas en blanco no penalizan.'),
    'tipo': 'TEST', 'fecha': '2026-04-11', 'duracionMinutos': 100, 'puntosAcierto': 1, 'puntosFallo': 0.25,
    'puntosBlanco': 0, 'supuestosAResolver': None,
    'enlaceCuestionario': PDF + 'Enunciados_1er_ej_Libre_A.pdf', 'enlacePlantilla': PDF + 'Plan_def_1ej_TL.pdf',
    'secciones': [{'titulo': 'Cuestionario', 'enunciado': None, 'obligatorio': True, 'preguntas': [
        {'numeroOriginal': str(q['numero']), 'pregunta': {
            'clave': f"CTH-TL2026-{q['numero']:03d}",
            'tipo': 'TEST', 'enunciado': q['enunciado'], 'opciones': q['opciones'], 'correcta': q['correcta'],
            'explicacion': 'Respuesta oficial según la plantilla definitiva de respuestas publicada por la Agencia Tributaria (tipo A).',
            'origen': 'OFICIAL', 'detalleOrigen': 'Cuerpo Técnico de Hacienda, primer ejercicio de 11 de abril de 2026 (tipo A)',
            'categorias': [categoria_de_tema[TEMA_EXAMEN[q['numero']]]], 'temas': [tema(*TEMA_EXAMEN[q['numero']])]}}
        for q in validas]}],
    'reservas': [],
})

# --- Primer ejercicio de promoción interna 2025 (acceso R, plantilla definitiva) ---
pi = json.load(open(S / 'fuentes' / 'pi25_examen.json', encoding='utf-8'))
TEMA_PI = {}
civ = [1, 2, 2, 4, 4, 5, 6, 8, 8, 9, 10, 10, 10, 11, 11, 12, 12, 11, 11, 12, 13, 14, 15, 13, 14, 15, 16, 16, 16, 17, 18, 18, 18, 18]
for i, n in enumerate(civ, start=1):
    TEMA_PI[i] = (0, n)
adm = {35: 11, 36: 10, 37: 5, 38: 13, 39: 11, 40: 12, 41: 13, 42: 8, 43: 10, 44: 12, 45: 12, 46: 11, 47: 10, 48: 11,
       49: 7, 50: 11, 51: 2, 52: 2, 53: 14, 54: 14, 55: 14, 56: 7, 57: 10, 58: 13, 59: 13, 60: 7, 61: 13, 62: 7,
       63: 10, 64: 7, 65: 13, 66: 1, 67: 10, 69: 9, 70: 10, 71: 11, 72: 12, 73: 12}
for i, n in adm.items():
    TEMA_PI[i] = (1, n)
TEMA_PI[68] = (0, 5)
TEMA_PI[74] = (0, 3)
for i, n in zip(range(75, 101), [19, 20, 20, 21, 22, 22, 23, 23, 24, 24, 25, 25, 26, 26, 27, 27, 28, 28, 29, 29, 29, 30, 31, 31, 30, 32]):
    TEMA_PI[i] = (0, n)
assert sorted(TEMA_PI) == list(range(1, 101))
PDF_PI = 'https://sede.agenciatributaria.gob.es/static_files/Sede/Tema/Agencia_tributaria/Trabajar_AEAT/NoIx/OEP_2025/A2/CTH/PI/1Ej/'
validas_pi = [q for q in pi if not q['anulada']]
del_libre = {huella(pn['pregunta']): pn['pregunta'] for pn in datos['examenes'][-1]['secciones'][0]['preguntas']}


def pregunta_pi(q):
    """La pregunta de promoción interna o, si el turno libre tuvo la misma, esa (con los temas de ambas)."""
    nueva = {
        'clave': f"CTH-PI2026-{q['numero']:03d}",
        'tipo': 'TEST', 'enunciado': q['enunciado'], 'opciones': q['opciones'], 'correcta': q['correcta'],
        'explicacion': 'Respuesta oficial según la plantilla definitiva de la Agencia Tributaria (promoción interna, acceso R).',
        'origen': 'OFICIAL', 'detalleOrigen': 'Cuerpo Técnico de Hacienda, primer ejercicio de promoción interna de 11 de abril de 2026 (acceso R)',
        'categorias': [categoria_de_tema[TEMA_PI[q['numero']]]], 'temas': [tema(*TEMA_PI[q['numero']])]}
    libre = del_libre.get(huella(nueva))
    if libre is None:
        return nueva
    assert libre['opciones'][libre['correcta']] == nueva['opciones'][nueva['correcta']], q['numero']
    fusionar(libre, nueva, categorias=True)
    return libre

anuladas_pi = [str(q['numero']) for q in pi if q['anulada']]
datos['examenes'].append({
    'oposicion': 'CTH', 'titulo': 'Primer ejercicio de promoción interna del 11 de abril de 2026 (acceso R, tipo A)',
    'descripcion': ('Cuestionario oficial del primer ejercicio por promoción interna (acceso R) del Cuerpo Técnico de Hacienda, '
                    'convocatoria de 22 de diciembre de 2025, con las respuestas de la plantilla definitiva de la Agencia Tributaria. '
                    f'Se omiten las preguntas anuladas ({", ".join(anuladas_pi)}). Cada error descuenta un cuarto de acierto.'),
    'tipo': 'TEST', 'fecha': '2026-04-11', 'duracionMinutos': 100, 'puntosAcierto': 1, 'puntosFallo': 0.25,
    'puntosBlanco': 0, 'supuestosAResolver': None,
    'enlaceCuestionario': PDF_PI + 'Enunciados_1er_ej_Interna_R.pdf', 'enlacePlantilla': PDF_PI + 'Plan_def_1ej_PI.pdf',
    'secciones': [{'titulo': 'Cuestionario', 'enunciado': None, 'obligatorio': True, 'preguntas': [
        {'numeroOriginal': str(q['numero']), 'pregunta': pregunta_pi(q)} for q in validas_pi]}],
    'reservas': [],
})

# --- Plantillas públicas de simulacro ---
def regla(categoria=None, tema_=None, oposicion=None, n=10):
    return {'categoria': categoria, 'tema': tema_, 'oposicion': oposicion, 'numPreguntas': n}


def plantilla(titulo, desc, reglas, minutos=None, fallo=0.25):
    return {'titulo': titulo, 'descripcion': desc, 'duracionMinutos': minutos, 'puntosAcierto': 1, 'puntosFallo': fallo,
            'puntosBlanco': 0, 'reglas': reglas}


datos['plantillas'] = [
    plantilla('Simulacro Cuerpo Técnico de Hacienda: primer ejercicio',
              '100 preguntas sorteadas en cada intento con el peso aproximado del primer ejercicio: Derecho civil, Derecho mercantil, '
              'Economía y Derecho constitucional y administrativo. 1 hora y 40 minutos; cada error descuenta un cuarto.',
              [regla('Derecho civil', n=30), regla('Derecho mercantil', n=20), regla('Economía', n=25),
               regla('Derecho administrativo', n=15), regla('Derecho constitucional', n=5), regla('Empleo público', n=5)], 100),
    plantilla('Cuerpo Técnico de Hacienda: test de Derecho civil', '30 preguntas de Derecho civil sorteadas en cada intento.',
              [regla('Derecho civil', n=30)], 30),
    plantilla('Cuerpo Técnico de Hacienda: test de Derecho mercantil', '30 preguntas de Derecho mercantil sorteadas en cada intento.',
              [regla('Derecho mercantil', n=30)], 30),
    plantilla('Cuerpo Técnico de Hacienda: test de Economía', '25 preguntas de Economía sorteadas en cada intento.',
              [regla('Economía', n=25)], 25),
    plantilla('Cuerpo Técnico de Hacienda: Ley General Tributaria', '25 preguntas de la parte general del Derecho tributario.',
              [regla('Derecho tributario', n=25)], 25),
    plantilla('Cuerpo Técnico de Hacienda: Derecho tributario (parte general y especial)',
              '40 preguntas sorteadas de la Ley General Tributaria, IRPF, IVA, Sociedades, Transmisiones, Sucesiones, Patrimonio, presupuestos y tasas.',
              [regla('Derecho tributario', n=40)], 40),
    plantilla('Cuerpo Técnico de Hacienda: Contabilidad y matemática financiera',
              '15 preguntas de conceptos de contabilidad y matemática financiera (capitalización, rentas y préstamos).',
              [regla('Contabilidad y matemática financiera', n=15)], 20),
    plantilla('Test de Constitución Española', '25 preguntas de Derecho constitucional sorteadas en cada intento.',
              [regla('Derecho constitucional', n=25)], 25, fallo=0.3333),
    plantilla('Test de Derecho administrativo', '25 preguntas de procedimiento administrativo, régimen jurídico del sector público, contratos y patrimonio.',
              [regla('Derecho administrativo', n=25)], 25, fallo=0.3333),
    plantilla('Test de empleo público (EBEP)', '20 preguntas del Estatuto Básico del Empleado Público.',
              [regla('Empleo público', n=20)], 20, fallo=0.3333),
    plantilla('Simulacro Auxiliar Administrativo del Estado', '40 preguntas del Cuerpo General Auxiliar sorteadas en cada intento.',
              [regla(oposicion='AUXLI', n=40)], 40, fallo=0.3333),
    plantilla('Simulacro Administrativo del Estado', '40 preguntas del Cuerpo General Administrativo sorteadas en cada intento.',
              [regla(oposicion='ADVOLI', n=40)], 40, fallo=0.3333),
    plantilla('Simulacro Administrativo del Estado: primera parte del ejercicio único',
              '70 preguntas con el peso de la primera parte del ejercicio de 2026 (BOE-A-2026-24839): 40 de los bloques I a V '
              '(Constitución, organización del Estado, transparencia y protección de datos, atención al ciudadano, Derecho '
              'administrativo, contratos, igualdad, empleo público y gestión financiera) y 30 de informática básica y ofimática '
              '(Windows 11 y Microsoft 365). 70 minutos; cada error descuenta un tercio.',
              [regla('Derecho constitucional', n=5), regla('Organización del Estado', n=6), regla('Unión Europea', n=1),
               regla('Transparencia y protección de datos', n=3), regla('Atención al ciudadano y administración electrónica', n=3),
               regla('Derecho administrativo', n=6), regla('Contratación pública y subvenciones', n=4), regla('Igualdad', n=1),
               regla('Empleo público', n=7), regla('Gestión financiera', n=4), regla('Ofimática e informática', n=30)],
              70, fallo=0.3333),
] + [plantilla(f'Administrativo del Estado: test del bloque {b} ({nombre})',
               f'{sum(n)} preguntas del bloque {b} del programa del Cuerpo General Administrativo, repartidas entre sus '
               f'{len(n)} temas. Cada error descuenta un tercio.',
               [regla(tema_=['ADVOLI', desde + i], n=k) for i, k in enumerate(n)], sum(n), fallo=0.3333)
     for b, nombre, desde, n in [
         ('I', 'organización del Estado y de la Administración pública', 0, [3, 3, 3, 3, 3, 2, 3, 3, 3, 2, 2]),
         ('II', 'organización de oficinas públicas', 11, [5, 5, 5, 5]),
         ('III', 'Derecho administrativo general', 15, [4, 5, 6, 5, 3, 3, 4]),
         ('IV', 'gestión de personal', 22, [3, 3, 3, 4, 4, 4, 3, 3, 3]),
         ('V', 'gestión financiera', 31, [4, 4, 4, 4, 4, 4]),
         ('VI', 'informática básica y ofimática', 37, [4, 4, 4, 4, 4, 4, 4, 4])]]

DESTINO.write_text(json.dumps(datos, ensure_ascii=False, indent=1) + '\n', encoding='utf-8', newline='\n')

# --- Resumen y comprobaciones ---
cats = Counter(c for p in datos['preguntas'] for c in p['categorias'])
for e in datos['examenes']:
    for s in e['secciones']:
        for pn in s['preguntas']:
            if not pn['pregunta'].get('soloEnExamen'):
                cats.update(pn['pregunta']['categorias'])
print('temario CTH', len(temario), '| preguntas', len(datos['preguntas']), '| examen CTH', len(validas), 'válidas, anuladas', anuladas)
print('por categoría (banco + exámenes, sin solo_en_examen):', dict(cats))
for pl in datos['plantillas']:
    for r in pl['reglas']:
        if r['categoria'] and cats[r['categoria']] < r['numPreguntas']:
            print('AVISO: pocas preguntas para', pl['titulo'], r)
print('título de tema más largo', max(len(t['titulo']) for t in temario))
