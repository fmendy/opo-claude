# Guía de desarrollo

Cómo está hecha la aplicación y cómo añadir o cambiar algo sin romper sus reglas. Para preparar el
entorno, mira la [guía de instalación](guia-instalacion.md#2-local). `CLAUDE.md` tiene el detalle
técnico más fino (en inglés, pensado también para asistentes de código) y [decisiones](decisiones.md),
los desvíos respecto al plan con su motivo.

## 1. Mapa del repositorio

```
backend/                         API REST (Java 25, Spring Boot 4.1, MySQL 8.4)
  src/main/java/es/oposiciones/  un paquete por módulo (apartado 2)
  src/main/resources/
    db/migration/                migraciones Flyway (V1, V2…; nunca se editan las ya aplicadas)
    demo/                        contenido inicial (generado por herramientas/contenido)
    application*.yml             configuración común, dev y prod
  src/test/java/…                pruebas de integración con MySQL real (Testcontainers)
frontend/                        web (React 19, TypeScript, Vite, Tailwind 4, PWA)
  src/api/                       cliente tipado y esquema generado del contrato OpenAPI
  src/paginas/  src/componentes/ pantallas y piezas reutilizables
  src/lib/  src/i18n/es.json     lógica sin interfaz y textos
  e2e/                           Playwright: pruebas y generador de la guía de usuario
  public/guia-usuario.pdf        guía descargable desde el pie (generada)
docs/                            plan, decisiones, instalación, operación, desarrollo, pruebas y guía de usuario
carga/                           prueba de carga (siembra SQL y script Python)
herramientas/contenido/          generación del contenido inicial (INAP y Hacienda) y verificación contra el BOE
.github/workflows/               integración continua (ci.yml) y análisis semanal de dependencias (dependencias.yml)
```

## 2. Arquitectura del backend

Monolito modular: un paquete por módulo bajo `es.oposiciones` y, dentro de cada uno, la capa
controlador → `Servicio*` → repositorio. Las entidades nunca salen por la API: se convierten en
DTO (`record`).

| Módulo | Contenido |
|---|---|
| `comun` | Errores (RFC 9457), seguridad (JWT, límites), paginación, utilidades, ficheros de calendario (`Calendario`, iCalendar) |
| `auditoria` | Historial de cambios (Envers) y su consulta |
| `catalogo` | Tablas `cat_*` |
| `usuario` | Usuarios, acceso (enlaces de un solo uso, Telegram), consentimiento, suspensión desde la administración |
| `oposicion`, `contenido` | Oposiciones, convocatorias (y el calendario de su plazo), temario, categorías, normas |
| `pregunta` | Preguntas con versiones, visibilidad, duplicados, vigencia |
| `estudio` | Práctica (por norma y artículo, solo preguntas nuevas, filtros guardados), repaso (con tope diario y «solo fallos»), marca «Dudo» y su calibración, cuaderno de errores, horas de estudio, estadísticas, progreso, dificultad, «mis oposiciones» y plan de estudio (con su calendario) |
| `examen` | Exámenes oficiales, plantillas (también con las falladas, dudosas o temas flojos del usuario), intentos, PDF |
| `moderacion` | Reportes y solicitudes de retirada |
| `importacion` | Importar y exportar (CSV, Excel, Aiken, GIFT) |
| `empresa` | Empresas, grupos, invitaciones, estadísticas de grupo |
| `privacidad` | Exportar datos, baja de cuenta, plazos de conservación |
| `portal` | Catálogo público de oposiciones, enlaces de interés, contacto |
| `telegram` | Bot (acceso, práctica con `/repaso`, `/practicar` y `/hoy`) y avisos |
| `paquete` | Paquetes de contenido: formato, carga, vista previa e importación y exportación desde la administración |
| `desarrollo` | Datos y usuarios de demostración (solo perfil `dev`) |

**Dependencias entre módulos:** sin ciclos. Si un módulo necesita impedir un borrado en otro
del que depende, el segundo publica un evento síncrono antes de borrar y el primero lo veta con
`ErrorNegocio`. Las consultas de solo lectura entre módulos (estadísticas, recuentos) usan SQL con
`JdbcClient`. El orden de dependencias está en `CLAUDE.md`.

**Reglas que no se deben romper:**

- **Visibilidad de preguntas:** todo lo que liste o sirva preguntas usa `VisibilidadPreguntas`
  (`.sueltas()` fuera de un examen). Nunca filtres solo por «pública».
- **Respuestas:** se guardan siempre con `ServicioRespuestas.registrar` (también actualiza el
  repaso). Llevan la marca «Dudo» (`dudosa`) cuando el usuario la pone: un acierto dudoso no sube
  de caja, y las respuestas anteriores a la marca tienen `dudosa` a NULL y no cuentan en la
  calibración.
- **Soluciones:** la respuesta correcta nunca llega al cliente antes de corregir.
- **Recurso ajeno:** responde 404, no 403.
- **Permisos de empresa:** se comprueban contra la pertenencia guardada, no contra el rol del
  token, que puede tener 15 minutos de antigüedad.
- **Concurrencia:** las modificaciones envían la `version` leída y una versión obsoleta da 409.
- **Fechas** en UTC (JVM, JDBC y MySQL); el frontend las muestra en la zona del usuario. Los
  calendarios (.ics) usan eventos de día completo, que no dependen de la zona, y UID estables para
  que reimportarlos actualice los eventos.
- **Bot de Telegram:** actúa siempre en nombre del usuario del chat con `ContextoUsuario.como(…)` y
  reutiliza los servicios de la web; nunca corrige ni sortea por su cuenta. Solo atiende a chats
  vinculados a una cuenta activa con la política aceptada.
- **Cobertura de un tema:** cuenta las mismas preguntas que sirve la práctica
  (`VisibilidadPreguntas.para(usuario).sueltas().soloTest(false)`), para que el número que ve el
  usuario coincida con lo que puede practicar.

### Auditoría: cómo añadir una entidad

1. Extiende `EntidadAuditable` (rellena `creado_por`, `fecha_creacion`, `modificado_por`,
   `fecha_modificacion` y `version`) o `EntidadBorrable`, y anótala con `@Audited`.
2. En la misma migración crea la tabla espejo `<tabla>_aud` (`id`, `revision_id`, `tipo_revision`
   y las columnas auditadas, sin `version`).
3. Si la migración siembra datos, inserta también sus filas en `<tabla>_aud` con
   `revision_id = 1`; si no, Envers no podrá reconstruir las revisiones antiguas que las citen.
4. Para consultarla en `/api/v1/admin/auditoria/{entidad}/{id}`, publica un bean
   `RegistroAuditable` (ver `ConfiguracionAuditoriaOposicion`).
5. Fuera de una petición web (importaciones, bot, tareas) o para dejar un motivo:
   `ContextoAuditoria.ejecutar(OrigenCambio.X, motivo, () -> ...)`.

Los datos de uso de gran volumen o puramente técnicos no se auditan; cada caso está en
[decisiones](decisiones.md#auditoría-tablas-sin-historial).

## 3. Arquitectura del frontend

- **Rutas:** en `src/app/App.tsx`. Todas salvo la de inicio se cargan bajo demanda (`lazy`), y
  las de administración van envueltas en `RutaProtegida rol="ADMINISTRADOR"`.
- **Datos:** TanStack Query sobre el cliente tipado `api` (`openapi-fetch`).
  - `exigir(await api.GET(…))` devuelve los datos o lanza `ErrorApi`.
  - Las respuestas 204 se comprueban con `if (r.error !== undefined) exigir(r)`.
- **Navegación:** en `app/Layout.tsx`. Las páginas personales nuevas van dentro de un menú
  («Estudiar» o «Mi progreso» en escritorio; en el móvil, las hojas «Estudiar» o «Más»), no como
  enlace suelto: la barra está llena.
- **Inicio:** con sesión muestra los primeros pasos (`lib/primerosPasos.ts`) y la tarjeta «Hoy»
  (`tareasDeHoy` en `lib/hoy.ts`); si una función nueva es algo que hacer a diario, añade su
  tarea allí.
- **Preferencias del navegador:** `localStorage` solo para comodidades (últimos filtros,
  temporizador, avisos cerrados, primeros pasos), siempre dentro de `try/catch`; lo que deba
  seguir al usuario entre dispositivos va al servidor.
- **Formularios:** piezas comunes en `componentes/ui/formulario.tsx` (`Campo`, `ErrorOperacion`,
  `BotonEliminar`…).
- **Textos:** en `src/i18n/es.json`. Comprueba cada clave nueva: si falta, i18next muestra la
  clave en pantalla sin avisar.
- **Estilo:** tokens de color en `src/index.css` (tema claro y oscuro), componentes de
  `componentes/ui`, fuentes alojadas en la propia web y gráficos con ECharts, siempre con su
  tabla equivalente.
- **Accesibilidad:** nombres accesibles en botones e iconos, foco visible y navegación por
  teclado. Las pruebas buscan los elementos por rol y por nombre.

## 4. Cómo añadir una funcionalidad

1. **Base de datos:** una migración nueva `V<n>__descripcion.sql`, con `COMMENT` en la tabla y
   en cada columna.
   - Si la entidad se audita, crea su tabla `<tabla>_aud` en la misma migración. Si además la
     migración siembra filas, insértalas también en `_aud` con `revision_id = 1`.
   - Nunca edites una migración ya aplicada.
2. **Entidad y repositorio:** `EntidadAuditable` o `EntidadBorrable` con `@Audited`. Los datos
   de uso que no hace falta auditar van con SQL y se documentan en [decisiones](decisiones.md).
3. **Servicio:**
   - Permisos con `@PreAuthorize` y comprobación de propiedad.
   - Errores con `ErrorNegocio` y un `codigo` estable.
   - Texto del usuario pasado por `TextoSeguro.exigir`.
4. **Controlador:** con `operationId` explícito, que será el nombre de la función en el frontend.
   - Las rutas GET públicas van en `ConfiguracionSeguridad`.
   - Si un anónimo puede abusar de ella, añade una regla en `FiltroLimitePeticiones`.
5. **Datos personales:** si la tabla guarda datos de un usuario, añádela a
   `ServicioDatosPersonales` (exportación) y a `ServicioBajaCuenta` (baja).
6. **Pruebas del backend:** una clase que extienda `PruebaIntegracion` (apartado 5).
7. **Contrato:** `./mvnw test`, después `npm run api:generar`, y sube el `esquema.d.ts`
   regenerado.
8. **Pantalla:** página, ruta, textos en `es.json` y prueba con Vitest. Si es un recorrido
   importante, también con Playwright.
9. **Documentación:**
   - Fila en [decisiones](decisiones.md), en su área, si te desvías del plan.
   - `CLAUDE.md` si cambia una regla.
   - La guía de usuario, si cambia una pantalla: edita `e2e/guia-usuario.gen.ts` y ejecuta
     `npm run guia`.

## 5. Pruebas

| Tipo | Dónde | Cómo se ejecuta |
|---|---|---|
| Integración del backend (HTTP real, MySQL real) | `backend/src/test` | `./mvnw verify` (incluye cobertura) o `./mvnw test -Dtest=Clase#metodo` |
| Unitarias del frontend | `frontend/src/**/*.test.tsx` | `npm test` |
| Extremo a extremo y accesibilidad (axe) | `frontend/e2e/*.e2e.ts` | `npm run e2e`, con la pila arrancada |
| Carga | `carga/` | ver `carga/README.md` |

Pautas:

- **Sesiones:** `iniciarSesion(nick, roles…)` crea el usuario y obtiene una sesión real. Los
  usuarios se reutilizan entre pruebas, así que usa un sufijo único y no compruebes totales
  globales.
- **Errores:** se comprueban por `$.codigo`, no por el texto.
- **Frontend:** se simula `api.GET` y `api.POST` con `vi.spyOn` y se busca por rol y nombre
  accesible.
- **Playwright:**
  - Cada papel entra una sola vez por ejecución, por el límite de accesos.
  - Lo que se crea lleva un nombre único (`unico()`) y se borra al final.
- **Cobertura:** JaCoCo exige el 80 % de líneas en las clases `Servicio*`, o la compilación
  falla.

El análisis de lo que se ha probado está en el [informe de pruebas](informe-pruebas.md).

## 6. Flujo de trabajo

- **Ramas:** una por fase o por conjunto de cambios, a partir de `main`. Commits por bloque, con
  mensajes en español.
- **Fusión:** en `main` con `--no-ff` y un mensaje «Fusiona …».
- **CI** (`.github/workflows/ci.yml`), en cada subida:
  - backend: `verify` con MySQL real;
  - frontend: contrato al día, tipos, lint, pruebas y compilación;
  - Playwright sobre la pila de Docker;
  - imágenes Docker.
- **Vulnerabilidades** (`.github/workflows/dependencias.yml`, cada lunes y a mano): OWASP
  Dependency-Check en el backend (falla con CVSS 7 o más; usa el secreto `NVD_API_KEY`) y
  `npm audit` de las dependencias de producción del frontend.
- **Versión:** la misma en `backend/pom.xml`, `frontend/package.json` y
  `frontend/package-lock.json` (las dos entradas de la raíz); sale en el pie. **Cada commit sube la
  versión menor** (`0.8.0` → `0.9.0`; el parche vuelve a 0) en esos tres ficheros y dentro del
  propio commit, así cada commit se identifica por su versión. Los commits de fusión en `main`
  («Fusiona …») no la vuelven a subir: llevan la del último commit de la rama, y es la que se
  etiqueta (`git tag v0.9.0`) si se publica. La guía de usuario muestra la versión con la que se
  generó; se regenera cuando cambia una pantalla, no en cada commit.
- **Dependencias:** Dependabot propone actualizaciones. Revisa `npm audit` y los avisos de
  Maven antes de aceptarlas. No se fusionan desde GitHub (se saltarían la subida de versión):
  se aplican juntas en una rama propia, se sube la versión, se pasan todas las pruebas y, tras
  fusionar, se cierran las propuestas con un comentario que remite a la fusión. Un cambio de
  versión de Java, Node o de una dependencia mayor va en su propia rama y se anota en
  `decisiones.md`.

## 7. Convenciones

- Todo en español: código, tablas, columnas, Javadoc, mensajes y textos de la interfaz. Los
  nombres técnicos van sin tildes ni eñe (`anio`).
- Tablas en singular y `snake_case`, catálogos `cat_*`, clave `id` BIGINT, claves foráneas
  `<tabla>_id`, booleanos `BOOLEAN`, fechas `DATETIME(6)` en UTC.
- Capas controlador → servicio → repositorio; las entidades nunca salen por la API (DTO `record`,
  MapStruct o un `*Mapper` escrito a mano).
- API bajo `/api/v1`, paginación `?pagina=&tamano=&orden=campo,asc` y errores
  `application/problem+json` (RFC 9457) con una propiedad `codigo` estable.
- En los DTO de entrada, los opcionales usan tipos envoltorio (`Boolean`, `Integer`).
- Frontend: utilidades y constantes fuera de los ficheros de componentes (`lib/`); el valor
  derivado se calcula al pintar, no en un `useEffect`.

## 8. Trampas conocidas

| Trampa | Qué pasa | Cómo evitarla |
|---|---|---|
| `ErrorNegocio` dentro de otra transacción | La transacción externa queda marcada para deshacer: 500 | Validar fuera de la transacción (como la importación) |
| Dos DTO con el mismo nombre simple | springdoc los mezcla en el contrato | Nombres únicos (`PeticionDecisionRetirada`) |
| Repositorio declarado dentro de otra clase | Spring Data no lo encuentra | Un fichero por repositorio |
| Concatenar bloques de texto (`"""`) en SQL | Se pierden espacios («fecha_creacionWHERE») | Concatenación normal o un espacio explícito |
| `exigir` con 204 | Lanza error y `onSuccess` no se ejecuta | `if (r.error !== undefined) exigir(r)` |
| Texto en elementos hermanos | El nombre accesible se junta sin espacio | `{' '}` entre ellos |
| Variables de entorno frente a `application-*.yml` | El entorno gana (p. ej. `OPO_DATOSDEMO_HABILITADO`) | Fijarlas en el override de desarrollo si hace falta |
| Muchos inicios de sesión seguidos | 429 (10 por minuto e IP) | Reutilizar sesiones en las pruebas |
| Guardar solo la marca «Dudo» de una pregunta de un intento | `RespuestaPeticion` sin `opcionId` la deja en blanco | Enviar la opción que ya tiene junto con `dudosa` (`cambios` en `lib/examenes.ts`) |
| `produces = "text/calendar"` en un `@GetMapping` | Un error 422 no se puede escribir como `application/problem+json` | No declarar `produces`; el tipo lo pone `Calendario.respuesta` |
| Heredocs de Git Bash con comillas o «» | El intérprete no los cierra («unexpected EOF») | Escribir el script en un fichero y ejecutarlo |
| Subir la versión | Si falta `package-lock.json`, `npm ci` de la CI avisa de que no coincide | Cambiar los tres ficheros a la vez (apartado 6) |
| Texto truncado dentro de una rejilla | Un título largo ensancha la columna; en el móvil la página desborda, el navegador aleja la vista y la barra inferior queda fuera | `min-w-0` en los hijos de la rejilla (`[&>*]:min-w-0`) |
| CI: 429 de Maven Central al construir la imagen | Falla `dependency:go-offline` antes de las pruebas, sin relación con el cambio | Relanzar el trabajo fallido (`gh run rerun <id> --failed`) |
