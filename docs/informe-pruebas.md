# Informe de pruebas

Qué se ha probado, cómo, con qué resultado y qué queda sin cubrir. Datos de la versión 0.16.0
(2 de diciembre de 2026, rama `dependencias`). Cómo ejecutar cada tipo de prueba: [guía de desarrollo](guia-desarrollo.md#5-pruebas).

## 1. Resumen

| Tipo | Alcance | Resultado |
|---|---|---|
| Integración del backend | 156 pruebas en 52 clases, por HTTP con sesiones reales y MySQL 8.4 real | Todas correctas. Cobertura: 92,5 % de líneas (94,2 % en servicios) y 76,8 % de ramas |
| Contrato de la API | El contrato OpenAPI y el cliente tipado del frontend coinciden | Comprobado en cada CI |
| Unitarias del frontend | 85 pruebas en 37 ficheros (Vitest y Testing Library) | Todas correctas |
| Extremo a extremo | 10 recorridos con Playwright en navegador real (escritorio y móvil) | Todos correctos en local (Edge) y en la CI. Encontraron 2 fallos, ya corregidos |
| Accesibilidad | axe-core (WCAG 2.1 A y AA) en 7 pantallas públicas, con tema claro y oscuro (14 comprobaciones) | Sin infracciones graves ni críticas |
| Seguridad | Revisión según ASVS nivel 2, pruebas automáticas de permisos, aislamiento y límites, y auditoría de dependencias | 3 problemas corregidos; dependencias de producción sin vulnerabilidades conocidas |
| Carga | 20 000 preguntas, 2 000 usuarios y 1 millón de respuestas; 50 y 200 usuarios simultáneos | Con 50: mediana de 6–40 ms y p95 por debajo de 70 ms, sin errores. Con 200: sin errores |
| Revisión manual | Cada fase revisada en Edge (escritorio y móvil, tema claro y oscuro) | Ajustes de interfaz aplicados en cada fase |

Lo que falta por probar (apartado 10): accesibilidad de las pantallas con sesión, otros navegadores,
carga en un servidor de producción y una prueba de intrusión externa.

## 2. Integración del backend

Cada prueba arranca la aplicación completa (perfil `test`) contra un MySQL 8.4 real en
Testcontainers, con las mismas migraciones Flyway que producción. Entra por HTTP con MockMvc y
con sesiones reales: crea el usuario, emite un enlace de un solo uso y lo canjea, así que también
pasa por la seguridad, la validación y la serialización. Telegram se sustituye por un cliente
falso.

| Área | Clases (pruebas) | Qué cubren |
|---|---|---|
| Acceso y seguridad | `AccesoTest` (3), `UsuariosAdminTest` (2), `FaseCeroExtremoAExtremoTest` (7), `SoloAdministradoresTest` (1), `LimitesTest` (2), `TelegramTest` (5), `PracticaBotTest` (5), `PreguntaDiariaYResumenTest` (3), `AvisosProgramadosTest` (1) | Enlaces de un solo uso, rotación y reutilización de tokens de refresco, auditoría completa de punta a punta, **todos** los endpoints `/admin/**` con 401 sin sesión y 403 para opositor y empresa, límites de peticiones con 429 y `Retry-After`, webhook con secreto y confirmación «Sí, soy yo»; plazos de solicitud con fechas y avisos programados (solo a quien los activa, con Telegram y la oposición elegida, sin repetirse); suspensión de cuentas (sin sesión ni acceso nuevo, auditada con su motivo; no a uno mismo ni a otro administrador); práctica desde el bot (solo con cuenta de la web activa y la política aceptada, «Dudo», respuesta única por botón, caducidad a las 24 h, botones de otro chat, canal TELEGRAM en estadísticas y exportación), pregunta del día a la hora local una vez al día y no sin la política aceptada, resumen semanal (acierto, días, tema más flojo y dudas) sin repetirse, y preferencias con hora y zona |
| Contenido | `ContenidoOficialTest` (4), `PreguntasTest` (5), `VigenciaYDuplicadosTest` (2), `NormalizadorPreguntaTest` (4), `BarajadorOpcionesTest` (3) | Oposiciones, temario, convocatorias, permisos sobre preguntas, versiones, una sola opción correcta, vigencia tras cambiar una norma, duplicados, barajado |
| Estudio | `PracticaTest` (6), `PlanEstudioTest` (2), `CalendarioYCoberturaTest` (2), `DudasTest` (3), `RepasoYPracticaIntensivaTest` (3), `EstudioDirigidoTest` (3), `SesionesEstudioTest` (1), `FiltrosPracticaTest` (1), `RepasoTest` (4), `LeitnerTest` (5), `PersonalTest` (3), `EstadisticasTest` (4), `ProgresoTest` (3), `RachaTest` (2), `DificultadTest` (2) | Sorteo y corrección sin revelar la solución, cajas de Leitner, las que más le cuestan por tiempo de respuesta, marcadores y notas, estadísticas por dimensión y zona horaria, rachas, medallas, dificultad automática, «mis oposiciones» y plan de estudio (reparto por semanas, marcar temas, nuevo reparto al cambiar la fecha, aislamiento entre usuarios y exportación), cobertura de cada tema del plan, calendarios .ics del plazo y del plan (escapado, plegado, avisos, 422 sin fechas, plan ajeno 404), marca «Dudo» (un acierto dudoso no sube de caja, guardado y comprobación en exámenes, nota dejando en blanco las dudosas, calibración y recomendación con la puntuación del último ejercicio), tope diario y «solo fallos» del repaso, solo preguntas nuevas y cobertura, práctica por norma y artículo, examen con mis falladas, dudosas o temas flojos (no se guarda como plantilla), cuaderno de errores y horas de estudio (sesiones, resumen por día con el tiempo respondiendo, minutos por tema en el plan, aislamiento y exportación), y filtros de práctica guardados (nombre único que sustituye, sin las preguntas excluidas, máximo, aislamiento y exportación) |
| Exámenes | `ExamenOficialTest` (3), `SimulacroYNotaMinimaTest` (2), `IntentoTest` (5), `PlantillaTest` (2), `PdfExamenTest` (4) | Secciones y supuestos, simulacro con tiempo, corrección idempotente, nota con puntuación propia por sección, plantillas fijas y aleatorias, simulacro con la estructura por temas de un ejercicio oficial, nota mínima del ejercicio y de cada parte, PDF leído de vuelta (numeración, orden de opciones, fundamento legal, aviso de normativa no vigente) |
| Importación | `ImportacionTest` (3), `FormatosTest` (4), `FormatosImportacionTest` (7) | CSV de 1 000 filas con errores por fila, cierre al arrancar de una importación interrumpida por un reinicio, Excel, Aiken y GIFT, exportación de ida y vuelta |
| Moderación | `ModeracionTest` (5), `SolicitudRetiradaTest` (1) | Reportes, cola de revisión con bloqueo de fila, retirada por derechos de autor |
| Empresas | `EmpresasTest` (1), `GruposTest` (2), `AislamientoEmpresasTest` (3), `FavoritasYAsignacionesTest` (1), `EstadisticasGrupoTest` (1), `IdentificadorFiscalTest` (2) | Verificación, grupos e invitaciones, **aislamiento entre empresas** (preguntas, categorías, plantillas y resultados de otra empresa responden 404), estadísticas solo de preguntas propias y desde el alta, NIF/NIE/CIF |
| Privacidad | `PrivacidadTest` (4), `RetencionTest` (2) | Consentimiento versionado, exportación JSON y CSV (también en ZIP con el visor `index.html`, que no deja que un texto cierre el bloque de datos), baja con anonimización (también en el historial de auditoría), plazos de conservación, cabeceras y actuator |
| Portal | `PortalTest` (3), `AvisosTest` (1) | Catálogo con filtros, ficha, enlaces de interés, contacto, avisos generales (solo los vigentes, también sin sesión; fechas, HTML, versión y permisos), preguntas obsoletas fuera de la práctica y dentro de su examen |
| Contenido inicial | `DatosDemostracionTest` (4) | Las seis oposiciones con sus temarios y sus 20 convocatorias (las de ingreso libre y promoción interna de 2025 y 2026 de los cinco cuerpos del INAP y la de 2025 del Cuerpo Técnico de Hacienda), las 3 280 preguntas, los 15 ejercicios oficiales (13 del INAP y 2 de la AEAT) con sus imágenes y las veintiuna plantillas pasan todas las validaciones y se cargan una sola vez; la ficha del Cuerpo Técnico de Hacienda y su simulacro de 100 preguntas funcionan; una pregunta corregida en el fichero actualiza la misma pregunta (versión nueva, sin duplicarla), una carga sin cambios no toca nada, una pregunta sin clave se adopta por su contenido y las claves del fichero son coherentes |
| Paquetes de contenido | `PaquetesTest` (4) | Exportar e importar en la misma instalación no cambia nada; varias convocatorias por oposición (una de promoción interna con parte del temario y un examen que cuelga de ella), puesta al día de temas y convocatorias cuando cambia el paquete y respeto de lo editado después en la aplicación; la vista previa detecta la pregunta modificada campo a campo, la nueva y la errónea sin cambiar nada; al aplicar se actualiza la misma pregunta, la nueva queda a nombre del sistema y la revisión lleva el paquete y el administrador; rechazo de ficheros no válidos y solo para administradores |
| Contrato | `ContratoOpenApiTest` (1) | Exportación del contrato OpenAPI |

### Cobertura (JaCoCo)

| Medida | Valor |
|---|---|
| Líneas, total | 92,5 % (8 313 de 8 991) |
| Líneas, clases `Servicio*` (mínimo exigido: 80 %) | 94,2 % |
| Ramas | 76,8 % |
| Servicios con menos cobertura | `ServicioEnlaces` 82 %, `ServicioRetencion` 83 %, `ServicioBot` 87 %, `ServicioExamenOficial` 87 %, `ServicioImagenes` 88 % |
| Paquete con menos cobertura | `telegram` 60 %: el cliente HTTP real de Telegram no se ejecuta en las pruebas, que usan uno falso |

La suite completa tarda unos 5 minutos. El MySQL de las pruebas guarda los datos en memoria y no
espera a escribir en disco en cada commit (`TestcontainersConfiguration`), lo que la hace bastante más rápida
sin cambiar lo que se prueba. Lo más lento son las clases que arrancan una configuración propia de la
aplicación o mueven volumen: `DatosDemostracionTest` (unos 2 minutos: carga las 3 280 preguntas del contenido
inicial, cada una en su transacción), `ImportacionTest` (49 s, importa 1 000 preguntas),
`ContenidoOficialTest` (42 s) y `LimitesTest` (18 s, con los límites activados).

## 3. Contrato de la API

`ContratoOpenApiTest` exporta el contrato OpenAPI del backend; el frontend genera de él sus tipos
(`esquema.d.ts`) y la CI falla si el fichero subido no coincide con el regenerado. Así, un cambio
en un DTO que rompa la web se detecta al compilar el frontend (`tsc`), no en producción.

## 4. Unitarias del frontend

Vitest con jsdom y Testing Library, con la API simulada. Se busca cada elemento por su rol y su
nombre accesible, lo que de paso comprueba la accesibilidad básica.

| Zona | Ficheros (pruebas) |
|---|---|
| Práctica y preguntas | `TarjetaPregunta` (7): incluida la marca «Dudo», `ElegirMotivo` (1), `bloque` (2): bloques de práctica, `temporizador` (3), `hoy` (2): tareas del día por prioridad, `primerosPasos` (3): pasos y filtros guardados o recordados, `MetadatosPregunta` (3), `AccionesPersonales` (1), `FormularioReporte` (2), `ListaSeleccion` (1), `repaso` (2) |
| Exámenes | `HojaExamen` (7): incluida la marca «Dudo» en la hoja y el índice, `BuscadorPreguntas` (1), `ResultadoExamen` (3): nota mínima del ejercicio y por partes |
| Plan, plazos y mis oposiciones | `plazos` (2): plazo por abrir, abierto, último día, cerrado y sin fecha de fin; `Plan` (1): semanas, atrasados, cobertura de cada tema (sin preguntas o con pocas) y marcar un tema; `MisOposiciones` (1): «La preparo» |
| Editor e importación | `EditorPregunta` (5), `Importar` (2) |
| Cuenta y acceso | `EntrarConTelegram` (2), `Cuenta` (3): incluida la pregunta del día con la zona del navegador y su hora, `Progreso` (2), `ListaGrupos` (2) |
| Empresas | `Empresa` (2), `Grupo` (1), `MisGrupos` (2), `ResultadosGrupo` (1), `admin/Empresas` (1) |
| Portal y legal | `Portal` (4), `AvisosGenerales` (2): se ven y se recuerdan los cerrados hasta que cambian, `SolicitudRetirada` (3) |
| Administración | `admin/Paquetes` (1): subida, vista previa y aplicación; `admin/Usuarios` (1): búsqueda y suspensión con motivo; `admin/Avisos` (1): alta entre dos fechas |
| Rutas | `Rutas` (1): toda ruta `admin…` exige el rol de administrador |

## 5. Extremo a extremo (Playwright)

Navegador real contra la aplicación completa (backend, MySQL y web), con los usuarios de prueba
del perfil `dev`:

| Recorrido | Qué comprueba |
|---|---|
| Practicar sin cuenta | Pregunta, corrección y siguiente |
| Catálogo de oposiciones | Filtro por nivel, ficha con convocatorias y temario, enlace a la práctica |
| Pie | Enlaces de interés, versión, contacto |
| Examen oficial sin cuenta | Responder, corregir y ver la nota |
| Examen del opositor | Modo estudio, corrección, aparece en su inicio; no puede entrar en administración |
| Empresa | Ve su academia |
| Cabecera | Cabe entera a 1280 px con todas las secciones del administrador |
| Contacto | El mensaje de un anónimo llega a la bandeja de administración y se atiende |
| Enlaces de interés | El administrador crea una categoría y un enlace, aparecen en el pie y los borra |
| Móvil | Barra inferior, oposiciones desde el pie y sin desbordamiento horizontal |
| Accesibilidad | axe-core en inicio, práctica, oposiciones, exámenes, contacto, entrar y privacidad, con tema claro y oscuro; falla con infracciones graves o críticas |

**Fallos que encontró**, que las pruebas unitarias no veían porque simulan la API:

1. Al atender un mensaje o borrar un enlace, el servidor respondía 204 y la pantalla no se
   actualizaba: el cliente trataba la respuesta vacía como error.
2. Con todas las secciones del administrador, la cabecera no cabía a 1280 px y el botón de
   salir quedaba fuera.

Se ejecutan en local con Edge y en la CI con Chromium, levantando la pila con Docker.

## 6. Seguridad

### Revisión (OWASP ASVS nivel 2)

| Área | Resultado |
|---|---|
| Autenticación | Sin contraseñas (Telegram y enlaces de un solo uso). Tokens de acceso JWT de 15 minutos; tokens de refresco opacos que rotan y se guardan como resumen SHA-256; reutilizar uno ya rotado revoca el dispositivo. El inicio por Telegram exige confirmar «Sí, soy yo» para que no se pueda robar la sesión compartiendo un enlace |
| Autorización | Reglas por URL más `@PreAuthorize` y comprobación de propiedad. Un recurso ajeno responde 404. Prueba que recorre todos los endpoints de administración; aislamiento entre empresas probado |
| Entrada | Validación de DTO; el texto de los usuarios rechaza etiquetas HTML (`TextoSeguro`); URLs solo `http(s)`; SQL siempre con parámetros |
| Salida y navegador | CSP estricta sin scripts en línea, HSTS, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, `frame-ancestors 'none'`; fuentes alojadas en la propia web (sin Google Fonts) |
| Abuso | Límites por IP y por usuario en el acceso, la práctica, los exámenes, los reportes, las importaciones, la exportación de datos, la retirada y el contacto. La IP real la fija Nginx, así que el cliente no puede falsearla |
| Secretos | Solo por variables de entorno; el backend no arranca sin clave JWT; el secreto del webhook de Telegram se compara en tiempo constante; nunca se escriben en el registro excepciones que contengan el token del bot |
| Datos personales | Consentimiento versionado, exportación y baja con anonimización, plazos de conservación, IP de auditoría borrada al año |

**Problemas encontrados y corregidos:**

1. Sin perfil indicado, el backend arrancaba en `dev`, con el acceso sin contraseña. Ahora no hay
   perfil por defecto.
2. En producción se publicaban el contrato OpenAPI y las métricas de actuator, visibles para
   cualquier usuario con sesión. Ahora no se publican y actuator, salvo `health` e `info`, exige
   ser administrador.
3. El service worker se servía sin cabecera CSP. Ahora la tiene.

**Dependencias:**

- `npm audit`: 0 vulnerabilidades en las dependencias de producción. Hay 6 (2 bajas y 4
  moderadas) en herramientas de compilación del PWA (`workbox-build` → `glob`/`minimatch`), que
  no llegan a lo que se despliega.
- Maven: OWASP Dependency-Check cada semana en `.github/workflows/dependencias.yml` (falla con
  CVSS 7 o más en dependencias de ejecución), junto con `npm audit --omit=dev`. Dependabot avisa
  de actualizaciones en ambos.

**Incidencia operativa:** el token del bot de Telegram se compartió durante el desarrollo
(nunca se ha subido al repositorio). Hay que regenerarlo antes de publicar.

## 7. Carga

Se ejecutó en un portátil con todo en Docker: el generador de carga, MySQL y el backend en la
misma máquina, así que las cifras son conservadoras. Datos: 20 000 preguntas, 2 000 usuarios y
1 000 000 de respuestas. Cada usuario virtual mezcla práctica (55 %), estadísticas, evolución,
progreso, repaso y sus exámenes. Detalle en `carga/README.md`.

| Escenario | Peticiones/s | Errores | Mediana | p95 |
|---|---:|---:|---:|---:|
| 50 usuarios, antes de optimizar | 35 | 0 | 0,5–0,6 s (estadísticas 3,9 s) | hasta 5,4 s |
| **50 usuarios, después** | **113** | **0** | **6–40 ms** | **< 70 ms** |
| 200 usuarios, después | ~250 | 0 | ~200 ms | 1,5–1,9 s (máquina saturada) |

**Problemas que encontró:**

1. La media de todos los usuarios recorría el millón de respuestas en cada visita. Ahora se
   guarda en caché 10 minutos.
2. El progreso por oposición recorría todo el banco de preguntas. Ahora usa totales en caché y
   aciertos por índice.
3. Con 200 usuarios había interbloqueos al crear la fila de repaso. Ahora se crea con
   `INSERT IGNORE` antes de bloquearla.

## 8. Revisión manual

- **En el navegador:** cada fase se revisó en Edge (escritorio y vista de móvil, tema claro y
  oscuro) con los tres papeles de prueba. De ahí salieron correcciones de interfaz, por ejemplo:
  - el buscador del editor de plantillas;
  - los mensajes de error que ahora nombran la pregunta;
  - el formulario de retirada con el enunciado en solo lectura;
  - «Mis exámenes».
- **PDF:** los exámenes en PDF se revisaron página a página (paso de página, tablas de los
  supuestos y coherencia entre examen y soluciones).
- **Datos de demostración:** las preguntas con fundamento legal se contrastaron con el artículo
  que citan en el texto consolidado del BOE.

## 9. Contenido inicial

Además de las pruebas automáticas, cada pregunta propia con fundamento legal pasa por un script
que comprueba que su cita literal está en el texto **vigente** del artículo citado. El texto se
descarga de la API de datos abiertos del BOE, la misma fuente que enlaza la pregunta. El script
rechaza además las preguntas con opciones repetidas o con longitudes no admitidas, y las preguntas
duplicadas. Resultado: 756 preguntas del Cuerpo Técnico de Hacienda sin ningún error, entre ellas
Código Civil (218), Ley General Tributaria (74), Ley de Sociedades de Capital (43), Ley del IRPF (39), Código de
Comercio (36), Ley 39/2015 (33), Ley del IVA (32), Constitución (25) y Ley del Impuesto sobre Sociedades (23). Las 108 de
Economía y Contabilidad no
citan norma: se contrastaron con el material oficial de apoyo de la AEAT.

## 10. Lo que no se ha probado y recomendaciones

| Laguna | Riesgo | Recomendación |
|---|---|---|
| Accesibilidad de las pantallas con sesión | axe solo revisa las públicas (cada papel entra una vez por ejecución) | Añadir axe a los recorridos con sesión de `usuarios.e2e.ts`; revisión con lector de pantalla |
| Firefox y Safari | Diferencias de CSS o de PWA | Añadir proyectos `firefox` y `webkit` a Playwright |
| Carga en un servidor real | Las cifras del portátil no son las de producción | Repetir `carga/` en preproducción con el tamaño esperado |
| Prueba de intrusión externa y DAST | Fallos que no detecta una revisión interna | OWASP ZAP contra preproducción antes de abrir; auditoría externa si se manejan muchos datos |
| Análisis semanal de dependencias | Sin `NVD_API_KEY`, la descarga de la base del NVD es muy lenta | Crear el secreto en GitHub y revisar la primera ejecución |
| Telegram real | El cliente HTTP real no está en las pruebas automáticas | Prueba manual del inicio de sesión, los avisos y la práctica desde el bot en preproducción con un bot propio |
| Restaurar una copia de seguridad | Copias que no se pueden restaurar | Simulacro de restauración periódico |
