"""Muestra artículos vigentes: python ver.py CC 30 31 1301-1303 [--max 900]"""
import json
import re
import sys
from pathlib import Path

from normas import LEYES, cargar, indice

if __name__ == '__main__':
    d = json.load(open(Path(__file__).resolve().parent / 'descargas' / 'preceptos.json', encoding='utf-8'))
    args = sys.argv[1:]
    maximo = 900
    if '--max' in args:
        i = args.index('--max')
        maximo = int(args[i + 1])
        del args[i:i + 2]
    por_titulo = {n: (k, {'texto': x}) for n, (k, x) in indice(d, args[0]).items()}
    for a in args[1:]:
        if '-' in a and a.split('-')[0].isdigit():
            x, y = map(int, a.split('-'))
            nums = [str(n) for n in range(x, y + 1)]
        else:
            nums = [a]
        for n in nums:
            k, v = por_titulo.get(n.lower(), (None, None))
            if not v:
                print(f'## {n}: no encontrado')
                continue
            texto = re.split(r' (Se modifica|Se añade|Se suprime|Se deroga|Redactado|Téngase en cuenta)', v['texto'])[0]
            print(f'## {n} [{k}] {texto[:maximo]}')

