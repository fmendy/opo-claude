"""Prueba de carga de la API (solo biblioteca estándar de Python).

Cada usuario virtual entra con el acceso de desarrollo (perfil dev, límites de peticiones
desactivados) como `carga-N` y repite durante el tiempo indicado una mezcla de operaciones
parecida al uso real: practicar (pregunta aleatoria + corrección), estadísticas, progreso,
repaso, sus exámenes y alguna pregunta sin sesión. Al final imprime, por operación, el número
de peticiones, los errores y los percentiles de tiempo de respuesta.

Uso: python prueba_carga.py [url_base] [usuarios] [segundos]
     python prueba_carga.py http://localhost:8090 50 120
"""

import json
import random
import statistics
import sys
import threading
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8090"
USUARIOS = int(sys.argv[2]) if len(sys.argv) > 2 else 50
SEGUNDOS = int(sys.argv[3]) if len(sys.argv) > 3 else 120

tiempos: dict[str, list[float]] = {}
errores: dict[str, int] = {}
cerrojo = threading.Lock()


def peticion(etiqueta, metodo, ruta, cuerpo=None, token=None):
    datos = None if cuerpo is None else json.dumps(cuerpo).encode("utf-8")
    req = urllib.request.Request(BASE + ruta, data=datos, method=metodo)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    inicio = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            contenido = r.read()
            ok = True
    except urllib.error.HTTPError as e:
        contenido = e.read()
        ok = e.code < 500 and e.code != 429
    except Exception:  # noqa: BLE001 - cualquier fallo de red cuenta como error
        contenido, ok = b"", False
    ms = (time.perf_counter() - inicio) * 1000
    with cerrojo:
        tiempos.setdefault(etiqueta, []).append(ms)
        if not ok:
            errores[etiqueta] = errores.get(etiqueta, 0) + 1
    try:
        return json.loads(contenido) if contenido else None
    except ValueError:
        return None


def entrar(n):
    enlace = peticion("entrar", "POST", "/api/v1/auth/desarrollo/enlace", {"nick": f"carga-{n}", "roles": ["OPOSITOR"]})
    sesion = peticion("entrar", "POST", "/api/v1/auth/enlace/canjear", {"token": enlace["token"]})
    return sesion["tokenAcceso"]


def practicar(token):
    p = peticion("pregunta aleatoria", "POST", "/api/v1/preguntas/aleatoria", {}, token)
    if p and p.get("opciones"):
        opcion = random.choice(p["opciones"])["id"]
        peticion("corregir", "POST", f"/api/v1/preguntas/{p['id']}/corregir",
                 {"versionId": p["versionId"], "opcionId": opcion, "tiempoMs": 8000}, token)


def usuario_virtual(n, fin):
    token = entrar(n)
    while time.time() < fin:
        r = random.random()
        if r < 0.55:
            practicar(token)
        elif r < 0.65:
            peticion("estadísticas (resumen)", "GET", "/api/v1/estadisticas/resumen", token=token)
        elif r < 0.72:
            peticion("estadísticas (evolución)", "GET", "/api/v1/estadisticas/evolucion?zona=Europe/Madrid", token=token)
        elif r < 0.80:
            peticion("progreso", "GET", "/api/v1/progreso?zona=Europe/Madrid", token=token)
        elif r < 0.88:
            peticion("repaso (hoy)", "GET", "/api/v1/repaso/hoy?zona=Europe/Madrid", token=token)
        elif r < 0.93:
            peticion("mis exámenes", "GET", "/api/v1/intentos?tamano=20", token=token)
        else:
            peticion("pregunta sin sesión", "POST", "/api/v1/preguntas/aleatoria", {})
        time.sleep(random.uniform(0.2, 1.0))  # tiempo de lectura entre acciones


def percentil(valores, p):
    ordenados = sorted(valores)
    return ordenados[min(len(ordenados) - 1, int(len(ordenados) * p / 100))]


def main():
    print(f"Prueba de carga: {USUARIOS} usuarios durante {SEGUNDOS} s contra {BASE}")
    inicio = time.time()
    fin = inicio + SEGUNDOS
    with ThreadPoolExecutor(max_workers=USUARIOS) as hilos:
        for n in range(USUARIOS):
            hilos.submit(usuario_virtual, n, fin)
    duracion = time.time() - inicio
    total = sum(len(v) for v in tiempos.values())
    print(f"\n{total} peticiones en {duracion:.0f} s ({total / duracion:.1f}/s)\n")
    print(f"{'operación':26} {'peticiones':>10} {'errores':>8} {'p50 ms':>8} {'p95 ms':>8} {'p99 ms':>8} {'máx ms':>8}")
    for etiqueta, valores in sorted(tiempos.items()):
        print(f"{etiqueta:26} {len(valores):>10} {errores.get(etiqueta, 0):>8} {statistics.median(valores):>8.0f} "
              f"{percentil(valores, 95):>8.0f} {percentil(valores, 99):>8.0f} {max(valores):>8.0f}")


if __name__ == "__main__":
    main()
