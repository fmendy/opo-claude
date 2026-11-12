# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Web app to prepare Spanish public-service exams (*oposiciones*): question bank, exams, statistics, spaced repetition. The authoritative spec is `Plan de desarrollo – Aplicación de preparación de oposiciones-1.pdf` (6 phases; business rules in §2, data model in §4, permissions matrix in §5, features in §7, security in §10). `README.md` records every deliberate deviation from that plan in the "Decisiones respecto al plan" table — add a row there whenever you deviate — and tracks per-block progress in "Estado".

Monorepo: `backend/` (Java 21, Spring Boot 4.1, MySQL 8.4, Flyway, Hibernate Envers) and `frontend/` (React 19, TypeScript 7, Vite 8, Tailwind 4, TanStack Query, PWA). Everything (code identifiers, tables, columns, Javadoc, commit messages, UI text) is in **Spanish**, with no accents or ñ in technical names (`anio`, not `año`).

## Commands

Backend (run from `backend/`; on Windows use `mvnw.cmd`). Tests need Docker running (Testcontainers starts a real `mysql:8.4`); the full suite takes ~3 min (it imports 1000 questions).

```bash
./mvnw verify                                   # all tests + JaCoCo check (≥80 % line coverage on Servicio* classes; fails the build)
./mvnw test -Dtest=PreguntasTest                 # one test class
./mvnw test -Dtest=PreguntasTest#permisos        # one test method
./mvnw spring-boot:run                           # profile dev by default; needs `docker compose up -d bd` (MySQL on host port 3307)
```

Frontend (run from `frontend/`):

```bash
npm run dev            # Vite on :5173, proxies /api to localhost:8080 (override with OPO_API_URL)
npm test               # Vitest (jsdom); single file: npx vitest run src/componentes/TarjetaPregunta.test.tsx
npm run typecheck      # tsc -b
npm run lint           # oxlint
npm run build          # production build (PWA)
npm run api:generar    # regenerate src/api/esquema.d.ts from backend/target/openapi/openapi.json
```

The OpenAPI contract is exported by a backend **test** (`ContratoOpenApiTest` → `backend/target/openapi/openapi.json`), not by a running server. After changing any endpoint/DTO: run backend tests, then `npm run api:generar`, and commit the regenerated `esquema.d.ts` — CI fails if it is stale. `openapi-typescript` runs via pinned `npx` because it needs TypeScript 5 and the project uses TypeScript 7.

Full stack: `cp .env.example .env` then `docker compose up --build` (after backend changes: `docker compose up -d --build backend frontend`). The compose project is named **`opo`** on purpose — the developer has another, unrelated compose project called `oposiciones` on this machine; never rename it back or touch its containers/volumes. The override file (auto-applied locally) adds dev profile, Vite hot reload (:5173), Nginx build (:8000), Adminer (:8081), Mailpit (:8025).

Local login without Telegram: `POST /api/v1/auth/desarrollo/enlace {"nick","roles"}` then `POST /api/v1/auth/enlace/canjear {"token"}` (only when `opo.seguridad.acceso-desarrollo-habilitado=true`, i.e. profile `dev`), or the "Acceso de desarrollo" form at `/entrar`. Admins are only created from the backend: set `OPO_ADMIN_NICK` and the startup log prints a one-time login link. Login endpoints are rate-limited to 10/min per IP, so smoke scripts that open many sessions hit 429. In Git Bash, `curl` is a native Windows build: `-F fichero=@file` needs a relative or Windows path, not `/c/...`.

## Backend architecture

Modular monolith, package per module under `es.oposiciones`: `comun` (shared infra: errors, security, rate limits, paging), `auditoria`, `catalogo`, `usuario` (+ `usuario.acceso`), `oposicion` (oposiciones, convocatorias), `contenido` (temas, categorías, normas, temario de convocatoria), `pregunta`, `estudio` (practice answers, statistics), `moderacion` (reports), `importacion` (CSV). Also `telegram` (bot and Telegram login) and `desarrollo` (dev-only demo data). Still to come: `examen` (phase 2), `empresa` (phase 4). Layering: controller → `Servicio*` → repository; entities never leave the API (record DTOs, MapStruct or a hand-written `*Mapper`).

**Avoid package cycles between modules.** Dependency direction: `telegram` → `moderacion`, `usuario`; `estudio`, `moderacion`, `importacion` → `pregunta` → `contenido` → `oposicion` → `catalogo`. When module A must block a delete in module B that A depends on, B publishes a synchronous event before deleting and A's `@EventListener` throws `ErrorNegocio` to veto it (`OposicionAEliminar`, `EventosContenido.TemaAEliminar/CategoriaAEliminar`, `VetosPregunta`). Read-only queries across modules (statistics, import duplicate checks) use native SQL via `JdbcClient` instead of depending on another module's entities.

**Entities and auditing (two layers):**
- Business entities extend `EntidadAuditable` (id, `creado_por`, `fecha_creacion`, `modificado_por`, `fecha_modificacion`, `@Version version`) or `EntidadBorrable` (adds `eliminado`/`fecha_eliminacion` plus `comprobarVersion(Long)`). All are `@Audited` (Envers → `<tabla>_aud`, revision table `revision_auditoria` with user, IP, origin, motive filled by `ListenerRevisionAuditoria`).
- Soft-deletable entities declare their own `@SQLDelete(... WHERE id = ? AND version = ?)` + `@SQLRestriction("eliminado = 0")`, and services call `marcarEliminada(now)` **before** `repository.delete()` so Envers stores the final state.
- Clients must send the `version` they read on PUT; services call `comprobarVersion` → 409 `version-obsoleta`.
- Change origin outside an HTTP request (imports, bot, jobs): `ContextoAuditoria.ejecutar(OrigenCambio.X, motivo, () -> ...)`. No authenticated user ⇒ revision is signed by user id 1 (`sistema`).
- To expose an entity in `GET /api/v1/admin/auditoria/{entidad}/{id}`, publish a `RegistroAuditable` bean (see the `ConfiguracionAuditoria*` classes).
- Deliberately not audited (documented in the README): tokens, `respuesta_usuario`, `importacion_error`, `importacion_fichero`.

**Flyway migrations** (`backend/src/main/resources/db/migration`, V1–V9, `ddl-auto: validate`): every table and column has a Spanish `COMMENT`; tables singular snake_case, catalogs `cat_*`, PK `id BIGINT`, FK `<tabla>_id`, booleans as `BOOLEAN` (not `TINYINT(1)`), timestamps `DATETIME(6)` in UTC. Create each entity's `_aud` table in the same migration (no `version` column in `_aud`). **If a migration seeds rows into a table that gets an `_aud` table, also insert those rows into `_aud` with `revision_id = 1, tipo_revision = 0`** — otherwise Envers can't rebuild historical revisions that reference them (500 in history). Never edit an applied migration; add a new one.

**Catalogs:** seeded with fixed ids (V1, plus `cat_estado_importacion` in V9). Two patterns: catalogs that admins may edit/that need entities extend `CatalogoBase` with a `RepositorioCatalogo` (`exigir(codigo, nombre)` → 422 `valor-catalogo-desconocido`); status/type catalogs the code interprets are Java enums implementing `ValorFijo` with an `@Converter(autoApply = true)` (`CatalogosPregunta`, `CatalogosModeracion`, enums inside `ImportacionLote` and `RespuestaUsuario`). Enum ids must match the seed. `GET /api/v1/catalogos/{nombre}` serves any catalog via a whitelist in `ServicioCatalogo`.

**Errors:** throw `ErrorNegocio` (factories `noEncontrado`, `versionObsoleta`, `reglaIncumplida(codigo, msg)` → 422, `credencialesInvalidas`; or `new ErrorNegocio(HttpStatus, codigo, msg)`). `ManejadorErrores` renders RFC 9457 `application/problem+json` with a stable `codigo` property; 401/403/429 written outside MVC go through `ManejadorProblemasSeguridad.escribir`. Tests assert on `$.codigo`.

**Transactions gotcha:** an `ErrorNegocio` thrown by a `@Transactional` service method called *inside* another transaction marks the outer one rollback-only (→ 500 `UnexpectedRollbackException`), even if caught. To validate many items and collect errors (as the CSV import does with `ServicioPregunta.validar`), call the validator outside any transaction and persist afterwards with `TransactionTemplate`.

**Security:** stateless JWT (HS256 via Spring Security resource server; 15 min access token, claims `sub`=user id, `nick`, `roles`) + opaque rotating refresh tokens stored as SHA-256 (`Tokens`); reusing a rotated refresh token revokes the whole `dispositivo`. One-time login links (`token_acceso`) are also stored hashed. Coarse rules by URL in `ConfiguracionSeguridad` (public GETs listed explicitly; `/api/v1/admin/**` = `ADMINISTRADOR`), fine-grained `@PreAuthorize` + ownership checks in services (`UsuarioActual.id()/tieneRol()`). Resources the user may not see return 404, not 403. Public GET routes for new resources must be added to the `permitAll` list.

**Rate limits** (`FiltroLimitePeticiones` + `PropiedadesLimites`, `opo.limites.*`): Bucket4j buckets in a Caffeine cache, keyed per IP when anonymous and per user id with a JWT. Rules (method + Ant path → limit per minute/hour) are listed in the filter's constructor; add one there for any new endpoint that anonymous users could use to scrape the bank (e.g. exams in phase 2). The filter is added after `BearerTokenAuthenticationFilter` and is **not** a bean (so it is not registered twice). The IP comes from `X-Forwarded-For` (`server.forward-headers-strategy: framework`); Nginx overwrites that header with `$remote_addr` so clients can't spoof it. Limits are disabled in profile `test` except in `LimitesTest`.

**Questions (`pregunta`):** `Pregunta` = stable identity + metadata (state, visibility, categories, topics; its oposición is derived from topics, never stored). Content lives in immutable `PreguntaVersion` (+ `OpcionRespuesta`, `PreguntaFundamento`); changing statement/options/explanation/legal basis creates a new version and moves `versionActual`. Exactly one correct option is enforced both in the service and by a DB unique index over a generated column. `ServicioPregunta.validar(peticion)` runs every creation rule without saving and returns the content hash (`NormalizadorPregunta.hash`, used for duplicates). User text goes through `TextoSeguro.exigir` (rejects HTML tags; `a < b` is allowed). Correct answers must never be sent to clients before correction (plan §7.1/§10). `VisibilidadPreguntas` is the single SQL rule for "visible" (ACTIVA + PUBLICA); reuse it for anything that lists visible questions.

**Feature modules:**
- *Practice* (`estudio`): `POST /api/v1/preguntas/aleatoria` (`ServicioPreguntaAleatoria`: COUNT + `SecureRandom` OFFSET, options shuffled by `BarajadorOpciones` with fixed-position ones last) and `POST /api/v1/preguntas/{id}/corregir` (by option id against the version shown; saves `respuesta_usuario` only when a JWT is present). Both public; a Bearer token, if sent, is still validated.
- *Statistics* (`ServicioEstadisticas`, `GET /api/v1/estadisticas/{resumen,categorias,temas,oposiciones,evolucion}`): native SQL over `respuesta_usuario`; a question counts once per category/topic and once per oposición. Evolution is grouped by UTC hour in SQL and bucketed into the user's IANA zone in Java (MySQL has no named time zones loaded). The all-users average is hidden below `opo.estadisticas.minimo-usuarios-media` distinct users.
- *Moderation* (`ServicioModeracion`): `POST /api/v1/preguntas/{id}/reportes` (one per user and question; not on one's own); when unresolved reports reach `opo.moderacion.reportes-para-revision` (3) an ACTIVA question becomes EN_REVISION. Admins resolve all pending reports at once via `/api/v1/admin/revision/preguntas/{id}/resolver`: DESCARTADO, CORREGIDA (requires a newer version, created with the normal PUT), RETIRADA. Report and resolve lock the question row (`PreguntaRepositorio.bloquear`). Events `PreguntaEnRevision`/`PreguntaModerada` are the hook for Telegram notifications.
- *CSV import* (`ServicioImportacion`, `/api/v1/importaciones`): `LectorCsv` (UTF-8 strict, BOM, `;` or `,` auto-detected, max 5000 rows; multipart max 5 MB) → `ConversorFila` (per-column format errors) → `ServicioPregunta.validar` (business rules) → duplicate checks (exact hash vs. visible questions or earlier rows = not imported; FULLTEXT + word overlap = warning). Upload stores the lot, the original text (`importacion_fichero`) and per-row issues (`importacion_error`). `POST /{id}/confirmar` returns **202** and creates the questions on a background virtual thread (`applicationTaskExecutor` + `DelegatingSecurityContextRunnable`), each in its own transaction with origin IMPORTACION; clients poll `GET /{id}` until `IMPORTADA`. `GET /{id}/errores.csv` returns rejected rows with an `errores` column.

**API conventions:** base `/api/v1`; pagination `?pagina=&tamano=&orden=campo,asc` returned as `comun.web.Pagina`; annotate `Pageable` params with `@ParameterObject` and give every operation an explicit `operationId` (they become frontend function names). Input DTOs use boxed types (`Boolean`, `Integer`) for optional fields — Jackson 3 rejects requests missing a primitive field. Put `@Valid` on list type arguments (`List<@Valid X>`). CSV downloads return `ResponseEntity<byte[]>` with a UTF-8 BOM (Excel in Spanish needs it).

**Tests:** integration tests extend `PruebaIntegracion` (`@SpringBootTest` + MockMvc + Testcontainers, profile `test`) and obtain real sessions with `iniciarSesion(nick, CodigoRol...)` (creates the user, issues and redeems a one-time link over HTTP). Users created by nick are reused across tests in the same context, so use a per-test suffix and don't assert on global counts. Spring's test support fakes a request on the test thread; call `RequestContextHolder.resetRequestAttributes()` to simulate a background process. MockMvc does not enforce multipart size limits (the controller checks the size itself). For async work (import confirmation) poll the resource until it finishes.

## Frontend architecture

- `src/api/cliente.ts`: typed `openapi-fetch` client over the generated `esquema.d.ts`; injects the JWT and `X-Origen-Cliente: WEB` (drives audit origin), refreshes the session once on 401 (single-flight) and retries. Use `exigir(await api.GET(...))` to unwrap or throw `ErrorApi` (carries the RFC 9457 `problema`). For multipart uploads and authenticated file downloads use `subirFichero` / `descargarFichero` (same session handling, outside the typed client).
- `src/auth/sesion.ts` (Zustand): access token only in memory; refresh token + user persisted in localStorage; `restaurarSesion()` runs before first render. `RutaProtegida` requires a session and optionally a role (`rol="ADMINISTRADOR"`; without it the page shows 404, like the API).
- Routes in `src/app/App.tsx`; heavy or role-specific pages are lazy (`lazy: () => import(...)`) so they stay out of the main bundle — `/estadisticas` (ECharts), `/admin/revision`, `/importar`.
- Design system: semantic CSS tokens in `src/index.css` (`bg-fondo`, `text-texto`, `bg-marca`, `text-acierto`/`fallo`…, light + `.dark`), shadcn-style primitives in `src/componentes/ui` (`Boton`, `Tarjeta`, `Etiqueta`), fonts self-hosted via `@fontsource` (no Google Fonts, for GDPR). UI strings in `src/i18n/es.json` (i18next plurals with `_one`/`_other`). Alias `@/` → `src/`.
- Charts: ECharts tree-shaken with the SVG renderer (`componentes/Grafico.tsx`); colours come from CSS tokens converted to rgb (`lib/colores.ts`, ECharts can't parse oklch) and re-read on theme change. Always give a text/table equivalent.
- Nginx (`frontend/nginx.conf`) serves the build with a strict CSP (`script-src 'self'`, no inline scripts — the PWA registers via `injectRegister: 'script-defer'`), proxies `/api` to the backend (`client_max_body_size 6m` for imports) and sets `X-Forwarded-For` to the real client IP.

## Status

Phase 0 and phase 1 (blocks 1–7) done; `fase-1` merged into `main`. Phase 1 delivered: official content, versioned questions, random practice (`/practicar`), statistics (`/estadisticas`), reports and moderation (`/admin/revision`), rate limits and CSV import (`/importar`), Telegram login (`/entrar`, bot `@oposiciones_web_bot`). Still pending from phase 1: frontend admin/editor screens for content and own questions (today via Swagger UI). Next per the plan: phase 2 (exams: official exams, templates, timed attempts, PDF).

**Telegram** (module `telegram` + `usuario.acceso.ServicioAccesoTelegram`): the web calls `POST /api/v1/auth/telegram/iniciar` (5-minute linking token, link `t.me/<bot>?start=<token>`), the user opens the bot, `/start <token>` finds or creates the user by `chat_id`, and the bot sends a one-time login link plus a "Sí, soy yo" button. The web polls `POST /api/v1/auth/telegram/estado` and only receives the session after that confirmation (prevents session theft by sharing a link). Transport: `opo.telegram.modo` = `POLLING` (local, `getUpdates` on a virtual thread), `WEBHOOK` (production: `POST /api/v1/telegram/webhook` with `X-Telegram-Bot-Api-Secret-Token`) or `DESACTIVADO`. Bot API client is `ClienteTelegramHttp` (RestClient; never log its exceptions' causes, the token is in the URL). Tests replace it with `ClienteTelegramFalso` (registered `@Primary` in `TestcontainersConfiguration`) and drive the bot through the webhook. `AvisosTelegram` notifies question authors after moderation events. The token lives only in `.env` (`OPO_TELEGRAM_TOKEN`); never commit or print it.

**Demo data** (profile `dev`): `desarrollo/DatosDemostracion` loads `backend/src/main/resources/demo/datos-demostracion.json` on startup, idempotently (oposiciones by title, topics by `orden`, norms by BOE id, categories by name, questions by content hash), through the normal services with audit origin SISTEMA. Content comes from official sources: the 2025 INAP "normas específicas" (syllabi, positions, exam structure) and the consolidated BOE texts; every question with a legal basis was checked against the article it cites and links to `https://www.boe.es/buscar/act.php?id=<BOE-id>#<anchor>` (anchors are not always `aN`; e.g. LOPDGDD uses `a3-6` for art. 34). When adding questions, keep that standard: cite the exact article and verify the answer in the BOE text. `DatosDemostracionTest` checks the file loads cleanly and idempotently.
