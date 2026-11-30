"""Extrae un ejercicio del INAP (cuestionario y plantilla definitiva en PDF) a la fuente que usan los
scripts de construcción: [{titulo, enunciado, preguntas: [{numero, enunciado, opciones, correcta,
anulada}], reservas: [...]}], una entrada por parte («Primera parte», «Supuesto I», «Supuesto II»).

Uso: python extraer_examen_inap.py cuestionario.pdf plantilla.pdf salida.json
     (plantilla.txt si es una transcripción a mano de una plantilla en imagen)

Necesita pdftotext (poppler). El cuestionario tiene las partes encabezadas por «PRIMERA PARTE»,
«SUPUESTO I» y «SUPUESTO II» (o es un único cuestionario sin encabezado, que se toma como primera parte),
las preguntas numeradas desde 1 en cada parte, las opciones «a)» a «d)»
(a veces dos por línea) y las de reserva tras «Preguntas de reserva». La plantilla trae las letras en
dos columnas, con los mismos encabezados; «ANULADA» marca las anuladas. `correcta` es el índice de la
opción buena en el orden del cuestionario."""
import json
import re
import subprocess
import sys
import tempfile
from pathlib import Path

PARTES = {'PRIMERA PARTE': 'Primera parte', 'SUPUESTO I': 'Supuesto I', 'SUPUESTO II': 'Supuesto II'}
PIE = re.compile(r'\s*\d{4} - [A-Z]+-[A-Z]+\b.{0,200}?Página \d+ de \d+\s*$|^\s*Página \d+ de \d+\s*$')


def texto(pdf):
    if str(pdf).endswith('.txt'):
        # Plantilla transcrita a mano (el PDF oficial es una imagen); las líneas «#» son comentarios
        lineas = Path(pdf).read_text(encoding='utf-8').splitlines()
        return '\n'.join(l for l in lineas if not l.startswith('#'))
    with tempfile.TemporaryDirectory() as d:
        salida = Path(d) / 'x.txt'
        subprocess.run(['pdftotext', '-layout', '-enc', 'UTF-8', str(pdf), str(salida)], check=True)
        return salida.read_text(encoding='utf-8').replace('\f', '\n')


def opciones_en_linea(linea):
    """Una línea que empieza por una opción y puede traer la siguiente en la misma línea, a dos
    columnas («a) … b) …»): solo se corta en la letra siguiente, no en cualquier «x)» del texto."""
    trozos, resto = [], linea.strip()
    while True:
        letra = resto[0]
        if letra == 'd':
            break
        m = re.search(r'(?<=\S)\s+(?=' + chr(ord(letra) + 1) + r'\)(?:\s|$))', resto)
        if not m:
            break
        trozos.append(resto[:m.start()])
        resto = resto[m.end():]
    return trozos + [resto]


def cuestionario(pdf):
    lineas = []
    for l in texto(pdf).split('\n'):
        if re.match(r'^\s*[a-d]\)', l):
            lineas.extend(opciones_en_linea(l))
        else:
            # A veces una opción queda al final de la línea del enunciado («…Android?   b) Windows NT»)
            partes = re.split(r'(?<=\S)\s{2,}(?=[a-d]\)\s)', l.strip())
            lineas.append(partes[0])
            for resto in partes[1:]:
                lineas.extend(opciones_en_linea(resto))
    secciones, cur = [], None
    intro = None  # «Responda las siguientes preguntas…»: presenta el bloque que empieza en la pregunta siguiente
    for l in lineas:
        t = PIE.sub('', l).strip()
        if t in PARTES:
            cur = {'titulo': PARTES[t], 'enunciado': [], 'preguntas': [], 'reservas': [], 'en_reserva': False}
            secciones.append(cur)
            continue
        if cur is None and re.match(r'^1\.\s+\S', t):
            # Cuestionario de una sola parte, sin encabezado
            cur = {'titulo': 'Primera parte', 'enunciado': [], 'preguntas': [], 'reservas': [], 'en_reserva': False}
            secciones.append(cur)
        if cur is None or not t or re.match(r'^(\d+|- \d+ -)$', t):
            continue
        if re.match(r'(?i)^preguntas de reserva', t):
            cur['en_reserva'] = True
            continue
        lista = cur['reservas'] if cur['en_reserva'] else cur['preguntas']
        mq = re.match(r'^(\d+)\.\s+(.*)', t)
        if re.match(r'(?i)^responda las siguientes preguntas', t):
            intro = t
            continue
        mo = re.match(r'^([a-d])\)(?:\s+(.*))?$', t)
        # Las opciones se guardan por letra: en algunas maquetaciones llegan desordenadas
        if mq and (not lista or len(lista[-1]['o']) == 4) and int(mq.group(1)) == len(lista) + 1:
            lista.append({'n': int(mq.group(1)), 'e': mq.group(2), 'o': {}, 'ultima': None})
            if intro:
                lista[-1]['intro'], intro = intro, None
        elif mo and lista and mo.group(1) not in lista[-1]['o']:
            q = lista[-1]
            texto_opcion = mo.group(2)
            if not texto_opcion and q.get('cont'):
                # «d)» sola: su texto quedó en la línea anterior, pegado a la opción previa
                letra, linea = q.pop('cont')
                q['o'][letra] = q['o'][letra][:-(len(linea) + 1)]
                texto_opcion = linea
            q['o'][mo.group(1)] = texto_opcion or ''
            q['ultima'] = mo.group(1)
        elif intro is not None:
            intro += ' ' + t  # la presentación del bloque ocupa más de una línea
        elif lista:
            if lista[-1]['ultima']:
                lista[-1]['o'][lista[-1]['ultima']] += ' ' + t
                lista[-1]['cont'] = (lista[-1]['ultima'], t)
            else:
                lista[-1]['e'] += ' ' + t
        else:
            cur['enunciado'].append(t)
    for s in secciones:
        for q in s['preguntas'] + s['reservas']:
            q['o'] = [q['o'][x] for x in 'abcd' if x in q['o']]
            q.pop('ultima', None)
            q.pop('cont', None)
        malas = [q['n'] for q in s['preguntas'] + s['reservas'] if len(q['o']) != 4]
        assert not malas, f"{s['titulo']}: preguntas sin cuatro opciones {malas}"
    return secciones


def plantilla(pdf):
    """Grupos de letras en orden de lectura: primero la columna izquierda, luego la derecha."""
    lineas = [[(m.start(), m.group(0).strip()) for m in re.finditer(r'\S+(?: \S+)*', l)]
              for l in texto(pdf).split('\n') if l.strip()]
    # La columna derecha empieza donde empieza la segunda respuesta de las líneas que traen dos
    respuesta = re.compile(r'^\d+\.\s')
    segundas = [t[1][0] for t in lineas if len(t) > 1 and respuesta.match(t[0][1]) and respuesta.match(t[1][1])]
    corte = min(segundas) if segundas else 10 ** 6
    izquierda, derecha = [], []
    for trozos in lineas:
        for inicio, t in trozos:
            (izquierda if inicio < corte else derecha).append(t)
    grupos, actual = [], None
    for t in izquierda + derecha:
        t = re.sub(r'\s+', ' ', t)
        if re.match(r'(?i)^primera parte$', t) or re.match(r'^Supuesto I+$', t):
            actual = {'titulo': 'Primera parte' if t.lower() == 'primera parte' else t, 'preguntas': [], 'reservas': None}
            grupos.append(actual)
        elif re.match(r'(?i)^preguntas de reserva$', t):
            base = actual if actual and actual['reservas'] is None else next(g for g in grupos if g['reservas'] is None)
            base['reservas'] = []
            actual = base
        else:
            m = re.match(r'^(\d+)\.\s+([a-d]|ANULADA)(?:\s+[A-ZÁÉÍÓÚ]+)?$', t)  # «7. d MODIFICADA»
            if not m:
                continue
            if actual is None:
                actual = {'titulo': 'Primera parte', 'preguntas': [], 'reservas': None}
                grupos.append(actual)
            lista = actual['reservas'] if actual['reservas'] is not None else actual['preguntas']
            assert int(m.group(1)) == len(lista) + 1, f"plantilla desordenada en {actual['titulo']}: {t}"
            lista.append(m.group(2))
    return {g['titulo']: g for g in grupos}


def parrafos(lineas):
    salida, buf = [], ''
    for t in lineas:
        buf = (buf + ' ' + t).strip()
        if re.search(r'[.:€]$', t):
            salida.append(buf)
            buf = ''
    if buf:
        salida.append(buf)
    return '\n\n'.join(salida) or None


def pregunta(q, letra):
    return {'numero': q['n'], 'enunciado': re.sub(r'\s+', ' ', q['e']).strip(),
            'opciones': [re.sub(r'\s+', ' ', o).strip() for o in q['o']],
            'correcta': None if letra == 'ANULADA' else 'abcd'.index(letra), 'anulada': letra == 'ANULADA',
            **({'intro': re.sub(r'\s+', ' ', q['intro']).strip()} if q.get('intro') else {})}


if __name__ == '__main__':
    secciones = cuestionario(sys.argv[1])
    claves = plantilla(sys.argv[2])
    resultado = []
    for s in secciones:
        k = claves[s['titulo']]
        assert len(k['preguntas']) == len(s['preguntas']), (s['titulo'], len(k['preguntas']), len(s['preguntas']))
        assert len(k['reservas'] or []) == len(s['reservas']), (s['titulo'], 'reservas')
        resultado.append({'titulo': s['titulo'], 'enunciado': parrafos(s['enunciado']),
                          'preguntas': [pregunta(q, x) for q, x in zip(s['preguntas'], k['preguntas'])],
                          'reservas': [pregunta(q, x) for q, x in zip(s['reservas'], k['reservas'] or [])]})
        print(s['titulo'], len(s['preguntas']), 'preguntas,', len(s['reservas']), 'de reserva; anuladas:',
              [q['n'] for q, x in zip(s['preguntas'] + s['reservas'], k['preguntas'] + (k['reservas'] or [])) if x == 'ANULADA'])
    Path(sys.argv[3]).write_text(json.dumps(resultado, ensure_ascii=False, indent=1) + '\n', encoding='utf-8', newline='\n')
