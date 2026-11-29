"""Extrae un ejercicio del INAP (cuestionario y plantilla definitiva en PDF) a la fuente que usan los
scripts de construcción: [{titulo, enunciado, preguntas: [{numero, enunciado, opciones, correcta,
anulada}], reservas: [...]}], una entrada por parte («Primera parte», «Supuesto I», «Supuesto II»).

Uso: python extraer_examen_inap.py cuestionario.pdf plantilla.pdf salida.json

Necesita pdftotext (poppler). El cuestionario tiene las partes encabezadas por «PRIMERA PARTE»,
«SUPUESTO I» y «SUPUESTO II», las preguntas numeradas desde 1 en cada parte, las opciones «a)» a «d)»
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
PIE = re.compile(r'\s*\d{4} - [A-Z]+-[A-Z]+\b.{0,100}?Página \d+ de \d+\s*$|^\s*Página \d+ de \d+\s*$')


def texto(pdf):
    with tempfile.TemporaryDirectory() as d:
        salida = Path(d) / 'x.txt'
        subprocess.run(['pdftotext', '-layout', '-enc', 'UTF-8', str(pdf), str(salida)], check=True)
        return salida.read_text(encoding='utf-8').replace('\f', '\n')


def cuestionario(pdf):
    lineas = []
    for l in texto(pdf).split('\n'):
        if re.match(r'^\s*[a-d]\)', l):
            lineas.extend(re.split(r'(?<=\S)\s{2,}(?=[a-d]\)\s)', l.strip()))
        else:
            lineas.append(l)
    secciones, cur = [], None
    for l in lineas:
        t = PIE.sub('', l).strip()
        if t in PARTES:
            cur = {'titulo': PARTES[t], 'enunciado': [], 'preguntas': [], 'reservas': [], 'en_reserva': False}
            secciones.append(cur)
            continue
        if cur is None or not t or re.match(r'^(\d+|- \d+ -)$', t):
            continue
        if re.match(r'(?i)^preguntas de reserva', t):
            cur['en_reserva'] = True
            continue
        lista = cur['reservas'] if cur['en_reserva'] else cur['preguntas']
        mq = re.match(r'^(\d+)\.\s+(.*)', t)
        mo = re.match(r'^([a-d])\)\s+(.*)', t)
        if mq and (not lista or len(lista[-1]['o']) == 4) and int(mq.group(1)) == len(lista) + 1:
            lista.append({'n': int(mq.group(1)), 'e': mq.group(2), 'o': []})
        elif mo and lista and len(lista[-1]['o']) == 'abcd'.index(mo.group(1)):
            lista[-1]['o'].append(mo.group(2))
        elif lista:
            if lista[-1]['o']:
                lista[-1]['o'][-1] += ' ' + t
            else:
                lista[-1]['e'] += ' ' + t
        else:
            cur['enunciado'].append(t)
    for s in secciones:
        malas = [q['n'] for q in s['preguntas'] + s['reservas'] if len(q['o']) != 4]
        assert not malas, f"{s['titulo']}: preguntas sin cuatro opciones {malas}"
    return secciones


def plantilla(pdf):
    """Grupos de letras en orden de lectura: primero la columna izquierda, luego la derecha."""
    izquierda, derecha = [], []
    for l in texto(pdf).split('\n'):
        if not l.strip():
            continue
        trozos = [(m.start(), m.group(0).strip()) for m in re.finditer(r'\S+(?: \S+)*', l)]
        for inicio, t in trozos:
            (izquierda if inicio < 20 else derecha).append(t)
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
            m = re.match(r'^(\d+)\.\s+([a-d]|ANULADA)$', t)
            if not m:
                continue
            if actual is None:
                actual = {'titulo': 'Primera parte', 'preguntas': [], 'reservas': None}
                grupos.append(actual)
            (actual['reservas'] if actual['reservas'] is not None else actual['preguntas']).append(m.group(2))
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
            'correcta': None if letra == 'ANULADA' else 'abcd'.index(letra), 'anulada': letra == 'ANULADA'}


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
