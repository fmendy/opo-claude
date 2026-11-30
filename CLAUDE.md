# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Web app to prepare Spanish public-service exams (*oposiciones*): question bank, exams, statistics, spaced repetition. The authoritative spec is `docs/plan-de-desarrollo.pdf` (6 phases; business rules in §2, data model in §4, permissions matrix in §5, features in §7, security in §10). `docs/decisiones.md` records every deliberate deviation from that plan, grouped by area — add a row in its area whenever you deviate (fix the existing row when a decision changes) — and the README's «Estado» summarizes what is done and what is pending.

Monorepo: `backend/` (Java 21, Spring Boot 4.1, MySQL 8.4, Flyway, Hibernate Envers) and `frontend/` (React 19, TypeScript 7, Vite 8, Tailwind 4, TanStack Query, PWA). Everything (code identifiers, tables, columns, Javadoc, commit messages, UI text) is in **Spanish**, with no accents or ñ in technical names (`anio`, not `año`).

What it does, by role (details per screen in `docs/guia-usuario.md`):
- **Anonymous visitor:** oposición catalogue and ficha, random practice, official exams and public templates (corrected server-side, nothing stored), contact and copyright-takedown forms, general notices.
- **Opositor** (logs in through Telegram): chosen oposiciones («mis oposiciones», the default filter), application deadlines with dates, weekly study plan up to the exam date, opt-in Telegram reminders (deadlines, weekly plan), practice with filters, spaced repetition (Leitner + SM-2, plus «the ones that take you longest»), bookmarks and notes, exams in study or timed mode with autosave, a generated mock with the structure of an official exam and the published pass mark, statistics, streaks and medals, own questions and imports (CSV, Excel, Aiken, GIFT), groups of a company, GDPR export (always zipped with a self-contained `index.html` viewer) and account deletion.
- **Empresa** (academy, verified by an admin): managers, groups and invitations, private questions, categories and templates, exams assigned to a group with a deadline, group statistics limited to its own questions.
- **Administrador:** moderation queue, oposiciones/temario/convocatorias/normas/categorías, official exams, content packages, companies, takedowns, contact inbox, footer links, difficulty ranges, user suspension and general notices.

`backend/CLAUDE.md` (architecture, modules, conventions, tests, Telegram, demo loader) and `frontend/CLAUDE.md` (client, routes, UI conventions, E2E, user guide) load when you work in those folders; read the other one too before a change that spans both.

## Commands

Backend (run from `backend/`; on Windows use `mvnw.cmd`). Tests need Docker running (Testcontainers starts a real `mysql:8.4`; on this machine Docker Desktop is a per-user install: `%LOCALAPPDATA%\Programs\DockerDesktop\Docker Desktop.exe`); the full suite takes ~5 min (it imports a large CSV and loads the whole demo data, ~3 300 questions; the test MySQL runs on tmpfs without per-commit flushes).

```bash
./mvnw verify                                   # all tests + JaCoCo check (≥80 % line coverage on Servicio* classes; fails the build)
./mvnw test -Dtest=PreguntasTest                 # one test class
./mvnw test -Dtest=PreguntasTest#permisos        # one test method
./mvnw spring-boot:run                           # profile dev (set in the plugin config); needs `docker compose up -d bd` (MySQL on host port 3307)
```

Frontend (run from `frontend/`):

```bash
npm run dev            # Vite on :5173, proxies /api to localhost:8080 (override with OPO_API_URL)
npm test               # Vitest (jsdom); single file: npx vitest run src/componentes/TarjetaPregunta.test.tsx
npm run typecheck      # tsc -b
npm run lint           # oxlint
npm run build          # production build (PWA)
npm run api:generar    # regenerate src/api/esquema.d.ts from backend/target/openapi/openapi.json
npm run e2e            # Playwright (frontend/e2e/*.e2e.ts) against the running dev stack on :5173; local runs use the installed Edge (channel msedge), CI uses Chromium
```

Docs (Spanish) in `docs/`: `decisiones.md` (deviations from the plan), `guia-instalacion.md` (local, pre, pro), `manual-operacion.md` (operations), `guia-desarrollo.md` (developer guide), `informe-pruebas.md` (test report and the **only** place for figures: questions, tests, coverage — other docs link to it instead of repeating them) and `guia-usuario.md`. `OPO_DATOS_DEMO=true` (compose → `OPO_DATOSDEMO_HABILITADO`) loads the initial content with profile `prod` (pre-production, or production's first start); the dev override forces it to `true` because an environment variable beats `application-dev.yml`.

The OpenAPI contract is exported by a backend **test** (`ContratoOpenApiTest` → `backend/target/openapi/openapi.json`), not by a running server. After changing any endpoint/DTO: run backend tests, then `npm run api:generar`, and commit the regenerated `esquema.d.ts` — CI fails if it is stale. `openapi-typescript` runs via pinned `npx` because it needs TypeScript 5 and the project uses TypeScript 7.

Full stack: `cp .env.example .env` then `docker compose up --build`. Vite in Docker polls for file changes (`OPO_VITE_SONDEO=true` in the override) because file events don't cross the Docker boundary on Windows; without it, already-loaded modules never hot-reload (after backend changes: `docker compose up -d --build backend frontend`). The compose project is named **`opo`** on purpose — the developer has another, unrelated compose project called `oposiciones` on this machine; never rename it back or touch its containers/volumes. The override file (auto-applied locally) adds dev profile, Vite hot reload (:5173), Nginx build (:8000), Adminer (:8081).

Git: one branch per phase (`fase-N`) or fix batch, committed per block, merged into `main` with `--no-ff` («Fusiona la fase N (…)») and pushed to `origin` (GitHub `fmendy/opo-claude`, private) only when the user asks. CI (`.github/workflows/ci.yml`) runs on push; `dependencias.yml` (weekly and manual) runs OWASP Dependency-Check on the backend (secret `NVD_API_KEY`) and `npm audit --omit=dev`. Delete local branches once merged.

Local login without Telegram: `POST /api/v1/auth/desarrollo/enlace {"nick","roles"}` then `POST /api/v1/auth/enlace/canjear {"token"}` (only when `opo.seguridad.acceso-desarrollo-habilitado=true`, i.e. profile `dev`), or the "Acceso de desarrollo" form at `/entrar` (Vite dev only), which also has one-click buttons for the test users `demo-admin`, `demo-empresa` (owner of the verified «Academia Demo») and `demo-opositor`, created at startup by `desarrollo/UsuariosDemostracion` in profile `dev`. Admins are only created from the backend: set `OPO_ADMIN_NICK` and the startup log prints a one-time login link. Login endpoints are rate-limited to 10/min per IP, so smoke scripts that open many sessions hit 429. In Git Bash, `curl` is a native Windows build: `-F fichero=@file` needs a relative or Windows path, not `/c/...`, and JSON with accents passed inline is mangled by the console code page — write the body to a UTF-8 file and send it with `--data-binary @file`. The local Docker database is `oposiciones` (root password in the container's `MYSQL_ROOT_PASSWORD`).

UI checks: the developer's Edge has the Claude browser extension; log in with the `/entrar` test-user buttons on http://localhost:5173 and check new screens there (screenshots work; reading the DOM with JavaScript is a fallback). Don't trigger real file downloads there without asking; check download endpoints with `fetch` from the page. New users must first accept the privacy policy (the `/entrar` buttons land on that screen once). If the machine sleeps, Docker Desktop stops and the browser session is lost: restart Docker (`docker compose up -d`) and reopen the tab group before assuming a failure. If the extension is not connected, drive the installed Edge with a throwaway Playwright script from `frontend/` (`require(process.cwd() + '/node_modules/playwright')`, `chromium.launch({ channel: 'msedge' })`, log in with the `/entrar` buttons, `page.screenshot`) kept in the scratchpad, not in the repo; use `browser.newContext()` if you also run `@axe-core/playwright`.

Windows gotchas: Python's text mode writes CRLF; when a script rewrites a tracked file, open it with `newline=''` and keep its line endings. Git Bash heredocs whose body contains quotes or `«»` can fail to parse; write the file with the editor tool instead.

**Initial content** (`backend/src/main/resources/demo/datos-demostracion.json`, loader described in `backend/CLAUDE.md`). The JSON is **generated**: never edit it by hand.
- Sources are official: the INAP "normas específicas" (syllabi, positions, exam structure) and the consolidated BOE texts. Every question with a legal basis cites the exact article, carries a literal quote of it as its explanation and links to `https://www.boe.es/buscar/act.php?id=<BOE-id>#<anchor>` (anchors are not always `aN`; e.g. LOPDGDD uses `a3-6` for art. 34). Quotes are checked by script against the current text from the BOE open-data API (`https://www.boe.es/datosabiertos/api/legislacion-consolidada/id/<BOE-id>/texto`, whose block ids are the `act.php` anchors). Keep that standard for new questions.
- Generators live in `herramientas/contenido/` (see its README): `construir_cth.py` (Cuerpo Técnico de Hacienda: oposición, questions in `preguntas/cth/*.json`, its official exams and **all** `plantillas`), `construir_inap.py` (the five INAP oposiciones, 2025 and 2026 convocatorias, base temario), `construir_advo.py` (Cuerpo General Administrativo questions in `preguntas/advo/*.json`, topic `t` = «bloque-número» of the 2026 programme, and its 2025 exams) and `construir_examenes_inap.py` (2025 exams of the other INAP bodies from `fuentes/*25_*.json`, topics reviewed by hand in `fuentes/temas/`, screenshots in `fuentes/imagenes/`). In the sources the correct option goes first and `ev` is the literal quote.
- Workflow: add questions as a new source file, run `claves.py`, then `python construir.py` (verifies both question sets with `verificar.py`, runs the four builders in order and checks a second pass changes nothing), and commit the sources with the regenerated JSON.
- Every question has a stable key (`clave` in the JSON, `c` in the sources): to fix a question, edit it in place and **never change or reuse its key**; the loader then updates that same question on the next start.
- The same format is a *content package* that admins upload at `/admin/paquetes` (preview, then apply or discard) and export (see `backend/CLAUDE.md`, «Content packages»). Keeping it as JSON (not SQL migrations) is deliberate: the loader goes through the services, so validation, versioning and audit apply, and corrections update the same question.

## Status

The README «Estado» summarizes what is done and pending (no per-block tables; git history has them); keep it and this paragraph in sync; figures live only in `docs/informe-pruebas.md`. All plan phases (0–5) are merged into `main` (phase 4's done-criteria are covered by `EstadisticasGrupoTest` and `AislamientoEmpresasTest`), together with the portal improvements, content packages, the 2025/2026 INAP convocatorias and exams, account suspension from `/admin/usuarios`, scheduled general notices from `/admin/avisos`, «mis oposiciones», study plans, the official-like mock, official pass marks, dated application deadlines, scheduled Telegram reminders, the slow-questions review and the data-export viewer (version 0.7.0, tagged `v0.7.0`). `main` is pushed to GitHub (`origin`) and its CI (including E2E and axe) passes. The version lives in `backend/pom.xml` and `frontend/package.json` (keep them equal; the footer shows it). The owner has confirmed the right to publish the INAP and AEAT official exams included in the initial content. For now the app is only used locally; the legal texts are approved. Open items if it is ever deployed (listed in the README «Estado»): the real load target, regenerating the Telegram token and the production deployment (`docs/manual-operacion.md`). Known and accepted: the `npm audit` advisories in PWA build-time dependencies (`workbox-build` → `glob`/`minimatch`); the automatic fix downgrades `vite-plugin-pwa`. New work goes on a new branch from `main`.
