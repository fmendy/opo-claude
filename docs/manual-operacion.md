# Manual de operación

Cómo instalar, actualizar, vigilar y mantener la aplicación en un servidor. Para desarrollar en
local, mira el [README](../README.md); para el uso diario de cada papel, la
[guía de uso](guia-uso.md).

## 1. Qué se despliega

Tres contenedores definidos en `docker-compose.yml` (proyecto `opo`):

| Servicio | Imagen | Qué hace | Puerto publicado |
|---|---|---|---|
| `bd` | `mysql:8.4` | Base de datos `oposiciones` (UTF-8, UTC). Datos en el volumen `opo_datos-bd` | Ninguno |
| `backend` | `./backend` (Java 21, Spring Boot) | API REST en `/api/v1`. Aplica las migraciones de Flyway al arrancar | Ninguno |
| `frontend` | `./frontend` (Nginx) | Sirve la web (PWA) con cabeceras de seguridad y reenvía `/api/` al backend | `OPO_PUERTO_WEB` (8000) |

Solo Nginx está expuesto: el backend y MySQL no se publican.

> **Importante:** en el servidor usa siempre `docker compose -f docker-compose.yml …`. Sin `-f`,
> Docker añade `docker-compose.override.yml`, que es el de desarrollo: perfil `dev` (acceso sin
> contraseña, usuarios y datos de demostración), puertos abiertos, Adminer y Mailpit.

### HTTPS

La imagen `frontend` escucha en HTTP (8080 dentro del contenedor) y ya envía HSTS, CSP y el
resto de cabeceras. Pon delante un proxy que termine TLS (Caddy, Traefik, Nginx…) con el
certificado del dominio.

Ese proxy cambia algo: el Nginx del frontend escribe en `X-Forwarded-For` la IP que le llega
(`$remote_addr`) para que nadie pueda falsearla, y con un proxy delante esa IP sería la del
proxy. Todos los anónimos compartirían entonces los límites de peticiones. Añade en
`frontend/nginx.conf`, dentro de `server`, la IP o red del proxy:

```nginx
set_real_ip_from 172.16.0.0/12;   # red o IP de tu proxy
real_ip_header X-Forwarded-For;
```

## 2. Requisitos

- Linux con Docker Engine y el plugin `docker compose` (v2).
- Orientativo para unos cientos de usuarios: 2 vCPU, 4 GB de RAM y 20 GB de disco. La prueba
  de carga (`carga/README.md`) da las cifras medidas.
- Un dominio con su certificado y, si se quiere entrar con Telegram, un bot creado con
  [@BotFather](https://t.me/BotFather).

## 3. Primera instalación

```bash
git clone <repositorio> opo && cd opo
cp .env.example .env
openssl rand -base64 48    # para OPO_JWT_SECRETO
openssl rand -base64 24    # para cada contraseña de la base de datos
openssl rand -hex 32       # para OPO_TELEGRAM_SECRETO_WEBHOOK
```

Edita `.env` (no se sube al repositorio; déjalo con permisos `600`):

| Variable | Valor en producción |
|---|---|
| `OPO_BD_PASSWORD`, `OPO_BD_ROOT_PASSWORD` | Contraseñas aleatorias distintas |
| `OPO_JWT_SECRETO` | 32 caracteres aleatorios o más. Sin ella el backend no arranca |
| `OPO_URL_FRONTEND` | `https://tu-dominio` (enlaces de acceso y CORS) |
| `OPO_PUERTO_WEB` | Puerto local al que apunta el proxy TLS |
| `OPO_ADMIN_NICK` | Nick del primer administrador (solo para el primer arranque) |
| `OPO_TELEGRAM_TOKEN`, `OPO_TELEGRAM_BOT` | Token y nombre del bot (el token es secreto) |
| `OPO_TELEGRAM_MODO` | `WEBHOOK` |
| `OPO_TELEGRAM_URL_WEBHOOK` | `https://tu-dominio/api/v1/telegram/webhook` |
| `OPO_TELEGRAM_SECRETO_WEBHOOK` | El valor hexadecimal generado |

Arranca y crea el primer administrador:

```bash
docker compose -f docker-compose.yml up -d --build
docker compose -f docker-compose.yml ps                 # los tres «healthy» (el backend tarda ~1 min)
docker compose -f docker-compose.yml logs backend | grep -i "administrador"
```

El registro del backend muestra un enlace de acceso de un solo uso (válido 10 minutos) para
`OPO_ADMIN_NICK`. Ábrelo, acepta la política de privacidad y, después, **borra
`OPO_ADMIN_NICK` de `.env`** y vuelve a ejecutar `up -d`. Los demás administradores se crean
igual: no hay forma de nombrarlos desde la web.

Con `OPO_TELEGRAM_MODO=WEBHOOK`, el backend registra el webhook en Telegram al arrancar, con el
secreto, y Telegram solo puede llamar a la URL pública. Sin token, «Entrar con Telegram»
responde 503 y el resto funciona.

Producción arranca **sin datos**. Las oposiciones, el temario, las convocatorias, las normas,
las categorías y los exámenes oficiales se cargan desde la administración, y las preguntas
desde el editor o con importaciones (CSV, Excel, Aiken, GIFT). Los datos de demostración solo
existen en el perfil `dev`.

## 4. Actualizar

```bash
# 1. Copia de seguridad (apartado 5)
git pull
docker compose -f docker-compose.yml up -d --build
docker compose -f docker-compose.yml logs -f backend   # «Migrating schema … to version N» y «Started»
```

- Flyway aplica las migraciones nuevas al arrancar. Si alguna falla, el backend no arranca y el
  error sale en el registro. Restaura la copia o corrige el problema; nunca edites una migración
  ya aplicada.
- La versión de la aplicación (pie de la web, `package.json` y `pom.xml`) dice qué está
  desplegado.
- Si cambian la política de privacidad o los términos, sube `OPO_VERSION_POLITICA` (por
  ejemplo, a la fecha del cambio): todos los usuarios tendrán que aceptarlos de nuevo.

## 5. Copias de seguridad

Todo el estado está en MySQL; el resto se reconstruye desde el repositorio y `.env`.

```bash
# Copia diaria (por ejemplo, desde cron), comprimida
docker compose -f docker-compose.yml exec -T bd sh -c \
  'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers oposiciones' \
  | gzip > /copias/oposiciones-$(date +%F).sql.gz

# Restaurar (con el backend parado)
docker compose -f docker-compose.yml stop backend
gunzip -c /copias/oposiciones-AAAA-MM-DD.sql.gz | docker compose -f docker-compose.yml exec -T bd sh -c \
  'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" oposiciones'
docker compose -f docker-compose.yml start backend
```

Guarda copias fuera del servidor, cifradas: contienen datos personales. Bórralas pasado el
plazo que fije la política de privacidad y **prueba a restaurar** de vez en cuando.

## 6. Vigilancia

| Qué | Cómo |
|---|---|
| Estado | `docker compose -f docker-compose.yml ps`: el backend pasa a `unhealthy` si `/actuator/health/readiness` deja de responder `UP` (incluye la base de datos) |
| Registro | `docker compose -f docker-compose.yml logs backend`. En producción, JSON en formato ECS (una línea por evento, con identificador de petición): se puede enviar tal cual a Elastic, Loki, etc. |
| Métricas | `/actuator/**` no se publica en Nginx. Con `prod` solo existen `health` e `info`; las demás exigen ser administrador |
| Disco | Volumen `opo_datos-bd` y la carpeta de copias |

Avisos que conviene vigilar en el registro: `ERROR`, `version-obsoleta` en ráfagas, 429 en
ráfagas (scraping) y `Sondeo de Telegram` o `setWebhook` con fallos (Telegram caído o token
revocado).

## 7. Tareas programadas

| Tarea | Cuándo | Qué hace | Configuración |
|---|---|---|---|
| Dificultad | 03:30 hora de Madrid | Reclasifica las preguntas con 30 respuestas o más | `opo.dificultad.*` |
| Conservación | 04:15 UTC | Borra tokens caducados de más de 30 días, pasa a ABANDONADO los exámenes empezados y nunca corregidos de más de 30 días y borra la IP de la auditoría de más de 365 días | `OPO_RETENCION_TOKENS_DIAS`, `OPO_RETENCION_INTENTOS_DIAS`, `OPO_RETENCION_IP_AUDITORIA_DIAS` |

Las dos son idempotentes. Con una sola instancia del backend no hace falta coordinarlas; con
varias, se ejecutarían en cada una (habría que añadir un bloqueo distribuido).

## 8. Límites de peticiones

Están en memoria del backend, por IP sin sesión y por usuario con sesión. Si hay que ajustarlos
se usan variables de entorno, por ejemplo `OPO_LIMITES_CONTACTOS=10` o
`OPO_LIMITES_EXAMENESANONIMO=20` (lista completa en `PropiedadesLimites.java`). Al superarlos,
la API responde 429 con `Retry-After`.

## 9. Trabajo habitual de la administración

Desde `/admin` (el panel marca lo pendiente):

- **Revisión:** preguntas con 3 reportes o más. Se descartan los reportes, se corrige la
  pregunta o se retira.
- **Empresas:** verificar, rechazar con motivo o suspender.
- **Derechos de autor:** aceptar (la pregunta se retira) o rechazar con motivo. Al solicitante
  se le contesta por email, fuera de la aplicación.
- **Contacto:** leer los mensajes, responder por email si lo dejaron y marcarlos como atendidos.
- **Normas:** cuando una ley cambia, «Registrar modificación» pone en revisión las preguntas que
  la citan. El autor la corrige, confirma que sigue vigente o la marca como **obsoleta** (deja de
  salir fuera de su examen oficial, donde sale con un aviso).
- **Contenido oficial:** oposiciones, temario, convocatorias (con sus datos y enlaces, que se ven
  en la ficha pública), categorías, exámenes oficiales y enlaces de interés del pie.

## 10. Secretos e incidentes

| Situación | Qué hacer |
|---|---|
| Se ha filtrado el token del bot | En @BotFather, `/revoke` y nuevo token; cámbialo en `.env` y `up -d` |
| Se ha filtrado `OPO_JWT_SECRETO` | Cámbialo y reinicia el backend: los tokens de acceso firmados con la clave anterior dejan de valer (duran 15 minutos). Las sesiones se renuevan con su token de refresco, que no depende de esa clave |
| Hay que echar a un usuario | No hay pantalla para ello: en la base de datos, `UPDATE usuario SET estado_id = 2 WHERE nick = '…'` (SUSPENDIDO). Ya no puede entrar ni renovar la sesión; el token de acceso que tenga caduca en 15 minutos como mucho |
| Petición de un usuario sobre sus datos (RGPD) | Lo hace él mismo en «Mi cuenta»: descargar sus datos y borrar la cuenta (se anonimiza). La conservación de las copias de seguridad debe constar en la política |
| Filtración de datos personales | Notificar a la AEPD en 72 horas si procede (art. 33 RGPD) y documentarlo |

Los textos legales (`/privacidad`, `/terminos`) son un **borrador pendiente de revisión
jurídica**: hay que completarlos con el responsable del tratamiento y sus datos de contacto antes
de abrir la aplicación al público.

## 11. Comprobaciones antes de abrir

```bash
./mvnw verify                       # backend: pruebas con MySQL real y cobertura (Docker)
cd frontend && npm test && npm run build
docker compose up -d && npm run e2e # extremo a extremo contra la pila de desarrollo
```

Las pruebas de extremo a extremo (`frontend/e2e`, Playwright) recorren la práctica y los
exámenes sin cuenta, el catálogo de oposiciones, el pie, un examen de un opositor, la empresa,
el contacto con su bandeja, los enlaces de interés, el permiso de administración y la vista de
móvil. Se ejecutan contra la pila de desarrollo porque usan los usuarios de prueba (perfil
`dev`); en local con Edge y en CI con Chromium.
