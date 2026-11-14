"""Descarga el texto consolidado de varias normas con la API de datos abiertos del BOE y guarda,
por norma, cada precepto (artículo, disposición) en su versión vigente:
{boe: {"ancla": {"titulo": "Art 30", "texto": "..."}}}. El ancla es la del enlace act.php#ancla."""
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

carpeta, salida = sys.argv[1], sys.argv[2]
normas = sys.argv[3:]
resultado = {}
for boe in normas:
    fichero = f'{carpeta}/{boe}.xml'
    subprocess.run(['curl', '-s', '-H', 'Accept: application/xml', '-o', fichero,
                    f'https://www.boe.es/datosabiertos/api/legislacion-consolidada/id/{boe}/texto'], check=True)
    raiz = ET.parse(fichero).getroot()
    preceptos = {}
    for bloque in raiz.iter('bloque'):
        if bloque.get('tipo') != 'precepto':
            continue
        versiones = bloque.findall('version')
        if not versiones:
            continue
        vigente = versiones[-1]
        texto = ' '.join(' '.join(p.itertext()) for p in vigente.iter('p'))
        texto = re.sub(r'\s+', ' ', texto).strip()
        preceptos[bloque.get('id')] = {'titulo': bloque.get('titulo') or '', 'texto': texto}
    resultado[boe] = preceptos
    print(boe, len(preceptos), 'preceptos')
json.dump(resultado, open(salida, 'w', encoding='utf-8'), ensure_ascii=False)
