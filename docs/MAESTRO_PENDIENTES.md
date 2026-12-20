# PLEXOH-F2 — MAESTRO ÚNICO DE PENDIENTES, MEJORAS Y VALIDACIÓN

Fecha de consolidación: 2026-12-20

## Propósito y reglas de trabajo

Este documento consolida los requisitos y las tareas que estaban dispersos en los TXT de `public/assets/aistudio/` y los pendientes ya identificados en el proyecto. Es la fuente única de seguimiento; no implica que las soluciones propuestas en los TXT estén aplicadas ni que los diagnósticos antiguos sigan siendo correctos.

- Trabajar sobre el repositorio y rama reales de **Plexoh-F2**. Varios TXT mencionan Plexoh-F1; esos requisitos se tratan como pistas por validar, no como evidencia directa.
- Antes de editar, inspeccionar código actual, llamadas, dependencias y qué archivos entran realmente en el build.
- No ejecutar builds/Gradle localmente. Compilaciones, tests y análisis se hacen en GitHub Actions.
- No inventar APIs, resultados, líneas, causas raíz ni pruebas. Distinguir confirmado, probable y pendiente.
- Cambios mínimos, sin refactorizaciones amplias ni actualizaciones de Kotlin/Gradle/AGP/SDK/dependencias salvo incompatibilidad probada y autorización.
- No eliminar pruebas ni debilitar aserciones para conseguir verde.
- Preservar funciones que ya funcionan. No fusionar a `main`, publicar releases ni cancelar ejecuciones sin autorización explícita.
- La campana de HomeScreen sigue reservada exclusivamente a CaptureQueue/descargas compartidas.
- No incluir `githubDiagnosticToken` en exportaciones de preferencias ni exponer tokens, cookies, URLs privadas o rutas personales en logs.
- Una tarea solo se marca completa con evidencia del código y validación apropiada. Pruebas unitarias no sustituyen las pruebas físicas.

## 0. Estado conocido de CI / entrega

- [x] La ejecución [Validación completa sin publicar #7](https://github.com/cdg3888/Plexoh-F2/actions/runs/50664151678) había pasado tests unitarios Mobile/TV y Android Lint en la última inspección registrada.
- [x] APK Debug Mobile/TV se había compilado y el artefacto se había subido.
- [ ] Confirmar resultado final de la fase Release móvil firmada, verificación de firma y artefacto Release.
- [ ] Verificar que los reportes y artefactos se puedan descargar y que correspondan al SHA esperado.
- [ ] Si aparece OOM durante Release, identificar el paso, heap y concurrencia reales antes de ajustar memoria. No confundir OOM de build con fallo de tests.
- [ ] Revisar permisos, secretos y limpieza del keystore temporal en éxito y fallo.
- [ ] Mantener el workflow de validación sin publicación separado de cualquier workflow que publique.
- [ ] Revisar PR #2 en borrador: https://github.com/cdg3888/Plexoh-F2/pull/2. No fusionar sin autorización.
- [ ] Limpiar los `System.err.println` de diagnóstico temporal del Turbo HTTP Downloader o sustituirlos por logging apropiado.
- [ ] Ejecutar validación completa desde GitHub Actions tras cambios: tests Mobile/TV, Lint, Debug Mobile/TV y Release móvil si hay secretos válidos.
- [ ] Registrar SHA del código probado, variantes APK, versionCode/versionName, artefacto, firma y checksum.

## 1. Karaoke Studio — prioridad alta: memoria, cancelación y duplicados

Contexto observado por el usuario: el modelo IA se descarga y comienza el trabajo, luego el teléfono se queda sin memoria, Android cierra la app y aparece «Proceso de Karaoke interrumpido». También se reportó que al volver a la app podía iniciarse otra instancia para el mismo archivo. No considerar resuelto solo por tests.

- [ ] Seguir el flujo real desde selección de audio → ViewModel/UI → Scheduler → Worker → descarga/validación del modelo → ONNX → FFmpeg/fallback → publicación del resultado.
- [ ] Capturar/analizar logs de dispositivo y distinguir OOM, cancelación de WorkManager, excepción ONNX/nativa, timeout, error de red y muerte de proceso.
- [ ] Revisar `KaraokeStudioWorker.kt`, `KaraokeWorkScheduler.kt`, `OnnxStemSeparatorEngine.kt`, `MdxNetAudioProcessor.kt`, `KaraokeBridgeModule.kt`, `KaraokeBridges.kt`/`FfmpegBridge.kt`, `KaraokeStudioViewModel.kt`, UI y puntos de entrada.
- [ ] Medir picos de RAM/CPU y asignaciones duplicadas en audio, tensores, FFT, resultados y modelo. Optimizar con mediciones, no sustituir algoritmos a ciegas.
- [ ] Revisar cierre de sesión ONNX, SessionOptions, tensores, buffers, streams, conexiones HTTP, procesos FFmpeg y archivos temporales en éxito, error y cancelación.
- [ ] Comprobar que la descarga del modelo sigue redirecciones CDN cuando corresponde, tiene timeout apropiado, valida contenido/tamaño real, escribe a .tmp y renombra atómicamente; conservar el motivo real de fallo. No adoptar umbrales/URLs antiguos sin verificar el modelo correcto.
- [ ] Verificar que el fallback FFmpeg sea funcional y seguro si ONNX falla; corregir el valor mínimo de `stereotools mlev` si el filtro actual usa un valor inválido. El valor sugerido históricamente fue 0.015625 en vez de 0.001, pero comprobar contra la versión real de FFmpeg.
- [ ] Corregir lectura de `DirectFloatBuffer`: no asumir que `.array()` está soportado; copiar con `rewind()`, `remaining()` y `.get(...)` si el código actual lo requiere.
- [ ] Revisar FFT del modelo MDX: el requisito histórico especifica N_FFT=6144 y bins compatibles; comprobar la arquitectura/modelo real antes de cambiar Bluestein/Cooley-Tukey o zero-padding.
- [ ] Reducir presión de memoria mediante procesamiento por bloques, reutilización de buffers y liberación temprana sin alterar silenciosamente calidad/salida.
- [ ] Limitar hilos ONNX/CPU de forma medida y permitir cancelación cooperativa entre bloques; comprobar si NNAPI/NPU está soportado y no asumir aceleración.
- [ ] Evitar reintentos infinitos y bucles de reencolado. Propagar CancellationException; no convertir cancelación en éxito ni reintentar indefinidamente.
- [ ] Evitar trabajos duplicados: clave única estable por archivo/operación/formato; una petición idéntica activa debe observarse/reutilizarse y no reiniciarse; trabajos diferentes legítimos deben seguir permitidos.
- [ ] Auditar usos de ExistingWorkPolicy.REPLACE/KEEP y todos los puntos de entrada; no usar una política global que cancele trabajos legítimos.
- [ ] Al volver a la app, recuperar y observar WorkInfo existente sin encolar de nuevo. Mostrar etapa/progreso real, estados terminales y permitir cancelar el ID correcto.
- [ ] Activar foreground service/notificación correctamente según versión Android y manifiesto, si aplica al diseño actual; limpiar notificaciones huérfanas.
- [ ] Comprobar escritura final en MediaStore/Downloads: URI correcta, output stream no nulo, escritura verificada, limpieza si falla e indexación antes de declarar éxito.
- [ ] Revisar entradas remotas/locales: no tratar URL https como ruta local; soportar descarga remota solo si existe un mecanismo seguro compatible; de lo contrario dar error terminal claro.
- [ ] Investigar `InvalidTestClassError` histórico de `KaraokeStudioWorkerAndSchedulerTest.kt` y los seis casos que observaban ENQUEUED al vencer el timeout; determinar configuración WorkManager/Robolectric/looper/dispatchers sin añadir idle() a ciegas.
- [ ] Añadir/mantener pruebas de duplicados, trabajos distintos, cancelación FFmpeg/HTTP, limpieza, fallo terminal, sanitización, progreso/recuperación UI y escritura/indexación.
- [ ] Probar finalmente en dispositivo Android real con RAM limitada. Sin esta prueba, mantener la tarea abierta.

## 2. YouTube Hub, Shorts, yt-dlp y descargas

- [ ] Auditar inicialización y actualización de yt-dlp, caché y resolución de URLs para explicar la carga lenta observada.
- [ ] Verificar si se hacen dos comprobaciones de actualización en el mismo arranque; evitar duplicación solo si el código actual lo confirma.
- [ ] Revisar errores anti-bot de NewPipe (`SignInConfirmNotBotException`), cooldown y fallback controlado a yt-dlp/YouTube Web Sniffer. Respetar controles de la plataforma, sin reintentos agresivos ni evasiones.
- [ ] En descargas, revisar fallback ante 403/429 y cookies/cabeceras únicamente mediante mecanismos ya autorizados y existentes. El usuario informó que descargas de YouTube/Shorts funcionaban; preservar esa capacidad.
- [ ] Revisar el límite rígido de 60 elementos en `fetchYouTubeHubCategory`; implementar paginación adicional si falta, deduplicación, continuidad de posición y tratamiento de errores/reintentos.
- [ ] Localizar y verificar `fetchRelatedRecommendations(...)` y el encadenamiento de `ShortPlaybackSources.relatedItems`; no garantizar un feed infinito ni cantidad fija si la fuente no la proporciona.
- [ ] Revisar el orden de fuentes: InnerTube/Web Shorts antes del fallback lento yt-dlp cuando el código y la disponibilidad lo permitan.
- [ ] Implementar/verificar precarga N+1/N+2 mediante `preload(...)`, con concurrencia limitada (históricamente Semaphore(2)), cancelación y límites de memoria/red.
- [ ] Revisar `ShortsViewModel.loadNextPage()`, historial de semillas vistas, exclusión de URLs ya mostradas y recuperación cuando la página no devuelve elementos nuevos.
- [ ] Revisar chips/filtros dinámicos propuestos: Para ti, En vivo, Música y Más de autor; confirmar UX y fuentes antes de implementar.
- [ ] Revisar `YouTubeHubMiniBar`: progreso position/duration, Play/Pause, botón Siguiente y sincronización.
- [ ] Auditar coordinación de `PlexohPlaybackService` y `YouTubeHubPlaybackService` para evitar sesiones duplicadas, audio cortado o servicios compitiendo al cambiar de pantalla, rotar, volver atrás o cerrar.
- [ ] Verificar que Shorts/Hub recuperen reproducción y feed al cambiar de ciclo de vida sin perder posición.
- [ ] Probar Hub y Shorts por separado y juntos; incluir recomendaciones, precarga, paginación, errores de extracción y regresión de descargas.

## 3. Chromecast, Cast, DLNA, proxy local y FFmpeg

- [ ] Auditar `GoogleDlnaScreencastProvider.kt`, `LanMediaServer.kt`, `DlnaCompatibilityTranscoder.kt`, `LocalStreamHeaderProxy.kt` y `YouTubeHubPlaybackManager.kt`.
- [ ] Diagnosticar reportes históricos de archivos locales con solo audio o reproducción trabada; inspeccionar códecs/contenedores reales antes de decidir transcodificación.
- [ ] Detectar compatibilidad de Chromecast (contenedor, H.264/AVC, perfil/bit depth, AAC/MP3); transcodificar solo cuando sea necesario y confirmar que el binario FFmpeg integrado realmente se puede ejecutar.
- [ ] Verificar inicialización de YoutubeDL/FFmpeg, `LD_LIBRARY_PATH`, `TMPDIR`, captura de stdout/stderr, timeout, cancelación y terminación del proceso. Evitar `waitFor()` bloqueado por streams sin consumir.
- [ ] Gestionar proceso activo sin cancelar procesos de otra solicitud; limpiar archivos de transcodificación en éxito, fallo y cancelación.
- [ ] Verificar soporte HTTP Range (206, Content-Range, Accept-Ranges) y CORS en servidor LAN.
- [ ] Revisar YouTube/Shorts en Cast: seleccionar stream muxed compatible cuando exista; no enviar videoOnly sin audio. Si no existe variante compatible, mostrar error claro o usar fallback soportado.
- [ ] Revisar proxy para streams con headers necesarios, sin exponer cookies/tokens; confirmar que la URL del proxy sea accesible por el dispositivo receptor.
- [ ] Revisar HLS: contentType, TS/fMP4, LIVE/BUFFERED correcto; reescritura de playlists relativas/absolutas, segmentos y claves en proxy cuando corresponda.
- [ ] Registrar fallos de Cast con código útil en DiagnosticLogger sin datos sensibles.
- [ ] Añadir pruebas de rango HTTP, manifiestos HLS, reescritura del proxy y enrutamiento de compatibilidad de códecs.
- [ ] Probar Chromecast/dispositivo real cuando esté disponible; no marcar como validado por compilación solamente.

## 4. Navegador, WebView, Sniffer y selectores HTML

- [ ] Investigar el crash histórico al abrir HTML `<select>` con Resources$NotFoundException y LeakCanary/RootViewWatcher. Confirmar causa en código y logs actuales antes de quitar una dependencia.
- [ ] Auditar ciclo de vida de `PlexohWebView`, `PlexohWebViewController`, `BrowserScreen` y BrowserViewModel.
- [ ] Evitar que volver del Sniffer destruya/recree WebView y recargue la página innecesariamente; preservar URL, historial, formularios, cookies y autenticación.
- [ ] Pausar/reanudar WebView al navegar temporalmente y destruir solo al cerrar pestaña o liberar su dueño real.
- [ ] Comprobar que `loadUrl` no se repita si la URL ya está cargada, sin impedir recargas explícitas ni navegación nueva.
- [ ] Probar selector HTML, navegación, pestañas, back, Sniffer y retorno; verificar que no haya regresiones.

## 5. AdGuard / DoH / protección web y privacidad

- [ ] Revisar `AdGuardDohResolver.parseDnsAResponse`: tratar RCODE 3/NXDOMAIN según semántica de bloqueo esperada, con pruebas.
- [ ] Deduplicar consultas DNS concurrentes in-flight solo si la implementación actual lo necesita; asegurar cleanup ante éxito/error/cancelación.
- [ ] Revisar solicitudes fetch/XHR de terceros en `PlexohWebView.shouldInterceptRequest` y modos DoH; no debilitar el bloqueo ni bloquear dominios legítimos sin regla.
- [ ] Registrar eventos bloqueados con motivo/URL sanitizada y sin datos privados.
- [ ] Revisar modos de protección, fallback DoH y errores de red.
- [ ] Confirmar que no se añadan telemetría/analítica/tracking no solicitados.

## 6. Biblioteca, miniaturas y procesos multimedia

- [ ] Revisar `RoomLibraryRepository.regenerateThumbnails` para categoría AUDIO y flujo de carátulas.
- [ ] Implementar/validar extracción de portada embebida y fallback FFmpeg para audio si falta.
- [ ] Revisar procesos FFmpeg en extractores: consumir output/error sin bloquear, cerrar streams, timeout y terminar proceso en cancelación.
- [ ] Probar miniaturas de video/audio, ausencia de portada, archivos corruptos y limpieza de temporales.

## 7. Reproductor, pantalla completa, rotación y audio fantasma

- [ ] Auditar MainActivity/AndroidManifest y componentes del reproductor; confirmar cómo se maneja el cambio de orientación antes de tocar configChanges.
- [ ] Verificar que modo normal y fullscreen compartan una única instancia propietaria de ExoPlayer/LibVLC/Media3 cuando corresponda.
- [ ] Corregir recreación de Surface o audio residual al rotar, salir de fullscreen, cambiar de video o abandonar el reproductor.
- [ ] Preservar posición, volumen y mute; no llamar release() a un player que sigue perteneciendo a un componente activo.
- [ ] Restaurar barras del sistema/orientación en todos los caminos de salida, incluido dispose y navegación inesperada.
- [ ] Probar portrait → landscape → portrait, fullscreen, cambio de video, back, reproducción consecutiva y audio en segundo plano según el comportamiento esperado.

## 8. Actualizaciones de la app y notificaciones

- [ ] Auditar `SettingsViewModel.checkForAppUpdate()`: usar try/finally para resetear estado de carga ante éxito, error o cancelación.
- [ ] Revisar botón de Ajustes: texto dinámico y spinner mientras busca, botón deshabilitado durante la consulta.
- [ ] Verificar persistencia de `lastNotifiedAppVersion`, `lastAppUpdateCheckMillis` y `pendingAppUpdateToastVersion` si esas claves existen en la versión real.
- [ ] Verificar Worker periódico de actualización (frecuencia histórica de 3 días, red conectada, unique work KEEP), canal de notificación y permiso POST_NOTIFICATIONS.
- [ ] Evitar notificaciones duplicadas si el usuario ya ve la versión en Ajustes; Toast al volver a primer plano solo una vez.
- [ ] Evitar consultas demasiado frecuentes a GitHub/API; comprobar la limitación temporal antes de buscar.
- [ ] Mostrar “Descargar e instalar” solo para una URL APK segura válida; para URL web fallback mostrar abrir release.
- [ ] Comprobar compatibilidad de permisos foreground service (incluido CONNECTED_DEVICE si realmente requerido por target SDK y uso Cast).
- [ ] Verificar consistencia de preferencias, ViewModel y UI, sin imports/variables sin usar.

## 9. Diagnóstico forense y reporte de errores a GitHub

- [ ] Auditar `DiagnosticLogger`: captura de archivo/método/línea del primer frame de la app, stacktrace, origen y metadatos técnicos mínimos.
- [ ] Persistir cola limitada de incidentes (históricamente 25) en almacenamiento privado, con lectura reactiva y eliminación individual; limpiar al borrar registros.
- [ ] Verificar crash handler, logging síncrono/seguro y que nunca cause otro crash.
- [ ] Conectar errores silenciosos de Karaoke/FFmpeg/ONNX al diagnóstico central sin acoplar módulos incorrectamente.
- [ ] Revisar `GitHubIssueReporter`: POST a API oficial, manejo de errores, título/cuerpo truncado, labels y URL de Issue.
- [ ] El token de GitHub debe estar oculto en UI, tener mínimo privilegio, no aparecer en logs, exportaciones, issues ni backups; permitir al usuario configurarlo y revocarlo.
- [ ] Reportar solo con acción explícita del usuario; borrar el incidente local únicamente tras confirmar éxito del envío.
- [ ] Sanitizar stacktraces, títulos, rutas, URLs, cookies y metadatos para evitar información privada.
- [ ] Probar errores con/sin token, API 401/403/429, fallo de red, issue exitoso y limpieza de cola.

## 10. WorkManager, JUnit, Robolectric y estabilidad de tests

- [x] Correcciones anteriores de WorkManager tests están incorporadas en la rama de trabajo según el historial.
- [x] Tests unitarios Mobile/TV y Lint pasaron en la ejecución #7 según el último estado registrado.
- [ ] Revisar `KaraokeWorkScheduler.kt`, enqueue único y carrera de observación de IDs/resultados.
- [ ] Verificar WorkManagerTestInitHelper, executor/scheduler de prueba, dispatchers, Main looper y aislamiento entre pruebas.
- [ ] No añadir idle()/runBlocking ni cambios al scheduler a ciegas; demostrar causa raíz.
- [ ] Mantener comprobaciones reales de cancelación, limpieza, sanitización, estados terminales e idempotencia.
- [ ] Ejecutar/repetir pruebas pertinentes en Actions y registrar por separado pruebas omitidas, fallidas y pasadas.

## 11. Turbo HTTP Downloader

- [ ] Auditar respuestas HTTP 206, Content-Range, bytes recibidos, longitudes y rangos inválidos.
- [ ] Probar servidor que ignora Range, rangos parciales inconsistentes, fallback secuencial, retry y timeout.
- [ ] Confirmar reanudación/limpieza de parciales sin corromper el archivo final.
- [ ] Revisar concurrencia, cancelación, cierre de conexiones y uso de memoria/almacenamiento.
- [ ] Conservar tests Robolectric pertinentes para APIs Android no disponibles en unit tests JVM.
- [ ] Retirar diagnósticos temporales al cerrar la depuración.

## 12. Seguridad, arquitectura y compatibilidad

- [ ] Verificar minSdk/targetSdk/compileSdk, Java/Kotlin, Gradle, plugins y dependencias reales antes de cualquier cambio; no asumir valores de los TXT antiguos.
- [ ] Comprobar compatibilidad Android API 24/25 y API 26+ de destrucción de procesos y APIs de sistema.
- [ ] Confirmar MVVM/Hilt y ownership de recursos, evitar cambios fuera del módulo activo.
- [ ] Verificar permisos de almacenamiento, notificaciones y foreground service según APIs realmente usadas.
- [ ] Confirmar secretos y tokens excluidos de exportaciones/logs; evitar secretos hardcodeados.
- [ ] Confirmar que `ConcurrencyAndUpdaterTest` o pruebas equivalentes siguen rechazando ABI incompatible si el proyecto conserva esa política.
- [ ] Revisar Detekt/Ktlint y reportes Lint en Actions; no actualizar herramientas solo para silenciar advertencias.

## 13. Auditoría de que el APK instalado corresponde al código esperado

- [ ] Registrar SHA de `main`, SHA del commit de build, rama, evento y workflow.
- [ ] Confirmar variante móvil/TV, applicationId, versionCode/versionName, nombre/ruta de APK y artefacto descargado.
- [ ] Determinar si el workflow almacena artefacto o publica una Release; no confundir ambos.
- [ ] Verificar firma y compatibilidad de actualización con instalación existente, sin desactivar la firma.
- [ ] Comprobar si cambios solicitados realmente están en el commit que generó el APK.
- [ ] Auditar los nueve grupos históricos de mejoras: crash selector WebView; anti-bot/fallback y doble update yt-dlp; Hub/Shorts; transcodificación Cast; bucle Karaoke; fullscreen/audio fantasma; retorno del Sniffer; DoH/NXDOMAIN; carátulas de audio.
- [ ] Crear una matriz por requisito: estado, evidencia, archivo/función, causa, cambio, prueba y verificación física pendiente.

## 14. Orden de trabajo recomendado

1. Confirmar estado final de CI/Release #7 y artefactos.
2. Auditar Karaoke por memoria/duplicados/cancelación; separar diagnóstico estático de prueba en dispositivo.
3. Auditar YouTube Hub/Shorts y protección de descargas.
4. Auditar Cast/DLNA/HLS y FFmpeg.
5. Auditar WebView/Sniffer/selectores.
6. Auditar DoH, biblioteca y carátulas.
7. Auditar fullscreen/audio fantasma.
8. Auditar actualizaciones y diagnóstico forense.
9. Cerrar pruebas del downloader y WorkManager.
10. Ejecutar regresión integrada, verificar APK/SHA/firma y actualizar el estado de cada requisito.

No iniciar automáticamente la siguiente fase si el trabajo requiere decisión o autorización; mantener una cola priorizada y registrar bloqueos.

## Registro de fuentes consolidadas

Se leyeron los 14 TXT que estaban en `public/assets/aistudio/`:
- `a_realizar_5b3f07b2.txt`
- `cambios_update_mejoras_8c0c2553.txt`
- `karaoke_promt_131c0950.txt`
- `p1_1c3a68d4.txt`
- `p2_64866b20.txt`
- `p3_4ffe8325.txt`
- `plan2_0366d957.txt`
- `plan3_d1711383.txt`
- `plan4_25951893.txt`
- `plan_bcd1d047.txt`
- `promt2_59c474d8.txt`
- `pv_3ac943bc.txt`
- `reparar_3df0e322.txt`
- `revisar_3be55877.txt`

Nota: los TXT mezclaban requisitos de Plexoh-F1 y Plexoh-F2, planes repetidos y propuestas que se contradicen entre sí (por ejemplo, distintos umbrales de tamaño del modelo y distintas políticas de trabajo). Por eso se consolidaron como tareas verificables y no se copiaron instrucciones contradictorias como hechos ni como cambios ya implementados.


## 15. Registro reciente añadido: workflow completo sin publicar y seguimiento de ramas

Este bloque incorpora el trabajo de CI comentado recientemente. El estado es una fotografía de la consulta del 2026-12-20 y debe actualizarse al volver a consultar GitHub Actions.

### Workflow y ejecución #7
- [x] Se creó en `main` el workflow manual `.github/workflows/Validación completa sin publicar.yml`, commit histórico `54ff1a8a316e32ffd3ad961b0b13e54040e92148`. Su finalidad es validar sin crear/publicar una Release.
- [x] La ejecución [#7 — Validación completa sin publicar](https://github.com/cdg3888/Plexoh-F2/actions/runs/50664151678) usa la rama `fix/karaoke-workmanager-tests-clean` y SHA `0885237ea18f8e79ba50cdf29f443a806091c0ef`.
- [x] Las pruebas unitarias Mobile/TV, incluidas las Robolectric configuradas, finalizaron con éxito.
- [x] Android Lint Mobile/TV finalizó con éxito.
- [x] APK Debug Mobile/TV compilados y artefacto subido.
- [x] APK Release móvil firmado compilado; paso de verificación de firma completado.
- [ ] En la última consulta, el paso de subir el APK Release móvil como artefacto privado seguía `in_progress`; el job no había terminado y la limpieza del keystore temporal aún figuraba pendiente. Volver a consultar el run antes de darlo por cerrado.
- [ ] Confirmar que termina la subida de Release, que se ejecuta la limpieza del keystore y que el job finaliza con conclusión `success`.
- [ ] Confirmar que el artefacto Release aparece en la lista de artefactos y descargar/verificar el paquete, firma, variante e identidad. La compilación y la firma correctas no significan que se haya publicado una Release.
- [x] Artefactos ya visibles en la última consulta: `Plexoh-APK-Debug-Mobile-TV`, `Plexoh-Informes-Pruebas` y `Plexoh-Informes-Lint`; todos asociados al SHA `0885237ea18f8e79ba50cdf29f443a806091c0ef`.
- [ ] Registrar también el artefacto Release cuando aparezca, su SHA-256, tamaño y fecha de expiración.

Enlaces:
- Run #7: https://github.com/cdg3888/Plexoh-F2/actions/runs/50664151678
- PR #2 (borrador; no fusionar sin autorización): https://github.com/cdg3888/Plexoh-F2/pull/2
- Workflow en el repositorio: https://github.com/cdg3888/Plexoh-F2/tree/main/.github/workflows

### Ramas y cambios de Turbo HTTP
- [ ] Revisar la solicitud previa de trasladar los cambios de `fix/turbo-http-range-test-head` a la rama de trabajo Karaoke/WorkManager; verificar primero los nombres exactos de las ramas y los commits exclusivos para no perder cambios ni sobrescribir trabajo.
- [ ] Comparar los commits de ambas ramas y determinar qué cambios de Turbo HTTP ya están incluidos en `fix/karaoke-workmanager-tests-clean`.
- [ ] Si aún faltan cambios, integrarlos con el método más seguro y mínimo, resolver conflictos preservando pruebas, y ejecutar el workflow completo sin publicar.
- [ ] Mantener separados los resultados de tests, Lint, APK Debug y Release; no asumir que una ejecución anterior cubrió tareas que su workflow omitió.
- [ ] No cancelar ejecuciones, fusionar PR ni publicar una Release como parte de esta lista sin autorización explícita.

### Historial de ejecuciones anterior que requiere contexto
- [ ] El run `50653241591` había sido descrito anteriormente con JVM bloqueada por HTTP 429 de Maven Central al descargar Gson 2.10.1 y con Release/Robolectric omitidas. Tratarlo como antecedente histórico, no como estado actual; comprobar si el workflow completo posterior ya cubrió esos casos.
- [ ] Si reaparece HTTP 429, distinguir limitación temporal del repositorio Maven de un fallo de código. Usar reintento controlado o caché cuando el workflow lo permita; no cambiar dependencias para ocultar el problema.

