# Contenido del Cuerpo Técnico de Hacienda

Scripts que generan, a partir de fuentes oficiales, la parte del Cuerpo Técnico de Hacienda (`CTH`) de
`backend/src/main/resources/demo/datos-demostracion.json`: la oposición con su temario y convocatoria, las
preguntas propias, los dos primeros ejercicios oficiales y todas las plantillas públicas. El contenido del
INAP (Auxiliar, Administrativo…) se cargó antes y se edita directamente en el JSON; estos scripts no lo tocan.

Necesitan Python 3.10 o superior, sin dependencias, y `curl`. Se ejecutan desde esta carpeta.

## Flujo

```bash
python extraer_api.py descargas descargas/preceptos.json BOE-A-1889-4763 BOE-A-2003-23186 ...   # 1. texto vigente del BOE
python ver.py LIRPF 7 96 --max 2000      # 2. leer los artículos al redactar
python claves.py                         # 3. dar clave estable a las preguntas nuevas
python verificar.py                      # 4. comprobar las preguntas (sale con 1 si hay errores)
python construir_cth.py                  # 5. reescribir datos-demostracion.json
```

1. **`extraer_api.py`** descarga el texto consolidado de cada norma con la API de datos abiertos del BOE
   (`https://www.boe.es/datosabiertos/api/legislacion-consolidada/id/<BOE-id>/texto`) y guarda, por norma,
   la última versión de cada precepto: `{boe: {ancla: {titulo, texto}}}`. El ancla es la de
   `https://www.boe.es/buscar/act.php?id=<BOE-id>#<ancla>` (no siempre `aN`). Para descargar todas las normas
   usadas, pasa todos los identificadores del diccionario `LEYES` de `normas.py`. La carpeta `descargas/`
   no se sube al repositorio (unos 10 MB); repite la descarga antes de redactar para trabajar con el texto vigente.
2. **`ver.py`** muestra artículos vigentes por clave de ley y número (`CC 1301-1303`, `LSC 37 quater`).
3. **`claves.py`** da a cada pregunta sin clave una clave estable `c` (`CTH-<fichero>-<número>`). La clave
   identifica la pregunta en la base de datos: al corregir una pregunta se edita en su sitio y **nunca se cambia
   ni se reutiliza su clave**; el cargador actualiza entonces esa misma pregunta (versión nueva) en lugar de crear
   otra. Para retirar una pregunta, hazlo en la aplicación; borrarla del fichero no la quita de las instalaciones.
4. **`verificar.py`** lee `preguntas/cth/*.json` y exige que la cita `ev` aparezca literalmente (ignorando
   comillas, espacios y mayúsculas) en el artículo `a` de la ley `l`, cuatro opciones distintas, longitudes
   admitidas, clave única y que no haya preguntas repetidas. Escribe `preguntas/verificadas.json` (no versionado) con el
   ancla de cada artículo.
5. **`construir_cth.py`** quita del JSON lo que generó la ejecución anterior (oposición `CTH`, preguntas con
   clave `CTH-…`, los temas `CTH` añadidos a otras preguntas, sus exámenes y todas las plantillas) y lo vuelve a añadir desde `fuentes/` y
   `preguntas/verificadas.json`. Por eso esos apartados se editan aquí y no a mano en el JSON. Con las mismas
   entradas el resultado es idéntico. Las preguntas de examen reciben `CTH-TL2026-NNN` y `CTH-PI2026-NNN`. Si una
   pregunta repite el contenido de otra ya presente (del INAP o del otro examen), no se duplica: se usa la misma
   entrada y se le añaden los temas (y, entre exámenes, las categorías). Imprime el recuento por categoría y avisa si una plantilla pide más
   preguntas de las que hay.

Después: `./mvnw test -Dtest=DatosDemostracionTest` en `backend/` y, para verlo en local,
`docker compose up -d --build backend` (la carga es idempotente: solo añade lo nuevo).

## Formato de las preguntas (`preguntas/cth/*.json`)

Un array por fichero, agrupados por materia y tanda. La opción correcta va **siempre primera** (el servicio
baraja las opciones al servirlas).

```json
{"c": "CTH-irpf-01-019", "l": "LIRPF", "a": "96", "t4": 19,
 "ev": "Rendimientos íntegros del trabajo, con el límite de 22.000 euros anuales",
 "e": "Enunciado…", "o": ["Correcta", "Incorrecta", "Incorrecta", "Incorrecta"]}
```

- `l`: clave de ley de `LEYES` (`normas.py`) y de `NORMAS` (`construir_cth.py`, título y forma de citarla);
  una ley nueva se añade en los dos. `a`: número de artículo tal como lo da `ver.py` (`"37 quater"`).
- `ev`: cita literal del artículo; se convierte en la explicación («Lo establece el artículo X de …: «ev».»)
  y la pregunta enlaza al artículo en el BOE.
- Tema, exactamente uno: `t` = bloque 1 (Derecho civil y mercantil, Economía; temas 1–32), `t2` = Derecho
  constitucional y administrativo (1–14), `t3` = bloque de Contabilidad y Matemática Financiera
  (`"Contabilidad-1"`, `"Contabilidad-2"`, `"Matemática Financiera-1"`…), `t4` = Derecho financiero y tributario (1–38).
  La categoría sale del tema (`categoria_de_tema` en `construir_cth.py`).
- Sin ley (economía, contabilidad, matemática financiera): se omiten `l`, `a` y `ev` y se pone la
  explicación en `x`.

Antes de escribir una pregunta, lee el artículo con `ver.py` y comprueba la respuesta en el texto vigente.

## Fuentes (`fuentes/`)

Extraídas una vez de los PDF oficiales (con `Extraer.java`, que vuelca el texto de un PDF con OpenPDF, y
revisión manual):

- `cth_programa.json`: programa de la convocatoria BOE-A-2025-27149, `[{bloque, temas: [{numero, titulo}]}]`.
- `cth_examen.json` y `pi25_examen.json`: primer ejercicio del 11 de abril de 2026, turno libre (tipo A) y
  promoción interna (acceso R): `[{numero, enunciado, opciones, correcta, anulada}]`, con `correcta` según la
  plantilla definitiva (índice en el orden original). Los temas de cada pregunta están en `TEMA_EXAMEN` y `TEMA_PI`.

`Extraer.java` se ejecuta con el JAR de OpenPDF del repositorio Maven local:
`java -cp <openpdf.jar> Extraer.java entrada.pdf salida.txt`.

# Preguntas del Cuerpo General Administrativo (`ADVOLI`)

Mismo método que el CTH, con las fuentes en `preguntas/advo/*.json` (un fichero por tema: `iii_03.json` es el tema 3
del bloque III del programa de 2026, anexo III de la Resolución de 24 de noviembre de 2026, BOE-A-2026-24839) y
claves `ADVO-<fichero>-<número>`. El campo de tema es `t` con el código «bloque-número» (`"III-3"`); el resto del
formato es el del CTH. Sin ley (ofimática, archivo, Agenda 2030) se pone la explicación en `x`.

```bash
python extraer_api.py descargas descargas/preceptos_boe.json <BOE-ids de normas.py>   # texto vigente del BOE
python extraer_ue.py descargas/preceptos_boe.json descargas/preceptos.json           # + RGPD, TUE y TFUE
python claves.py preguntas/advo/<fichero>.json      # claves de las preguntas nuevas
python verificar.py advo                            # comprueba y escribe preguntas/verificadas_advo.json
python construir_advo.py                            # quita las ADVO-… del JSON y las vuelve a añadir
```

- `extraer_ue.py` añade las normas que no están en la API de legislación consolidada: el RGPD (texto de la web del
  BOE, `doc.php?id=DOUE-L-2016-80807`) y las versiones consolidadas del TUE y del TFUE (DOUE C 202 de 7 de junio de
  2016, copia en PDF del BOE pasada a texto con `pdftotext`). Las claves de ley son `RGPD`, `TUE` y `TFUE`.
- Las preguntas de los Tratados no tienen identificador del BOE: se cargan sin norma enlazada y con la cita literal
  en la explicación («Lo establece el artículo 14 del Tratado de la Unión Europea (versión consolidada…)»).
- `verificar.py` también rechaza opciones que el backend consideraría iguales (sin tildes, comillas ni signos).
- `construir_advo.py` asigna a cada tema la categoría que ya lo agrupa en el JSON (o la de su bloque) y, si una
  pregunta repite el contenido de otra ya presente, le añade el tema en lugar de duplicarla. Ejecútalo después de
  `construir_cth.py` (que reescribe las plantillas y el CTH, no las preguntas ADVO).

# Convocatorias del INAP (`construir_inap.py`)

Genera la parte de las cinco oposiciones del INAP (Auxiliar, Administrativo, Gestión, TAI y GSI) que depende de las
convocatorias, a partir de `fuentes/inap2026_programas.json` (programas de los diez anexos de la Resolución de 24 de
noviembre de 2026, BOE-A-2026-24839, extraídos del texto del BOE) y `fuentes/inap_documentos.json` (enlaces de la sede
del INAP: normas específicas de 2026 y, de 2025, plantillas definitivas, aprobados y puntuaciones mínimas). Plazas,
tasas y estructura de cada proceso están en el diccionario `CUERPOS` del script, tomados de los anexos.

- Temario base: cada tema del programa de 2026 se empareja con uno existente (por posición en Auxiliar y
  Administrativo; por parecido del texto en los demás, con `fijos` para los casos dudosos). Si cambió la redacción, se
  actualiza; los temas nuevos van al final para no mover de tema las preguntas existentes.
- Convocatorias de cada oposición: la de 2025 (con su temario de entonces), la de ingreso libre de 2026 (orden
  oficial de su programa) y la de promoción interna de 2026 (los temas del temario base que contienen cada epígrafe de
  su programa propio).

`construir_inap.py` también añade la convocatoria de promoción interna de 2025 del Administrativo (programa de
`fuentes/inap2025_programas.json`, del BOE-A-2025-26262) y las plantillas de simulacro de promoción interna de 2026 del
Auxiliar y del Administrativo, con una regla por tema de su temario.

`construir_inap.py` añade también las convocatorias de promoción interna de 2025 de los demás cuerpos (anexos II,
VI, VIII y X) y, en las de promoción interna, el `programa` oficial tal como se publica (bloque, número y título) con
los temas del temario base que cubren cada tema (`temas`: los que contienen alguno de sus epígrafes), que la ficha
muestra aparte del temario base con un enlace para practicarlos.

Orden de ejecución: `construir_cth.py` (CTH y plantillas), `construir_inap.py`, `construir_advo.py` (preguntas del
Administrativo y sus ejercicios oficiales) y `construir_examenes_inap.py` (ejercicios de 2025 de los demás cuerpos).
Con las mismas entradas, la secuencia da siempre el mismo fichero.

**Lo normal es no llamarlos a mano, sino con `python construir.py`**: verifica las preguntas del CTH y del
Administrativo (y para si hay errores), ejecuta los cuatro constructores en orden y hace una segunda pasada para
comprobar que el fichero no cambia (si cambia, algún constructor arrastra datos de la ejecución anterior). Con
`--desde-git` parte del JSON del último commit, lo que descarta lo generado después, pero también cualquier edición a
mano del JSON que no esté en un commit.

# Ejercicios oficiales del INAP (`extraer_examen_inap.py`)

```bash
python extraer_examen_inap.py cuestionario.pdf plantilla.pdf fuentes/<ejercicio>.json
```

Convierte el cuestionario y la plantilla definitiva (PDF de la sede del INAP, con `pdftotext`) en la fuente de un
ejercicio: sus partes («Primera parte», «Supuesto I», «Supuesto II»), los enunciados de los supuestos, las preguntas
con su respuesta oficial y las de reserva, con las anuladas marcadas. Comprueba que cada pregunta tenga cuatro opciones
y que el número de respuestas de la plantilla coincida con el cuestionario. `construir_advo.py` (lista `EXAMENES`)
convierte cada fuente en un examen: las anuladas se sustituyen por las de reserva, las reservas sobrantes de la primera
parte van al banco, el tema de cada pregunta lo asignan unas reglas (con correcciones a mano en `REVISADOS_*`) y una
pregunta que ya está en el fichero (por ejemplo, un supuesto repetido en otro ejercicio) se reutiliza con sus temas.
Fuentes: `advo25_extraordinario.json` (llamamiento extraordinario del 24/07/2026) y `advo25_pi.json` (promoción
interna, 23/05/2026). Las puntuaciones mínimas publicadas van en `notaMinima`: la del ejercicio completo en el
examen (`nota_minima` de la configuración, 28,50 en promoción interna) y, si se exige por partes, en cada sección
(`MINIMAS_LIBRE_2025`: 31,67 y 12,67 en el ejercicio ordinario de ingreso libre). Solo se ponen las publicadas.

El extractor admite cuestionarios de una sola parte sin encabezado, opciones a dos columnas en cualquier orden y
plantillas a dos columnas con cualquier separación (comprueba que la numeración de cada parte sea correlativa). Las
plantillas del ejercicio de TAI de ingreso libre y de su llamamiento extraordinario son imágenes sin texto: están
transcritas a mano en `fuentes/tai25_libre_plantilla.txt` y `fuentes/tai25_libre_extraordinario_plantilla.txt`, que
el extractor acepta en lugar del PDF.

`construir_examenes_inap.py` (lista `EXAMENES`) convierte las fuentes de 2025 de los demás cuerpos en exámenes de su
convocatoria de 2025: `tai25_libre.json`, `tai25_libre_extraordinario.json`, `tai25_pi.json`, `gace25_libre.json`,
`gace25_libre_extraordinario.json`, `gace25_pi.json`, `gsi25_libre.json`, `gsi25_pi.json` y `aux25_pi.json` (de
Gestión y GSI, solo el primer ejercicio, de test). Las anuladas se sustituyen por las de reserva como en el
Administrativo. El tema de cada pregunta está revisado a mano en `fuentes/temas/<fuente>` (por sección —«Primera
parte», «Supuesto I»… y «… R» para las reservas— y número, el índice del temario base, siempre uno de los temas de
su convocatoria); si faltara alguna, se asigna la más parecida comparando raíces de palabras con su epígrafe y con las
preguntas del fichero que ya tienen ese tema (acierta en torno al 60 %). En el de promoción interna de Auxiliar, las
preguntas 21 a 40 se refieren a capturas de Word, Excel, Access y Outlook: están en `fuentes/imagenes/` (extraídas
del PDF oficial), van en la sección `imagenes` del paquete y cada bloque las cita en su enunciado
(`![texto alternativo](imagen:clave)`, con una descripción completa para lectores de pantalla); sus preguntas son
solo de examen. Las etiquetas de las preguntas de
HTML y XML llevan un separador invisible (U+2060) tras «<», para que la aplicación no las tome por HTML.
