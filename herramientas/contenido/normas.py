"""Normas descargadas del BOE y un índice por número de artículo («30», «1301», «37 quater»)."""
import json
import re
import unicodedata

LEYES = {
    'CC': 'BOE-A-1889-4763', 'CCOM': 'BOE-A-1885-6627', 'LSC': 'BOE-A-2010-10544', 'LCCH': 'BOE-A-1985-14880',
    'TRLC': 'BOE-A-2020-4859', 'LGT': 'BOE-A-2003-23186', 'LH': 'BOE-A-1946-2453', 'LAU': 'BOE-A-1994-26003',
    'LPAP': 'BOE-A-2003-20254', 'LCSP': 'BOE-A-2017-12902', 'LHM': 'BOE-A-1954-15448', 'CE': 'BOE-A-1978-31229',
    'L39': 'BOE-A-2015-10565', 'L40': 'BOE-A-2015-10566', 'EBEP': 'BOE-A-2015-11719', 'LJCA': 'BOE-A-1998-16718',
    'LIRPF': 'BOE-A-2006-20764', 'LIVA': 'BOE-A-1992-28740', 'LIS': 'BOE-A-2014-12328', 'LITP': 'BOE-A-1993-25359',
    'LISD': 'BOE-A-1987-28141', 'LIP': 'BOE-A-1991-14392', 'LGP': 'BOE-A-2003-21614', 'LTPP': 'BOE-A-1989-8508',
}

_UNIDADES = {'uno': 1, 'un': 1, 'dos': 2, 'tres': 3, 'cuatro': 4, 'cinco': 5, 'seis': 6, 'siete': 7, 'ocho': 8,
             'nueve': 9, 'diez': 10, 'once': 11, 'doce': 12, 'trece': 13, 'catorce': 14, 'quince': 15,
             'dieciseis': 16, 'diecisiete': 17, 'dieciocho': 18, 'diecinueve': 19, 'veinte': 20, 'veintiuno': 21,
             'veintiun': 21, 'veintidos': 22, 'veintitres': 23, 'veinticuatro': 24, 'veinticinco': 25,
             'veintiseis': 26, 'veintisiete': 27, 'veintiocho': 28, 'veintinueve': 29, 'treinta': 30,
             'cuarenta': 40, 'cincuenta': 50, 'sesenta': 60, 'setenta': 70, 'ochenta': 80, 'noventa': 90,
             'cien': 100, 'ciento': 100, 'doscientos': 200,
             'primero': 1, 'segundo': 2, 'tercero': 3, 'cuarto': 4, 'quinto': 5, 'sexto': 6, 'septimo': 7,
             'octavo': 8, 'noveno': 9, 'decimo': 10}


def _sin_tildes(t):
    return ''.join(c for c in unicodedata.normalize('NFD', t) if unicodedata.category(c) != 'Mn')


def numero(titulo):
    """«Artículo ciento cincuenta y uno» -> «151»; «Art 37 quater» -> «37 quater»; «Artículo 5» -> «5»."""
    t = _sin_tildes(titulo.lower()).replace('articulo', '').replace('art.', '').replace('art ', ' ').strip().rstrip('.')
    m = re.match(r'^(\d+)\s*(bis|ter|quater|quinquies|sexies|septies|octies|nonies|decies)?\b', t)
    if m:
        return m.group(1) + (' ' + m.group(2) if m.group(2) else '')
    palabras = [p for p in re.split(r'[\s-]+', t) if p and p != 'y']
    sufijo = ''
    if palabras and palabras[-1] in ('bis', 'ter', 'quater'):
        sufijo = ' ' + palabras.pop()
    if palabras and all(p in _UNIDADES for p in palabras):
        return str(sum(_UNIDADES[p] for p in palabras)) + sufijo
    return t


def cargar(ruta):
    return json.load(open(ruta, encoding='utf-8'))


def indice(preceptos, clave):
    """{numero: (ancla, texto)}; los «Art N» (los del código) ganan a los «Artículo N» del real decreto."""
    resultado = {}
    for ancla, v in preceptos[LEYES[clave]].items():
        n = numero(v['titulo'])
        if n in resultado and not v['titulo'].startswith('Art '):
            continue
        resultado[n] = (ancla, v['texto'])
    return resultado
