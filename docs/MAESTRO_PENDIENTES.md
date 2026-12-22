# Lista maestra de tareas pendientes — Plexoh-F2

**Rama de seguimiento:** `Remejoras-Cambios`  
**Última actualización:** 2026-12-21  
**Objetivo:** mantener un checklist único de trabajo, con evidencia real de código, CI y pruebas. No marcar como terminado solo porque compile o pasen pruebas unitarias. No fusionar a `main`, no publicar releases ni cancelar ejecuciones sin autorización explícita.

## Diagnóstico de Karaoke — informe accesible y mediciones

- [x] Añadir informe técnico TXT con dispositivo/Android/ABI, procesadores, heap, duración y tamaño de entrada, tiempos STFT/ONNX/ISTFT por fragmento, totales, memoria y duración del procesamiento.
- [x] Registrar errores ocurridos dentro del procesamiento de fragmentos y escribir métricas a medida que avanzan los fragmentos.
- [x] Mostrar tiempo transcurrido y estimación restante en el mensaje de progreso durante la separación ONNX.
- [x] Corregir la ubicación del TXT: deja de depender de `cacheDir`, que Android puede limpiar; se genera en el directorio de documentos específico de Plexoh.
- [x] Publicar el último informe automáticamente en `Descargas/Plexoh/Diagnosticos/diagnostico_karaoke.txt` mediante MediaStore en Android 10+, sin pedir permisos amplios de almacenamiento. En Android anteriores se usa la ruta pública/fallback compatible.
- [x] Copiar el informe tras una separación normal o fallida, incluida una excepción capturada por el worker, para conservar datos útiles del error.
- [ ] Validar por CI que el APK Debug arm64-v8a compila y que las pruebas, Lint y análisis estático pasan.
- [ ] Validar en el teléfono que el TXT aparece en Descargas y contiene líneas completas; ejecutar un audio corto y otro de varios minutos y compartir el informe para analizar las métricas reales.
- [x] Añadir la acción “Compartir diagnóstico” al diálogo de Estudio Karaoke; comparte el último TXT desde MediaStore en Android 10+ y muestra un mensaje claro si aún no se ha generado informe.
- [ ] No cambiar el modelo ni los parámetros de separación hasta contar con mediciones reales; conservar la calidad de eliminación de voz.

## Estado actual verificado

- [x] Se creó este archivo de seguimiento en `remejora-karaoke`, para que acompañe la rama de trabajo.
- [x] Workflow [Debug Test #50692731669](https://github.com/cdg3888/Plexoh-F2/actions/runs/50692731669) finalizó con éxito en la rama `remejora-karaoke`, commit `63752566fe3efa6368f14e7b4d4179dd36d168ad`.
- [x] En Debug Test pasaron los jobs **Pruebas Unitarias (JVM)**, **Pruebas Robolectric**, **Lint y Análisis Estático** y **Compilar APK Debug**.
- [x] Debug Test generó el artefacto `Debug-Test-arm64-v8a` (116.182.254 bytes), además de reportes de Static Analysis/Coverage, Robolectric y Lint.
- [x] En el workflow antiguo [Validación completa sin publicar #7](https://github.com/cdg3888/Plexoh-F2/actions/runs/50664151678), todos los pasos del job principal finalizaron con éxito: pruebas Mobile/TV, Lint, APK Debug Mobile/TV y compilación/verificación de firma de Release móvil; también se completó la limpieza del keystore temporal.
- [x] La ejecución #7 subió artefactos Debug Mobile/TV, informes de pruebas, informes Lint y Release móvil firmado como artefacto privado, sin publicar un Release.
- [x] Se descargó y examinó el artefacto Release de #7: contiene cuatro APK móviles por ABI y sus archivos `.sha256`; los cuatro hashes calculados sobre los APK extraídos coinciden con los manifiestos incluidos. El log de CI confirma firma válida mediante APK Signature Scheme v2 para los cuatro APK.
- [ ] El workflow Debug Test actual **omite Release** intencionalmente; por eso esta ejecución no valida APK Release.
- [ ] PR #2 sigue pendiente de revisión y no debe fusionarse sin autorización: https://github.com/cdg3888/Plexoh-F2/pull/2
- [ ] Las auditorías funcionales de las secciones B–H continúan abiertas hasta revisar código, pruebas pertinentes y, cuando corresponda, el dispositivo real.

## A. CI, compilación y entrega

- [x] Confirmar resultado final de la ejecución #7 y sus pasos: éxito completo; Release móvil compilado, verificado y subido como artefacto privado; keystore temporal limpiado.
- [x] Descargar e inspeccionar el artefacto Release móvil de #7; verificar SHA-256 de cada APK extraído contra su manifiesto incluido y contrastar firma con el log `apksigner verify --verbose`. Los cuatro hashes coinciden y el log de CI confirma firma v2 válida. Artefacto: [Plexoh-APK-Release-Mobile-Sin-Publicar](https://github.com/cdg3888/Plexoh-F2/actions/runs/50664151678).
- [x] Verificar que Debug Test genera únicamente APK `arm64-v8a` para la prueba del dispositivo del usuario y no empaqueta APKs Mobile/TV de otras arquitecturas. Artefacto actual: [Debug-Test-arm64-v8a](https://github.com/cdg3888/Plexoh-F2/actions/runs/50692731669).
- [x] Verificar que el Debug Test publica reportes de Robolectric, Lint y análisis estático/cobertura como artefactos separados.
- [x] Corregir las condiciones de ejecución de jobs para que las comprobaciones Debug Test corran en eventos `push` de la rama; commit `63752566fe3efa6368f14e7b4d4179dd36d168ad`.
- [x] Hacer que un fallo en el comando de Lint haga fallar el job, quitando `continue-on-error` del paso principal; commit `69b87eb7fd95952e8cdbef22acb6f462b4edc167`. CI confirmó que el fallo ya no queda oculto.
- [ ] Diagnosticar el fallo intermitente de Gradle detectado al ejecutar Lint: `:app:checkMobileDebugAarMetadata FAILED` con `Cannot invoke "java.util.List.get(int)" because "path" is null`. En Debug Test #44 la tarea quedó `UP-TO-DATE` y Lint terminó correctamente, por lo que el fallo no se reprodujo; todavía no hay evidencia de causa raíz confirmada. Se conserva `--stacktrace` para la próxima reproducción.
- [ ] Revisar memoria/heap y concurrencia de Gradle en Release para evitar el OOM observado anteriormente; no aumentar memoria a ciegas.
- [ ] Ejecutar regresión de Release móvil cuando corresponda y haya secretos de firma disponibles; Debug Test no sustituye Release.
- [ ] Revisar PR #2: diff, base/head, workflows y CI; mantenerlo en borrador hasta estar listo.
- [x] Eliminar los `System.err.println` diagnósticos temporales y `failure.printStackTrace(System.err)` de `TurboHttpDownloader.kt`; commit `599eef347c8a7e39f68f6fefd348daea7c2c567c`. Pendiente validar por CI.
- [ ] Auditar workflows para confirmar que no publiquen releases ni modifiquen `main`.
- [x] En la ejecución #7, los pasos de comprobación de secretos de firma, verificación de firma y limpieza del keystore temporal terminaron correctamente.
- [x] Revisar el workflow de firma: el keystore temporal se limpia con un paso `if: always()`. Se endureció la verificación para que la ausencia de `apksigner` sea un error fatal, no una advertencia que permita subir un APK sin validar; commit `abe43dc849a6308330ba8a73f04f2aafc6969409`. Pendiente confirmar el nuevo workflow en CI.
- [ ] Revisar workflows de cancelación/limpieza y sus errores; no ejecutar acciones destructivas automáticamente.


- [x] Se retiró `3gp` de la clasificación por extensión en el escáner y en la importación local; se priorizan los formatos usados por el usuario (MP4 y HLS/M3U8) sin tocar el soporte de códecs. Commits [`4ff8354`](https://github.com/cdg3888/Plexoh-F2/commit/4ff83544a30fadbde646fbcf5056866e16b4052b) y [`3934800`](https://github.com/cdg3888/Plexoh-F2/commit/3934800e977bff2a22b875335e538e9b28428079). Pendiente validar con CI.

## B. YouTube Hub y Shorts

- [ ] Auditar inicialización de yt-dlp, versiones/componentes, caché y resolución de URLs para explicar la carga lenta.
- [ ] Corregir, si el código lo confirma, la necesidad de actualizar yt-dlp manualmente para que Hub/Shorts carguen rápido.
- [ ] Localizar e integrar/verificar `fetchRelatedRecommendations(...)` donde corresponda.
- [ ] Auditar e implementar `preload(...)` real para reducir espera sin consumo excesivo de memoria/red.
- [ ] Resolver paginación que se detiene en 60 elementos: páginas adicionales, deduplicación, posición y errores/reintentos.
  - Segundo hallazgo: la primera página híbrida (web/InnerTube) inicializaba el offset del fallback yt-dlp con el número de elementos híbridos. Como ambas fuentes no garantizan el mismo orden ni los mismos IDs, ese offset podía saltarse Shorts del resultado yt-dlp. El cursor ahora comienza en 0; la deduplicación del ViewModel evita añadir URLs ya presentes. Falta validar en CI y probar la paginación completa.
  - Hallazgo de auditoría: la ruta alternativa yt-dlp limitaba explícitamente la recuperación a 60 resultados. Se amplió a 300 como límite de seguridad; todavía falta validar paginación/deduplicación en CI y revisar una estrategia de páginas que no vuelva a recuperar todos los resultados anteriores.
- [ ] Revisar feed/estado al cambiar de pantalla, volver atrás, rotar, reanudar y cerrar.
- [ ] Revisar `YouTubeHubMiniBar`: progreso, botón Siguiente, visibilidad y sincronización.
- [ ] Auditar coordinación entre `PlexohPlaybackService` y `YouTubeHubPlaybackService` para evitar sesiones duplicadas o audio cortado.
- [ ] Probar Hub y Shorts por separado y en secuencia: reproducción continua, recomendaciones y precarga.
- [ ] Hacer regresión de descargas de YouTube y Shorts. El usuario indicó que funcionaban; preservar esa función.
- [ ] Añadir pruebas automatizadas de paginación, deduplicación, precarga, recomendaciones, errores yt-dlp y ciclo de vida cuando sea viable.

## C. Karaoke — calidad, rendimiento y memoria en dispositivo real

- [x] El usuario completó la prueba del segundo audio (~3 minutos): la eliminación de voz fue excelente, pero el trabajo avanzó solo del 25–28% durante unos 30 minutos y terminó interrumpido por falta de memoria. La calidad de separación debe preservarse; el foco inmediato es reducir el pico de RAM y medir el coste de cada etapa.
- [ ] Investigar el cierre por falta de memoria después de descargar el modelo IA y comenzar el trabajo; se observó «Proceso de Karaoke interrumpido».
- [ ] Trazar el ciclo del modelo ONNX: carga, inferencia, buffers/tensores, resultados, cancelación y liberación.
- [x] Auditoría inicial: `MdxNetAudioProcessor` mantenía una copia completa adicional de la salida ONNX (`outArray`, ~12 MiB) antes de copiarla a los cuatro planos reutilizables. Se eliminó esa copia y ahora se lee directamente en los planos; se valida que la salida tenga suficientes valores. Commit `26da01db2d7a72f42b44a4868c4f3e67fa22480f`. Pendiente CI y prueba real.
- [x] Añadir instrumentación de duración por fragmento y heap libre/total/máximo en `MdxNetAudioProcessor`, sin registrar contenido ni rutas del audio. Commit `2398031af12f489d365a7498e1eb9f241f6c58ba`. Pendiente CI y lectura de logs de una ejecución real.
- [ ] Determinar si la lentitud está dominada por creación/carga de sesión, inferencia ONNX o FFT/STFT/ISTFT; no cambiar parámetros de audio ni el modelo hasta tener medidas.
- [x] `OnnxStemSeparatorEngine` ahora propaga `OutOfMemoryError` en vez de intentar el fallback FFmpeg después de agotar memoria. Commit `5c7d0f3d9ee50dbb5c892794d3c0df963f2feb22`. Pendiente CI; validar también que Worker notifique el fallo sin volver a presionar la memoria.
- [ ] Buscar más copias innecesarias y picos de memoria; medir antes de cambiar arquitectura.
- [ ] Verificar liberación de sesiones, tensores, streams, archivos temporales y recursos nativos en éxito/error/cancelación.
- [ ] Revisar concurrencia y tamaño de fragmentos para dispositivos con RAM limitada.
- [ ] Mejorar estado/notificación ante cancelación o fallo, sin confundirlo con éxito.
- [ ] Probar en teléfono Android real de recursos limitados; los tests unitarios no sustituyen esta prueba.
- [ ] Añadir pruebas de cancelación, limpieza y errores de memoria cuando puedan simularse.
- [ ] Acelerar significativamente la separación de stems/karaoke conservando la eliminación de voz, la calidad y la ausencia de artefactos; priorizar el audio de 3 minutos y no degradar el resultado excelente obtenido en clips cortos.
- [ ] **Tarea posterior solicitada:** mostrar en la interfaz el tiempo transcurrido desde el inicio y una estimación del tiempo restante.
- [x] La condición de esperar la prueba del segundo audio quedó satisfecha el 2026-12-21; ya se puede optimizar rendimiento/memoria con la calidad como criterio de aceptación.

## D. WorkManager y pruebas

- [x] Se incorporaron correcciones previas de tests WorkManager en la rama de trabajo.
- [x] En la ejecución #7, las pruebas unitarias Mobile/TV pasaron.
- [x] En Debug Test #50692731669, el job de pruebas unitarias terminó con éxito.
- [ ] Revisar estabilidad de `KaraokeWorkScheduler.kt`, enqueue único y observación de ID/resultados bajo condiciones de carrera.
- [ ] Confirmar compatibilidad de `androidx.work:work-testing:2.10.0` y `WorkManagerTestInitHelper` con la configuración del proyecto.
- [ ] Mantener expectativas de `runAttemptCount` alineadas con el comportamiento real de retry.
- [ ] Repetir pruebas relevantes para detectar flakiness y registrar tareas omitidas/fallidas por separado.

## E. Gestor de descargas y Turbo HTTP Downloader

- [ ] Validar por CI y dispositivo real la precisión del tamaño y el progreso de las tarjetas de descargas activas. La descarga funciona; mantener el alcance en presentación/estado, sin reescribir el motor.
- [x] Corregir el tamaño activo mostrado por yt-dlp: no usar el tamaño estimado del formato como si fuera un total real cuando el motor aún no informa longitud; actualizar el total desde el progreso reportado por el motor. Commit [`85f4b8a`](https://github.com/cdg3888/Plexoh-F2/commit/85f4b8ac41c4b32debb2dbf098555b6184c358ac). Pendiente validar por CI y comprobar casos de tamaño desconocido/multistream.
- [x] Corregir el tamaño final guardado: `MediaDownloadWorker` ahora usa `finalFile.length()` como tamaño real al completar, en vez de preferir un `progress.totalBytes` mayor que el archivo generado. Commit [`0fb94dc`](https://github.com/cdg3888/Plexoh-F2/commit/0fb94dc83355746ebfa4f9b987441a383adb6e21). Pendiente validar por CI.
- [ ] Auditar respuestas HTTP 206, `Content-Range`, longitud y cantidad de bytes.
- [ ] Verificar rangos inválidos, respuestas parciales inconsistentes, servidor sin Range, reintentos y fallback secuencial.
- [ ] Confirmar limpieza/reanudación de archivos parciales sin corromper el destino.
- [ ] Revisar concurrencia, cancelación, timeout, cierre de conexiones y uso de memoria/almacenamiento.
- [ ] Mantener/expandir pruebas Robolectric para evitar errores de Android framework no simulado.
- [x] Retirar los mensajes temporales de `System.err` de `TurboHttpDownloader.kt`; commit `599eef347c8a7e39f68f6fefd348daea7c2c567c`. Pendiente validar por CI.

## F. DLNA, transcodificación y compatibilidad Android

- [ ] Revisar mutex de transcodificación y confirmar que procesos FFmpeg no se ejecuten en conflicto.
- [ ] Verificar límites de salida FFmpeg, temporales, terminación del proceso y limpieza en todos los caminos.
- [ ] Probar destrucción de procesos en API 24/25 y API 26+.
- [ ] Revisar `DlnaCompatibilityTranscoder.kt` y `KaraokeBridgeModule.kt` ante errores, cancelación y cierre.
- [ ] Probar DLNA/transcodificación en dispositivos o entornos adecuados; compilar no basta.

## G. Navegación, arquitectura y regresión funcional

- [ ] Auditar navegación real Mobile/TV y contrastar `PlexohNavigation.kt` con copias auxiliares para detectar divergencias.
- [ ] Confirmar qué archivos/módulos compila Gradle y cuáles son auxiliares; no tratar copias no usadas como implementación activa.
- [ ] Auditar funcionalidades principales del navegador y reproductores, rutas de error, permisos y ciclo de vida.
- [ ] Revisar logs y reportes Lint; resolver problemas reales y documentar advertencias justificadas.
- [ ] Ejecutar regresión por módulo y prueba integrada de flujos críticos.
- [ ] Verificar que cambios de Hub/Shorts, Karaoke, downloader o DLNA no rompan funciones existentes.

## H. API, seguridad y calidad

- [ ] Verificar minSdk/targetSdk/compileSdk, Kotlin/Gradle/plugins y dependencias antes de actualizar; evitar upgrades innecesarios.
- [ ] Revisar permisos, secretos, archivos temporales y datos sensibles en logs.
- [ ] Confirmar ausencia de telemetría/analítica no solicitada y de dependencias innecesarias.
- [ ] Verificar instalación/arranque y variantes/arquitecturas esperadas de los APK.
- [ ] Registrar por tarea: evidencia inicial, archivos modificados, commit/PR, pruebas, resultado y pendientes.

## I. Cierre controlado

- [ ] Revisar todas las secciones antes de cerrar la lista.
- [ ] Preparar resumen de cambios y resultados verificables.
- [ ] Esperar autorización explícita antes de fusionar PR #2 a `main`.
- [ ] Esperar autorización explícita antes de publicar cualquier Release.

## Historial de actualizaciones

### 2026-12-21
- Se registró la prueba del segundo audio (~3 min): eliminación de voz excelente, pero progreso extremadamente lento (25–28% tras ~30 min) y proceso interrumpido por memoria. Se eliminó la copia redundante de salida ONNX (~12 MiB), se añadió validación de tamaño de salida, medición de duración/heap por fragmento y se impide el fallback FFmpeg después de `OutOfMemoryError`. Commits `26da01d`, `2398031`, `5c7d0f3`. CI Debug Test en curso tras la actualización del maestro.

### 2026-12-20
- Se corrigió el workflow Debug Test para que Android Lint sea una verificación obligatoria y no quede verde si falla el comando principal; commit [`69b87eb`](https://github.com/cdg3888/Plexoh-F2/commit/69b87eb7fd95952e8cdbef22acb6f462b4edc167). La nueva ejecución debe validar este cambio.
- La ejecución de Debug Test `50694765962` detectó un fallo real al ejecutar Lint: `:app:checkMobileDebugAarMetadata FAILED` con `Cannot invoke "java.util.List.get(int)" because "path" is null`; por eso no se marca CI como verde. Se agregó `--stacktrace` al comando para identificar la causa en la siguiente ejecución. Las ejecuciones anteriores se cancelaron al llegar nuevos pushes por la concurrencia del workflow; la ejecución final sobre el estado actual debe ser la evidencia de validación.
- Se retiraron los mensajes de diagnóstico temporales de `System.err` y la impresión directa del stack trace de `TurboHttpDownloader.kt`; commit [`599eef3`](https://github.com/cdg3888/Plexoh-F2/commit/599eef347c8a7e39f68f6fefd348daea7c2c567c). La validación automática de este cambio queda pendiente hasta que termine el workflow disparado por el push.
- Se creó el checklist en `remejora-karaoke`; el original en `docs/maestro-pendientes` se conserva sin modificar.
- Debug Test #50692731669: pruebas unitarias, Robolectric, Lint/análisis estático y compilación del APK arm64-v8a: **todos los jobs ejecutados terminaron en éxito**. Release fue omitido por diseño.
- Validación completa #50664151678: job principal en éxito, incluida la compilación y verificación de firma de Release móvil y la limpieza del keystore temporal. Sigue pendiente comprobar firma y SHA-256 inspeccionando el APK descargado.
- No se fusionó PR, no se publicó Release y no se modificó `main`.

## Criterio para marcar tareas como completadas

Marcar [x] solo con evidencia concreta: implementación revisada, prueba pertinente ejecutada y resultado comprobado. Si depende de dispositivo físico, secreto o servicio externo no disponible, mantenerla abierta y anotar la limitación y el paso manual necesario.


### Verificación posterior — 2026-12-20 (Debug Test #44 y artefacto Release #7)
- Debug Test #44 terminó con éxito en commit `d964993b292b915f66afe67cad5e8f5b81a803a0`: Lint/análisis estático, Robolectric, unit tests JVM y APK Debug aprobados; Release fue omitido por diseño.
- El error previo de `:app:checkMobileDebugAarMetadata` no se reprodujo: el log muestra `UP-TO-DATE` y `BUILD SUCCESSFUL`. No se afirma que su causa raíz esté corregida.
- Se descargó el artefacto `Plexoh-APK-Release-Mobile-Sin-Publicar` (artefacto #17381299586) y se extrajeron cuatro APK: arm64-v8a, armeabi-v7a, x86 y x86_64.
- Los SHA-256 calculados localmente sobre cada APK coincidieron con los archivos `.sha256` incluidos:
  - arm64-v8a: `166a0ea13b239fe29c7d83a44c3e98666b3b916d064897c86c92926a7c37e61d`
  - armeabi-v7a: `06fe0c2a3e4d9792a430233f333ef33c70adc78de5dc4419f6adb67b8abc4b23`
  - x86: `7b014a380c0040a87bdbf2c9da73389899788f3f70af459924bc3f7074c5997d`
  - x86_64: `8c7076a15268df77eb06644e3583aeed7a097e6318db453433567d3f795c9eda`
- El log del workflow #7 registra `apksigner verify --verbose` exitoso para los cuatro APK; APK Signature Scheme v2 figura como válido.
- El cambio de limpieza de diagnósticos de `TurboHttpDownloader.kt` y el gate obligatorio de Lint quedan incluidos en el commit validado por Debug Test #44.
- No se modificó `main`, no se fusionó PR ni se publicó un Release.

- Se endureció `.github/workflows/Validación completa sin publicar.yml`: si `apksigner` no está disponible, el job falla y no sube un APK Release sin verificar. Commit [`abe43dc`](https://github.com/cdg3888/Plexoh-F2/commit/abe43dc849a6308330ba8a73f04f2aafc6969409). La limpieza del keystore ya estaba configurada con `if: always()`; falta validar el nuevo comportamiento en una ejecución del workflow completo.


### Auditoría YouTube Hub y Shorts — 2026-12-20
- Se confirmó que `NewPipeMediaEngine.fetchYouTubeHubCategory()` limitaba el fallback de Shorts basado en yt-dlp a 60 resultados. Se amplió el tope a 300, manteniendo un límite explícito de seguridad; la tarea de paginación sigue abierta hasta validar el comportamiento y deduplicación en CI.
- La revisión detectó que todavía no hay pruebas unitarias dedicadas a `NewPipeMediaEngine`, `ShortsViewModel` ni `YouTubeHubPlaybackManager`; añadir cobertura de paginación, precarga y ciclo de vida sigue pendiente.
- No se tocó `main`, no se creó ninguna rama nueva y no se fusionó ni publicó nada.

- Corrección adicional de paginación Shorts: el cursor de yt-dlp comienza en offset 0 cuando la primera página procede del fallback híbrido, evitando asumir que ambos proveedores devuelven los mismos elementos/orden. Commit pendiente de validación por CI.


### YouTube Shorts — caché de búsquedas yt-dlp
- Se añadió una caché en memoria por consulta para reutilizar durante 2 minutos resultados de yt-dlp cuyo límite solicitado ya cubra la petición actual; las entradas se acotan a MAX_HUB_CACHE_ENTRIES y se eliminan primero las más antiguas. Esto evita repetir exactamente la misma búsqueda al reintentar o al reutilizar una página con un límite ya cubierto.
- Se serializaron las búsquedas yt-dlp por consulta mediante `Mutex` y se volvió a comprobar la caché dentro del bloqueo: las solicitudes concurrentes para una misma consulta ya no inician ejecuciones simultáneas redundantes. Las consultas distintas pueden continuar en paralelo; si una petición necesita un límite mayor que el cacheado, todavía debe ejecutar una búsqueda ampliada.
- La caché no elimina todavía el coste inherente de ampliar el límite en páginas sucesivas (por ejemplo, de 15 a 30 resultados), porque yt-dlp no entrega aquí un cursor de continuación reutilizable. Esa optimización queda pendiente de medir y validar antes de cambiar la estrategia de búsqueda.
- Pendiente validar con CI y probar navegación real para confirmar que la serialización y la caché no causan omisiones ni duplicados.


### YouTube Shorts — evitar búsquedas yt-dlp duplicadas en paralelo
- Se añadió un mutex por consulta normalizada en `fetchShortsViaYtDlp`. Tras esperar el bloqueo, la función vuelve a revisar la caché; así, una segunda llamada concurrente puede reutilizar el resultado recién calculado en vez de lanzar otra búsqueda idéntica.
- Los fallos de transporte/JSON no se guardan en caché, para no conservar errores transitorios. Las consultas diferentes no se bloquean entre sí.
- La limitación de paginación permanece: si la siguiente página requiere un límite mayor, yt-dlp vuelve a consultar con ese límite. CI y pruebas funcionales quedan pendientes tras este commit.


### YouTube Shorts — pruebas de política de paginación y deduplicación
- Se incorporó `ShortsPaginationPolicy` para centralizar el corte por offset, la decisión de continuar y la deduplicación por identidad del vídeo entre URLs de YouTube equivalentes; para URLs no YouTube, normaliza host/ruta e ignora query y fragmento.
- Se añadieron pruebas unitarias para páginas de 15 elementos, límites/offsets, decisión de cursor y deduplicación de URLs equivalentes entre proveedores.
- La implementación y las pruebas quedan pendientes de validación por GitHub Actions. Estas pruebas de política no sustituyen la prueba funcional real con respuestas de YouTube ni demuestran todavía que no haya omisiones en todos los proveedores.


### Prioridades de formatos multimedia — 2026-12-21
- Criterio confirmado por el usuario: priorizar los formatos de uso real **MP4** y **HLS/M3U8**, y revisar compatibilidad de vídeo **H.264/AVC, VP9 y AV1** según el contenedor, el dispositivo y el decodificador disponible.
- **3GP no es una prioridad funcional** para el usuario. La corrección que evita clasificar archivos 3GP como audio se conserva como ajuste defensivo de clasificación, pero no se invertirán tareas de desarrollo o pruebas manuales específicas en ese formato.
- La validación pendiente de biblioteca/miniaturas debe comprobar que las miniaturas de audio y vídeo se almacenan y resuelven por separado, sin colisiones, y priorizar MP4 y contenido HLS/M3U8 cuando aplique. Para HLS, distinguir la lista de reproducción de sus segmentos y no asumir que una URL .m3u8 siempre se comporta como un archivo de vídeo local.
- El workflow [Debug Test #50737441680](https://github.com/cdg3888/Plexoh-F2/actions/runs/50737441680), sobre el commit `15939153fb3b0f1bc391c9b54a0e328ed84acf40`, terminó con éxito: pruebas JVM Mobile/TV, Robolectric Mobile/TV, Lint/análisis estático y APK Debug arm64-v8a. El job Release fue omitido. Esto valida CI, pero no sustituye la comprobación visual de miniaturas ni garantiza soporte de cada códec en cada dispositivo.


### Informe de ejecución y revisión — 2026-12-21 (Debug Test #77)

- [x] La ejecución final [Debug Test #50776028816](https://github.com/cdg3888/Plexoh-F2/actions/runs/50776028816), run #77, terminó en **success** sobre el HEAD de `remejora-karaoke`, commit `8a94c268dbd6ac36c3d302e962d26595776d4910`.
- [x] Jobs ejecutados: **Compilar APK Debug**, **Pruebas Unitarias (JVM)**, **Lint y Análisis Estático** y **Pruebas Robolectric**: todos terminaron en éxito.
- [x] Artefactos publicados sin expirar al momento de la revisión: `Debug-Test-arm64-v8a` (116.192.810 bytes), `Plexoh-Lint-Report-Debug` (74.809 bytes), `Plexoh-Robolectric-Reports-Debug` (67.213 bytes) y `Plexoh-StaticAnalysis-And-Coverage` (836.980 bytes).
- [ ] El job **Compilar APK Release** fue omitido por diseño. El resultado verde de #77 no valida Release ni firma.
- [x] Los runs #75 (commit `4ff8354`) y #76 (commit `3934800`) fueron cancelados por pushes posteriores; la ejecución #77 valida el HEAD que contiene ambos cambios, aunque no valida comportamiento funcional de 3GP ni miniaturas.
- [x] Revisión del código actual: las miniaturas se dirigen a carpetas separadas `thumbnails/audio`, `thumbnails/video` y `thumbnails/images`; la reparación de miniaturas se ejecuta al volver a descubrir archivos existentes. No se encontraron tests dedicados para `PlexohDownloadsFolderScanner`, `VideoThumbnailExtractor` ni la reparación en `RoomLibraryRepository`; agregar pruebas específicas sigue pendiente.
- [ ] Hallazgo para auditoría siguiente: el escáner de archivos locales no incluye `m3u8` en `VIDEO_EXTENSIONS`. No debe agregarse automáticamente sin distinguir una playlist HLS de un archivo multimedia local; hay que revisar por separado la resolución y reproducción de URLs HLS/M3U8 y evitar tratar segmentos como vídeos independientes.
- [ ] No se verificó la presentación visual en dispositivo físico; CI verde no prueba que las miniaturas se vean correctas ni que AV1/VP9/H.264 funcionen en todos los dispositivos.
- No se fusionó PR #2, no se publicó Release y no se modificó `main`.


### Auditoría de miniaturas — corrección de limpieza de archivos antiguos (2026-12-21)

- [x] Hallazgo confirmado: la reparación y regeneración comparaban `oldFile.parentFile == thumbnailsDir`. Desde que las miniaturas se separaron en `thumbnails/audio`, `thumbnails/video` y `thumbnails/images`, esa condición no detectaba los archivos dentro de subdirectorios y podía dejar miniaturas antiguas huérfanas tras reemplazarlas.
- [x] Se centralizó una comprobación de contención por ruta canónica (`isThumbnailWithinRoot`) y se aplicó a los puntos de reemplazo/eliminación de miniaturas generadas. La comprobación limita el borrado al árbol administrado de miniaturas y acepta tanto rutas antiguas en la raíz como rutas actuales anidadas.
- [x] Se añadieron pruebas Robolectric para verificar que los directorios audio/vídeo/imágenes permanecen separados y que la comprobación acepta rutas anidadas dentro de la raíz, pero rechaza rutas externas y la propia raíz.
- [ ] Ejecutar Debug Test y revisar los resultados de unit tests, Robolectric, Lint y APK Debug arm64-v8a. Hasta que termine CI, los nuevos tests y el cambio de limpieza no se consideran validados.
- [ ] Sigue pendiente una prueba funcional en teléfono físico con varias pistas de audio con/sin portada y vídeos MP4, incluyendo regeneración y limpieza; no afirmar validación visual solo por CI.


### Miniaturas — validar compresión JPEG y archivo generado (2026-12-21)

- [x] Hallazgo confirmado en `VideoThumbnailExtractor.kt`: las rutas de fotograma de `MediaMetadataRetriever` y fallback `ThumbnailUtils` ignoraban el booleano devuelto por `Bitmap.compress()` y asignaban la ruta sin validar que el JPEG pudiera decodificarse.
- [x] Se centralizó la escritura JPEG: comprueba el retorno de compresión, vacía/sincroniza el archivo, valida dimensiones y decodificación real de píxeles, y elimina el archivo ante fallo.
- [x] Se aplicó el mismo escritor validado a portada incrustada de audio, extracción principal de vídeo y fallback `ThumbnailUtils`. FFmpeg ya tenía una comprobación básica de existencia/tamaño; su validación de contenido queda como posible mejora posterior.
- [x] Se añadieron pruebas Robolectric para JPEG válido y rechazo de archivos vacíos/no-imagen.
- [ ] Pendiente validar los nuevos tests y el cambio con GitHub Actions; la ejecución anterior tuvo un fallo previo en `:app:checkMobileDebugAarMetadata`, por lo que no se debe atribuir a aserciones de miniaturas sin evidencia.
- [ ] Pendiente prueba funcional en teléfono físico con MP4 y audios con artwork. No afirmar validación visual por CI únicamente.


- [x] Resultado de GitHub Actions #82: APK Debug arm64-v8a y Lint pasaron; las pruebas JVM/Robolectric sí llegaron a ejecutar y detectaron que Robolectric aceptaba como decodificable un archivo de texto arbitrario. Se reforzó el validador exigiendo la firma JPEG SOI `FF D8` antes de decodificar.
- [ ] Revalidar el commit `88f4932b` en CI; la ejecución #82 queda como fallo real de la prueba de contenido inválido, no como fallo de dependencias ni de `checkMobileDebugAarMetadata`.

### Auditoría de miniaturas — 2026-12-21 (validación del fallback FFmpeg)
- Hallazgo: `VideoThumbnailExtractor.extractThumbnailWithFfmpeg()` aceptaba la salida cuando el proceso terminaba con código 0 y el archivo tenía longitud mayor que cero; no verificaba que fuera una imagen JPEG decodificable.
- Corrección aplicada en `app/src/main/java/com/cdgapp/plexoh/data/worker/VideoThumbnailExtractor.kt`: ahora la salida FFmpeg debe superar `isValidJpegThumbnail()`, que comprueba firma JPEG SOI, dimensiones y decodificación de píxeles. La comprobación reutiliza el validador existente y no añade dependencias.
- Commit: `eb2907cda8bf6adfe1ee1d34654d3bdcf34704f6`. Pendiente validar por CI después de este cambio.
- Sigue pendiente la prueba funcional en teléfono real con MP4 y archivos de audio con portada; CI no demuestra el resultado visual.
- Próxima auditoría: localizar la implementación activa del escáner local y verificar si reconoce playlists HLS `.m3u8` sin confundirlas con segmentos multimedia ni archivos descargables independientes.

### Auditoría HLS/M3U8 y miniaturas — 2026-12-21
- Se confirmó que el escáner local no incluía `.m3u8` en `VIDEO_EXTENSIONS`; una playlist podía importarse como `OTHERS` si el proveedor no entregaba un MIME `video/*`.
- Se actualizó `PlexohDownloadsFolderScanner.kt` para reconocer `.m3u8` como elemento `VIDEO` y etiquetarlo como `HLS`. Se omite la extracción de fotogramas sobre la playlist porque no es un contenedor de vídeo y puede disparar trabajo FFmpeg inútil.
- Se actualizó `RoomLibraryRepository.kt` para mantener la categoría `VIDEO` y etiqueta `HLS` al importar playlists por la ruta web/local.
- Se añadió `PlexohDownloadsFolderScannerTest.kt` para comprobar reconocimiento de `.m3u8` sin confundir `.m3u`, `.mp4` ni temporales.
- Commits relacionados: `2f93f567`, `163e3a03`, `0d08fda1`, `6e1af120`, `ec4c023e`.
- En `VideoThumbnailExtractor.kt`, el fallback FFmpeg ahora valida firma JPEG, dimensiones y decodificación antes de aceptar la ruta; commit `eb2907cd`. Se añadió una prueba para rechazar JPEG truncado con firma SOI/EOI; commit `e34d158c`.
- **Validación pendiente:** no se encontró una ejecución de Actions asociada a los commits creados mediante el conector; la ejecución #85 fue cancelada antes de validar el cambio FFmpeg. No marcar estas pruebas como aprobadas hasta disponer de una ejecución no cancelada.
- **Prueba de dispositivo pendiente:** verificar reproducción real de una playlist HLS con sus segmentos accesibles; clasificarla como `VIDEO/HLS` no demuestra por sí solo que todos los casos de reproducción local funcionen.

### Auditoría Turbo HTTP Downloader — 2026-12-21 (rango grande y fallback)
- Hallazgo: la comprobación de capacidad restante de cada segmento convertía bytes restantes a `Int`; en rangos de más de 2 GiB esa conversión podía desbordarse y rechazar segmentos válidos. Se reemplazó por una comparación `Long` sin conversión.
- Hallazgo: el fallback de descarga paralela capturaba `Throwable`, lo que incluía errores fatales de la JVM como `OutOfMemoryError`. Ahora captura `Exception`; las cancelaciones siguen propagándose por su captura explícita anterior.
- Se añadió prueba de cobertura de ventanas para un archivo de 5 GiB. Esto verifica particionado/cobertura, pero no sustituye una transferencia real de varios GiB.
- Commits: `0a9098d2`, `328f75d5`, `77aba053`, `6c444cc8`.
- **Validación pendiente:** no hay ejecución Actions confirmada para estos commits. Mantener pendientes las pruebas de reanudación, respuestas parciales, cancelación, temporales y concurrencia hasta CI.
- Siguiente punto de auditoría del downloader: validar estrictamente el archivo de metadatos de reanudación (límites/índices/cobertura de ventanas) antes de reutilizarlo; no confiar solo en que el JSON se pueda parsear.

- Continuación de auditoría del downloader: `loadOrInitWindows()` antes aceptaba metadatos JSON parseables sin verificar que las ventanas fueran contiguas, cubrieran exactamente el archivo o tuvieran contadores `downloaded` válidos. Ahora valida índices, límites, continuidad, cobertura completa y progreso dentro de cada ventana; metadatos inválidos hacen que se reconstruyan las ventanas en vez de confiar en el estado corrupto.
- Se añadieron pruebas para huecos, solapamientos, progreso imposible y total distinto. Commits: `d4b0aba9` y `7ba4641c`. Validación por CI aún pendiente; no afirmar que la suite pase hasta obtener una ejecución completada.


### Karaoke — diagnóstico de rendimiento en dispositivo (2026-12-21)

- Prueba física reportada tras las optimizaciones de memoria: el progreso avanzó del 25 % al 26 % en unos 5 minutos y, tras 10 minutos, apenas llegó al 28 % con una pista de 3 minutos. La mejora de memoria no ha resuelto la lentitud percibida.
- Hallazgo en el código: cada fragmento ejecuta STFT estéreo, una inferencia ONNX y dos ISTFT; el FFT personalizado en Kotlin puede ser un cuello de botella, pero no se debe concluir sin mediciones.
- Se añadieron mediciones por fragmento para separar el tiempo de STFT, inferencia ONNX e ISTFT en el log `MdxNetAudioProcessor`. No cambia el modelo, los parámetros de separación ni el audio generado.
- Commit: `5b99fc0e55a2c0cdfe57425178d6daf31c1a8098`.
- [x] CI del perfilado validado en Debug Test #109, commit `4c229fa0194d96a355677d87870cff28e6b9e54b`: APK Debug arm64-v8a, pruebas JVM, Robolectric, Android Lint, detekt, ktlint y Kover finalizaron correctamente. Artefacto `Debug-Test-arm64-v8a` (116.195.421 bytes): https://github.com/cdg3888/Plexoh-F2/actions/runs/50809947895. Release omitido por diseño.
- [ ] Prueba física pendiente con el APK de Debug Test #109: procesar 20–30 segundos y recoger `Perfil chunk: STFT=...ms, ONNX=...ms, ISTFT=...ms` desde Logcat. Con esos datos decidir qué etapa optimizar; no declarar resuelta la velocidad ni cambiar modelo/parámetros/calidad sin evidencia.


### Validación de CI del perfilado Karaoke — 2026-12-21
- Debug Test #109 terminó con éxito en commit `4c229fa0194d96a355677d87870cff28e6b9e54b`: compilación APK Debug arm64-v8a, pruebas JVM Mobile/TV, Robolectric Mobile/TV, Android Lint, detekt, ktlint y Kover aprobados.
- Artefacto `Debug-Test-arm64-v8a`: 116.195.421 bytes, SHA-256 del ZIP `8b1594797481fae6fff4f594bf964b5f2046a9c1d35ad3e408f9a85e3e86af99`, disponible en https://github.com/cdg3888/Plexoh-F2/actions/runs/50809947895.
- La ejecución #108 quedó cancelada, pero #109 validó el commit posterior que incluye la documentación del perfilado. Release se omitió intencionalmente.
- El perfilado solo registra tiempos; todavía no se ha identificado el cuello de botella ni demostrado una mejora de velocidad. La siguiente evidencia necesaria es una prueba corta en dispositivo y sus líneas Logcat `Perfil chunk`.


### Corrección de visibilidad del diagnóstico durante el procesamiento — 2026-12-21
- El informe se escribía en el directorio privado de la aplicación, pero la copia pública a Descargas se hacía solo al retornar `separateStems()`. En trabajos Karaoke de duración muy larga, el usuario no podía ver el TXT mientras seguía procesando.
- `KaraokeStudioWorker` ahora publica una instantánea del diagnóstico en `Descargas/Plexoh/Diagnosticos/diagnostico_karaoke.txt` al primer progreso y luego como máximo cada 30 segundos durante la separación; conserva la publicación al finalizar y ante errores críticos.
- Esto mejora la disponibilidad del informe, no acelera por sí mismo la separación. La publicación real y el comportamiento en Android siguen pendientes de validación física tras instalar el APK nuevo.
- Commit de código: `11fb6567e60bf3caaf9b99f563c67e6aa02630ef`. No se modificó el modelo ONNX ni los parámetros de separación.

### Resultado del diagnóstico físico Karaoke — 2026-12-21
- Informe aportado desde Samsung SM-A750G, Android 10, ABI arm64-v8a, 8 procesadores visibles, heap máximo JVM 512 MiB.
- Audio de 20,256 s: procesamiento completo en 436.707 ms (7 min 16,7 s), seis fragmentos; factor de tiempo real 0,0464x, equivalente a unas 21,6 veces más lento que tiempo real.
- Acumulados: STFT 2.945 ms (0,67 %), ONNX 429.846 ms (98,43 %), ISTFT 2.879 ms (0,66 %). La inferencia ONNX es inequívocamente el cuello de botella; optimizar primero STFT/ISTFT no resolverá el problema principal.
- Cada inferencia ONNX tardó aproximadamente 68,6–76,9 s por fragmento. Heap libre reportado: 11 MiB con heap total 146 MiB (máximo 512 MiB); esto justifica vigilar memoria, pero no prueba por sí solo que haya ocurrido OOM.
- Resultado funcional: `RESULTADO=OK`, salida de 3.573.156 bytes y duración procesada de 20,256 s. El informe no mide calidad perceptual ni demuestra ausencia de artefactos.
- Próxima investigación: medir/registrar configuración real de ONNX (número de hilos, optimización y proveedores disponibles) y comparar una variante controlada de concurrencia CPU sin cambiar modelo, formato, ventanas, solapamiento ni parámetros de separación. No activar NNAPI ni sustituir el modelo sin prueba comparativa de calidad y rendimiento.
- Validación de CI del código de publicación periódica del diagnóstico: ejecución #50874935017 completada con éxito; pruebas JVM, Robolectric, Lint/análisis estático y APK Debug aprobados; Release omitido intencionalmente. https://github.com/cdg3888/Plexoh-F2/actions/runs/50874935017
- Pendiente: instalar el APK de esa ejecución si la prueba física se hizo con una versión anterior. No pedir más audios de prueba hasta tener una hipótesis de optimización verificable.

### Primera optimización controlada de inferencia ONNX — 2026-12-21
- Cambio experimental en `OnnxStemSeparatorEngine.kt`: se cambia `BASIC_OPT` por `ALL_OPT` para permitir las optimizaciones completas de grafo disponibles en ONNX Runtime. No se cambia el modelo, tensor de entrada/salida, STFT/ISTFT, tamaño de fragmento ni solapamiento.
- El TXT ahora registra la configuración efectiva de inferencia: hilos intra-op, nivel de optimización, indicador de dispositivo low-RAM y memoria de sistema disponible al crear la sesión. Esto permite interpretar una futura comparación en el Samsung SM-A750G.
- Commits: `da935ea9` (metadatos en diagnóstico) y `1d446672` (ALL_OPT y registro de configuración).
- **Hipótesis, no resultado demostrado:** ALL_OPT puede reducir trabajo durante la inferencia frente a BASIC_OPT, pero el aumento de tiempo de carga o memoria y el efecto real dependen del modelo/runtime. No afirmar aceleración hasta validar CI y medir con APK nueva en el mismo dispositivo y un audio comparable.
- Próximo paso: confirmar Actions; si compila, comparar tiempo total, tiempo ONNX por fragmento, memoria y calidad frente al informe anterior (20,256 s de audio, 436.707 ms totales, 429.846 ms ONNX). Si no mejora o causa presión de memoria, revertir o probar otra configuración aislada.


### Resultado de la prueba física de ALL_OPT y reversión — 2026-12-21
- En el Samsung SM-A750G, con el mismo audio de 20,256 s y `ONNXIntraOpThreads=1`, `ALL_OPT` terminó en 834.669 ms (13 min 54,7 s), con 825.012 ms acumulados en ONNX.
- Comparación con la referencia previa `BASIC_OPT`: 436.707 ms totales y 429.846 ms ONNX. `ALL_OPT` tardó aproximadamente 1,91 veces más (91,1 % de regresión); no es una optimización válida para este dispositivo con esta configuración.
- El informe nuevo muestra `heapLibreMiB=0` en varios fragmentos y `heapMaxMiB=512`. No demuestra por sí solo un OOM, pero es una señal para vigilar memoria y evitar aumentar la concurrencia sin una prueba controlada.
- Se revierte únicamente el nivel de optimización del grafo a `BASIC_OPT`; se conserva `intraOpThreads=1`, el mismo modelo, el tamaño de fragmento, STFT/ISTFT, solapamiento y parámetros de separación. El diagnóstico seguirá registrando la configuración efectiva.
- Próximo paso: compilar y validar CI con la reversión; después comparar en el mismo teléfono y con el mismo audio. No afirmar mejora de calidad ni velocidad hasta medir. Solo entonces evaluar una prueba separada de 2 hilos, vigilando memoria y calidad instrumental.

## J. Organización de interfaz y experiencia de uso — solicitado 2026-12-22

### Principios obligatorios
- [ ] **No quitar ninguna función existente.** El objetivo es organizar, simplificar el acceso y mejorar la experiencia; no reducir capacidades.
- [ ] **Protección estricta de Sniffing/Media Sniffer, NewPipeExtractor y yt-dlp:** no eliminar, reemplazar, reescribir ni refactorizar sus implementaciones, flujos, integraciones, contratos ni dependencias para esta tarea. Solo se permiten correcciones puntuales o mejoras de interfaz, estabilidad, compatibilidad y rendimiento que preserven el comportamiento. No modificar esas funciones por conveniencia arquitectónica.
- [ ] No modificar ni restablecer preferencias existentes, claves de almacenamiento, identificadores de controles, selección de motores ni configuraciones guardadas al reorganizar pantallas.
- [ ] Añadir funciones nuevas de audio, vídeo e IA en módulos o pantallas independientes, evitando cambios innecesarios en las funciones protegidas.
- [ ] Mantener la rama de trabajo; no fusionar a `main`, no publicar Releases y no cancelar ejecuciones sin autorización explícita.

### Inicio y acceso a herramientas
- [ ] Cambiar únicamente el rótulo visible **“Herramientas de Sistema”** por **“Herramientas”**. Mantener todas las opciones existentes y sus acciones: Descarga Masiva, Media Sniffer, Escudo y Filtros, Estudio Karaoke / Extractor IA, Limpiar caché, Apagar app / Detener segundo plano, Transmitir a TV, Ajustes y Librerías y cualquier otra opción presente en el código.
- [ ] Revisar la duplicidad visual entre el engranaje de la esquina superior (junto al botón de tema) y la entrada **“Ajustes y Librerías”**: ambos deben abrir la misma pantalla de ajustes, sin duplicar pantallas ni eliminar accesos. Se puede simplificar el título de la pantalla a **“Ajustes”**, conservando todas las funciones de librerías.
- [ ] Priorizar una experiencia de pocos toques: acciones frecuentes visibles, botones claros, estados y resultados comprensibles y opciones avanzadas disponibles sin obligar al usuario a configurarlas cada vez.
- [ ] Evitar exigir el giro manual de pantalla. Adaptar la interfaz a orientación disponible y móvil/TV; respetar las preferencias del sistema y no interrumpir ni reiniciar reproducción por cambios de orientación innecesarios.
- [ ] Mantener navegación táctil en móviles y navegación por mando/teclado en Android TV, cuando corresponda.

### Reorganización de Ajustes: categorías plegables y buscador
- [ ] Reorganizar la pantalla larga de Ajustes en **secciones expandibles/plegables**, para que cada grupo pueda abrirse y cerrarse. No eliminar ni esconder permanentemente opciones.
- [ ] Añadir una **lupa/campo de búsqueda** que filtre ajustes por nombre, descripción, valor o términos relacionados, incluyendo las opciones dentro de categorías cerradas.
- [ ] Al tocar un resultado de búsqueda, abrir la categoría correcta y llevar el foco/scroll al control correspondiente.
- [ ] Mostrar un mensaje claro si no hay coincidencias y permitir borrar la búsqueda fácilmente.
- [ ] Mantener valores actuales, botones, interruptores, acciones, permisos y dependencias existentes. No cambiar el comportamiento de los controles como parte de la reorganización.
- [ ] Categorías propuestas (ajustar los nombres a los controles reales tras auditar el código, sin perder ningún ajuste):
  1. Apariencia e Inicio: tema/acento, personalización, favoritos, portapapeles y accesos directos.
  2. Privacidad y Escudo: AdBlock, filtros, cookies, sesiones y reglas por página.
  3. Descargas y captura: Turbo HTTP Downloader, descargas masivas, límites, formatos, subtítulos, etiquetas y captura.
  4. Media Sniffer y motores de YouTube: filtros de medios/calidad/duración, NewPipeExtractor, yt-dlp, YouTube-DL Phantom y selector actual de motor.
  5. Reproducción y transmisión: Media3, LibVLC, reproducción de vídeo, PiP, Chromecast/Google Cast, DLNA/UPnP y Smart TV.
  6. Recorte y conversión: motores FFmpeg/Media3 para audio y vídeo, modo automático y fallback.
  7. Audio, Music Hub y Karaoke: caché de audio, formatos, modelos y opciones existentes de karaoke.
  8. Rendimiento y memoria: límites de caché, uso de memoria y opciones reales de rendimiento.
  9. Librerías y actualizaciones: yt-dlp, NewPipeExtractor, FFmpeg, Shield, LibVLC, Media3 y otros componentes que ya muestre la app.
  10. Privacidad, biometría y respaldo: PIN/biometría, exportación y restauración JSON.
  11. Diagnóstico y mantenimiento: registros, copiar/exportar TXT, limpiar diagnóstico y funciones de mantenimiento.
- [ ] Auditar la pantalla real y ubicar **todos** los ajustes actuales en alguna categoría; la lista anterior es organizativa, no una autorización para eliminar controles ni para mover su lógica.

## K. Ampliación de Plexoh: suite multimedia sencilla y modular — propuesta pendiente

### Experiencia y automatización
- [ ] Diseñar las nuevas herramientas para que las operaciones comunes requieran idealmente uno o dos toques: seleccionar archivo, elegir una acción o perfil y ejecutar/guardar.
- [ ] Usar ajustes automáticos razonables según archivo, dispositivo y compatibilidad; mantener opciones avanzadas disponibles de forma opcional.
- [ ] Recordar la última configuración por herramienta cuando sea apropiado, sin cambiar los ajustes globales inesperadamente.
- [ ] Añadir una cola de tareas con progreso real, tiempo transcurrido, estimación restante cuando sea fiable, pausa/cancelación cuando sea segura, resultados y errores claros.
- [ ] Evitar trabajos simultáneos que puedan agotar RAM, CPU, batería o almacenamiento; adaptar concurrencia a las capacidades del dispositivo.
- [ ] No obligar a girar el dispositivo manualmente para acceder a controles. Mantener interfaz adaptable a móvil y TV y controles accesibles.
- [ ] No mostrar estimaciones inventadas: si no hay suficientes datos, indicar que se está calculando o que la estimación no está disponible.

### Herramientas de audio a investigar
- [ ] Estudio de audio con normalización de volumen, ganancia, medidores de pico/clipping y análisis de nivel percibido.
- [ ] Ecualizador, compresor y limitador cuando haya implementación nativa/licencia compatible y el procesamiento pueda realizarse con calidad.
- [ ] Recorte, unión y división de archivos de audio; detección opcional de silencios.
- [ ] Cambio de velocidad preservando el tono, si el motor seleccionado lo soporta con calidad aceptable.
- [ ] Conversión entre formatos compatibles y edición de metadatos/etiquetas ID3 y carátulas, conservando los flujos existentes.
- [ ] Reducción de ruido/restauración por métodos nativos o modelos IA opcionales, sin prometer resultados antes de probarlos.
- [ ] Separación opcional de voz, instrumental, batería, bajo y otros stems únicamente cuando el modelo lo soporte; comparar modelos disponibles y permitir selección explícita, sin ejecutar modelos pesados simultáneamente por defecto.
- [ ] Investigar modelos/implementaciones abiertas como Demucs/ONNX y otras alternativas de separación, verificando el estado del proyecto, compatibilidad Android/ONNX, licencia del código y licencia de cada peso/modelo por separado.
- [ ] Preservar como prioridad la calidad de karaoke ya alcanzada; no sustituir separación neuronal por filtros simples ni aceptar salidas falsas como fallback.

### Herramientas de vídeo a investigar
- [ ] Recortar principio/final, con previsualización y selección sencilla del rango.
- [ ] Comprimir vídeo con perfiles simples (por ejemplo: tamaño menor, equilibrado, alta calidad) y, cuando sea viable, objetivo aproximado de tamaño final.
- [ ] Convertir contenedores/códecs compatibles y ajustar resolución, bitrate, frecuencia de fotogramas y orientación, exponiendo controles avanzados solo cuando se soliciten.
- [ ] Extraer audio, silenciar vídeo, sustituir o sincronizar audio y unir clips si los motores disponibles lo permiten.
- [ ] Crear GIF, miniaturas y hojas de contacto como herramientas independientes si son viables.
- [ ] Priorizar MP4 y HLS/M3U8 según el uso real del usuario; distinguir playlist HLS, segmentos y archivos de vídeo locales. Mantener atención a H.264/AVC, VP9 y AV1 según soporte real del dispositivo.
- [ ] Evaluar Android Media3 Transformer y MediaCodec como opciones nativas para operaciones compatibles; conservar FFmpeg para las herramientas que ya lo usan y no retirar su integración global.
- [ ] En operaciones de recorte/conversión, seleccionar el camino compatible menos costoso: evitar recodificar cuando se pueda copiar sin pérdida y sea seguro; usar aceleración de hardware cuando esté disponible.
- [ ] No afirmar que todo archivo puede recortarse sin recodificación ni que todos los dispositivos soportan los mismos códecs; mostrar errores y alternativas claras.

### IA y módulos opcionales
- [ ] Crear un catálogo/centro de módulos opcionales con búsqueda por Audio, Vídeo, IA, Edición, Restauración y Conversión.
- [ ] Mostrar antes de instalar: nombre, función, origen/código fuente, licencia, licencia del modelo/pesos, tamaño de descarga, espacio requerido, RAM/CPU/GPU aproximadas, formatos de entrada/salida y compatibilidad conocida.
- [ ] Permitir descargar bajo demanda, verificar integridad/checksum, consultar actualizaciones y desinstalar los datos/modelos opcionales sin dañar la app principal.
- [ ] Integrar de forma nativa las funciones ligeras cuando sea razonable; dejar modelos o componentes pesados como descargas opcionales para no inflar innecesariamente el APK.
- [ ] Investigar modelos abiertos para reducción de ruido/restauración de audio, separación de stems, transcripción/subtítulos, mejora de resolución e interpolación de fotogramas. Proyectos candidatos como Real-ESRGAN o RIFE son solo líneas de investigación, no integraciones aprobadas.
- [ ] Verificar por separado licencia, mantenimiento, dependencias, pesos, redistribución, ABI y viabilidad Android de cada proyecto. “Gratis”, “código visible” o “API pública” no bastan para clasificar una herramienta como open source.
- [ ] Solo usar software y modelos con licencias abiertas compatibles y procedencia comprobada. No incorporar servicios propietarios, APIs cerradas, suscripciones ni dependencia obligatoria de servicios web.
- [ ] No descargar ni ejecutar código arbitrario remoto como plugin. Los componentes ejecutables deben incorporarse como dependencias revisadas/compiladas; las descargas bajo demanda deben limitarse a artefactos verificados.
- [ ] Mantener la app base funcional aunque los módulos IA opcionales no estén instalados o no haya conexión.

### Arquitectura, compatibilidad y criterios de aceptación
- [ ] Añadir las herramientas nuevas de manera incremental y aislada; primero inventariar la arquitectura real y las dependencias antes de proponer cambios.
- [ ] Revisar las restricciones de Android 10/API 29 y dispositivos con memoria limitada; no asumir que una biblioteca que requiere API superior es compatible.
- [ ] No añadir bibliotecas grandes ni modelos al APK principal sin una justificación de tamaño, compatibilidad y rendimiento.
- [ ] Probar tiempos, consumo de memoria, temperatura, batería, calidad y compatibilidad con archivos reales antes de declarar una herramienta terminada.
- [ ] Mantener las funciones existentes, especialmente Sniffing, NewPipe, yt-dlp, descargas, escudo/filtros, reproductores, biblioteca, transmisión y herramientas actuales. Las nuevas funciones no son motivo para quitar ni refactorizar las anteriores.
- [ ] Documentar cada integración con licencia y fuente verificadas, tamaño, compatibilidad, limitaciones, pruebas y forma de desinstalación/actualización.
- [ ] Implementar por fases: (1) reorganización de interfaz y Ajustes, (2) herramientas nativas ligeras de audio/vídeo, (3) cola y perfiles rápidos, (4) catálogo IA opcional, (5) pruebas de dispositivo y rendimiento.
- [ ] Ninguna herramienta o propuesta de esta sección se considera implementada hasta que exista cambio de código, pruebas pertinentes y evidencia de funcionamiento.

## Historial de actualizaciones

### 2026-12-22 — Organización de interfaz y ampliación de suite
- Se añadieron requisitos de personalización de Inicio: más temas visuales, mantener pulsado YouTube Hub o Music Hub para reordenarlos, elegir herramientas favoritas y organizar accesos rápidos sin eliminar ni desactivar funciones. Se exige persistencia del diseño, acción de restablecimiento limitada al diseño y alternativas accesibles al gesto de arrastrar.
- Se documentó la petición de renombrar visualmente “Herramientas de Sistema” a “Herramientas”, sin quitar opciones.
- Se documentó que el engranaje superior y “Ajustes y Librerías” deben llevar a la misma pantalla; se propone simplificar el título a “Ajustes” sin perder el apartado de librerías.
- Se añadió la reorganización de Ajustes en categorías plegables con lupa/búsqueda, incluyendo búsqueda dentro de categorías cerradas y navegación al control encontrado.
- Se registró el requisito de UX: pocos clics, acciones frecuentes accesibles, orientación adaptable y sin exigir giro manual, manteniendo soporte móvil/TV.
- Se añadió una propuesta de suite multimedia de audio/vídeo e IA opcional, con procesamiento por lotes, perfiles automáticos, cola de tareas, herramientas de edición/conversión y centro de módulos.
- Se reiteró la restricción de no quitar ni refactorizar las funciones existentes de Sniffing, NewPipe y yt-dlp. Solo se permiten mejoras puntuales que preserven el comportamiento.
- Se estableció que código y pesos de IA deben tener licencias abiertas compatibles verificadas por separado; las herramientas pesadas serán opcionales y bajo demanda.
- Esta actualización es documentación de requisitos: **no implica que las funciones nuevas estén implementadas ni que se haya modificado el código de la app**.



## L. Personalización visual y accesos rápidos de Inicio — solicitado 2026-12-22

### Temas y apariencia
- [ ] Ampliar las opciones de temas visuales de Plexoh, con combinaciones de fondo, superficies, acentos, iconos y contraste; mantener el tema actual como opción y no cambiarlo automáticamente.
- [ ] Ofrecer vista previa del tema antes de aplicarlo y guardar la elección del usuario.
- [ ] Mantener una apariencia legible y coherente en pantallas móviles y Android TV; priorizar contraste, tamaño táctil y fluidez, sin animaciones pesadas obligatorias.
- [ ] No confundir la personalización visual con una reestructuración funcional: los temas no deben alterar acciones, permisos, motores ni preferencias de otras funciones.

### Personalizar la pantalla principal
- [ ] Permitir mantener pulsada la tarjeta **YouTube Hub** para entrar en modo de organización y moverla a otra posición de Inicio.
- [ ] Aplicar el mismo comportamiento a **Music Hub** y a las demás tarjetas o accesos personalizables que se incorporen.
- [ ] Permitir elegir qué herramientas existentes aparecen como **Favoritas / Acceso rápido** en Inicio, para abrirlas con uno o dos toques.
- [ ] Permitir ordenar los accesos favoritos y las tarjetas mediante arrastrar y soltar; ofrecer también controles alternativos accesibles (por ejemplo, “Mover arriba/abajo”) para dispositivos o usuarios donde arrastrar resulte incómodo.
- [ ] Añadir una acción clara **“Personalizar Inicio”** para quien no descubra la pulsación prolongada; el modo de edición debe mostrar qué elementos pueden moverse y cómo guardar/cancelar.
- [ ] Permitir ocultar de Inicio tarjetas o accesos que el usuario no quiera ver, pero sin desinstalar, eliminar ni desactivar la herramienta original: todas las funciones deben seguir disponibles desde su ubicación actual o desde “Herramientas”.
- [ ] Incluir **“Restablecer diseño de Inicio”** como acción opcional y confirmada, sin borrar descargas, favoritos de sitios, biblioteca ni otras preferencias ajenas al diseño.
- [ ] Guardar localmente el orden, visibilidad y selección de favoritos para que persistan al cerrar/abrir la app y al actualizarla.
- [ ] Conservar el diseño y los accesos actuales por defecto durante la actualización; no reordenar ni sustituir automáticamente la pantalla existente antes de que el usuario la personalice.
- [ ] No interferir con el botón de tema, engranaje de Ajustes, barra de navegación inferior, sitios favoritos ni el panel “Herramientas”: personalizar la disposición sin quitar ninguno de esos accesos.
- [ ] Comprobar que la pulsación prolongada no impida el toque normal para abrir YouTube Hub, Music Hub u otra herramienta; distinguir claramente entre abrir y editar.
- [ ] Mantener soporte táctil y de mando/teclado en Android TV cuando corresponda, evitando depender exclusivamente de gestos.

### Criterios de aceptación
- [ ] El usuario puede cambiar el tema, reordenar YouTube Hub y Music Hub y seleccionar herramientas favoritas sin modificar código ni entrar en Ajustes avanzados.
- [ ] Las herramientas marcadas como favoritas se abren directamente desde Inicio y conservan su función original.
- [ ] Ocultar una tarjeta solo la oculta en Inicio; no elimina la función ni sus datos.
- [ ] El orden y los favoritos sobreviven al reinicio de la app y a una actualización de versión.
- [ ] Probar el toque corto, la pulsación prolongada, arrastrar/soltar, navegación accesible y restablecimiento del diseño.
- [ ] No marcar esta tarea como terminada hasta comprobar el comportamiento en el código y validar la persistencia en un dispositivo.



---

## Auditoría integral del proyecto y organización de funciones — 2026-12-22

**Alcance:** auditoría completa de estructura, archivos, funciones, dependencias, estados de funcionamiento y pruebas; actualizar este Maestro y el README con evidencias. Esta tarea documental no modifica ni elimina funcionalidades de la app.

### Reglas no negociables
- [x] Registrar explícitamente la instrucción del usuario: **no quitar nada; ajustar, organizar y mejorar manteniendo las funciones existentes**.
- [ ] No eliminar ni sustituir NewPipeExtractor, yt-dlp, FFmpeg, LibVLC, Media3, módulos, pantallas ni dependencias solo para simplificar.
- [ ] Antes de cualquier refactor, crear inventario de usos directos/indirectos y mapa de dependencias; explicar riesgo, beneficio y pruebas de regresión.
- [ ] Mantenerse en `Remejoras-Cambios`; no modificar `main`, no crear ramas nuevas, no publicar Release ni fusionar PR sin autorización explícita.
- [ ] Separar claramente estados: **implementado en código**, **compila**, **tests pasan**, **probado en dispositivo**, **parcial/defectuoso**, **propuesto/no implementado**. No marcar una función “funciona” solo porque exista en README.

### Inventario de estructura, módulos y archivos
- [ ] Generar inventario exacto desde el árbol Git de `Remejoras-Cambios`: rutas, cantidad y tipos de archivos, recursos, assets, modelos, manifests, scripts, workflows y documentación. No usar un esquema aproximado como si fuera listado completo.
- [ ] Para cada archivo Kotlin, registrar paquete, clases/objetos/interfaces, funciones públicas relevantes, dependencias que usa, llamadas entrantes/salientes, estado de pruebas y pantallas/servicios que lo invocan.
- [ ] Auditar `:app` y `:karaoke-studio` por separado, incluidos source sets, variantes, recursos, manifests, reglas ProGuard/R8 y configuración de ABI.
- [ ] Dibujar el flujo de arranque: `PlexohApplication` → DI/Hilt → `MainActivity` → navegación → pantallas/ViewModels → casos de uso/repositorios → motores/DB/workers.
- [ ] Crear mapa de flujos de datos para navegador, extracción, descargas, reproducción, biblioteca, sniffer, recorte, cast/DLNA, escudo, actualización y karaoke.
- [ ] Identificar código duplicado, clases huérfanas, funciones sin llamadas, rutas de fallback, banderas obsoletas, TODO/FIXME y errores silenciosos; no borrar nada sin autorización.

### Auditoría de Gradle, versiones y dependencias
- [ ] Documentar `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, archivos Gradle de cada módulo, wrapper y configuración de compilación.
- [ ] Confirmar versiones declaradas y resueltas, dependencias directas/transitivas, uso efectivo por módulo, posibles duplicados, tamaño añadido al APK, bibliotecas nativas/ABI, licencias y mantenimiento.
- [ ] Revisar compatibilidad entre AGP 8.7.2, Kotlin 2.0.21, KSP, Java 17, compileSdk/targetSdk 35, minSdk 24, Compose, Media3, ONNX Runtime, LibVLC, yt-dlp/FFmpeg y sabores Mobile/TV. No cambiar versiones en bloque.
- [ ] Generar un SBOM/inventario de dependencias y matriz de licencias. Distinguir licencia del código fuente, dependencias nativas, codecs, modelos y pesos.
- [ ] Investigar CVE y actualizaciones recomendadas sin aplicarlas automáticamente; priorizar correcciones compatibles y de bajo riesgo.
- [ ] Medir impacto de LibVLC, FFmpeg y ONNX en tamaño APK, memoria, arranque y distribución por ABI. No eliminar bibliotecas por tamaño: primero explorar empaquetado, carga bajo demanda y configuración por variante manteniendo las funciones.
- [ ] Auditar configuración de memoria/concurrencia Gradle en la máquina de desarrollo de recursos limitados y en CI; evitar elevar heap o concurrencia sin medición.

### Auditoría de funcionamiento por área
- [ ] **Inicio/UI:** inicio en frío/caliente, navegación inferior, estado vacío, errores, tema, accesibilidad, orientación y persistencia.
- [ ] **Navegador:** navegación, pestañas, incógnito, cookies, UA móvil/escritorio, descargas, apertura de enlaces, formularios, historial y restauración de estado.
- [ ] **Plexoh Shield:** interruptores/categorías, listas locales/remotas, actualizaciones, DoH, caché, excepciones, falsos positivos y efecto en consumo de red.
- [ ] **YouTube Hub / Shorts:** extracción, reproducción, scroll/gestos, historial, canales, recomendaciones/relacionados, errores de yt-dlp/NewPipe, dependencias de red y comportamiento cuando un motor falla.
- [ ] **Music Hub:** archivos locales, cola, metadatos/portadas, formatos FLAC/WAV/MP3, ecualizador, temporizador, controles multimedia y reproducción en segundo plano.
- [ ] **Motores de extracción:** selector AUTO/NewPipe/yt-dlp, actualización de componentes, compatibilidad de URLs, subtítulos, metadatos y fallback real; nunca afirmar que una opción funciona sin trazar su ruta de ejecución.
- [ ] **TurboHttpDownloader:** rangos, tamaños >2 GiB, ventanas/metadata, reanudación, respuestas parciales, integridad, cancelación, excepciones, OOM, temporales y límites de concurrencia.
- [ ] **Media Sniffer:** detección de recursos, HLS/M3U8, DASH/MPD, MP4 y audio; diferenciar manifiestos, segmentos y archivos completos; revisar falsos positivos, estimación de calidad y exportación.
- [ ] **Reproductores:** estrategia Media3/LibVLC, compatibilidad por códec, fallback, caché, audio focus, PiP, rotación, controles externos, pantalla apagada, sincronía y TV.
- [ ] **Biblioteca/Room:** entidades/DAOs, migraciones y esquema real, escaneo, URI/permisos, duplicados, borrados, miniaturas, respaldo/restauración JSON y coherencia de metadatos.
- [ ] **Recorte y edición actual:** localizar cada punto de entrada y el motor real usado; comprobar precisión de corte, audio, sincronía, orientación, salida, limpieza de temporales y actualización de biblioteca. FFmpeg se conserva para sus usos actuales.
- [ ] **Cast/DLNA:** permisos, descubrimiento, servidor local, proxy de cabeceras, seguridad, compatibilidad de TVs y pruebas reales.
- [ ] **Estudio Karaoke/ONNX:** selección de modelos, perfiles y parámetros, descarga/verificación de pesos, preprocesado, STFT/ONNX/ISTFT, chunks/overlap, cancelación, OOM, artefactos, continuidad, exportación y mediciones en móvil. Preservar calidad y no sustituir IA por filtros/fallbacks falsos.
- [ ] **Actualizador/diagnósticos:** destino del repositorio configurable, integridad de APK, firma, permisos de instalación, logs sensibles, retención y exportación de informes.
- [ ] **Seguridad/permisos:** revisar `usesCleartextTraffic=true`, `largeHeap=true`, `REQUEST_INSTALL_PACKAGES`, permisos de red/localización/Wi-Fi, servicios exportados, providers y manejo de URI. Documentar y probar antes de cambiar.
- [ ] **Mobile vs TV:** verificar D-Pad/foco, navegación con mando, layouts horizontales/verticales, tamaños táctiles y accesibilidad sin romper la versión móvil.

### Estado de pruebas y CI
- [ ] Enumerar workflows reales en `.github/workflows/`, triggers, condiciones, matrices, artefactos, secretos, firma, limpieza y posibles acciones de publicación/cancelación.
- [ ] Verificar el HEAD actual y la rama de cada ejecución; el historial de ejecuciones antiguas no valida commits posteriores.
- [ ] Ejecutar/consultar la matriz que corresponda: compilación Debug Mobile, Debug TV, tests JVM, Robolectric, Lint, Detekt, ktlint, análisis de dependencias y APK Debug arm64-v8a.
- [ ] Validar Release y firma por separado cuando se autorice y estén disponibles los secretos; Debug verde no equivale a Release validado.
- [ ] Añadir pruebas específicas para rutas críticas que hoy carezcan de cobertura; registrar fallos de infraestructura por separado de fallos reales de aserciones.
- [ ] Prueba física de aceptación: teléfono Android 10 ARM64 del usuario y dispositivo Android TV disponible. Registrar modelo/ABI, versión, tamaño de entrada, tiempo, memoria, salida y resultado visible; no declarar validación visual desde CI.
- [ ] Adjuntar evidencia de cada resultado (run/commit/log/test/dispositivo) y fecha; mantener abiertos los casos sin evidencia.

### Nuevas funciones y organización solicitadas (NO implementadas todavía)
- [ ] **Suite de audio:** agrupar herramientas de separación vocal/instrumental, modelos seleccionables, limpieza/restauración, conversión, recorte, mezcla y exportación. Los modelos pesados se descargan bajo demanda y nunca se ejecutan simultáneamente por defecto en dispositivos con RAM limitada.
- [ ] **Selector de modelos de karaoke:** mostrar nombre/versión, licencia, tamaño, requisitos, calidad/rendimiento conocidos, formatos, integridad y ubicación del modelo; separar selección de UI, perfil de parámetros y motor real usado.
- [ ] **Suite de vídeo:** recorte y unión de clips, compresión por objetivo de tamaño/calidad/resolución/bitrate, conversión, perfiles, extracción/reemplazo/sincronización de audio y procesamiento por lotes. Evaluar primero Media3 Transformer/MediaCodec nativo sin quitar FFmpeg ni sus usos actuales.
- [ ] **Herramientas IA de vídeo:** investigar upscale, denoise, restauración e interpolación solo tras verificar licencias de código y pesos, compatibilidad Android, consumo de RAM/almacenamiento y rendimiento real.
- [ ] **Catálogo modular:** mostrar fuente, licencia, versión, tamaño, espacio libre requerido, RAM estimada, ABI, formatos, checksum, instalación/actualización/pausa/desactivación/desinstalación y errores. Descargar pesos como datos verificados; no ejecutar código arbitrario remoto.
- [ ] **Cola unificada:** progreso, tiempo transcurrido y estimación restante solo cuando sea calculable, pausa/cancelación/reintento, historial, resultados y límites de trabajos simultáneos.
- [ ] **Temas visuales:** ampliar paletas y combinaciones, vista previa, persistencia, contraste y soporte móvil/TV; conservar el tema actual.
- [ ] **Inicio personalizable:** pulsación prolongada para reordenar YouTube Hub, Music Hub y otras tarjetas; modo explícito “Personalizar Inicio”; seleccionar y ordenar herramientas favoritas; ocultar solo de Inicio, nunca borrar/desactivar; guardar preferencias y permitir restablecer únicamente el diseño.
- [ ] **Organización sin pérdida:** clasificar las herramientas existentes por categorías/centros y accesos rápidos sin mover o eliminar sus implementaciones antes de confirmar las dependencias entre ellas.
- [ ] **Criterio open source:** para nuevas IA/servicios, verificar código, modelos/pesos, dependencias y codecs por separado. No integrar servicios propietarios ni confundir “gratis” con “código abierto”.

### Documentación y entregables de la auditoría
- [x] Añadir al README un resumen de módulos, stack declarado, requisitos y mapa arquitectónico orientativo.
- [x] Añadir al README una matriz que diferencia áreas implementadas/declaradas de las validaciones todavía necesarias.
- [x] Documentar nuevas funciones de audio, vídeo, catálogo modular, cola y personalización de Inicio como propuestas, no como funciones ya terminadas.
- [ ] Completar inventario exhaustivo archivo por archivo con la rama y commit auditados.
- [ ] Sustituir afirmaciones generales de “funciona” por estado respaldado por pruebas, enlazando CI y casos físicos.
- [ ] Revisar que README, Maestro, Gradle, manifiestos y workflows no se contradigan; indicar fecha y commit de auditoría.
- [ ] Entregar resumen final con: estructura real, funciones verificadas, defectos confirmados, funciones parciales, dependencias/licencias/riesgos, resultados CI/dispositivo y orden recomendado de próximos pasos.



### Hallazgos del inventario estructural real — 2026-12-22
- [x] Consultar el árbol Git recursivo de `Remejoras-Cambios`; resultado no truncado: 327 entradas, 209 archivos, 118 directorios y 150 archivos Kotlin. Árbol auditado: commit `678d53fb7ac04c46def8726daa6293beb91474e7`.
- [x] Inventariar los 7 workflows existentes: `All in One.yml`, `Apk Debug Release & Test.yml`, `Cancelar y Limpiar.yml`, `Validación completa sin publicar.yml`, `android-ci Compilación y Pruebas.yml`, `merge-dependabot.yml` y `release-apk.yml`.
- [x] Detectar un archivo de 0 bytes: `app/applet/app/src/main/java/com/cdgapp/plexoh/ui/navigation/PlexohNavigation.kt`. Hay tres scripts Python de apoyo en `app/applet/`. **No eliminar**: primero comprobar si es artefacto experimental, copia accidental o parte de algún flujo de trabajo.
- [x] Confirmar que existe `app/src/main/assets/default_shield_rules.txt`; debe mapearse con el código de Shield y pruebas de listas.
- [ ] Revisar línea por línea los 150 archivos Kotlin; agrupar primero por subdirectorio y registrar responsabilidades, llamadas, estado y pruebas sin asumir que el nombre de archivo prueba su comportamiento.
- [ ] Comparar `app/applet/` con el código activo de `app/src/main`: determinar qué es fuente de verdad y si los scripts de edición de navegación son herramientas auxiliares o duplicación histórica.
- [ ] Generar el inventario completo de archivos y responsabilidades como tabla o documento auxiliar, incluyendo recursos, assets, tests, scripts y workflows; evitar que el README principal se convierta en una lista de cientos de rutas.
- [ ] Revisar los 7 workflows completos: triggers, jobs, condiciones, matrices, artefactos, firmas, publicación, limpieza y efectos sobre ramas. En particular, auditar `Cancelar y Limpiar.yml` y `release-apk.yml` antes de ejecutar acciones.
- [ ] Estado de CI al corte: run #143 [Debug Test](https://github.com/cdg3888/Plexoh-F2/actions/runs/50965416006), commit `678d53fb`, estaba **pending**; run #142 del commit `f045d7e3` quedó cancelado y run #141 del commit `42bd89c5` figuraba en progreso en la consulta. No tomar ejecuciones de commits anteriores como prueba del HEAD actual.
- [ ] Actualizar este estado con el resultado final de run #143 y volver a revisar la rama/commit antes de cerrar la auditoría.


### Revisión estática inicial de archivos críticos — 2026-12-22
- [x] Revisar `HomeScreen.kt`, `HomeViewModel.kt`, `PlexohNavigation.kt` y `Theme.kt` parcialmente: Inicio ya incluye tarjetas YouTube Hub/Music Hub, carrusel, sitios favoritos, acordeón de herramientas y selector rápido de tema. El ViewModel soporta agregar/eliminar sitios y cambiar su visibilidad en Inicio.
- [x] Hallazgo confirmado: el sistema actual de favoritos se centra en sitios web; no equivale a un sistema de favoritos de herramientas ni a reordenamiento persistente de tarjetas Hub. Implementar estas capacidades sin sustituir el gestor actual de sitios.
- [x] Confirmar que `Theme.kt` ya tiene una paleta base y `PlexohColorPalette`; revisar el inventario exacto de acentos y su persistencia antes de sumar temas.
- [x] Revisar `MediaTrimmerEngine.kt`: hay cadena de motores y fallback FFmpeg/Media3. Deben probarse las rutas por formato, sin eliminar ninguno de los motores.
- [x] Revisar `OnnxStemSeparatorEngine.kt` y `KaraokeQualityProfile.kt`: el flujo karaoke todavía usa `FfmpegBridge` para preparar/converter audio y otros comandos previos/posteriores a la inferencia; perfiles FAST/HIGH_QUALITY existen con modelos diferentes y selección por memoria/preferencia.
- [ ] Migrar solo las operaciones multimedia dentro del flujo karaoke que el usuario pidió evitar con FFmpeg, usando APIs nativas Android si cubren el formato/calidad requeridos; mantener FFmpeg global para las demás herramientas. Comparar salidas y medir rendimiento antes de cambiar el camino por defecto.
- [ ] Verificar que la opción de modelo elegida en UI corresponde al perfil/modelo realmente cargado, que el archivo descargado coincide con el perfil y que los pesos tienen licencia/sha256 documentados.
- [ ] Continuar la revisión estática por grupos de archivos: extracción/downloader, Shield, reproducción, sniffer, Room/biblioteca, cast, workers, settings y tests. Este resultado es parcial, no la auditoría completa de 150 archivos.


### Auditoría inicial de integración, Cast y automatización CI
- [x] Confirmar en `EngineModule.kt` que la implementación inyectada de `ScreencastProvider` es `GoogleDlnaScreencastProvider`. Existe `StubScreencastProvider` con resultados de función no soportada, pero no es la implementación enlazada en ese módulo. Revisar referencias/tests antes de clasificarlo como código huérfano.
- [x] Confirmar que `GitHubAppUpdateManager` utiliza el repositorio `BuildConfig.GITHUB_REPO`; Gradle declara `cdg3888/Plexoh-Update` como valor por defecto. El destino definitivo de distribución no está decidido; no fijarlo por iniciativa propia.
- [x] Confirmar que `YtDlpEngineInitializer` inicializa yt-dlp y FFmpeg y usa canal `NIGHTLY` para actualización. Pendiente medir si inicialización/actualización explica parte de la demora de YouTube Hub/Shorts.
- [x] Revisar los encabezados y secciones principales de los 7 workflows: existen flujos manuales con opción de Release/publicación, `release-apk.yml` responde a push en `main` y workflow_dispatch, `Cancelar y Limpiar.yml` puede cancelar runs y ofrece una acción combinada de limpieza, y `merge-dependabot.yml` puede hacer squash-merge de PRs de Dependabot tras sus condiciones.
- [ ] Auditar a fondo permisos, condiciones exactas, ramas objetivo, cancelación, eliminación de ramas, publicación y secretos de los workflows; no ejecutar publicación/cancelación/limpieza durante la auditoría.
- [ ] Revisar la lógica completa de `GitHubAppUpdateManager` (host permitido, SHA-256, espacio libre, URL de descarga, versión y lanzamiento del instalador) y escribir pruebas para fallos HTTP/integridad/URL si faltan.
- [ ] Revisar la política de actualización NIGHTLY de yt-dlp y la dependencia FFmpeg sin cambiar el comportamiento hasta tener métricas y pruebas de regresión.


### Auditoría técnica ampliada: configuración, seguridad y funciones
- [x] Confirmar módulos Gradle: `:app` y `:karaoke-studio`.
- [x] Registrar configuración observada: AGP 8.7.2, Kotlin 2.0.21, JVM 17, compileSdk/targetSdk 35, minSdk 24, flavors mobile/tv y splits ABI sin APK universal por defecto.
- [x] Detectar que Release lint no bloquea (`checkReleaseBuilds=false`) y Detekt/ktlint permiten fallos (`ignoreFailures=true`). Pendiente decidir cómo reforzar CI sin romper el desarrollo.
- [x] Registrar la configuración de memoria: Gradle Xmx 2560 MiB, Kotlin daemon Xmx 1280 MiB y dos workers; probar en el PC limitado antes de cambiar.
- [ ] Revisar permiso por permiso del Manifest, cada componente `exported`, intent filters, FileProvider y necesidad de `usesCleartextTraffic=true`; mantener funciones y justificar excepciones.
- [ ] Verificar dependencias directas/transitivas, tamaño por ABI, licencias de código y binarios nativos (LibVLC, FFmpeg/yt-dlp, Media3, Cast y ONNX Runtime); no retirar dependencias como solución automática.
- [x] Confirmar que el actualizador de APK restringe URL a HTTPS/hosts permitidos y verifica SHA-256 cuando el digest está disponible.
- [ ] Valorar publicar checksum SHA-256 en cada Release y exigirlo al actualizar; diseñar compatibilidad con releases existentes antes de cambiar la política.
- [x] Confirmar que yt-dlp usa canal NIGHTLY y que el inicializador puede programar actualización en segundo plano según las preferencias.
- [ ] Medir tiempos de inicio de yt-dlp/FFmpeg, actualizaciones y extracción por separado; evaluar canal estable/opción manual sin quitar el mecanismo actual.
- [x] Confirmar que el recortador tiene fallback de motor y utiliza Media3 Transformer además de FFmpeg.
- [ ] Añadir/ejecutar pruebas de recorte para cancelación, limpieza temporal, audio/vídeo, codecs y validación del archivo de salida.
- [x] Confirmar que la pantalla principal ya ofrece selector rápido de tema, favoritos de sitios y acordeón de herramientas; ViewModel persiste acento y fijado de sitios.
- [ ] Implementar cuando corresponda reordenamiento por pulsación prolongada/arrastre de YouTube Hub y Music Hub, persistencia del orden y selección de herramientas favoritas, sin retirar accesos actuales.
- [x] Confirmar que karaoke valida forma/dimensiones de modelo ONNX y sigue usando FfmpegBridge para preparación/exportación/vídeo.
- [ ] Mantener FFmpeg globalmente. Aislar y planificar migración nativa solo de las operaciones karaoke que el usuario desee sustituir; comparar resultados y no eliminar puentes hasta superar regresión.
- [x] Inventariar la presencia de tests para Cast/proxy, descargas, Shorts, Room, playback, biblioteca, escudo, sniffer, URLs, worker/actualizador y karaoke.
- [ ] Obtener y registrar resultados reales del CI para el commit actual y ejecutar pruebas faltantes; “hay test” no significa “test aprobado”.
- [ ] Completar recorrido archivo por archivo y matriz de cada función: operativa verificada / parcialmente implementada / fallo reproducido / no verificada / nueva pendiente.
- [ ] Completar auditoría de workflows, ramas, permisos mínimos, publicación, limpieza/cancelación y manejo de secretos. No ejecutar publicación ni limpieza destructiva durante la auditoría.


### Etapa siguiente de auditoría — configuración, permisos y CI (2026-12-22)

- [x] Releer la configuración real de Gradle de la rama `Remejoras-Cambios`: AGP 8.7.2, Kotlin 2.0.21, KSP 2.0.21-1.0.27, Java/JVM 17, compileSdk/targetSdk 35, minSdk 24, variantes Mobile/TV y ABI splits. No se modificaron versiones.
- [x] Registrar límites actuales de compilación: Gradle `-Xmx2560m`, metaspace 640 MiB, Kotlin daemon `-Xmx1280m`, máximo 2 workers; configuración de caché y configuration-cache activadas. Evaluar rendimiento en el PC de 4 GB antes de cambiar valores.
- [x] Revisar permisos y componentes del manifest principal. Hallazgos para revisión contextual, no eliminación automática: `usesCleartextTraffic=true`, `largeHeap=true`, `REQUEST_INSTALL_PACKAGES`, permisos Wi-Fi multicast/ubicación heredados y actividades de captura exportadas con filtros SEND/PROCESS_TEXT. Trazar cada uso real, superficie de entrada y requisito de función antes de proponer cambios.
- [x] Revisar módulo `:karaoke-studio`: usa ONNX Runtime Android 1.19.2 y Media3, con minSdk 24/JVM 17; el módulo no declara FFmpeg directamente en su Gradle, por lo que debe rastrearse su puente a través de `:app` y no inferir ausencia de llamadas FFmpeg.
- [x] Consultar el estado de Debug Test #143 (run 50965416006), asociado al commit `678d53fb7ac04c46def8726daa6293beb91474e7`: la ejecución terminó **cancelada**, no aprobada. El estado combinado del commit no devolvió checks. Debe ejecutarse/consultarse una validación nueva sobre el HEAD vigente antes de considerar CI verde.
- [ ] Auditar por completo cada permiso del manifest y sus usos en código; comprobar validación de inputs en componentes exportados, autoridades FileProvider, enlaces externos y llamadas desde otras apps.
- [ ] Revisar el efecto funcional de `usesCleartextTraffic=true` y documentar excepciones necesarias (por ejemplo, streaming/proxy local) sin bloquear funciones legítimas.
- [ ] Confirmar si `largeHeap=true` aporta beneficio medible; no quitarlo ni asumir que resuelve OOM sin comparar memoria real.
- [ ] Revisar dependencias transitivas y licencias, incluidas bibliotecas nativas y pesos de modelos, y medir tamaño por ABI antes de plantear reorganización del empaquetado.
- [ ] Comparar README, este maestro, manifests, Gradle y workflows con el mismo commit auditado; no considerar documentos o ejecuciones de otros commits evidencia del estado actual.
- [ ] Seguir la auditoría estática por dominios (extracción/downloader, Shield, playback, biblioteca/Room, sniffer, Cast/DLNA, workers, ajustes y pruebas) y registrar cada hallazgo con ruta, evidencia, impacto, prueba y estado.
- [ ] Mantener la regla de conservación: organizar y ajustar las funciones existentes; no eliminar motores, dependencias ni capacidades como solución automática.



### Auditoría etapa siguiente — módulos reales, preferencias y CI (2026-12-22)

#### Evidencia revisada
- [x] Árbol Git de la rama: 327 entradas, sin truncamiento; incluye `:app`, `:karaoke-studio`, tests JVM, workflows y documentación.
- [x] Confirmado en `EngineModule.kt` que Hilt enlaza implementaciones concretas para extractor compuesto, procesador yt-dlp, Shield real, sniffer real, screencast Google/DLNA y repositorio Room. Esto confirma el cableado DI, no la corrección funcional integral de cada flujo.
- [x] Confirmado en `app/build.gradle.kts` el uso de Media3 Transformer, Media3 ExoPlayer/HLS/UI/Session, yt-dlp Android, NewPipe Extractor, LibVLC, Google Cast, Room, WorkManager, Hilt, Compose, Kover, detekt y ktlint.
- [x] Confirmado que existen suites de pruebas para migraciones Room, downloader, Cast/proxy, estrategia de reproductor, Shield, sniffer, scheduler/worker de karaoke, UI de reanudación y motor ONNX. La presencia de tests no implica que hayan pasado en el último workflow.
- [x] Confirmado que `HomeScreen.kt` usa `combinedClickable` y que `HomeViewModel.kt` expone atajos y favoritos de sitios; la personalización/reordenamiento persistente de tarjetas principales y favoritos de herramientas debe verificarse aparte, no darse por implementada por la existencia de favoritos de sitios.
- [x] Confirmado que preferencias actuales incluyen acento de tema, mostrar/ocultar tarjeta del portapapeles y accesos directos, motor de YouTube, reproductor, límites de descargas y ajustes de recorte. No equivale a una galería completa de temas ni a reordenamiento libre de módulos.

#### CI actual: ejecución #153
- [x] Ejecución #153, commit `86c43442d043fc3df2e7a26295a88f1b85f0ec17`: al consultar estaba en curso. Jobs de APK Debug, Robolectric y pruebas unitarias aún en ejecución; Release omitido por la selección del workflow.
- [x] Job `Lint y Analisis Estatico` terminó en failure, pero el log apunta a error de resolución de dependencia: Maven Central respondió HTTP 429 al descargar `com.google.code.gson:gson:2.10.1`. El fallo observado es de límite de solicitudes/red durante la resolución, no evidencia suficiente de un error de lint del código. Se debe repetir lint con caché o tras el límite y evaluar el resultado real.
- [x] Como lint falla, detekt/ktlint/Kover quedan omitidos por las condiciones del workflow; no presentarlos como aprobados. Además, el job no encontró los reportes XML/HTML de lint esperados en esa ejecución.
- [ ] Revisar el estado final de todos los jobs de la ejecución #153 y su resumen de tests; actualizar este registro cuando termine.
- [ ] Considerar robustez de CI ante HTTP 429: reintentos/backoff o separación de resolución/caché, sin ocultar fallos reales ni desactivar lint.
- [ ] Revisar `concurrency.cancel-in-progress: true`: ejecuciones nuevas en la misma ref pueden cancelar las anteriores; confirmar que es intencional para el flujo habitual y evitar confundir ejecuciones canceladas con pruebas fallidas.
- [ ] Comprobar dependencias declaradas frente a usos reales con Dependency Analysis y revisar advertencias de versiones/licencias; no quitar dependencias hasta confirmar su uso indirecto, JNI y compatibilidad.
- [ ] Verificar con lectura completa de `HomeScreen.kt` y `HomeViewModel.kt` la persistencia de atajos, accesos a herramientas, acciones de pulsación prolongada y cobertura de pruebas de la interfaz.
- [ ] Auditar cada motor end-to-end: entrada -> selección de motor -> ejecución -> cancelación/reintento -> almacenamiento -> notificación/estado -> exportación. Registrar evidencia y limitaciones por función.
- [ ] No declarar “funciona” solo por existencia de clase, binding Hilt, botón, test o compilación; usar estados separados: presente, cableado, probado automáticamente, probado en dispositivo, defectuoso/no confirmado.


### Auditoría funcional — extracción, descargas y cola de trabajo (2026-12-22)
**Alcance:** inspección estática de `CompositeMediaExtractorEngine`, `TurboHttpDownloader`, `NewPipeMediaEngine`, `YoutubeDLMediaEngine`, `MediaDownloadWorker`, `DownloadConcurrencyLimiter`, `BulkDownloadViewModel` y sus pruebas disponibles. No se ha ejecutado descarga real en dispositivo durante esta fase.

#### Hallazgos confirmados
- [x] `CompositeMediaExtractorEngine` elige NewPipe o yt-dlp según URL/preferencia y tiene fallback automático para metadatos, búsqueda y descargas. Las cancelaciones (`CancellationException`) se propagan en lugar de activar fallback.
- [x] Si la URL no es compatible con NewPipe o hay `secondarySourceUrl`, la descarga va directamente a yt-dlp.
- [x] `NewPipeMediaEngine` valida conectividad, inicialización, soporte de URL y archivo final no vacío; utiliza directorio temporal por descarga y lo elimina en `finally`.
- [x] `YoutubeDLMediaEngine` valida/normaliza la URL antes de descargar, inicializa el motor, crea directorio temporal individual, integra cookies temporales y contempla imágenes sociales como ruta diferenciada.
- [x] `TurboHttpDownloader` implementa descargas por rangos en paralelo, reanudación por ventanas, comprobación de `Content-Range`, escritura por offsets largos, reintentos y fallback secuencial. La implementación propaga cancelación de coroutine.
- [x] Tests de `TurboHttpDownloader` cubren parseo de Content-Range, cobertura de ventanas sin huecos/solapes, tamaños superiores a Int, límites de hilos, descarga por rangos, servidor que ignora Range y discrepancias al reanudar.
- [x] `DownloadConcurrencyLimiter` limita concurrencia efectiva según preferencias entre 1 y 3 y libera el slot en `finally`.
- [x] `MediaDownloadWorker` usa WorkManager, notificación foreground, WakeLock/Wi-Fi lock, límite de concurrencia, control de conectividad, reintentos y persistencia de estado/progreso.
- [x] `BulkDownloadViewModel` hace debounce de análisis de enlaces, muestra duplicados, expande colecciones, normaliza redirecciones candidatas y encola lotes por el repositorio.
- [x] La ejecución Debug Test #154 estaba en cola al consultar; no hay resultado de pruebas que pueda asociarse aún al HEAD `9bab21db`.

#### Riesgos/optimizaciones a verificar (no son fallos confirmados)
- [ ] `TurboHttpDownloader` fuerza `threads.coerceIn(4, 8)`: incluso si la preferencia solicita menos de 4, el motor usa al menos 4 cuando activa modo paralelo. Medir CPU, memoria, temperatura y velocidad en teléfonos modestos; considerar respetar un modo de bajo consumo sin eliminar el modo turbo.
- [ ] Cuando la ruta multi-hilo lanza una excepción que no es cancelación, `downloadFile` borra `.part` y metadatos antes del fallback secuencial. Puede perder progreso ya descargado y aumentar el tiempo; instrumentar causas y medir antes de cambiar, preservando recuperación segura.
- [ ] Validar que la descarga secuencial rechace todas las respuestas parciales/incompletas y no finalice un archivo truncado cuando `Content-Length` no esté disponible; añadir pruebas de EOF temprano, body vacío y longitud distinta.
- [ ] Añadir tests de cancelación y reanudación real tras cancelación/caída, errores HTTP 401/403/404/429/5xx, redirecciones, cabeceras referer/cookie, falta de espacio, nombre duplicado y fallo al renombrar el archivo final.
- [ ] Verificar que el fallback de Composite no deje restos de la primera tentativa ni cree archivos duplicados y que los eventos de progreso de fallback no hagan retroceder visualmente la barra. Testear fallos expresados como excepción y como `DownloadStatus.FAILED`.
- [ ] Revisar que los locks de foreground/wake/Wi-Fi se liberen en todos los caminos (éxito, fallo, retry, stop/cancelación) y que el estado persistido no quede en DOWNLOADING después de un proceso terminado.
- [ ] Auditar la expansión de listas/playlists en lote: límite de entradas, duplicados entre colecciones, enlaces privados, cancelación durante análisis y tratamiento de URLs no compatibles.
- [ ] Probar en dispositivo con red lenta/intermitente, descarga grande, proceso recreado por Android y reanudación tras reinicio; los tests unitarios no sustituyen esta validación.

#### Estado de la función
- **Presente en código:** sí.
- **Cableado a DI/WorkManager:** sí, según los archivos inspeccionados.
- **Pruebas unitarias específicas:** sí, especialmente para Turbo HTTP.
- **Ejecución CI aprobada en el HEAD actual:** no confirmada.
- **Prueba real en teléfono en esta fase:** no realizada.
- **Clasificación global:** implementada con cobertura parcial; rendimiento y recuperación en condiciones adversas pendientes de validación.


### Auditoría funcional — Plexoh Shield y Media Sniffer (2026-12-22)
**Alcance:** lectura estática de `RealShieldFilterProvider`, `RuleMatcher`, `AdGuardDohResolver`, `RealStreamSnifferEngine`, sus ViewModels y tests disponibles. No se ha probado navegación real en el dispositivo durante esta etapa.

#### Shield — evidencia confirmada
- [x] Carga reglas desde archivo local y assets; compila reglas y mantiene caché de evaluaciones.
- [x] Hay lógica para listas de filtros remotas, importación/restauración, allowlist, excepciones por sitio/módulo, bloqueo de anuncios de vídeo y control de redirecciones temporales/persistentes.
- [x] La actualización de listas remotas aplica límites de bytes y timeouts de conexión/lectura. Se admiten fuentes HTTP y HTTPS; revisar política de seguridad y documentar la compatibilidad necesaria sin quitar funciones existentes.
- [x] Hay tests de carga de reglas, bloqueo/allowlist, trackers, anuncios de vídeo, redirecciones, excepciones, respaldo/importación y reglas Adblock/hosts/JSON.
- [x] El resolver DoH tiene caché TTL, límite de entradas, consultas concurrentes agrupadas y timeouts cortos; cuando no obtiene resultado utilizable, la ruta DNS puede volver a `Dns.SYSTEM` según el modo/caso.
- [ ] Probar en WebView real el orden de inicialización de allowlist/reglas y confirmar que el primer request no pasa sin reglas compiladas por una carrera de inicialización.
- [ ] Probar cambios de listas y overrides mientras hay navegación; comprobar invalidación de `evaluationCache`, consistencia de contadores y ausencia de reglas obsoletas.
- [ ] Verificar fuentes malformadas, respuestas HTTP no exitosas, listas vacías, límite máximo, fallo de escritura, cancelación y recuperación de la lista anterior.
- [ ] Documentar con claridad el modo DoH: resolución DNS, filtrado de dominios y fallback a DNS del sistema. No describirlo como VPN ni como bloqueo universal de anuncios dentro de cualquier app.
- [ ] Probar DoH en redes con DNS filtrado, portal cautivo, IPv4/IPv6, host no resoluble y endpoint inaccesible; medir latencia y confirmar que el fallback no bloquea la navegación.

#### Sniffer — evidencia confirmada
- [x] Inspecciona solicitudes de red, filtra segmentos adaptativos, consulta Shield antes de mostrar algunos flujos y deduplica URLs/variantes.
- [x] Contempla MP4, imágenes, HLS y DASH; analiza manifiestos para estimar resoluciones, duración y tamaño y agrupa variantes detectadas.
- [x] Limita el análisis concurrente de manifiestos con un semáforo de 3 y evita solicitudes duplicadas en vuelo. Usa timeouts de red y registra errores asíncronos.
- [x] El ViewModel agrupa y filtra recursos, ofrece selección múltiple, descarga de mejor variante, guardado en “Ver después” y exportación a URI/M3U8.
- [x] Tests cubren protocolos, filtrado de segmentos, respeto al bloqueo Shield, asociación de pistas audio/vídeo, análisis de manifiestos HLS/DASH y filtros por tipo/calidad/duración.
- [ ] Probar manifestos HLS/DASH reales con URLs relativas, query tokens, redirects, Content-Type incorrecto, listas maestras vacías, codecs no reconocidos y URLs que expiran.
- [ ] Confirmar que los parámetros de autenticación imprescindibles no se eliminan cuando se normalizan URLs y que headers Referer/Cookie necesarios se preservan de forma segura.
- [ ] Revisar crecimiento y limpieza de los sets de deduplicación/caché en sesiones largas; medir memoria y comprobar que limpiar streams libera también estados derivados y trabajos en vuelo.
- [ ] Probar cancelación/navegación fuera de pantalla durante análisis asíncrono y confirmar que no se actualiza UI obsoleta ni se mantienen solicitudes innecesarias.
- [ ] Validar en dispositivo que el botón de descarga usa la URL/headers correctos para flujos protegidos y que la selección de mejor variante no pierde la pista de audio requerida para mux.
- [ ] Mantener Sniffer y Shield intactos: las tareas son de validación, precisión, rendimiento y organización; no retirar capacidades.

#### Estado de esta auditoría
- **Código presente y DI enlazado:** sí.
- **Cobertura unitaria relevante:** sí, con casos de reglas, manifiestos y filtros.
- **CI aprobada para el HEAD vigente:** no confirmada; las ejecuciones previas fueron canceladas o estaban en cola.
- **Validación en dispositivo en esta etapa:** no realizada.
- **Clasificación:** implementaciones sustanciales con cobertura parcial; faltan pruebas end-to-end y de redes adversas.

## Auditoría funcional de reproducción y sesiones multimedia — 2026-12-22

**Alcance de esta pasada:** lectura estática de `SmartPlayerStrategy.kt`, `PlexohPlaybackService.kt`, `MusicPlaybackController.kt`, `YouTubeHubPlaybackManager.kt`, `LocalStreamHeaderProxy.kt`, `PlaybackCoordinationBus.kt`, `SmartPlayerStrategyTest.kt`, `app/build.gradle.kts` y el bloque de servicios del Manifest. No se ejecutó la app ni CI en esta pasada.

### Confirmado en el código

- [x] Hay un servicio Media3 `PlexohPlaybackService` con `MediaSession`, notificación de reproducción, audio focus/gestión de auriculares desconectados, caché, track selector de audio y conexión con `PlexohAudioEffectsManager`.
- [x] `MusicPlaybackController` conecta un `MediaController` al servicio; modela cola, reproducción anterior/siguiente, shuffle/repeat, actualización periódica de posición y un único reintento de resolución ante HTTP 403 para la pista actual.
- [x] `YouTubeHubPlaybackManager` usa Media3/ExoPlayer, `DefaultPreloadManager`, caché dinámica, headers por URL, subtítulos, selección/fallback AVC, recuperación acotada ante algunos errores de codec/superficie/red/403 y un método explícito `release()` que libera reproductor y preloader.
- [x] `PlaybackCoordinationBus` coordina la pausa cruzada entre música y YouTube, los controles de transporte y el cierre de sesión YouTube mediante registro de callbacks.
- [x] `LocalStreamHeaderProxy` usa loopback por defecto; el modo LAN Cast enlaza a `0.0.0.0`, exige token, restringe el acceso a URLs registradas y limita el conjunto de headers reenviables en modo LAN. Tiene límites para el mapa de URLs y cierre del socket/ejecutor.
- [x] El Manifest declara ambos servicios de reproducción como `mediaPlayback` y expone el filtro Media3 `MediaSessionService`. La exposición parece intencional para controladores multimedia externos; debe probarse y no se marca como vulnerabilidad confirmada.

### Riesgos y tareas pendientes — no son bugs confirmados

- [ ] **Matriz de protocolos:** `SmartPlayerStrategy` clasifica `rtmp://` y `rtsp://` como Media3 en AUTO, pero las dependencias declaradas en `app/build.gradle.kts` muestran ExoPlayer base/HLS/UI/Session/Datasource/Transformer, sin un módulo RTMP explícito. Confirmar RTMP y RTSP reales en el dispositivo; si RTMP no está soportado por la configuración final, dirigirlo al motor compatible o mostrar un error claro sin eliminar capacidades.
- [ ] **DASH:** AUTO dirige `.mpd`/etiqueta DASH a LibVLC y hay test unitario para esa regla. Validar reproducción real con URLs DASH con token, audio/vídeo separados, redirects y códecs; comparar con Media3 antes de modificar la regla.
- [ ] **Propiedad del ciclo de vida:** comprobar todos los sitios que invocan `YouTubeHubPlaybackManager.release()`, cómo se conserva/recrea el reproductor al navegar, y que el preloader no quede vivo o se libere mientras todavía lo usa una pantalla. Verificar cierre de jobs, listeners, service y superficie de vídeo.
- [ ] **Servicio en segundo plano:** comprobar permisos y restricciones de Android 10+ y versiones recientes, transición foreground/background, detener servicio al desactivar reproducción de fondo, y que la reproducción continúe o se detenga según la preferencia sin perder la sesión inesperadamente.
- [ ] **Coordinación:** pruebas de carrera entre iniciar música/YouTube/cast, callbacks registrados y cierre de sesión; verificar que callbacks antiguos no sigan actuando tras destruir controladores.
- [ ] **Errores y reintentos:** comprobar que 403, timeout y errores de codec no creen bucles, que cancelaciones no se conviertan en error visible, que no se repita una pista obsoleta tras cambiar de vídeo y que la posición reanudada sea válida.
- [ ] **Proxy HLS/LAN:** probar playlists anidadas, URI de claves/subtítulos, rangos HTTP, redirects entre orígenes, expiración de token, clientes de la LAN y cierre mientras hay solicitudes activas. Verificar que no se expongan cookies/Authorization a otro origen por redirects y que URLs/header-map se limpien al terminar.
- [ ] **Cobertura de pruebas:** los tests inspeccionados para `SmartPlayerStrategy` comprueban rutas AUTO/preferencia, fallback por ID, DASH, HTTP/HLS/RTMP/RTSP y rutas locales; no demuestran reproducción end-to-end ni compatibilidad de códecs. Añadir pruebas instrumentadas o un checklist de dispositivo con MP4 local, HLS, DASH, RTSP/RTMP, rotación, pantalla apagada, auriculares, llamadas/interrupciones y cast.
- [ ] **Rendimiento en dispositivos modestos:** medir memoria, tiempo al primer frame, buffering y consumo con preloading activado/desactivado; confirmar que el buffer de YouTube y la precarga no disparen presión de memoria en teléfonos con RAM limitada.

### Estado de esta auditoría

- **Implementación estática presente:** sí.
- **Pruebas unitarias de selección de motor inspeccionadas:** sí.
- **Pruebas reales de reproducción/codec/servicio en dispositivo en esta pasada:** no realizadas.
- **CI verde para el HEAD vigente:** no confirmado en esta pasada.
- **Clasificación:** subsistema implementado con controles de recuperación y cobertura parcial; requiere pruebas de integración y ciclo de vida.

## Auditoría funcional de YouTube Hub / Shorts, ajustes y paginación — 2026-12-22

**Alcance:** inspección estática de `ShortsViewModel.kt`, `ShortsScreen.kt`, `YouTubeHubSettingsStore.kt`, `YouTubeHubOptionsSheet.kt`, `ShortsPaginationPolicyTest.kt` y puntos de integración con `YouTubeHubPlaybackManager`. Sin ejecución en dispositivo ni CI en esta pasada.

### Confirmado en el código

- [x] Ajustes de YouTube Hub persistidos con Preferences DataStore: pestaña inicial, categorías y sugerencias personalizadas, calidad de reproducción/descarga, subtítulos e idioma, canales seguidos, SponsorBlock, reproducción de fondo, PiP, gestos, autoplay y avance automático de Shorts.
- [x] ViewModel expone estados para vídeos, historial, elementos guardados, comentarios, descargas, errores de reproducción y preferencias; conecta los controles de transporte con el bus de coordinación.
- [x] Búsqueda/cambio de categoría incrementa generaciones, cancela jobs previos de carga y paginación, limpia ventana de precarga y cancela resoluciones fuera de ventana.
- [x] La carga de más contenido usa token de página, evita cargas simultáneas con `isLoadingMore`, comprueba generación y que consulta/canal/token sigan siendo los actuales, y deduplica por `sourceUrl`.
- [x] Para vídeo continuo precarga/resuelve una ventana pequeña de elementos; para Shorts mantiene una ventana alrededor de la página activa y solicita más contenido al acercarse al final.
- [x] Los tests `ShortsPaginationPolicyTest` cubren offsets, límites, páginas sin huecos/duplicados y combinación/deduplicación de resultados de proveedores.
- [x] Los cambios de ajustes se guardan con manejo explícito de excepciones; las cargas muestran errores/feedback en vez de asumir éxito.

### Riesgos y tareas pendientes — no son bugs confirmados

- [ ] **Paginación real:** probar varias páginas consecutivas en búsqueda, categorías y canales seguidos, con listas vacías, tokens repetidos, duplicados entre proveedores y fin de feed. Comprobar que no quede un indicador de carga atascado ni se repita indefinidamente una página vacía.
- [ ] **Cambio rápido de contexto:** probar alternar búsqueda/categoría/canal/tab mientras se carga la siguiente página o se resuelve un stream; confirmar que respuestas antiguas no mezclen resultados ni sobrescriban errores nuevos.
- [ ] **Errores/cancelación de comentarios:** `loadComments` cancela el job anterior y valida que la hoja siga mostrando el mismo vídeo al aplicar resultados; verificar cancelación explícita, fallo del extractor y cierre rápido de la hoja.
- [ ] **DataStore:** el flujo de ajustes registra un error mediante `catch`; verificar qué ocurre después de un fallo temporal de lectura/escritura y si la interfaz puede recuperarse sin reiniciar la pantalla. Probar valores ausentes, JSON inválido de canales/sugerencias y migraciones futuras.
- [ ] **Historial/guardados:** comprobar límites de retención, duplicados, timestamps, eliminación/limpieza y consistencia al abrir elementos guardados desde otro punto de la app.
- [ ] **Memoria y sesiones largas:** `ShortsViewModel` mantiene mapas/sets de resoluciones, URLs enriquecidas, precargas y errores. Hay límites explícitos para varios mapas de reproducción, pero falta medir el crecimiento de todos los conjuntos durante scroll prolongado y validar su limpieza al cambiar de canal/tab y destruir el ViewModel.
- [ ] **Reproducción de fondo y PiP:** probar permiso/flujo de aceptación, desactivar y reactivar ajustes, volver a abrir la pantalla con sesión existente, PiP del sistema y Android 10/TV. Verificar que la UI restaurada coincida con el reproductor singleton sin reiniciar audio/vídeo inesperadamente.
- [ ] **Accesibilidad/ergonomía:** revisar controles de Shorts/vídeos, comentarios, subtítulos y opciones en móvil y Android TV con mando/teclado; no se validó navegación real ni visibilidad en pantallas pequeñas.
- [ ] **Pruebas de integración:** los tests de política de paginación no sustituyen pruebas de extractor/proveedores y UI; crear checklist reproducible de red lenta, offline, recuperación, canales grandes, feed vacío y sesión larga.

### Estado de esta auditoría

- **Ajustes persistentes y lógica de carga/paginación presentes:** sí.
- **Tests unitarios de política de paginación inspeccionados:** sí.
- **Pruebas end-to-end en dispositivo en esta pasada:** no realizadas.
- **CI verde para el HEAD vigente:** no confirmado.
- **Clasificación:** flujo sustancial implementado con protección contra respuestas obsoletas y cobertura parcial; pendientes pruebas reales de proveedores, errores y sesiones prolongadas.

## Auditoría de Room, biblioteca, migraciones y recuperación — 2026-12-22

**Alcance:** lectura estática de `PlexohDatabase.kt`, `Entities.kt`, `Daos.kt`, `RoomLibraryRepository.kt` y `HeaderJsonCodec.kt`. No se ejecutaron migraciones sobre bases reales ni pruebas de recuperación en dispositivo.

### Confirmado en el código

- [x] Room declara versión 8 y ocho entidades: descargas, lotes, favoritos, ver después, enlaces capturados, pestañas, allowlist de Shield e historial YouTube.
- [x] Hay migraciones explícitas 1→2→3→4→5→6→7→8; la 7→8 añade claves canónicas e índices a descargas y enlaces capturados.
- [x] DAOs ofrecen flujos observables, consultas de duplicados, upserts, actualización de progreso/estado y operaciones para limpiar historial/enlaces.
- [x] La biblioteca usa transacciones para encolar lotes; normaliza URLs, deduplica por clave canónica o URL normalizada, registra lotes y programa trabajo.
- [x] Al iniciar, el repositorio intenta recuperar descargas interrumpidas y escanear/importar la carpeta de descargas; los trabajos que no aparecen como activos/encolados se vuelven a encolar.
- [x] El borrado de elementos completados intenta eliminar el archivo propio antes de quitar el registro; el renombrado actualiza archivo/MediaStore y el registro.
- [x] Historial YouTube observa los 60 elementos recientes y usa `sourceUrl` como clave primaria.

### Riesgos y tareas pendientes — no son bugs confirmados

- [ ] **Migraciones reales:** `exportSchema = false` dificulta comparar automáticamente el esquema esperado; añadir pruebas instrumentadas de actualización desde cada versión publicada (1–7) hasta 8, validando datos, índices, nullability y consultas. No se debe usar migración destructiva.
- [ ] **Base dañada/espacio insuficiente:** probar fallo durante migración, inserción y actualización de estado; comprobar recuperación, mensajes claros y preservación de datos.
- [ ] **Recuperación de descargas:** validar reinicio de proceso/dispositivo con trabajos ENQUEUED/RUNNING, estado PAUSED, archivos parciales y WorkManager que ya no tiene trabajo asociado. Confirmar que no se duplique un worker ni se marque como completada una salida incompleta.
- [ ] **Consistencia transaccional:** verificar que crear lote, insertar filas y programar workers sobreviva a cierre inesperado. La transacción de Room no hace atómica la programación externa de WorkManager; comprobar el caso de crash entre ambos pasos y diseñar reconciliación si fuera necesario.
- [ ] **Duplicados canónicos:** la consulta `findByUrlOrCanonicalKey` devuelve el primer match sin orden explícito cuando hay varias coincidencias; revisar bases históricas con duplicados y definir política de selección/consolidación sin borrar archivos o registros válidos.
- [ ] **URLs capturadas:** el índice único cubre `normalizedUrl`, mientras la clave canónica tiene índice no único; probar capturas simultáneas de URLs equivalentes, conflicto IGNORE, actualización de metadatos y límites de parámetros SQL en lotes grandes.
- [ ] **Archivos externos:** probar SAF/MediaStore, permisos revocados, archivos movidos/borrados manualmente, almacenamiento lleno, nombre duplicado y fallos al renombrar/borrar. Confirmar que no se eliminen archivos fuera de las carpetas/URIs propiedad de Plexoh.
- [ ] **Historial:** comprobar que la clave primaria por URL conserva un solo registro por URL y que la reproducción periódica actualiza posición y fecha correctamente; validar límites/limpieza de historial y restauración tras recrear proceso.
- [ ] **Importación inicial:** el repositorio inicia recuperación e importación en coroutines independientes; probar carreras con la pantalla de biblioteca y descargas nuevas, e informar fallos en lugar de depender únicamente de `runCatching`.
- [ ] **Pruebas:** no se inspeccionó en esta pasada una suite de pruebas de migración/integridad de Room; añadir tests para versiones históricas, deduplicación, reanudación y operaciones de archivos con temporales.

### Estado de esta auditoría

- **Esquema, migraciones y DAOs presentes:** sí.
- **Transacción y deduplicación de lotes presentes:** sí.
- **Migraciones/integridad probadas con bases reales en esta pasada:** no.
- **CI verde para el HEAD vigente:** no confirmado.
- **Clasificación:** persistencia sustancial y recuperación implementada, con validación de migraciones e integridad pendiente.


## Auditoría ampliada: Cast/DLNA, modelos ONNX y ergonomía de interfaz — 2026-12-22

### Cast / DLNA / servidor multimedia LAN

**Archivos inspeccionados:** `DlnaCompatibilityTranscoder.kt`, `DlnaDeviceDiscovery.kt`, `DlnaTransportController.kt`, `GoogleDlnaScreencastProvider.kt`, `LanMediaServer.kt`, `CastAndProxyTest.kt`.

**Confirmado por lectura estática**
- Descubrimiento SSDP con MulticastLock y ventana limitada; lectura de descripción UPnP y selección del servicio AVTransport.
- El parser deshabilita procesamiento de DOCTYPE, limita tiempos de conexión/lectura y restringe URLs de control a HTTP y direcciones resueltas locales/site-local/link-local/loopback.
- El transporte DLNA escapa XML de URI/metadatos, aplica timeouts y cierra conexiones HTTP; intenta de nuevo sin metadatos si la TV rechaza la primera llamada.
- El servidor LAN usa token aleatorio de 24 bytes, limita líneas/cabeceras HTTP, admite GET/HEAD/OPTIONS y solicitudes Range de un único intervalo, y restringe archivos a raíces locales administradas por Plexoh.
- El proveedor mantiene estado de sesión, callbacks de MediaRouter/Cast, mutexes de descubrimiento y limpieza de proxies/servidores en varios caminos.
- El transcodificador usa un mutex para evitar dos procesos FFmpeg simultáneos y limita el registro de salida.

**Riesgos o dudas por probar; no son bugs confirmados**
- El servidor local escucha en `0.0.0.0`; el token reduce exposición, pero hay que verificar cierre inmediato al desconectar/parar, duración del token, exposición en redes Wi-Fi públicas y limpieza de todos los servidores/proxies en cada transición de sesión.
- Los archivos `content://` sin tamaño positivo conocido no se pueden transmitir con el servidor DLNA actual; probar proveedores SAF que informan tamaño desconocido y decidir una copia temporal acotada sin agotar almacenamiento.
- El parser de direcciones resuelve DNS para validar la dirección, pero una nueva resolución al abrir la conexión podría cambiar el destino; reforzar con IP validada/política de conexión y pruebas de redirección/DNS adverso si la arquitectura lo permite.
- `parseRange` solo admite un intervalo y rechaza varios; verificar compatibilidad con televisores que solicitan rangos sufijo/abiertos y pruebas de EOF/seek.
- La selección de transcodificación por contenedor/códec puede hacer transcodificación innecesaria o no detectar incompatibilidades reales; probar códecs, audio, subtítulos, MP4 fragmentado, cancelación durante FFmpeg, falta de espacio y archivos temporales huérfanos.
- La cancelación del proceso FFmpeg y el estado global `activeProcess` deben probarse con desconexiones simultáneas y nueva solicitud mientras otro trabajo termina.
- Los tests inspeccionados cubren proxy HTTP/CORS/HLS y selección del servicio AVTransport en XML, pero no cubren flujo real de cast, Range del servidor LAN, desconexiones, reconexión ni TV física.

**Estado:** implementación sustancial presente; pruebas unitarias parciales; integración con hardware real no demostrada.

### Karaoke IA / modelos ONNX

**Archivos inspeccionados:** `KaraokeQualityProfile.kt`, `OnnxStemSeparatorEngine.kt`, `MdxNetAudioProcessor.kt`, `KaraokeStudioWorker.kt`, `KaraokeWorkScheduler.kt`, `KaraokeStudioViewModel.kt`, `KaraokeBridgeModule.kt` y tests de separación/worker.

**Confirmado por lectura estática**
- Existen perfiles seleccionables FAST y HIGH_QUALITY, con parámetros STFT/modelo distintos; la recomendación selecciona FAST para equipos con poca RAM o menos de/equivalente a 4 GiB detectados.
- El motor comprueba dimensiones del tensor ONNX y geometría frente al perfil, registra recursos/tiempos y estima tiempo restante.
- El procesador reutiliza buffers FFT/STFT y tensor directo, procesa por fragmentos con solapamiento y chequea cancelación.
- Se limita la concurrencia de separaciones pesadas; el worker usa WorkManager, notificación foreground, estados/progreso y limpieza de temporales en rutas de cancelación/error.
- La cancelación se propaga y no debe disparar el fallback más pesado después de un OOM; el código devuelve error si la separación IA no produce un stem válido.
- La descarga usa HTTPS y varias fuentes espejo, archivo temporal y validaciones de tamaño/renombrado.

**Prioridad alta**
- **Integridad/procedencia de modelos:** en los perfiles revisados no se observó SHA-256 fijado ni firma verificable por modelo; el control de tamaño mínimo no demuestra que el archivo descargado sea el modelo legítimo esperado. Añadir hashes verificados contra fuentes confiables y documentar licencia/procedencia antes de considerar seguro el sistema de espejos.
- Probar cada modelo de cada espejo con hash/forma de tensor, salida reproducible y calidad de audio; no confiar únicamente en que la URL responda o el archivo supere un tamaño mínimo.
- Medir FAST y HIGH_QUALITY en el SM-A750G Android 10 y equipos de 4 GB: tiempo total, heap Java/nativo, temperatura, consumo, calidad, artefactos y continuidad entre fragmentos. No cambiar perfil por defecto sin comparar resultados.
- Probar cancelación en descarga, STFT, inferencia ONNX, exportación y mux; comprobar que no quedan WAV, modelos parciales ni trabajos en estado RUNNING.
- Validar estimación de tiempo con audio corto/largo, cambios de etapa y reinicios; el ETA de una etapa no necesariamente representa el tiempo de todo el trabajo.
- Verificar reanudación/reintento de WorkManager y recuperación tras matar proceso; el worker evita reintento automático a partir del segundo intento para no repetir un trabajo interrumpido sin intervención. Confirmar que el estado UI permite relanzarlo claramente.
- Confirmar licencias de código y pesos por separado; que un modelo esté alojado en Hugging Face no garantiza por sí solo que todos sus usos/licencias sean equivalentes.

**Estado:** motor y perfiles implementados; tests existentes cubren cancelación, fallback y limpieza en casos seleccionados; la calidad de salida y el rendimiento en dispositivo deben validarse por perfil/modelo.

### Ergonomía de inicio y Ajustes

**Archivos inspeccionados:** `HomeScreen.kt`, `HomeViewModel.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt`, `YouTubeHubSettingsStore.kt`.

- La pantalla principal contiene accesos a YouTube Hub/Music Hub, favoritos, descargas, sniffer, Shield, cast, karaoke y herramientas mediante acordeón.
- Ajustes están organizados en una lista extensa de secciones (librerías, cookies, cast, navegador, sniffer/descargas, recorte, apariencia y otras).
- En el tramo inspeccionado, las secciones de Ajustes se renderizan como elementos de una `LazyColumn`; no se observó que los encabezados de sección controlen expansión/colapso ni una búsqueda global. Confirmar el resto del archivo antes de cerrar el diagnóstico de UI.
- Mantener como requisitos de evolución: búsqueda en Ajustes, grupos expandibles, menos pasos, accesos de herramientas favoritas, personalización/reordenamiento persistente de tarjetas y preservación de los hubs existentes. No asumir que reordenamiento o favoritos de herramientas ya estén implementados solo por existir favoritos de sitios.

**Pruebas pendientes:** navegación de ida/vuelta, rotación y tamaños de pantalla, accesibilidad/TV con mando, persistencia tras reinicio, cambios rápidos de estado y regresión de todos los accesos.

### Estado de CI observado durante esta auditoría

En la consulta del 2026-12-22, el workflow `Debug Test` run `50968708212` para el commit `5b54b1bea2cde5b236bd0a62a3f39b1882837e10` seguía `in_progress`: compilación APK Debug, Robolectric, lint y pruebas JVM aún no tenían conclusión final. Esta fotografía puede quedar obsoleta; consultar Actions antes de afirmar estado actual. No se ejecutaron pruebas en dispositivo físico en esta auditoría.



## Auditoría adicional: interfaz, navegación y respaldo JSON — 2026-12-22

### Inicio y personalización
- [x] Inspección estática de `HomeScreen.kt`, `HomeViewModel.kt`, `PlexohPreferences.kt` y navegación.
- [x] Confirmado: tarjeta de portapapeles y accesos de sitios se pueden mostrar/ocultar; acento de tema persistido; favoritos de sitios web.
- [ ] No se encontró conexión de UI/estado para ordenar tarjetas o elegir herramientas favoritas; verificar inventario completo y diseñar sin quitar accesos.
- [ ] Renombrar “Herramientas de Sistema” a “Herramientas” si se mantiene el texto actual; preservar todos los accesos.
- [ ] Probar desplazamiento/foco con mando TV, pantalla pequeña, landscape, fuente grande y contenido largo.

### Ajustes
- [x] Inspección de `SettingsScreen.kt`: más de 1.500 líneas; lista de secciones fija en LazyColumn.
- [x] Encabezados inspeccionados son filas visuales, no controles de expandir/colapsar.
- [x] Personalización actual limitada a acento de tema, tarjeta de portapapeles y accesos de sitios.
- [ ] Añadir búsqueda global por título/descripción/sinónimos y secciones plegables, manteniendo cada ajuste actual.
- [ ] Evaluar título “Ajustes” frente a “Ajustes y Librerías”.
- [ ] Pruebas UI de navegación, búsqueda, colapso, foco TV, restauración y persistencia.

### Respaldo JSON
- [x] Inspección de `PlexohBackupManager.kt`: exporta versión 2 con ajustes, Shield/allowlist, favoritos, Ver Después, historial y enlaces capturados.
- [ ] El archivo puede incluir `headersJson` de elementos Ver Después; definir opción para excluir/redactar cookies/tokens de autenticación y explicar el impacto.
- [ ] Limitar bytes/entradas/longitud antes de parsear; `readText()` no muestra límite explícito en el método inspeccionado.
- [ ] Validar versión de esquema, campos, URL/protocolo, dominios e IDs duplicados.
- [ ] Aclarar semántica de importación (merge vs reemplazo) y mostrar resumen/confirmación.
- [ ] Diseñar prevalidación y rollback/compensación: importación recorre varias secciones/DAOs y no es una transacción global.
- [ ] Tests exportar→importar, JSON truncado/malformado/enorme, versiones incompatibles, fallo parcial y tratamiento de cabeceras sensibles.

**Clasificación:** interfaz con personalización parcial y mejora UX pendiente; respaldo funcional, pero necesita hardening y pruebas. Son riesgos de diseño por verificar, no vulnerabilidades explotadas confirmadas. Ver el detalle en `Auditoría.md`.


## Auditoría de reproducción/MediaSession y reanudación de Karaoke — 2026-12-22

- [x] Inspeccionados `YouTubeHubPlaybackManager.kt`, `YouTubeHubPlaybackService.kt`, `MusicPlaybackController.kt` y `SmartPlayerStrategyTest.kt`.
- [x] Hay recuperación acotada para errores de superficie/codec, red/timeout y HTTP 403; el servicio libera MediaSession/scope al destruirse y el controlador musical cancela jobs y cierra proxy en `release()`.
- [ ] Añadir pruebas integradas de fondo/notificación/audio focus, PiP, cambio rápido de fuente, red variable, URLs firmadas caducadas y carrera entre reintentos.
- [ ] En carga de artwork se usa `body.bytes()` sin límite explícito observado; limitar bytes/dimensiones y probar imágenes enormes/corruptas.
- [ ] Confirmar soporte real RTMP/RTSP; el test de estrategia selecciona Media3, pero el selector no demuestra compatibilidad efectiva.
- [x] Tests Robolectric de Karaoke cubren duplicados de trabajo activo, trabajos distintos, cancelación/limpieza temporal, fallo sin reintento, indexación y presentación de progreso.
- [ ] Test concurrente de `KaraokeWorkScheduler`: carrera entre consultar trabajo activo y `enqueueUniqueWork(KEEP)` podría devolver el ID del request nuevo aunque WorkManager conserve otro request. No se ha reproducido.
- [ ] Validar muerte real de proceso/SO, reinicio, publicación/indexación fallida y reintento manual en dispositivo físico.
- [ ] Calidad acústica, RAM/temperatura y rendimiento de ONNX siguen pendientes de pruebas físicas.

Detalle en `Auditoría.md`. Estos puntos se clasifican como pendientes/riesgos por verificar, no como fallos confirmados.


## Auditoría Room / persistencia — 2026-12-22

- [x] Revisados `PlexohDatabase.kt`, `Entities.kt`, `Daos.kt`, `HeaderJsonCodec.kt`, `DatabaseModule.kt` y el test de migración.
- [x] Room v8 registra migraciones 1→8; hay test Robolectric del camino v1→v8 con filas semilla de descarga/lote y comprobaciones de varias tablas.
- [ ] Ampliar cobertura de migración con más datos/índices/constraints históricos y fallos controlados; el test actual no representa todas las combinaciones de datos reales.
- [ ] Definir retención del historial YouTube: consulta limita a 60 resultados, pero no se observó purga automática de filas antiguas.
- [ ] Probar la política de conflicto de capturas: `insertIgnore` con URL normalizada única puede dejar metadatos/fecha/origen previos al volver a capturar una URL.
- [ ] Determinar prioridad estable si una búsqueda de URL/clave canónica puede encontrar varias filas (`LIMIT 1` sin `ORDER BY`).
- [ ] Evaluar rellenado de claves canónicas de filas antiguas o mantener el fallback de escaneo, midiendo rendimiento con bibliotecas grandes.
- [ ] Revisar transiciones de estados guardados como texto y añadir tests de estados inválidos.
- [ ] Verificar sincronización Room↔archivos↔WorkManager en borrado, cancelación, fallo y cierre inesperado.
- [ ] Probar cabeceras JSON corruptas y asegurar tratamiento cuidadoso de cookies/tokens sensibles.

Detalle y contexto: [Auditoría.md](../Auditor%C3%ADa.md). Estos son riesgos/decisiones por validar, no fallos reproducidos.


## Auditoría YouTube Hub: paginación y DataStore — 2026-12-22

- [x] Revisados `ShortsViewModel.kt`, `YouTubeHubSettingsStore.kt` y `ShortsPaginationPolicyTest.kt`.
- [x] Confirmadas guardas por generación/cancelación y pruebas unitarias de offsets, tamaño de página y deduplicación canónica en `ShortsPaginationPolicy`.
- [ ] La concatenación en `loadNextPage()` deduplica por URL exacta; probar alias de un mismo vídeo entre páginas y aplicar deduplicación canónica en la integración si corresponde.
- [ ] Probar token repetido/ciclo, página vacía, error y reintento; añadir protección contra bucles de paginación.
- [ ] Probar cambio rápido de categoría/canal durante carga y asegurar que ninguna respuesta vieja modifica la nueva lista.
- [ ] Probar feeds reales de búsqueda, canal, vídeos y Shorts con fallback de proveedores, tokens caducados y red inestable.
- [ ] Canales seguidos y sugerencias se serializan como JSON en DataStore; los decodificadores convierten JSON malformado en listas vacías. Definir diagnóstico/recuperación y probar que una edición posterior no destruya preferencias recuperables.
- [ ] Revisar recuperación del Flow de ajustes si DataStore falla al iniciar; verificar que `settingsLoaded` y la carga inicial no quedan bloqueados.
- [ ] Probar sesiones largas, memoria, scroll y cambios de pestaña en dispositivo físico.

Detalle en [Auditoría.md](../Auditor%C3%ADa.md). Riesgos pendientes de validación; no son fallos reproducidos.


## Auditoría de seguridad, diagnósticos, cookies y CI/release — 2026-12-22

### WebView, entradas externas y archivos
- [ ] Revisar endurecimiento de WebView: JavaScript bridge expuesto a páginas cargadas, mixed content en modo compatibilidad y `usesCleartextTraffic=true`; hacer pruebas de compatibilidad antes de cambiar políticas.
- [ ] Probar navegación de esquemas externos/`intent://`, redirecciones, URL malformadas, TLS/SSL inválido, renderer muerto, allowlist y entradas de sitios hostiles.
- [ ] La transferencia blob permite hasta 96.000.000 caracteres Base64 (código indica 70 MB) y acumula todo en memoria; medir pico de RAM, concurrencia y cancelación; evaluar escritura incremental.
- [ ] Auditar entrada externa de `ShareCaptureActivity`/`ShareDownloadActivity`: extras grandes/múltiples URLs, doble entrega, `onNewIntent`, URL final tras redirecciones y descargas duplicadas.
- [ ] Revisar `file_paths.xml`: FileProvider no exportado y con URI grants, pero declara raíces amplias `external-files-path path="."` y `files-path path="."`; rastrear todos los emisores y reducir alcance si no rompe flujos legítimos.

### Cookies y diagnósticos
- [ ] Probar importación de cookies grandes/corruptas, múltiples archivos parcialmente fallidos, expiración, dominios/subdominios y limpieza de temporales en éxito/error/cancelación.
- [ ] Evitar que valores de cookies/tokens se registren; probar nombres de cookies duplicados entre dominios y prefijos `__Host-`/`__Secure-`.
- [ ] Añadir redacción de URLs/tokens en logs/stack traces antes de exportar o enviar reportes, con consentimiento explícito y resumen de datos enviados.
- [ ] Probar GitHub Issue Reporter con token inválido, HTTP 401/403/429, repo destino malformado y respuesta API con error; no filtrar contenido sensible de respuesta.
- [ ] Probar escritura interrumpida/concurrente de logs, limpieza, reinicio y recuperación de JSON de incidencias corrupto.

### Build, CI y publicación
- [ ] Ejecutar CI completa sobre HEAD final y documentar el resultado real; runs queued/cancelled no son aprobación.
- [ ] El workflow de release hace `apksigner verify` solo si encuentra `apksigner`; endurecerlo para fallar si la herramienta no está disponible, como ya hace el workflow manual de validación.
- [ ] Evaluar `lint.checkReleaseBuilds=false`, `detekt.ignoreFailures=true` y `ktlint.ignoreFailures=true`; definir qué análisis deben bloquear release.
- [ ] Validar APKs de todos los flavors/ABI, instalación/actualización, firma constante, checksum y ausencia de pérdida de datos.
- [ ] El valor por defecto de actualización es `cdg3888/Plexoh-Update`; verificar el destino efectivo por CI sin dar por fijado el repositorio definitivo de distribución.
- [ ] Evaluar pinning de GitHub Actions a SHA completo, permisos mínimos, SBOM/licencias de dependencias y licencias de pesos IA.

Detalle técnico y clasificación en [Auditoría.md](../Auditor%C3%ADa.md). La inspección fue estática; no se ha reproducido explotación ni se declara CI verde.


## Auditoría adicional: actualizador, URLs, caché y letras — 2026-12-22

- [ ] Actualizador: `SUPPORTED_ABIS` declara solo `arm64-v8a`, mientras Gradle genera splits de 4 ABI en configuración normal. Alinear selección de APK con arquitectura real y probar cada flavor/ABI.
- [ ] El SHA-256 de la APK se verifica solo si GitHub proporciona `digest`; definir política segura cuando falta y añadir límite de bytes descargados/comprobación del tamaño final.
- [ ] Probar actualización completa: checksum malo/ausente, APK truncada, espacio insuficiente, cancelación, redirects, firma y actualización sobre instalación existente.
- [ ] Probar que el fallback de GitHub API 403/429 solo ofrece abrir la página de Releases y no trata un enlace HTML como APK.
- [ ] Ampliar tests de `SocialUrlNormalizer`: URL con credenciales, IDN/punycode, puertos, escapes, parámetros repetidos y redirect cross-domain. La normalización no sustituye validación por operación.
- [ ] Auditar caché/proxy de reproducción: límites/eviction, cierre de sockets, redacción de tokens, filtrado de Cookie/Authorization por origen y HLS complejo (keys, URLs relativas, variantes, redirects, rangos, cancelación).
- [ ] Letras LRCLIB: probar LRC con múltiples timestamps, centésimas/milésimas, metadata, tiempos fuera de duración, respuesta vacía/grande/lenta y carrera al cambiar de canción; diferenciar fallo de red de “sin letra” si la UI lo necesita.

Detalle en [Auditoría.md](../Auditor%C3%ADa.md). La revisión fue estática; no se validó un update real en dispositivo.


## Auditoría cola de captura, recorte y caché — 2026-12-22

- [ ] **P1 — Smart Batch puede perder enlaces:** `CaptureQueueViewModel.smartBatchDownloadAll()` encola IDs, recibe `queuedCount` y luego elimina `allIds` completos sin usar el resultado para decidir qué borrar. En lotes parciales/cero puede desaparecer de la cola un enlace que no se encoló. Corregir el contrato para devolver IDs aceptados/rechazados y añadir pruebas de 0/parcial/excepción/duplicados antes de cambiar el código.
- [ ] Probar consistencia de estados Room y biblioteca después de encolado parcial, reinicio y fallo de escritura.
- [ ] Cola de captura: pruebas de captura simultánea de URLs equivalentes, fallback legacy con colas grandes, timeout/reintentos de análisis y recuperación tras proceso muerto.
- [ ] Recorte FFmpeg/Media3: probar start/end inválidos, SAF revocado, archivo corrupto, poco espacio, cancelación durante cada fase, commit fallido y garantía de no perder el original con `replaceOriginal`.
- [ ] Validar rotación, timestamps, VFR, audio multitrack, subtítulos, códecs/contendedores y sincronía en ambos motores y en dispositivo.
- [ ] Caché: el LRU se inicializa con la preferencia actual (64–1024 MiB); verificar si cambiar el límite requiere recrear caché/reiniciar. Probar limpieza con reproducción activa y errores parciales.
- [ ] MIME y HLS/DASH: probar HEAD/Range, redirecciones, HTML con extensión multimedia, 401/403, playlists master/live, MPD dinámico y valores extremos del estimador.

Detalle en [Auditoría.md](../Auditor%C3%ADa.md). El riesgo Smart Batch está confirmado por el flujo de código, pero aún no se reprodujo con test; los demás puntos requieren pruebas.


## Auditoría ciclo de vida, audio FX y TV — 2026-12-22

- [ ] Medir `PlexohApplication.warmUpYouTubeHubAsync()`: realiza warm-up y puede resolver/precachear el primer stream en segundo plano al inicio. Medir datos/RAM/CPU; evaluar preferencia de precarga/ahorro de datos y red no medida.
- [ ] Verificar que errores silenciados de inicialización yt-dlp/FFmpeg se reflejen en estado/diagnóstico y no dejen funciones falsamente disponibles.
- [ ] Medir suma de cachés Media3/Coil/NewPipe y picos de memoria de WebView, LibVLC, player y karaoke simultáneos.
- [ ] Validar rutas recibidas por Intent contra rutas conocidas y controles de autenticación; probar extra inválido/repetido y proceso muerto durante el toast de actualización.
- [ ] PiP: probar Android 10 y Android 12+, rotación, multiwindow, foreground/background, notificaciones y privacidad al salir de la app.
- [ ] PlaybackCoordinationBus: probar dos reproductores, screencast, cierre, navegación rápida y callbacks después de destruir ViewModels.
- [ ] Ecualizador: el estado de bandas/preset se mantiene en memoria del singleton; decidir si debe persistirse entre muerte del proceso. Probar fabricantes con diferente número/rango de bandas, fallback y clipping de BassBoost.
- [ ] SmartPlayerStrategy: validar protocolos/códecs reales en dispositivo (RTMP/RTSP/HLS/DASH, MKV/FLV, multicanal/subtítulos) y fallback efectivo; selector unitario no prueba soporte del motor.
- [ ] MediaTrimmerSheet: probar liberación de ExoPlayer de preview al cerrar/cambiar elemento/rotar/cancelar y rangos cuando la duración detectada difiere de la biblioteca.
- [ ] TV: prueba D-pad de todos los modales, sliders, chips y formularios; comprobar que el borde/escala de foco no recorta componentes.

Detalle en [Auditoría.md](../Auditor%C3%ADa.md). Son validaciones pendientes; no se ha completado una matriz de dispositivos.


## M. Navegador Web: ciclo de vida, pantalla completa y reproductor interno — reportado por el usuario, 2026-12-22

**Estado:** pendiente de investigación y corrección. Los problemas se reportan como observados por el usuario; la causa raíz todavía no está confirmada por pruebas instrumentadas. No marcarlos como resueltos solo por compilar.

### M1. Evitar que la página se actualice sola al volver o abrir Sniffer
- [ ] Reproducir y trazar el ciclo de vida del navegador cuando se sale de Browser y se vuelve, se abre Media Sniffer, se vuelve desde Sniffer, se cambia de pestaña o se reanuda la app.
- [ ] Distinguir una recarga real de WebView (nueva navegación, llamada a loadUrl o recreación de instancia) de una recarga provocada por el sitio, restauración de estado, cambio de configuración o recomposición de Compose.
- [ ] Mantener instancia, URL, historial, scroll, pestañas y estado de página al navegar a Sniffer y regresar, siempre que el sitio y Android lo permitan; no recargar automáticamente una página ya cargada.
- [ ] Revisar onResume/onPause, DisposableEffect/AndroidView, claves de composición, callbacks de navegación y acciones del Sniffer; impedir que listeners o efectos se registren dos veces.
- [ ] No reanudar ni recargar la página como efecto colateral de abrir/cerrar Sniffer. La recarga debe ser una acción explícita del usuario.
- [ ] Añadir tests de regresión Browser → Sniffer → Browser, salir/volver, cambio de pestaña, rotación y recreación de Activity; confirmar en dispositivo físico.
- [ ] Registrar URL no sensible, conteo de instancias y eventos de navegación en tests/diagnóstico sin registrar cookies, tokens ni datos privados.

### M2. Pantalla completa correcta para vídeos verticales en toda la app
- [ ] Auditar todos los puntos de entrada: Biblioteca, vídeos capturados por Sniffer, navegador, vídeos locales/remotos y reproductores integrados.
- [ ] Separar orientación del contenido y orientación de pantalla: un vídeo vertical debe conservar proporción 9:16 y no quedar recortado, estirado ni forzar rotación horizontal.
- [ ] Unificar entrar/salir de fullscreen, barras del sistema, controles, rotación y retorno sin perder posición, audio, subtítulos ni sesión.
- [ ] Verificar Media3 y LibVLC; no asumir que corregir un reproductor arregla el otro.
- [ ] Añadir matriz para portrait 9:16, landscape 16:9, metadatos de rotación, cambio manual de orientación, PiP si corresponde y Android 10/dispositivos físicos.
- [ ] Probar Biblioteca → fullscreen → atrás y Sniffer → reproducir → fullscreen → atrás; comprobar que no se destruya/recree la pantalla equivocada.

### M3. Preferencia para abrir vídeos del navegador en reproductor interno
- [ ] Añadir preferencia del navegador: usar reproductor interno para vídeos detectados/reproducidos desde WebView, con interruptor y valor predeterminado persistente.
- [ ] Al tocar Play en un vídeo compatible, abrir el reproductor integrado de Plexoh cuando la preferencia esté activa; conservar alternativa dentro de la página cuando no se pueda extraer el contenido o el usuario desactive la opción.
- [ ] Reutilizar el pipeline existente cuando corresponda, conservando headers, cookies limitadas por dominio, URL firmada, audio y calidad. No prometer compatibilidad universal con DRM, blobs o sitios que impidan extraer el stream.
- [ ] Respetar controles de audio, anuncios, múltiples vídeos, enlaces externos y navegación del sitio.
- [ ] Probar MP4 directo, HLS/M3U8, DASH cuando sea compatible, redirects, headers/cookies, URL expirada, contenido no extraíble y preferencia encendida/apagada.

### M4. Panel de configuración propio del navegador
- [ ] Añadir botón de engranaje o menú tipo sándwich en la pantalla del navegador para abrir Ajustes del navegador, separado de Ajustes globales de Plexoh.
- [ ] Incluir opciones disponibles para reproductor interno, User-Agent móvil/escritorio, buscador predeterminado, Shield/excepciones por sitio, popups/redirecciones, JavaScript y contenido mixto con advertencia, cookies/privacidad/incógnito, descargas y restauración de pestañas/historial según políticas existentes.
- [ ] Persistir en la fuente de preferencias existente, sin almacenes duplicados ni sobrescribir ajustes globales.
- [ ] Mantener panel compacto y accesible en móvil/TV; probar foco D-pad, scroll, contraste y escalado.
- [ ] Añadir búsqueda dentro de Ajustes del navegador si crece; no duplicar innecesariamente todas las secciones globales ni eliminar funciones actuales.
- [ ] Verificar defaults, persistencia tras cierre del proceso y que cambiar un ajuste no recargue por sí solo la página activa.

### Orden recomendado
1. M1: instrumentar y corregir la recarga involuntaria.
2. M2: normalizar fullscreen vertical/horizontal entre Media3 y LibVLC.
3. M3: implementar y probar preferencia de reproductor interno.
4. M4: integrar panel compacto y conectar preferencias.

**Criterio de cierre:** tests de regresión + CI en el commit final + prueba manual en dispositivo real; documentar limitaciones de sitio/formato.


### Implementación inicial del navegador y fullscreen — 2026-12-22 (código en CI)
- [x] Añadir preferencia persistente `browserUseInternalPlayer` con valor predeterminado desactivado y soporte de exportación/importación de ajustes.
- [x] Añadir acceso por engranaje al panel compacto de ajustes del navegador: reproductor interno, buscador y User-Agent, con acceso a Ajustes globales del Escudo.
- [x] Reutilizar una pequeña LRU de WebViews normales entre destinos para evitar destruir la página al abrir Sniffer/otras pantallas; limitar a tres pestañas vivas y destruirlas al limpiar el ViewModel. Las pestañas antiguas recurren al estado guardado.
- [x] No forzar orientación horizontal al entrar en fullscreen HTML5 del navegador.
- [x] En el reproductor de Biblioteca/Sniffer, escoger orientación a partir de las dimensiones de vídeo cuando estén disponibles y respetar la elección manual.
- [x] Añadir detección de evento Play HTML5 que abre el reproductor interno solo si el Sniffer ya conoce exactamente la URL; si no hay coincidencia compatible, la página conserva su reproducción.
- [ ] Validar compilación, pruebas JVM/Robolectric y lint en el commit final. La CI se debe consultar antes de marcar el lote como validado.
- [ ] Prueba física: Browser → Sniffer → Browser sin recarga, tres o más pestañas, incógnito, MP4 directo y HLS/MSE, vídeos 9:16 y 16:9 en Biblioteca/Sniffer/navegador, rotación y retorno.
- [ ] Ampliar el panel con ajustes restantes (popups/redirecciones, privacidad/cookies, descargas y restauración de pestañas) después de validar el primer lote.

**Limitación conocida de esta primera integración:** el reproductor interno automático depende de que la URL del elemento HTML5 coincida con una URL ya detectada. No captura de forma universal streams MSE/blob, DRM ni vídeos que el Sniffer no haya identificado; en esos casos debe seguir funcionando el reproductor web.


## N. Nuevas funciones solicitadas — Plexoh Audio Studio y Plexoh Video Studio (2026-12-22)

**Estado:** requisitos consolidados en la lista maestra; todavía son propuestas/pendientes de implementación y auditoría, no funciones que deban considerarse terminadas. Integrarlas sin romper las funciones existentes.

### N1. Plexoh Audio Studio — biblioteca y proyectos
- [ ] Crear una entrada clara desde Estudio Karaoke hacia un espacio de trabajo de audio más amplio, manteniendo accesible el flujo actual de separación.
- [ ] Permitir importar uno o varios audios a una biblioteca/proyecto y ejecutar tareas individuales o por lotes con estados, progreso, cancelación y resultados visibles.
- [ ] Añadir selector de tarea: quitar voz, crear instrumental, separar stems y otras operaciones que admita cada motor.
- [ ] Permitir seleccionar entre múltiples modelos, herramientas y proyectos open source; mostrar qué tarea/modelo admite cada opción y sus requisitos.
- [ ] Mantener las herramientas pesadas como componentes instalables bajo demanda cuando sea viable; no descargar modelos grandes sin una acción explícita del usuario. Preferir capacidades nativas cuando sean prácticas.
- [ ] Ofrecer comparación de resultados/modelos sin cambiar automáticamente el modelo ni degradar la calidad que ya funciona.
- [ ] Añadir editor multipista, edición básica de pistas y controles de reproducción/solo/mute cuando la arquitectura lo permita.
- [ ] Añadir herramientas de mezcla y mastering, limpieza/restauración de audio y conversión de formatos, con procesamiento por lotes.
- [ ] Añadir análisis musical: BPM, tonalidad y métricas pertinentes; grabación vocal; transcripción y letras, incluidas exportaciones sincronizadas LRC/SRT cuando sean compatibles.
- [ ] Evaluar herramientas complementarias open source como metrónomo, afinador, generador de tonos y análisis de señal.
- [ ] Mantener una interfaz directa, rápida y de pocos pasos; no exigir configuraciones manuales complejas para las tareas comunes.
- [ ] Mantener como criterio de aceptación la calidad de separación, eliminación de voz y ausencia de artefactos; medir velocidad y RAM antes de cambiar modelos/parámetros.
- [ ] Documentar licencias, origen, tamaño, ABI/compatibilidad, almacenamiento y política de actualización de cada modelo/componente antes de incorporarlo.

### N2. Plexoh Video Studio — edición y procesamiento
- [ ] Añadir recorte de vídeo con selección de inicio/fin, vista previa, cancelación y liberación correcta del reproductor/recursos.
- [ ] Añadir unión de clips, edición básica y control de velocidad, con validación de formatos y límites.
- [ ] Añadir compresión con opciones comprensibles de calidad, resolución, códec y tamaño objetivo cuando sea técnicamente posible.
- [ ] Añadir codificación y conversión entre formatos compatibles; mostrar progreso, tamaño estimado/real, espacio requerido, errores y archivo final.
- [ ] Añadir extracción, sustitución o ajuste de pista de audio.
- [ ] Añadir manejo de subtítulos y tareas compatibles de conversión/optimización de archivos.
- [ ] Permitir procesamiento por lotes y cancelar trabajos de forma segura, limpiando temporales sin borrar originales.
- [ ] Reutilizar motores existentes cuando sean adecuados; auditar FFmpeg/transcodificación y límites de memoria/almacenamiento antes de duplicar capacidades.
- [ ] Integrar únicamente herramientas/modelos open source con licencias verificadas; los componentes pesados deben poder instalarse bajo demanda cuando sea viable.

### N3. Reglas obligatorias para estas funciones
- [ ] No sustituir ni refactorizar de forma destructiva Sniffing, NewPipe ni yt-dlp/YTDL: conservar sus flujos actuales y limitar los cambios a pulido/mejoras con pruebas de regresión.
- [ ] No retirar funciones existentes para hacer espacio a los nuevos módulos.
- [ ] Mantener descargas/modelos opcionales bajo demanda, informar el espacio requerido y evitar descargas o procesamiento pesado inesperado.
- [ ] Diseñar tareas largas con progreso real, tiempo transcurrido/restante cuando sea estimable, cancelación y recuperación clara ante errores.
- [ ] Validar permisos, privacidad, almacenamiento, ciclo de vida y consumo de RAM/CPU/red; no añadir telemetría ni analítica no solicitada.
- [ ] Implementar por etapas: inventario de motores/licencias y arquitectura; biblioteca/proyectos; tareas de audio; herramientas de vídeo; pruebas integradas y documentación.
- [ ] Registrar cada función con archivos afectados, pruebas, CI y estado de validación física. No marcar como completa solo por estar planificada o por compilar.

