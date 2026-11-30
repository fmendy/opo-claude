"""Pone al día en datos-demostracion.json las cinco oposiciones del INAP con la convocatoria de 2026
(Resolución de 24 de noviembre de 2026, BOE-A-2026-24839) y los resultados publicados de la de 2025.

- Temario base: cada tema del programa de 2026 de ingreso libre (fuentes/inap2026_programas.json) se
  empareja con un tema del temario actual (por posición en Auxiliar y Administrativo, cuyos programas no
  cambian de orden; por parecido del texto en el resto). Si la redacción cambió, el tema se actualiza (el
  cargador lo pone al día por su clave); los temas nuevos se añaden al final, para no mover de tema las
  preguntas que ya cuelgan de los existentes. Los temas que desaparecen siguen en el temario base (y en la
  convocatoria de 2025) pero no en la de 2026.
- Convocatorias: la de 2025 (con su temario de entonces y los enlaces a plantillas definitivas, puntuaciones
  mínimas y aprobados), la de ingreso libre de 2026 (con el orden oficial de su programa) y la de promoción
  interna de 2026, cuyo programa propio se asocia a los temas del temario base que cubre cada uno de sus
  temas.

Se puede repetir: con las mismas entradas el resultado es el mismo. Ejecútalo antes de construir_advo.py."""
import json
import re
from datetime import date, timedelta
import unicodedata
from pathlib import Path

S = Path(__file__).resolve().parent
DESTINO = S.parents[1] / 'backend' / 'src' / 'main' / 'resources' / 'demo' / 'datos-demostracion.json'
datos = json.load(open(DESTINO, encoding='utf-8'))
PROGRAMAS = json.load(open(S / 'fuentes' / 'inap2026_programas.json', encoding='utf-8'))
PROGRAMAS_2025 = json.load(open(S / 'fuentes' / 'inap2025_programas.json', encoding='utf-8'))
DOCUMENTOS = json.load(open(S / 'fuentes' / 'inap_documentos.json', encoding='utf-8'))

BOE_2026 = 'https://www.boe.es/boe/dias/2026/11/26/pdfs/BOE-A-2026-24839.pdf'
SEDE = 'https://sede.inap.gob.es/es/'
INSCRIPCION = 'https://ips.redsara.es/IPSC/secure/buscarConvocatorias'
PLAZO = ('Veinte días hábiles contados desde el día siguiente al de la publicación de la convocatoria en el BOE '
         '(26 de noviembre de 2026), con inscripción electrónica en el Punto de Acceso General: ' + INSCRIPCION + '.')
TITULO_2025 = 'Ingreso libre. Convocatoria 2025'
TITULO_LIBRE = 'Ingreso libre. Convocatoria 2026'
TITULO_PI = 'Promoción interna. Convocatoria 2026'
TITULO_PI_2025 = 'Promoción interna. Convocatoria 2025'

CUERPOS = {
    'AUXLI': {
        'anexos': ('I', 'II'), 'slug': 'cuerpo-general-auxiliar-de-la-administracion-del-estado', 'sigla': 'AUX',
        'libre': (1450, 141), 'pi': (475, 369), 'posicional': True,
        'titulacion': 'Título de Graduado en Educación Secundaria Obligatoria o equivalente (artículo 76 del EBEP).',
        'tasa': ('11,66 euros (5,83 euros para familias numerosas de categoría general).',
                 '5,83 euros (2,92 euros para familias numerosas de categoría general).'),
        'fases': ('Ejercicio único de 110 minutos, en dos partes obligatorias y eliminatorias que se hacen juntas: un cuestionario '
                  'de hasta 60 preguntas (30 del bloque I y 30 psicotécnicas) y otro de hasta 50 preguntas del bloque II (Windows 11 '
                  'y Microsoft 365). Cada parte se califica de 0 a 50 puntos (25 para superarla) y cada respuesta errónea descuenta '
                  'un tercio de una correcta.',
                  'Concurso-oposición. Ejercicio único de 60 minutos: cuestionario de hasta 40 preguntas sobre el programa de '
                  'informática básica y ofimática (de 0 a 50 puntos, 25 para superarlo); después, valoración de méritos '
                  '(antigüedad, grado o trabajo desarrollado y cursos de formación). De las 475 plazas, 369 se reservan a '
                  'personas con discapacidad (325 de ellas con discapacidad intelectual).'),
        'requisito_pi': 'Dos años de servicio activo como personal funcionario de las agrupaciones profesionales del artículo 76 '
                        'del EBEP o como personal laboral fijo de los grupos previstos en el anexo II.',
        'pi2025': {'plazas': (720, 507), 'fases': (
            'Concurso-oposición. Ejercicio único de 60 minutos: cuestionario de hasta 40 preguntas sobre el programa de '
            'informática básica y ofimática (cada error descuenta un cuarto; de 0 a 50 puntos, 25 para superarlo); después, '
            'valoración de méritos. Ejercicio celebrado el 23 de mayo de 2026.')},
    },
    'ADVOLI': {
        'anexos': ('III', 'IV'), 'slug': 'cuerpo-general-administrativo-de-la-administracion-del-estado', 'sigla': 'ADVO',
        'libre': (2300, 223), 'pi': (4490, 376), 'posicional': True,
        'titulacion': 'Título de Bachiller o Técnico (artículo 76 del EBEP).',
        'tasa': ('15,57 euros (7,79 euros para familias numerosas de categoría general).',
                 '7,79 euros (3,90 euros para familias numerosas de categoría general).'),
        'fases': ('Ejercicio único de 100 minutos en dos partes obligatorias y eliminatorias: un cuestionario de hasta 70 '
                  'preguntas (40 de los bloques I a V y 30 del bloque VI, con Windows 11 y Microsoft 365) y un supuesto práctico '
                  'de 20 preguntas a elegir entre dos (bloques II a V). Cada parte se califica de 0 a 50 puntos (25 para '
                  'superarla) y cada respuesta errónea descuenta un tercio de una correcta.',
                  'Concurso-oposición. Ejercicio único de 90 minutos: un cuestionario de hasta 50 preguntas (cada error '
                  'descuenta un cuarto) y un supuesto práctico de 15 preguntas a elegir entre dos (cada pregunta vale 3 '
                  'puntos y cada error descuenta un cuarto); de 0 a 100 puntos, 50 para superarlo. Después, valoración de '
                  'méritos (antigüedad, grado o trabajo desarrollado y cursos de formación).'),
        'requisito_pi': 'Dos años de servicio activo como personal funcionario de cuerpos o escalas del subgrupo C2 o como '
                        'personal laboral fijo de los grupos previstos en el anexo IV.',
        # Convocatoria de promoción interna de 2025 (anexo IV de BOE-A-2025-26262), con su ejercicio oficial
        'pi2025': {'plazas': (6178, 433), 'fases': (
            'Concurso-oposición. Ejercicio único de 90 minutos: un cuestionario de hasta 50 preguntas (cada error descuenta '
            'un cuarto) y un supuesto práctico de 15 preguntas a elegir entre dos (cada pregunta vale 3 puntos y cada error '
            'descuenta un cuarto); de 0 a 100 puntos, 50 para superarlo. Después, valoración de méritos. Ejercicio '
            'celebrado el 23 de mayo de 2026.'),
            'minimas': ('Puntuación directa mínima para superar el ejercicio (sistema general y cupo de la norma común 13): '
                        '28,50 sobre una máxima de 95 (aciertos descontados los errores), equivalente a 50 puntos.')},
    },
    'TAILI': {
        'anexos': ('V', 'VI'), 'slug': 'cuerpo-de-tecnicos-auxiliares-de-informatica-de-la-administracion-del-estado', 'sigla': 'TAI',
        'libre': (1103, 183), 'pi': (310, 25), 'posicional': False,
        'titulacion': 'Título de Bachiller o Técnico (artículo 76 del EBEP).',
        'tasa': ('15,57 euros (7,79 euros para familias numerosas de categoría general).',
                 '7,79 euros (3,90 euros para familias numerosas de categoría general).'),
        'fases': ('Ejercicio único de 120 minutos en dos partes obligatorias y eliminatorias: un cuestionario de hasta 80 '
                  'preguntas sobre el programa y un supuesto práctico de 20 preguntas a elegir entre dos (bloques II y III o '
                  'II y IV). Cada parte se califica de 0 a 50 puntos (25 para superarla) y cada respuesta errónea descuenta '
                  'un tercio de una correcta.',
                  'Concurso-oposición. Ejercicio único de 90 minutos: un cuestionario de hasta 50 preguntas y un supuesto '
                  'práctico de 12 preguntas a elegir entre dos (bloques II y III o II y IV); cada respuesta errónea descuenta '
                  'un cuarto de una correcta. Después, valoración de méritos.'),
        'requisito_pi': 'Dos años de servicio activo como personal funcionario de cuerpos o escalas del subgrupo C2 o como '
                        'personal laboral fijo de los grupos previstos en el anexo VI.',
        'pi2025': {'plazas': (340, 23), 'fases': (
            'Concurso-oposición. Ejercicio único de 90 minutos: un cuestionario de hasta 50 preguntas y un supuesto práctico '
            'de 12 preguntas a elegir entre dos (bloques III y IV); cada error descuenta un cuarto y cada parte se califica '
            'de 0 a 50 puntos (25 para superarla). Después, valoración de méritos. Ejercicio celebrado el 23 de mayo de 2026.')},
    },
    'GACELI': {
        'anexos': ('VII', 'VIII'), 'slug': 'cuerpo-de-gestion-de-la-administracion-civil-del-estado', 'sigla': 'GACE',
        'libre': (1255, 122), 'pi': (2200, 176), 'posicional': False, 'fijos': {27: 27},
        'titulacion': 'Título universitario de Grado (artículo 76 del EBEP).',
        'tasa': ('23,33 euros (11,67 euros para familias numerosas de categoría general).',
                 '11,67 euros (5,84 euros para familias numerosas de categoría general).'),
        'fases': ('Fase de oposición con dos ejercicios eliminatorios: un cuestionario de hasta 100 preguntas sobre el '
                  'programa (100 minutos; de 0 a 50 puntos, 25 para superarlo) y un supuesto práctico de 5 preguntas a '
                  'elegir entre dos, sobre los bloques IV, V y VI (150 minutos). Después, curso selectivo organizado por el INAP.',
                  'Concurso-oposición: un cuestionario de hasta 100 preguntas (100 minutos) y un supuesto práctico de 4 '
                  'preguntas a elegir entre dos, sobre los bloques III y IV (120 minutos); después, valoración de méritos y '
                  'curso selectivo.'),
        'requisito_pi': 'Dos años de servicio activo como personal funcionario de cuerpos o escalas del subgrupo C1 o del '
                        'grupo B o como personal laboral fijo de los grupos previstos en el anexo VIII.',
        'pi2025': {'plazas': (2950, 200), 'fases': (
            'Concurso-oposición: un cuestionario de hasta 100 preguntas (90 minutos; cada error descuenta un cuarto; de 0 a 50 '
            'puntos, 25 para superarlo) y un supuesto práctico de 4 preguntas a elegir entre dos, sobre los bloques III y IV '
            '(120 minutos); después, valoración de méritos y curso selectivo. Primer ejercicio celebrado el 23 de mayo de 2026.')},
    },
    'GSILI': {
        'anexos': ('IX', 'X'), 'slug': 'cuerpo-de-gestion-de-sistemas-e-informatica-de-la-administracion-del-estado', 'sigla': 'GSI',
        'libre': (400, 32), 'pi': (390, 32), 'posicional': False,
        'titulacion': 'Título universitario de Grado (artículo 76 del EBEP).',
        'tasa': ('23,33 euros (11,67 euros para familias numerosas de categoría general).',
                 '11,67 euros (5,84 euros para familias numerosas de categoría general).'),
        'fases': ('Fase de oposición con dos ejercicios eliminatorios: un cuestionario de hasta 100 preguntas (100 minutos; '
                  'de 0 a 50 puntos, 25 para superarlo) y un supuesto práctico de 5 preguntas a elegir entre dos (180 '
                  'minutos). Después, curso selectivo organizado por el INAP.',
                  'Concurso-oposición: un cuestionario de hasta 100 preguntas (100 minutos) y un supuesto práctico de hasta '
                  '4 preguntas a elegir entre dos (150 minutos); después, valoración de méritos y curso selectivo.'),
        'requisito_pi': 'Dos años de servicio activo como personal funcionario de cuerpos o escalas del subgrupo C1 o del '
                        'grupo B o como personal laboral fijo de los grupos previstos en el anexo X.',
        'pi2025': {'plazas': (520, 36), 'fases': (
            'Concurso-oposición: un cuestionario de hasta 100 preguntas (90 minutos; cada error descuenta un cuarto; de 0 a 50 '
            'puntos, 25 para superarlo) y un supuesto práctico de hasta 4 preguntas a elegir entre dos (150 minutos); después, '
            'valoración de méritos y curso selectivo. Primer ejercicio celebrado el 23 de mayo de 2026.')},
    },
}
# Puntuaciones directas mínimas publicadas por la Comisión Permanente de Selección para la convocatoria de 2025
MINIMAS_2025 = {'ADVOLI': 'Puntuaciones directas mínimas para superar el ejercicio (sistema general): 31,67 en la primera '
                          'parte y 12,67 en la segunda (aciertos descontados los errores), equivalentes a 25 puntos en cada parte.'}


def palabras(t):
    t = ''.join(c for c in unicodedata.normalize('NFD', t.lower()) if not unicodedata.category(c).startswith('M'))
    return {w for w in re.findall(r'[a-z0-9]+', t) if len(w) > 3}


def parecido(a, b):
    a, b = palabras(a), palabras(b)
    return len(a & b) / max(1, len(a | b))


def contenida(frase, tema):
    """Parte de las palabras de la frase que están en el tema."""
    f = palabras(frase)
    return len(f & palabras(tema)) / max(1, len(f))


def texto(t):
    return re.sub(r'^.*?Tema \d+\. ', '', t['descripcion']).strip()


def normal(t):
    return re.sub(r'\s+', ' ', t.replace('“', '«').replace('”', '»').replace('"', '«')).strip().rstrip('.').lower()


def corto(t, n=300):
    frases = re.split(r'(?<=[a-záéíóúñ0-9)»])\. ', t.strip())
    primera = frases[0].rstrip('.')
    if len(primera) < 25 and len(frases) > 1:
        primera += '. ' + frases[1].rstrip('.')
    return primera if len(primera) <= n else primera[:n - 1].rstrip() + '…'


def documentos(clave, convocatoria):
    return DOCUMENTOS.get(f"{CUERPOS[clave]['slug']}-{convocatoria}", [])


resumen = []
for o in datos['oposiciones']:
    if o['clave'] not in CUERPOS:
        continue
    c = CUERPOS[o['clave']]
    libre, pi = PROGRAMAS[c['anexos'][0]], PROGRAMAS[c['anexos'][1]]
    convocatorias = o.get('convocatorias') or [o.pop('convocatoria')]
    o.pop('convocatoria', None)
    anterior = next(x for x in convocatorias if x['titulo'] == TITULO_2025)
    if anterior.get('temas') is None:
        anterior['temas'] = list(range(len(o['temario'])))

    # --- Temario base y orden oficial de 2026 ---
    base = o['temario']
    usados, orden = set(), []
    for k, t in enumerate(libre):
        if c['posicional']:
            i = k
        elif k in c.get('fijos', {}):
            i = c['fijos'][k]
        else:
            candidatos = sorted(((parecido(t['texto'], texto(b)), i) for i, b in enumerate(base) if i not in usados),
                                reverse=True)
            i = candidatos[0][1] if candidatos and candidatos[0][0] >= 0.42 else None
        bloque = t['bloque'] or base[0]['bloque']
        descripcion = f"{bloque}. Tema {t['numero']}. {t['texto'].strip()}"
        if i is None:
            base.append({'bloque': bloque, 'numero': t['numero'], 'titulo': corto(t['texto']), 'descripcion': descripcion})
            i = len(base) - 1
        elif normal(texto(base[i])) != normal(t['texto']):
            b = base[i]
            if not palabras(b['titulo']) <= palabras(t['texto']):
                b['titulo'] = corto(t['texto'])
            b.update({'bloque': bloque, 'numero': t['numero'], 'descripcion': descripcion})
        usados.add(i)
        orden.append(i)

    # --- Programa de promoción interna: temas del temario base que cubre cada uno de sus temas ---
    def cubiertos(t):
        """Temas del temario base (índices) que contienen algún epígrafe de este tema del programa."""
        temas, genericas = [], []
        for f in [f for f in re.split(r'(?<=\.)\s+', t['texto']) if len(palabras(f)) >= 2]:
            dentro = [k for k, lt in enumerate(libre) if contenida(f, lt['texto']) >= 0.75]
            if len(dentro) == 1:
                if orden[dentro[0]] not in temas:
                    temas.append(orden[dentro[0]])
            elif dentro:
                # Frase que está en varios temas («Principales funciones y utilidades»): solo cuenta si no hay otra
                genericas.append(f)
        for f in genericas if not temas else []:
            k, s = max(((k, contenida(f, lt['texto'])) for k, lt in enumerate(libre)), key=lambda x: x[1])
            if orden[k] not in temas:
                temas.append(orden[k])
        return temas

    def oficial(programa):
        """Programa oficial tal como se publica, para la ficha de la convocatoria, con los temas del temario
        base que cubren cada uno de sus temas."""
        return [{'bloque': t['bloque'], 'numero': str(t['numero']), 'titulo': t['texto'].strip(),
                 **({'temas': sorted(cubiertos(t))} if cubiertos(t) else {})} for t in programa]

    def temas_de(programa):
        # Temario de la convocatoria: el tema del temario base que mejor contiene cada epígrafe (más amplio que
        # la cobertura de cada tema del programa, que descarta las frases que están en varios temas)
        temas = []
        for t in programa:
            for f in [f for f in re.split(r'(?<=\.)\s+', t['texto']) if len(palabras(f)) >= 2]:
                k, s = max(((k, contenida(f, lt['texto'])) for k, lt in enumerate(libre)), key=lambda x: x[1])
                if s >= 0.75 and orden[k] not in temas:
                    temas.append(orden[k])
        return temas

    temas_pi = temas_de(pi)
    programa_pi = ' '.join(f"{t['numero']}. {t['texto'].strip()}" if not t['bloque'] else f"{t['bloque']}: {t['numero']}. {t['texto'].strip()}"
                           for t in pi)

    # --- Convocatoria de 2025: resultados publicados ---
    enlaces = [e for e in anterior['enlaces'] if e['tipo'] != 'OTRO']
    for titulo, url in documentos(o['clave'], 'ingreso-libre-convocatoria-2025'):
        if not re.search(r'(?i)normas espec', titulo):
            enlaces.append({'titulo': titulo.rstrip('.:'), 'url': url, 'tipo': 'OTRO'})
    anterior['enlaces'] = enlaces
    anterior['datos'] = [d for d in anterior['datos'] if d['tipo'] != 'OTRO']
    if o['clave'] in MINIMAS_2025:
        anterior['datos'].append({'tipo': 'OTRO', 'valor': MINIMAS_2025[o['clave']]})

    # --- Convocatorias de 2026 ---
    def nueva(titulo, sufijo, plazas, fases, interna, temas):
        normas = documentos(o['clave'], sufijo)
        enlaces = [{'titulo': 'Resolución de 24 de noviembre de 2026 (BOE-A-2026-24839)', 'url': BOE_2026, 'tipo': 'BOE'}]
        enlaces += [{'titulo': 'Normas específicas y programa (anexo de la convocatoria)', 'url': u, 'tipo': 'BASES'} for _, u in normas[:1]]
        enlaces.append({'titulo': 'Página del proceso selectivo en la sede del INAP', 'url': f"{SEDE}{c['slug']}-{sufijo}",
                        'tipo': 'WEB_OFICIAL'})
        enlaces += [e for e in anterior['enlaces'] if e['tipo'] == 'TEMARIO']
        datos_conv = [{'tipo': 'TITULACION', 'valor': c['titulacion'] + (' Además, ' + c['requisito_pi'][0].lower() + c['requisito_pi'][1:] if interna else '')},
                      {'tipo': 'TASA', 'valor': c['tasa'][1 if interna else 0]},
                      {'tipo': 'PLAZO_SOLICITUD', 'valor': PLAZO},
                      {'tipo': 'FASES', 'valor': fases}]
        if interna:
            datos_conv.append({'tipo': 'OTRO', 'valor': (
                f'Programa propio de promoción interna de {len(pi)} temas (en «Programa oficial»). En esta aplicación, '
                f'su temario reúne los {len(temas)} temas del temario base que cubren sus epígrafes, para practicar con '
                'sus preguntas.')})
        return {'titulo': titulo, 'fecha': '2026-11-26', 'enlaceBoe': BOE_2026, 'plazas': plazas[0],
                'plazasDiscapacidad': plazas[1], 'promocionInterna': True if interna else None,
                'enlaces': enlaces, 'datos': datos_conv, 'temas': temas, **({'programa': oficial(pi)} if interna else {})}

    convocatorias = [anterior]
    if 'pi2025' in c:
        pi25, programa25 = c['pi2025'], PROGRAMAS_2025[c['anexos'][1]]
        temas25 = temas_de(programa25)
        docs = documentos(o['clave'], 'promocion-interna-convocatoria-2025')
        plazo = next(d['valor'] for d in anterior['datos'] if d['tipo'] == 'PLAZO_SOLICITUD')
        convocatorias.append({
            'titulo': TITULO_PI_2025, 'fecha': anterior['fecha'], 'enlaceBoe': anterior['enlaceBoe'],
            'plazas': pi25['plazas'][0], 'plazasDiscapacidad': pi25['plazas'][1], 'promocionInterna': True,
            'enlaces': [e for e in anterior['enlaces'] if e['tipo'] == 'BOE']
                       + [{'titulo': 'Normas específicas y programa (anexo de la convocatoria)', 'url': u, 'tipo': 'BASES'}
                          for t, u in docs if re.search(r'(?i)normas espec', t)]
                       + [{'titulo': 'Página del proceso selectivo en la sede del INAP',
                           'url': f"{SEDE}procedimientos-y-servicios/seleccion/procesos-selectivos-de-cuerpos-y-escalas-generales/"
                                  f"{c['slug']}-promocion-interna-convocatoria-2025", 'tipo': 'WEB_OFICIAL'}]
                       + [e for e in anterior['enlaces'] if e['tipo'] == 'TEMARIO']
                       + [{'titulo': t.rstrip('.:'), 'url': u, 'tipo': 'OTRO'} for t, u in docs
                          if not re.search(r'(?i)normas espec', t)],
            'datos': [{'tipo': 'TITULACION', 'valor': c['titulacion'] + ' Además, ' + c['requisito_pi'][0].lower()
                       + c['requisito_pi'][1:]},
                      {'tipo': 'PLAZO_SOLICITUD', 'valor': plazo},
                      {'tipo': 'FASES', 'valor': pi25['fases']},
                      *([{'tipo': 'OTRO', 'valor': pi25['minimas']}] if 'minimas' in pi25 else []),
                      {'tipo': 'OTRO', 'valor': (
                          f'Programa propio de promoción interna de {len(programa25)} temas (en «Programa oficial»). En '
                          f'esta aplicación, su temario reúne los {len(temas25)} temas del temario base que cubren sus '
                          'epígrafes, para practicar con sus preguntas.')}],
            'temas': temas25, 'programa': oficial(programa25)})
    o['convocatorias'] = convocatorias + [
        nueva(TITULO_LIBRE, 'ingreso-libre-convocatoria-2026', c['libre'], c['fases'][0], False, orden),
        nueva(TITULO_PI, 'promocion-interna-convocatoria-2026', c['pi'], c['fases'][1], True, temas_pi)]
    for e in datos['examenes']:
        if e['oposicion'] == o['clave'] and not e.get('convocatoria'):
            e['convocatoria'] = TITULO_2025
    nuevos = [i for i in orden if i >= len(anterior['temas'])]
    fuera = [i for i in range(len(anterior['temas'])) if i not in orden]
    resumen.append(f"{o['clave']}: temario base {len(base)} (nuevos {nuevos}, fuera de 2026 {fuera}); "
                   f"2026 libre {len(orden)} temas, PI {len(temas_pi)} temas del temario base")

# --- Plantillas de simulacro de promoción interna de 2026, por temas de su convocatoria ---
# Solo donde el banco tiene preguntas en todos los temas de ese temario (Auxiliar y Administrativo); en
# Gestión, TAI y GSI la mayoría de esos temas aún no tiene preguntas.
PLANTILLAS_PI = {
    'AUXLI': ('Simulacro Auxiliar Administrativo del Estado: promoción interna 2026',
              '40 preguntas del programa de promoción interna de 2026 (informática básica y ofimática: Windows 11 y '
              'Microsoft 365), 5 de cada uno de sus 8 temas. 60 minutos; cada error descuenta un cuarto, como en el '
              'ejercicio único.', 60, lambda n: [5] * n),
    'ADVOLI': ('Simulacro Administrativo del Estado: promoción interna 2026 (cuestionario)',
               '50 preguntas del programa de promoción interna de 2026 (Derecho administrativo general, gestión de personal '
               'y gestión financiera), repartidas entre los temas del temario base que lo cubren, como la primera parte del '
               'ejercicio único. 60 minutos; cada error descuenta un cuarto.', 60,
               lambda n: [3] * (50 - 2 * n) + [2] * (3 * n - 50)),
}
titulos_pi = {t for t, *_ in PLANTILLAS_PI.values()}
datos['plantillas'] = [x for x in datos['plantillas'] if x['titulo'] not in titulos_pi]
for o in datos['oposiciones']:
    if o['clave'] not in PLANTILLAS_PI:
        continue
    titulo, descripcion, minutos, reparto = PLANTILLAS_PI[o['clave']]
    temas = next(c for c in o['convocatorias'] if c['titulo'] == TITULO_PI)['temas']
    cuantas = reparto(len(temas))
    assert len(temas) <= 30 and len(cuantas) == len(temas), (o['clave'], len(temas), len(cuantas))
    datos['plantillas'].append({
        'titulo': titulo, 'descripcion': descripcion, 'duracionMinutos': minutos, 'puntosAcierto': 1, 'puntosFallo': 0.25,
        'puntosBlanco': 0, 'reglas': [{'categoria': None, 'tema': [o['clave'], i], 'oposicion': None, 'numPreguntas': n}
                                      for i, n in zip(temas, cuantas)]})
    resumen.append(f"plantilla «{titulo}»: {sum(cuantas)} preguntas en {len(temas)} reglas")

# Plazo de solicitud con fechas, sacado del propio texto del plazo. «Del 23 de diciembre de 2025 al 22 de
# enero de 2026» da las dos fechas. «Veinte días hábiles contados desde el día siguiente al de la publicación
# (26 de noviembre de 2026)» solo da el primer día: el último depende del calendario oficial de días
# inhábiles y no se calcula aquí (se completa en la administración cuando el INAP lo publique).
MESES = {m: i for i, m in enumerate(['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto',
                                     'septiembre', 'octubre', 'noviembre', 'diciembre'], 1)}


def plazo_solicitud(texto):
    m = re.match(r'Del (\d+) de (\w+)(?: de (\d{4}))? al (\d+) de (\w+) de (\d{4})', texto)
    if m:
        fin = date(int(m[6]), MESES[m[5]], int(m[4]))
        inicio = date(int(m[3]) if m[3] else fin.year, MESES[m[2]], int(m[1]))
        return inicio.isoformat(), fin.isoformat()
    m = re.search(r'desde el día siguiente al de la publicación de la convocatoria en el BOE \((\d+) de (\w+) de (\d{4})\)',
                  texto)
    if m:
        return (date(int(m[3]), MESES[m[2]], int(m[1])) + timedelta(days=1)).isoformat(), None
    return None, None


for o in datos['oposiciones']:
    if o['clave'] not in CUERPOS:
        continue
    for conv in o.get('convocatorias', []):
        texto = next((d['valor'] for d in conv.get('datos', []) if d['tipo'] == 'PLAZO_SOLICITUD'), '')
        inicio, fin = plazo_solicitud(texto)
        assert inicio, f"Plazo sin fechas en {o['clave']} «{conv['titulo']}»: {texto}"
        conv['inicioSolicitud'] = inicio
        if fin:
            conv['finSolicitud'] = fin
        else:
            conv.pop('finSolicitud', None)

# El orden de las claves de cada oposición: clave, título, nivel, descripción, temario, convocatorias
for o in datos['oposiciones']:
    if 'convocatorias' in o:
        convs = o.pop('convocatorias')
        o['convocatorias'] = convs
DESTINO.write_text(json.dumps(datos, ensure_ascii=False, indent=1) + '\n', encoding='utf-8', newline='\n')
print('\n'.join(resumen))
