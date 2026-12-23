# Lista maestra de tareas pendientes — Plexoh-F2

**Rama de seguimiento:** `Remejoras-Cambios`  
**Última actualización:** 2026-12-23  
**Documento único de consulta:** incluye checklist, cambios implementados, hallazgos de auditoría, evidencia de CI/pruebas, riesgos, funciones nuevas y pendientes. La auditoría integral completa se incorpora como anexo al final.  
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



---

# ANEXO CONSOLIDADO: AUDITORÍA TÉCNICA INTEGRAL

> Este anexo incorpora el contenido completo de `Auditoría.md` para que este archivo sea el punto único de consulta. Se conserva el documento de auditoría original en el repositorio como historial/referencia, pero el maestro es la fuente de consulta operativa. Si hay diferencias, los estados de CI más recientes y las entradas fechadas más recientes prevalecen; no se borra ninguna conclusión previa.

# Auditoría técnica integral — Plexoh-F2

**Fecha de corte:** 2026-12-22  
**Repositorio:** https://github.com/cdg3888/Plexoh-F2  
**Rama auditada:** `Remejoras-Cambios`  
**Alcance:** auditoría estática del código fuente, configuración, pruebas presentes y estado visible de GitHub Actions. No equivale a una ejecución local completa ni a una validación en dispositivo físico.

## 1. Propósito y reglas de trabajo

Este documento conserva contexto técnico para continuar el proyecto en conversaciones futuras sin tener que reconstruir las decisiones.

- No modificar ni fusionar `main`; no crear ramas nuevas durante esta auditoría.
- No eliminar funciones existentes, motores, dependencias ni compatibilidad de formatos. Priorizar correcciones acotadas, organización, mediciones y pruebas de regresión.
- Mantener íntegros los flujos actuales de Sniffer, NewPipe y yt-dlp; solo mejorar precisión, fiabilidad, rendimiento y UX con pruebas.
- FFmpeg continúa siendo una dependencia global para los usos existentes. La preferencia de evitar FFmpeg en el procesamiento de karaoke no significa eliminarlo de otras herramientas.
- Distinguir siempre: **presente en código**, **cubierto por tests**, **validado por CI** y **probado en dispositivo**. Son estados diferentes.
- No publicar Releases ni fijar repositorio definitivo de distribución de APKs hasta que el usuario lo decida.
- El usuario prueba en dispositivo Android físico; no depende del emulador. Su PC de desarrollo es de recursos limitados (Windows 10, Intel Celeron, 4 GB RAM), así que no proponer builds pesados sin evaluar consumo y alternativas.
- No actualizar versiones de herramientas/dependencias de forma indiscriminada; inspeccionar compatibilidad y mantener versiones existentes cuando sean adecuadas.

## 2. Resumen ejecutivo

Plexoh-F2 es una suite multimedia Android en Kotlin/Compose con módulos `:app` y `:karaoke-studio`. El código observado contiene subsistemas sustanciales de extracción, descargas, navegador/Shield, Sniffer, reproducción híbrida, Cast/DLNA, biblioteca Room y separación de stems por ONNX.

**Conclusión general:** hay una base funcional considerable y pruebas unitarias/Robolectric específicas, pero varias rutas críticas aún requieren pruebas de integración, dispositivos reales y validación del CI en el HEAD exacto. No se debe describir el proyecto completo como “validado” solamente por el wiring de Hilt o por la existencia de tests.

### Estado global por área

| Área | Presencia estática | Cobertura visible | Pendiente principal |
|---|---|---|---|
| Configuración/Manifest/CI | Configuración y workflows presentes | CI consultado, sin conclusión final al corte | Revisar permisos, inputs exportados y estado del HEAD |
| Extracción NewPipe + yt-dlp | Implementada y enlazada por DI | Validaciones y tests parciales | End-to-end, fallos de red y recuperación |
| Descargador HTTP turbo | Implementado con rangos/reintentos/reanudación | Tests de rangos y fallback | Cargas/cancelaciones/redes adversas y rendimiento real |
| Shield/DoH | Implementado y enlazado | Tests de reglas, excepciones y formatos | WebView real, listas remotas, latencia y carreras |
| Media Sniffer | Implementado | Tests HLS/DASH, filtros y variantes | Manifiestos reales, URLs firmadas, headers y sesiones largas |
| Reproductores | Media3/ExoPlayer y LibVLC presentes | Parcial; no demuestra todos los formatos | Ciclo de vida, fondo, RTMP/RTSP y reproducción protegida |
| YouTube Hub/Music Hub | Settings/DataStore, feeds y paginación presentes | Tests de políticas de paginación | Feeds reales, PiP/fondo y recuperación |
| Room/biblioteca | Room v8, migraciones 1→8 y DAOs | Cobertura de operaciones parciales | Migración de DB históricas y consistencia Room/WorkManager |
| Cast/DLNA | Descubrimiento, transporte, proxy y servidor LAN presentes | Tests de proxy y parser XML | TV real, Range/seek, desconexión y cierre de recursos |
| Karaoke ONNX | Perfiles FAST/HIGH_QUALITY y worker presentes | Tests de cancelación/fallback/limpieza en escenarios concretos | Hashes de modelos, calidad, RAM y tiempo en hardware |
| Inicio/Ajustes | Hubs, favoritos de sitios y acordeón de herramientas presentes | Revisión estática de UI | Búsqueda, secciones expandibles, accesos favoritos y persistencia |
| Dispositivo físico | No validado durante esta auditoría | Sin evidencia aquí | Plan de pruebas en Android 10 y dispositivos modestos |

## 3. Configuración, dependencias y CI

### Configuración observada en auditorías anteriores
- Android Gradle Plugin 8.7.2.
- Kotlin 2.0.21 y KSP 2.0.21-1.0.27.
- JVM 17 en configuración del proyecto; los workflows revisados configuran Java 21 para CI.
- compileSdk/targetSdk 35, minSdk 24.
- Variantes Mobile/TV y splits ABI.
- Dependencias/tecnologías: AndroidX, Compose Material 3, Hilt, Room, WorkManager, Media3/ExoPlayer/Transformer/Session, LibVLC, Google Cast, yt-dlp Android, NewPipe Extractor, ONNX Runtime y herramientas de análisis.

La configuración debe verificarse nuevamente antes de cualquier cambio; no asumir que todos los valores siguen iguales si el proyecto evoluciona.

### Observaciones de Manifest pendientes de validación
- `usesCleartextTraffic=true`: revisar usos HTTP heredados y migrar a excepciones específicas solo si no rompe compatibilidad.
- `largeHeap=true`: medir necesidad real, especialmente en karaoke y equipos de 4 GB; no es una solución a fugas/OOM.
- `REQUEST_INSTALL_PACKAGES`, permisos multicast/ubicación y actividades exportadas con filtros SEND/PROCESS_TEXT: rastrear usos y validar entradas externas. No declarar vulnerabilidad sin analizar el flujo completo.
- Revisar FileProvider, URIs, permisos temporales y URLs externas.

### CI al corte
La ejecución observada fue [Debug Test run 50968708212](https://github.com/cdg3888/Plexoh-F2/actions/runs/50968708212), commit `5b54b1bea2cde5b236bd0a62a3f39b1882837e10`, rama `Remejoras-Cambios`. En la consulta del 2026-12-22 se encontraba `in_progress`: compilación APK Debug, Robolectric, lint y tests JVM no tenían conclusión final. Consultar [Actions](https://github.com/cdg3888/Plexoh-F2/actions) antes de declarar un estado actual.

Una ejecución anterior tuvo error HTTP 429 de Maven Central al resolver Gson 2.10.1; esto no demuestra un error de código ni de lint. Ejecuciones canceladas por pushes sucesivos no cuentan como aprobadas. Los workflows con `concurrency.cancel-in-progress: true` pueden cancelar ejecuciones anteriores de la misma referencia.

## 4. Extracción y descargas

### Archivos revisados
- `CompositeMediaExtractorEngine.kt`
- `TurboHttpDownloader.kt`
- `NewPipeMediaEngine.kt`
- `YoutubeDLMediaEngine.kt`
- `MediaDownloadWorker.kt`
- `DownloadConcurrencyLimiter.kt`
- `MediaExtractorEngine.kt`
- `EngineModule.kt`
- `BulkDownloadViewModel.kt`
- `TurboHttpDownloaderTest.kt`

### Confirmado por inspección
- El extractor compuesto selecciona NewPipe o yt-dlp según URL/preferencia, con fallback para operaciones seleccionadas y propagación de cancelación.
- NewPipe y yt-dlp validan entradas y usan directorios temporales separados por operación en los flujos inspeccionados.
- Turbo HTTP incluye rangos paralelos, reanudación, validación de Content-Range, offsets largos, reintentos, fallback secuencial y cancelación de coroutine.
- WorkManager y el limitador de concurrencia gestionan descargas, progreso, notificaciones y liberación de slots.
- La vista de lotes analiza links con debounce, detecta duplicados y encola elementos.

### Riesgos pendientes
- El modo paralelo aplica `threads.coerceIn(4,8)`; incluso una preferencia menor podría acabar en al menos cuatro hilos. Medir consumo y ofrecer perfil de bajo consumo sin retirar Turbo.
- Un fallo de rangos no atribuible a cancelación puede borrar archivos parciales/metadatos antes del fallback secuencial, potencialmente perdiendo progreso.
- Añadir tests para EOF temprano, body vacío, Content-Length inconsistente, cancelar/reanudar, códigos HTTP 401/403/404/429/5xx, redirects, headers, disco lleno, nombres duplicados y rename fallido.
- Probar cancelación al navegar fuera, reinicio de proceso, reinicio del dispositivo, descargas grandes y red lenta.
- En fallback compuesto, comprobar restos, duplicados, retroceso de progreso y estado final consistente.
- Confirmar que los permisos/locks se liberen siempre y que ningún elemento quede permanentemente DOWNLOADING.

**Clasificación:** implementación sustancial con cobertura parcial; validación end-to-end pendiente.

## 5. Shield y Media Sniffer

### Archivos revisados
- `RealStreamSnifferEngine.kt`
- `RealShieldFilterProvider.kt`
- `RuleMatcher.kt`
- `AdGuardDohResolver.kt`
- `ShieldViewModel.kt`
- `SnifferViewModel.kt`
- tests `RealStreamSnifferEngineTest.kt`, `RealShieldFilterProviderTest.kt`, `RuleMatcherTest.kt`

### Confirmado por inspección
- Shield carga reglas locales, gestiona listas remotas, allowlist, excepciones por sitio/módulo, bloqueo de redirecciones y algunos tipos de anuncios/tracking.
- Las listas remotas tienen límites de tamaño y timeouts; el resolver DoH mantiene caché TTL y limita entradas/concurrencia.
- Sniffer detecta URLs/segmentos, trata HLS/DASH, agrupa variantes, consulta Shield, deduplica y permite selección/exportación de resultados.
- Hay tests para reglas, formatos, protocolos, segmentos, bloqueo y filtros.

### Pendientes
- Validar inicialización de reglas antes de la primera solicitud WebView y actualizaciones mientras se navega.
- Probar listas vacías/malformadas, errores HTTP, límite de bytes, fallo al guardar y recuperación de la lista anterior.
- Probar DNS DoH con IPv4/IPv6, captive portal, DNS filtrado, endpoint inaccesible y fallback del sistema. DoH no equivale a VPN ni garantiza bloqueo universal.
- En HLS/DASH real, probar URLs relativas, query tokens, redirects, Content-Type incorrecto, codecs desconocidos, tokens expirados y headers Referer/Cookie.
- Verificar que la selección de mejor variante conserve audio emparejado, headers y parámetros de autorización.
- Revisar crecimiento de caché/estado en sesiones largas y cancelación al salir de pantalla.

**Regla explícita:** no quitar ni reemplazar Sniffer, NewPipe o yt-dlp; mejorar con tests de regresión.

## 6. Reproductores y sesiones

La inspección previa encontró Media3/ExoPlayer, LibVLC, sesiones multimedia, controlador de música, reproducción YouTube, precarga y proxy local para URLs que necesitan headers.

- La selección automática dirige RTMP/RTSP a Media3; no se observó un módulo RTMP explícito en las dependencias revisadas. Comprobar compatibilidad real antes de cambiar el selector.
- Probar HLS/DASH protegidos, cabeceras, cookies, redirects, expiración, audio emparejado, PiP, controles de notificación, audio focus, rotación, segundo plano y recreación de proceso.
- Asegurar que solo exista la sesión/controlador esperado, sin dos reproductores activos simultáneamente ni listeners retenidos.
- Comparar Media3 y LibVLC sin retirar ninguno; registrar formatos que cada uno maneja de forma fiable.

## 7. YouTube Hub / Music Hub / Shorts

- `YouTubeHubSettingsStore.kt` persiste preferencias mediante DataStore.
- `HomeViewModel.kt` mantiene estados de búsqueda, resultados, tokens de paginación, selección, playlists y reproducción.
- Se observó paginación con guardas de generación, deduplicación por URL y precarga limitada en la auditoría previa.
- Tests de política de paginación existen, pero no demuestran feeds reales.

Pendiente:
- Tokens repetidos, páginas vacías, errores/timeout, cambios rápidos de búsqueda/categoría/canal, resultados duplicados y recuperación de DataStore.
- PiP, audio de fondo, sesión multimedia y comportamiento en TV con mando.
- Verificar que la paginación no duplique ni pierda elementos y que las solicitudes obsoletas no actualicen la UI.

## 8. Room, biblioteca y recuperación

- Room v8 y migraciones 1→8 presentes.
- DAOs observables, transacción de lotes, clave canónica de URL y recuperación de descargas al iniciar.
- La programación de WorkManager no es atómica con la transacción Room; probar crash entre persistencia y enqueue.
- La consulta de coincidencia canónica puede devolver el primer resultado sin orden explícito cuando hay duplicados heredados.
- Índice único en `normalizedUrl`; clave canónica con índice no único: probar inserciones simultáneas y conflictos.
- Verificar archivos borrados/movidos, SAF/MediaStore, permisos revocados, almacenamiento lleno, rename/delete fallidos y límites de lote.
- Probar historial y progreso al reproducir, reinicio del proceso, importación inicial concurrente y migraciones desde DB históricas.

No borrar registros o archivos válidos para “arreglar duplicados” sin política explícita y backup.

## 9. Cast, DLNA y servidor LAN

### Archivos revisados
- `DlnaCompatibilityTranscoder.kt`
- `DlnaDeviceDiscovery.kt`
- `DlnaTransportController.kt`
- `GoogleDlnaScreencastProvider.kt`
- `LanMediaServer.kt`
- `CastAndProxyTest.kt`

### Confirmado
- Descubrimiento SSDP/UPnP con MulticastLock y selección del servicio AVTransport.
- Parser XML con DOCTYPE deshabilitado, timeouts y validación de URLs de control HTTP con resolución a direcciones locales/site-local/link-local/loopback.
- Transporte SOAP con XML escapado, timeouts y cierre de conexión.
- Servidor LAN con token aleatorio de 24 bytes, límites de cabeceras, GET/HEAD/OPTIONS y soporte Range de un intervalo; valida que archivos estén bajo raíces locales de Plexoh.
- Proveedor gestiona rutas/sesiones Cast, descubrimiento DLNA, proxies y servidores locales; transcodificador serializa procesos FFmpeg con mutex.
- Tests inspeccionados verifican proxy HTTP/CORS/HLS y preservación de URL AVTransport entre múltiples servicios UPnP.

### Pendiente / riesgo
- Servidor escucha en `0.0.0.0`: probar alcance de red, token, parada inmediata, desconexión y limpieza de todos los recursos.
- `content://` con tamaño desconocido/no positivo no se transmite por el servidor actual; probar SAF y decidir copia temporal segura.
- La validación DNS y conexión podrían resolver hostname en momentos distintos; evaluar DNS rebinding y redirects adversos.
- Range solo admite un intervalo; probar rangos abiertos/sufijo, seek en TV, EOF y solicitudes malformadas.
- Probar formatos/códecs, pistas de audio, subtítulos, archivos fragmentados, falta de espacio, cancelación FFmpeg, archivos temporales y desconexiones simultáneas.
- Los tests no demuestran cast end-to-end ni compatibilidad con una TV real.

**Clasificación:** implementación presente y tests parciales; validación de hardware pendiente.

## 10. Karaoke, ONNX y modelos IA

### Archivos revisados
- `KaraokeQualityProfile.kt`
- `OnnxStemSeparatorEngine.kt`
- `MdxNetAudioProcessor.kt`
- `KaraokeStudioWorker.kt`
- `KaraokeWorkScheduler.kt`
- `KaraokeStudioViewModel.kt`
- `KaraokeBridgeModule.kt`
- tests de ONNX, worker y reanudación UI.

### Confirmado
- Perfiles FAST y HIGH_QUALITY seleccionables; geometría de modelo, FFT, hop y solapamiento difieren por perfil.
- FAST se recomienda para equipos de baja RAM o hasta 4 GiB detectados; el perfil seleccionado se guarda en SharedPreferences.
- El motor valida dimensiones de entrada/salida ONNX frente al perfil, registra datos de memoria/tiempo y estima ETA.
- Procesamiento por fragmentos, buffers reutilizables, tensor directo, solapamiento y comprobaciones de cancelación.
- Worker WorkManager con foreground notification, progreso, diagnóstico y limpieza de temporales en rutas inspeccionadas.
- El código evita fallback FFmpeg pesado tras OOM y reporta error cuando IA no produce un stem válido.
- Descarga HTTPS desde varias URLs espejo, con archivo temporal y validación de tamaño/renombrado.

### Riesgo prioritario: integridad del modelo
En los perfiles revisados no se observó SHA-256 fijado ni firma verificable por modelo. HTTPS protege el transporte, pero el mínimo de tamaño no demuestra autenticidad ni integridad del peso. Antes de cerrar este punto:
1. Obtener hashes de fuentes confiables y verificables por modelo.
2. Fijar hash por versión/archivo y validar antes de aceptar el modelo.
3. Documentar URL, revisión, licencia de código y licencia del peso por separado.
4. No asumir que un espejo alternativo conserva versión, hash, licencia o comportamiento.
5. Añadir tests de hash correcto/incorrecto, descarga truncada, archivo alterado y limpieza.

### Pruebas de calidad/rendimiento pendientes
- Probar ambos perfiles y todos los espejos con el mismo corpus; registrar duración, memoria Java/nativa, temperatura, artefactos, cortes, sincronía, calidad de instrumental y continuidad entre chunks.
- Validar audio corto/largo y distintas frecuencias de muestreo/canales.
- Probar cancelación durante descarga, STFT, inferencia, exportación y mux; no dejar WAV/temporales ni estado RUNNING colgado.
- Probar reinicio/muerte de proceso y reintento WorkManager; confirmar que el usuario puede relanzar claramente trabajos interrumpidos.
- El ETA de la fase ONNX no debe presentarse como ETA exacto de todo el pipeline de exportación.
- No cambiar el perfil por defecto sin comparación de calidad y estabilidad en el dispositivo del usuario.

**Criterios de aceptación derivados de pruebas previas del usuario:** preservar eliminación efectiva de voz; evitar golpes/ruido artificial intermitente, cortes bruscos y discontinuidad/desfase rítmico; no sacrificar calidad por velocidad sin comparación A/B. Los artefactos observados en una muestra de unos 20 segundos no deben generalizarse a todas las pistas.

## 11. Inicio y Ajustes: objetivos UX

Archivos revisados parcialmente: `HomeScreen.kt`, `HomeViewModel.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt`, `YouTubeHubSettingsStore.kt`.

- Inicio incluye YouTube Hub, Music Hub, favoritos de sitios, accesos a descargas, Sniffer, Shield, Cast, karaoke y un acordeón de herramientas.
- Ajustes usa una lista larga con secciones para librerías, cookies, Cast, navegador, Sniffer/descargas, recorte, apariencia y más.
- En los tramos inspeccionados, las secciones se renderizan en `LazyColumn`; no se confirmó búsqueda global ni que cada encabezado controle expansión. Verificar el archivo completo antes de declararlo ausente.
- No confundir favoritos de sitios con favoritos de herramientas.
- Objetivos solicitados por el usuario: buscador en Ajustes, grupos expandibles, menos pasos, accesos a herramientas favoritas, personalización/reordenamiento persistente de tarjetas de inicio y conservación de YouTube Hub/Music Hub.
- Renombrar “Herramientas de sistema” a “Herramientas” si aún está así; revisar redundancia de “Ajustes y Librerías” frente al engranaje.
- Diseño responsivo móvil/TV, uso con mando, accesibilidad, rotación y estado persistente tras reinicio.
- No eliminar funciones para simplificar la interfaz; reorganizar y ofrecer accesos rápidos.

## 12. Próximas etapas recomendadas

Orden sugerido de trabajo, sin alterar código hasta que se acuerden cambios:
1. **Completar auditoría de UI y navegación:** comprobar encabezados, acciones, persistencia, accesibilidad y diferencias Mobile/TV; hacer inventario de tarjetas y funciones.
2. **Integridad/procedencia de modelos ONNX:** fuentes oficiales, hashes, licencias, versiones y pruebas de descarga.
3. **Cast/DLNA:** tests de Range, content URIs, ciclo de vida, cierre de recursos y pruebas en TV.
4. **Karaoke:** batería de calidad por modelo/perfil, cancelación y mediciones en dispositivo real.
5. **Reproductores:** ciclo de vida, fondo/PiP, streams protegidos, RTMP/RTSP y coordinación de motores.
6. **Room/WorkManager:** migraciones históricas, crash consistency, duplicados y archivos externos.
7. **Descargas/Sniffer/Shield:** red adversa, reanudación, tokens/headers y rendimiento en equipo modesto.
8. **CI:** esperar resultado del HEAD actual, corregir causas reales y ejecutar validación consolidada tras agrupar cambios documentales.
9. **Auditoría final funcional:** checklist manual en Android físico y generación de APK de prueba; registrar dispositivo, versión, commit, pasos y resultado.

## 13. Historial documental

Documentos de seguimiento:
- [README.md](README.md)
- [docs/MAESTRO_PENDIENTES.md](docs/MAESTRO_PENDIENTES.md)
- [Auditoría.md](Auditoría.md) — contexto consolidado para futuras sesiones.

Enlaces:
- [Repositorio, rama Remejoras-Cambios](https://github.com/cdg3888/Plexoh-F2/tree/Remejoras-Cambios)
- [Maestro de pendientes](https://github.com/cdg3888/Plexoh-F2/blob/Remejoras-Cambios/docs/MAESTRO_PENDIENTES.md)
- [README](https://github.com/cdg3888/Plexoh-F2/blob/Remejoras-Cambios/README.md)
- [GitHub Actions](https://github.com/cdg3888/Plexoh-F2/actions)

**Límite de esta auditoría:** está basada en inspección estática de los archivos enumerados y resultados visibles de GitHub. No se afirma que se haya compilado localmente, ejecutado toda la suite, probado un televisor real o completado un plan de pruebas en dispositivo. Actualizar este documento cuando haya nuevas evidencias; no reemplazar hallazgos por suposiciones.


## Auditoría de interfaz, navegación y respaldo — 2026-12-22 (continuación)

### Inicio y personalización real observada

**Archivos revisados:** `HomeScreen.kt`, `HomeViewModel.kt`, `PlexohPreferences.kt`, `PlexohNavigation.kt`.

Confirmado:
- Inicio se desplaza como una columna vertical completa; en pantallas anchas (umbral observado 720 dp) distribuye contenido en columnas. Incluye entrada de URL/búsqueda, análisis del portapapeles, YouTube Hub, Music Hub, carrusel de reproducción/descargas, favoritos de sitios y acordeón de herramientas.
- Los ajustes `showClipboardCardOnHome`, `showShortcutsOnHome` y `themeAccent` se guardan mediante `SharedPreferences` y se exponen como `StateFlow`.
- Existe administración de favoritos de sitios web y posibilidad de mostrar/ocultar tarjeta de portapapeles y accesos de sitios.
- No encontré en las referencias inspeccionadas un modelo de orden de tarjetas, una lista de herramientas favoritas ni controles de arrastrar/reordenar tarjetas. Esto no significa que sea imposible en otro archivo no inspeccionado, pero no está conectado en los flujos de HomeViewModel revisados.
- El acordeón aparece con el título visible “Herramientas de Sistema”; el nombre solicitado es “Herramientas”. Es un ajuste de UX pendiente, no una corrección funcional urgente.
- La pantalla completa usa `verticalScroll(rememberScrollState())`; validar con teclado/TV y contenido largo para asegurar que el foco no se pierda y los controles inferiores sigan accesibles.

Pendiente:
- Preferencias persistentes de orden y visibilidad de tarjetas, y favoritos de herramientas diferenciados de favoritos web.
- Mantener los dos hubs, carrusel, portapapeles, captura, sitios favoritos, herramientas y todas las acciones actuales; permitir personalización sin ocultar accidentalmente funciones esenciales.
- Probar pantalla compacta, móvil en horizontal, TV con mando, escalado de fuente, foco de teclado, accesibilidad y vuelta a Inicio.
- Revisar que los estados de diálogos/sheets se restauren o se descarten coherentemente tras rotación/muerte de proceso. No persistir datos temporales sensibles innecesariamente.

### Ajustes: estructura y búsqueda

Confirmado:
- `SettingsScreen.kt` tiene más de 1.500 líneas y contiene secciones de Librerías Independientes, Cookies y Sesiones Web, Transmitir a TV, Navegador Web, Media Sniffer y Descargas, Recorte, Personalización de Inicio, Turbo/Captura, Seguridad/Respaldo y Diagnóstico.
- Las secciones están dispuestas en una `LazyColumn`, y los encabezados inspeccionados son filas visuales, no controles de expansión.
- El título visible de la pantalla es “Ajustes y Librerías”.
- La personalización de inicio actualmente ofrece acento de tema, tarjeta inteligente del portapapeles y accesos directos a sitios. No equivale a un editor completo del orden de tarjetas ni a favoritos de herramientas.
- No se encontró una búsqueda global de ajustes en el flujo inspeccionado.

Pendiente:
- Buscador que filtre por título, descripción y términos alternativos, con coincidencias resaltadas y botón para limpiar.
- Secciones plegables, preferiblemente con estado de expansión claro y foco accesible en TV; considerar recordar la última sección abierta sin bloquear el acceso.
- Renombrar el encabezado a “Ajustes” si se mantiene el acceso mediante engranaje, para evitar redundancia.
- No dividir ni mover secciones sin mapear primero todas las acciones y sus dependencias. No eliminar opciones para reducir el tamaño del archivo.
- Tests UI para búsqueda, expandir/colapsar, foco, persistencia de preferencias y accesos a cada función.

### Navegación y restauración

En `PlexohNavigation.kt`:
- Las pestañas superiores usan `popUpTo(startDestination)`, `saveState`, `launchSingleTop` y `restoreState`, lo cual está pensado para restaurar el estado de las pestañas.
- Hay estados `rememberSaveable` para el URI de karaoke seleccionado y el diálogo de formato, pero otros estados transitorios de overlays/reproductores usan `remember`. Evaluar individualmente qué se espera recuperar tras rotación o muerte de proceso; no es automáticamente un defecto.
- La navegación por ruta pendiente consume el destino después de navegar; probar rutas inválidas, rutas repetidas y apertura desde notificación/servicio.
- Se aplican bloqueos biométricos y reglas de PiP; probar volver de PiP, bloqueo de app y deep links sin filtrar contenido privado antes de autenticar.

### Respaldo JSON: riesgo funcional y privacidad

**Archivo inspeccionado:** `app/src/main/java/com/cdgapp/plexoh/data/backup/PlexohBackupManager.kt`.

Confirmado:
- Exporta versión 2 del JSON, ajustes, historial de búsqueda musical, allowlist/reglas Shield, favoritos, Ver Después y enlaces capturados.
- Las filas de Ver Después pueden incluir `headersJson`, que puede contener cookies, tokens o cabeceras de autorización de URLs protegidas.
- La importación usa `readText()` sin límite de bytes visible, acepta claves opcionales sin validar la versión declarada, importa sección por sección y hace upsert en múltiples DAOs.
- La importación no es una única transacción global: si una sección falla después de importar otras, el usuario podría quedar con un respaldo parcialmente aplicado.
- El flujo agrega/actualiza elementos y allowlist, pero no se observa en este método un modo de restauración exacta que elimine elementos que no estén en el archivo.

Riesgos y pruebas pendientes:
1. Tratar los archivos de respaldo como datos sensibles: advertir al usuario que pueden incluir cabeceras de autenticación; no registrar el JSON ni sus valores en logs.
2. Definir explícitamente si la exportación debe incluir headers sensibles, con opción de excluirlos o redactarlos; documentar las consecuencias para streams protegidos.
3. Limitar tamaño de archivo, número de entradas y longitud de strings antes de parsear para evitar consumo excesivo de memoria en móvil.
4. Validar versión del esquema y campos obligatorios, URL/protocolo y dominios de allowlist; ignorar de forma segura campos desconocidos y rechazar archivos incompatibles.
5. Probar JSON truncado, tipos incorrectos, entradas enormes, URLs malformadas, IDs duplicados y fallo de escritura/lectura.
6. Definir importación como merge o reemplazo; mostrar resumen y pedir confirmación antes de sobrescribir o incorporar grandes cantidades.
7. Añadir mecanismo de prevalidación y rollback/compensación si falla una sección; diseñar migraciones versionadas del respaldo.
8. Añadir pruebas unitarias e integración de exportar→importar, versión antigua/nueva, archivo corrupto, cabeceras sensibles y consistencia tras fallo.

**Clasificación:** respaldo presente y útil; integridad, límites de tamaño y privacidad de cabeceras necesitan pruebas y decisiones explícitas. No se ha demostrado explotación ni se declara una vulnerabilidad confirmada.

### Estado de pruebas de esta continuación

- Auditoría estática solamente; no se ejecutó la app ni tests en dispositivo durante esta pasada.
- Los tests existentes de Sniffer y Shield cubren algunos estados de ViewModel, pero no sustituyen pruebas UI de inicio/ajustes ni pruebas de respaldo JSON.
- Antes de cerrar esta área, añadir pruebas enfocadas y ejecutar CI sobre el commit final de documentación/código.


## Auditoría adicional: reproducción en segundo plano y reanudación de Karaoke — 2026-12-22

### YouTube Hub / Media3 PlaybackManager

**Archivos revisados:** `YouTubeHubPlaybackManager.kt`, `YouTubeHubPlaybackService.kt`, `MusicPlaybackController.kt`, `SmartPlayerStrategyTest.kt`.

Confirmado por lectura:
- El reproductor configura atributos de audio, manejo de desconexión de auriculares y wake mode de red.
- Hay recuperación acotada de errores de superficie/codec, fallos de red/timeout y HTTP 403, con reintentos limitados por URL, invalidación de caché/preload y resolución de stream fresco.
- Para fallos de decodificador intenta una variante AVC cuando está disponible; guarda posición de reproducción y restaura varios parámetros de audio/subtítulos/velocidad al reintentar.
- El servicio MediaSession cancela trabajo de artwork, cancela su scope y libera la sesión al destruirse; al quitar la tarea se detiene si el reproductor no está reproduciendo.
- `MusicPlaybackController.release()` cancela jobs de temporizador/resolución/precarga/métricas, cierra el proxy de cabeceras y cancela el scope.
- `SmartPlayerStrategyTest` verifica decisiones de motor y preferencia explícita, pero no prueba reproducción real ni el ciclo de vida del servicio.

Pendientes:
- Pruebas integradas para pantalla bloqueada, notificación, audio focus, llamada/auriculares desconectados, Wi-Fi↔datos, PiP, volver desde PiP, cambio rápido de vídeo, URLs firmadas caducadas y recuperación de HTTP 403.
- Confirmar que reintentos cancelados no reinicien un elemento anterior cuando el usuario ya cambió de vídeo; comprobar carreras entre red, codec y surface retry.
- Verificar que caché, preload, headers y recursos del player se liberen al cerrar reproducción o cambiar fuente, sin romper reproducción en segundo plano.
- En `YouTubeHubPlaybackService.loadArtworkBitmap`, el cuerpo HTTP se lee completo mediante `bytes()` antes de decodificar; no se observó límite de tamaño explícito en el tramo inspeccionado. Añadir límite de bytes/dimensiones y prueba con artwork enorme/corrupto para evitar consumo excesivo de memoria.
- Confirmar con reproducción real qué formatos maneja cada motor. La prueba de estrategia actualmente codifica RTMP/RTSP como Media3; el soporte efectivo debe comprobarse en dispositivo y no inferirse del selector.

### Karaoke Worker y scheduler

**Archivos y tests revisados:** `KaraokeStudioWorker.kt`, `KaraokeWorkScheduler.kt`, `KaraokeStudioWorkerAndSchedulerTest.kt`, `KaraokeUiResumptionTest.kt`.

Confirmado:
- El scheduler calcula nombre único normalizado por archivo/operación/formato, detecta trabajo activo, usa `ExistingWorkPolicy.KEEP` y espera la operación enqueue persistida antes de devolver.
- Tests Robolectric cubren no duplicar la misma tarea activa, permitir trabajos distintos, cancelación de FFmpeg y limpieza temporal, fallo sin reintento, indexación de salida y presentación de progreso/errores.
- La UI tiene tests de insignia de tareas, reanudación visual del progreso, cancelación y limpieza de trabajos fallidos.
- El worker registra etapa/progreso, notificación foreground, diagnóstico sanitizado y elimina temporales en rutas de cancelación/error.
- Si `runAttemptCount >= 1`, el worker devuelve fallo explicativo en lugar de relanzar automáticamente el procesamiento interrumpido; la intención es evitar repetir un trabajo pesado sin intervención.

Pendientes:
- Probar muerte real del proceso/SO y comportamiento de WorkManager tras reinicio, no solo la cancelación simulada en Robolectric.
- Existe una posible carrera entre la consulta de trabajo activo y el enqueue único: si otro caller encola el mismo trabajo en ese intervalo, `KEEP` podría conservar el trabajo ajeno mientras el método devuelve el ID del request recién creado. No está confirmado como fallo reproducido; crear test concurrente y, si ocurre, devolver el ID real persistido.
- Verificar que la UI permite relanzar claramente trabajos fallidos/interrumpidos y que no interpreta un FAILED anterior como trabajo activo.
- Probar almacenamiento lleno, error de publicación/indexación, permisos SAF revocados y salida ya existente.
- Las pruebas de worker cubren varios casos valiosos, pero no prueban la calidad acústica, consumo de memoria/temperatura ni la ejecución del modelo en dispositivo físico.

**Estado:** lógica de recuperación y pruebas de worker/UI más maduras que lo que acredita una simple inspección estática; faltan pruebas de ciclo de vida real, concurrencia y hardware.



## Auditoría adicional: persistencia Room, migraciones y DAOs — 2026-12-22

### Alcance revisado

**Archivos:** `PlexohDatabase.kt`, `Entities.kt`, `Daos.kt`, `HeaderJsonCodec.kt`, `DatabaseModule.kt` y `PlexohDatabaseMigrationTest.kt`. Inspección estática; no se ejecutó el conjunto de pruebas durante esta pasada.

### Confirmado por lectura

- Room está en versión 8 y registra una cadena explícita de migraciones 1→2→3→4→5→6→7→8 en el módulo Hilt. El test de migración crea una base v1 con filas de descarga/lote y comprueba que sobreviven datos básicos, que Room abre la base migrada y que varias tablas nuevas aceptan consultas/escrituras.
- La migración 7→8 agrega `canonicalMediaKey` e índices para descargas y enlaces capturados, pero no calcula ni rellena la clave para las filas históricas. El repositorio tiene una ruta de compatibilidad que vuelve a inspeccionar filas antiguas, lo que ayuda a conservar deduplicación, aunque puede costar más que una búsqueda indexada.
- `YouTubeHistoryDao.observeRecentHistory()` devuelve las 60 entradas más recientes, pero el DAO no expone una política de retención ni una eliminación automática de entradas antiguas. El límite de consulta no limita el crecimiento físico de `youtube_history`.
- `CapturedLinkDao.insertIgnore()` usa `OnConflictStrategy.IGNORE` con un índice único en `normalizedUrl`. Una captura repetida puede no actualizar la fecha, el origen ni los metadatos de una fila existente. Confirmar si se busca deduplicar sin cambios o refrescar la información; no se considera un fallo sin conocer la intención funcional.
- `CapturedLinkDao.findByUrlOrCanonicalKey()` usa `LIMIT 1` sin orden explícito. Si hay datos históricos con varias filas que coincidan por URL/clave canónica, la fila elegida no está definida por una regla de prioridad visible en esa consulta.
- Los estados de descargas, lotes, capturas y análisis se guardan como texto; las entidades comentan los valores esperados, pero el esquema no impone restricciones SQL para evitar estados desconocidos. Validar transiciones y normalización en las capas que escriben los estados.
- `HeaderJsonCodec.decode()` devuelve un mapa vacío ante JSON inválido y descarta claves/valores vacíos; es tolerante a corrupción, pero no diferencia “sin cabeceras” de “cabeceras corruptas”. Las cabeceras pueden contener cookies o tokens, por lo que su almacenamiento/exportación debe seguir tratado como dato sensible.
- `BrowserTabDao.replaceTabs()` sí agrupa borrado y reemplazo bajo `@Transaction`, un patrón positivo que conviene mantener.

### Pendientes y pruebas recomendadas

1. Añadir tests DAO para recaptura de la misma URL: comprobar el comportamiento elegido para `capturedAtMillis`, `source`, título, miniatura, estado y análisis ya existente.
2. Probar duplicados por clave canónica con URLs distintas y datos antiguos sin clave; definir prioridad determinista para las coincidencias múltiples y medir el coste del fallback en bibliotecas grandes.
3. Decidir una política de retención del historial (límite por antigüedad o cantidad) y probar que no elimina entradas activas ni rompe la reanudación de reproducción.
4. Ampliar migraciones con filas representativas en cada tabla, índices/constraints y casos con datos preexistentes duplicados; probar además rollback/recuperación ante fallo de migración. El test actual acredita el camino v1→v8 con datos semilla limitados, no todos los estados históricos posibles.
5. Auditar los llamadores de `deleteById(s)`, `clearAll()` y actualizaciones de estado para confirmar que archivos físicos, trabajos WorkManager y filas Room se mantienen sincronizados tras borrado, cancelación, fallo o cierre inesperado.
6. Añadir tests de estados inválidos y transición de estados, entradas vacías para listas `IN (:ids)`/`IN (:urls)`, JSON de cabeceras corrupto y recuperación tras escritura interrumpida.
7. Considerar rellenar claves canónicas históricas en una migración controlada solo si la función de normalización puede ejecutarse de forma segura dentro de la migración; si no, mantener el fallback y medirlo antes de cambiar la estrategia.

**Clasificación:** esquema y migraciones están implementados y existe un test de migración v1→v8. Retención, conflictos/deduplicación y consistencia Room↔archivos↔WorkManager necesitan pruebas adicionales. No se ha demostrado pérdida de datos ni corrupción reproducible.



## Auditoría adicional: paginación YouTube Hub y persistencia de ajustes — 2026-12-22

### Archivos revisados

`ShortsViewModel.kt`, `YouTubeHubSettingsStore.kt` y `ShortsPaginationPolicyTest.kt`. Lectura estática, sin ejecución de feeds reales ni pruebas en dispositivo.

### Confirmado por lectura

- El ViewModel usa contadores de generación y cancela trabajos de carga anterior al cambiar categoría/búsqueda/canal; la paginación evita iniciar otra carga si `isLoadingMore` está activo y verifica categoría/canal/token antes de aplicar resultados. Son protecciones positivas contra resultados obsoletos.
- Los tests de `ShortsPaginationPolicy` cubren cálculo de offsets, páginas de 15 elementos, límites negativos, deduplicación por ID de YouTube entre URLs equivalentes y merge de proveedor primario/fallback. No equivalen a probar toda la integración del ViewModel ni respuestas reales de proveedores.
- En `loadNextPage()`, la deduplicación aplicada al agregar la página compara `sourceUrl` exacta contra las URLs ya presentes. URLs diferentes del mismo vídeo (por ejemplo, `/shorts/ID`, `watch?v=ID` o `youtu.be/ID`) podrían entrar duplicadas entre páginas si el proveedor cambia la forma de URL; existe una política canónica en otro nivel, pero no se usa en esta concatenación concreta.
- La paginación conserva `page.nextPageToken` sin una comprobación visible en ese bloque de que el token nuevo sea distinto del consumido. Si un proveedor devuelve repetidamente el mismo token, puede repetirse el intento al volver a alcanzar el umbral de carga. No se ha reproducido; añadir test con token repetido/página vacía y una protección contra ciclos.
- Si una página falla, se presenta un mensaje y el token anterior permanece disponible para permitir reintento. Verificar que el usuario puede volver a dispararlo de forma accesible y que un error no deja el indicador de carga atascado.
- Los ajustes de YouTube Hub guardan canales seguidos y sugerencias personalizadas como JSON dentro de DataStore; las listas tienen límites de 40 canales y 20 sugerencias al modificarse. Si el JSON guardado está malformado, los decodificadores retornan lista vacía; una modificación posterior puede sobrescribir el valor corrupto con una lista nueva sin una recuperación explícita. Añadir pruebas de corrupción y decidir si se registra diagnóstico o se conserva una copia recuperable.
- La lectura de ajustes en el ViewModel registra error con `catch`, actualiza el mensaje de UI, pero un Flow que falla y termina puede no emitir ajustes iniciales; revisar recuperación/recolección y asegurar que el hub no queda indefinidamente en estado inicial si DataStore lanza una excepción real.

### Pendientes

1. Aplicar deduplicación por ID/clave canónica también al fusionar páginas del ViewModel, preservando la primera aparición y sus metadatos, y añadir test de páginas con URLs equivalentes.
2. Probar tokens nulos, repetidos, ciclos A→B→A, página vacía con token nuevo, página vacía con token igual, error de red, reintento y cambio de categoría durante la petición.
3. Test de carrera: cargar página A y cambiar rápido a B; asegurar que A no modifica elementos/token ni dispara precarga en B.
4. Probar feed real de canal, Shorts, búsqueda y fallback de proveedores, incluyendo respuestas parciales, enlaces duplicados y tokens caducados.
5. Añadir tests de JSON DataStore corrupto para canales/sugerencias y estrategia de diagnóstico/recuperación que no borre silenciosamente preferencias válidas.
6. Verificar el estado UI tras excepción de DataStore, incluido `settingsLoaded`, carga inicial, preferencias por defecto y recuperación tras reiniciar.
7. Validar en dispositivo sesiones largas, memoria de listas/resoluciones, scroll al cargar páginas, cambios de pestaña y conexión inestable.

**Clasificación:** existen guardas de concurrencia y tests unitarios útiles de política de paginación; la integración con proveedores, tokens repetidos, deduplicación entre páginas y recuperación de preferencias requieren cobertura adicional. No se declara un fallo reproducido.


## Auditoría adicional: WebView, superficie de entrada, cookies y diagnósticos — 2026-12-22

### Alcance y método

Lectura estática de `AndroidManifest.xml`, `PlexohWebView.kt`, `ShareDownloadActivity.kt`, `CaptureQueueRepository.kt`, `PlexohCookieManager.kt`, `DiagnosticLogger.kt`, `GitHubIssueReporter.kt` y `file_paths.xml`. No se ejecutó análisis dinámico ni pruebas de seguridad en un dispositivo; los puntos siguientes son configuraciones y escenarios a verificar, no vulnerabilidades explotadas.

### WebView y navegación

- La WebView necesita JavaScript para sus funciones de detección/escudo y expone `PlexohShieldBridge` mediante `addJavascriptInterface`. La interfaz tiene múltiples métodos `@JavascriptInterface`, incluidos callbacks de captura de medios y transferencia de blobs. La exposición está ligada al contenido cargado en esa WebView; por ello, la validación de navegación, la política de orígenes y la limitación de los datos que acepta cada método son críticas.
- `mixedContentMode` se configura como `MIXED_CONTENT_COMPATIBILITY_MODE` y el manifest tiene `usesCleartextTraffic=true`. Esto permite compatibilidad con sitios/contenido HTTP, pero reduce la protección frente a contenido inseguro. Revisar si puede aplicarse una excepción acotada a destinos que lo necesiten, sin romper reproducción o descargas legítimas.
- La navegación principal trata HTTP/HTTPS, bloquea/redirige según reglas y envía esquemas externos a un Intent cuando la política del sitio lo permite. Probar `intent://`, esquemas desconocidos, URLs con credenciales, host Unicode/punycode, puertos no estándar, redirects HTTP→HTTPS/HTTPS→HTTP y URLs malformadas. No asumir que el escudo de red bloquea todo el tráfico del sistema: opera sobre las capas implementadas por la app.
- La transferencia de blob tiene un límite de 96.000.000 caracteres Base64 (documentado en el código como 70 MB). El contenido se acumula en un `StringBuilder` y luego se pasa como cadena completa; Base64 y copias intermedias aumentan mucho el pico de memoria. En dispositivos de memoria limitada, probar blobs grandes, chunks simultáneos, cancelación, ID duplicado, datos corruptos y limpieza al destruir/navegar fuera. Considerar límite total de memoria/transferencias simultáneas y escritura incremental a archivo.
- La interfaz de JavaScript recibe URLs, nombres, MIME y metadatos desde contenido web. Verificar sanitización de nombre de archivo y MIME en el punto final de escritura, así como que los callbacks no acepten arbitrariamente rutas o datos fuera del directorio permitido.
- La configuración de cookies habilita cookies generales y modifica cookies de terceros según las preferencias del escudo. Debe probarse el comportamiento real por sitio, especialmente allowlist, modo incógnito, cierre de pestaña y cambio de preferencias durante una navegación.

### Actividades exportadas y enlaces compartidos

- `ShareCaptureActivity` y `ShareDownloadActivity` están exportadas para aceptar `ACTION_SEND`/`PROCESS_TEXT` de tipo `text/plain`, lo cual es necesario para el flujo de compartir. La entrada es externa y no confiable: probar texto enorme, varias URLs, URL con credenciales, esquema no HTTP, intent vacío, extras contradictorios, doble entrega y `onNewIntent` durante análisis/descarga.
- `ShareDownloadActivity.onNewIntent()` llama a `recreate()`. Verificar que el segundo enlace compartido no deja una tarea anterior activa, no duplica una descarga y no pierde la acción del usuario.
- La cola de captura y el extractor deben revalidar el enlace después de normalizar/seguir redirecciones; validar también que el destino final no cambia a un esquema no permitido y que los fallos de extracción terminan en un estado recuperable.

### FileProvider y archivos

- El provider no está exportado y requiere permisos URI, lo cual es positivo. Sin embargo, `file_paths.xml` declara `external-path path="Download/"`, `external-files-path path="." ` y `files-path path="." `; los dos últimos abarcan raíces amplias. Revisar todos los puntos que generan URI para compartir/instalar/exportar y limitar los paths al mínimo necesario, para reducir el impacto de un URI concedido incorrectamente.
- El manifest declara `REQUEST_INSTALL_PACKAGES` y permisos de almacenamiento antiguos con límites de SDK. Verificar que la solicitud de instalación solo se inicia tras acción explícita, que el APK se valida antes de abrir el instalador y que los permisos en Android moderno no se confunden con acceso general a archivos.

### Cookies y credenciales

- `PlexohCookieManager` combina cookies de WebView con cookies importadas para crear archivos temporales de Netscape destinados a yt-dlp. Las cookies de sesión son credenciales: probar que se filtran solo al dominio/subdominio previsto, que no se reutilizan por error entre plataformas, que el archivo temporal se borra en éxito, error y cancelación, y que los archivos importados están validados y limitados en tamaño.
- Revisar el cálculo de dominio raíz, cookies con prefijos `__Host-`/`__Secure-`, cookies con mismo nombre en dominios distintos, expiración y entradas con tabuladores/saltos de línea. La fusión por nombre puede perder cookies homónimas legítimas de dominios diferentes; verificar casos reales antes de cambiar la política.
- Probar importación de archivo enorme, archivo inválido, múltiples archivos con algunos errores y revocación de permisos SAF. Definir si la importación parcial se informa de forma clara y si la sesión anterior permanece intacta ante fallo.

### Diagnósticos y reporte remoto

- `DiagnosticLogger` guarda logs en `filesDir`, mantiene el buffer de log acotado a 256.000 caracteres, limita el archivo a 512.000 bytes y conserva hasta 25 informes pendientes. Esto proporciona límites de retención útiles.
- Los informes guardan mensaje, stack trace, ubicación exacta y resumen del dispositivo. Los mensajes de excepción o trazas pueden incluir URLs, tokens u otros datos del contexto; aplicar redacción antes de exportar/compartir y mostrar al usuario qué se enviará.
- `GitHubIssueReporter` publica el stack trace y datos del dispositivo en una incidencia de GitHub usando un token recibido como argumento. Confirmar que el envío solo ocurre tras consentimiento explícito, que el token nunca se escribe en logs/backup/URL, que se maneja HTTP 401/403/429 sin filtrar el cuerpo de respuesta con datos innecesarios y que el repositorio destino se valida como `owner/repo` antes de construir la URL.
- La exportación de diagnóstico escribe al URI que entrega el llamador y el logger tolera JSON de incidencias corrupto devolviendo una lista vacía. Probar fallo de disco, escritura interrumpida, concurrencia entre limpiar/guardar, reinicio durante flush y recuperación de informes.

### Pendientes de validación

1. Añadir tests unitarios/instrumentados para validación de URL y esquemas, entradas externas de share sheet, intent duplicado y redirecciones.
2. Probar la WebView con Safe Browsing, SSL inválido, renderer muerto, navegación entre sitios, contenido mixto, allowlist y JavaScript bridge; comprobar explícitamente que errores TLS no se ignoran y que datos no confiables no alcanzan operaciones privilegiadas.
3. Reducir/medir el pico de memoria de blobs; probar el límite de 70 MB en dispositivo de 4 GB y varias transferencias simultáneas.
4. Auditar todos los emisores de URI de FileProvider y restringir `file_paths.xml` a subdirectorios concretos si es compatible.
5. Tests de cookies por dominio, expiración, importación corrupta/grande, cancelación y limpieza temporal; nunca incluir valores de cookies en logs.
6. Añadir redacción/confirmación visible para exportar diagnósticos y crear incidencias remotas; testear errores GitHub API y token inválido.
7. Revisar la necesidad de `usesCleartextTraffic=true` y `MIXED_CONTENT_COMPATIBILITY_MODE` por separado, con pruebas de compatibilidad antes de endurecerlos.

**Clasificación:** funciones de navegación, compartición, cookies y diagnóstico están implementadas; quedan pruebas de seguridad, límites de recursos y consentimiento/redacción. No se ha confirmado una explotación ni se recomienda cambiar estas opciones sin pruebas de compatibilidad.

## Auditoría adicional: configuración de build, CI y publicación — 2026-12-22

### Confirmado en configuración

- Módulos Android `:app` y `:karaoke-studio`; AGP 8.7.2, Kotlin 2.0.21, KSP 2.0.21-1.0.27, Java/JVM 17, compileSdk/targetSdk 35 y minSdk 24. Hay flavors `mobile` y `tv`, con sufijo de aplicación para TV, y splits ABI sin APK universal. Deben verificarse todos los artefactos esperados y el dispositivo destino antes de declarar cobertura de distribución completa.
- Release activa R8/minificación y resource shrinking; reglas ProGuard conservan paquetes amplios de LibVLC, NewPipe, Media3 y datos de Plexoh. Esto reduce el riesgo de reflexión rota pero puede limitar el beneficio de shrinking; medir tamaño y probar flujos críticos en Release.
- `lint.checkReleaseBuilds = false`, Detekt `ignoreFailures = true` y ktlint `ignoreFailures = true`: esos análisis no son actualmente puertas bloqueantes en esta configuración. Debe quedar explícito en CI qué tareas son informativas y cuáles bloquean la publicación.
- El workflow manual “Validación completa sin publicar” corre pruebas Mobile/TV, lint Mobile/TV y ensamblado Debug Mobile/TV; la compilación Release móvil firmada es condicional a secretos. El workflow de publicación se dispara en `main` o manualmente, ejecuta pruebas unitarias y compila Release Mobile/TV, genera checksums y publica un GitHub Release.
- El workflow de publicación verifica el APK con `apksigner` si encuentra la herramienta, pero no falla explícitamente si no la encuentra; el workflow manual sí falla si no puede localizar `apksigner`. Alinear ambas políticas para que un release nunca se publique sin verificación de firma.
- La versión se deriva de `plexohVersionName` y `versionCode` semántico. El valor por defecto de `plexohGithubRepo` es `cdg3888/Plexoh-Update`; es una configuración actual de destino de actualizaciones, no una decisión sobre el repositorio definitivo de distribución. Validar el valor efectivo de la propiedad en cada workflow y no asumir que el repo de código y el de Releases son el mismo.
- Los workflows usan acciones referenciadas por tags mayores (por ejemplo `actions/checkout@v4`, `setup-java@v5`, `upload-artifact@v4`). Considerar pinning a SHA completo como endurecimiento de supply chain y revisar permisos mínimos por workflow.

### Pendientes CI/release

1. Ejecutar el workflow completo sobre el HEAD final y guardar el resultado real; no inferir éxito de un run queued, cancelled o de documentación actualizada.
2. Hacer que firma/verificación sea obligatoria también en publicación, comprobar todos los APKs y generar/validar SHA-256 después de la firma.
3. Decidir qué reglas de lint/Detekt/ktlint deben bloquear Release y configurar puertas gradualmente sin ignorar fallos silenciosamente.
4. Verificar matriz de ABI/flavors, APK esperado por arquitectura, instalación/actualización sobre versión anterior, firma constante y actualización sin pérdida de datos.
5. Confirmar que el valor de repositorio de actualización se pasa deliberadamente desde CI; no fijar todavía el repositorio definitivo de distribución.
6. Revisar licencias y avisos de dependencias directas/transitivas y de modelos ONNX, por separado; conservar inventario de versiones y procedimiento de actualización.
7. Evaluar reproducibilidad de builds, artefactos, checksums, permisos de publicación y protección contra ejecución de workflow manual sobre una referencia incorrecta.

**Clasificación:** configuración de build y workflows existe; no se declara que la CI esté verde ni que un APK Release haya sido instalado/probado a partir de esta inspección.


## Auditoría adicional: actualización de APK, normalización de URLs, caché y letras — 2026-12-22

### Actualizador de APK

- `GitHubAppUpdateManager` consulta la última release, valida el formato de versión y limita el esquema de descarga a HTTPS y el host inicial permitido a `github.com`. La selección del asset intenta primero flavor+ABI, luego ABI y finalmente fallback a flavor/cualquier APK.
- La lista interna `SUPPORTED_ABIS` contiene solo `arm64-v8a`, mientras el build genera splits para `armeabi-v7a`, `arm64-v8a`, `x86` y `x86_64` (salvo propiedad de CI que reduce ABI). Esto puede hacer que el actualizador rechace dispositivos no arm64 aunque exista APK para su ABI. Confirmar la intención y alinear el selector con artefactos reales.
- El SHA-256 del asset se verifica solo cuando el metadato `digest` está presente. Si no hay digest, se valida que el archivo no esté vacío y que pueda abrirse como ZIP con `AndroidManifest.xml`, pero eso no autentica criptográficamente el contenido. Definir comportamiento para digest ausente: preferir fallar o descargar checksum independiente autenticado; no aceptar silenciosamente una actualización no verificable.
- La descarga copia el cuerpo a un archivo temporal sin límite explícito de bytes descargados; la comprobación de espacio usa tamaño publicado cuando está disponible, pero no limita el stream real. Añadir límite de tamaño y comparar tamaño final con `assetSizeBytes` si está informado.
- La APK descargada se valida por estructura y hash opcional antes de renombrarse y abrir el instalador. El sistema Android verifica la firma al instalar; añadir pruebas de APK truncada, checksum erróneo/ausente, tamaño desviado, falta de espacio, interrupción, cancelación, redirects y actualización sobre instalación existente.
- El fallback de API 403/429 lee la página web de Releases para inferir versión desde la URL final, pero no dispone de asset/checksum en ese camino; comprobar que la UI solo ofrece abrir la página y nunca lo trata como APK descargable.

### Normalizador de URLs

- `SocialUrlNormalizer` normaliza hosts sociales, elimina parámetros de tracking y calcula claves canónicas para varias plataformas. Tiene tests específicos de normalización/deduplicación en el proyecto.
- Añadir pruebas de entradas adversarias: credenciales en autoridad, host que solo contiene el nombre de marca como subcadena, puerto, IDN/punycode, escapes dobles, URLs con fragmentos, parámetros repetidos y redirect que cruza a dominio no previsto. La normalización no debe considerarse validación de seguridad por sí sola: cada consumidor debe validar esquema/host según la operación.
- Confirmar que quitar parámetros nunca elimina parámetros funcionales para descargas firmadas o selección de variante; mantener separación entre URL de navegación, URL para deduplicación y URL de reproducción/descarga.

### Caché y proxy de cabeceras

- Revisar `PlexohMediaCache` y `LocalStreamHeaderProxy` en el contexto de enlaces firmados, cookies y streams segmentados. La proxy filtra cookies/autorización según origen raíz y reescribe listas HLS; esto es una frontera sensible de datos.
- Pendiente medir límite real de caché, eviction/limpieza, concurrencia y recuperación de archivos parciales; comprobar que los tokens de URL no se registran y que cerrar reproducción elimina sockets/servidores y callbacks.
- En HLS, probar listas muy grandes, URLs relativas/absolutas, segmentos cifrados/keys, redirects, variantes de audio, rango HTTP, timeout y cancelación; la reescritura debe preservar rutas y evitar que cabeceras privadas se envíen a un origen distinto.

### Letras sincronizadas

- `LrclibLyricsRepository` consulta un endpoint HTTPS, toma el primer resultado con `syncedLyrics`, parsea timestamps LRC y devuelve lista vacía ante excepciones. Es tolerante a fallos, pero no distingue “sin letra” de “servicio/red/JSON fallido”.
- El parser admite timestamps con centésimas o milésimas, pero no se observó en el regex una forma con coma decimal ni timestamp de minutos de más de dos dígitos. Añadir tests para formato real, líneas múltiples con timestamp, letras vacías, offsets, tags de metadata, JSON enorme y timestamps fuera de duración.
- Añadir timeout explícito de operación si el cliente compartido no lo garantiza, límite de tamaño de respuesta y cancelación cooperativa. Probar que errores no interrumpen reproducción y que una respuesta lenta para canción anterior no pisa la canción actual.

### Pendientes de cierre

1. Corregir/validar la matriz de ABI del actualizador y probar actualización en cada arquitectura soportada.
2. Definir política estricta de checksum ausente y límite de bytes/tamaño final del APK; probar corrupción e interrupción.
3. Añadir pruebas de normalizador con URLs adversarias y verificar validación independiente en cada consumidor.
4. Pruebas de caché/proxy con cookies, Authorization, URLs firmadas, HLS complejo, eviction, cierre y concurrencia.
5. Pruebas del parser de letras, límites de respuesta, errores de servicio y carreras al cambiar de canción.

**Clasificación:** el actualizador ya valida HTTPS/host, versión y estructura APK, y comprueba SHA-256 si está disponible. La selección de ABI y el comportamiento cuando falta digest requieren una decisión/prueba; no se ha probado una actualización completa en dispositivo durante esta auditoría.


## Auditoría adicional: cola de captura, recorte y gestión de caché — 2026-12-22

### Cola de captura: hallazgo prioritario

- `CaptureQueueRepository.enqueueSelectedForDownload()` obtiene las filas seleccionadas, encola una descarga individual o un lote, marca como `QUEUED` las filas del snapshot y en la ruta de lote devuelve `result.newQueuedCount`, que puede ser menor que el número de filas del snapshot si algunas ya existían o no se encolaron.
- **Hallazgo confirmado por flujo de código:** `CaptureQueueViewModel.smartBatchDownloadAll()` llama a `enqueueSelectedForDownload()`, recibe `queuedCount`, pero después ejecuta `removeIds(allIds)` con todos los IDs pendientes, sin usar `queuedCount` para decidir qué borrar. Si el encolado devuelve cero/parcial o falla de forma recuperable sin lanzar excepción, la UI puede eliminar de la Cola de Captura enlaces que no quedaron en la cola de descargas. No se ha reproducido con un test; es una inconsistencia clara del flujo y prioridad alta para corregir/testear.
- La misma operación presenta mensaje de éxito usando el conteo devuelto, pero el texto afirma que la cola se limpió; necesita reflejar qué filas se encolaron realmente. Debe eliminarse solo el conjunto confirmado por resultado o usarse una operación transaccional que retorne IDs aceptados/rechazados.
- En `captureFromText()`, se procesa cada URL individualmente y hay deduplicación local/canónica, además de comprobación contra Biblioteca y cola. Revisar carrera entre dos capturas simultáneas: consulta previa y `insertIgnore` reducen duplicados, pero confirmar cómo se reporta conflicto por clave canónica cuando la URL normalizada difiere.
- El análisis automático limita concurrencia con un semáforo de 2, usa timeout de 35 s y limita intentos en memoria. El mapa de intentos no persiste entre procesos; tras reinicio se vuelven a programar enlaces `PENDING/FAILED/ANALYZING` y el presupuesto de intentos comienza de nuevo. Probar fallos repetidos, cancelación y recuperación sin bucles de análisis.
- `findCapturedLegacyMatch()` escanea el snapshot completo al no encontrar coincidencia directa. Es una ruta de compatibilidad razonable, pero puede encarecer la captura con colas grandes; medir y considerar backfill de claves canónicas si los datos lo justifican.

### Recorte de audio/vídeo

- `MediaTrimmerEngine` admite FFmpeg y Media3 con cadena de fallback configurable; maneja cancelación diferenciada, elimina el temporal del motor que falla, reporta progreso y confirma el resultado a través de `LibraryRepository.commitTrimmedMedia()`. El archivo temporal de entrada y salida se limpian en `finally`.
- Pendiente probar límites de start/end, clip de duración mínima, entrada SAF revocada, archivo corrupto, espacio insuficiente, cancelación durante FFmpeg/Transformer y durante commit, y que un fallo del commit no sustituya ni borre el original cuando `replaceOriginal` está activado.
- Validar preservación de orientación/rotación, timestamps, pistas de audio múltiples, subtítulos, VFR, códecs no soportados, contenedor/extension, sincronía y calidad. Probar recorte de audio-only y extracción de audio de vídeo en ambos motores y comprobar el fallback real en el teléfono.
- Confirmar que los argumentos FFmpeg se pasan de forma segura y que los nombres/extensiones de salida se normalizan; revisar espacio temporal y recuperación de temporales huérfanos tras cierre forzado.

### Caché y herramientas de medios

- `PlexohMediaCache` usa `SimpleCache` con LRU y configura el máximo al inicializarse usando el valor de preferencias actual, acotado entre 64 y 1024 MiB. Si el usuario cambia ese ajuste durante la sesión, la instancia ya creada puede seguir usando el límite anterior hasta reiniciar/recrear caché; confirmar UX y documentar el comportamiento.
- `getCacheUsageBytes()` suma caché Media3, Coil y NewPipe. `clearAllCache()` elimina recursos de SimpleCache y borra carpetas Coil/NewPipe; probar que no se ejecute mientras lectores activos estén usando los archivos, que la base de índice siga coherente y que errores parciales se informen al usuario.
- El prefetch acepta HTTP y HTTPS y solicita un máximo predeterminado de 450.000 bytes. Confirmar que se cancela al cambiar de vídeo, que la clave de caché respeta headers/URLs firmadas y que no se sirve contenido privado equivocado entre sesiones.
- `MediaMimeResolver` realiza HEAD y luego GET con Range de 0–1023, sigue redirects y utiliza timeouts de conexión/lectura. Probar hosts lentos, redirect cross-protocol, respuestas 200 a Range, MIME incorrecto, HTML con extensión multimedia, 401/403 y URLs HLS/DASH con tokens. La inferencia por extensión es una heurística, no confirmación del formato.
- `StreamManifestEstimator` estima duración/tamaño a partir de EXTINF/BANDWIDTH o duration/bandwidth del MPD. Son estimaciones y pueden sobreestimar al usar el ancho de banda máximo; probar overflow con valores extremos, playlists master sin segmentos, live HLS sin duración total, MPD dinámico y atributos XML con variaciones de formato.

### Pendientes priorizados

1. **P1 — Smart Batch:** cambiar el contrato para que el repositorio devuelva IDs aceptados/rechazados y eliminar únicamente elementos confirmados; añadir tests para retorno 0, parcial, excepción y duplicados.
2. Probar coherencia de estados Room y biblioteca tras encolado parcial, reinicio y fallo de escritura; asegurar que la cola de captura no pierde enlaces.
3. Añadir tests del recortador para límites de tiempo, reemplazo del original, commit fallido, cancelación y temporales huérfanos.
4. Probar cambio dinámico de límite de caché y limpieza con reproducción activa; comprobar errores y recuperación de SimpleCache.
5. Probar MIME/probes y manifest estimator con respuestas reales adversarias, timeouts y formatos HLS/DASH dinámicos.
6. Medir coste de fallback de búsqueda legacy en la cola de captura con miles de elementos.

**Clasificación:** existe implementación de captura, análisis, recorte con fallback y caché LRU. El flujo Smart Batch contiene un riesgo concreto de eliminar todos los pendientes aunque el número encolado sea menor; requiere corrección y test específico. Los demás puntos son cobertura pendiente, no fallos reproducidos.


## Auditoría adicional: ciclo de vida de aplicación, audio FX y experiencia adaptativa — 2026-12-22

### Inicio de aplicación y tareas de fondo

- `PlexohApplication.onCreate()` inicializa yt-dlp/FFmpeg, toca Shield para cargar configuración, programa comprobaciones de actualizaciones y lanza `warmUpYouTubeHubAsync()`. Esta última espera 300 ms, calienta caché y preloader, consulta la categoría inicial y puede resolver/precachear el primer stream aun antes de que el usuario abra YouTube Hub.
- Esto mejora el arranque percibido, pero puede generar tráfico de red, uso de CPU/RAM y acceso a servicios externos durante el inicio. Validar si debe respetar una preferencia de precarga/ahorro de datos, red no medida, modo de bajo consumo y la opción de no usar YouTube Hub; medir el coste en un dispositivo de 4 GB.
- La inicialización de yt-dlp/FFmpeg se envuelve en `runCatching`; si falla, el error no se propaga en ese punto. Verificar que el estado del motor lo registra claramente y que la UI no presenta funciones disponibles cuando la inicialización no se completó.
- Coil configura caché de memoria al 20% del heap y caché de disco de 100 MiB, y el caché de Media3 se inicializa por separado. Medir suma de cachés, picos de decodificación de miniaturas y presión de memoria en uso simultáneo de player, WebView, LibVLC y karaoke.

### MainActivity, navegación y PiP

- `MainActivity` gestiona solicitudes de navegación por un extra de Intent, PiP y callbacks de foreground/background. Los extras de ruta son texto externo si cualquier componente los puede enviar; verificar que la actividad exportada solo acepta rutas conocidas y que no salta controles de autenticación o estado.
- PiP se configura según `PlexohActivityCoordinator`; la lógica debe probarse en Android 10 y Android 12+ por diferencias de auto-enter. Pendiente probar rotación, multiwindow, entrada/salida de PiP, navegación a otra pantalla, notificaciones y privacidad del contenido al pasar a segundo plano.
- El toast de actualización pendiente se limpia de preferencias después de consultarse. Probar muerte del proceso entre lectura y escritura y comprobar que no se pierde notificación legítima ni se repite indefinidamente.

### Coordinación de reproducción y ecualizador

- `PlaybackCoordinationBus` coordina callbacks de música, YouTube y screencast; registra un único conjunto de handlers por categoría y usa token de propietario para retirar el transporte YouTube. Validar alta/baja repetida de ViewModels, rotación, navegación rápida y cierre de player para que no queden callbacks a objetos destruidos ni el inicio de un reproductor deje al otro sonando.
- `PlexohAudioEffectsManager` crea Equalizer/BassBoost por sesión de audio y libera las instancias al cambiar o desconectar la sesión. Captura errores del hardware y mantiene estado de bandas/preset en memoria del singleton. No se observó persistencia en DataStore/Room: tras muerte del proceso o recreación completa se pueden perder ajustes personalizados. Confirmar si el diseño espera persistencia y probar distintos fabricantes que expongan diferente número/rango de bandas.
- La UI muestra presets hardware cuando están disponibles y curvas de respaldo cuando no; probar que los índices de presets fallback no se confunden con nombres hardware, que bandas ausentes no producen llamadas inválidas y que BassBoost no crea clipping/distorsión a niveles altos.
- `SmartPlayerStrategy` elige LibVLC para archivos locales y DASH, Media3 para la mayoría de URLs remotas/HLS/RTSP/RTMP. La prueba de selector no garantiza que cada protocolo/códec funcione en el motor elegido. Validar RTMP/RTSP, HLS/DASH, MKV/FLV, audio multicanal, subtítulos, rotación y fallback real en dispositivos; conservar la opción de selección manual.

### UI de recorte y adaptabilidad TV

- `MediaTrimmerSheet` crea un ExoPlayer de vista previa por elemento y obtiene duración mediante trabajo IO; verificar liberación del player/efectos al cerrar el sheet, cambiar de elemento, cancelar y girar la pantalla. La selección de rango debe seguir válida si la duración detectada difiere del metadato de biblioteca.
- `plexohTvFocusable` aplica escala y borde de foco, pero la accesibilidad completa requiere pruebas de navegación D-pad por cada modal, chips, sliders, formularios y botones. Revisar que el escalado no recorte tarjetas o cause desplazamientos al navegar en TV.

### Pendientes

1. Medir cold start, consumo de red y RAM con y sin precarga; añadir preferencia/condición de precarga si los resultados lo justifican.
2. Testear inicialización fallida de motores y presentación de estado real.
3. Probar rutas por Intent, PiP Android 10/12+, rotación, background/foreground y notificación de actualización.
4. Tests de coordinación de playback: dos reproductores, screencast, callbacks tras `onCleared`, auriculares y cierre de sesión.
5. Decidir y probar persistencia de ecualizador; medir clipping y compatibilidad hardware.
6. Matriz real de formatos/protocolos por motor y test de fallback en dispositivo, no solo selector unitario.
7. Probar liberación de player de vista previa y navegación D-pad en TV con todos los controles.

**Clasificación:** inicialización, PiP, coordinación de reproducción, audio FX y UI adaptativa están implementados; falta validación de ciclo de vida y dispositivos. La precarga al inicio es comportamiento observable por código y merece revisión por consumo de recursos; no es por sí sola un fallo.


## Auditoría pendiente — navegador: recargas involuntarias, fullscreen vertical y reproductor interno (2026-12-22)

### Incidencias reportadas por el usuario
- Al salir del navegador o abrir Media Sniffer, la página se actualiza sola. La causa raíz todavía no está demostrada; no asumir que el origen es el propio sitio web.
- La pantalla completa de vídeos verticales no funciona correctamente en varios puntos de la app, incluidos Biblioteca y vídeos del Sniffer. Comprobar cada ruta y ambos motores (Media3 y LibVLC).
- El navegador necesita una preferencia para que al pulsar Play el vídeo se abra en el reproductor interno de Plexoh, con opción persistente para activarlo por defecto.
- El navegador necesita un botón de engranaje/menú compacto que concentre sus ajustes propios sin mezclar ni duplicar innecesariamente Ajustes globales.

### Plan de diagnóstico y aceptación
1. Instrumentar Browser → Sniffer → Browser, salida/retorno, cambio de pestaña, rotación y recreación. Registrar conteo de instancias WebView y llamadas de navegación en pruebas, sin registrar cookies/tokens. Distinguir recarga real, recomposición, restauración y reload iniciado por la web.
2. Corregir ciclo de vida para preservar instancia, URL, historial, scroll y estado; entrar/salir de Sniffer no debe invocar recarga por sí mismo.
3. Auditar fullscreen desde Biblioteca, Sniffer y navegador para Media3 y LibVLC. Respetar relación de aspecto/metadata de rotación vertical y horizontal, barras del sistema, orientación manual, controles y retorno con posición conservada.
4. Enrutar el botón Play del WebView al reproductor interno solo si la preferencia está activa y el stream es compatible; mantener fallback web, headers necesarios y manejo seguro de cookies/URLs firmadas. DRM, blob y sitios no extraíbles necesitan una salida clara.
5. Añadir panel específico de navegador accesible por engranaje/menú sándwich y conectar opciones al almacenamiento existente: reproductor interno, User-Agent, buscador, Shield/excepciones, popups/redirecciones, privacidad/cookies, JavaScript/contenido mixto y pestañas/descargas según funciones disponibles.
6. Cerrar solo tras tests automatizados de navegación y preferencias, CI verde del commit exacto y prueba física de vídeos 9:16 y 16:9 desde Biblioteca, Sniffer y navegador.

**Estado:** pendiente. Esto registra requisitos y síntomas comunicados; no afirma que se haya encontrado ni corregido el bug. No se cambió código funcional en esta actualización documental.


## Correcciones iniciales — navegador y orientación de vídeo (2026-12-22)

### Cambios aplicados en `Remejoras-Cambios` (validación CI pendiente)
- `BrowserViewModel` mantiene controladores WebView por pestaña en una LRU limitada a tres. Al salir de Browser, la WebView normal se pausa y se conserva; al volver se reutiliza la instancia viva en lugar de restaurar un Bundle y cargar de nuevo la URL. Las pestañas fuera de la LRU usan el estado guardado; incógnito se destruye y limpia al salir.
- Se agregó `browserUseInternalPlayer` a preferencias, exportación e importación, desactivado por defecto.
- El navegador muestra un engranaje con panel inicial para reproductor interno, buscador y User-Agent, más acceso a Escudo global.
- La WebView observa el evento `play` de elementos HTML5. Solo deriva al reproductor de Plexoh si el Sniffer ya tiene una coincidencia exacta de URL; una URL desconocida deja que la página continúe.
- Se eliminó el forzado de orientación horizontal en fullscreen HTML5 porque no hay dimensiones intrínsecas fiables en el callback de WebChromeClient.
- `MediaPlayerDialog` selecciona orientación al llegar dimensiones reales, sin sobrescribir una elección manual, y reinicia la preferencia manual por elemento de playlist.

### Riesgos y verificación pendiente
- La retención de WebView debe comprobarse en navegación real, pestañas múltiples, cierre de pestaña, incógnito y destrucción del ViewModel. LRU limita a tres WebViews vivas, pero no sustituye una prueba de memoria.
- La derivación al reproductor interno solo cubre URLs HTTP(S) detectadas exactamente. MSE/blob, DRM, URLs que cambian y medios no detectados deben continuar en la web; no se declara compatibilidad universal.
- El ajuste de orientación del navegador permite que el sistema gestione la rotación; probar en móvil y Android TV. El reproductor interno depende de las dimensiones reportadas por Media3/LibVLC y debe verificarse con vídeos verticales y horizontales.
- **No declarar el lote terminado** hasta que la ejecución de CI del commit final esté verde y se pruebe en un dispositivo físico. La prueba física no puede sustituirse por Robolectric.


### Corrección Smart Batch — 2026-12-22

**Hallazgo previo:** el ViewModel eliminaba todos los enlaces de captura después de llamar al encolado, sin usar el resultado para decidir si la operación había sido completa. El repositorio también marcaba todas las filas como `QUEUED` incluso cuando `BulkEnqueueResult.newQueuedCount` indicaba una aceptación parcial.

- [x] El ViewModel ahora elimina los enlaces originales solo cuando el número confirmado encolado coincide con el total de IDs únicos.
- [x] Si el resultado es parcial o cero, conserva los enlaces en la cola de captura, mantiene la selección para revisión y muestra un mensaje que distingue el resultado parcial.
- [x] Si la operación lanza una excepción, restablece `isSmartProcessing` y conserva los enlaces; las cancelaciones de coroutine se propagan correctamente.
- [x] El repositorio solo marca todas las filas de origen como `QUEUED` cuando el lote completo fue aceptado; el resultado actual solo informa un conteo, no los IDs aceptados individualmente.
- [ ] Añadir pruebas específicas para lote aceptado completo, resultado parcial, cero, excepción, IDs duplicados y consistencia entre Room/cola de descargas.
- [ ] Confirmar CI del commit final. La consulta inmediata no devolvió todavía una ejecución asociada al commit.
- [ ] Prueba en dispositivo: lote mixto con enlaces nuevos y ya descargados; comprobar que no desaparezcan enlaces no confirmados y que no se creen duplicados inesperados.

**Commits de implementación:** `73f18cf2ab9f38d99221d3f30f5424cc7423b2be` (ViewModel) y `88d6bef8a9bad4854aa393efcc83a68ada25ac69` (repositorio). La corrección está implementada en código, pero no se marca como validada hasta que pasen CI y pruebas pertinentes.

## J. Roadmap del README: pruebas UI, caché, accesibilidad y Android TV

Estas cuatro líneas proceden del apartado “Roadmap y Mejoras Futuras Recomendadas” del README. Se conservan como pendientes explícitos y se separan de las pruebas JVM/Robolectric: algunas requieren Compose UI Test instrumentado o validación física en Android TV.

### J1. Pruebas de interfaz e instrumentadas — Compose UI Test
- [ ] Inspeccionar las dependencias y variantes actuales antes de añadir `androidx.compose.ui:ui-test`; reutilizar las versiones compatibles con el BOM ya fijado y evitar upgrades innecesarios.
- [ ] Confirmar que existe configuración de pruebas instrumentadas y runner compatible para las variantes Mobile y TV; documentar tareas Gradle exactas y qué ejecuta CI.
- [ ] Añadir pruebas de navegación de flujos críticos y regreso a pantallas sin duplicar operaciones ni perder estado.
- [ ] Probar controles del Plexoh Shield: cambios de filtros, persistencia, activación/desactivación y estado visual coherente.
- [ ] Probar controles principales del reproductor: reproducir/pausar, controles visibles, modal/cierre y estados de error mediante dependencias falsas cuando sea posible.
- [ ] Añadir pruebas de regresión para modales de ecualizador y recorte: abrir/cerrar, ajustar controles y confirmar que las acciones llegan al estado esperado.
- [ ] Mantener pruebas de lógica de negocio en JVM; reservar instrumentadas para comportamiento real de UI y APIs que no se puedan validar fiablemente con Robolectric.
- [ ] No afirmar que las instrumentadas se ejecutaron si el workflow solo ejecutó `testDebugUnitTest`; indicar por separado ejecución local, CI y dispositivo físico.

### J2. Evicción automática de caché multimedia SimpleCache
- [ ] Inspeccionar la creación, propiedad y cierre de `SimpleCache`, el tipo de `CacheEvictor` actual y todas las instancias que acceden a la caché antes de cambiar la política.
- [ ] Definir umbrales configurables por el usuario (límite de almacenamiento y, si corresponde, antigüedad), con valores predeterminados conservadores y sin eliminar descargas de la biblioteca que no pertenezcan a la caché.
- [ ] Ejecutar la limpieza en segundo plano solo cuando sea necesaria; serializar operaciones para impedir carreras con reproducción/lectura/escritura y no bloquear el hilo principal.
- [ ] Probar límite alcanzado/no alcanzado, caché vacía, entradas activas, errores de E/S, cancelación, falta de espacio y reinicio del proceso.
- [ ] Verificar que los archivos en uso no se corrompan ni desaparezcan durante la reproducción y que el tamaño final respete el límite razonable.
- [ ] Añadir métricas locales de resultado (bytes liberados/errores) sin telemetría ni registrar URLs, cookies o cabeceras sensibles.
- [ ] Confirmar comportamiento en móvil y TV; Robolectric/JVM cubren la política y los estados, pero la concurrencia con reproducción debe validarse en dispositivo.

### J3. Accesibilidad TalkBack y objetivos táctiles
- [ ] Auditar controles interactivos complejos del ecualizador, recortador, reproductor, navegador, escudo y gestor de descargas.
- [ ] Añadir o corregir `contentDescription` solo cuando aporte significado; evitar descripciones redundantes en controles que ya tienen texto accesible.
- [ ] Verificar nombres accesibles, estado seleccionado/activado, orden de foco, agrupación semántica y anuncios de progreso/errores.
- [ ] Comprobar objetivo táctil mínimo de 48 dp en controles interactivos, salvo excepciones justificadas por el diseño y con una zona de interacción adecuada.
- [ ] Añadir comprobaciones de semántica Compose donde sea viable; documentar las excepciones.
- [ ] Validar TalkBack, tamaño de fuente y contraste en dispositivo real; una prueba de semántica no demuestra por sí sola la usabilidad con lector de pantalla.

### J4. Android TV y navegación por D-Pad
- [ ] Auditar el orden de foco y los estados de foco en vistas secundarias del navegador y el gestor de descargas.
- [ ] Verificar que todas las acciones esenciales se pueden alcanzar y ejecutar con D-Pad/OK/Back sin depender del tacto.
- [ ] Probar listas largas, diálogos, menús, filtros, campos de búsqueda, estados vacíos/error y retorno al elemento previamente enfocado.
- [ ] Evitar foco perdido, saltos inesperados, controles inaccesibles o foco detrás de diálogos.
- [ ] Añadir pruebas Compose de foco/navegación si la configuración instrumentada lo permite y pruebas unitarias para la lógica de selección.
- [ ] Validar en Android TV real o un entorno TV apropiado el flujo de navegador y descargas; Robolectric no sustituye esa validación.

### Criterio de aceptación para J
- [ ] Registrar por separado: pruebas JVM, Robolectric, Compose UI instrumentadas, análisis estático, compilación Debug/Release y pruebas físicas.
- [ ] Anotar tareas Gradle ejecutadas, variante, resultado y enlace al workflow/artefacto. No marcar una categoría como aprobada si el workflow no la ejecutó.
- [ ] Implementar en cambios pequeños, preservar versiones/dependencias existentes cuando sean compatibles y no tocar `main`, crear ramas ni publicar releases sin autorización.

## K. Diagnóstico de Release fallido — ejecución 51047449372

- Ejecución inspeccionada: [Publish Android release #28](https://github.com/cdg3888/Plexoh-F2/actions/runs/51047449372), job `157610727844`.
- Resultado observado: fallaron las pruebas previas a Release; no se compilaron APK firmados, no se verificaron assets ni se publicó Release.
- Los reportes adjuntos indican 6 fallos en Mobile Debug y los mismos 6 en TV Debug, dentro de `KaraokeStudioWorkerAndSchedulerTest`; cada suite reportó 55 pruebas completadas.
- Diagnóstico exacto del XML: los seis casos agotaron el timeout esperando estados RUNNING/SUCCEEDED/FAILED/CANCELLED, mientras el último estado observado seguía siendo `ENQUEUED`. No es un fallo de aserciones de negocio: el trabajo de WorkManager no avanzó en el entorno de prueba.
- Se añadió en el commit `f3603d00cdf2c53975e4165c1c180ac047a0853a` un intento de hacer determinista el helper de espera de Robolectric usando `WorkManagerTestInitHelper.getTestDriver` para liberar condiciones y retrasos. **Pendiente de ejecutar CI**; no asumir que lo corrige hasta que el workflow lo confirme.
- Importante: el run muestra la rama `Remejoras-Cambios`, pero el workflow `.github/workflows/release-apk.yml` contiene `actions/checkout` con `ref: main`. Por tanto, la ejecución comprobó el código de `main`, no necesariamente el HEAD de la rama seleccionada. Ese workflow es de publicación y debe reservarse para la versión que se pretende publicar; validar cambios de la rama con el workflow de Debug Test.
- [ ] Revisar el nuevo resultado CI y, si continúa `ENQUEUED`, inspeccionar configuración del TestScheduler/TaskExecutor y reportes completos antes de alterar lógica de producción.
- [ ] No desactivar ni debilitar pruebas para conseguir un Release verde.
- [ ] Tras estabilizar la suite actual, ampliar unitarias/Robolectric en lotes pequeños: Smart Batch (completo/parcial/cero/duplicados/cancelación), descargas HTTP (rangos/tamaño/reanudación), Room (migraciones con datos), scheduler y limpieza de temporales.
- [ ] Mantener Compose UI instrumentadas, accesibilidad y validación TV como categorías separadas; no declarar cubiertas por JVM/Robolectric.



## Auditoría prioritaria — FFmpeg, yt-dlp y actualizador GitHub (2026-12-22)

Informe detallado: [`docs/AUDITORIA_FFMPEG_YTDLP_GITHUB_API_2026-12-22.md`](AUDITORIA_FFMPEG_YTDLP_GITHUB_API_2026-12-22.md).

### Hallazgos que requieren seguimiento
- [ ] Investigar la captura del dispositivo: yt-dlp reporta `I/O operation on closed file` tanto en descarga como en extracción, y falló una actualización en segundo plano. La causa raíz no está confirmada; preservar el binario instalado hasta verificar su integridad.
- [ ] Inspeccionar la APK instalada y sus librerías por ABI. La dependencia declarada es `youtubedl-android:ffmpeg:0.18.1`; la incidencia upstream [#369](https://github.com/yausername/youtubedl-android/issues/369) reporta ausencia de `libc++_shared.so` dentro del payload FFmpeg. La APK Debug arm64-v8a de CI #245 fue inspeccionada y sí contiene `libc++_shared.so`; falta revisar Release y resolución dinámica. No está demostrada como causa del fallo.
- [ ] Corregir la observabilidad: `PlexohApplication.onCreate()` envuelve la inicialización de YoutubeDL/FFmpeg en `runCatching` sin registrar el fallo.
- [ ] Revisar el fallback de `GitHubAppUpdateManager`: con HTTP 403/429, si la página web no permite identificar una versión más nueva, el método puede terminar con error aunque la página haya respondido. Añadir pruebas para cuota, redirección y versión igual/antigua.
- [ ] Añadir pruebas específicas de `YtDlpEngineInitializer` y `MediaTrimmerEngine`; no existen en el árbol actual de pruebas.
- [ ] No marcar FFmpeg ni yt-dlp como reparados hasta comprobar APK/ABI, logs completos y prueba física de los flujos que fallan.

La auditoría distingue código leído, hipótesis upstream y verificaciones aún pendientes; ver el informe para archivos y pasos reproducibles.
- [x] Inspeccionar el APK Debug arm64-v8a del run #245 (artifact 17599068440): contiene `libffmpeg.so`, `libffmpeg.zip.so`, `libffprobe.so` y `libc++_shared.so` (9.236.352 bytes). El payload comprimido FFmpeg contiene `librubberband.so`, pero no `libc++_shared.so`. Esto descarta la ausencia total en ese APK Debug, no valida la resolución dinámica ni la variante Release.


## Estado CI vinculado a la auditoría de medios — 2026-12-22

- [x] Revisar el run [#245](https://github.com/cdg3888/Plexoh-F2/actions/runs/51182807429): Debug arm64-v8a, unit tests JVM, Robolectric y job de análisis estático finalizaron correctamente; Release se omitió intencionalmente.
- [ ] Corregir los avisos KtLint que siguen en `ShortsScreen.kt` y `LibraryViewModelTest.kt`; el job verde no significa cero avisos.
- [x] Inspeccionar el APK Debug arm64-v8a del artefacto `17599068440`: incluye `libffmpeg.so`, `libffmpeg.zip.so`, `libffprobe.so` y `libc++_shared.so`.
- [ ] Validar en el dispositivo la carga nativa y los flujos FFmpeg/yt-dlp. La presencia de las bibliotecas en APK no prueba que funcionen en tiempo de ejecución.
- [ ] Las actualizaciones de documentación posteriores al run #245 no cuentan como validación de código; no se encontró un workflow asociado a los commits documentales consultados.


## Auditoría estática ampliada — segunda pasada 2026-12-22

**Punto de control:** HEAD anterior a esta actualización `dce351f5da0ff93e267a18a9ea0752f8116e1fa6`; ejecución Debug Test #250: [51186808938](https://github.com/cdg3888/Plexoh-F2/actions/runs/51186808938). Inventario Git: 212 archivos versionados, 150 archivos Kotlin/Java, 20 archivos de pruebas Kotlin/Java, siete workflows y dos módulos Gradle principales (`:app`, `:karaoke-studio`). Este es un diagnóstico estático ampliado de código/configuración y CI; no equivale a ejecutar todos los flujos en un teléfono ni a una revisión semántica manual de cada línea.

### Hallazgos confirmados por código/configuración

- [ ] **P1 — CI no bloquea por calidad estática.** En `app/build.gradle.kts`, `detekt.ignoreFailures = true` y `ktlint.ignoreFailures.set(true)`. Además, el paso que ejecuta `detekt`, `ktlintCheck` y Kover en `.github/workflows/android-ci Compilación y Pruebas.yml` declara `continue-on-error: true`. Por ello, el job puede quedar verde aunque esas comprobaciones fallen o reporten incumplimientos. No usar el estado verde como “cero advertencias”.
- [ ] **P1 — fallback del actualizador de APK devuelve una página HTML como si fuera APK.** En `GitHubAppUpdateManager.checkForUpdate()`, el fallback ante API sin JSON sigue la redirección de `/releases/latest` y, si encuentra una versión más nueva, construye `AppReleaseUpdate(apkUrl = webPageUrl, sha256 = null)`. `downloadAndInstall()` descarga esa URL y luego exige que el ZIP contenga `AndroidManifest.xml`; una página HTML no supera esa validación. El camino de recuperación ante HTTP 403/429 puede detectar una versión y después fallar al descargarla. Falta una prueba de regresión del fallback.
- [ ] **P1 — verificación de firma no estricta en workflows manuales.** En el workflow Debug Test y en `All in One.yml`, `apksigner verify ... || true` permite continuar aunque la verificación de firma falle; además, si no se encuentra `apksigner`, el flujo emite una advertencia. La publicación automática de `release-apk.yml` tiene otra ruta de validación. Un artefacto subido no debe considerarse validado por firma hasta que el comando falle de forma estricta cuando corresponda.
- [ ] **P1 — causa de FFmpeg/yt-dlp aún sin demostrar; observabilidad insuficiente.** `PlexohApplication.onCreate()` envuelve `YoutubeDL.init()` y `FFmpeg.init()` en `runCatching` sin registrar el error. `MediaTrimmerEngine` y `KaraokeBridgeModule` lanzan procesos `libffmpeg.so` por rutas separadas y construyen `LD_LIBRARY_PATH` de manera distinta. Hay que capturar la excepción y comparar ambos caminos, ABI y APK exacta. No se debe atribuir todavía el mensaje `I/O operation on closed file` a una biblioteca concreta.
- [ ] **P1 — posible carrera de actualización de yt-dlp.** `ensureInitialized()` puede programar una actualización de fondo justo antes de que los motores empiecen una operación. `updateMutex` serializa llamadas de actualización, pero no coordina el reemplazo del ejecutable con los procesos yt-dlp activos. Es una hipótesis de carrera que debe comprobarse con una prueba de concurrencia/reproducción; no es aún causa raíz confirmada.
- [ ] **P2 — detección de versión usa prefijos ambiguos.** `YtDlpEngineInitializer.versionsMatch()` acepta `startsWith` en ambos sentidos. Versiones distintas donde una cadena sea prefijo de otra pueden tratarse como iguales y omitir una actualización. Reemplazar por comparación de etiquetas normalizadas y pruebas de límites, después de revisar el formato real de etiquetas nightly.
- [ ] **P2 — actualizador limita ABI a arm64.** `GitHubAppUpdateManager.SUPPORTED_ABIS` contiene solo `arm64-v8a`, mientras `app/build.gradle.kts` genera APKs para `armeabi-v7a`, `arm64-v8a`, `x86` y `x86_64`. Si esas variantes se distribuyen, dispositivos de otras ABI no podrán seleccionar una actualización aunque exista un APK. Alinear política de distribución y selección de assets.
- [ ] **P2 — errores del worker de actualización se convierten en éxito.** `AppUpdateCheckWorker.doWork()` registra la fecha de comprobación y usa `result.getOrNull()`; si `checkForUpdate()` falla, retorna `Result.success()` en vez de distinguir un fallo transitorio o solicitar reintento. Revisar política de reintentos y no ocultar HTTP 403/429.
- [ ] **P2 — fallback paralelo del descargador pierde la reanudación.** `TurboHttpDownloader.downloadFile()` elimina `.part` y `.part.json` cuando falla la ruta multihilo y luego empieza el fallback secuencial. Esto puede reiniciar desde cero una descarga grande después de un error transitorio; decidir y probar cuándo conservar parciales válidos y cuándo descartarlos por integridad.
- [ ] **P2 — heap de Release inconsistente.** `gradle.properties` fija `-Xmx3584m`, pero `.github/workflows/release-apk.yml` todavía define `GRADLE_OPTS=-Dorg.gradle.jvmargs=-Xmx2560m` en pruebas y build, sobrescribiendo el valor del archivo. La corrección del heap en el workflow Debug Test no corrigió ese workflow de publicación. No ejecutar ni publicar Release para investigar; revisar esta configuración antes de la próxima validación autorizada.
- [ ] **P2 — script de modificación frágil fuera de Gradle.** `app/applet/update_nav.py` modifica el archivo activo `app/src/main/.../PlexohNavigation.kt` usando índices de línea fijos (`lines[642:683])); `update_nav_script.py` apunta a `/app/applet/app/src/...`, donde el archivo versionado está vacío. No ejecutar esos scripts sin corregir el objetivo y añadir validación/diff; no forman parte de la compilación normal.
- [ ] **P2 — comportamiento de cancelación de FFmpeg en API 24/25.** `destroyCompat()` usa `Process.destroy()` en API anteriores a 26 y el camino de espera está condicionado a API 26+. Verificar terminación real de procesos en el minSdk 24/25; no asumir que cancelación del coroutine equivale a proceso nativo terminado.
- [ ] **P3 — documentación desalineada.** README indica Navigation Compose `2.8.5`, mientras el catálogo actual usa `2.9.8`. Corregir la tabla tecnológica y revisar otras versiones declaradas para que el README no sea una fuente de configuración contradictoria.
- [ ] **P3 — capacidad local limitada.** El heap Gradle de 3584 MiB es arriesgado en el PC de desarrollo de 4 GB de RAM; medir y definir un perfil local de memoria separado del CI antes de pedir compilaciones pesadas en ese equipo.

### Divergencia de ramas y seguridad operativa

- [ ] La comparación GitHub `main...Remejoras-Cambios` informa estado `diverged`: 275 commits por delante y 20 por detrás en el momento de la auditoría. No fusionar ni sincronizar automáticamente; revisar los 20 commits exclusivos de `main` y el diff por módulo antes de cualquier integración.
- [ ] `.github/workflows/android-ci Compilación y Pruebas.yml`, `All in One.yml` y `Apk Debug Release & Test.yml` usan `cancel-in-progress: true`; un push nuevo puede cancelar una validación anterior. Esperar a cada ejecución antes de nuevos pushes y revisar si debe serializarse la validación.
- [ ] `release-apk.yml` conserva publicación automática al cambiar `main`, mientras otros workflows manuales tienen entrada `publish_release`. No se inició ni debe iniciarse un workflow de Release/publicación durante esta auditoría. No tocar `main`, fusionar PR ni publicar sin autorización expresa.

### Cobertura ausente o insuficiente para cerrar la causa raíz

- [ ] El árbol actual no contiene pruebas dedicadas a `YtDlpEngineInitializer` ni `MediaTrimmerEngine`; `ConcurrencyAndUpdaterTest` no cubre el fallback de actualización ante 403/429 ni la descarga de la página HTML de Releases.
- [ ] Las pruebas de FFmpeg en Karaoke usan un puente falso y modelos inválidos para probar limpieza/cancelación; no prueban la carga ELF real, el comando nativo real ni la calidad del audio de salida.
- [ ] La ejecución #250 [51186808938](https://github.com/cdg3888/Plexoh-F2/actions/runs/51186808938) terminó con JVM, Robolectric, Debug arm64 y job Lint/Static Analysis en éxito; Release fue omitida. El artefacto de análisis estático se publicó, pero la configuración descrita arriba hace que Detekt/KtLint no sean bloqueantes. No se validó el teléfono físico.
- [ ] Mantener la causa raíz FFmpeg/yt-dlp como **no confirmada** hasta reproducir con logs completos, binario/ABI identificados y una prueba controlada que compare extracción, descarga, recorte y Karaoke.

## Auditoría adicional — procesos FFmpeg y política yt-dlp (2026-12-22)

- [ ] **P1 — Dominios:** reemplazar las comprobaciones `contains("youtube.com")` y `contains("instagram.com")` por validación de host permitido; añadir pruebas de dominios señuelo.
- [ ] **P1 — Memoria del recortador:** limitar la salida retenida de FFmpeg; ahora `MediaTrimmerEngine.executeFfmpegTrim` acumula todas las líneas aunque el diagnóstico solo usa el tramo final.
- [ ] **P1 — Cancelación:** asegurar terminación y espera acotada de FFmpeg en `MediaTrimmerEngine`, especialmente en API 24/25; comprobar limpieza de temporales.
- [ ] **P2 — Versiones yt-dlp:** revisar `versionsMatch`, que acepta prefijos en ambos sentidos; definir reglas a partir de etiquetas reales NIGHTLY y cubrirlas con tests.
- [ ] **P2 — Diagnóstico de inicio:** registrar fallos de inicialización de YoutubeDL/FFmpeg en `PlexohApplication` sin incluir datos sensibles.
- [x] Confirmar que Debug Test #251, SHA `5103517503e97dcf13400571a77136aa463e09ce`, finalizó correctamente para JVM, Robolectric, Lint/análisis estático y APK Debug arm64-v8a; Release quedó omitido.
- [ ] No interpretar CI verde como prueba de funcionamiento físico, ni como validación de Release o de todos los ABI.
- [ ] Mantener los cambios funcionales separados; primero añadir pruebas y corregir cada riesgo de forma aislada.

Informe ampliado: `docs/AUDITORIA_FFMPEG_YTDLP_GITHUB_API_2026-12-22.md`.

## Auditoría adicional — descarga y actualizador APK (2026-12-22)

- [ ] **P1 — Actualizador:** `GitHubAppUpdateManager.checkForUpdate` puede devolver la página HTML de una release en `apkUrl` cuando usa fallback por HTTP 403/429. No tratar una página web como asset instalable.
- [ ] **P1 — Worker de actualización:** `AppUpdateCheckWorker.doWork` convierte `Result.failure` de la comprobación en `Result.success()`; separar fallo transitorio de ausencia legítima de actualización y definir reintento/backoff.
- [ ] **P1 — Descarga reanudable:** `TurboHttpDownloader.downloadFile` borra `.part` y `.part.json` ante cualquier excepción de la ruta multihilo antes del fallback secuencial; decidir qué errores requieren reiniciar y cuáles pueden preservar progreso seguro.
- [ ] Añadir tests para fallback de GitHub 403/429, resultado del worker y fallo de segmento con progreso parcial.

## Auditoría complementaria de navegación, reproducción, datos y workflows (2026-12-22)

Referencia auditada: `52de3cc0339c287e64e2a2b146f68a75f0793d08` en `Remejoras-Cambios`. Esta sección registra hallazgos de inspección estática; no implica que se hayan reproducido en un dispositivo ni que se haya ejecutado una nueva compilación Release.

### Navegador WebView y pantalla completa

- [ ] **P1 — Puente JavaScript:** `PlexohWebView.kt` registra `PlexohShieldBridge` con `addJavascriptInterface`; los métodos expuestos no verifican de forma visible el origen llamante. Las páginas cargadas pueden invocar métodos nativos expuestos. Revisar qué métodos necesitan el puente, limitar navegación/orígenes y evitar aceptar solicitudes sensibles desde sitios no confiables.
- [ ] **P1 — Regresión navegador/Sniffer:** `onDispose` intenta conservar el WebView vivo, guardar estado y pausarlo para evitar recargas. `LaunchedEffect(userAgentMode)` sí ejecuta `reload()` si el User-Agent calculado difiere del actual. Esto confirma una causa de recarga al cambiar modo UA, pero **no demuestra** que sea la causa del refresco al abrir Sniffer. Añadir pruebas de navegación, ida/vuelta entre pantallas, rotación y cambio de UA.
- [ ] **P1 — Pantalla completa HTML5:** la orientación se deja en `SCREEN_ORIENTATION_UNSPECIFIED` para no forzar horizontal y recortar vídeos verticales. No se verificó físicamente la entrada/salida de fullscreen ni el comportamiento tras rotación, cambio de pantalla o crash del renderer.
- [ ] No se encontraron pruebas JVM específicas de `BrowserScreen`, `PlexohWebView` o navegación WebView en el árbol de pruebas auditado. La CI no sustituye pruebas físicas de estos casos.

### Reproducción y transmisión

- [ ] **P1 — Cabeceras por origen:** `YouTubeHubPlaybackManager.resolveHeadersForUri()` devuelve `activePlaybackHeaders` para cualquier URI sin cabeceras exactas registradas; `PlexohMediaCache` las aplica como cabeceras predeterminadas de la solicitud. Revisar HLS/DASH con segmentos de otro origen y no reenviar `Cookie`/`Authorization` a hosts no autorizados. Riesgo de código confirmado; exfiltración real no demostrada.
- [ ] **P1 — Proxy LAN:** en `LocalStreamHeaderProxy.kt`, las cabeceras base se filtran por origen cuando hay token, pero luego se combinan `perUrlHeaders[targetUrl]` sin repetir el filtro. Aplicar el filtro final después de combinar ambas fuentes y probar redirecciones.
- [ ] **P2 — HLS grande:** la reescritura usa `body.string()` y crea otra cadena/arreglo de bytes; establecer límites razonables y probar listas grandes/concurrencia sin romper HLS.
- [ ] Verificar en pruebas de integración credenciales en redirecciones, HLS con claves/segmentos en varios hosts, Range, seek y cierre del proxy.

### YouTube Hub / Shorts

- [ ] **P1 — Cursor de paginación consumido ante error:** `fetchYouTubeHubCategory()` elimina `pageCursors[pageToken]` antes de ejecutar la solicitud de continuación. Si la solicitud falla, el ViewModel conserva el token anterior; al reintentar, el cursor ya no existe y la paginación puede quedar atascada hasta recargar la categoría. Consumir el cursor solo tras éxito o recrearlo en el fallo.
- [ ] **P2 — Duplicados dentro de una misma página:** `ShortsViewModel.loadNextPage()` filtra los elementos contra el conjunto de URLs ya cargadas, pero no añade al conjunto cada URL nueva mientras filtra la página. Si la propia página contiene URLs repetidas, estas pueden agregarse duplicadas. Deduplicar la página y el resultado combinado.
- [ ] **P2 — Coste del fallback yt-dlp:** la continuación aumenta el número solicitado y vuelve a recuperar resultados previos para paginar por offset, hasta el límite configurado de 300. Evitar repetir descargas completas de resultados en cada página si el proveedor permite una estrategia incremental.
- [ ] No se encontraron tests dedicados a `NewPipeMediaEngine` para fallos de continuación, reintentos, deduplicación entre páginas, recuperación de cursor ni paginación híbrida NewPipe/yt-dlp.

### Copias de seguridad y privacidad de diagnósticos

- [ ] **P1 — Importación de respaldo sin límite:** `PlexohBackupManager.importBackupJson()` lee el JSON completo con `readText()` sin límite visible de tamaño; en dispositivos con memoria limitada, un archivo enorme puede provocar OOM.
- [ ] **P1 — Restauración parcial:** los ajustes y otras colecciones se aplican antes de terminar de procesar todas las secciones. Un archivo malformado o inválido en una sección posterior puede dejar una restauración parcial. Validar tamaño, versión y estructura antes de aplicar cambios; definir rollback o importación transaccional donde sea viable.
- [ ] **P1 — Respaldo con posibles credenciales:** la exportación incluye `WatchLaterEntity.headersJson`, además de URLs que podrían contener parámetros de sesión. El JSON exportado no se cifra desde este manager. Avisar al usuario y redactar o proteger credenciales antes de exportar/compartir.
- [ ] **P2 — Diagnósticos:** los logs pueden incluir URLs completas y errores; `GitHubIssueReporter` incorpora el mensaje y parte del stack trace al reporte enviado a GitHub. No se observó envío automático general en los fragmentos auditados; redactar tokens, cookies y parámetros sensibles antes de exportar o enviar manualmente.

### Workflows y evidencia CI

- [ ] Los workflows `All in One.yml` y `Apk Debug Release & Test.yml` declaran `contents: write`, opciones de publicación y `GRADLE_OPTS` con heap de 2560 MiB; evitar ejecutarlos para auditorías rutinarias y reducir permisos al mínimo necesario.
- [ ] `release-apk.yml` está limitado a `main` y requiere secretos de firma; no ejecutarlo desde esta auditoría. Mantiene la configuración de heap de 2560 MiB, que debe revisarse a la luz del OOM de Release registrado previamente.
- [x] Para este HEAD, GitHub Actions **Debug Test #253** (`51195973647`) finalizó con éxito: pruebas JVM, Robolectric, Lint/análisis estático y APK Debug.
- [ ] El job **Compilar APK Release** de #253 fue omitido. Esta ejecución no valida Release ni los APK de todas las ABI.
- [ ] No se han realizado pruebas físicas nuevas ni se han cambiado archivos funcionales como parte de esta auditoría.

### Auditoría complementaria — paginación, servicios y Cast (2026-12-22)

- [ ] **P1 — Paginación de categoría:** en `NewPipeMediaEngine.fetchYouTubeHubCategory()`, el cursor se elimina antes de la llamada de continuación. Si falla la llamada, el token sigue en el estado del ViewModel pero ya no se puede resolver en `pageCursors`; añadir prueba de fallo transitorio y reintento.
- [ ] **P2 — Dedupl. de páginas:** `ShortsViewModel.loadNextPage()` compara contra URLs previas, pero no actualiza el conjunto con los elementos aceptados de la página actual; deduplicar también dentro de la página entrante.
- [ ] **P1 — Cabeceras dinámicas de reproducción:** `YouTubeHubPlaybackManager.resolveHeadersForUri()` devuelve cabeceras activas como fallback para URI secundarias no registradas. Añadir filtro por origen y pruebas HLS/DASH multi-host antes de considerar el manejo de cookies/autorización seguro.
- [ ] **P2 — Servicio YouTube Hub al quitar la tarea:** `YouTubeHubPlaybackService.onTaskRemoved()` se basa en `player.isPlaying`. Durante buffering, `isPlaying` puede ser falso aunque `playWhenReady` siga activado; evaluar si debe conservarse el servicio durante buffering, de forma coherente con `PlexohPlaybackService`.
- [ ] **P2 — Cancelación de Cast:** `GoogleDlnaScreencastProvider.startDiscovery()` trata `CancellationException` por separado, pero los métodos de transmisión tienen bloques `catch (Exception)` generales. Revisar y repropagar cancelación en `castMedia`, `castToChromecastDevice` y `castToDlnaDevice`; probar que la cancelación libera servidores/proxies sin convertirse en error normal.
- [ ] **P2 — Versión de yt-dlp en actualizador de librerías:** `LibraryUpdateManager.checkAllUpdates()` compara la versión instalada con la release usando `String.contains`. Sustituir por comparación de versiones apropiada para el formato del proyecto y añadir casos donde las fechas/versiones comparten prefijos.
- [ ] No hay pruebas dedicadas de `NewPipeMediaEngine`, `PlexohBackupManager` ni WebView en el conjunto JVM localizado. Priorizar pruebas para cursor consumido al fallar, importación de respaldo grande/malformada, cabeceras entre orígenes y cancelación de Cast.
- [ ] Mantener la prueba física pendiente para navegador, vídeo vertical fullscreen, reproducción/cast y karaoke. La inspección estática no demuestra regresión reproducida ni reparación funcional.

### Auditoría ampliada — navegador, enlaces externos, reproducción y workflows (2026-12-22, HEAD `70074853ab011c25aa9a309476f2ab67a0b8431d`)

#### Hallazgos confirmados en código

- **Workflow de release alternativo con riesgo de publicación accidental:** `.github/workflows/All in One.yml` y `.github/workflows/Apk Debug Release & Test.yml` conceden `contents: write`, ofrecen `apk-release`/ `todo-completo` y dejan `publish_release` con valor predeterminado `true`. Si se despacha manualmente con esa selección y están configurados los secretos, el paso de publicación puede crear un Release. No se ejecutó ninguno. Requiere cambiar el valor predeterminado a falso y/o imponer una condición explícita de rama y consentimiento antes de cualquier publicación.
- **Verificación de firma no bloqueante en workflows alternativos:** ambos workflows tratan `apksigner verify` con `|| true` y permiten continuar si no se encuentra `apksigner`. El artefacto podría subirse aunque la verificación falle/no se ejecute. El workflow principal Debug Test no publica Release; la validación de Release debe exigir verificación real, no solo compilar.
- **Análisis estático opcional no bloqueante:** en `android-ci Compilación y Pruebas.yml`, el bloque Detekt/KtLint/Kover tiene `continue-on-error: true`; por tanto, CI verde no garantiza que Detekt/KtLint estén limpios. Los jobs confirmados para el HEAD fueron JVM, Robolectric, Lint/análisis y APK Debug en éxito; Release quedó omitido.
- **Workflow de limpieza con efecto destructivo amplio:** `Cancelar y Limpiar.yml` puede cancelar ejecuciones activas y borrar el historial de runs completados y cachés del repositorio según la opción elegida. Es una herramienta manual de mantenimiento, no debe ejecutarse como parte de la auditoría ni sin confirmar el alcance.
- **Enlaces compartidos:** `SocialUrlNormalizer.extractAllHttpUrls` acepta URLs HTTP/HTTPS con host sintácticamente presente y no limita explícitamente longitud del texto ni cantidad de enlaces. `resolveShortShareUrl` sigue redirecciones de candidatos de redes sociales y puede terminar en un host distinto; requiere validar el destino final y limitar destinos/recursos. El posible acceso a hosts locales es un riesgo por comprobar, no una explotación demostrada.
- **Cabeceras en proxy HLS:** `LocalStreamHeaderProxy` filtra `Cookie` y `Authorization` de `baseHeaders` cuando usa token y cambia de origen, pero luego combina `perUrlHeaders[targetUrl]` sin volver a aplicar ese filtro. Riesgo confirmado en la ruta de construcción de cabeceras; falta prueba de integración que demuestre si una ruta real puede enviar credenciales a otro origen.
- **Memoria de playlists:** el proxy convierte la respuesta HLS completa a String y después a bytes para reescribirla. Es una copia completa en memoria y puede amplificar picos si la playlist es grande; falta limitar tamaño y probar concurrencia.
- **Cabeceras del caché de reproducción:** `PlexohMediaCache.sanitizePlaybackHeaders` excluye cabeceras de transporte, pero conserva cookies/autorización y no aplica por sí mismo una política por origen en esa función. Esto no prueba fuga en Media3; faltan pruebas con redirecciones HLS/DASH y hosts múltiples antes de modificarlo.
- **Worker de actualización de app:** `AppUpdateCheckWorker.doWork()` registra el timestamp y devuelve éxito aunque `checkForUpdate()` haya fallado; también guarda la versión notificada antes de comprobar si el permiso de notificaciones permite mostrarla. Riesgo confirmado de no reintentar o perder el aviso cuando faltan permisos.
- **Ciclo de vida de reproducción:** los servicios MediaSession están exportados, como es habitual para controladores multimedia externos. Se debe probar el conjunto de comandos estándar accesibles desde otros controladores y confirmar que los comandos personalizados están restringidos al paquete esperado; la exportación sola no demuestra vulnerabilidad.
- **Karaoke/FFmpeg:** se mantiene pendiente probar en dispositivo la cancelación y la liberación real de recursos nativos, salida válida y consumo de RAM. Los tests de motor con dobles no equivalen a procesar un audio real completo. La evidencia física anterior sigue indicando que ONNX domina el tiempo; no se cambió modelo ni parámetros en esta auditoría.

#### Pruebas/cobertura que faltan

- Añadir tests de redirecciones a host inesperado y límites de entrada para URLs compartidas.
- Añadir tests del proxy para credenciales por origen, cabeceras tras redirección, playlist HLS grande, claves/segmentos y Range/seek.
- Añadir tests del worker de actualizaciones para error transitorio, reintento, permiso de notificaciones denegado y persistencia del estado.
- Añadir tests de cancelación/archivo parcial/reanudación y fallos de exportación de descargas; comprobar integridad de salida y temporales.
- Revisar todas las rutas de navegación WebView, estado guardado/restaurado, render process gone, ventanas emergentes y fullscreen vertical en dispositivo real.
- Ejecutar pruebas Release sin publicación únicamente cuando corresponda y estén disponibles los secretos; no ejecutar workflows con publicación ni el workflow de limpieza.
- La ejecución Debug Test #255 (run `51201337048`) para este HEAD terminó con JVM, Robolectric, Lint/análisis y APK Debug en éxito; Release fue omitido. No se considera validación funcional en dispositivo.

#### Estado de esta pasada

- Se inspeccionaron los workflows de CI/release/limpieza, actividades de compartir, normalizador de URL, worker de actualización, proxy/caché multimedia, downloader, servicios de reproducción y partes del motor karaoke.
- No se modificó código funcional ni se ejecutaron workflows destructivos o de publicación.
- Las correcciones de seguridad y fiabilidad quedan pendientes de una pasada de reparación separada; no se marcan como solucionadas por esta auditoría estática.

### Auditoría complementaria — permisos, distribución y endurecimiento Android (2026-12-22, HEAD `feee0b5d3fcb00a253f8369fd6c1c7ebfa96e01f`)

- **HTTP sin cifrar permitido globalmente:** `app/src/main/AndroidManifest.xml` define `android:usesCleartextTraffic="true"`. Esto permite conexiones HTTP en claro en la app; puede ser necesario para ciertos sitios/streams, pero implica que credenciales o contenido enviados por HTTP pueden ser observados/modificados en tránsito. Pendiente inventariar los usos reales y aplicar política por dominio/configuración cuando sea compatible, sin romper sitios legítimos.
- **FileProvider con rutas amplias:** `app/src/main/res/xml/file_paths.xml` publica rutas de `Download/`, todo el directorio de archivos externos específicos de la app y todo `files/ interno` mediante el proveedor. El proveedor está `exported=false` y usa concesión de URI, lo cual reduce exposición directa; falta auditar todos los sitios que generan URIs/grants para asegurar que solo compartan archivos previstos, no cualquier archivo interno.
- **Heap grande:** el manifiesto tiene `android:largeHeap="true"`. Esto no soluciona fugas ni elimina límites de memoria y puede ocultar problemas de presión de RAM; debe justificarse con mediciones en dispositivos limitados, especialmente por ONNX, imágenes, listas HLS y descargas.
- **Copia de seguridad:** `backup_rules.xml` y `data_extraction_rules.xml` excluyen explícitamente bases de datos, preferencias, archivos y dominios de almacenamiento del backup/transferencia. Es una política restrictiva coherente con privacidad, pero significa que las preferencias, biblioteca y cola no se restauran automáticamente; confirmar que es el comportamiento esperado antes de cambiarlo.
- **Compatibilidad declarada:** el código Gradle revisado define `compileSdk=35`, `targetSdk=35`, `minSdk=24`, Mobile y TV, y variantes por ABI. La compilación Debug arm64 no valida por sí sola que FFmpeg/yt-dlp y sus bibliotecas nativas estén disponibles y funcionen en las cuatro ABI Release; falta comprobar el contenido real de cada APK y ejecutar pruebas representativas por ABI.
- **Reglas R8/ProGuard amplias:** `app/proguard-rules.pro` conserva paquetes completos de NewPipeExtractor, Media3, LibVLC, youtubedl-android y gran parte de `com.cdgapp.plexoh.data.**`. Esto puede aumentar tamaño y reducir la eficacia de la ofuscación. No se recomienda recortarlas sin verificar reflexión/JNI/Room/Hilt y probar Release; queda como análisis de tamaño y protección, no como error funcional confirmado.
- **Estado de telemetría:** la revisión de manifiesto y dependencias declaradas en el catálogo no demuestra por sí sola ausencia total de telemetría transitiva. Pendiente verificar el árbol de dependencias resuelto y búsquedas de inicializadores/SDKs antes de certificar que no existe analítica.
- No se modificó código funcional en esta pasada. Estas observaciones se agregan como pendientes de revisión/validación y no como defectos ya reparados.


### Auditoría exhaustiva complementaria (2026-12-23, HEAD `7db78aa1ba219cc39bd4dbc35eb67ad21b9ce637`)

Se añadió el informe detallado [`docs/AUDITORIA_EXHAUSTIVA_COMPLEMENTARIA_2026-12-23.md`](AUDITORIA_EXHAUSTIVA_COMPLEMENTARIA_2026-12-23.md), con alcance, niveles de certeza, hallazgos, riesgos y matriz de pruebas. Puntos nuevos/priorizados: publicación Release por defecto en dos workflows manuales, verificación de firma no obligatoria en tres workflows, política incompleta de credenciales por origen en el proxy, fallo lógico del fallback de actualización, límites ausentes en entrada URL, privacidad de informes de diagnóstico, riesgos del servidor LAN, versionCode potencialmente colisionable y archivos huérfanos. La CI #257 pasó, pero no valida Release ni dispositivo físico. No se reparó código funcional ni se ejecutaron workflows de publicación/limpieza.

- **Cancelación de coroutine en reporte de incidencias:** `GitHubIssueReporter.sendIssueToGitHub()` envuelve la llamada en `runCatching`, que también captura `CancellationException`; revisar y propagar cancelación correctamente. Añadido al informe complementario junto con una prueba pendiente.


### Reparación inicial del proxy LAN — 2026-12-23

- **Corregido en código:** `LocalStreamHeaderProxy.kt` ahora combina las cabeceras base y por URL antes de filtrar `Cookie` y `Authorization` cuando el destino no pertenece al origen de confianza en modo tokenizado.
- **Pruebas de regresión añadidas, aún pendientes de CI:** `CastAndProxyTest.kt` incluye casos para credenciales en cabeceras por URL hacia otro origen y para redirección HTTP entre hosts.
- **No marcar como cerrado todavía:** falta que la CI ejecute ambas pruebas; falta verificar los logs y comprobar si OkHttp elimina credenciales en todas las redirecciones relevantes. También faltan casos HLS/DASH, Range/seek y cancelación.
- **Rama afectada:** `Remejoras-Cambios`. No se tocó `main`, no se fusionaron ramas ni se publicó Release.


### Auditoría de seguimiento — fiabilidad de descargas, WebView, red y diagnósticos (2026-12-23; HEAD auditado `d224144be664a11935e9ad93977614a695d5f7a6`)

**Evidencia de CI:** [Debug Test #295](https://github.com/cdg3888/Plexoh-F2/actions/runs/51375637066) terminó con éxito en este HEAD. Pasaron compilación Debug, Lint/análisis estático, Robolectric y pruebas JVM; Release se omitió. Esto no demuestra funcionamiento real de yt-dlp/FFmpeg ni pruebas físicas.

#### Hallazgos nuevos confirmados por lectura de código

- **[P1 — fiabilidad] Finalización de descargas puede perder el archivo anterior.** En `TurboHttpDownloader.kt`, tanto la ruta multihilo como la secuencial hacen `if (destFile.exists()) destFile.delete()` y luego `partFile.renameTo(destFile)`. El resultado de `delete()` se ignora y, si el renombrado falla después de borrar el destino, se puede perder una descarga previa válida. Pendiente: helper de reemplazo con respaldo/rollback y pruebas para fallos de renombrado y destino existente; no se modifica en esta pasada para no introducir una migración de archivos sin pruebas específicas.
- **[P1 — integridad] Metadatos de reanudación no atómicos.** `saveWindowsMeta()` escribe directamente el JSON en el archivo final y silencia errores con `runCatching`; una interrupción puede truncar el archivo y perder el estado de reanudación. `loadOrInitWindows()` detecta JSON inválido y reinicia ventanas, pero no garantiza conservar todo el progreso. Pendiente: escritura temporal + reemplazo seguro y test de JSON truncado/interrupción.
- **[P1 — seguridad WebView] Puente JavaScript accesible desde contenido web.** `PlexohWebView.kt` registra `PlexohShieldBridge` mediante `addJavascriptInterface`. Sus métodos aceptan URLs HTTP(S) y pueden activar callbacks de reproducción interna o alimentar el motor de detección/inspección de streams; no se encontró una comprobación de origen dentro de esos métodos. En WebView, el puente no ofrece por sí solo una garantía de origen confiable. Pendiente: separar las funciones necesarias para scripts propios de acciones sensibles, validar/limitar origen y esquema en el punto de uso y añadir pruebas de llamadas falsificadas desde iframe/página no confiable. No se cambió el puente en esta pasada porque una corrección segura debe coordinar el ciclo de vida de scripts y navegación.
- **[P1 — privacidad] Diagnósticos pueden contener datos sensibles.** `DiagnosticLogger.kt` persiste mensajes, mensajes de excepción y trazas completas en `filesDir` y en `plexoh_pending_issues.json`; no se observa redacción de URLs con query, tokens, cookies, cabeceras o rutas antes de crear/exportar informes. Es almacenamiento local, no evidencia de telemetría. Pendiente: redactor centralizado y pruebas con valores señuelo antes de compartir/exportar.
- **[P2 — seguridad de red] Servidor DLNA escucha en todas las interfaces.** `LanMediaServer.startServer()` crea `ServerSocket(0, 8, InetAddress.getByName("0.0.0.0"))`. La ruta se protege con token aleatorio de 24 bytes codificado Base64URL y el servidor acepta solo GET/HEAD/OPTIONS para esa ruta, pero cualquier equipo que conozca la URL/token dentro de la red puede leer el medio mientras esté activo. CORS `*` parece deliberado para clientes de cast; pendiente verificar cierre en todos los caminos de UI, ciclo de vida, pruebas de token inválido y de Range/seek. No se considera una vulnerabilidad explotable confirmada sin evaluar cómo se distribuye la URL.
- **[P2 — descarga/reanudación] Validación y reintentos.** La descarga secuencial valida el inicio de `Content-Range`, el total cuando se conoce y el tamaño recibido; la multihilo valida rango por segmento y escribe por posiciones. Los tests existentes cubren rangos, fallback cuando el servidor ignora Range y un caso de rango de reanudación incorrecto. Falta probar destino previo, fallo de escritura/renombrado, metadatos corruptos, cancelación real y cambios del recurso remoto entre reintentos.
- **[P2 — normalización de enlaces] Resolución de redirecciones.** `resolveShortShareUrl()` sigue redirecciones HTTP/HTTPS y realiza HEAD y, en ciertos casos, GET con rango. Su entrada se limita a candidatos de enlaces compartidos, lo que reduce el alcance; aun así, falta demostrar que cada salto mantiene el host/esquema permitido y que no puede terminar en destinos locales/privados. Pendiente test de redirección a localhost/IP privada y validación por salto sin romper los enlaces sociales legítimos.
- **[P2 — cabeceras de reproducción]** `PlexohMediaCache.sanitizePlaybackHeaders()` filtra cabeceras de transporte pero conserva `Cookie` y `Authorization`, y la factoría HTTP permite redirecciones entre protocolos. Pendiente verificar en todas las rutas que esas credenciales no se reenvíen a otro origen durante redirecciones; hay cambios previos en `LocalStreamHeaderProxy.kt`, pero no se debe extrapolar su protección a Media3.
- **[P3 — servidor LAN]** `skipFully()` retorna si el stream termina antes de saltar el offset solicitado. En un origen que cambie o entregue menos bytes que el tamaño inicial, la respuesta podría anunciar un rango mayor del que realmente se sirve. Pendiente convertirlo en error explícito y cubrir con un stream truncado.

#### Estado y siguiente secuencia de trabajo

- [x] Reconfirmar HEAD de `Remejoras-Cambios`: `d224144be664a11935e9ad93977614a695d5f7a6`; la ejecución #295 de CI está terminada y no había workflows activos al iniciar esta actualización.
- [x] Inspeccionar los puntos críticos indicados arriba y registrar hallazgos en este maestro.
- [ ] Reparar primero el reemplazo de destino y el guardado atómico de metadatos del downloader, con pruebas de regresión antes de integrar.
- [ ] Auditar y endurecer el puente JavaScript, incluyendo origen/frame y límites de datos blob.
- [ ] Añadir redacción de datos sensibles en diagnósticos sin destruir evidencia útil del error.
- [ ] Probar redirecciones de enlaces compartidos y cabeceras de reproducción entre orígenes.
- [ ] Añadir pruebas del servidor LAN: token incorrecto, Range válido/inválido, stream truncado, cierre y sockets tras salir de la pantalla.
- [ ] Investigar el mensaje `I/O operation on closed file` correlacionando la traza real con el proceso/stream exacto; no atribuirlo a `use` sin stack trace.
- [ ] Revalidar cada cambio en CI y, cuando sea posible, en dispositivo real. La CI no sustituye pruebas físicas de yt-dlp/FFmpeg.
- [ ] No tocar `main`, no fusionar ramas, no publicar Release ni ejecutar workflows de limpieza/cancelación.



### Reconciliación de pendientes contra HEAD 2d36bdeb09975bcce6dc68bde5a00cc04dddd956 (2026-12-23)

Esta sección prevalece sobre estados antiguos solo para los puntos que vuelve a comprobar explícitamente. La inspección fue estática; todavía no se lanzó CI en esta pasada.

#### Hallazgos antiguos que ya tienen corrección visible en el código actual

- [x] **Reemplazo del archivo descargado sin borrar primero el destino válido:** `TurboHttpDownloader.kt` ahora usa `promotePartFileInternal`, respalda el destino anterior, promueve el `.part` y trata de restaurar el respaldo si falla. **Estado:** corrección visible en HEAD; falta confirmar tests/CI actuales y casos reales de fallo de filesystem.
- [x] **Guardado no atómico de metadatos de descarga:** `saveWindowsMeta` delega en `writeMetadataAtomically`, que escribe temporal, sincroniza el descriptor y aplica respaldo/rollback. **Estado:** corrección visible en HEAD; falta validar los casos de interrupción/recuperación mediante pruebas.
- [x] **Fallback de actualización GitHub que podía tratar HTML como APK:** `GitHubAppUpdateManager.kt` ya rechaza presentar la página de Release como URL descargable y emite un error si detecta una versión nueva pero no puede obtener un asset verificable. **Estado:** corrección visible; falta test de 403/429 y redirect.
- [x] **Worker que convertía un error de actualización en éxito:** `AppUpdateCheckWorker.doWork()` devuelve `Result.retry()` cuando `checkForUpdate()` falla. **Estado:** corrección visible; falta testear fallo transitorio, backoff y ausencia legítima de actualización.
- [x] **Acumulación ilimitada de salida FFmpeg:** `MediaTrimmerEngine.kt` recorta el `StringBuilder` con `MAX_FFMPEG_LOG_CHARS`. **Estado:** límite visible; sigue pendiente validar cancelación y terminación del proceso en API 24/25 y casos de stream cerrado.
- [x] **Redacción de diagnósticos:** existe `DiagnosticRedactor.kt`; `DiagnosticLogger.kt` aplica redacción a campos de informes y logs. **Estado:** mitigación visible, no certificación completa. Faltan pruebas con tokens, URLs con credenciales, cookies, query sensibles, trazas y rutas.
- [x] **Workflows manuales con publicación por defecto:** `All in One.yml` y `Apk Debug Release & Test.yml` muestran `publish_release.default: false` en HEAD.
- [x] **Verificación de firma en workflows manuales:** ambos workflows inspeccionados fallan si no existe `apksigner` o si la verificación de un APK falla. El cambio reciente de `release-apk.yml` también hace obligatoria la verificación de firma.
- [ ] **Análisis estático no bloqueante:** los workflows todavía contienen pasos `continue-on-error: true`; revisar cada contexto antes de decidir cuáles deben bloquear. No asumir que CI verde significa Detekt/KtLint sin incidencias.
- [ ] **Comparación de versión yt-dlp:** `YtDlpEngineInitializer.versionsMatch` aún acepta coincidencias por prefijo en ambos sentidos. Sigue pendiente reemplazarla por comparación compatible con formatos reales NIGHTLY y añadir pruebas de prefijos/sufijos.
- [ ] **Puente JavaScript WebView:** las validaciones de URLs y origen de navegación y los límites de Blob están presentes, pero `addJavascriptInterface` sigue exponiendo métodos a contenido cargado en WebView. Falta separar las acciones sensibles y demostrar la política de confianza en el punto de llamada, incluidos iframe/páginas no confiables.
- [ ] **Memoria Blob:** hay límites por transferencia y agregados; el camino de payload directo no queda registrado como transferencia pendiente en `pendingBlobTransfers`. Verificar la concurrencia y el ciclo completo de entrega/guardado para confirmar que el límite agregado cubre todos los payloads simultáneos y que los buffers se limpian ante fallo/destrucción.
- [ ] **Diagnóstico yt-dlp/FFmpeg:** el mensaje `I/O operation on closed file` sigue sin causa raíz confirmada; correlacionar con traza completa y operación exacta antes de atribuirlo.
- [ ] **Pruebas y validación:** esta reconciliación no ejecutó workflows ni pruebas. Antes de una única ejecución agrupada, revisar pruebas de regresión nuevas, todos los workflows relevantes y el estado del árbol de trabajo. No ejecutar workflows de limpieza/publicación; no tocar `main`, no hacer merge ni publicar Release.

#### Próxima secuencia priorizada

1. Revisar los tests actuales de `TurboHttpDownloader`, actualizador, worker, `DiagnosticRedactor` y `PlexohWebView`; distinguir pruebas ya añadidas de huecos reales.
2. Completar la auditoría del puente WebView/Blob y los cambios de credenciales entre orígenes, evitando duplicar correcciones ya integradas.
3. Inspeccionar todos los workflows para eliminar riesgos residuales y confirmar qué checks son bloqueantes, sin despachar ejecuciones.
4. Actualizar este maestro solo cuando cada estado tenga evidencia de código/tests; después ejecutar una sola validación CI agrupada y no-publicadora si los cambios lo justifican.


### Auditoría complementaria: pruebas, WebView, proxy y workflows (2026-12-23)

Revisión estática adicional de archivos de producción, tests y workflows en HEAD tras la reconciliación anterior. No se ejecutaron pruebas ni Actions en esta pasada.

#### Cobertura de pruebas encontrada

- [x] `TurboHttpDownloaderTest.kt` incluye pruebas para metadatos atómicos, preservar el destino si falla la promoción, recuperar un backup y rechazar Content-Range inválido. Esto confirma que no corresponde volver a crear esas mismas pruebas.
- [x] `DiagnosticRedactorTest.kt` cubre Authorization, cookies, asignaciones comunes de secretos, parámetros de URL sensibles y credenciales en la autoridad de URL.
- [x] `ConcurrencyAndUpdaterTest.kt` incluye selección de asset arm64, rechazo de ABI/flavor no compatible, tamaño del APK y SHA-256.
- [x] `CastAndProxyTest.kt` incluye pruebas de redirecciones cross-origin y eliminación de Authorization/Proxy-Authorization en el proxy.
- [ ] **Actualizador:** la prueba existente no demuestra el comportamiento del fallback HTML con 403/429 ni todos los redireccionamientos de la página de releases. Añadir pruebas específicas solo si no existen en el resto del archivo.
- [ ] **Worker:** todavía falta confirmar una prueba directa de `AppUpdateCheckWorker` que asegure `Result.retry()` ante fallo y `Result.success()` ante ausencia legítima de actualización.
- [ ] **yt-dlp:** `versionsMatch` aún admite coincidencia por prefijo (`startsWith` en ambos sentidos); puede confundir versiones con sufijos/prefijos. Sustituir por comparación versionada apropiada y pruebas de formatos estables/nightly.
- [ ] **WebView/Blob:** no se encontró un test unitario llamado `PlexohWebViewTest.kt`; las pruebas de URL cubren origen y URLs maliciosas, pero no prueban el ciclo de vida del puente JavaScript, cuotas Blob, destrucción o contenido en iframe. Confirmar el árbol completo de tests antes de concluir que no existe cobertura equivalente.

#### Hallazgos del puente JavaScript

- [ ] `PlexohWebView.kt` registra `PlexohShieldBridge` con `addJavascriptInterface` mientras permite navegación web general y JavaScript. La validación de argumentos HTTP(S) evita algunos esquemas peligrosos, pero **no autentica qué frame/origen invoca la interfaz**. Un sitio o iframe no confiable puede llamar los métodos expuestos con URLs HTTP(S) arbitrarias, registrar eventos o solicitar acciones de reproducción. Requiere diseño específico de aislamiento/validación por origen; no retirar la interfaz sin reemplazar las funciones de detección que necesita el navegador.
- [!] **Hueco confirmado de cuota Blob agregada:** el puente valida payload directo frente a `pendingBlobTransfers`, pero inmediatamente lo entrega al callback; `BrowserScreen.kt` llama a `viewModel.startBlobDownload`, que lanza una coroutine en `viewModelScope` y conserva la cadena codificada hasta decodificarla/guardar. El contador no incluye esos trabajos ya encolados, por lo que varias llamadas directas pueden acumular cadenas y arrays decodificados fuera del límite agregado. El JS limita cada Blob a 24 MB, pero no limita el número de trabajos simultáneos. Corregir con contabilidad de payloads activos liberada desde un callback Kotlin de finalización (incluido error/cancelación), o con una cola de un solo trabajo; añadir prueba de concurrencia y limpieza.
- [x] Los buffers pendientes se limpian en `clearPendingBlobs()`, y la ruta de destrucción/limpieza invoca ese método; confirmar que todos los caminos de descarte y recreación de WebView lo llaman.

#### Proxy local / servidor LAN

- [x] `LocalStreamHeaderProxy` limita línea de solicitud y cabeceras, restringe métodos y tamaño de cola, cierra sockets activos al detenerse y sigue redirecciones manualmente, retirando Cookie/Authorization/Proxy-Authorization al cambiar de origen.
- [x] La combinación de cabeceras base y por-URL se realiza antes de filtrar credenciales en modo LAN, evitando que las cabeceras adicionales vuelvan a introducir Cookie/Authorization después del filtrado.
- [ ] El proxy local sin token sigue configurado para reproducción local con CORS `*`; revisar modelo de amenaza: el servidor enlaza a loopback por defecto, pero un sitio web abierto en el mismo dispositivo podría intentar solicitudes al endpoint local. Verificar token, comprobación de origen/Host y alcance de las URLs registradas antes de modificar compatibilidad con reproductores.
- [ ] En `LanMediaServer`, CORS `*` es intencional para clientes de la LAN; documentar por qué no se exponen credenciales en la URL y comprobar que el token de acceso no se incorpora a logs, páginas de error o referencias HTTP.
- [ ] El lector de líneas del proxy devuelve una línea parcial al recibir EOF; los validadores posteriores parecen rechazar solicitudes incompletas, pero falta test explícito de EOF truncado en request line y cabeceras.
- [ ] Verificar compatibilidad de encabezados duplicados y case-insensitive en las cabeceras upstream; los encabezados HTTP no distinguen mayúsculas/minúsculas. El manejo de Range entrante ya busca sin distinguir mayúsculas.

#### Workflows

- [x] Los workflows manuales inspeccionados `All in One.yml` y `Apk Debug Release & Test.yml` declaran `publish_release.default: false`; la publicación depende de `inputs.publish_release == true`.
- [x] El workflow de CI principal tiene verificación explícita de firma Release; no se ejecutó.
- [ ] En `All in One.yml` y `Apk Debug Release & Test.yml`, los pasos de lint y Detekt/KtLint usan `continue-on-error: true`. Por tanto, un workflow verde puede ocultar fallos de análisis estático. Cambiar a bloqueante tras separar tareas obligatorias de informes opcionales y revisar resultados esperados; no debilitar las pruebas.
- [ ] Los workflows usan `cancel-in-progress: true` salvo el workflow dedicado de Release. No es por sí solo un defecto, pero puede cancelar una validación anterior de la misma concurrencia; mantenerlo en mente al planificar una única ejecución agrupada.
- [ ] No lanzar `release-apk.yml` como validación: está destinado a publicar desde `main`. No modificar `main`, no fusionar ramas y no publicar Release durante esta auditoría.

#### Próximas tareas concretas

1. Seguir el callback `onBlobDownloaded` hasta el almacenamiento final para confirmar límites de memoria y limpieza real.
2. Revisar las pruebas restantes dentro de `ConcurrencyAndUpdaterTest.kt` y `CastAndProxyTest.kt` para evitar duplicados y detectar huecos de 403/429, worker y EOF truncado.
3. Resolver la estrategia segura del puente JavaScript antes de tocar su exposición global.
4. Corregir comparación de versiones yt-dlp con tests de regresión.
5. Decidir qué análisis estático debe bloquear CI y modificar solo los workflows de validación; luego planificar una ejecución agrupada, no publicadora.


### Confirmación de la auditoría Blob (2026-12-23)

- [!] Se siguió el flujo completo `PlexohJavascriptBridge.onBlobDataDownloaded/onBlobChunkCompleted → BrowserScreen.kt → BrowserViewModel.startBlobDownload → saveEncodedLocalDownload`. El guardado se ejecuta en coroutine asíncrona y conserva el payload base64 hasta decodificarlo. Como el puente solo suma buffers aún presentes en `pendingBlobTransfers`, las transferencias que ya llegaron al callback dejan de contarse mientras el trabajo sigue vivo. **Esto sí es un hueco real de límite agregado de memoria**, no una mera sospecha. Todavía no se modificó el código de producción ni se ejecutaron pruebas.
- [ ] La corrección debe cubrir tanto los payloads directos como los transferidos por chunks, liberar la cuota exactamente una vez en éxito/error/cancelación y no confiar en un mensaje de liberación enviado por JavaScript.
- [ ] Añadir pruebas de concurrencia para que el total de payloads en procesamiento no exceda el presupuesto y para que un fallo/liberación no deje la cuota bloqueada.


### Correcciones aplicadas tras auditoría de memoria Blob, actualizador y CI (2026-12-23)

Correcciones implementadas en la rama `Remejoras-Cambios`. Los commits de código activaron automáticamente el workflow `Debug Test`; la ejecución más reciente identificada es la #344 (run ID `51440232094`) y estaba en cola al actualizar esta sección.

- [x] **Cuota Blob durante guardado asíncrono:** el puente ahora reserva el tamaño del payload mientras el guardado está activo y lo libera mediante callback idempotente al terminar o cancelarse la coroutine. Los payloads directos y los chunks comparten el límite agregado, incluyendo los trabajos ya aceptados. La limpieza del WebView elimina buffers pendientes, pero no libera cuotas de trabajos que aún siguen guardándose.
- [x] **Validación de URL en detección JS:** `onJsMediaDetected` utiliza el validador HTTP(S) estricto en lugar de aceptar cualquier cadena que empiece por `http`.
- [x] **Reproducción interna automática:** ahora solo acepta medios del mismo origen que la página actual. Las URL de CDN de otro origen dejan de activar la reproducción interna automática; siguen disponibles mediante la selección nativa de streams detectados. Esta mitigación reduce el riesgo, pero no autentica por completo el frame que llama a `JavascriptInterface`.
- [x] **Comparación yt-dlp:** eliminada la igualdad por prefijo; ahora compara identificadores normalizados exactos, incluyendo tags convencionales `v` y `refs/tags/`.
- [x] **Pruebas de regresión:** añadidas pruebas para comparación exacta de versiones yt-dlp, rechazo de prefijos y política de origen para reproducción interna. Añadida prueba del fallback del actualizador ante HTTP 403/429, verificando que una página de Release nunca se convierte en URL instalable de APK.
- [x] **CI estático bloqueante:** se retiró `continue-on-error: true` de Android Lint y de Detekt/KtLint/Kover en los workflows `All in One.yml`, `Apk Debug Release & Test.yml` y `android-ci Compilación y Pruebas.yml`. También se quitó el `|| true` que ocultaba un fallo al enumerar tareas Gradle.
- [ ] **Validación requerida:** revisar el resultado de la ejecución automática #344 (`51440232094`) y corregir cualquier fallo. No se despachó manualmente un workflow ni se publicó una Release; el evento push disparó CI automáticamente.
- [ ] **Riesgo residual WebView:** `JavascriptInterface` no expone el origen/frame invocador. La restricción de reproducción interna es una mitigación, no una solución general de autenticación del puente. Una solución completa requiere migrar las comunicaciones a una API que aporte origen/frame verificable o retirar las acciones nativas sensibles de la interfaz global.
- [ ] **Worker de actualizaciones:** queda pendiente una prueba directa de `AppUpdateCheckWorker.doWork()` para error transitorio/retry y ausencia legítima de actualización; el comportamiento de producción ya devuelve `Result.retry()` cuando falla `checkForUpdate()`.


### Seguimiento adicional de auditoría — 2026-12-23

- [x] Limitar la memoria consumida al leer playlists HLS en el proxy local: máximo 2 MiB; si se supera, responder HTTP 413. Prueba añadida para playlist sobredimensionada.
- [x] Rechazar cabeceras HTTP incompletas en el proxy local con HTTP 400 y cubrir el EOF inesperado con una prueba de socket.
- [x] Hacer cancelable la copia de archivos `content://` al staging de MediaTrimmerEngine; comprobar cancelación por bloques, sincronizar la escritura y eliminar el temporal si falla o se cancela.
- [x] Evitar registrar en diagnósticos la ruta completa cuando se rechaza una fuente remota, ya que podría contener tokens o parámetros sensibles.
- [ ] Validar estas modificaciones con el workflow CI correspondiente; no marcar como validadas hasta que compile y pasen las pruebas.
- [ ] Resolver la autenticación de origen/frame del puente JavaScript de WebView con un diseño compatible con los niveles de Android admitidos.


### Seguimiento de auditoría — robustez de playlists HLS (2026-12-23)

- [x] Detectado que el reescritor HLS podía lanzar una excepción al intentar registrar referencias no HTTP(S), por ejemplo una URI `data:` dentro de un atributo `URI=`; el manejador exterior podía cerrar la conexión sin devolver una playlist válida.
- [x] El reescritor ahora solo registra referencias HTTP(S) con host válido; conserva las referencias no HTTP(S) o malformadas y continúa procesando el resto de la playlist.
- [x] Añadida prueba de regresión para una playlist con URI `data:` y un segmento HTTP normal.
- [ ] Confirmar el resultado de CI para este cambio antes de marcar la corrección como validada.


### Auditoría del servidor multimedia LAN — cabeceras truncadas (2026-12-23)

- Hallazgo: si el cliente cerraba el flujo antes de terminar las cabeceras HTTP, `LanMediaServer` retornaba sin enviar respuesta; el proxy local ya tenía comportamiento explícito HTTP 400 para el mismo caso.
- Corrección: el servidor LAN ahora devuelve `400 Bad Request` cuando encuentra EOF inesperado durante la lectura de cabeceras. No modifica la política CORS ni la autenticación por token.
- Prueba de regresión Robolectric/socket añadida para iniciar el servidor con un archivo temporal, truncar las cabeceras y comprobar HTTP 400.
- [ ] Validar este cambio con GitHub Actions; hasta que termine CI, la corrección y el test no se consideran verificados.
- Pendiente separado: evaluar la exposición CORS del token de transmisión y endurecer el puente JavaScript WebView; no se consideran resueltos por esta corrección.


### Seguimiento CI — prueba de cabeceras truncadas LAN (2026-12-23)

- La ejecución #354 (`51448859678`) detectó un fallo en la prueba nueva, no en la compilación: el test asumía que la URL LAN se podía parsear como URI con host IPv4/IPv6 convencional y obtenía puerto `-1` en el entorno Robolectric.
- [x] Ajustar la prueba para extraer el puerto anunciado y conectar por loopback sin depender del formato IPv6 del host publicado.
- [ ] Revalidar la prueba Mobile/TV y todo el workflow después de este ajuste. El resultado anterior de CI sigue siendo fallido y no debe presentarse como aprobado.
