"""Da clave estable («c») a las preguntas de preguntas/cth/*.json que no la tengan:
CTH-<fichero>-<número>, siguiendo la numeración más alta del fichero. Nunca cambia una clave ya
asignada: la clave identifica la pregunta en la base de datos, de modo que al corregir su texto
en el fichero se actualiza la misma pregunta en lugar de crear otra."""
import json
import re
from pathlib import Path

base = Path(__file__).resolve().parent
for fichero in sorted((base / 'preguntas' / 'cth').glob('*.json')):
    preguntas = json.loads(fichero.read_text(encoding='utf-8'))
    prefijo = 'CTH-' + fichero.stem.replace('_', '-') + '-'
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
