"""Comprueba las preguntas de preguntas/<carpeta>/*.json contra el texto vigente (descargas/preceptos.json):
la cita «ev» debe estar literalmente en el artículo «a» de la ley «l»; cuatro opciones distintas;
enunciado y opciones con longitudes admitidas; clave «c» única (la asigna claves.py); tema válido. Escribe
preguntas/verificadas.json (cth) o preguntas/verificadas_advo.json (advo) con el ancla de cada artículo.
Las preguntas sin «l» (economía, contabilidad, ofimática) se aceptan sin cita, con la explicación en «x».
Sale con código 1 si hay errores o repetidas.

Uso: python verificar.py                          (cth)
     python verificar.py advo                     (toda la carpeta advo; escribe verificadas_advo.json)
     python verificar.py advo preguntas/advo/x.json  (solo esos ficheros; no escribe nada)"""
import glob
import json
import re
import sys
import unicodedata
from collections import Counter
from pathlib import Path

base = Path(__file__).resolve().parent
sys.path.insert(0, str(base))
from normas import LEYES, indice  # noqa: E402

carpeta = sys.argv[1] if len(sys.argv) > 1 else 'cth'
solo = [str(Path(f).resolve()) for f in sys.argv[2:]]
preceptos = json.load(open(base / 'descargas' / 'preceptos.json', encoding='utf-8'))
# Temas válidos de preguntas/advo: «bloque-número» del programa del Cuerpo General Administrativo.
TEMAS_ADVO = {f'{b}-{n}' for b, k in {'I': 11, 'II': 4, 'III': 7, 'IV': 9, 'V': 6, 'VI': 8}.items()
              for n in range(1, k + 1)}


def normal(t):
    t = t.replace(' ', ' ').replace('“', '"').replace('”', '"').replace('«', '"').replace('»', '"')
    t = t.replace('´', "'").replace('’', "'").replace('°', 'º').replace('–', '-')
    return re.sub(r'\s+', ' ', t).strip().lower()


def blando(t):
    """Como compara opciones el backend (NormalizadorPregunta): sin tildes ni puntuación blanda."""
    t = ''.join(c for c in unicodedata.normalize('NFD', t) if not unicodedata.category(c).startswith('M'))
    t = re.sub(r"""[.,;:¡!¿?"'«»“”‘’()\[\]{}…·]+""", ' ', t.lower())
    return re.sub(r'\s+', ' ', t).strip()


indices = {}


def articulo(ley, numero):
    if ley not in indices:
        indices[ley] = indice(preceptos, ley)
    return indices[ley].get(str(numero).lower())


errores, buenas = [], []
enunciados = Counter()
claves = set()
ficheros = solo or sorted(glob.glob(str(base / 'preguntas' / carpeta / '*.json')))
for fichero in ficheros:
    for i, p in enumerate(json.load(open(fichero, encoding='utf-8'))):
        donde = f'{Path(fichero).name}#{i + 1}'
        if not p.get('c'):
            errores.append(f'{donde}: sin clave (ejecuta claves.py)')
        elif p['c'] in claves:
            errores.append(f"{donde}: clave repetida {p['c']}")
        claves.add(p.get('c'))
        o = p['o']
        if len(o) != 4 or len({normal(x) for x in o}) != 4 or len({blando(x) for x in o}) != 4:
            errores.append(f'{donde}: opciones {len(o)} o repetidas')
        if not 10 <= len(p['e']) <= 1000 or any(len(x) > 500 or not x.strip() for x in o):
            errores.append(f'{donde}: longitudes')
        if carpeta == 'advo' and p.get('t') not in TEMAS_ADVO:
            errores.append(f"{donde}: tema {p.get('t')!r} no válido (bloque-número, p. ej. «III-3»)")
        enunciados[normal(p['e']) + '|' + normal(o[0])] += 1
        if 'l' in p:
            if p['l'] not in LEYES:
                errores.append(f"{donde}: ley {p['l']} no está en normas.py")
                continue
            art = articulo(p['l'], p['a'])
            if not art:
                errores.append(f"{donde}: no existe {p['l']} art. {p['a']}")
                continue
            if not p.get('ev') or normal(p['ev']) not in normal(art[1]):
                errores.append(f"{donde}: la cita no está en {p['l']} art. {p['a']}: {p.get('ev', '')[:80]}")
                continue
            p = dict(p, an=art[0])
        elif not p.get('x'):
            errores.append(f'{donde}: sin ley ni explicación «x»')
        buenas.append(p)
repetidas = [k for k, n in enunciados.items() if n > 1]
for e in errores:
    print('ERROR', e)
for r in repetidas:
    print('REPETIDA', r[:100])
if not solo:
    destino = 'verificadas.json' if carpeta == 'cth' else f'verificadas_{carpeta}.json'
    json.dump(buenas, open(base / 'preguntas' / destino, 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
print('correctas', len(buenas), 'errores', len(errores), 'repetidas', len(repetidas))
print(Counter(p.get('l', 'SIN LEY') for p in buenas))
sys.exit(1 if errores or repetidas else 0)
