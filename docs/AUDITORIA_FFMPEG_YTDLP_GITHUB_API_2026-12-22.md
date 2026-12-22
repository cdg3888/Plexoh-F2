# Auditoría de FFmpeg, yt-dlp, actualizador y dependencias — 2026-12-22

## Estado y alcance

- Rama auditada: `Remejoras-Cambios`.
- HEAD inspeccionado antes de este informe: `8aed7894f9a5d256835d9558f327b4f7af4a7f9c`.
- Método: inspección estática del código y configuración; revisión de README, `Auditoría.md`, `docs/MAESTRO_PENDIENTES.md`, catálogo Gradle, manifest, pruebas y una incidencia pública del upstream.
- No se ejecutó la APK en un dispositivo desde esta auditoría, no se descargó/desempaquetó la APK instalada y no se reprodujo el error. Por tanto, los hallazgos distinguen hechos del código, hipótesis y verificaciones pendientes.
- No se cambió código funcional, dependencias ni workflows en esta auditoría. No se modificó `main` ni se publicó una Release.

## Evidencia del usuario

Captura de «Ajustes y Librerías», 2026-12-22:
1. yt-dlp: `SourceFile:280 (wrapActionableErrorIfNeeded)`; descarga con `ERROR: I/O operation on closed file`.
2. yt-dlp: error de extracción con el mismo texto.
3. AppUpdater: no pudo comprobar la Release por HTTP 403/límite de la API GitHub.
4. yt-dlp: actualización en segundo plano omitida con `failed to update youtube-dl`.

Son al menos dos clases de fallo visibles: ejecución/actualización de yt-dlp y consulta de Releases de Plexoh. No se deben tratar como un solo error sin una traza completa correlacionada.

## Hallazgos confirmados por lectura

### P0/P1 — yt-dlp: actualización fallida y operaciones de medios

Archivos:
- `app/src/main/java/com/cdgapp/plexoh/data/engines/ytdlp/YtDlpEngineInitializer.kt`
- `app/src/main/java/com/cdgapp/plexoh/data/engines/ytdlp/YoutubeDLMediaEngine.kt`
- `app/src/main/java/com/cdgapp/plexoh/PlexohApplication.kt`

Confirmado:
- El inicializador utiliza el canal `NIGHTLY`, llama a `YoutubeDL.updateYoutubeDL(...)` y registra la versión instalada.
- Existe un fallback de descarga directa de yt-dlp, pero solo se intenta si la excepción coincide con el detector de fallo de consulta a GitHub y se obtuvo previamente una etiqueta remota. El error «I/O operation on closed file» no coincide por sí mismo con ese detector.
- El fallback directo escribe a `yt-dlp.download.tmp`, comprueba solo tamaño mínimo y firma ZIP/shebang, intenta reemplazar el binario y borra el temporal en `finally`. No se ha comprobado si la biblioteca dejó el binario anterior intacto ante el error observado.
- Los fallos de actualización en segundo plano se capturan y se registran; además, el código marca el intento como atendido y guarda la hora para evitar reintentos continuos. Esto reduce tormentas de reintentos, pero puede aplazar una recuperación después de un fallo transitorio.
- `PlexohApplication.onCreate()` invoca la inicialización de YoutubeDL y FFmpeg con `runCatching` sin registrar el error. Si la inicialización falla ahí, el fallo inicial queda oculto en los diagnósticos.
- La captura no incluye la excepción completa ni permite saber si el binario quedó corrupto, si un stream se cerró prematuramente o si el error proviene de la ejecución Python/yt-dlp. La causa raíz continúa sin confirmar.

Acciones:
- Añadir registro explícito y no sensible del resultado de inicialización de YoutubeDL/FFmpeg.
- Capturar traza completa, versión instalada, ABI y etapa de la operación para distinguir actualización, extracción de metadatos y descarga.
- Verificar integridad/ejecutabilidad del binario antes y después de una actualización fallida; diseñar reemplazo atómico con respaldo/rollback antes de cambiar el actualizador.
- Revisar que no se ejecute una actualización mientras hay operaciones activas de yt-dlp/FFmpeg, y probar cancelación/reinicio de proceso.
- No forzar actualización automática ni borrar paquetes/binarios existentes como solución provisional.

### P1 — FFmpeg nativo: dependencia potencialmente incompleta

Archivos:
- `gradle/libs.versions.toml`: `youtubedlAndroid = "0.18.1"`.
- `app/build.gradle.kts`: dependencias `youtubedl.library` y `youtubedl.ffmpeg`.
- `app/src/main/AndroidManifest.xml`: `android:extractNativeLibs="true"`.
- `app/src/main/java/com/cdgapp/plexoh/data/engines/MediaTrimmerEngine.kt`.

Confirmado:
- Plexoh declara los artefactos `library` y `ffmpeg` en versión 0.18.1; el manifest ya tiene `extractNativeLibs="true"`, requisito indicado por la documentación upstream.
- `MediaTrimmerEngine` ejecuta `applicationInfo.nativeLibraryDir/libffmpeg.so` como proceso externo y configura `LD_LIBRARY_PATH`; usa Media3 como alternativa en algunas preferencias/rutas.
- No hay una carpeta `app/src/main/jniLibs` versionada que aporte una corrección propia de `libc++_shared.so`. El APK Debug arm64-v8a de CI #245 sí incluye esa biblioteca por alguna dependencia empaquetada; su origen exacto y compatibilidad con el payload FFmpeg no se han establecido.
- La incidencia upstream [#369](https://github.com/yausername/youtubedl-android/issues/369), abierta el 2026-10-14, reporta que `ffmpeg:0.18.1` omite `libc++_shared.so` aunque `librubberband.so` la requiere. La hipótesis debe contrastarse con el APK real: se descargó e inspeccionó el artefacto Debug arm64-v8a de CI #245 (artifact 17599068440), y este SÍ contiene `lib/arm64-v8a/libc++_shared.so` (9.236.352 bytes), además de `libffmpeg.so`, `libffmpeg.zip.so` y `libffprobe.so`. El archivo comprimido `libffmpeg.zip.so` contiene `librubberband.so`, pero no contiene `libc++_shared.so`. Por tanto, la ausencia en el APK completo queda descartada para ese artefacto Debug; queda por comprobar resolución dinámica/ruta/compatibilidad de símbolos y verificar el APK Release instalado. La inspección estática posterior confirmó además que `YtDlpDownloadPolicy.buildProcessLibraryPath()` incluye explícitamente `nativeLibraryDir` en `LD_LIBRARY_PATH` para los procesos yt-dlp y que `MediaTrimmerEngine` usa el mismo helper. Eso ofrece una ruta de búsqueda para la `libc++_shared.so` del APK, pero no prueba que el cargador la resuelva correctamente ni que la versión ABI/símbolos sea compatible. La incidencia upstream no demuestra que sea la causa de los fallos de este dispositivo.

Acciones:
- Extraer la APK exacta instalada (especialmente Release) y comprobar sus librerías por ABI: `libffmpeg.so`, `libffmpeg.zip.so`, `libffprobe.so`, `libc++_shared.so`; revisar dependencias ELF y resolución dinámica. El artefacto Debug #245 ya fue inspeccionado y contiene `libc++_shared.so`, por lo que no debe afirmarse una ausencia total sin comprobar la variante afectada.
- Recoger `logcat` del fallo FFmpeg. Buscar explícitamente `CANNOT LINK EXECUTABLE`, `library "libc++_shared.so" not found`, errores de permisos/ejecución, rutas inexistentes y código de salida.
- Probar por separado: inicialización, recorte de vídeo con `-c copy`, extracción de audio, miniaturas y procesamiento que use filtros FFmpeg. Registrar ABI y comando saneado, sin URLs firmadas, cookies ni cabeceras.
- Si se confirma la dependencia faltante, evaluar una corrección compatible y con licencia/procedencia verificadas (o versión upstream corregida); no copiar una biblioteca nativa de ABI distinta ni asumir que cualquier `libc++_shared.so` es intercambiable.

### P1 — Actualizador de Plexoh y HTTP 403/429

Archivo: `app/src/main/java/com/cdgapp/plexoh/data/update/GitHubAppUpdateManager.kt`.

Confirmado:
- La API REST se consulta con `Accept` y `User-Agent`.
- Ante 403/429, el actualizador consulta `/releases/latest` como fallback y busca una redirección a `/releases/tag/<tag>`.
- Solo devuelve una actualización alternativa si la versión identificada es mayor que la instalada. Si no identifica una versión nueva, después termina con error por el límite de API, incluso si la página web respondió correctamente pero no hay una actualización.
- El fallback devuelve la página web como `apkUrl` y no un asset APK concreto; por eso no debe confundirse con una ruta apta para descarga/instalación automática.
- `ConcurrencyAndUpdaterTest.kt` prueba comparación semántica, selección de ABI y verificación SHA-256 de una APK simulada, pero no prueba el escenario 403/429 ni su fallback web.

Acciones:
- Añadir pruebas MockWebServer para 403, 429, cabeceras de rate limit, redirección a Release nueva, versión igual/antigua, página HTML no redirigida y error de red.
- Cuando el fallback web confirme que no hay versión más nueva, devolver «sin actualización disponible» en vez de tratar el límite como fallo de versión; si no puede determinarlo, informar que no pudo comprobarse.
- Añadir backoff/caché/condiciones de comprobación para evitar peticiones repetidas; conservar verificación de checksum, host HTTPS, ABI y firma cuando corresponda.
- Separar «abrir página de Releases» de «descargar e instalar APK»: no pasar una URL HTML por una URL de asset como si fueran equivalentes.

### P1 — Cobertura de pruebas insuficiente en los motores

El árbol de pruebas incluye `ConcurrencyAndUpdaterTest.kt`, `TurboHttpDownloaderTest.kt` y pruebas de miniaturas, pero no aparecen pruebas específicas para `YtDlpEngineInitializer` ni `MediaTrimmerEngine`. La cobertura actual no acredita:
- rollback ante actualización interrumpida;
- extracción/descarga con streams cerrados o cuerpos truncados;
- integridad del ejecutable yt-dlp;
- disponibilidad de las dependencias ELF de FFmpeg;
- recorte FFmpeg y fallback Media3 en dispositivo real;
- comportamiento ante HTTP 403/429 del actualizador de Plexoh.

Añadir pruebas por capas con dependencias simuladas y reservar las comprobaciones de binarios nativos para APK/dispositivo real.

## Revisión de documentación del repositorio

- `README.md` describe FFmpeg como dependencia integrada y `MediaTrimmerEngine` como cadena de motores. Es correcto como descripción de arquitectura, pero no debe leerse como evidencia de que todos los flujos funcionan actualmente.
- `Auditoría.md` y `docs/MAESTRO_PENDIENTES.md` ya registran validaciones funcionales pendientes de FFmpeg, yt-dlp, miniaturas, descargas y dispositivo real. Hay entradas históricas con ramas/runs anteriores; los checkboxes históricos no sustituyen validar el HEAD actual.
- El Maestro debe mantener separados: implementación estática, CI, pruebas automatizadas, APK/ABI inspeccionada y prueba física. Una compilación verde no valida librerías nativas ni extracción real.

## Orden de trabajo recomendado

1. Capturar logs completos de yt-dlp y FFmpeg en el dispositivo, sin secretos.
2. Descargar e inspeccionar la APK exacta instalada, ABI y librerías ELF.
3. Confirmar/descartar la falta de `libc++_shared.so` antes de tocar dependencias.
4. Corregir observabilidad de inicialización y diseñar rollback seguro para actualización yt-dlp.
5. Añadir pruebas de regresión para los casos de actualización y HTTP 403/429.
6. Validar Debug Mobile/TV, unit tests, Robolectric y análisis estático en una ejecución no cancelada; después realizar pruebas físicas específicas.
7. No ejecutar ni publicar Release hasta autorización expresa.

## Criterio de cierre

No marcar FFmpeg/yt-dlp como reparados hasta que la APK del commit exacto compile, pasen pruebas automatizadas pertinentes y el dispositivo complete con éxito los flujos que fallaban. Guardar como evidencia la ABI, el resultado de FFmpeg, versión de yt-dlp y el diagnóstico sin datos sensibles.


## Estado CI correlacionado con esta auditoría

- Run [#245 / 51182807429](https://github.com/cdg3888/Plexoh-F2/actions/runs/51182807429), commit `8aed7894f9a5d256835d9558f327b4f7af4a7f9c`: APK Debug arm64-v8a, pruebas JVM, Robolectric y job de análisis estático finalizaron correctamente; Release se omitió intencionalmente.
- El job de análisis estático terminó `BUILD SUCCESSFUL`, pero el log contiene avisos KtLint persistentes en `ShortsScreen.kt` y `LibraryViewModelTest.kt`; no equivale a cero advertencias.
- El artefacto Debug inspeccionado fue `Debug-Test-arm64-v8a`, ID `17599068440`; el APK incluye `libc++_shared.so` (9.236.352 bytes). La inspección del APK no valida su carga en el teléfono.
- El informe y las actualizaciones documentales se añadieron en commits posteriores al run #245. No se encontró un workflow asociado al commit documental consultado; no se afirma que estos cambios documentales hayan sido compilados por CI.


## Auditoría estática ampliada — hallazgos nuevos (2026-12-22)

Esta segunda pasada revisó el árbol de Git, la divergencia con `main`, la configuración de CI y rutas concretas del actualizador, yt-dlp, FFmpeg y descargas. No se ejecutó el APK en un dispositivo durante esta pasada.

### Hallazgos nuevos confirmados

1. **Fallback HTTP 403/429 del actualizador de APK está mal formado.** Cuando la API no devuelve JSON, `GitHubAppUpdateManager.checkForUpdate()` puede detectar una versión nueva desde la redirección web, pero asigna `apkUrl = webPageUrl`. El método de instalación descarga esa URL y exige un ZIP que contenga `AndroidManifest.xml`; por tanto, una página HTML no puede instalarse como APK. Añadir pruebas de regresión para 403, 429, redirección, versión igual/antigua y descarga.
2. **ABI del actualizador restringida a arm64.** El actualizador solo reconoce `arm64-v8a`, aunque el build configura cuatro ABI. Definir explícitamente si se distribuye solo arm64; de lo contrario, hacer que la selección coincida con las ABI publicadas.
3. **Las comprobaciones Detekt/KtLint no bloquean CI.** `detekt.ignoreFailures=true`, `ktlint.ignoreFailures=true` y `continue-on-error: true` permiten que el job finalice verde con problemas de calidad estática. Mantener los avisos visibles, corregir por lotes y decidir qué reglas deben bloquear después de reducir la deuda.
4. **Verificación de firma no estricta en workflows de Debug Test/All in One.** `apksigner verify ... || true` y la ruta que solo avisa si no encuentra `apksigner` pueden permitir subir un APK sin una verificación satisfactoria. Corregir antes de usar esos artefactos como evidencia de Release.
5. **Errores de inicialización nativa ocultos.** `PlexohApplication.onCreate()` captura fallos de `YoutubeDL.init()` y `FFmpeg.init()` sin registrarlos. Añadir registro diagnóstico seguro y pruebas, sin exponer cookies, tokens, URLs firmadas o rutas privadas.
6. **Posible concurrencia entre actualización y uso de yt-dlp.** La actualización en segundo plano no coordina con los procesos yt-dlp activos. Es una hipótesis de carrera que requiere prueba reproducible; todavía no demuestra la causa de `I/O operation on closed file`.
7. **Comparación de versión por prefijos.** `versionsMatch()` puede considerar equivalentes etiquetas diferentes cuando una empieza con la otra. Probar y sustituir por comparación normalizada de versión/etiqueta.
8. **Worker de actualización oculta errores.** `AppUpdateCheckWorker` registra la fecha incluso si falla la consulta y convierte el resultado fallido en éxito sin política de retry explícita.
9. **Pérdida de progreso al cambiar de descarga paralela a secuencial.** El fallback de `TurboHttpDownloader` elimina el archivo parcial y metadata antes de comenzar secuencial. Revisar preservación segura de la reanudación.
10. **Configuración de memoria Release no alineada.** `release-apk.yml` sigue imponiendo `-Xmx2560m` a través de `GRADLE_OPTS`, aunque `gradle.properties` fija `-Xmx3584m`; el workflow de publicación conserva una configuración distinta a Debug Test.
11. **Scripts auxiliares de navegación frágiles.** `app/applet/update_nav.py` modifica el archivo fuente activo mediante índices de línea fijos; `update_nav_script.py` apunta a una ruta cuyo archivo está vacío. No ejecutar hasta reparar el objetivo y añadir comprobaciones de diff.
12. **Ramas divergentes.** La comparación con `main` devuelve `diverged`, 275 commits por delante y 20 por detrás. No hacer merge/rebase automático; primero comparar los commits exclusivos de `main` y mantener el trabajo aislado en `Remejoras-Cambios`.

### Qué falta para identificar la causa raíz FFmpeg/yt-dlp

- Obtener un diagnóstico del teléfono con stack trace completo y versión instalada de yt-dlp.
- Confirmar si el error sucede en extracción de metadatos, descarga, recorte FFmpeg, procesamiento Karaoke o en varios flujos; registrar cada operación por separado.
- Inspeccionar la APK exacta instalada, su ABI y las bibliotecas ELF; la inspección anterior del APK Debug no valida la Release ni la carga dinámica en dispositivo.
- Probar si una actualización en segundo plano coincide con el proceso yt-dlp activo. No actualizar ni reemplazar el binario a ciegas.
- Añadir pruebas específicas para `YtDlpEngineInitializer`, `MediaTrimmerEngine`, respuesta 403/429 del actualizador y procesos cancelados/cerrados.
- Corregir la ruta HTML del actualizador y la observabilidad antes de usar el error HTTP 403 como explicación global.

### Estado CI correlacionado

Run [#250](https://github.com/cdg3888/Plexoh-F2/actions/runs/51186808938), commit `dce351f5da0ff93e267a18a9ea0752f8116e1fa6`: JVM, Robolectric, Debug arm64 y job de análisis estático terminaron en éxito; Release se omitió. El job verde no valida el dispositivo ni elimina los avisos de KtLint/Detekt porque sus fallos no bloquean el workflow. No se considera reparado FFmpeg/yt-dlp.

## Segunda pasada de auditoría estática — 2026-12-22 (rama `Remejoras-Cambios`)

**Base inspeccionada:** `5103517503e97dcf13400571a77136aa463e09ce`. Esta sección documenta riesgos de código; no declara reparaciones ni validación física.

### P1 — Clasificación de dominios por subcadena

En `YtDlpDownloadPolicy`, `isYouTubeUrl` e `isInstagramUrl` usan `String.contains` sobre la URL completa. Esto permite falsos positivos con hosts que solo contienen esos textos (por ejemplo, un host que termina en `youtube.com.example.org`). La clasificación se usa en distintas rutas de extracción, reintentos y selección de opciones, por lo que el falso positivo puede cambiar el comportamiento aplicado a una URL ajena.

**Acción propuesta:** parsear la URL y comparar el host normalizado con dominios exactos y subdominios permitidos; contemplar explícitamente `youtu.be` e `instagr.am`. Añadir pruebas positivas y negativas para dominios señuelo, mayúsculas, puertos y URLs malformadas antes de cambiar la política.

### P1 — Acumulación ilimitada de salida en el recortador

En `MediaTrimmerEngine.executeFfmpegTrim`, todas las líneas de salida de FFmpeg se añaden a un `StringBuilder`. Al informar un error se conservan solo los últimos 1.600 caracteres, pero la memoria ya se consumió acumulando el registro completo. El impacto depende de la salida que produzca FFmpeg y de la duración del proceso; es un riesgo evitable en dispositivos con memoria limitada.

**Acción propuesta:** sustituir el acumulador por una cola circular de tamaño/límite fijo y mantener suficiente contexto final para diagnosticar el fallo. Verificar que el progreso siga funcionando y que no se pierda el código de salida.

### P1 — Cancelación y espera de proceso FFmpeg

El manejador de cancelación llama a `destroy()` y, desde API 26, puede usar `destroyForcibly()`; el flujo normal de lectura puede salir al cancelarse y luego llegar a `waitFor()`. No hay un tiempo máximo explícito para esa espera en este método. Debe probarse especialmente en API 24/25, donde no se usa `destroyForcibly()`, para asegurar que no quede una corrutina esperando un proceso que no terminó.

**Acción propuesta:** diseñar cancelación con terminación, espera acotada y limpieza garantizada, sin bloquear el hilo de UI ni convertir una cancelación en éxito. Añadir pruebas de cancelación y comprobar que los temporales se eliminan.

### P2 — Comparación permisiva de versiones yt-dlp

`YtDlpEngineInitializer.versionsMatch` acepta igualdad o prefijos en ambos sentidos. Esta comparación puede confundir versiones que comparten un prefijo, especialmente si cambian los componentes numéricos o sufijos de builds NIGHTLY. No se debe sustituir por una comparación semántica genérica sin confirmar el formato real de las versiones publicadas por el canal NIGHTLY.

**Acción propuesta:** recopilar ejemplos reales de versión instalada y etiqueta remota; definir un parser para esos formatos y pruebas de igualdad, versiones distintas con prefijo común, prefijos `v`, cadenas vacías y sufijos. Mientras tanto, no marcar este punto como causa raíz confirmada.

### P2 — Inicialización silenciosa y cobertura de ABI

`PlexohApplication.onCreate` envuelve las inicializaciones de YoutubeDL y FFmpeg en `runCatching` sin registrar el error. Esto oculta información diagnóstica temprana aunque otras rutas registren errores posteriores. Además, la ejecución Debug Test #251 (`5103517503e97dcf13400571a77136aa463e09ce`) pasó las pruebas JVM, Robolectric, Lint/análisis estático y APK Debug arm64-v8a; el job Release fue omitido. Eso no verifica las variantes Release ni todos los ABI incluidos en la configuración de producción.

**Acción propuesta:** registrar resultado y excepción saneada de inicialización sin exponer URLs/cookies; validar por separado los APK y bibliotecas nativas de las variantes realmente distribuidas. No ejecutar Release ni publicar artefactos sin autorización.

### Estado de esta pasada

- [x] Revisar la implementación de clasificación de dominios y la política de rutas de bibliotecas.
- [x] Revisar acumulación de logs y cancelación en el proceso FFmpeg del recortador.
- [x] Confirmar resultado y SHA de Debug Test #251.
- [ ] Crear pruebas para dominios señuelo y versiones NIGHTLY.
- [ ] Implementar y probar un límite de memoria para logs FFmpeg.
- [ ] Implementar y probar cancelación acotada del proceso FFmpeg.
- [ ] Añadir diagnóstico explícito de inicialización.
- [ ] Verificar Release/ABI mediante artefactos existentes o una ejecución autorizada; no publicar.

## Tercera pasada — descarga reanudable y actualizador APK

**Base de código:** `a282088c1213f8e56cb33ac0236aa00487ef19e6`. Hallazgos estáticos; no se ha reproducido el fallo en un dispositivo.

### P1 — El fallback del descargador destruye el progreso reanudable

En `TurboHttpDownloader.downloadFile`, cuando falla la descarga por segmentos, el bloque `catch` elimina `.part.json` y `.part` antes de iniciar la descarga secuencial. Esto descarta el progreso parcial aunque el descargador tenga lógica de reanudación. Puede ser intencional para evitar reutilizar un archivo inconsistente, pero el coste es que cualquier fallo transitorio de una ventana fuerza empezar de cero.

**Recomendación:** distinguir errores de integridad/estado inválido (descartar y reiniciar) de errores transitorios (preservar datos reanudables si son seguros). Añadir tests que simulen fallo de segmento y verifiquen el comportamiento esperado de archivos parciales y metadatos antes de cambiarlo.

### P1 — Fallback de API GitHub puede entregar una página HTML como si fuera APK

En `GitHubAppUpdateManager.checkForUpdate`, si la API devuelve HTTP 403/429, se intenta resolver `/releases/latest` como página web. Si la URL final contiene `/releases/tag/<versión>` y esa versión es más nueva, el resultado usa la propia URL de la página de release como `apkUrl`, no una URL de asset APK. El consumidor puede tratar una página HTML como archivo de instalación y fallar al validar el APK. La ruta estática lo confirma; aún falta una prueba que simule el redirect y compruebe el resultado.

**Recomendación:** en fallback web, notificar que hay una nueva versión y devolver enlace de la página solo para abrirla, sin presentarlo como URL descargable de APK. Solo entregar `apkUrl` cuando se haya identificado un asset APK válido y HTTPS permitido.

### P1 — El worker puede ocultar errores y no reintentar

`AppUpdateCheckWorker.doWork` hace `result.getOrNull() ?: return Result.success()`. Si `checkForUpdate()` devuelve `Result.failure` por fallo de red, respuesta inesperada o error de validación, el worker termina como éxito. WorkManager no podrá reintentar ese chequeo a partir de ese resultado, aunque el fallo sea transitorio. Esto puede hacer que el chequeo periódico falle silenciosamente.

**Recomendación:** diferenciar ausencia legítima de actualización (`success(null)`) de fallo (`failure`); para errores transitorios devolver `Result.retry()` con política de backoff. Evitar reintentos infinitos ante errores permanentes y conservar el timestamp solo si su semántica está definida para intentos fallidos.

### Cobertura de tests existente y huecos

- `TurboHttpDownloaderTest` ya cubre rangos HTTP, fallback cuando el servidor ignora Range, validación de Content-Range y salida exacta del archivo; falta el caso de fallo parcial por segmento seguido de fallback secuencial y preservación/eliminación de progreso.
- `ConcurrencyAndUpdaterTest` cubre versión semántica, selección ABI y SHA-256, pero no el fallback de GitHub 403/429 hacia la página web ni la diferencia entre `success(null)` y `failure` en el worker.
- No se hicieron cambios funcionales en esta pasada.

### Pendientes añadidos

- [ ] Corregir el contrato del fallback web del actualizador: página de release no es un APK.
- [ ] Hacer que el worker distinga fallo transitorio de “no hay actualización”.
- [ ] Añadir tests para fallback de GitHub 403/429 y reintentos del worker.
- [ ] Añadir tests de recuperación tras fallo parcial del descargador segmentado.
