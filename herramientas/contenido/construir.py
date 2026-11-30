"""Regenera el contenido inicial (backend/src/main/resources/demo/datos-demostracion.json) en el orden
correcto y comprueba que el resultado es reproducible:

1. verificar.py (preguntas del CTH) y verificar.py advo (las del Administrativo): sin errores no se sigue;
   además escriben las verificadas que leen los constructores (si no se verifica antes, una corrección en
   las fuentes no llega al JSON).
2. construir_cth.py, construir_inap.py, construir_advo.py y construir_examenes_inap.py, en ese orden.
3. Otra pasada de todos: si el fichero cambia, algún constructor arrastra datos de la ejecución anterior
   y se avisa (sale con 1).

Uso: python construir.py               (parte del fichero actual)
     python construir.py --desde-git   (parte del fichero del último commit: descarta lo generado después)

Con --desde-git se pierden las ediciones a mano del fichero que no estén en un commit (la parte del INAP
que no generan los scripts se edita a mano en el JSON), así que úsalo solo si sabes que no las hay."""
import hashlib
import subprocess
import sys
from pathlib import Path

S = Path(__file__).resolve().parent
RAIZ = S.parents[1]
DESTINO = RAIZ / 'backend' / 'src' / 'main' / 'resources' / 'demo' / 'datos-demostracion.json'
CONSTRUCTORES = ['construir_cth.py', 'construir_inap.py', 'construir_advo.py', 'construir_examenes_inap.py']


def ejecutar(*argumentos, silencioso=False):
    r = subprocess.run([sys.executable, *argumentos], cwd=S, capture_output=True, text=True, encoding='utf-8')
    if r.returncode != 0:
        print(r.stdout[-3000:], r.stderr[-3000:], sep='\n')
        sys.exit(f'Falló {" ".join(argumentos)}')
    if not silencioso:
        lineas = [l for l in r.stdout.splitlines() if l.strip()]
        for l in lineas[-6:]:
            print('   ', l[:200])
    return r.stdout


def huella():
    return hashlib.sha256(DESTINO.read_bytes()).hexdigest()


if '--desde-git' in sys.argv:
    relativo = DESTINO.relative_to(RAIZ).as_posix()
    contenido = subprocess.run(['git', 'show', f'HEAD:{relativo}'], cwd=RAIZ, capture_output=True, check=True).stdout
    DESTINO.write_bytes(contenido)
    print('Partiendo del fichero del último commit')

print('Verificando las preguntas del CTH…')
ejecutar('verificar.py')
print('Verificando las preguntas del Administrativo…')
ejecutar('verificar.py', 'advo')
for c in CONSTRUCTORES:
    print(f'{c}…')
    ejecutar(c)
primera = huella()
for c in CONSTRUCTORES:
    ejecutar(c, silencioso=True)
if huella() != primera:
    sys.exit('AVISO: una segunda pasada cambia el fichero; algún constructor no es reproducible (revisa el diff).')
print('Hecho: el fichero es reproducible. Revisa el diff y haz commit de las fuentes junto con el JSON.')
