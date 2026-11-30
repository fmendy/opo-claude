"""Añade a datos-demostracion.json las preguntas propias del Cuerpo General Administrativo de la
Administración del Estado (ADVOLI) verificadas en preguntas/verificadas_advo.json (ejecuta antes
«python verificar.py advo»), con las normas que citan.

Se puede repetir: antes de añadir, quita las preguntas con clave ADVO-… y vuelve a ponerlas. Si una
pregunta repite el contenido de otra ya presente, no se duplica: se le añade el tema y se usa esa.
El tema «III-3» de las fuentes es el tema 3 del bloque III del programa de 2026 (anexo III de la
Resolución de 24 de noviembre de 2026, BOE-A-2026-24839), que coincide en orden con el temario de ADVOLI."""
import json
import re
import unicodedata
from collections import Counter
from pathlib import Path

S = Path(__file__).resolve().parent
DESTINO = S.parents[1] / 'backend' / 'src' / 'main' / 'resources' / 'demo' / 'datos-demostracion.json'
datos = json.load(open(DESTINO, encoding='utf-8'))
preguntas = json.load(open(S / 'preguntas' / 'verificadas_advo.json', encoding='utf-8'))

BLOQUES = {'I': 11, 'II': 4, 'III': 7, 'IV': 9, 'V': 6, 'VI': 8}
INDICE = {}
for b, n in BLOQUES.items():
    for t in range(1, n + 1):
        INDICE[f'{b}-{t}'] = len(INDICE)
advo = next(o for o in datos['oposiciones'] if o['clave'] == 'ADVOLI')
assert len(advo['temario']) == len(INDICE) == 45

# Norma: (título, identificador, cómo citarla, URL base o None si no se enlaza)
BOE = 'https://www.boe.es/buscar/act.php?id='
NORMAS = {
    'CE': ('Constitución Española', 'BOE-A-1978-31229', 'de la Constitución'),
    'L39': ('Ley 39/2015, de 1 de octubre, del Procedimiento Administrativo Común de las Administraciones Públicas', 'BOE-A-2015-10565', 'de la Ley 39/2015, del Procedimiento Administrativo Común'),
    'L40': ('Ley 40/2015, de 1 de octubre, de Régimen Jurídico del Sector Público', 'BOE-A-2015-10566', 'de la Ley 40/2015, de Régimen Jurídico del Sector Público'),
    'EBEP': ('Texto refundido de la Ley del Estatuto Básico del Empleado Público (Real Decreto Legislativo 5/2015)', 'BOE-A-2015-11719', 'del Estatuto Básico del Empleado Público'),
    'L19': ('Ley 19/2013, de 9 de diciembre, de transparencia, acceso a la información pública y buen gobierno', 'BOE-A-2013-12887', 'de la Ley 19/2013, de transparencia'),
    'L50': ('Ley 50/1997, de 27 de noviembre, del Gobierno', 'BOE-A-1997-25336', 'de la Ley 50/1997, del Gobierno'),
    'LOPD': ('Ley Orgánica 3/2018, de Protección de Datos Personales y garantía de los derechos digitales', 'BOE-A-2018-16673', 'de la Ley Orgánica 3/2018, de Protección de Datos Personales'),
    'LOI': ('Ley Orgánica 3/2007, para la igualdad efectiva de mujeres y hombres', 'BOE-A-2007-6115', 'de la Ley Orgánica 3/2007, de igualdad'),
    'LGP': ('Ley 47/2003, de 26 de noviembre, General Presupuestaria', 'BOE-A-2003-21614', 'de la Ley General Presupuestaria'),
    'LBRL': ('Ley 7/1985, de 2 de abril, Reguladora de las Bases del Régimen Local', 'BOE-A-1985-5392', 'de la Ley 7/1985, de Bases del Régimen Local'),
    'LJCA': ('Ley 29/1998, reguladora de la Jurisdicción Contencioso-administrativa', 'BOE-A-1998-16718', 'de la Ley 29/1998, de la Jurisdicción Contencioso-administrativa'),
    'LCSP': ('Ley 9/2017, de 8 de noviembre, de Contratos del Sector Público', 'BOE-A-2017-12902', 'de la Ley 9/2017, de Contratos del Sector Público'),
    'LOTC': ('Ley Orgánica 2/1979, de 3 de octubre, del Tribunal Constitucional', 'BOE-A-1979-23709', 'de la Ley Orgánica del Tribunal Constitucional'),
    'LODP': ('Ley Orgánica 3/1981, de 6 de abril, del Defensor del Pueblo', 'BOE-A-1981-10325', 'de la Ley Orgánica del Defensor del Pueblo'),
    'LOPJ': ('Ley Orgánica 6/1985, de 1 de julio, del Poder Judicial', 'BOE-A-1985-12666', 'de la Ley Orgánica del Poder Judicial'),
    'LOREG': ('Ley Orgánica 5/1985, de 19 de junio, del Régimen Electoral General', 'BOE-A-1985-11672', 'de la Ley Orgánica del Régimen Electoral General'),
    'RCD': ('Reglamento del Congreso de los Diputados, de 10 de febrero de 1982', 'BOE-A-1982-5196', 'del Reglamento del Congreso de los Diputados'),
    'RS': ('Texto refundido del Reglamento del Senado, de 3 de mayo de 1994', 'BOE-A-1994-10830', 'del Reglamento del Senado'),
    'LASE': ('Ley 2/2014, de 25 de marzo, de la Acción y del Servicio Exterior del Estado', 'BOE-A-2014-3248', 'de la Ley 2/2014, de la Acción y del Servicio Exterior del Estado'),
    'RD208': ('Real Decreto 208/1996, de 9 de febrero, por el que se regulan los servicios de información administrativa y atención al ciudadano', 'BOE-A-1996-4997', 'del Real Decreto 208/1996, de información administrativa y atención al ciudadano'),
    'RD951': ('Real Decreto 951/2005, de 29 de julio, por el que se establece el marco general para la mejora de la calidad en la Administración General del Estado', 'BOE-A-2005-14836', 'del Real Decreto 951/2005, de mejora de la calidad'),
    'RDE': ('Real Decreto 203/2021, de 30 de marzo, Reglamento de actuación y funcionamiento del sector público por medios electrónicos', 'BOE-A-2021-5032', 'del Reglamento de actuación y funcionamiento del sector público por medios electrónicos'),
    'RGPD': ('Reglamento (UE) 2016/679, General de Protección de Datos', 'DOUE-L-2016-80807', 'del Reglamento General de Protección de Datos'),
    'ENS': ('Real Decreto 311/2022, de 3 de mayo, por el que se regula el Esquema Nacional de Seguridad', 'BOE-A-2022-7191', 'del Real Decreto 311/2022, del Esquema Nacional de Seguridad'),
    'LGS': ('Ley 38/2003, de 17 de noviembre, General de Subvenciones', 'BOE-A-2003-20977', 'de la Ley General de Subvenciones'),
    'RLGS': ('Real Decreto 887/2006, Reglamento de la Ley General de Subvenciones', 'BOE-A-2006-13371', 'del Reglamento de la Ley General de Subvenciones'),
    'LOVG': ('Ley Orgánica 1/2004, de Medidas de Protección Integral contra la Violencia de Género', 'BOE-A-2004-21760', 'de la Ley Orgánica 1/2004, contra la violencia de género'),
    'LTRANS': ('Ley 4/2023, para la igualdad real y efectiva de las personas trans y para la garantía de los derechos de las personas LGTBI', 'BOE-A-2023-5366', 'de la Ley 4/2023, de igualdad de las personas trans y LGTBI'),
    'L15': ('Ley 15/2022, de 12 de julio, integral para la igualdad de trato y la no discriminación', 'BOE-A-2022-11589', 'de la Ley 15/2022, de igualdad de trato'),
    'LGDPD': ('Texto refundido de la Ley General de derechos de las personas con discapacidad y de su inclusión social (Real Decreto Legislativo 1/2013)', 'BOE-A-2013-12632', 'de la Ley General de derechos de las personas con discapacidad'),
    'LDEP': ('Ley 39/2006, de Promoción de la Autonomía Personal y Atención a las personas en situación de dependencia', 'BOE-A-2006-21990', 'de la Ley 39/2006, de dependencia'),
    'L30': ('Ley 30/1984, de 2 de agosto, de medidas para la reforma de la Función Pública', 'BOE-A-1984-17387', 'de la Ley 30/1984, de medidas para la reforma de la Función Pública'),
    'RGI': ('Real Decreto 364/1995, Reglamento General de Ingreso, provisión de puestos y promoción profesional', 'BOE-A-1995-8729', 'del Reglamento General de Ingreso (Real Decreto 364/1995)'),
    'RSA': ('Real Decreto 365/1995, Reglamento de Situaciones Administrativas de los Funcionarios Civiles de la AGE', 'BOE-A-1995-8730', 'del Reglamento de Situaciones Administrativas (Real Decreto 365/1995)'),
    'LINC': ('Ley 53/1984, de 26 de diciembre, de Incompatibilidades del personal al servicio de las Administraciones Públicas', 'BOE-A-1985-151', 'de la Ley 53/1984, de Incompatibilidades'),
    'RRD': ('Real Decreto 33/1986, Reglamento de Régimen Disciplinario de los Funcionarios de la AGE', 'BOE-A-1986-1216', 'del Reglamento de Régimen Disciplinario (Real Decreto 33/1986)'),
    'LMUF': ('Texto refundido de la Ley sobre Seguridad Social de los Funcionarios Civiles del Estado (Real Decreto Legislativo 4/2000)', 'BOE-A-2000-12140', 'del texto refundido de la Ley de Seguridad Social de los Funcionarios Civiles del Estado'),
    'LCP': ('Texto refundido de Ley de Clases Pasivas del Estado (Real Decreto Legislativo 670/1987)', 'BOE-A-1987-12636', 'del texto refundido de Ley de Clases Pasivas del Estado'),
    'LGSS': ('Texto refundido de la Ley General de la Seguridad Social (Real Decreto Legislativo 8/2015)', 'BOE-A-2015-11724', 'de la Ley General de la Seguridad Social'),
    'ET': ('Texto refundido de la Ley del Estatuto de los Trabajadores (Real Decreto Legislativo 2/2015)', 'BOE-A-2015-11430', 'del Estatuto de los Trabajadores'),
    'CU4': ('IV Convenio colectivo único para el personal laboral de la Administración General del Estado', 'BOE-A-2019-7414', 'del IV Convenio colectivo único de la AGE'),
    'LOTCU': ('Ley Orgánica 2/1982, de 12 de mayo, del Tribunal de Cuentas', 'BOE-A-1982-11584', 'de la Ley Orgánica del Tribunal de Cuentas'),
    'LFTCU': ('Ley 7/1988, de 5 de abril, de Funcionamiento del Tribunal de Cuentas', 'BOE-A-1988-8678', 'de la Ley de Funcionamiento del Tribunal de Cuentas'),
    'RD462': ('Real Decreto 462/2002, de 24 de mayo, sobre indemnizaciones por razón del servicio', 'BOE-A-2002-10337', 'del Real Decreto 462/2002, de indemnizaciones por razón del servicio'),
    'RD725': ('Real Decreto 725/1989, de 16 de junio, sobre anticipos de Caja fija', 'BOE-A-1989-14441', 'del Real Decreto 725/1989, sobre anticipos de caja fija'),
    'RD640': ('Real Decreto 640/1987, de 8 de mayo, sobre pagos librados «a justificar»', 'BOE-A-1987-12158', 'del Real Decreto 640/1987, sobre pagos «a justificar»'),
}
# Los Tratados no tienen identificador del BOE: la pregunta va sin norma enlazada y con la cita en la explicación.
TRATADOS = {'TUE': 'del Tratado de la Unión Europea', 'TFUE': 'del Tratado de Funcionamiento de la Unión Europea'}
FUENTE_TRATADOS = ' (versión consolidada publicada en el DOUE C 202 de 7 de junio de 2016)'


def url(clave, ancla):
    boe = NORMAS[clave][1]
    if boe.startswith('DOUE-'):
        return f'https://www.boe.es/buscar/doc.php?id={boe}'
    return f'{BOE}{boe}#{ancla}'


# --- Categoría de cada tema: la que ya agrupa ese tema de ADVOLI (o la del bloque) ---
POR_DEFECTO = {'I': 'Organización del Estado', 'II': 'Atención al ciudadano y administración electrónica',
               'III': 'Derecho administrativo', 'IV': 'Empleo público', 'V': 'Gestión financiera',
               'VI': 'Ofimática e informática'}
ESPECIALES = {'III-1': 'Derecho administrativo', 'III-5': 'Derecho administrativo', 'III-6': 'Derecho administrativo',
              'III-7': 'Igualdad', 'IV-6': 'Empleo público', 'IV-9': 'Empleo público', 'V-4': 'Gestión financiera'}
por_nombre = {c['nombre']: c for c in datos['categorias']}
primera = {}
for c in datos['categorias']:
    for o, i in c['temas']:
        if o == 'ADVOLI':
            primera.setdefault(i, c['nombre'])
categoria = {}
for codigo, i in INDICE.items():
    categoria[codigo] = ESPECIALES.get(codigo) or primera.get(i) or POR_DEFECTO[codigo.split('-')[0]]
    ref = ['ADVOLI', i]
    if ref not in por_nombre[categoria[codigo]]['temas']:
        por_nombre[categoria[codigo]]['temas'].append(ref)


def huella(p):
    """Igual que NormalizadorPregunta.hash del backend."""
    def normal(texto):
        texto = ''.join(c for c in unicodedata.normalize('NFD', texto) if not unicodedata.category(c).startswith('M'))
        texto = re.sub(r"""[.,;:¡!¿?"'«»“”‘’()\[\]{}…·]+""", ' ', texto.lower())
        return re.sub(r'\s+', ' ', texto).strip()
    return normal(p['enunciado']) + '\0' + '\0'.join(sorted(normal(o) for o in p['opciones']))


# --- Quita lo generado antes y añade las normas que falten ---
datos['preguntas'] = [p for p in datos['preguntas'] if not p.get('clave', '').startswith('ADVO-')]
ya = {n['clave']: n for n in datos['normas']}
usadas = {p['l'] for p in preguntas if 'l' in p} - set(TRATADOS)
for clave in sorted(usadas):
    titulo, boe, _ = NORMAS[clave]
    if clave in ya:
        assert ya[clave]['boe'] == boe, clave
        continue
    datos['normas'].append({'clave': clave, 'titulo': titulo, 'boe': boe,
                            'url': f'https://www.boe.es/buscar/doc.php?id={boe}' if boe.startswith('DOUE-') else BOE + boe})

DETALLE = ('Banco propio basado en el texto consolidado del BOE y en el programa de 2026 del Cuerpo General '
           'Administrativo (BOE-A-2026-24839)')
previas = {}
for p in datos['preguntas']:
    previas.setdefault(huella(p), p)
for e in datos['examenes']:
    for s in e['secciones']:
        for pn in s['preguntas']:
            previas.setdefault(huella(pn['pregunta']), pn['pregunta'])
nuevas, fusionadas = 0, 0
for p in preguntas:
    i = INDICE[p['t']]
    q = {'clave': p['c'], 'tipo': 'TEST', 'enunciado': p['e'], 'opciones': p['o'], 'origen': 'PROPIA',
         'detalleOrigen': DETALLE, 'categorias': [categoria[p['t']]], 'temas': [['ADVOLI', i]]}
    if 'l' in p and p['l'] in TRATADOS:
        q['explicacion'] = (f'Lo establece el artículo {p["a"]} {TRATADOS[p["l"]]}{FUENTE_TRATADOS}: '
                            f'«{p["ev"].strip().rstrip(".")}».')
    elif 'l' in p:
        q.update({'explicacion': f'Lo establece el artículo {p["a"]} {NORMAS[p["l"]][2]}: «{p["ev"].strip().rstrip(".")}».',
                  'norma': p['l'], 'articulo': f'art. {p["a"]}', 'url': url(p['l'], p['an'])})
    else:
        q['explicacion'] = p['x']
    h = huella(q)
    if h in previas:
        otra = previas[h]
        if ['ADVOLI', i] not in otra['temas']:
            otra['temas'].append(['ADVOLI', i])
        fusionadas += 1
        continue
    previas[h] = q
    datos['preguntas'].append(q)
    nuevas += 1

# --- Ejercicios oficiales del Administrativo con su plantilla definitiva (fuentes de extraer_examen_inap.py) ---
def sin_tildes(t):
    return ''.join(c for c in unicodedata.normalize('NFD', t.lower()) if not unicodedata.category(c).startswith('M'))


def art_ce(t):
    m = re.search(r'articulos? (\d+)(?:\.\d+)? de la constitucion', t)
    return int(m.group(1)) if m else None


REGLAS = [  # (expresión sobre el texto sin tildes, tema), en orden
    (r'excedencia|servicios especiales|servicio activo|situaciones administrativas|suspension de funciones', 'IV-4'),
    (r'personal laboral|convenio colectivo|estatuto de los trabajadores', 'IV-8'),
    (r'transferencias? de credito|autorizar la transferencia|credito extraordinario|suplemento de credito|generacion de credito', 'V-2'),
    (r'agenda 2030|desarrollo sostenible|gobierno abierto', 'I-6'),
    (r'ley 19/2013|transparencia', 'I-7'),
    (r'servicio exterior|consular|embajad', 'I-8'),
    (r'ley 7/1985|municipio|provincia|alcalde|ayuntamiento|diputacion provincial|cabildo', 'I-10'),
    (r'union europea|parlamento europeo|comision europea|consejo europeo|tratado de', 'I-11'),
    (r'atencion al ciudadano|208/1996|quejas y sugerencias|informacion administrativa', 'II-1'),
    (r'archivo|asiento registral|oficina de asistencia en materia de registros', 'II-2'),
    (r'sede electronica|punto de acceso general|carpeta ciudadana|cl@ve|ventanilla unica|203/2021|registro electronico', 'II-3'),
    (r'proteccion de datos|datos personales|2016/679|3/2018|derecho de rectificacion|delegado de proteccion', 'II-4'),
    (r'responsabilidad patrimonial', 'III-6'),
    (r'igualdad|violencia de genero|lgtbi|discapacidad|dependencia', 'III-7'),
    (r'jurisdiccion contencioso|ley 29/1998|recurso contencioso', 'III-3'),
    (r'subvenci', 'V-6'),
    (r'contrat|licitacion|adjudicacion|acuerdo marco|9/2017', 'III-4'),
    (r'decretos?-leyes?(?! \d)|decretos? legislativos?(?! \d)|potestad reglamentaria|jerarquia normativa|fuentes del derecho|reserva de ley', 'III-1'),
    (r'acto administrativo|actos administrativos|notificacion|nulidad|anulabilidad|motivacion', 'III-2'),
    (r'ley 39/2015|procedimiento administrativo|recurso de alzada|recurso de reposicion|silencio|interesad|revision de oficio', 'III-3'),
    (r'ley 40/2015|organo colegiado|abstencion|recusacion|delegacion de competencias|avocacion', 'III-3'),
    (r'incompatibilidad|disciplinari|falta muy grave|falta grave|sancion', 'IV-6'),
    (r'muface|clases pasivas|mutualismo|funcionarios civiles del estado', 'IV-7'),
    (r'personal laboral|convenio colectivo|estatuto de los trabajadores', 'IV-8'),
    (r'seguridad social|incapacidad temporal|prestacion|jubilacion', 'IV-9'),
    (r'excedencia|servicios especiales|servicio activo|situaciones administrativas|suspension de funciones', 'IV-4'),
    (r'concurso|libre designacion|comision de servicios|provision|promocion interna|carrera|permiso|vacaciones|deberes', 'IV-5'),
    (r'interino|funcionarios de carrera', 'IV-3'),
    (r'oferta de empleo|proceso selectivo|seleccion|oposicion', 'IV-2'),
    (r'registro central de personal|empleado publico|estatuto basico', 'IV-1'),
    (r'caja fija|a justificar', 'V-5'),
    (r'retribuci|trienio|complemento de destino|complemento especifico|nomina|indemnizacion|dieta', 'V-4'),
    (r'tribunal de cuentas|intervencion|documento contable|ordenacion del pago|obligacion|compromiso de gasto|autorizacion del gasto', 'V-3'),
    (r'credito extraordinario|suplemento de credito|transferencia de credito|generacion de credito|incorporacion|ampliacion|plurianual|aplicacion presupuestaria|clasificacion', 'V-2'),
    (r'presupuest', 'V-1'),
    (r'windows|escritorio|menu inicio|barra de tareas', 'VI-2'),
    (r'explorador|carpeta|comprimid|este equipo|acceso rapido', 'VI-3'),
    (r'\bword\b|procesador de texto', 'VI-4'),
    (r'excel|hoja de calculo|celda|formula', 'VI-5'),
    (r'access|base de datos|consulta|clave primaria|sql', 'VI-6'),
    (r'outlook|correo electronico|teams|onedrive', 'VI-7'),
    (r'navegador|internet|\bweb\b|inteligencia artificial|copilot|\burl\b|http', 'VI-8'),
]
TRAMOS_CE = [(55, 'I-1'), (65, 'I-2'), (96, 'I-3'), (116, 'I-5'), (136, 'I-4'), (139, 'I-9'), (142, 'I-10'),
             (158, 'I-9'), (169, 'I-1')]


# Asignaciones revisadas a mano donde las reglas no aciertan, por examen: (sección, número original) -> tema
REVISADOS_EXTRA = {
    ('Primera parte', '26'): 'IV-3', ('Primera parte', '27'): 'IV-1', ('Primera parte', '31'): 'IV-5',
    ('Primera parte', '40'): 'V-3', ('Primera parte', '45'): 'VI-8', ('Primera parte', '46'): 'VI-3',
    ('Primera parte', '48'): 'VI-3', ('Primera parte', '49'): 'VI-3', ('Primera parte', '50'): 'VI-3',
    ('Primera parte', '63'): 'VI-7', ('Primera parte', 'R2'): 'VI-6', ('Primera parte', 'R4'): 'III-1',
    ('Supuesto I', '6'): 'V-2', ('Supuesto I', '17'): 'III-3', ('Supuesto I', 'R1 (por la 20)'): 'II-4',
    ('Supuesto II', '8'): 'V-4', ('Supuesto II', '9'): 'V-4', ('Supuesto II', '15'): 'V-6',
    ('Supuesto II', '16'): 'V-6', ('Supuesto II', '18'): 'V-2',
}
REVISADOS_PI = {
    ('Primera parte', '1'): 'III-1', ('Primera parte', '21'): 'III-7', ('Primera parte', '22'): 'III-7',
    ('Primera parte', 'R1 (anulada la 23)'): 'V-3', ('Primera parte', '25'): 'IV-5', ('Primera parte', '26'): 'IV-3',
    ('Primera parte', '27'): 'IV-1', ('Primera parte', '29'): 'IV-2', ('Primera parte', '30'): 'IV-4',
    ('Primera parte', '40'): 'V-1', ('Primera parte', '41'): 'V-1', ('Primera parte', '43'): 'V-2',
    ('Primera parte', '44'): 'V-2', ('Primera parte', '45'): 'V-3', ('Primera parte', '46'): 'V-2',
    ('Primera parte', '47'): 'V-3', ('Primera parte', '50'): 'V-4',
    ('Primera parte', 'R2'): 'V-3', ('Primera parte', 'R3'): 'V-3', ('Primera parte', 'R4'): 'V-3',
    ('Primera parte', 'R5'): 'V-2',
    ('Supuesto I', '7'): 'V-3', ('Supuesto I', '9'): 'III-4', ('Supuesto II', '10'): 'V-2',
}


def tema_examen(seccion, numero, q, revisados, ofimatica_desde):
    """Tema de ADVOLI de una pregunta de examen. `ofimatica_desde`: primer número de la primera parte
    que es del bloque VI (None si el examen no tiene ofimática)."""
    if (seccion, str(numero)) in revisados:
        return revisados[(seccion, str(numero))]
    texto = sin_tildes(q['enunciado'] + ' ' + ' '.join(q['opciones']))
    bloque_vi = (ofimatica_desde is not None and seccion == 'Primera parte' and isinstance(numero, int)
                 and numero >= ofimatica_desde)
    if bloque_vi:
        for expresion, tema in REGLAS:
            if tema.startswith('VI-') and re.search(expresion, texto):
                return tema
        return 'VI-1'
    n = art_ce(texto)
    if n is not None:
        return next(t for limite, t in TRAMOS_CE if n <= limite) if n <= 169 else 'I-1'
    if re.search(r'responsabilidad patrimonial|articulo 3[2-7] de la ley 40/2015', texto):
        return 'III-6'
    if seccion == 'Primera parte':
        if re.search(r'servicio exterior|consular|embajad', texto):
            return 'I-8'
        if re.search(r'tribunal constitucional|defensor del pueblo', texto):
            return 'I-1'
        if re.search(r'\bel rey\b|la corona|regencia', texto):
            return 'I-2'
        if re.search(r'congreso|senado|cortes generales|diputados', texto):
            return 'I-3'
        if re.search(r'poder judicial|tribunal supremo', texto):
            return 'I-4'
        if re.search(r'consejo de ministros|presidente del gobierno|ley 50/1997', texto):
            return 'I-5'
        if re.search(r'comunidades autonomas|estatuto de autonomia|comunidad autonoma', texto):
            return 'I-9'
    for expresion, tema in REGLAS:
        if tema.startswith('VI-'):
            continue
        if re.search(expresion, texto):
            return tema
    return 'III-3'


SEDE_25 = 'https://sede.inap.gob.es/sites/sede/files/public/'
EXAMENES = [
    {'fuente': 'advo25_extraordinario.json', 'clave': 'ADVOLI-2026EX-', 'convocatoria': 'Ingreso libre. Convocatoria 2025',
     'titulo': 'Llamamiento extraordinario del 24 de julio de 2026', 'fecha': '2026-07-24', 'duracion': 100, 'fallo': 0.3333,
     'revisados': REVISADOS_EXTRA, 'ofimatica_desde': 41,
     'detalle': 'INAP · Cuerpo General Administrativo · ingreso libre, convocatoria 2025 · llamamiento extraordinario del 24/07/2026',
     'explicacion': 'Respuesta oficial según la plantilla definitiva de respuestas publicada por el INAP (llamamiento extraordinario).',
     'primera': 'Cuestionario: bloques I a V (preguntas 1 a 40) y bloque VI, informática básica y ofimática (41 a 70).',
     'descripcion': ('Ejercicio único del llamamiento extraordinario de la convocatoria de ingreso libre de 2025 (Resolución de '
                     '18 de diciembre de 2025, BOE-A-2025-26262), celebrado el 24 de julio de 2026 en aplicación de las normas '
                     'comunes 12.9 y 14, con la plantilla definitiva del INAP. 100 minutos: un cuestionario de 70 preguntas (40 '
                     'de los bloques I a V y 30 del bloque VI) y un supuesto práctico de 20 preguntas a elegir entre dos. Cada '
                     'error descuenta un tercio de un acierto. En el proceso real cada parte se califica por separado; aquí la '
                     'nota es la suma.'),
     'cuestionario': SEDE_25 + '2026-07/cuestionario_ADVO-L_ext_HXVSEPVBLX_154AB89SD658.pdf',
     'plantilla': SEDE_25 + '2026-09/Plantilla%20respuestas%20ADVO-L-extraordinario.pdf'},
    {'fuente': 'advo25_pi.json', 'clave': 'ADVOLI-2025PI-', 'convocatoria': 'Promoción interna. Convocatoria 2025',
     'titulo': 'Ejercicio único de promoción interna del 23 de mayo de 2026 (modelo A)', 'fecha': '2026-05-23',
     'duracion': 90, 'fallo': 0.25, 'revisados': REVISADOS_PI, 'ofimatica_desde': None,
     # Cada pregunta del supuesto vale 3 y cada error descuenta un cuarto de su valor (anexo IV, 3.1.1)
     'puntos_secciones': {'Supuesto I': (3, 0.75), 'Supuesto II': (3, 0.75)},
     # Puntuación directa mínima publicada por la Comisión Permanente de Selección: 28,50 sobre 95
     'nota_minima': 28.5,
     'detalle': 'INAP · Cuerpo General Administrativo · promoción interna, convocatoria 2025 · ejercicio del 23/05/2026, modelo A',
     'explicacion': 'Respuesta oficial según la plantilla definitiva de respuestas publicada por el INAP (promoción interna, modelo A).',
     'primera': ('Cuestionario de 50 preguntas sobre el programa de promoción interna: Derecho administrativo general, '
                 'gestión de personal y gestión financiera.'),
     'descripcion': ('Ejercicio único de la convocatoria de promoción interna de 2025 (Resolución de 18 de diciembre de 2025, '
                     'BOE-A-2025-26262, anexo IV), modelo A, celebrado el 23 de mayo de 2026, con la plantilla definitiva del '
                     'INAP. 90 minutos: un cuestionario de 50 preguntas y un supuesto práctico de 15 preguntas a elegir entre '
                     'dos. Cada pregunta del cuestionario vale 1 punto y cada una del supuesto 3; cada error descuenta un '
                     'cuarto de lo que vale la pregunta.'),
     'cuestionario': SEDE_25 + '2026-05/Cuestionario-ADVO-P-ModeloA.pdf',
     'plantilla': SEDE_25 + '2026-09/Plantilla%20respuestas%20ADVO-P_MODELO%20A.pdf'},
]
datos['examenes'] = [e for e in datos['examenes']
                     if not (e['oposicion'] == 'ADVOLI' and e['titulo'] in {x['titulo'] for x in EXAMENES})]
por_huella = {}
for p in datos['preguntas']:
    por_huella.setdefault(huella(p), p)
for e in datos['examenes']:
    for s_ in e['secciones']:
        for pn in s_['preguntas']:
            por_huella.setdefault(huella(pn['pregunta']), pn['pregunta'])


def opciones_repetidas(q):
    vistas = [huella({'enunciado': '', 'opciones': [o]}) for o in q['opciones']]
    return len(set(vistas)) != len(vistas)


def examen(cfg):
    def oficial(seccion, numero, q, clave, solo):
        codigo = tema_examen(seccion, numero, q, cfg['revisados'], cfg['ofimatica_desde'])
        nueva = {'clave': clave, 'tipo': 'TEST', 'enunciado': q['enunciado'], 'opciones': q['opciones'],
                 'correcta': q['correcta'], 'explicacion': cfg['explicacion'], 'origen': 'OFICIAL',
                 'detalleOrigen': f"{cfg['detalle']} · {seccion}, pregunta {numero}",
                 'categorias': [categoria[codigo]], 'temas': [['ADVOLI', INDICE[codigo]]]}
        if solo:
            nueva['soloEnExamen'] = True
        igual = por_huella.get(huella(nueva))
        if igual is not None:
            # La misma pregunta ya está (en el banco o en otro ejercicio): se usa esa, con sus temas ya revisados
            assert igual['opciones'][igual.get('correcta') or 0] == q['opciones'][q['correcta']], clave
            if not any(t[0] == 'ADVOLI' for t in igual['temas']):
                igual['temas'].append(['ADVOLI', INDICE[codigo]])
            return igual
        por_huella[huella(nueva)] = nueva
        return nueva

    fuente = json.load(open(S / 'fuentes' / cfg['fuente'], encoding='utf-8'))
    secciones, reservas, anuladas, repetidas, temas_ex = [], [], [], [], Counter()
    for s_, prefijo in zip(fuente, ['', 'S1-', 'S2-']):
        solo = s_['titulo'] != 'Primera parte'
        preguntas_s = []
        validas_reserva = [r for r in s_['reservas'] if not r['anulada']]
        for q in s_['preguntas']:
            numero = q['numero']
            if q['anulada'] or opciones_repetidas(q):
                r = validas_reserva.pop(0)
                donde = f"{q['numero']} " + ('de la primera parte' if s_['titulo'] == 'Primera parte'
                                             else 'del ' + s_['titulo'].replace('Supuesto', 'supuesto'))
                (anuladas if q['anulada'] else repetidas).append(donde)
                numero, q = (f"R{r['numero']} (por la {q['numero']})" if not q['anulada']
                             else f"R{r['numero']} (anulada la {q['numero']})"), r
            clave = f"{cfg['clave']}{prefijo}{q['numero'] if isinstance(numero, int) else 'R' + str(q['numero'])}"
            p = oficial(s_['titulo'], numero, q, clave, solo)
            temas_ex[next(t[1] for t in p['temas'] if t[0] == 'ADVOLI')] += 1
            preguntas_s.append({'numeroOriginal': str(numero), 'pregunta': p})
        if not solo:
            for r in validas_reserva:
                reservas.append(oficial(s_['titulo'], f"R{r['numero']}", r, f"{cfg['clave']}R{r['numero']}", False))
        seccion = {'titulo': s_['titulo'], 'enunciado': cfg['primera'] if not solo else s_['enunciado'],
                   'obligatorio': not solo, 'preguntas': preguntas_s}
        if s_['titulo'] in cfg.get('puntos_secciones', {}):
            seccion['puntosAcierto'], seccion['puntosFallo'] = cfg['puntos_secciones'][s_['titulo']]
        secciones.append(seccion)
    descripcion = (cfg['descripcion']
                   + ((' Según la plantilla definitiva se anularon: ' + '; '.join(anuladas)
                       + ', que se sustituyen por las de reserva.') if anuladas
                      else ' La plantilla definitiva no anuló ninguna pregunta del cuestionario.')
                   + ((' En el cuestionario oficial, la pregunta ' + '; '.join(repetidas) + ' tiene dos opciones con el '
                       'mismo texto (b y d; la plantilla da por buena la d), lo que la aplicación no admite: se sustituye '
                       'por la primera de reserva de su supuesto.') if repetidas else ''))
    datos['examenes'].append({
        'oposicion': 'ADVOLI', 'convocatoria': cfg['convocatoria'], 'titulo': cfg['titulo'], 'descripcion': descripcion,
        'tipo': 'TEST', 'fecha': cfg['fecha'], 'duracionMinutos': cfg['duracion'], 'puntosAcierto': 1,
        'puntosFallo': cfg['fallo'], 'puntosBlanco': 0, 'supuestosAResolver': 1,
        'enlaceCuestionario': cfg['cuestionario'], 'enlacePlantilla': cfg['plantilla'],
        'secciones': secciones, 'reservas': reservas})
    if cfg.get('nota_minima') is not None:
        datos['examenes'][-1]['notaMinima'] = cfg['nota_minima']
    codigo_de = {i: c for c, i in INDICE.items()}
    print(f"{cfg['titulo']}:", sum(len(s_['preguntas']) for s_ in secciones), 'preguntas,', len(reservas),
          'de reserva al banco; por tema', {codigo_de[i]: n for i, n in sorted(temas_ex.items())})


for cfg in EXAMENES:
    examen(cfg)

# Ejercicio ordinario de ingreso libre de 2025 (no lo genera este script): puntuaciones directas mínimas
# publicadas por la Comisión Permanente de Selección, 31,67 en la primera parte y 12,67 en el supuesto elegido.
MINIMAS_LIBRE_2025 = {'Primera parte': 31.67, 'Supuesto I': 12.67, 'Supuesto II': 12.67}
ordinario = [e for e in datos['examenes'] if e['oposicion'] == 'ADVOLI'
             and e['convocatoria'] == 'Ingreso libre. Convocatoria 2025'
             and e['titulo'] == 'Ejercicio único del 23 de mayo de 2026 (modelo A)']
assert len(ordinario) == 1, 'No se encuentra el ejercicio ordinario de ingreso libre de 2025 del Administrativo'
for s_ in ordinario[0]['secciones']:
    s_['notaMinima'] = MINIMAS_LIBRE_2025[s_['titulo']]


DESTINO.write_text(json.dumps(datos, ensure_ascii=False, indent=1) + '\n', encoding='utf-8', newline='\n')
por_tema = Counter(p['t'] for p in preguntas)
print('preguntas ADVO nuevas', nuevas, '| repetidas fusionadas', fusionadas, '| total banco', len(datos['preguntas']))
print('por bloque', dict(Counter(t.split('-')[0] for t in por_tema.elements())))
print('temas sin preguntas nuevas', [c for c in INDICE if c not in por_tema])
