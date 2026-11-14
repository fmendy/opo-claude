"""Comprueba las preguntas de preguntas/cth/*.json contra el texto vigente del BOE (descargas/preceptos.json):
la cita «ev» debe estar literalmente en el artículo «a» de la ley «l»; cuatro opciones distintas;
enunciado y opciones con longitudes admitidas; clave «c» única (la asigna claves.py). Escribe
preguntas/verificadas.json con el ancla de cada artículo. Las preguntas sin «l» (economía, contabilidad) se aceptan sin cita.
Sale con código 1 si hay errores o repetidas."""
import glob
import json
import re
import sys
from collections import Counter
from pathlib import Path

base = Path(__file__).resolve().parent
sys.path.insert(0, str(base))
from normas import LEYES, indice  # noqa: E402

preceptos = json.load(open(base / 'descargas' / 'preceptos.json', encoding='utf-8'))


def normal(t):
    t = t.replace(' ', ' ').replace('“', '"').replace('”', '"').replace('«', '"').replace('»', '"')
    t = t.replace('´', "'").replace('’', "'").replace('°', 'º').replace('–', '-')
    return re.sub(r'\s+', ' ', t).strip().lower()


indices = {clave: indice(preceptos, clave) for clave in LEYES}

errores, buenas = [], []
enunciados = Counter()
claves = set()
for fichero in sorted(glob.glob(str(base / 'preguntas' / 'cth' / '*.json'))):
    for i, p in enumerate(json.load(open(fichero, encoding='utf-8'))):
        donde = f'{Path(fichero).name}#{i + 1}'
        if not p.get('c'):
            errores.append(f'{donde}: sin clave (ejecuta claves.py)')
        elif p['c'] in claves:
            errores.append(f"{donde}: clave repetida {p['c']}")
        claves.add(p.get('c'))
        o = p['o']
        if len(o) != 4 or len({normal(x) for x in o}) != 4:
            errores.append(f'{donde}: opciones {len(o)} o repetidas')
        if not 10 <= len(p['e']) <= 1000 or any(len(x) > 500 or not x.strip() for x in o):
            errores.append(f'{donde}: longitudes')
        enunciados[normal(p['e']) + '|' + normal(o[0])] += 1
        if 'l' in p:
            art = indices[p['l']].get(str(p['a']).lower())
            if not art:
                errores.append(f"{donde}: no existe {p['l']} art. {p['a']}")
                continue
            if normal(p['ev']) not in normal(art[1]):
                errores.append(f"{donde}: la cita no está en {p['l']} art. {p['a']}: {p['ev'][:80]}")
                continue
            p = dict(p, an=art[0])
        buenas.append(p)
repetidas = [k for k, n in enunciados.items() if n > 1]
for e in errores:
    print('ERROR', e)
for r in repetidas:
    print('REPETIDA', r[:100])
json.dump(buenas, open(base / 'preguntas' / 'verificadas.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
print('correctas', len(buenas), 'errores', len(errores), 'repetidas', len(repetidas))
print(Counter(p.get('l', 'ECO') for p in buenas))
sys.exit(1 if errores or repetidas else 0)
