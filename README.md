# Aplicación de preparación de oposiciones

Monorepo con el backend (API REST, Spring Boot) y el frontend (React, PWA). El plan completo está en
[`docs/plan-de-desarrollo.pdf`](docs/plan-de-desarrollo.pdf).

```
backend/    API REST · Java 21 · Spring Boot 4.1 · MySQL 8.4 · Flyway · Envers
frontend/   React 19 · TypeScript · Vite · Tailwind 4 · TanStack Query · PWA
frontend/e2e/                pruebas de extremo a extremo (Playwright)
docs/                        plan, instalación, operación, desarrollo, pruebas y guía de usuario
carga/                       prueba de carga
docker-compose.yml           despliegue base (tipo producción)
docker-compose.override.yml  añadidos de desarrollo (se aplica solo en local)
.github/workflows/ci.yml     integración continua
```

## Documentación

| Documento | Para quién | Contenido |
|---|---|---|
| [Guía de instalación](docs/guia-instalacion.md) | Quien instala | Local, preproducción y producción paso a paso, HTTPS, primer administrador, lista de comprobación |
| [Manual de operación](docs/manual-operacion.md) | Quien mantiene el servidor | Actualizar, copias de seguridad, vigilancia, tareas nocturnas, límites, secretos e incidentes |
| [Guía de desarrollo](docs/guia-desarrollo.md) | Quien programa | Arquitectura, reglas, cómo añadir una funcionalidad, pruebas, flujo de trabajo, trampas conocidas |
| [Informe de pruebas](docs/informe-pruebas.md) | Quien decide la puesta en marcha | Pruebas de integración, unitarias, extremo a extremo, seguridad y carga, con resultados y lagunas |
| [Guía de usuario](docs/guia-usuario.md) | Usuarios | Cada papel con capturas; también en PDF en el pie de la web (`frontend/public/guia-usuario.pdf`) |

La guía de usuario y sus capturas se generan con `npm run guia` (en `frontend/`, con la pila de
desarrollo arrancada); no se editan a mano.

## Arrancar en local

Requisitos: Docker. Para trabajar fuera de Docker: JDK 21+ y Node 24+.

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
| Mailpit (correo de pruebas) | http://localhost:8025 |

**Entrar en local:** en `/entrar`, con Telegram (necesita `OPO_TELEGRAM_TOKEN` y `OPO_TELEGRAM_MODO=POLLING` en
`.env`) o con el *acceso de desarrollo*, que crea el usuario con el rol que elijas. Este último solo existe con el perfil
`dev`; en producción la ruta no existe (404). En producción el bot usa webhook: define `OPO_TELEGRAM_MODO=WEBHOOK`,
`OPO_TELEGRAM_URL_WEBHOOK` (HTTPS público) y `OPO_TELEGRAM_SECRETO_WEBHOOK`.

**Contenido inicial (perfil `dev`, o `OPO_DATOS_DEMO=true` en preproducción y producción):** al arrancar se
cargan, si faltan:

- Cinco oposiciones de la Administración General del Estado (Auxiliar C2, Administrativo C1, Gestión A2, Técnicos
  Auxiliares de Informática C1 y Gestión de Sistemas e Informática A2) con su temario oficial (224 temas, con la
  redacción del programa de 2026) y cuatro convocatorias cada una: las de ingreso libre y promoción interna de 2025
  (BOE-A-2025-26262, con las plantillas definitivas, los aprobados y las puntuaciones mínimas publicados) y las de
  2026 (BOE-A-2026-24839), cada una con su temario; las de promoción interna muestran además su programa oficial tal
  como se publica. Trece ejercicios del INAP con la plantilla definitiva, celebrados el 23 de mayo de 2026 (ingreso
  libre y promoción interna de los cinco cuerpos; de Gestión y GSI, el primer ejercicio) y en el llamamiento
  extraordinario del 24 de julio de 2026 (Administrativo, TAI y Gestión).
- El **Cuerpo Técnico de Hacienda** (A2) con su programa completo (87 temas en cuatro bloques), la convocatoria de la
  AEAT de 2025 (BOE-A-2025-27149: 446 plazas de acceso libre) y los dos primeros ejercicios de 11 de abril de 2026,
  con la plantilla definitiva: turno libre (96 preguntas válidas) y promoción interna, acceso R (98).
- 63 normas, 17 categorías y 3 280 preguntas en el banco: 2 350 propias del Cuerpo General Administrativo (los 45
  temas del programa de 2026, verificadas contra el texto vigente de cada norma; las de ofimática, sobre Windows 11 y
  Microsoft 365, llevan una explicación), 176 de las demás oposiciones del INAP y 754 del Cuerpo Técnico de
  Hacienda (238 de Derecho civil, 111 de Derecho mercantil, 85 de Derecho constitucional y administrativo, 212 de
  Derecho tributario —Ley General Tributaria, IRPF, IVA, Sociedades, Transmisiones, Sucesiones, Patrimonio, Ley
  General Presupuestaria y tasas—, 90 de Economía y 18 de Contabilidad y matemática financiera; otras dos coinciden con preguntas del INAP y se
  comparten). Cada pregunta con fundamento legal cita literalmente el artículo vigente que la
  respalda (comprobado contra el texto consolidado de la API de datos abiertos del BOE) y enlaza a él.
- Veintiuna plantillas públicas de simulacro que sortean preguntas en cada intento (por ejemplo, el primer ejercicio
  del Cuerpo Técnico de Hacienda con 100 preguntas, la primera parte del ejercicio del Administrativo con 70, un test por
  cada bloque del programa del Administrativo, simulacros de promoción interna de 2026 del Auxiliar y del
  Administrativo, o tests de Constitución, Derecho administrativo y empleo público).

Los usuarios de prueba (`demo-admin`…) solo se crean si además existe el acceso de desarrollo. Fuente:
`backend/src/main/resources/demo/datos-demostracion.json`.

Cada pregunta del fichero lleva una **clave estable** (`INAP-0001`, `CTH-irpf-01-007`, `ADVO-iii-03-012`…) que no
depende de su texto. Al arrancar, el cargador busca cada pregunta por su clave (tabla `clave_contenido`): si su
entrada ha cambiado desde la última carga, modifica esa misma pregunta con el servicio normal (versión nueva si cambia
el contenido, metadatos si no; queda auditado) en lugar de crear otra, y si no ha cambiado no la toca. Las preguntas
cargadas antes de existir las claves se adoptan por su contenido; las eliminadas o retiradas por moderación no se
modifican. Así, una corrección del fichero llega a una instalación existente con solo desplegar y reiniciar. Los
exámenes y las plantillas se siguen creando una sola vez (por título), pero las correcciones de las preguntas de un
examen sí se aplican. Los temas y las convocatorias también tienen clave (`ADVOLI#17`, `ADVOLI|Ingreso libre.
Convocatoria 2026`): si su entrada cambia en el fichero se ponen al día (texto del tema; datos, enlaces y temario de la
convocatoria) y, si no cambia, se respetan las ediciones hechas en la aplicación.

**Paquetes de contenido** (`/admin/paquetes`): ese fichero es un *paquete de contenido*, y la administración puede
subir otros sin desplegar. Al subirlo se analiza y se muestra qué crearía y qué cambiaría (pregunta a pregunta y campo
a campo, con los errores de cada elemento) sin modificar nada; después se aplica en segundo plano o se descarta, y
queda en el historial. Lo aplicado lo crea el usuario sistema, con el paquete y el administrador en el motivo de
auditoría. La exportación genera un paquete con el contenido institucional actual (todo o una oposición, con las
correcciones hechas en la aplicación); importarlo en la misma instalación no cambia nada. El formato y las reglas están
en `es.oposiciones.paquete.FormatoPaquete`; los scripts de `herramientas/contenido` generan paquetes desde fuentes
oficiales.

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
```

El contrato OpenAPI lo exporta una prueba del backend (`ContratoOpenApiTest`) a `backend/target/openapi/openapi.json`;
tras cambiar la API, ejecuta `./mvnw test` y luego `npm run api:generar`. La CI falla si el cliente tipado no está al día.

## Convenciones

- Clases, campos, tablas y columnas en español, sin tildes ni eñe (`anio`). Javadoc en español en toda clase pública.
- Tablas en singular y `snake_case`; catálogos `cat_*`; PK `id` BIGINT; FK `<tabla>_id`.
- Cada script Flyway lleva `COMMENT` en tabla y columnas. **Nunca se modifica una migración ya aplicada en un
  entorno compartido**: se añade una nueva.
- Capas controlador → servicio → repositorio; las entidades nunca salen por la API (DTO + MapStruct).
- Errores en `application/problem+json` (RFC 9457) con una propiedad `codigo` estable.
- Fechas en UTC (JVM, JDBC y MySQL); el frontend las muestra en la zona del usuario.
- Paginación `?pagina=&tamano=&orden=campo,asc`.
- En los DTO de entrada, los campos opcionales usan tipos envoltorio (`Boolean`, `Integer`), nunca primitivos:
  Jackson 3 rechaza por defecto una petición a la que le falta un campo primitivo.

### Auditoría: cómo añadir una entidad nueva

1. Extiende `EntidadAuditable` (rellena `creado_por`, `fecha_creacion`, `modificado_por`, `fecha_modificacion`, `version`) y anótala con `@Audited`.
2. En la misma migración crea la tabla espejo `<tabla>_aud` (`id`, `revision_id`, `tipo_revision` y las columnas auditadas, sin `version`).
3. Si la migración siembra datos, inserta también sus filas en `<tabla>_aud` con `revision_id = 1` (carga inicial); si no, Envers no podrá reconstruir revisiones antiguas que las referencien.
4. Para consultarla en `/api/v1/admin/auditoria/{entidad}/{id}`, publica un bean `RegistroAuditable` (ver `ConfiguracionAuditoriaOposicion`).
5. Para fijar el origen del cambio fuera de una petición web (importaciones, bot): `ContextoAuditoria.ejecutar(OrigenCambio.IMPORTACION, motivo, () -> ...)`.

## Decisiones respecto al plan

| Tema | Plan | Decisión | Motivo |
|---|---|---|---|
| Spring Boot | 3.x | 4.1 | La rama 3.5 perdió el soporte gratuito en junio de 2026 |
| Repositorios | varios | monorepo | Un solo `docker compose up` y CI; 2 desarrolladores |
| JWT | JWT + refresco | Spring Security OAuth2 Resource Server (HS256, Nimbus) | Sin librerías JWT adicionales |
| Tokens de BD | auditoría en todas las tablas | `token_acceso` y `token_refresco` sin historial Envers | Tablas técnicas de vida corta; no aportan trazabilidad útil |
| `usuario` | auditado | `hash_password` y `ultimo_acceso` sin historial | No guardar historial de credenciales ni una revisión por acceso |
| Tipografías | — | Autoalojadas (`@fontsource`) | Cargar Google Fonts envía la IP del usuario a un tercero (RGPD) |
| openapi-typescript | — | Se ejecuta con `npx` en versión fijada | Necesita TypeScript 5 y el proyecto usa TypeScript 7 |
| Contenido de usuario | Markdown saneado con OWASP Sanitizer | Se rechaza cualquier etiqueta HTML (`TextoSeguro`) y el frontend pinta Markdown sin HTML | Sanear escaparía `<` y `&` y estropearía textos como "a < b"; la protección XSS es la misma |
| Catálogos de pregunta | entidades `cat_*` | Estado, tipo, visibilidad, origen y dificultad son enums con el id de su tabla (`ValorFijo`) | El código los interpreta y no se editan; las tablas y FK se mantienen |
| `respuesta_usuario` | auditoría en todas las tablas | Sin Envers ni columnas de auditoría; `usuario_id` admite NULL | Registro de solo inserción y gran volumen; quién y cuándo ya son `usuario_id` y `fecha`; NULL permite romper el vínculo al anonimizar (RGPD) |
| `tema.orden` | — | Columna añadida | Orden de presentación del temario base; la numeración oficial sigue en `convocatoria_tema` |
| Mapa de fortalezas y debilidades | Radar de categorías (ECharts) | Barras horizontales de peor a mejor, con la media de usuarios marcada y las cifras en texto | Un radar no se lee bien con muchas categorías ni en el móvil, y su área depende del orden de los ejes; ECharts se usa para la evolución |
| Media de todos los usuarios | — | Solo se muestra con al menos 5 usuarios distintos (`opo.estadisticas.minimo-usuarios-media`) | Con pocos usuarios, la media revelaría el resultado de alguien concreto |
| `reporte_pregunta` | campos del §4 | Añadida `nota_resolucion`; `usuario_id` admite NULL | La nota explica la decisión al autor; NULL permite anonimizar sin perder el reporte (RGPD) |
| Resolver como «corregida» | se crea versión nueva | La versión se crea editando la pregunta (PUT normal) y la resolución exige que ya exista una posterior a las reportadas | Un único camino para editar contenido; la pantalla de revisión hace las dos cosas seguidas |
| Aviso al autor | aviso y Telegram | El autor ve sus reportes en `GET /preguntas/{id}/reportes`; se publican los eventos `PreguntaEnRevision` y `PreguntaModerada` para el aviso por Telegram | El módulo `telegram` aún no existe |
| Reglas extra de reporte | — | El autor no puede reportar sus preguntas y el motivo «Otro» exige comentario | Evitar reportes vacíos y que el autor esquive la moderación |
| Límites de peticiones | Bucket4j | En memoria (Caffeine), por IP sin sesión y por usuario con sesión; valores en `opo.limites.*` | Una sola instancia del backend; con varias, pasar los contadores a Redis sin cambiar las reglas |
| `X-Forwarded-For` en Nginx | — | Nginx envía `$remote_addr`, no `$proxy_add_x_forwarded_for` | Nginx es el borde: así el cliente no puede falsear su IP para saltarse los límites ni ensuciar la IP de la auditoría |
| `importacion_lote` | fichero e informe en el lote | El fichero va en `importacion_fichero` y el informe se genera desde `importacion_error`; nuevo catálogo `cat_estado_importacion` | El fichero (hasta 5 MB) no debe cargarse con el lote ni copiarse al historial Envers |
| `importacion_error`, `importacion_fichero` | auditoría en todas las tablas | Sin Envers | Datos derivados del fichero, de solo inserción; el lote sí está auditado |
| `paquete_contenido` | auditoría en todas las tablas | Sin Envers | Historial de paquetes subidos (fichero, vista previa y resultado), escrito con SQL; lo que aplica cada paquete sí queda auditado, con origen IMPORTACION |
| `clave_contenido` | auditoría en todas las tablas | Sin Envers | Índice de carga del contenido inicial (clave estable → pregunta y huella de la última entrada aplicada); los cambios en las propias preguntas sí quedan auditados |
| Confirmar una importación | síncrono | En segundo plano: `POST /confirmar` responde 202 y el cliente consulta el lote hasta IMPORTADA | 1000 preguntas tardan ~35 s; 5000 superarían el tiempo de espera de Nginx. Si el backend se reinicia a medias, el lote queda en IMPORTANDO |
| Duplicados al importar | se muestran en la vista previa | Los idénticos (mismo hash que una pregunta visible o que otra fila) no se importan; los parecidos (texto completo + 70 % de palabras en común) solo se avisan | Importar dos veces el mismo fichero no debe duplicar el banco |
| Posición fija en CSV | — | Las opciones tipo «ninguna de las anteriores» se marcan solas con posición fija | La plantilla del plan no tiene esa columna y barajarlas rompería la pregunta |
| Bot de Telegram | telegrambots (webhook) | Cliente propio de la Bot API con `RestClient`; webhook en producción y sondeo (`getUpdates`) en local | La API es JSON sencillo; en local no hay URL pública para el webhook |
| Acceso por Telegram: sondeo de la web | la web continúa sola si el usuario aceptó | La web solo recibe la sesión si el usuario pulsa «Sí, soy yo» en el bot | Sin confirmación, quien enviara a otro un enlace al bot creado por él se quedaría con su sesión |
| `GET /auth/telegram/estado` | GET | `POST` con el token en el cuerpo | Que el token no quede en los registros de acceso de Nginx |
| `token_acceso` | — | Columna `fecha_confirmacion` (V10) | Guarda cuándo confirmó el usuario en el bot |
| Nick de los usuarios de Telegram | — | Se deriva del alias (minúsculas, sin símbolos), con sufijo si ya existe | El nick es obligatorio y único; el alias solo se guarda como dato informativo |
| Datos de demostración | — | En el perfil `dev`, `demo/datos-demostracion.json` se carga al arrancar y es idempotente: crea lo que falta (también sobre una base con datos) y aplica a la misma pregunta, por su clave estable, las correcciones del fichero | Poder enseñar y probar con volumen real sin borrar la base local |
| Enlace del fundamento | — | Si la pregunta no trae enlace al artículo, la corrección enlaza a la norma completa | Que el usuario siempre pueda comprobar la respuesta en la fuente |
| Búsqueda de normas | solo administración | `GET /api/v1/normas` es público (crear y modificar siguen siendo de administración) | Los opositores citan normas como fundamento en el editor de preguntas |
| Partes y supuestos de un examen oficial | `examen_oficial_supuesto` | La tabla modela cualquier sección (parte, supuesto, tabla de datos) con `obligatorio`; `examen_oficial.supuestos_a_resolver` dice cuántas optativas se eligen | Los ejercicios reales mezclan partes obligatorias y supuestos a elegir (el Administrativo: 1 de 2) |
| Orden de las opciones en un examen oficial | se barajan | Por defecto se conserva el del cuestionario (`barajar_opciones = false`); plantillas y exámenes aleatorios barajan una vez por intento y guardan el orden | Reproducir el examen tal como se hizo y poder comparar con la plantilla oficial |
| Preguntas anuladas | — | Se sustituyen por las de reserva en orden, como en la corrección real; las reservas no usadas van al banco como preguntas sueltas | La plantilla definitiva del INAP anula preguntas y declara cuáles entran |
| `pregunta.solo_en_examen` | — | Columna nueva (V11): la pregunta no sale en la práctica aleatoria | Las preguntas de un supuesto o de una tabla no se entienden sin su enunciado |
| Tablas en el enunciado de una sección | — | Tabla Markdown (`\| a \| b \|`) | Los psicotécnicos del Auxiliar se responden sobre tablas; el texto del PDF desordena las columnas |
| `intento_examen` | auditoría en todas las tablas | Sin Envers (como `respuesta_usuario`) | Datos de uso de gran volumen; la configuración se copia al intento al empezar |
| Supuesto no elegido | — | Si al corregir no se ha elegido supuesto, se evalúan los que más preguntas respondidas tienen (a igualdad, el primero) | No penalizar al que contesta un supuesto sin marcarlo; es lo que haría el tribunal |
| Blancos de un examen en las estadísticas | todas las respuestas se guardan | Al corregir, a `respuesta_usuario` van las respuestas contestadas de las secciones evaluadas; las preguntas en blanco no | Dejar una pregunta en blanco en un examen es una decisión, no un fallo de conocimiento |
| Modo estudio | se ve la solución al corregir | Además, cada pregunta se puede comprobar al momento; queda fijada y cuenta ya en las estadísticas | Es el uso habitual al estudiar con exámenes; fijarla evita «probar» opciones |
| Fin del tiempo del simulacro | — | Se aceptan guardados hasta 30 s después del límite; después, lo enviado no cuenta y el intento se corrige con lo guardado | Absorber la latencia del último guardado automático sin permitir ampliar el tiempo |
| Idempotency-Key | en la corrección | Opcional: repetir con la misma clave devuelve el mismo resultado; corregir de nuevo con otra clave (o sin clave) es 409 | Un reintento de red no debe corregir dos veces ni duplicar estadísticas |
| Visibilidad de las plantillas | privada, empresa o pública | Privada (solo el autor) y pública (cualquiera, también sin sesión); EMPRESA se rechaza hasta la fase 4 | Las empresas y sus grupos aún no existen |
| Preguntas de una plantilla | — | Una pública solo admite preguntas públicas y activas; una privada, además, borradores propios. Nunca las que solo tienen sentido en su examen oficial | Publicar una plantilla no debe filtrar preguntas privadas; una pregunta de un supuesto no se entiende sin él |
| Preguntas no disponibles | — | Si una pregunta fija se retira o se borra, la plantilla sigue existiendo y los intentos nuevos la omiten (el detalle la marca como no disponible) | No bloquear la moderación ni el borrado por estar en plantillas de terceros |
| Exámenes aleatorios | reglas por categoría, tema u oposición | Cada regla tiene un solo ámbito; se sortea con `SecureRandom` sin repetir entre reglas, solo preguntas de test públicas y sueltas; sin bastantes preguntas, 422 con la regla que falla | Examen predecible y sin preguntas que no se pueden responder |
| Guardar como plantilla | el examen aleatorio | Al generarlo (`guardarComoPlantilla`: guarda las reglas) o después desde el intento (`POST /intentos/{id}/plantilla`: guarda esas preguntas fijas) | Repetir el mismo tipo de examen o exactamente las mismas preguntas |
| `plantilla_examen_pregunta_aud` | — | V12 añade `orden` a la clave primaria | Envers registra cada pregunta con su posición: al reordenar, la misma pregunta se da de baja y de alta en la misma revisión |
| PDF de un examen | tres documentos en un paquete | ZIP con `1-examen.pdf`, `2-hoja-de-respuestas.pdf` y `3-soluciones.pdf` (OpenPDF 3); `GET /examenes/oficiales/{id}/pdf` y `GET /plantillas/{id}/pdf`, también sin sesión y con el mismo límite por hora que las preguntas de un examen | Las soluciones ya se obtienen corrigiendo sin sesión; el límite evita el volcado del banco |
| Numeración y opciones en el PDF | — | Numeración correlativa de todo el examen (la del cuestionario oficial se reinicia por partes); los oficiales conservan el orden de las opciones y las plantillas lo barajan una vez por paquete, compartido por los tres documentos | Que examen, hoja y soluciones casen sin ambigüedad |
| Explicaciones en las soluciones | — | La explicación que comparten al menos la mitad de las preguntas se imprime una vez («Salvo que se indique otra cosa…») | En los exámenes oficiales todas dicen «respuesta oficial según la plantilla» |
| Fuentes del PDF | — | Fuentes estándar (Helvetica, WinAnsi) sin incrustar; los caracteres que no cubren se sustituyen por «?» | Cubren todo el español y € « » “ ”; el PDF ocupa unas decenas de KB |
| Qué entra en el repaso | — | Toda respuesta de test de un usuario registrado: práctica, repaso y examen (en un examen, las contestadas de las secciones evaluadas y las comprobadas en modo estudio). Una pregunta nueva acertada entra en la caja 2; fallada o en blanco, en la 1 | Repetición espaciada de todo lo estudiado, no solo de lo fallado; «Mis falladas» cubre lo segundo |
| Ajuste SM-2 | «tipo Leitner con ajuste SM-2» | Cada pregunta tiene una facilidad (2,50 al empezar; +0,10 por acierto, −0,20 por fallo; entre 1,30 y 3,00) que escala el intervalo base de su caja; en la caja 5 cada acierto multiplica el intervalo por la facilidad, hasta 365 días | Las preguntas difíciles vuelven antes que las fáciles de la misma caja |
| «Hoy» del repaso | — | El día se calcula en la zona horaria del usuario (`?zona=`, IANA; por defecto Europe/Madrid) | Que lo pendiente cambie a medianoche del usuario, no del servidor |
| Historial anterior al repaso | — | Las respuestas anteriores a V13 no se convierten en estado de repaso | El orden real de respuestas y fallos no se puede reconstruir con fiabilidad; el repaso empieza con la siguiente respuesta |
| Dificultad automática | recálculo diario y manual | Tarea a las 3:30 (hora de Madrid, `opo.dificultad.cron`) y `POST /admin/preguntas/dificultad/recalcular`; mínimo de respuestas en `opo.dificultad.minimo-respuestas` (30). Cuentan todas las respuestas registradas (práctica, examen y repaso; en blanco cuenta como no acertada) | Lo que pide el plan, con el mínimo configurable |
| Auditoría del recálculo | todo cambio auditado | Solo las preguntas que cambian de nivel se modifican por la entidad (revisión Envers y versión nueva); a las demás evaluadas solo se les anota `fecha_calculo_dificultad` por SQL | Un recálculo diario sin cambios no debe llenar el historial ni invalidar a quien está editando |
| Rangos de dificultad | editables en `cat_dificultad` | `PUT /admin/preguntas/dificultad/rangos`: los cinco niveles de 100 a 0 sin huecos (cada uno empieza 0,01 por encima del siguiente); el cambio queda en `modificado_por`/`fecha_modificacion` (la tabla no tiene historial Envers) | Evitar porcentajes que no caen en ningún nivel |
| Recálculos simultáneos | — | Un cerrojo en memoria: si el manual y el nocturno coinciden, el segundo responde 409 `recalculo-en-curso` (el nocturno lo ignora) | Una sola instancia del backend; con varias haría falta ShedLock |
| Vigencia de las preguntas | si una norma se marca como modificada | Columna `pregunta.revision_vigencia` (V15). «Marcar modificada» en una norma (o derogarla) marca, por la entidad y con historial, las preguntas cuya **versión actual** la cita; editar el contenido o «Sigue vigente» lo quita. Siguen saliendo en la práctica con un aviso | Las versiones antiguas ya no se muestran; ocultarlas dejaría huecos en exámenes y repaso mientras se revisan |
| Duplicados al crear | hash + texto completo | `POST /preguntas/similares` (idénticas por hash, parecidas por FULLTEXT con ≥ 70 % de palabras en común; solo públicas y activas o propias) y el editor avisa al escribir; no impide guardar. La importación usa el mismo servicio | Una idéntica puede ser legítima (otra oposición, otra redacción de opciones) |
| Marcadores y notas | `pregunta_marcada`, `nota_pregunta` | Una nota por usuario y pregunta (texto sin HTML, hasta 4000 caracteres); sin Envers. Se puede marcar o anotar cualquier pregunta que el usuario pueda ver (pública o propia); si después se retira, sigue en su lista como «ya no disponible» | Son datos privados del usuario: el historial no aporta y complicaría borrarlos (RGPD) |
| «Mis marcadas» | marcadores | Además de la lista `/repaso/guardadas` (con búsqueda en enunciado y nota), el repaso tiene un modo MARCADAS que las sirve de la más reciente a la más antigua | Repasar a propósito lo que uno ha señalado |
| `repaso_pregunta` | auditoría en todas las tablas | Sin columnas de auditoría ni Envers | Datos de uso de gran volumen, como `respuesta_usuario` |
| Intento sin sesión en el navegador | — | `localStorage` (`opo-examen-sin-sesion:<tipo>:<id>`) guarda preguntas, respuestas y resultado; sin almacenamiento (modo privado) dura lo que la página | Poder recargar o volver sin perder el examen |
| Preguntas de una plantilla fija | selector de preguntas con filtros | Se crean guardando un examen hecho como plantilla o añadiendo preguntas por su número; el editor las reordena y quita | No hay aún un buscador de preguntas públicas para usuarios; llegará con el repaso (fase 3) |
| Portada | — | Con sesión es el panel del usuario: exámenes recientes o en curso, progreso por oposición y, de cada oposición, su convocatoria más reciente (plazas y plazo de solicitud) | La convocatoria guarda el plazo como texto; marcar «abierta» exigirá fechas estructuradas |
| Exámenes sin sesión | el intento vive en el navegador | `GET /examenes/oficiales/{id}/preguntas` y `POST /examenes/oficiales/{id}/corregir` con la versión mostrada de cada pregunta; limitados a 10 por hora e IP | Corregir en el servidor sin guardar nada y sin facilitar el volcado del banco |
| Exámenes oficiales en los datos de demostración | — | Cuestionarios del INAP (23/05/2026, modelo A, Auxiliar y Administrativo) con la plantilla definitiva | Los cuestionarios de procesos selectivos son actos administrativos publicados; se cita la fuente y se enlaza el PDF. **Pendiente de confirmar** antes de producción que su reutilización está amparada (art. 13 LPI) |
| Excel, Aiken y GIFT | importadores por formato | Cada formato se traduce al CSV canónico de la plantilla y sigue el mismo camino (vista previa, confirmación, informe de errores); lo intraducible va en una columna interna `error_formato` | Una sola validación y un solo informe para los cuatro formatos |
| GIFT | todos los tipos de Moodle | Opción múltiple con una correcta, verdadero/falso y ensayo (como desarrollo); numéricas, emparejamiento, respuesta corta y varias correctas se rechazan por pregunta | Son los tipos que existen en la aplicación |
| Temas en Aiken y GIFT | — | Al subir se pueden elegir temas y categorías comunes, que se aplican a las filas que no traen los suyos | Esos formatos no tienen campo para el temario |
| Exportación | — | `GET /importaciones/exportar?formato=&todas=` con las preguntas propias (todas, solo administradores) en CSV, Excel, Aiken o GIFT; CSV y Excel con ids, reimportables; no se exportan las de `solo_en_examen` | Copia de seguridad y paso a Moodle; las de supuesto no tienen sentido sueltas |
| Racha, objetivo y medallas | — | Se calculan al consultar `GET /api/v1/progreso` a partir de `respuesta_usuario`, `intento_examen` y `repaso_pregunta`; solo se guardan las preferencias (`preferencia_progreso`) y las medallas conseguidas (`medalla_usuario`), sin Envers. La racha cuenta días con alguna respuesta y sigue viva hasta que acaba el día | No hace falta un proceso aparte ni tocar el registro de respuestas; datos personales de uso |
| Progreso por oposición | barra de progreso | Preguntas visibles sueltas de test de la oposición acertadas al menos una vez, sobre el total | Distinto del porcentaje de acierto de las estadísticas: mide cuánto del banco se ha cubierto |
| Alta de empresas | registro por la web pendiente de verificación | Cualquier usuario registrado solicita el alta (`POST /api/v1/empresas`) y queda como propietario; NIF, NIE o CIF validado con su carácter de control y reservado mientras la empresa no esté rechazada; una sola solicitud pendiente por usuario. El administrador verifica, rechaza con motivo (el propietario corrige y se reenvía) o suspende (y reactiva) | Sin registro por email, la cuenta ya existe por Telegram; el identificador evita duplicados y suplantaciones |
| Rol EMPRESA | rol del usuario | Se sincroniza solo: lo tiene quien pertenece a alguna empresa verificada (cambio auditado en `usuario_rol`). Los permisos de empresa se comprueban contra la pertenencia guardada, no contra el token; la web renueva el token al detectar el cambio | El JWT dura 15 minutos y un rol retirado no debe seguir valiendo |
| Gestores | `empresa_usuario` (propietario, gestor) | El propietario añade gestores por nick (solo con la empresa verificada) y los quita; un gestor puede salir; el propietario no. Catálogo `cat_rol_empresa`, con Envers | Varias personas de una academia sin compartir cuenta |
| Grupos | `grupo` con `oposicion_id`, `activo` | Los gestiona cualquier miembro (propietario o gestor) de una empresa verificada; para el resto el grupo no existe (404). Borrarlo saca a sus alumnos y retira las invitaciones pendientes. Con Envers | — |
| Invitaciones | `invitacion_grupo`; el opositor acepta antes de entrar | Por nick (el opositor ya tiene cuenta por Telegram); una pendiente por opositor y grupo; la empresa puede retirarla; no caducan. Un grupo inactivo no admite invitaciones y no se puede aceptar la de una empresa suspendida. Altas, bajas e invitaciones con Envers | Sin email no hay otro modo de localizar al alumno; el historial prueba cuándo hubo consentimiento |
| «Con qué empresas comparto datos» | el opositor lo ve | `/mis-grupos`: invitaciones pendientes (también avisadas en el inicio) y grupos con su empresa; salir es inmediato | — |
| Preguntas de empresa | `pregunta.empresa_id`, visibilidad EMPRESA; publicar o despublicar | Se crean con el editor normal eligiendo la empresa (`empresaId`, no se puede cambiar después) y si es **pública** (la ve todo el mundo) o **solo para la empresa y sus alumnos**; se puede cambiar después (`POST /preguntas/{id}/visibilidad`; una pública no admite categorías de la empresa). Publicar o despublicar es pasar de borrador a activa, como en las propias. Las gestiona cualquier miembro del equipo, no solo su autor. Una cuenta con solo el rol EMPRESA crea preguntas de su empresa, no personales | Decisión del cliente: la empresa elige si comparte sus preguntas con todos |
| Quién ve lo de una empresa | miembros de sus grupos | Su equipo (propietario y gestores) y los alumnos de sus grupos, solo mientras la empresa esté verificada (`AccesoEmpresas.EMPRESAS_ACCESIBLES`, usada por `VisibilidadPreguntas.para(usuario)` en práctica, repaso, guardadas, progreso, exámenes, corrección y reportes). Los anónimos solo ven las públicas. Al salir del grupo o suspenderse la empresa se dejan de ver. Probado en `AislamientoEmpresasTest` | — |
| Categorías de empresa | `categoria.empresa_id` | Las mantiene su equipo en `/empresa/:id/preguntas`; `GET /categorias` añade, con sesión, las de las empresas accesibles. Solo se pueden usar en preguntas de esa empresa | Plan §7.7: una empresa solo usa categorías globales o propias |
| Qué ve la empresa de un alumno | «limitado a lo relacionado con ella» | Solo sus respuestas a **preguntas de la empresa** (públicas o no), dadas **desde que entró en el grupo** y mientras siga en él (`ServicioEstadisticasGrupo`). Panel en `/grupos/:id`: total, por alumno (con detalle por categoría) y por categoría. Probado en `EstadisticasGrupoTest` (criterio de terminado de la fase 4) | Sin esa limitación la empresa vería toda la actividad del opositor en la plataforma |
| Ranking | opcional por grupo | Columna `grupo.ranking_activo` (V19); si la empresa lo activa, los alumnos del grupo ven en `/mis-grupos` la clasificación por aciertos (nick, aciertos, porcentaje) con las mismas respuestas que cuenta el panel; se avisa en «Mis grupos» | Los nicks solo se enseñan a los compañeros cuando la empresa lo decide |
| Añadir preguntas a una plantilla fija | selector con filtros | Buscador por texto del enunciado (o número) que muestra una lista para elegir (`GET /preguntas/buscar`): en plantillas públicas solo preguntas públicas y activas; en privadas, también las de las empresas del usuario y las propias no retiradas; nunca las de `solo_en_examen` | Petición del cliente |
| Categorías favoritas | «se aplican dinámicamente por consulta» | El equipo de la empresa elige las favoritas del grupo (globales o propias); el alumno practica con «Practicar sus favoritas» (`/practicar?grupo=`) y el servidor las lee en cada sorteo (`grupoId` en la petición), así que un cambio se nota al momento | — |
| Plantillas de empresa y asignadas | `grupo_plantilla_examen` con apertura y cierre | Plantillas con visibilidad EMPRESA (las gestiona su equipo; se crean desde la ficha del grupo). Se asignan a un grupo con plazo opcional; sus alumnos las ven en «Mis grupos» y solo pueden empezarlas con el plazo abierto. El PDF (lleva las soluciones) de una plantilla de empresa solo lo descarga su equipo. Un intento ya empezado no se corta al cerrar el plazo | El simulacro con soluciones no debe llegar antes a los alumnos |
| Consentimiento | aceptación versionada en el primer acceso | `opo.privacidad.version-politica` (por defecto la fecha del texto); mientras el usuario no acepte la vigente, la web solo muestra el aviso, la política y los términos (`/privacidad`, `/terminos`). Cambiar la versión hace que todos vuelvan a aceptarla. Textos aprobados por el propietario | — |
| Exportar mis datos | JSON y CSV | `GET /api/v1/cuenta/exportacion?formato=JSON|CSV`: un JSON por apartados o un ZIP con un CSV por apartado (cuenta, consentimientos, respuestas, exámenes, repaso, marcadores, notas, progreso, medallas, preguntas, plantillas, reportes, importaciones, empresas, grupos, invitaciones, mensajes de contacto). Sin tokens (solo hay resúmenes). 10 por hora | — |
| Borrar la cuenta | anonimizar; autor genérico en auditoría y preguntas | `DELETE /api/v1/cuenta` con el nick como confirmación: fila del usuario anonimizada (`anonimo-<id>`, estado ANONIMIZADO, sin roles); se borran tokens, repaso, marcadores, notas, preferencias, medallas, grupos, invitaciones, empresas y mensajes de contacto; respuestas, exámenes, reportes, importaciones, preguntas y plantillas pasan al usuario genérico nº 2; en todas las tablas (también `_aud`) la autoría pasa al genérico, `revision_auditoria` pierde usuario e IP y el historial del usuario pierde nick, email, alias y `chat_id`. No pueden darse de baja así los administradores ni los propietarios de una empresa. El token de acceso ya emitido sigue valiendo hasta 15 minutos (la web cierra la sesión) | Mantener las estadísticas y la trazabilidad sin datos identificables |
| Avisos por Telegram | notificaciones | Además de los de moderación: al opositor invitado a un grupo y a cada alumno de un grupo cuando se le asigna un examen (con apertura y cierre en hora peninsular). Solo a quien tiene Telegram vinculado; tras confirmar la transacción y en otro hilo | No hay email: Telegram es el único canal |
| Retirada por derechos de autor | formulario público `solicitud_retirada` | `/retirada?pregunta=` (sin cuenta; se llega desde el enlace bajo cada pregunta de la práctica, que muestra su enunciado de solo lectura, nunca su número; desde el pie solo se explica cómo llegar): nombre, email, titular o representante, obra, descripción y declaración de buena fe; 5 por hora. El administrador (`/admin/retiradas`) la acepta (la pregunta pasa a RETIRADA, se conservan sus estadísticas y se avisa al autor) o la rechaza con motivo; la respuesta al solicitante se hace por email fuera de la aplicación. Con Envers | Sin servicio de correo propio |
| Plazos de conservación | retención configurable de tokens, intentos abandonados y auditoría | Tarea nocturna `ServicioRetencion` (`opo.retencion.*`): borra tokens caducados, usados o revocados a los 30 días; marca ABANDONADO los exámenes sin corregir a los 30 días; borra la IP de la auditoría al año (el historial se conserva). Sin borrar revisiones de auditoría | La trazabilidad es un requisito; la IP es el único dato personal que no hace falta guardar siempre |
| Endurecimiento | revisión de seguridad (ASVS 2) | Sin perfil por defecto (antes `dev`: un despliegue sin `SPRING_PROFILES_ACTIVE` habría activado el acceso de desarrollo); en `prod` no se publica el contrato OpenAPI ni las métricas; `/actuator/**` salvo `health` e `info`, solo administración; CSP también en el service worker. Revisado sin cambios: CSP y cabeceras de Nginx, secretos solo por entorno, tokens con resumen, comparación en tiempo constante del secreto del webhook, IP real puesta por Nginx (el backend no se publica), límites de peticiones, `npm audit` sin vulnerabilidades | — |
| Prueba de carga | rendimiento acorde al tamaño objetivo | El plan no fija tamaño: se ha medido con 20 000 preguntas, 2 000 usuarios y 1 millón de respuestas (`carga/`). Con 50 usuarios simultáneos, mediana de 6–40 ms y p95 por debajo de 70 ms, sin errores; con 200, sin errores. Para llegar ahí: caché de 10 minutos de las medias de todos los usuarios y de los totales del progreso, y alta de la fila de repaso sin interbloqueos. Detalle en `carga/README.md` | Ajustar el objetivo cuando se conozca el uso real |
| Catálogo de oposiciones | consulta de oposiciones y convocatorias | Menú «Oposiciones» (`/oposiciones`, también para anónimos): búsqueda por nombre o descripción y filtros por nivel (subgrupo) y por categoría de preguntas; la ficha (`/oposiciones/:id`) reúne las convocatorias con fecha, plazas, datos y enlaces, los exámenes oficiales publicados, el temario y las categorías con el número de preguntas visibles para quien consulta (enlazan a la práctica ya filtrada). Módulo `portal`, `GET /oposiciones/catalogo` y `/oposiciones/{id}/ficha`. En móvil se llega desde el pie (la barra inferior no da para más) | Una sola consulta por pantalla |
| Enlaces de interés | — | Pie de página con enlaces agrupados por categoría (BOE, códigos electrónicos, leyes básicas, INAP, empleo público, recursos), sembrados en V22; la administración crea, edita, ordena, oculta y categoriza enlaces y categorías (`/admin/enlaces`). Solo URLs http/https. Con Envers | — |
| Contacto | — | «Contacta con nosotros» (`/contacto`, con o sin cuenta; sin cuenta, el email es obligatorio para poder responder): el mensaje llega a una bandeja de la administración (`/admin/contacto`, aviso de pendientes en el panel, como la cola de revisión) que lo marca atendido con una nota interna; la respuesta se da fuera de la aplicación. 5 por hora. Sin Envers: es un dato personal que se exporta y se borra con la cuenta | Sin servicio de correo propio |
| Versión | — | El pie muestra la versión de la aplicación (`package.json`, la misma que `pom.xml`: 0.6.0) | — |
| Fundamento en las soluciones | — | La hoja de soluciones del PDF, además de la tabla de letras, lista cada pregunta con su respuesta (letra y texto) y, a continuación, el fundamento legal (norma, artículo y enlace) si lo tiene | — |
| Preguntas obsoletas | — | Marca `obsoleta` (con motivo) que pone el autor o un administrador desde el editor cuando la respuesta se basa en normativa no vigente (además de la revisión de vigencia automática, que solo avisa). Dejan de salir en la práctica, el repaso, las plantillas, los exámenes aleatorios y los recuentos, pero siguen en el examen oficial al que pertenecen con el aviso «Normativa no vigente» (web y PDF). Se puede deshacer | Los exámenes oficiales se conservan tal como fueron |
| Pruebas de extremo a extremo | Playwright | `frontend/e2e` (`npm run e2e`) contra la pila de desarrollo (`docker compose up`): necesitan los usuarios de prueba del perfil `dev`. Recorren la práctica y un examen sin cuenta, el catálogo y la ficha de oposiciones, el pie, un examen en modo estudio de un opositor, la empresa, el contacto hasta la bandeja de administración, los enlaces de interés, el acceso denegado a administración, que la cabecera quepa y la vista de móvil. En local usan el Edge instalado (sin descargar navegadores); en CI, el trabajo `e2e` levanta la pila con Docker y usa Chromium. Cada papel entra una vez por ejecución por el límite de 10 accesos por minuto | No se ejecutan contra producción (no hay acceso sin Telegram) |
| Documentación | manual de operación | `docs/manual-operacion.md` (despliegue con `-f docker-compose.yml`, HTTPS y IP real detrás de un proxy, primer administrador, Telegram por webhook, actualizaciones, copias con `mysqldump`, vigilancia, tareas nocturnas, límites, secretos e incidentes) y `docs/guia-usuario.md`, guía por papel con capturas generada con Playwright (`npm run guia`), descargable en PDF desde el pie; además guía de instalación (local, preproducción, producción), guía de desarrollo e informe de pruebas. En preproducción, `OPO_DATOS_DEMO=true` carga el contenido de demostración con el perfil `prod` | Una sola fuente para la guía en Markdown y en PDF; capturas reales y repetibles |
| Varias convocatorias por oposición en el contenido inicial | una convocatoria | `convocatorias` (lista) en cada oposición del paquete, con `promocionInterna` y su temario como índices del temario base; cada examen indica su `convocatoria`. Temas y convocatorias con clave y huella en `clave_contenido` | La convocatoria de 2026 trae ingreso libre y promoción interna; hay que mantener la de 2025 (sus exámenes cuelgan de ella) y actualizar sus datos |
| Temario al cambiar el programa | — | Los temas nuevos del programa de 2026 se añaden al final del temario base y cada convocatoria lleva su orden oficial; los que desaparecen siguen en el base y en la convocatoria de 2025 | Las preguntas cuelgan de los temas por posición; reordenar el temario las movería de tema |
| Temario de promoción interna | programa propio | La convocatoria de promoción interna reúne los temas del temario base que cubren los epígrafes de su programa (se indica en sus datos) | Así se practica con las preguntas del temario base; crear temas aparte los dejaría sin preguntas |
| Reglas de una plantilla aleatoria | — | Hasta 30 (antes 20) | Una regla por tema permite sortear el programa de promoción interna del Administrativo (22 temas) |
| Programa oficial de una convocatoria | temario numerado | Además de `convocatoria_tema` (temas del temario base), `convocatoria_programa` (V28) guarda el programa tal como se publica (bloque, número y título) y, en `convocatoria_programa_tema` (V29), los temas del temario base que cubren cada uno. La ficha lo muestra plegado, con esos temas y un enlace para practicarlos juntos (`/practicar?temaId=…&temaId=…`). Lo cargan los paquetes (`programa`, con `temas` como índices del temario base) y se edita en la administración de la convocatoria (un PUT sin `programa` lo conserva) | En promoción interna un tema del programa abarca varios del temario base y al revés: no cabe en una fila por tema |
| Imágenes en los enunciados | — | Tabla `imagen_contenido` (V29, sin Envers: contenido binario que solo sustituye un paquete, con huella) y `GET /api/v1/imagenes/{clave}` público con caché y ETag. Un enunciado de sección las cita en una línea propia con `![texto alternativo](imagen:clave)`; la web las muestra (enlace a tamaño completo) y el PDF las incrusta. Llegan en la sección `imagenes` de los paquetes (Base64; PNG, JPEG o WebP, hasta 2 MB) y se exportan con los exámenes que las citan. Al cargar un paquete, el enunciado de las secciones de un examen ya creado también se pone al día | Los ejercicios de ofimática preguntan sobre capturas de pantalla que no se pueden expresar con texto |
| Etiquetas en preguntas de HTML o XML | sin HTML en los textos | Los ejercicios oficiales de informática citan etiquetas («<div>»): el generador inserta tras cada «<» un separador invisible (U+2060), el PDF lo quita y la regla de `TextoSeguro` no cambia | Conservar el texto oficial sin abrir una excepción a la regla de seguridad |
| Tema de las preguntas de los ejercicios oficiales | — | Revisado a mano pregunta a pregunta: en el Administrativo, con reglas y correcciones en `construir_advo.py`; en Auxiliar (promoción interna), TAI, Gestión y GSI, en `herramientas/contenido/fuentes/temas/` (una asignación por pregunta y reserva, entre los temas de su convocatoria). La asignación automática por parecido de textos (acierta en torno al 60 %) queda solo para lo que falte | El tema alimenta las estadísticas y la práctica por tema |
| Puntuación de un examen oficial | por examen | Por examen y, opcionalmente, por sección (`examen_oficial_supuesto.puntos_*`, V27); la nota es la suma de la de cada sección | En la promoción interna del Administrativo cada pregunta del supuesto vale 3 y cada una del cuestionario 1. La sección se lee al corregir (el intento copia solo la puntuación del examen) |
| Preguntas de los Tratados de la UE | fundamento con norma del BOE | Sin norma enlazada: la cita literal del artículo (versión consolidada del DOUE C 202 de 7 de junio de 2016, verificada) va en la explicación | Los Tratados no tienen identificador del BOE y la norma lo exige |
| Contenido inicial | — | Oposiciones, temarios, convocatorias, normas, categorías, preguntas, exámenes oficiales y plantillas cargados por `DatosDemostracion` desde un JSON idempotente. Además de las oposiciones del INAP, el Cuerpo Técnico de Hacienda: programa del BOE-A-2025-27149, 756 preguntas propias redactadas a partir del material oficial de apoyo de la AEAT (con permiso de uso) y verificadas contra el texto consolidado vigente de cada norma, y los primeros ejercicios de 2026 (turno libre y promoción interna) sin las preguntas anuladas. Las preguntas de Economía no citan norma: llevan una explicación. Se puede cargar en producción con `OPO_DATOS_DEMO=true`, que ya no crea los usuarios de prueba | Que los usuarios tengan material para estudiar desde el primer día |
| Usuarios de prueba | — | En el perfil `dev`, `UsuariosDemostracion` crea `demo-admin`, `demo-empresa` (propietario de «Academia Demo», verificada) y `demo-opositor`; `/entrar` tiene un botón para cada uno (solo con Vite en desarrollo) | Probar los tres papeles sin Telegram |
| Solo administradores | `/admin/**` | Además de la regla de URL y `@PreAuthorize`, `SoloAdministradoresTest` recorre todos los endpoints `/api/v1/admin/**` registrados (401 anónimo, 403 opositor y empresa) y `Rutas.test.ts` exige `RutaProtegida rol="ADMINISTRADOR"` en cada ruta `admin…` | Cubre automáticamente lo que se añada después |

## Estado

**Resumen:** las seis fases del plan (0–5) y las mejoras del portal están terminadas, fusionadas en `main` y
publicadas en GitHub (versión 0.6.0), junto con los paquetes de contenido (claves estables, importación con vista
previa y exportación), y también la convocatoria de 2026 del INAP (BOE-A-2026-24839) para los
cinco cuerpos, con ingreso libre y promoción interna, la puesta al día de las de 2025, 2 350 preguntas nuevas del Cuerpo
General Administrativo, su llamamiento extraordinario y su ejercicio de promoción interna de 2025, y nueve
plantillas nuevas (entre ellas, simulacros de promoción interna de 2026 del Auxiliar y del Administrativo), la puntuación por sección y `construir.py`. También, las convocatorias de promoción interna de 2025 de los demás cuerpos, nueve ejercicios oficiales más del INAP (TAI, Gestión, GSI y la promoción interna de Auxiliar) y el programa oficial de cada convocatoria de promoción interna en la ficha. En la rama `mejoras-examenes-inap`: el tema de las preguntas de esos ejercicios revisado a mano, imágenes en los enunciados (las capturas del ejercicio de ofimática de Auxiliar), la edición del programa oficial en la administración y, en la ficha, los temas del temario base que cubren cada tema del programa, con enlace para practicarlos. La integración continua (`.github/workflows/ci.yml`) compila y ejecuta las
pruebas del backend con MySQL real (cobertura mínima del 80 % en servicios), las del frontend y las de extremo a
extremo con Playwright sobre la pila de Docker, y construye las imágenes.

De momento la aplicación se usa solo en local. Los textos legales (`/privacidad`, `/terminos`) están aprobados por el
propietario. Pendiente si se publica en un servidor, porque depende del propietario y no del código:

- Fijar el tamaño esperado (usuarios, preguntas) y repetir la prueba de carga en un servidor parecido al de
  producción (`carga/README.md`).
- Regenerar el token del bot de Telegram (`/revoke` en @BotFather) y configurar el webhook en el servidor.
- Desplegar siguiendo el [manual de operación](docs/manual-operacion.md) (HTTPS, IP real tras el proxy, copias de
  seguridad).
- Opcional: 6 avisos de `npm audit` en dependencias de compilación del PWA (`workbox-build`); no afectan a lo que se
  despliega y su arreglo automático rebaja `vite-plugin-pwa`.

**Fase 0 (Cimientos)** — criterio de terminado cumplido: la entidad `oposicion` tiene auditoría completa
(columnas + historial Envers con usuario, IP, origen y operación) y hay endpoints protegidos, probados de extremo a
extremo con autenticación real y MySQL real (`FaseCeroExtremoAExtremoTest`, `AccesoTest`).

**Fase 1 (Contenido y estudio)** — terminada y fusionada en `main`, en bloques:

| Bloque | Contenido | Estado |
|---|---|---|
| 1 | Contenido oficial: convocatorias (enlaces, datos, temario), temas, categorías, normas | Hecho (backend) |
| 2 | Preguntas versionadas con estados, avisos y detección de idénticas | Hecho (backend) |
| 3 | Pregunta aleatoria con filtros, opciones barajadas, corrección y modo anónimo; pantalla `/practicar` | Hecho |
| 4 | Estadísticas por categoría, tema y oposición, evolución y media de usuarios; pantalla `/estadisticas` | Hecho |
| 5 | Reportes con regla de 3 y cola de revisión; pantalla `/admin/revision` | Hecho |
| 6 | Límites de peticiones (Bucket4j) e importación por CSV con informe de errores; pantalla `/importar` | Hecho |
| 7 | Acceso por Telegram (bot `@oposiciones_web_bot`) y avisos al autor de una pregunta reportada | Hecho |

**Fase 2 (Exámenes)** — terminada y fusionada en `main` (criterio de terminado cumplido: un examen oficial y uno aleatorio completos, con nota correcta según la configuración y PDF generado):

| Bloque | Contenido | Estado |
|---|---|---|
| 1 | Exámenes oficiales: secciones obligatorias y optativas, preguntas en orden con su número original, catálogo público y gestión; ejercicios reales del INAP en los datos de demostración | Hecho (backend) |
| 2 | Intentos: modos estudio y simulacro, autoguardado, elección de supuestos, corrección con clave de idempotencia y modo anónimo | Hecho (backend) |
| 3 | Plantillas de examen (fijas o por reglas) y exámenes aleatorios | Hecho (backend) |
| 4 | PDF: examen, hoja de respuestas y soluciones | Hecho (backend) |
| 5 | Pantallas: catálogo (`/examenes`), ficha y PDF, examen con cronómetro y autoguardado, revisión, sin sesión, generador aleatorio, editor de plantillas, administración de exámenes (`/admin/examenes`) y panel de inicio | Hecho |

**Fase 3 (Estudio avanzado)** — terminada y fusionada en `main`, en bloques:

| Bloque | Contenido | Estado |
|---|---|---|
| 1 | Repetición espaciada (Leitner con ajuste SM-2): «Hoy toca repasar», «Mis falladas», previsión semanal; pantalla `/repaso` y aviso en el panel | Hecho |
| 2 | Marcadores y notas personales por pregunta: en la práctica y el repaso, modo «Mis marcadas» y pantalla `/repaso/guardadas` | Hecho |
| 3 | Dificultad automática (tarea diaria y «Recalcular ahora», rangos editables en `/admin/dificultad`), ficha de respuestas en el editor de preguntas y dificultad visible al practicar | Hecho |
| 4 | Vigencia de normas (marcar modificada o derogar → preguntas a revisión, filtro y aviso) y detección de duplicados al escribir una pregunta | Hecho |
| 5 | Importación desde Excel, Aiken y GIFT, y exportación en los cuatro formatos (`/importar`) | Hecho |
| 6 | Gamificación ligera: racha, objetivo diario, medallas por hitos y progreso por oposición, activable por usuario (`/progreso` y tarjeta en el inicio) | Hecho |

**Fase 4 (Empresas y grupos)** — terminada y fusionada en `main` (criterio de terminado cumplido: `EstadisticasGrupoTest` y `AislamientoEmpresasTest`), en bloques:

| Bloque | Contenido | Estado |
|---|---|---|
| 1 | Registro y verificación de empresas, gestores y rol EMPRESA (`/empresa`, `/admin/empresas`); prueba de que toda la administración es solo para administradores | Hecho |
| 2 | Grupos e invitaciones: la empresa crea grupos e invita por nick; el opositor acepta, rechaza o sale (`/grupos/:id`, `/mis-grupos`); usuarios de prueba con botón en `/entrar` | Hecho |
| 3 | Preguntas y categorías privadas de empresa, publicar y despublicar (`/empresa/:id/preguntas` y destino en el editor); aislamiento entre empresas probado | Hecho |
| 4 | Categorías favoritas del grupo (práctica) y plantillas de empresa asignadas a grupos con plazo (`/grupos/:id`, `/mis-grupos`) | Hecho |
| 5 | Panel de estadísticas por grupo y alumno (`/grupos/:id`) y ranking opcional (`/mis-grupos`); buscador de preguntas en el editor de plantillas fijas | Hecho |

**Fase 5 (Cierre)** — terminada y fusionada en `main`, en bloques:

| Bloque | Contenido | Estado |
|---|---|---|
| 1 | RGPD: aceptación versionada de la política y los términos, exportar todos los datos (JSON y CSV) y borrar la cuenta anonimizándola | Hecho |
| 2 | Avisos por Telegram (invitaciones, exámenes asignados) y solicitud de retirada por derechos de autor (`/retirada`, `/admin/retiradas`) | Hecho |
| 3 | Revisión de seguridad (perfiles, actuator, contrato OpenAPI y CSP), plazos de conservación configurables y prueba de carga con sus mejoras de rendimiento (`carga/`) | Hecho |
| 4 | Pruebas de extremo a extremo con Playwright (`frontend/e2e`, también en CI), manual de operación y guía de uso (`docs/`) | Hecho |

**Mejoras del portal** — fusionadas en `main` con la fase 5:

| Bloque | Contenido | Estado |
|---|---|---|
| 1 | Menú «Oposiciones» con catálogo filtrable y ficha de cada oposición (convocatorias, datos, enlaces, exámenes, temario y categorías) | Hecho |
| 2 | Pie con enlaces de interés por categoría (mantenidos en `/admin/enlaces`), «Contacta con nosotros» con bandeja en `/admin/contacto` y número de versión | Hecho |
| 3 | Fundamento legal tras cada respuesta en el PDF de soluciones y preguntas obsoletas (solo en su examen oficial, con aviso de normativa no vigente) | Hecho |

Pantallas de gestión: **Mis preguntas** (`/mis-preguntas`: lista, editor con versiones, estado y reportes recibidos) y
**Administración** (`/admin`: cola de revisión, oposiciones con su temario y convocatorias, todas las preguntas,
categorías y normas).
