"""Da clave estable («c») a las preguntas de preguntas/<carpeta>/*.json que no la tengan:
<PREFIJO>-<fichero>-<número> (CTH-… en preguntas/cth, ADVO-… en preguntas/advo), siguiendo la numeración
más alta del fichero. Nunca cambia una clave ya asignada: la clave identifica la pregunta en la base de
datos, de modo que al corregir su texto en el fichero se actualiza la misma pregunta en lugar de crear otra.

Uso: python claves.py                      (todas las carpetas)
     python claves.py preguntas/advo/x.json (solo esos ficheros)"""
import json
import re
import sys
from pathlib import Path

base = Path(__file__).resolve().parent
PREFIJOS = {'cth': 'CTH', 'advo': 'ADVO'}

if len(sys.argv) > 1:
    ficheros = [Path(f).resolve() for f in sys.argv[1:]]
else:
    ficheros = [f for carpeta in PREFIJOS for f in sorted((base / 'preguntas' / carpeta).glob('*.json'))]
for fichero in ficheros:
    preguntas = json.loads(fichero.read_text(encoding='utf-8'))
    prefijo = PREFIJOS[fichero.parent.name] + '-' + fichero.stem.replace('_', '-') + '-'
    usados = [int(m.group(1)) for p in preguntas if (m := re.fullmatch(re.escape(prefijo) + r'(\d+)', p.get('c', '')))]
    siguiente = max(usados, default=0) + 1
    nuevas = 0
    for p in preguntas:
        if not p.get('c'):
            p['c'] = f'{prefijo}{siguiente:03d}'
            siguiente += 1
            nuevas += 1
    if nuevas:
        lineas = ',\n'.join(json.dumps(dict([('c', p['c'])] + [(k, v) for k, v in p.items() if k != 'c']),
                                       ensure_ascii=False, separators=(',', ':')) for p in preguntas)
        fichero.write_text('[\n' + lineas + '\n]\n', encoding='utf-8', newline='\n')
        print(fichero.name, nuevas, 'claves nuevas')
