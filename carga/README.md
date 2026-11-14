# Prueba de carga

El plan no fija un tamaño objetivo («como no se conoce el tamaño esperado…»). Se ha tomado como
referencia **20 000 preguntas, 2 000 usuarios y 1 000 000 de respuestas**, con **50 usuarios
simultáneos** como carga normal y 200 como pico. Ajusta estas cifras cuando se conozca el uso real.

## Cómo se ejecuta

Se usa una base de datos aparte (`oposiciones_carga`) en el MySQL del `docker compose` y una
segunda instancia del backend en el puerto 8090, con el perfil `dev` (datos de demostración y
acceso de desarrollo) y **sin límites de peticiones**. No toca la base de datos de desarrollo.

```bash
# 1. Base de datos y segunda instancia del backend
docker compose exec -T bd sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "CREATE DATABASE IF NOT EXISTS oposiciones_carga; GRANT ALL ON oposiciones_carga.* TO \"opo\"@\"%\";"'
docker compose run -d --name opo-carga -p 8090:8080 \
  -e "OPO_BD_URL=jdbc:mysql://bd:3306/oposiciones_carga?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8" \
  -e OPO_LIMITES_HABILITADO=false -e SPRING_PROFILES_ACTIVE=dev -e OPO_TELEGRAM_MODO=DESACTIVADO backend

# 2. Datos (unos 17 minutos; se hace una sola vez)
docker compose cp carga/sembrar.sql bd:/tmp/sembrar.sql
docker compose exec -T bd sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" oposiciones_carga < /tmp/sembrar.sql'

# 3. Carga: usuarios simultáneos y segundos
python carga/prueba_carga.py http://localhost:8090 50 120

# 4. Al terminar
docker rm -f opo-carga
```

`prueba_carga.py` solo usa la biblioteca estándar. Cada usuario virtual entra como `carga-N` y
repite, con 0,2–1 s de pausa entre acciones: practicar (pregunta aleatoria y corrección, 55 %),
estadísticas, evolución, progreso, repaso, sus exámenes y alguna pregunta sin sesión.

## Resultados (14/11/2026, portátil con todo en Docker)

Generador de carga, MySQL y backend en la misma máquina, así que las cifras son conservadoras.

**Primera medida, 50 usuarios:** 35 peticiones/s, sin errores, pero lenta: mediana de 0,5–0,6 s
en casi todo y 3,9 s en el resumen de estadísticas. Causa: la «media de todos los usuarios»
recorría el millón de respuestas en cada visita (1,4 s por consulta) y saturaba MySQL.

**Cambios:**

- Las medias de todos los usuarios (resumen, por categoría, tema y oposición) se guardan en
  caché 10 minutos (`opo.estadisticas.minutos-cache-media`).
- El progreso por oposición ya no recorre todo el banco en cada visita: el total de preguntas
  públicas por oposición se guarda en caché y los aciertos solo miran las preguntas acertadas.
- Con 200 usuarios aparecían interbloqueos al crear la fila de repaso (`SELECT … FOR UPDATE`
  sobre una fila inexistente bloquea el hueco del índice). Ahora se crea con `INSERT IGNORE` y
  después se bloquea.

**Después, 50 usuarios, 2 minutos:** 13 622 peticiones (113/s), **0 errores**.

| Operación | p50 ms | p95 ms | p99 ms |
|---|---:|---:|---:|
| Pregunta aleatoria | 23 | 45 | 741 |
| Corregir | 16 | 46 | 815 |
| Estadísticas (resumen) | 7 | 30 | 1 988 |
| Estadísticas (evolución) | 9 | 30 | 339 |
| Progreso | 16 | 40 | 3 052 |
| Repaso (hoy) | 10 | 32 | 550 |
| Mis exámenes | 6 | 27 | 444 |
| Pregunta sin sesión | 40 | 69 | 1 276 |

Los p99 altos corresponden a los primeros segundos, mientras se llenan las cachés.

**Pico, 200 usuarios, 90 s:** unas 250 peticiones/s, **0 errores ni interbloqueos**; mediana de
unos 200 ms y p95 de 1,5–1,9 s, con el portátil saturado (el generador compite con MySQL y el
backend). Para ese volumen conviene medir en un servidor aparte.

## Siguientes pasos si crece

- Medir en un entorno parecido al de producción, con el generador en otra máquina.
- Índice o tabla resumen para las estadísticas por usuario si `respuesta_usuario` pasa de
  decenas de millones de filas (el plan prevé particionarla).
- El sorteo usa `COUNT` + `OFFSET`; con cientos de miles de preguntas visibles habría que
  sortear por rangos de id.
