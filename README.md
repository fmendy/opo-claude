# Aplicación de preparación de oposiciones

Monorepo con el backend (API REST, Spring Boot) y el frontend (React, PWA). El plan completo está en
`Plan de desarrollo – Aplicación de preparación de oposiciones-1.pdf`.

```
backend/    API REST · Java 21 · Spring Boot 4.1 · MySQL 8.4 · Flyway · Envers
frontend/   React 19 · TypeScript · Vite · Tailwind 4 · TanStack Query · PWA
docker-compose.yml           despliegue base (tipo producción)
docker-compose.override.yml  añadidos de desarrollo (se aplica solo en local)
.github/workflows/ci.yml     integración continua
```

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

**Entrar en local:** en `/entrar` hay un *acceso de desarrollo* que crea el usuario con el rol que elijas.
Solo existe con el perfil `dev`; en producción la ruta no existe (404). El acceso real por Telegram llega en la fase 1.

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

## Estado

**Fase 0 (Cimientos)** — criterio de terminado cumplido: la entidad `oposicion` tiene auditoría completa
(columnas + historial Envers con usuario, IP, origen y operación) y hay endpoints protegidos, probados de extremo a
extremo con autenticación real y MySQL real (`FaseCeroExtremoAExtremoTest`, `AccesoTest`).
