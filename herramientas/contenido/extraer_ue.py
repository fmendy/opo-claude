"""Añade a descargas/preceptos.json los artículos del RGPD y de los Tratados (TUE y TFUE), que no están en
la API de legislación consolidada del BOE:

- RGPD: texto del Reglamento (UE) 2016/679 en la web del BOE (https://www.boe.es/buscar/doc.php?id=DOUE-L-2016-80807).
- TUE y TFUE: versiones consolidadas del DOUE C 202 de 7 de junio de 2016, copia del BOE
  (https://www.boe.es/doue/2016/202/Z00001-00388.pdf), pasado a texto con «pdftotext -enc UTF-8».

Uso: python extraer_ue.py descargas/preceptos_boe.json descargas/preceptos.json
(descarga lo que falte en descargas/ y une el resultado con las normas del BOE)."""
import html
import json
import re
import subprocess
import sys
from pathlib import Path

base = Path(__file__).resolve().parent
desc = base / 'descargas'
entrada, salida = sys.argv[1], sys.argv[2]


def descargar(url, fichero):
    if not fichero.exists():
        subprocess.run(['curl', '-s', '-L', '-o', str(fichero), url], check=True)


def limpio(t):
    t = re.sub(r'[  -​]', ' ', t)
    return re.sub(r'\s+', ' ', t).strip()


# --- RGPD ---
descargar('https://www.boe.es/buscar/doc.php?id=DOUE-L-2016-80807', desc / 'rgpd.html')
crudo = (desc / 'rgpd.html').read_text(encoding='utf-8', errors='replace')
lineas = [limpio(x) for x in html.unescape(re.sub(r'<[^>]+>', '\n', crudo)).split('\n')]
lineas = [x for x in lineas if x]
inicio = next(i for i, x in enumerate(lineas) if x.lower().startswith('han adoptado el presente reglamento'))
rgpd, actual = {}, None
for x in lineas[inicio + 1:]:
    m = re.match(r'^Artículo (\d+)\.\s*(.*)$', x)
    if m:
        actual = 'a' + m.group(1)
        rgpd[actual] = {'titulo': f'Artículo {m.group(1)}. {m.group(2)}', 'texto': ''}
        continue
    if re.match(r'^(CAPÍTULO|Sección \d)', x) or x.startswith('Hecho en Bruselas'):
        if x.startswith('Hecho en Bruselas'):
            break
        actual = None
        continue
    if actual:
        rgpd[actual]['texto'] += ' ' + x
assert len(rgpd) == 99, len(rgpd)

# --- TUE y TFUE ---
descargar('https://www.boe.es/doue/2016/202/Z00001-00388.pdf', desc / 'doue202.pdf')
if not (desc / 'doue202.txt').exists():
    subprocess.run(['pdftotext', '-enc', 'UTF-8', str(desc / 'doue202.pdf'), str(desc / 'doue202.txt')], check=True)
doue = (desc / 'doue202.txt').read_text(encoding='utf-8').split('\n')
cabecera = re.compile(r'^(7\.6\.2016|ES|Diario Oficial de la Unión Europea|C 202/\d+)$')
doue = [limpio(x) for x in doue]
doue = [x for x in doue if x and not cabecera.match(x)]
tue_i = [i for i, x in enumerate(doue) if x == 'VERSIÓN CONSOLIDADA DEL TRATADO DE LA UNIÓN EUROPEA'][0]
tfue_i = next(i for i, x in enumerate(doue) if i > tue_i and x == 'VERSIÓN CONSOLIDADA DEL TRATADO')
fin_i = next(i for i, x in enumerate(doue) if i > tfue_i and x == 'PROTOCOLOS')


def tratado(trozo, maximo):
    arts, actual = {}, None
    for x in trozo:
        m = re.match(r'^Artículo (\d+)(?: (\d.*|[A-ZÁÉÍÓÚ][a-záéíóú].*))?$', x)
        if m:
            n = int(m.group(1))
            if n <= maximo and ('a' + str(n)) not in arts:
                actual = 'a' + str(n)
                arts[actual] = {'titulo': f'Artículo {n}', 'texto': m.group(2) or ''}
                continue
        if re.match(r'^(TÍTULO|CAPÍTULO|SECCIÓN|PARTE) ', x) or re.match(r'^\(antiguo', x):
            if not re.match(r'^\(antiguo', x):
                actual = None
            continue
        if actual:
            arts[actual]['texto'] += ' ' + x
    for v in arts.values():
        v['texto'] = v['texto'].strip()
    return arts


tue = tratado(doue[tue_i:tfue_i], 55)
tfue = tratado(doue[tfue_i:fin_i], 358)
print('RGPD', len(rgpd), 'TUE', len(tue), 'TFUE', len(tfue))
for v in rgpd.values():
    v['texto'] = v['texto'].strip()
datos = json.load(open(entrada, encoding='utf-8'))
datos['DOUE-L-2016-80807'] = rgpd
datos['DOUE-C-2016-202-TUE'] = tue
datos['DOUE-C-2016-202-TFUE'] = tfue
json.dump(datos, open(salida, 'w', encoding='utf-8'), ensure_ascii=False)
