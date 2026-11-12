# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Web app to prepare Spanish public-service exams (*oposiciones*): question bank, exams, statistics, spaced repetition. The authoritative spec is `Plan de desarrollo – Aplicación de preparación de oposiciones-1.pdf` (6 phases; business rules in §2, data model in §4, permissions matrix in §5, features in §7). `README.md` records every deliberate deviation from that plan in the "Decisiones respecto al plan" table — add a row there whenever you deviate.

Monorepo: `backend/` (Java 21, Spring Boot 4.1, MySQL 8.4, Flyway, Hibernate Envers) and `frontend/` (React 19, TypeScript 7, Vite 8, Tailwind 4, TanStack Query, PWA). Everything (code identifiers, tables, columns, Javadoc, commit messages, UI text) is in **Spanish**, with no accents or ñ in technical names (`anio`, not `año`).

## Commands

Backend (run from `backend/`; on Windows use `mvnw.cmd`). Tests need Docker running (Testcontainers starts a real `mysql:8.4`).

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
npm run api:generar    # regenerate src/api/esquema.d.ts from backend/target/openapi/openapi.json
```

The OpenAPI contract is exported by a backend **test** (`ContratoOpenApiTest` → `backend/target/openapi/openapi.json`), not by a running server. After changing any endpoint/DTO: run backend tests, then `npm run api:generar`, and commit the regenerated `esquema.d.ts` — CI fails if it is stale. `openapi-typescript` runs via pinned `npx` because it needs TypeScript 5 and the project uses TypeScript 7.

Full stack: `cp .env.example .env` then `docker compose up --build`. The compose project is named **`opo`** on purpose — the developer has another, unrelated compose project called `oposiciones` on this machine; never rename it back. The override file (auto-applied locally) adds dev profile, Vite hot reload (:5173), Nginx build (:8000), Adminer (:8081), Mailpit (:8025).

Local login without Telegram: `POST /api/v1/auth/desarrollo/enlace {"nick","roles"}` (only exists when `opo.seguridad.acceso-desarrollo-habilitado=true`, i.e. profile `dev`), or the "Acceso de desarrollo" form at `/entrar`. Admins are only created from the backend: set `OPO_ADMIN_NICK` and the startup log prints a one-time login link.

## Backend architecture

Modular monolith, package per module under `es.oposiciones`: `comun` (shared infra), `auditoria`, `catalogo`, `usuario` (+ `usuario.acceso`), `oposicion` (oposiciones, convocatorias), `contenido` (temas, categorías, normas, temario de convocatoria), `pregunta`. Also `estudio` and `moderacion`. Planned modules from the plan: `examen`, `empresa`, `telegram`, `importacion`. Layering: controller → `Servicio*` → repository; entities never leave the API (records DTOs, MapStruct or a hand-written `*Mapper`).

**Avoid package cycles between modules.** When module A must block a delete in module B that A depends on, B publishes a synchronous event before deleting and A's `@EventListener` throws `ErrorNegocio` to veto it (`OposicionAEliminar`, `EventosContenido.TemaAEliminar/CategoriaAEliminar`, `VetosPregunta`). Dependency direction today: `pregunta → contenido → oposicion → catalogo`.

**Entities and auditing (two layers):**
- Business entities extend `EntidadAuditable` (id, `creado_por`, `fecha_creacion`, `modificado_por`, `fecha_modificacion`, `@Version version`) or `EntidadBorrable` (adds `eliminado`/`fecha_eliminacion` plus `comprobarVersion(Long)`). All are `@Audited` (Envers → `<tabla>_aud`, revision table `revision_auditoria` with user, IP, origin, motive filled by `ListenerRevisionAuditoria`).
- Soft-deletable entities declare their own `@SQLDelete(... WHERE id = ? AND version = ?)` + `@SQLRestriction("eliminado = 0")`, and services call `marcarEliminada(now)` **before** `repository.delete()` so Envers stores the final state.
- Clients must send the `version` they read on PUT; services call `comprobarVersion` → 409 `version-obsoleta`.
- Change origin outside an HTTP request (imports, bot, jobs): `ContextoAuditoria.ejecutar(OrigenCambio.X, motivo, () -> ...)`. No authenticated user ⇒ revision is signed by user id 1 (`sistema`).
- To expose an entity in `GET /api/v1/admin/auditoria/{entidad}/{id}`, publish a `RegistroAuditable` bean (see the `ConfiguracionAuditoria*` classes).

**Flyway migrations** (`backend/src/main/resources/db/migration`, `ddl-auto: validate`): every table and column has a Spanish `COMMENT`; tables singular snake_case, catalogs `cat_*`, PK `id BIGINT`, FK `<tabla>_id`, booleans as `BOOLEAN` (not `TINYINT(1)`), timestamps `DATETIME(6)` in UTC. Create each entity's `_aud` table in the same migration (no `version` column in `_aud`). **If a migration seeds rows into a table that gets an `_aud` table, also insert those rows into `_aud` with `revision_id = 1, tipo_revision = 0`** — otherwise Envers can't rebuild historical revisions that reference them (500 in history). Never edit an applied migration; add a new one.

**Catalogs:** seeded with fixed ids in V1. Two patterns: catalogs that admins may edit/that need entities extend `CatalogoBase` with a `RepositorioCatalogo` (`exigir(codigo, nombre)` → 422 `valor-catalogo-desconocido`); status/type catalogs the code interprets are Java enums implementing `ValorFijo` with an `@Converter(autoApply = true)` (see `CatalogosPregunta`). Enum ids must match the V1 seed. `GET /api/v1/catalogos/{nombre}` serves any catalog via a whitelist in `ServicioCatalogo`.

**Errors:** throw `ErrorNegocio` (factories `noEncontrado`, `versionObsoleta`, `reglaIncumplida(codigo, msg)` → 422, `credencialesInvalidas`). `ManejadorErrores` renders RFC 9457 `application/problem+json` with a stable `codigo` property; security 401/403 are rendered by `ManejadorProblemasSeguridad`. Tests assert on `$.codigo`.

**Security:** stateless JWT (HS256 via Spring Security resource server; 15 min access token, claims `sub`=user id, `nick`, `roles`) + opaque rotating refresh tokens stored as SHA-256 (`Tokens`); reusing a rotated refresh token revokes the whole `dispositivo`. One-time login links (`token_acceso`) are also stored hashed. Coarse rules by URL in `ConfiguracionSeguridad` (public GETs listed explicitly; `/api/v1/admin/**` = `ADMINISTRADOR`), fine-grained `@PreAuthorize` + ownership checks in services (`UsuarioActual.id()/tieneRol()`). Resources the user may not see return 404, not 403. Public GET routes for new resources must be added to the `permitAll` list.

**Questions (`pregunta`):** `Pregunta` = stable identity + metadata (state, visibility, categories, topics; its oposición is derived from topics, never stored). Content lives in immutable `PreguntaVersion` (+ `OpcionRespuesta`, `PreguntaFundamento`); changing statement/options/explanation/legal basis creates a new version and moves `versionActual`. Exactly one correct option is enforced both in the service and by a DB unique index over a generated column. User text goes through `TextoSeguro.exigir` (rejects HTML tags; `a < b` is allowed). Correct answers must never be sent to clients before correction (plan §7.1/§10).

**API conventions:** base `/api/v1`; pagination `?pagina=&tamano=&orden=campo,asc` returned as `comun.web.Pagina`; annotate `Pageable` params with `@ParameterObject` and give every operation an explicit `operationId` (they become frontend function names). Input DTOs use boxed types (`Boolean`, `Integer`) for optional fields — Jackson 3 rejects requests missing a primitive field. Put `@Valid` on list type arguments (`List<@Valid X>`).

**Tests:** integration tests extend `PruebaIntegracion` (`@SpringBootTest` + MockMvc + Testcontainers, profile `test`) and obtain real sessions with `iniciarSesion(nick, CodigoRol...)` (creates the user, issues and redeems a one-time link over HTTP). Users created by nick are reused across tests in the same context, so don't assert on global counts. Spring's test support fakes a request on the test thread; call `RequestContextHolder.resetRequestAttributes()` to simulate a background process.

## Frontend architecture

- `src/api/cliente.ts`: typed `openapi-fetch` client over the generated `esquema.d.ts`; injects the JWT and `X-Origen-Cliente: WEB` (drives audit origin), refreshes the session once on 401 (single-flight) and retries. Use `exigir(await api.GET(...))` to unwrap or throw `ErrorApi` (carries the RFC 9457 `problema`).
- `src/auth/sesion.ts` (Zustand): access token only in memory; refresh token + user persisted in localStorage; `restaurarSesion()` runs before first render.
- Design system: semantic CSS tokens in `src/index.css` (`bg-fondo`, `text-texto`, `bg-marca`, `text-acierto`/`fallo`…, light + `.dark`), shadcn-style primitives in `src/componentes/ui` (`Boton`, `Tarjeta`, `Etiqueta`), fonts self-hosted via `@fontsource` (no Google Fonts, for GDPR). UI strings in `src/i18n/es.json`. Alias `@/` → `src/`.
- Nginx (`frontend/nginx.conf`) serves the build with a strict CSP (`script-src 'self'`, no inline scripts — the PWA registers via `injectRegister: 'script-defer'`) and proxies `/api` to the backend.

## Status

Phase 0 done. Phase 1 on branch `fase-1`: block 1 (official content) and block 2 (versioned questions) done backend-only; block 3 (random question + correction, `/practicar` screen) block 4 (statistics, `/estadisticas` screen) and block 5 (reports and moderation, `/admin/revision` screen) done end to end. Pending: Bucket4j rate limits, CSV import, Telegram login, and admin/editor frontend screens.

Practice flow: `POST /api/v1/preguntas/aleatoria` (sorting in `ServicioPreguntaAleatoria`: COUNT + `SecureRandom` OFFSET over the `VisibilidadPreguntas` spec — reuse that spec for anything that lists visible questions) and `POST /api/v1/preguntas/{id}/corregir` (in module `estudio`; corrects by option id against the version shown, saves `respuesta_usuario` only when a JWT is present). Both are public; a Bearer token, if sent, is still validated. Moderation (module `moderacion`, `ServicioModeracion`): `POST /api/v1/preguntas/{id}/reportes` (one per user and question; the author can't report their own); when unresolved reports reach `opo.moderacion.reportes-para-revision` (3) an ACTIVA question becomes EN_REVISION and disappears from practice. Admins resolve all pending reports at once in `/api/v1/admin/revision/preguntas/{id}/resolver`: DESCARTADO (back to ACTIVA), CORREGIDA (requires a newer version, created with the normal PUT), RETIRADA. Both report and resolve lock the question row (`PreguntaRepositorio.bloquear`). Dependency direction: `moderacion → pregunta`. Statistics (`ServicioEstadisticas`, `GET /api/v1/estadisticas/{resumen,categorias,temas,oposiciones,evolucion}`) are native SQL over `respuesta_usuario` via `JdbcClient`; a question counts once per category/topic and once per oposición. Evolution is grouped by UTC hour in SQL and bucketed into the user's IANA zone in Java (MySQL has no named time zones loaded). The all-users average is hidden below `opo.estadisticas.minimo-usuarios-media` distinct users. Frontend charts use ECharts (tree-shaken, SVG renderer, `componentes/Grafico.tsx`; colours from CSS tokens via `lib/colores.ts`), and the page is lazy-loaded so ECharts stays out of the main bundle. In profile `dev`, `DatosDemostracion` seeds a sample oposición with real Constitution questions when the DB has no oposiciones.
