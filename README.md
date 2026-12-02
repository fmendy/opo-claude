# Aplicación de preparación de oposiciones

Web para preparar oposiciones de la Administración General del Estado: banco de preguntas verificadas contra el BOE,
exámenes oficiales y simulacros, repetición espaciada y estadísticas, con espacio para que las academias trabajen con
sus alumnos. Monorepo con el backend (API REST, Spring Boot) y el frontend (React, PWA). El plan completo está en
[`docs/plan-de-desarrollo.pdf`](docs/plan-de-desarrollo.pdf).

## Qué hace

| Quién | Qué puede hacer |
|---|---|
| Cualquier visitante | Consultar el catálogo de oposiciones (convocatorias, temario, programa oficial), practicar preguntas al azar, hacer exámenes oficiales y simulacros públicos (se corrigen sin guardar nada), descargarlos en PDF con soluciones y ver los avisos generales |
| Opositor (entra con Telegram) | Empezar con unos primeros pasos guiados y ver cada día en el inicio qué le toca hacer; elegir las oposiciones que prepara, ver si su plazo de solicitud está abierto y seguir un plan de estudio semanal hasta la fecha del examen (con la cobertura de cada tema y exportable al calendario), con avisos opcionales por Telegram; practicar y repasar desde el bot de Telegram (cuenta igual que en la web), con una pregunta al día a la hora que elija y un resumen semanal; practicar con filtros por oposición, tema o categoría; repaso con repetición espaciada (también de las preguntas que más le cuestan); marcadores y notas; practicar por norma y artículo, en bloques con resumen o solo preguntas nuevas, y guardar sus filtros; tope diario del repaso; cuaderno de errores con el motivo de cada fallo; exámenes con sus falladas, dudosas o temas flojos; temporizador y horas de estudio; marcar las respuestas de las que duda y saber si le compensa arriesgar con la penalización del examen; exámenes en modo estudio o simulacro con tiempo y guardado automático, simulacros con la estructura de un ejercicio oficial y comparación con su nota mínima publicada; estadísticas, racha y medallas; crear e importar sus preguntas; reportar errores; unirse a los grupos de una academia; descargar sus datos (con una página que los muestra de forma clara) o borrarlos |
| Empresa (academia verificada) | Gestores, grupos e invitaciones; preguntas, categorías y plantillas propias; exámenes asignados a un grupo con plazo; estadísticas del grupo limitadas a sus preguntas; ranking opcional |
| Administración | Moderación, contenido oficial (oposiciones, temario, convocatorias, normas, exámenes), paquetes de contenido, empresas, retiradas por derechos de autor, contacto, enlaces del pie, dificultad, suspensión de cuentas y avisos generales |

El detalle de cada pantalla está en la [guía de usuario](docs/guia-usuario.md).

```
backend/    API REST · Java 25 · Spring Boot 4.1 · MySQL 8.4 · Flyway · Envers
frontend/   React 19 · TypeScript · Vite · Tailwind 4 · TanStack Query · PWA
frontend/e2e/                pruebas de extremo a extremo (Playwright)
docs/                        plan, decisiones, instalación, operación, desarrollo, pruebas y guía de usuario
carga/                       prueba de carga
herramientas/contenido/      generación y verificación del contenido inicial contra el BOE
docker-compose.yml           despliegue base (tipo producción)
docker-compose.override.yml  añadidos de desarrollo (se aplica solo en local)
.github/workflows/           integración continua y análisis semanal de dependencias
```

## Documentación

| Documento | Para quién | Contenido |
|---|---|---|
| [Decisiones respecto al plan](docs/decisiones.md) | Quien programa o revisa | Cada desvío deliberado del plan, por área, con su motivo |
| [Guía de instalación](docs/guia-instalacion.md) | Quien instala | Local, preproducción y producción paso a paso, HTTPS, primer administrador, lista de comprobación |
| [Manual de operación](docs/manual-operacion.md) | Quien mantiene el servidor | Actualizar, copias de seguridad, vigilancia, tareas nocturnas, límites, secretos e incidentes |
| [Guía de desarrollo](docs/guia-desarrollo.md) | Quien programa | Arquitectura, reglas, cómo añadir una funcionalidad, pruebas, flujo de trabajo, trampas conocidas |
| [Informe de pruebas](docs/informe-pruebas.md) | Quien decide la puesta en marcha | Pruebas de integración, unitarias, extremo a extremo, seguridad y carga, con resultados y lagunas |
| [Guía de usuario](docs/guia-usuario.md) | Usuarios | Cada papel con capturas; también en PDF en el pie de la web (`frontend/public/guia-usuario.pdf`) |

La guía de usuario y sus capturas se generan con `npm run guia` (en `frontend/`, con la pila de
desarrollo arrancada); no se editan a mano.

## Arrancar en local

Requisitos: Docker. Para trabajar fuera de Docker: JDK 25+ y Node 26+.

```bash
cp .env.example .env        # y cambia las contraseñas y la clave JWT
docker compose up --build
```

| Servicio | URL |
|---|---|
| Web con recarga en caliente (Vite) | http://localhost:5173 |
| Web servida por Nginx (como en producción) | http://localhost:8000 |
| API y Swagger UI | http://localhost:8080/swagger-ui.html |
| Adminer (BD) | http://localhost:8081 (servidor `bd`) |
| MySQL desde el host (IDE) | `localhost:3307` (cambia con `OPO_PUERTO_BD`) |

**Entrar en local:** en `/entrar`, con Telegram (necesita `OPO_TELEGRAM_TOKEN` y `OPO_TELEGRAM_MODO=POLLING` en
`.env`) o con el *acceso de desarrollo*, que crea el usuario con el rol que elijas. Este último solo existe con el perfil
`dev`; en producción la ruta no existe (404). En producción el bot usa webhook: define `OPO_TELEGRAM_MODO=WEBHOOK`,
`OPO_TELEGRAM_URL_WEBHOOK` (HTTPS público) y `OPO_TELEGRAM_SECRETO_WEBHOOK`.

**Contenido inicial** (perfil `dev`, o `OPO_DATOS_DEMO=true` en preproducción y producción): al arrancar se carga, si
falta, el contenido de `backend/src/main/resources/demo/datos-demostracion.json`:

- Seis oposiciones con su temario y convocatorias: los cinco cuerpos generales del INAP (Auxiliar, Administrativo,
  Gestión, TAI y GSI; convocatorias de 2025 y 2026, de ingreso libre y de promoción interna) y el Cuerpo Técnico de
  Hacienda (convocatoria de la AEAT de 2025).
- Un banco de preguntas en el que cada pregunta con fundamento legal cita literalmente el artículo vigente que la
  respalda (comprobado contra la API de datos abiertos del BOE) y enlaza a él; los ejercicios oficiales celebrados en
  2026 con su plantilla definitiva, y plantillas públicas de simulacro.

Las cifras están en el [informe de pruebas](docs/informe-pruebas.md#9-contenido-inicial); cómo se genera y verifica,
en [`herramientas/contenido`](herramientas/contenido/README.md). Cada pregunta, tema y convocatoria lleva una **clave
estable** (`INAP-0001`, `ADVO-iii-03-012`, `ADVOLI#17`…): si su entrada cambia en el fichero, el siguiente arranque
pone al día ese mismo elemento (con su historial) en lugar de crear otro, y si no cambia se respetan las ediciones
hechas en la aplicación. Los usuarios de prueba (`demo-admin`, `demo-empresa`, `demo-opositor`) solo se crean si
además existe el acceso de desarrollo.

**Paquetes de contenido** (`/admin/paquetes`): ese fichero es un *paquete de contenido*, y la administración puede
subir otros sin desplegar. La vista previa muestra qué crearía y qué cambiaría (pregunta a pregunta y campo a campo)
sin tocar nada; después se aplica en segundo plano o se descarta. La exportación genera un paquete con el contenido
institucional actual. Formato y reglas en `es.oposiciones.paquete.FormatoPaquete`.

**Administrador:** los administradores solo se crean desde el backend. Con `OPO_ADMIN_NICK=admin` en `.env`,
al arrancar se crea (si no existe) y el registro del backend muestra un enlace de acceso de un solo uso
que caduca en 10 minutos: `docker compose logs backend | grep "Enlace de acceso"`.

### Backend sin Docker

```bash
docker compose up -d bd     # solo la base de datos
cd backend && ./mvnw spring-boot:run       # perfil dev por defecto
./mvnw verify               # pruebas con MySQL real (Testcontainers) + cobertura ≥ 80 % en servicios
```

### Frontend sin Docker

```bash
cd frontend && npm ci
npm run dev          # http://localhost:5173, con proxy de /api a localhost:8080
npm test             # Vitest
npm run typecheck && npm run lint
npm run api:generar  # regenera src/api/esquema.d.ts desde el contrato OpenAPI
npm run e2e          # Playwright (con la pila arrancada), incluida la accesibilidad con axe
```

El contrato OpenAPI lo exporta una prueba del backend (`ContratoOpenApiTest`) a `backend/target/openapi/openapi.json`;
tras cambiar la API, ejecuta `./mvnw test` y luego `npm run api:generar`. La CI falla si el cliente tipado no está al día.

## Convenciones

Todo en español (código, tablas, Javadoc, mensajes, interfaz), con los nombres técnicos sin tildes ni eñe (`anio`).
Las reglas de arquitectura, base de datos, auditoría y API, y cómo añadir una funcionalidad, están en la
[guía de desarrollo](docs/guia-desarrollo.md). Cualquier desvío del plan se anota en
[decisiones](docs/decisiones.md).

## Estado

Las seis fases del plan (0–5) están terminadas y fusionadas en `main` (el historial por bloques está en git), junto
con las mejoras posteriores: catálogo de oposiciones, enlaces de interés, contacto, paquetes de contenido, las
convocatorias de 2025 y 2026 del INAP con su programa oficial, los ejercicios oficiales de 2026, la puntuación por
sección, las imágenes en los enunciados, la suspensión de cuentas, los avisos generales programados desde la
administración, «mis oposiciones», el plan de estudio, el simulacro como el oficial, la nota mínima de los ejercicios, los plazos de
solicitud con fechas, los avisos programados por Telegram, el repaso de las que más cuestan, el visor de los datos
exportados, la marca «Dudo» con su calibración, la cobertura del temario y el calendario (.ics) del plazo y del plan, Node 26, la práctica desde el bot de Telegram (con la pregunta del día y el resumen semanal) y las mejoras para el estudio intensivo: tope del repaso, bloques, preguntas nuevas, norma y artículo, examen con mis fallos, cuaderno de errores y horas de estudio, y una revisión de la usabilidad: tarjeta «Hoy», navegación agrupada, primeros pasos y filtros guardados (versión 0.15.0), dependencias actualizadas (versión 0.16.0) y Java 25 (versión 0.17.0). La integración continua
(`.github/workflows/ci.yml`) compila y ejecuta las pruebas del backend con MySQL real (cobertura mínima del 80 % en
servicios), las del frontend y las de extremo a extremo con Playwright sobre la pila de Docker, y construye las
imágenes; `dependencias.yml` revisa cada semana las vulnerabilidades conocidas de las dependencias.

De momento la aplicación se usa solo en local. Los textos legales (`/privacidad`, `/terminos`) están aprobados por el
propietario. Pendiente si se publica en un servidor, porque depende del propietario y no del código:

- Fijar el tamaño esperado (usuarios, preguntas) y repetir la prueba de carga en un servidor parecido al de
  producción (`carga/README.md`).
- Regenerar el token del bot de Telegram (`/revoke` en @BotFather) y configurar el webhook en el servidor.
- Desplegar siguiendo el [manual de operación](docs/manual-operacion.md) (HTTPS, IP real tras el proxy, copias de
  seguridad).
- Crear el secreto `NVD_API_KEY` en GitHub para que el análisis semanal de dependencias de Java sea rápido.
- Opcional: avisos de `npm audit` en dependencias de compilación del PWA (`workbox-build`); no afectan a lo que se
  despliega y su arreglo automático rebaja `vite-plugin-pwa`.
