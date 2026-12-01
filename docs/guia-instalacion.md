# Guía de instalación

Cómo poner en marcha la aplicación en tres entornos:

| Entorno | Para qué | Perfil | Datos | Acceso |
|---|---|---|---|---|
| **Local** | Desarrollar y probar en tu equipo | `dev` | Demostración (se cargan solos) | Botones de usuarios de prueba, sin Telegram |
| **Preproducción** | Probar una versión antes de publicarla, con la configuración de producción | `prod` | Contenido inicial (`OPO_DATOS_DEMO=true`), sin datos personales | Telegram con un bot propio de pruebas |
| **Producción** | Servicio real | `prod` | Contenido inicial (`OPO_DATOS_DEMO=true`, opcional) y lo que cargue la administración | Telegram |

Cómo mantener la aplicación una vez instalada (actualizaciones, copias, vigilancia, incidentes)
está en el [manual de operación](manual-operacion.md).

## 1. Piezas

```
                 ┌────────────── servidor ──────────────────────────────┐
navegador ─HTTPS→│ proxy TLS ─HTTP→ frontend (Nginx) ─/api/→ backend ─→ bd │
                 │ (Caddy…)         web + cabeceras     Spring Boot  MySQL │
                 └──────────────────────────────────────────────────────┘
Telegram ─HTTPS→ proxy TLS → … → backend  (/api/v1/telegram/webhook)
```

- `docker-compose.yml`: los tres contenedores de producción (`bd`, `backend`, `frontend`). Solo
  `frontend` publica un puerto (`OPO_PUERTO_WEB`).
- `docker-compose.override.yml`: añadidos de desarrollo. Docker Compose lo aplica solo cuando no
  se indica `-f`, así que en local basta `docker compose up` y en preproducción y producción
  **siempre** se usa `docker compose -f docker-compose.yml`.
- `.env`: variables y secretos de cada instalación (no se sube al repositorio; plantilla en
  `.env.example`).

## 2. Local

### Requisitos

| Sistema | Instala |
|---|---|
| Windows 10/11 | [Docker Desktop](https://www.docker.com/products/docker-desktop/) con WSL 2 y Git for Windows |
| macOS | Docker Desktop (o OrbStack) y Git |
| Linux | Docker Engine con el plugin `compose` y Git |

Para trabajar fuera de Docker hacen falta además **JDK 21** y **Node 26**. Reserva unos 6 GB de
RAM para Docker: MySQL, el backend, Vite y las pruebas con Testcontainers.

### Arranque completo con Docker

```bash
git clone https://github.com/fmendy/opo-claude.git && cd opo-claude
cp .env.example .env            # en local valen los valores de ejemplo
docker compose up --build       # la primera vez tarda unos minutos
```

Cuando el backend escriba `Started` (alrededor de un minuto; la primera vez carga los datos de
demostración):

| Qué | Dirección |
|---|---|
| Web con recarga en caliente (Vite) | http://localhost:5173 |
| Web servida por Nginx, como en producción | http://localhost:8000 |
| API y Swagger UI | http://localhost:8080/swagger-ui.html |
| Adminer (base de datos; servidor `bd`, usuario `root`) | http://localhost:8081 |
| MySQL desde el IDE | `localhost:3307` (cámbialo con `OPO_PUERTO_BD`) |

**Entrar:** en http://localhost:5173/entrar, los botones *Entrar como administrador / empresa /
opositor* (usuarios `demo-admin`, `demo-empresa` con la academia verificada «Academia Demo» y
`demo-opositor`) o el formulario del acceso de desarrollo, con cualquier nick y rol. Solo existen
con Vite y el perfil `dev`. La primera vez se acepta la política de privacidad.

**Telegram en local (opcional):** crea un bot de pruebas con @BotFather y pon en `.env`
`OPO_TELEGRAM_TOKEN`, `OPO_TELEGRAM_BOT` y `OPO_TELEGRAM_MODO=POLLING` (no necesita URL pública).
No uses el bot de producción: un bot solo admite un modo a la vez.

### Backend o frontend fuera de Docker

```bash
docker compose up -d bd                   # solo MySQL (puerto 3307)
cd backend && ./mvnw spring-boot:run      # perfil dev; en Windows, mvnw.cmd
cd frontend && npm ci && npm run dev      # http://localhost:5173 con proxy de /api a :8080
```

### Comprobar la instalación

```bash
cd backend && ./mvnw verify               # ~5 min; necesita Docker (Testcontainers)
cd frontend && npm test && npm run typecheck && npm run lint
cd frontend && npm run e2e                # con la pila arrancada
```

### Problemas habituales en local

| Síntoma | Causa y solución |
|---|---|
| `Cannot connect to the Docker daemon` o la web no responde tras suspender el equipo | Docker Desktop se para al suspender: ábrelo de nuevo y `docker compose up -d` |
| Puerto ocupado (3307, 5173, 8080…) | Otro servicio lo usa: cambia `OPO_PUERTO_BD` u `OPO_PUERTO_WEB`, o para el otro servicio |
| Los cambios en el frontend no se ven (Windows, macOS) | Docker no avisa de los cambios: el override ya activa el sondeo (`OPO_VITE_SONDEO`); si persiste, `docker compose restart frontend-dev` |
| Cambios en el backend no se ven | La imagen se compila al arrancar: `docker compose up -d --build backend` |
| 429 al entrar varias veces seguidas | El acceso está limitado a 10 peticiones por minuto por IP: espera un minuto |
| El contrato de la API no coincide (CI rojo) | `./mvnw test` y después `npm run api:generar` |

> Si tienes otro proyecto de Docker Compose llamado `oposiciones`, no hay conflicto: este se
> llama `opo` y su base de datos escucha en el 3307.

## 3. Preproducción

Es una copia de producción para probar una versión antes de publicarla: mismas imágenes y mismo
perfil (`prod`), en otro dominio y con su propia base de datos.

**No uses el perfil `dev` en un servidor accesible desde Internet:** permite entrar con cualquier
usuario sin contraseña.

### En un servidor propio o en el de producción

Si comparte servidor con producción, usa otro nombre de proyecto (`-p opo-pre`), otro `.env`
y otro puerto. Así los contenedores y el volumen de datos quedan separados:

```bash
git clone https://github.com/fmendy/opo-claude.git opo-pre && cd opo-pre
git checkout <rama o etiqueta que se quiere probar>
cp .env.example .env.pre && chmod 600 .env.pre
```

`.env.pre`, además de lo descrito para producción (apartado 4.2):

```bash
OPO_URL_FRONTEND=https://pre.tu-dominio
OPO_PUERTO_WEB=8100                       # distinto del de producción
OPO_DATOS_DEMO=true                       # contenido inicial, sin datos personales ni usuarios de prueba
OPO_TELEGRAM_BOT=tu_bot_pre_bot           # un bot distinto del de producción
OPO_TELEGRAM_TOKEN=...
OPO_TELEGRAM_MODO=WEBHOOK
OPO_TELEGRAM_URL_WEBHOOK=https://pre.tu-dominio/api/v1/telegram/webhook
OPO_TELEGRAM_SECRETO_WEBHOOK=...          # openssl rand -hex 32
OPO_ADMIN_NICK=admin-pre                  # solo el primer arranque
```

```bash
docker compose -p opo-pre --env-file .env.pre -f docker-compose.yml up -d --build
docker compose -p opo-pre --env-file .env.pre -f docker-compose.yml logs backend | grep -i "administrador"
```

Recomendaciones:

- **No copies datos de producción** a preproducción: son datos personales. Para probar con más
  contenido, exporta preguntas desde producción (Importar → Exportar) e impórtalas.
- **Ciérrala al público:** autenticación básica en el proxy y la cabecera
  `X-Robots-Tag: noindex` para que no la indexen los buscadores.
- Antes de publicar una versión: despliégala aquí primero (las migraciones nuevas se aplican al
  arrancar, igual que pasará en producción), repasa las pantallas cambiadas y pasa la lista del
  apartado 5.

## 4. Producción

### 4.1 Requisitos

- Servidor Linux con Docker Engine y `docker compose`. Orientativo para unos cientos de usuarios:
  2 vCPU, 4 GB de RAM y 20 GB de disco (cifras medidas en `carga/README.md`).
- Dominio con DNS apuntando al servidor y certificado TLS (Caddy o Traefik lo obtienen solos).
- Un bot de Telegram (@BotFather) para entrar.

### 4.2 Variables (`.env`)

```bash
cp .env.example .env && chmod 600 .env
openssl rand -base64 48      # OPO_JWT_SECRETO
openssl rand -base64 24      # OPO_BD_PASSWORD (y otra para OPO_BD_ROOT_PASSWORD)
openssl rand -hex 32         # OPO_TELEGRAM_SECRETO_WEBHOOK
```

| Variable | Obligatoria | Valor |
|---|---|---|
| `OPO_BD_PASSWORD`, `OPO_BD_ROOT_PASSWORD` | Sí | Aleatorias y distintas |
| `OPO_JWT_SECRETO` | Sí | 32 caracteres o más; sin ella el backend no arranca |
| `OPO_URL_FRONTEND` | Sí | `https://tu-dominio` |
| `OPO_PUERTO_WEB` | No (8000) | Puerto local al que apunta el proxy |
| `OPO_ADMIN_NICK` | Primer arranque | Nick del primer administrador; quitar después |
| `OPO_TELEGRAM_TOKEN`, `OPO_TELEGRAM_BOT` | Para entrar | Token y nombre del bot |
| `OPO_TELEGRAM_MODO` | Sí | `WEBHOOK` |
| `OPO_TELEGRAM_URL_WEBHOOK` | Sí | `https://tu-dominio/api/v1/telegram/webhook` |
| `OPO_TELEGRAM_SECRETO_WEBHOOK` | Sí | Hexadecimal aleatorio |
| `OPO_DATOS_DEMO` | No | `true` carga el contenido inicial: seis oposiciones con temario y convocatorias (las del INAP con las de 2025 y 2026, de ingreso libre y promoción interna), preguntas verificadas contra el BOE, los ejercicios oficiales de 2026 y plantillas de simulacro (cifras en el informe de pruebas). Solo crea lo que falte; no crea usuarios de prueba |
| `OPO_VERSION_POLITICA` | No | Fecha de la versión vigente de la política; subirla obliga a aceptarla de nuevo |
| `OPO_AVISOS_CRON_PLAZOS`, `OPO_AVISOS_CRON_PLAN`, `OPO_AVISOS_CRON_DIARIA`, `OPO_AVISOS_CRON_RESUMEN` | No | Cuándo se ejecutan los avisos programados por Telegram (por defecto, plazos a las 9:00 cada día, plan los lunes a las 8:00, pregunta del día cada 15 minutos y resumen los domingos a las 20:00; `-` los desactiva) |
| `OPO_RETENCION_*_DIAS`, `OPO_LIMITES_*` | No | Plazos de conservación y límites de peticiones (manual de operación) |

### 4.3 Proxy HTTPS

Ejemplo con Caddy (`/etc/caddy/Caddyfile`), que obtiene y renueva el certificado solo:

```
tu-dominio {
    encode gzip
    reverse_proxy 127.0.0.1:8000
}
```

Con un proxy delante, Nginx del frontend debe tomar la IP real del cliente; si no, todos
compartirían los límites de peticiones. En `frontend/nginx.conf`, dentro de `server`:

```nginx
set_real_ip_from 172.16.0.0/12;   # red de Docker o IP del proxy
real_ip_header X-Forwarded-For;
```

Publica el puerto del frontend solo en local (`127.0.0.1:8000:8080` en `docker-compose.yml`)
para que no se pueda entrar sin pasar por el proxy.

### 4.4 Arranque

```bash
git clone https://github.com/fmendy/opo-claude.git opo && cd opo
git checkout main                                   # o la etiqueta de la versión
# .env preparado (4.2) y proxy configurado (4.3)
docker compose -f docker-compose.yml up -d --build
docker compose -f docker-compose.yml ps             # bd, backend y frontend «healthy»
docker compose -f docker-compose.yml logs backend | grep -i "administrador"
```

1. Abre el enlace de un solo uso del registro (válido 10 minutos), acepta la política y entra en
   `/admin`.
2. Quita `OPO_ADMIN_NICK` de `.env` y aplica con `docker compose -f docker-compose.yml up -d`.
3. Comprueba «Entrar con Telegram» desde otro navegador: el bot responde y la web entra.
4. Carga el contenido: con `OPO_DATOS_DEMO=true` en el primer arranque se crean las seis
   oposiciones (cinco del INAP y el Cuerpo Técnico de Hacienda) con su temario, convocatorias,
   preguntas verificadas, exámenes oficiales y plantillas de simulacro. El resto se mantiene desde la
   administración (oposiciones, convocatorias, normas, categorías, enlaces de interés y exámenes
   oficiales) y con el editor o las importaciones (preguntas).
5. Programa las copias de seguridad (manual de operación, apartado 2).

## 5. Lista de comprobación antes de publicar

- [ ] `https://tu-dominio` carga con candado y sin avisos; `http://` redirige a `https://`.
- [ ] `https://tu-dominio/api/v1/auth/desarrollo/enlace` responde 404 (no hay acceso de desarrollo).
- [ ] `https://tu-dominio/v3/api-docs` y `/actuator/metrics` no responden.
- [ ] Entrar con Telegram funciona y el primer administrador puede abrir `/admin`.
- [ ] Contacto: un mensaje de prueba llega a `/admin/contacto`.
- [ ] Un PDF de examen se descarga y la guía de usuario del pie se abre.
- [ ] La copia de seguridad nocturna se genera y se ha probado a restaurarla.
- [ ] `OPO_ADMIN_NICK` vacío y `.env` con permisos `600`.
- [ ] Textos legales revisados y versión de la política (`OPO_VERSION_POLITICA`) al día.
