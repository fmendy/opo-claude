# Manual de operación

Cómo mantener la aplicación una vez instalada: actualizar, copias de seguridad, vigilancia, tareas
nocturnas, límites, trabajo de la administración, secretos e incidentes. La instalación (local,
preproducción y producción) está en la [guía de instalación](guia-instalacion.md); el uso de cada
papel, en la [guía de usuario](guia-usuario.md).

Todos los comandos son para producción: en preproducción añade `-p opo-pre --env-file .env.pre`.

## 1. Actualizar

```bash
# 0. Si habrá corte, avísalo antes con un aviso general (apartado 6)
# 1. Copia de seguridad (apartado 2)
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
- Con `OPO_DATOS_DEMO=true`, el arranque aplica el contenido inicial de la versión desplegada:
  crea las preguntas nuevas y corrige las existentes por su clave estable (versión nueva, con su
  historial). El registro lo resume: «Datos de demostración: N elementos nuevos y M preguntas
  actualizadas». No toca las preguntas eliminadas ni las retiradas por moderación, ni las que
  la administración haya cambiado si su entrada del fichero no ha cambiado.

## 2. Copias de seguridad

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

## 3. Vigilancia

| Qué | Cómo |
|---|---|
| Estado | `docker compose -f docker-compose.yml ps`: el backend pasa a `unhealthy` si `/actuator/health/readiness` deja de responder `UP` (incluye la base de datos) |
| Registro | `docker compose -f docker-compose.yml logs backend`. En producción, JSON en formato ECS (una línea por evento, con identificador de petición): se puede enviar tal cual a Elastic, Loki, etc. |
| Métricas | `/actuator/**` no se publica en Nginx. Con `prod` solo existen `health` e `info`; las demás exigen ser administrador |
| Disco | Volumen `opo_datos-bd` y la carpeta de copias |

Avisos que conviene vigilar en el registro: `ERROR`, `version-obsoleta` en ráfagas, 429 en
ráfagas (scraping), `Sondeo de Telegram` o `setWebhook` con fallos (Telegram caído o token
revocado) y, tras un reinicio, «interrumpida por un reinicio» (importaciones o paquetes que se
estaban aplicando: se cierran con lo que llegó a crearse y basta con volver a subir el fichero).

## 4. Tareas programadas

| Tarea | Cuándo | Qué hace | Configuración |
|---|---|---|---|
| Avisos de plazos (Telegram) | 09:00 hora de Madrid | A quien los ha activado: el día que se abre el plazo de una convocatoria de sus oposiciones, tres días antes del cierre y el último día | `OPO_AVISOS_CRON_PLAZOS` |
| Recordatorio del plan (Telegram) | Lunes, 08:00 hora de Madrid | A quien lo ha activado: los temas de la semana de su plan de estudio y los atrasados | `OPO_AVISOS_CRON_PLAN` |
| Pregunta del día (Telegram) | Cada 15 minutos | A quien la ha activado y ya ha llegado a la hora que eligió (en su zona horaria): una pregunta del repaso, o de sus oposiciones, para responder en el bot; una al día. Envía en lotes de 25 por segundo | `OPO_AVISOS_CRON_DIARIA` |
| Resumen semanal (Telegram) | Domingo, 20:00 hora de Madrid | A quien lo ha activado: respuestas, acierto, días practicados, tema más flojo y acierto cuando duda en los últimos 7 días | `OPO_AVISOS_CRON_RESUMEN` |
| Dificultad | 03:30 hora de Madrid | Reclasifica las preguntas con 30 respuestas o más | `opo.dificultad.*` |
| Conservación | 04:15 UTC | Borra tokens caducados de más de 30 días, pasa a ABANDONADO los exámenes empezados y nunca corregidos de más de 30 días y borra la IP de la auditoría de más de 365 días | `OPO_RETENCION_TOKENS_DIAS`, `OPO_RETENCION_INTENTOS_DIAS`, `OPO_RETENCION_IP_AUDITORIA_DIAS` |

Todas son idempotentes (los avisos enviados quedan anotados y no se repiten). Con una sola instancia del backend no hace falta coordinarlas; con
varias, se ejecutarían en cada una (habría que añadir un bloqueo distribuido).

## 5. Límites de peticiones

Están en memoria del backend, por IP sin sesión y por usuario con sesión. Si hay que ajustarlos
se usan variables de entorno, por ejemplo `OPO_LIMITES_CONTACTOS=10` o
`OPO_LIMITES_EXAMENESANONIMO=20` (lista completa en `PropiedadesLimites.java`). Al superarlos,
la API responde 429 con `Retry-After`.

## 6. Trabajo habitual de la administración

Desde `/admin` (el panel marca lo pendiente):

- **Revisión:** preguntas con 3 reportes o más. Se descartan los reportes, se corrige la
  pregunta o se retira.
- **Empresas:** verificar, rechazar con motivo o suspender.
- **Usuarios:** buscar cuentas por nick y suspenderlas o reactivarlas.
- **Avisos generales:** antes de un mantenimiento o para anunciar una novedad, crea un aviso con
  sus fechas en «Avisos generales»; se ve encima de todas las páginas, también sin sesión,
  solo entre esas fechas. Adelantar la fecha de fin o borrarlo lo retira al momento.
- **Derechos de autor:** aceptar (la pregunta se retira) o rechazar con motivo. Al solicitante
  se le contesta por email, fuera de la aplicación.
- **Contacto:** leer los mensajes, responder por email si lo dejaron y marcarlos como atendidos.
- **Normas:** cuando una ley cambia, «Registrar modificación» pone en revisión las preguntas que
  la citan. El autor la corrige, confirma que sigue vigente o la marca como **obsoleta** (deja de
  salir fuera de su examen oficial, donde sale con un aviso).
- **Contenido oficial:** oposiciones, temario, convocatorias (con sus datos y enlaces, que se ven
  en la ficha pública), categorías, exámenes oficiales y enlaces de interés del pie. Cuando el
  tribunal publique la puntuación mínima de un ejercicio, anótala en su editor («Nota mínima para
  superarlo», o la de cada parte): los opositores verán si con su nota lo habrían superado. En cada
  convocatoria, anota también el **plazo de solicitud** (primer y último día): la web dice si está
  abierto y los opositores que lo han pedido reciben el aviso por Telegram. En las convocatorias de
  2026 del INAP falta el último día: complétalo cuando el INAP lo publique.
- **Paquetes de contenido:** para cargar contenido preparado fuera (por ejemplo, preguntas nuevas
  generadas con `herramientas/contenido`) sin desplegar, súbelo en «Paquetes de contenido»: la vista
  previa dice qué crearía y qué cambiaría sin tocar nada; revisa los errores y los cambios campo a
  campo y aplícalo o descártalo. Solo se aplica uno a la vez; si el servidor se reinicia a medias,
  queda como «Interrumpido» y basta con volver a subirlo (lo ya aplicado aparece sin cambios).
  Antes de una carga grande, haz una copia de seguridad. «Descargar paquete» exporta el contenido
  actual, completo o de una oposición, con las correcciones hechas en la aplicación: sirve para
  llevarlo a otra instalación o devolverlo al repositorio.

## 7. Secretos e incidentes

| Situación | Qué hacer |
|---|---|
| Se ha filtrado el token del bot | En @BotFather, `/revoke` y nuevo token; cámbialo en `.env` y `up -d` |
| Se ha filtrado `OPO_JWT_SECRETO` | Cámbialo y reinicia el backend: los tokens de acceso firmados con la clave anterior dejan de valer (duran 15 minutos). Las sesiones se renuevan con su token de refresco, que no depende de esa clave |
| Hay que echar a un usuario | En `/admin/usuarios`, búscalo por nick y pulsa «Suspender» (con un motivo, que queda en su historial). Ya no puede entrar ni renovar la sesión; el token de acceso que tenga caduca en 15 minutos como mucho. «Reactivar» lo deshace. Un administrador no se puede suspender desde ahí |
| Petición de un usuario sobre sus datos (RGPD) | Lo hace él mismo en «Mi cuenta»: descargar sus datos y borrar la cuenta (se anonimiza). La conservación de las copias de seguridad debe constar en la política |
| Filtración de datos personales | Notificar a la AEPD en 72 horas si procede (art. 33 RGPD) y documentarlo |

Los textos legales (`/privacidad`, `/terminos`) están aprobados por el propietario. Si cambian,
sube `OPO_VERSION_POLITICA` para que todos los usuarios vuelvan a aceptarlos.
