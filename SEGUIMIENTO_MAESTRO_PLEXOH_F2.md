## Mejora de búsqueda de categorías en Ajustes — 1 de enero de 2027

- **Rama:** `Remejoras-Cambios`. Se preservó la búsqueda de cambios en la rama autorizada.
- **Cambio aplicado:** commit `312f1f47e1f2adbcaf5b9e9b52975c9ab57dbadd` — [ver commit](https://github.com/cdg3888/Plexoh-F2/commit/312f1f47e1f2adbcaf5b9e9b52975c9ab57dbadd).
- **Archivo:** `app/src/main/java/com/cdgapp/plexoh/ui/screens/settings/SettingsScreen.kt`.
- **Corrección:** los 10 filtros de categorías ahora separan la consulta en palabras y exigen que cada palabra coincida con las palabras clave de la categoría; la búsqueda vacía sigue mostrando todas las categorías. El botón para limpiar usa el icono de cerrar en vez del icono de actualizar y se actualizó el texto de ayuda.
- **Validación:** CI #641 del commit anterior terminó correctamente. La consulta de ejecuciones asociadas al nuevo commit todavía no devolvió una ejecución; por tanto, **este cambio no se considera validado por CI todavía**. No se ejecutó build local ni Release.
- **Pendientes siguientes:** confirmar el resultado de GitHub Actions; añadir pruebas de la lógica de búsqueda si la estructura de tests lo permite; continuar auditoría del crash de WebView y del aislamiento de cookies incógnito; después, revisar duplicados y miniaturas de biblioteca. No afirmar que estos problemas estén corregidos sin evidencia.
- **Nota de alcance:** este cambio mejora la búsqueda de categorías, no la búsqueda individual de cada ajuste ni el plegado de secciones; esas funciones no se dan por implementadas.

---

## Reparación de ubicación de imports — 1 de enero de 2027

- **CI #637:** terminó con fallo en compilación Debug, Android Lint, Robolectric y pruebas JVM. La causa de compilación confirmada fue `PlexohBackupManager.kt:4:37 — imports are only allowed in the beginning of file`.
- **Corrección preparada en esta revisión:** mover `shouldImportLegacyRootShieldAllowlist` debajo de todos los imports y corregir la indentación del bloque de importación legacy.
- **Estado:** requiere nueva validación en GitHub Actions; no se ejecutó build local ni Release. Mantener el trabajo en `Remejoras-Cambios`.

## Corrección dirigida — importación duplicada de lista permitida de Escudo (1 de enero de 2027)

- **Base:** rama `Remejoras-Cambios`, HEAD previo `5ac7343f599b81035ca787deeae215b1d920d35d`; CI #636 (`53097278651`) exitosa. Antes de preparar el cambio se comprobó que no había ejecuciones activas ni en cola.
- **Hallazgo confirmado:** la exportación incluye la lista permitida tanto en `shield.allowlist` como en `shieldAllowlist` en la raíz. La importación procesaba ambos campos; el DAO evita filas duplicadas con clave primaria `host` y `OnConflictStrategy.IGNORE`, pero el contador podía sumar los mismos elementos dos veces.
- **Cambio preparado:** la lista raíz se usa como compatibilidad para respaldos antiguos solo si `shield.allowlist` no existe. Si existe el campo anidado (incluso vacío), se toma como fuente autoritativa. Esto evita la doble importación sin cambiar el formato de exportación ni borrar datos.
- **Prueba añadida:** casos de lista anidada ausente, lista vacía y lista con entradas.
- **Pendiente de validación:** la prueba aún debe ejecutarse en GitHub Actions; no se hizo build local ni Release.
- **Siguiente prioridad:** añadir una prueba de redirección entre dos servidores MockWebServer para observar `Authorization`, `Cookie` y `Referer`. No se declara fuga confirmada ni se cambia la política HTTP hasta tener evidencia reproducible.

---

## Auditoría exhaustiva del navegador web — hallazgos y riesgos pendientes (31 de diciembre de 2026)

- **Alcance y base:** revisión de solo lectura de `Remejoras-Cambios`, HEAD `feb660c3c34dc076da684ab8e1425691cd5923da`; CI #621 ([run 52903444806](https://github.com/cdg3888/Plexoh-F2/actions/runs/52903444806)) finalizó `success`; al cierre de la consulta no había ejecuciones activas ni en cola. No se cambió código funcional, no se hizo build local ni Release.
- **P1 — causa probable de crash confirmada en el código:** `PlexohWebView.kt` llama a `view?.url` dentro del `shouldInterceptRequest()` principal (línea aproximada 1228), callback que Android ejecuta en un hilo de recursos distinto del hilo UI. Coincide con el registro del usuario: “A WebView method was called on thread 'ThreadPoolForeg'”. El callback equivalente del WebView temporal de ventanas emergentes repite el patrón con `wv?.url` (aprox. línea 1666). Ambos deben dejar de consultar el objeto WebView desde ese callback. Para la vista principal puede usarse el estado de navegación volátil; para popups se necesita estado de URL propio, actualizado desde callbacks de navegación de popup, sin tomar la URL de la pestaña principal. Los tests de `WebViewRequestContextPolicyTest` actualmente verifican la prioridad de `webViewUrl`, por lo que deben ajustarse para validar el nuevo contrato sin acceso a WebView.
- **P1 — incógnito no aislado en cookies:** la pestaña incógnita desactiva DOM storage y caché WebView, y al destruirse limpia historial/form data/cache, pero el código usa el `CookieManager` global con `setAcceptCookie(true)` y no limpia ni aísla las cookies al crear/cerrar incógnito. Las cookies de sesión normales pueden seguir disponibles y las cookies generadas en incógnito pueden persistir/afectar otras pestañas. No se debe llamar a `removeAllCookies` global sin rediseñar aislamiento porque cerraría sesiones normales. Requiere decidir e implementar una política de cookies aisladas o etiquetar honestamente el alcance de incógnito.
- **P2 — DoH puede bloquear el hilo de interceptación:** cuando AdGuard DoH está habilitado, `shouldInterceptRequest()` llama `isHostBlockedByDoh()` y `AdGuardDohResolver.isDomainBlockedByDoh()`, que espera el futuro hasta 3 segundos para un host no cacheado. No bloquea directamente el hilo UI, pero puede demorar la carga de recursos y acumular solicitudes en sitios con muchos hosts. Evaluar caché/asíncronía y timeout sin permitir que recursos se filtren por error ni bloquear contenido legítimo.
- **P2 — superficie de red amplia:** manifiesto mantiene `usesCleartextTraffic=true`; WebView principal usa `MIXED_CONTENT_COMPATIBILITY_MODE`. Esto permite compatibilidad con HTTP, pero también habilita contenido HTTP dentro de páginas HTTPS según la política de WebView. No cambiarlo hasta inventariar usos HTTP/HLS/LAN y ofrecer una política de compatibilidad probada.
- **P2 — presión de memoria en descargas blob:** transferencias limitadas a dos y 32 millones de caracteres pendientes, con payload individual de hasta 32 millones de caracteres base64. El límite de caracteres no equivale al pico real de memoria: `StringBuilder`, copias de cadenas, decodificación y bytes de salida pueden coexistir. En dispositivos de 4 GB conviene probar transferencias máximas y rechazar con margen según bytes reales/pico, sin degradar descargas pequeñas.
- **P2 — filtrado duplicado entre pestaña principal y popup:** ambas implementaciones de `shouldInterceptRequest` replican la clasificación de recursos y reglas del Escudo, pero no son idénticas (el popup usa una ruta simplificada y su configuración de cookies de terceros se fuerza a false). Riesgo de comportamiento divergente y regresiones. A medio plazo extraer una política pura compartida y probar equivalencia, manteniendo las diferencias necesarias para navegación de popup.
- **P2 — cobertura de pruebas insuficiente para el tamaño del navegador:** hay tests de políticas puras (URL, bridge, callbacks de pestañas, estado de página, data URL), pero no se localizaron pruebas instrumentadas del WebView real para abrir/cerrar/navegar, cambio de pestañas, popup, reproducción HTML5/fullscreen, cookies/incógnito, interceptación de recursos ni recuperación del proceso renderizador. La CI verde actual no demuestra esos comportamientos de integración.
- **P2 — tamaño y coste de mantenimiento:** `PlexohWebView.kt` ronda 4.386 líneas y concentra puente, scripts JS, filtrado, popup, fullscreen, descargas y ciclo de vida. El código incluye protección de mensajes y límites, pero la concentración y la duplicación de reglas elevan el riesgo de cambios futuros. Propuesta futura: separar políticas puras, controlador de popup, transferencia blob y registro de scripts, con cambios graduales.
- **Riesgos de rendimiento adicionales a probar:** hasta tres WebViews vivos en LRU; scripts de escudo inyectados tanto al inicio de documento como tras navegación; `CookieManager.flush()` al abandonar la pantalla; carga de metadatos/extracción profunda al navegar. No se han reproducido bloqueos atribuibles a estos puntos; no modificar sin medir.
- **Seguridad positiva observada:** `allowFileAccess=false` y `allowContentAccess=false` en la vista principal y popup; no se encontró `addJavascriptInterface` en `PlexohWebView.kt`; se usa `WebViewCompat.addWebMessageListener` con reglas HTTP/HTTPS y validación de origen/marco/método; hay límites de mensajes y transferencias blob; se descartan callbacks de pestañas que ya no están activas. Si WebMessageListener no está disponible, el código registra que las funciones privilegiadas quedan desactivadas.
- **Dependencias comprobadas:** Android minSdk 24/targetSdk 35, Kotlin 2.0.21, AGP 8.7.2, AndroidX WebKit 1.12.1, Media3 1.5.1 y OkHttp 4.12.0. No se recomienda actualizar versiones para corregir el crash; la causa observada es el acceso a WebView desde el hilo incorrecto.
- **Orden recomendado de corrección:** (1) eliminar acceso a WebView desde ambos `shouldInterceptRequest` y actualizar pruebas; (2) diseñar política de cookies de incógnito; (3) pruebas de integración del ciclo de vida/recursos/popups; (4) medir DoH y memoria blob; (5) inventariar cleartext/mixed content; (6) extraer políticas compartidas. Antes de cada cambio, comprobar Actions; nunca hacer commits mientras haya ejecuciones activas/en cola. Mantener `Remejoras-Cambios`, no modificar `main`, no crear ramas, no hacer build local ni Release.

---

## Corrección dirigida — bytes de descargas data: (31 de diciembre de 2026)

- **Base comprobada:** rama `Remejoras-Cambios`, HEAD previo `5989b84e6cbda7102bc270000d83547cdedc50b9`; CI #620 ([run 52899559399](https://github.com/cdg3888/Plexoh-F2/actions/runs/52899559399)) terminó `success`. No había ejecuciones activas/en cola al preparar este commit.
- **Corrección:** las descargas `data:` que no usan Base64 ya no convierten los escapes porcentuales primero a texto Unicode y luego a UTF-8. El nuevo decodificador preserva cada octeto `%HH` (incluidos bytes binarios no válidos como UTF-8), codifica el texto literal como UTF-8 y rechaza escapes incompletos o no hexadecimales.
- **Pruebas añadidas:** bytes arbitrarios `00 7F 80 FE FF`, mezcla de texto UTF-8 y escapes, escape incompleto y escape inválido. Estas pruebas se ejecutarán en GitHub Actions; no se hizo build local ni Release.
- **Pendiente separado:** prueba entre dos hosts para `Cookie`, `Authorization` y `Referer` en redirecciones de `TurboHttpDownloader`. No se cambia el cliente HTTP sin reproducir el comportamiento para evitar regresiones de NewPipe/descargas. También siguen pendientes la matriz de URI FileProvider, pruebas de ciclo de vida de blobs WebView y cancelación yt-dlp.
- **Validación pendiente:** esperar el resultado de CI que genere este commit antes de considerar la corrección validada. No hacer commits mientras Actions esté activa/en cola.

---

## Auditoría exhaustiva — procesos yt-dlp, FileProvider y WebView (31 de diciembre de 2026)

- **Estado verificado antes de registrar:** rama `Remejoras-Cambios`, HEAD `6937ce6245d52a3712c12ff03c496776a8567ca5`; CI #619 ([run 52896854685](https://github.com/cdg3888/Plexoh-F2/actions/runs/52896854685)) terminó `success`. La consulta inmediata de las últimas 10 ejecuciones no encontró estados activos ni en cola. No se ejecutaron builds locales ni Release.
- **yt-dlp — hallazgo pendiente, no fallo reproducido:** `executeCancellableMetadataCommand()` inicia lectores separados y un hilo de espera, pero espera con `process.waitFor()` sin límite de tiempo propio. `--socket-timeout 10` limita operaciones de red de yt-dlp, no garantiza un límite total del proceso. La cancelación invoca `destroyProcess()`; en Android anterior a Oreo el método solo llama a `destroy()`, mientras que el escalado a `destroyForcibly()` está dentro de la rama API 26+. Esto merece prueba y evaluación de compatibilidad, pero no prueba que el proceso se cuelgue ni justifica introducir un timeout arbitrario que pueda cortar extracciones legítimas. La ruta de descarga principal también usa `waitFor()`, pero cuenta con comprobaciones de cancelación e interrupción y limpieza en `finally`; conviene tratar metadatos y descargas por separado.
- **FileProvider — alcance observado:** `shareUriForFile()` entrega archivos locales a `FileProvider.getUriForFile()` y los intents de apertura/compartición agregan `FLAG_GRANT_READ_URI_PERMISSION`. El proveedor está declarado no exportado. Las raíces siguen siendo `Download/` público, almacenamiento externo de la app y `filesDir` completo. No se encontró evidencia suficiente en esta revisión para estrechar `files-path path="."`: hacerlo sin rastrear todos los archivos internos usados como medios o APK de actualización puede romper funciones. Pendiente: inventario completo de llamadas y tipos de archivo reales, seguido de pruebas de URI permitidas/rechazadas.
- **WebView / estado de pestañas:** `BrowserViewModel` mantiene un LRU de hasta tres controladores WebView y destruye el controlador más antiguo cuando excede el límite; al limpiar el ViewModel destruye los retenidos. El puente usa validación de origen/método y límites de mensajes/transferencias ya documentados en auditorías previas. No se encontró en esta pasada evidencia nueva de bypass; siguen pendientes pruebas específicas de timeout, aborto, desbordamiento y limpieza de blob.
- **Redirecciones HTTP:** la lectura actual confirma que `TurboHttpDownloader` activa redirecciones automáticas y reenvía las cabeceras suministradas a las peticiones de sondeo, rangos y reanudación. La prueba existente valida rangos y descarga, pero no se ha localizado una regresión entre dos hosts para comprobar `Cookie`, `Authorization` y `Referer`. Sigue siendo una hipótesis por verificar con MockWebServer; no declarar fuga confirmada ni cambiar el comportamiento sin prueba.
- **Configuración de cleartext:** `usesCleartextTraffic="true"` permanece habilitado. Es relevante para navegador, URLs HTTP, reproducción/HLS y servicios locales; no se cambia hasta mapear usos y validar regresiones.
- **Conclusión de esta pasada:** revisión de solo lectura; no se modificó código de aplicación ni se iniciaron pruebas. La última CI verde no sustituye las pruebas pendientes de seguridad y ciclo de vida. Prioridad de la siguiente ronda: prueba de redirección entre hosts; después, seam/pruebas de ciclo de vida del proceso yt-dlp y matriz de URI FileProvider. Mantener la rama `Remejoras-Cambios`; volver a comprobar Actions antes de cualquier commit futuro.

---

## Auditoría exhaustiva — actualización tras CI #618 (31 de diciembre de 2026)

- **Estado de rama comprobado antes de esta actualización:** `Remejoras-Cambios`, HEAD `52e83f7a74a3060084a036fc4eac4efe6cbc1d38`. La ejecución #618 ([run 52895539640](https://github.com/cdg3888/Plexoh-F2/actions/runs/52895539640)) terminó `success`; los jobs de pruebas Robolectric, pruebas JVM + Kover, APK Debug Test arm64-v8a y análisis estático finalizaron correctamente. Release permaneció omitido.
- **Diagnóstico JVM:** los logs de #618 muestran que `Gradle Test Executor 2` inició a las 03:44:38 UTC, terminó a las 03:45:05 UTC y se generó Kover. La demora de #617 no se reprodujo; no se atribuye su causa a una prueba concreta.
- **Hallazgo de red, pendiente de prueba de regresión:** `TurboHttpDownloader` habilita `.followRedirects(true)` y añade todas las cabeceras no vacías suministradas por `buildBaseRequest`. `NewPipeMediaEngine.buildStreamHeaders` puede añadir una cabecera `Cookie` obtenida para la URL original y un `Referer` de YouTube. No hay prueba localizada que compruebe la eliminación de cabeceras sensibles al redirigir a otro host. **No se declara fuga confirmada**: siguiente paso, prueba con dos MockWebServer y luego aplicar una corrección mínima solo si se reproduce o se demuestra el comportamiento con la versión de OkHttp usada.
- **FileProvider:** el proveedor del manifiesto es `exported=false` y concede permisos URI; `file_paths.xml` expone como raíces configuradas `Download/` del almacenamiento externo público, todo el directorio externo específico de la app y todo `filesDir`. La amplitud de `files-path path="."` merece rastrear cada llamada que crea URI antes de estrechar raíces; no cambiar todavía para evitar romper compartir medios o instalar actualizaciones.
- **HTTP sin cifrar:** `android:usesCleartextTraffic="true"` sigue activo. Es una configuración de compatibilidad amplia, no una vulnerabilidad demostrada por sí sola. Antes de cambiarla hay que inventariar el navegador, HTTP arbitrario, HLS y servicios LAN/DLNA.
- **Análisis estático:** Detekt y ktlint tienen `ignoreFailures = true`; por ello, el éxito de CI no demuestra que no haya hallazgos. No convertirlos aún en bloqueantes sin inventario y corrección de avisos.
- **Reglas operativas:** no se detectaron ejecuciones Actions activas/en cola en la comprobación previa a esta actualización. Solo se actualiza este maestro; no se modificó código de la aplicación ni se ejecutó build local/Release. Mantener la rama `Remejoras-Cambios` y no realizar nuevos commits mientras Actions esté activa/en cola.
- **Pendientes prioritarios:** (1) prueba de redirección entre hosts y cabeceras sensibles; (2) rastreo de todos los usos de FileProvider antes de reducir permisos; (3) inventario de tráfico cleartext; (4) completar pruebas de límites/limpieza de transferencias WebView y revisar advertencias Detekt/ktlint; (5) prueba de integración de reescaneo/miniatura VP9/AV1 y revisión de cancelación yt-dlp.

---

## Diagnóstico JVM y auditoría de red — 31 de diciembre de 2026

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `2598b25fb4f2327b86ae0029008ed3c353fdfae2`. Al preparar esta revisión no había ejecuciones Actions activas ni en cola.
- **CI #617:** [run 52887107240](https://github.com/cdg3888/Plexoh-F2/actions/runs/52887107240), cancelada. `:karaoke-studio:testDebugUnitTest` terminó; `:app:testDebugUnitTest` inició el executor a las 02:38:47 UTC y no registró su finalización antes de la cancelación a las 03:33:16 UTC. No se generó Kover. Esto no prueba un fallo de una prueba específica.
- **Comparación CI #616:** [run 52884997176](https://github.com/cdg3888/Plexoh-F2/actions/runs/52884997176), exitosa; el executor de `app` terminó y Kover se generó. En #617 se incorporó `ShareIntentTextTest`; su código revisado solo realiza operaciones acotadas sobre cadenas y no muestra esperas explícitas. No se atribuye el bloqueo a esa prueba sin evidencia.
- **Diagnóstico añadido:** `app/build.gradle.kts` registra los eventos de pruebas `started` y `failed`, con la intención de que una próxima ejecución identifique la última prueba iniciada sin inundar el log con todos los casos exitosos. No se añaden timeouts que cambien la semántica ni se deshabilitan pruebas.
- **Auditoría inicial de red:** `TurboHttpDownloader` activa redirecciones automáticas y añade todas las cabeceras recibidas a la petición. `NewPipeMediaEngine.buildStreamHeaders` puede incluir una cabecera `Cookie` obtenida para la URL original de YouTube. No se encontraron pruebas específicas de redirección entre hosts que verifiquen la ausencia de `Cookie`, `Authorization` y `Referer` en el destino. Es un riesgo pendiente de reproducir con MockWebServer; todavía no se declara fuga confirmada ni se cambia el comportamiento de descarga.
- **Validación pendiente:** nueva CI debe confirmar que la configuración compila, que los eventos identifican el avance de pruebas y que JVM/Kover finalizan. No se ejecutan builds locales ni Release. Mantener solo `Remejoras-Cambios`; no publicar nuevos commits mientras Actions esté activa/en cola.

---

## Corrección de entradas compartidas — 30 de diciembre de 2026

- **Base auditada:** rama `Remejoras-Cambios`, HEAD previo `c52e7ca091df562a8cbff963657a6cef6916a700`.
- **Hallazgos:** las actividades de compartir concatenaban extras externos sin límite; la clave anti-repetición incorporaba texto sin límite; cada fila de la cola guardaba el texto completo incluso cuando contenía varias URLs.
- **Corrección aplicada:** limitar el texto compartido a 32.000 caracteres antes de combinarlo y extraer URLs; acotar la clave de deduplicación mediante `ShareIntentText`; limitar `titleHint` a 200 caracteres; guardar en `rawUrl` la URL correspondiente a cada fila para evitar repetir todo el texto compartido.
- **Pruebas añadidas:** `ShareIntentTextTest` cubre entradas grandes, combinación de varios enlaces, tamaño de la clave y límite del título.
- **Compatibilidad:** se conserva la extracción de múltiples URLs dentro del límite y no se modifica el esquema de Room.
- **Validación:** pendiente de GitHub Actions; no se ejecutaron builds locales ni Release.
- **Pendiente separado:** probar redirecciones de `TurboHttpDownloader` con cabeceras sensibles antes de decidir una corrección de red.

## Correcciones dirigidas tras CI #609 — 30 de diciembre de 2026

- **Base:** rama `Remejoras-Cambios`, HEAD previo `e22168ace05132503a85ad659a1aed4fd0f3f7be`. CI #609 ([run 52855724592](https://github.com/cdg3888/Plexoh-F2/actions/runs/52855724592)) terminó `success` en el intento 2: JVM, Robolectric, Lint/análisis estático y APK Debug correctos; Release omitido.
- **Actualizador APK:** el reemplazo ahora preserva la APK anterior en un archivo de respaldo hasta promover la nueva APK; si falla el renombrado, intenta restaurarla. Se elimina el riesgo de borrar la APK anterior antes de saber si la nueva puede activarse. **Pendiente de CI** y de prueba específica que fuerce el fallo de promoción.
- **Reescaneo/miniaturas:** al recuperar un registro cuya ruta anterior ya no existe, el escaneo intenta reparar la miniatura antes del upsert y persiste en la entidad la miniatura resultante, evitando que un upsert con datos antiguos sobrescriba la reparación. **Pendiente de CI** y de prueba de regresión específica.
- **Workflow All in One:** se eliminó la duplicación literal del mismo XML de Android Lint en el bucle de anotaciones.
- **Validación:** no se ejecutaron builds locales ni Release. La próxima ejecución Debug Test debe verificar estos cambios. Si falla, inspeccionar los logs antes de modificar otra cosa. No hacer commits mientras Actions esté activa/en cola.
- **Auditoría pendiente:** prueba del fallo de promoción APK, prueba del rescan con miniatura ausente, límites/timeout de FFmpeg en `VideoThumbnailExtractor.kt` y cobertura del ciclo de vida del proceso yt-dlp. No declarar cerradas esas áreas sin pruebas.

---

## Corrección dirigida — estado persistido tras cancelar análisis de capturas (29 de diciembre de 2026)

- **Base:** rama `Remejoras-Cambios`, HEAD previo `0109feb6adeb042bba1a8af992757324678a0be3`; CI #599 ([run 52647332809](https://github.com/cdg3888/Plexoh-F2/actions/runs/52647332809)) terminó `success`. No había ejecuciones en cola ni activas al preparar este cambio.
- **Hallazgo:** al cancelar `CaptureQueueRepository.launchLinkAnalysis`, el intento en memoria se revertía, pero la fila Room podía quedar con `analysisStatus='ANALYZING'` hasta el siguiente inicio del repositorio.
- **Cambio mínimo:** el camino de cancelación usa `NonCancellable` para restablecer a `PENDING` únicamente filas que sigan en `ANALYZING`; luego revierte el intento actual y vuelve a propagar `CancellationException`. La condición SQL evita sobrescribir un resultado `READY` ya persistido. Si falla el restablecimiento, se registra el error sin convertir la cancelación en fallo de extracción.
- **Pruebas añadidas:** Robolectric/Room verifica que la fila en análisis vuelve a `PENDING` y limpia el error; también verifica que el reset no pisa una fila `READY`.
- **Archivos:** `CaptureQueueRepository.kt`, `Daos.kt`, nueva prueba `CapturedLinkDaoAnalysisStatusTest.kt` y este maestro.
- **Validación:** todavía pendiente de CI Debug Test. No se ejecutaron builds locales ni Release. No se declara validada hasta que JVM, Robolectric, APK Debug arm64-v8a y análisis estático terminen correctamente.
- **Siguiente tarea:** revisar las pruebas de concurrencia de `KaraokeWorkScheduler`; no hacer otro commit mientras la CI de este cambio esté activa o en cola.
- **Restricciones:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, no builds locales ni Release, preservar Sniffer/NewPipe/yt-dlp y no usar FFmpeg para karaoke IA.

---

## Auditoría de seguimiento: miniaturas, WebView y yt-dlp (30 de diciembre de 2026)

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `93600d58cba6a521f58978868f00a207976acc47`. CI #598 ([run 52643811294](https://github.com/cdg3888/Plexoh-F2/actions/runs/52643811294)) terminó `success`: JVM + Kover, Robolectric, Lint/Detekt/ktlint y APK Debug Test arm64-v8a correctos; Release omitido. No había ejecuciones activas/en cola al iniciar esta actualización.
- **Miniaturas tras reescaneo — auditoría de código:** `RoomLibraryRepository.repairThumbnailIfNeeded` se invoca para coincidencias por ruta y por firma; vuelve a generar miniaturas locales ausentes, inválidas, en caché volátil y vídeos con imagen negra. Usa directorios separados de audio/vídeo, valida JPEG decodificable y conserva fallback de plataforma/FFmpeg para miniaturas de vídeo. Existe cobertura Robolectric para rutas, directorios, escritura/validación JPEG y raíz administrada, pero no se identificó una regresión de integración que simule el reescaneo de un archivo VP9/AV1 sin miniatura. **Pendiente:** añadir prueba de integración/unidad del flujo de reparación y comprobar que la ruta actualizada se persiste e invalida en Coil; no declarar resuelto el caso VP9/AV1 solo por inspección estática.
- **WebView — auditoría de seguridad:** `PlexohWebView` usa `WebViewCompat.addWebMessageListener` con reglas HTTP/HTTPS; no se encontró uso de `addJavascriptInterface`. `isTrustedWebViewBridgeCaller` normaliza y compara esquema, host y puerto, rechaza URL opacas/credenciales y limita métodos permitidos desde iframes; si el WebView no soporta mensajería con origen verificable, registra el evento y desactiva funciones privilegiadas en vez de degradar a un puente inseguro. Las pruebas existentes cubren origen cruzado, puertos, iframes, popups y credenciales. **Resultado:** sin cambio de seguridad necesario en esta pasada; pendiente una prueba de integración que confirme que un fallo al registrar el listener no habilita otro canal privilegiado y que el registro se elimina al destruir el WebView.
- **yt-dlp — auditoría de mantenimiento:** `YoutubeDLMediaEngine.executeCancellableMetadataCommand` continúa mezclando preparación de entorno, lanzamiento, drenaje de stdout/stderr, espera, cancelación y limpieza. La cancelación destruye el proceso y el hilo waiter limpia lectores y el registro de cancelaciones, pero no existe prueba directa de esos caminos. **Siguiente corrección de código:** extraer un seam pequeño testeable y añadir regresiones para salida válida, error de lectura, exit code no cero, cancelación/interrupción y destrucción/limpieza. Preservar los mensajes y la semántica actuales; no introducir FFmpeg en separación de karaoke.
- **Decisión de esta ronda:** no se aplicaron cambios funcionales especulativos en miniaturas o WebView: la inspección confirmó defensas existentes y el fallo de miniaturas requiere una prueba reproducible del flujo de escaneo. Esta sección registra auditoría y evidencia, no afirma que las incidencias funcionales estén cerradas.
- **Restricciones:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, no builds locales ni Release, no publicar commits mientras haya Actions activas/en cola. Tras este registro, ejecutar CI para validar el archivo maestro y continuar con la refactorización testeable de yt-dlp.

---

## Resultado de CI #596 y cierre de optimización Kover (29 de diciembre de 2026)

- **CI confirmada:** [Debug Test #596](https://github.com/cdg3888/Plexoh-F2/actions/runs/52570703972), commit `ed40e6d27c7f2a5829ba97919bdc6d79069cbbfa`, terminó `success`. Jobs JVM, Robolectric, Debug APK arm64-v8a y Lint/Detekt/ktlint finalizaron correctamente; Release quedó `skipped`.
- **Kover validado:** `:app:koverXmlReportMobileDebug` y `:app:koverXmlReportTvDebug` se ejecutaron en la misma invocación de Gradle que `:karaoke-studio:testDebugUnitTest`, `:app:testMobileDebugUnitTest` y `:app:testTvDebugUnitTest`. El log muestra una ejecución de cada suite en esa invocación y `BUILD SUCCESSFUL`; los dos reportes Kover terminaron correctamente. La repetición de pruebas de la invocación Kover separada queda corregida para esta ejecución.
- **Auditoría yt-dlp:** `YoutubeDLMediaEngine.executeCancellableMetadataCommand` sigue siendo la siguiente tarea de mantenimiento indicada por Detekt (longitud 107; complejidad ciclomática 21). La función combina validación/configuración de binarios y entorno, inicio del proceso, drenaje concurrente de stdout/stderr, espera, propagación de cancelación y limpieza final.
- **Cobertura existente revisada:** los tests `YtDlpDownloadPolicyTest`, `YtDlpBinaryInstallerTest` y `YtDlpVersionComparisonTest` cubren política/instalador/versión, pero no se identificó una prueba directa del ciclo de vida del proceso de metadatos. No refactorizar hasta decidir una extracción testeable que no requiera ejecutar binarios Android reales ni altere la semántica de cancelación.
- **Siguiente paso:** diseñar un seam pequeño para construir el comando/entorno y/o encapsular el ciclo de proceso, agregar pruebas de regresión para salida, error de lectura, código de salida no cero, cancelación y destrucción del proceso; después hacer la extracción mínima y validar con Actions.
- **Restricciones vigentes:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, sin builds locales ni Release. CI #596 no tenía ejecuciones activas/en cola al cerrar esta actualización.

---

## Optimización Kover tras CI #595 — evitar ejecutar dos veces las pruebas (29 de diciembre de 2026)

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `0cacf0fe19e71289532fe0aabe61ca9562587d18`; CI #595 ([run 52556036488](https://github.com/cdg3888/Plexoh-F2/actions/runs/52556036488)) terminó `success`. No había ejecuciones en cola ni activas al preparar este cambio.
- **Hallazgo:** Kover produce los reportes, pero la invocación de Gradle separada vuelve a programar `:app:testMobileDebugUnitTest`; mover Kover al mismo job no evitó el trabajo duplicado.
- **Cambio de workflow:** descubrir las tareas Kover disponibles y pasar los reportes Mobile/TV junto con las suites JVM en una única invocación de Gradle. `tasks --all` solo descubre tareas; no ejecuta pruebas. Se conservan el artefacto y el resumen Kover, análisis estático separado, límite de workers y exclusión de Release.
- **Validación pendiente:** la próxima CI debe confirmar que las suites no se repiten, que se publican los XML Kover y que JVM, Robolectric, APK Debug arm64-v8a y análisis estático finalizan correctamente. No se ejecutó build local.
- **Siguiente tarea tras esta CI:** revisar `YoutubeDLMediaEngine.executeCancellableMetadataCommand` (Detekt: longitud 107 y complejidad ciclomática 21), mapear pruebas/consumidores y preparar una extracción mínima que preserve cancelación, lectura de stdout/stderr y limpieza del proceso. No cambiar el comportamiento de yt-dlp sin pruebas de regresión.
- **Restricciones:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, no ejecutar Release ni builds locales, no hacer commits mientras haya Actions activas/en cola.

---

## Revisión de cancelaciones de análisis estático — 29 de diciembre de 2026

- **Evidencia:** CI #594 ([run 52548815883](https://github.com/cdg3888/Plexoh-F2/actions/runs/52548815883)) cancelada por el límite explícito de 20 minutos del job `lint-y-analisis`. Android Lint Mobile/TV terminó correctamente en 6 min 24 s; Detekt y ktlint se ejecutaron; al generar Kover el runner comenzó otra vez `testMobileDebugUnitTest` y GitHub canceló el job alrededor de los 20 minutos.
- **Comparación histórica:** CI #592 ([run 52524273079](https://github.com/cdg3888/Plexoh-F2/actions/runs/52524273079)) completó el job estático; #591 ([run 52460369724](https://github.com/cdg3888/Plexoh-F2/actions/runs/52460369724)) tuvo cancelación durante Detekt/ktlint/Kover; #590 ([run 52456470594](https://github.com/cdg3888/Plexoh-F2/actions/runs/52456470594)) completó análisis estático, aunque Robolectric se canceló. El patrón depende de la duración del trabajo, no demuestra un fallo de Android Lint.
- **Corrección del workflow:** el job estático queda dedicado a Android Lint, Detekt y ktlint. La cobertura Kover Debug se mueve al job JVM que ya ejecuta las pruebas, para que Gradle pueda reutilizar sus outputs en el mismo runner; el timeout JVM aumenta de 20 a 30 minutos para dar margen a la cobertura. Los artefactos Kover y su resumen se publican desde ese job. Release continúa sin ejecutarse automáticamente.
- **Corrección de formato:** eliminada una línea vacía redundante en `CaptureAnalysisFailurePolicyTest.kt`.
- **Hallazgo Detekt pendiente:** `YoutubeDLMediaEngine.executeCancellableMetadataCommand` supera los umbrales de longitud y complejidad. No se divide todavía: requiere extraer etapas de preparación/gestión del proceso con pruebas de regresión para preservar cancelación, lectura de stdout/stderr y limpieza de procesos de yt-dlp.
- **Estado:** cambios preparados en un solo commit para `Remejoras-Cambios`. La validación definitiva queda pendiente de la nueva CI; no se ejecutaron builds locales ni Release.
- **Siguiente verificación:** confirmar que el job estático ya no ejecuta pruebas por dependencia de Kover, que la cobertura Debug genera XML y que los jobs relevantes terminan sin cancelación.

---
# Correcciones de CI #537 — cierre concurrente del proxy y formato ktlint (27 de diciembre de 2026)

- **Base verificada:** rama `Remejoras-Cambios`, commit `f0196ea048d54e0de63fec20583d865e2711643b`. La ejecución [#537](https://github.com/cdg3888/Plexoh-F2/actions/runs/52130468410) finalizó con fallo; no había trabajos activos antes de preparar este lote.
- **Causa del test:** `CastAndProxyTest.localProxyDoesNotForwardCredentialLikeHeadersToAnotherOrigin` completaba la solicitud pero fallaba en `proxy.close()` (línea 376). El cierre convertía conjuntos concurrentes a listas con `toList()`; si un worker retiraba un socket/llamada entre la consulta del tamaño y la iteración, podía producirse `NoSuchElementException`.
- **Corrección funcional:** el cierre del proxy itera directamente las vistas débilmente consistentes de los conjuntos concurrentes para cerrar sockets y cancelar llamadas, evitando la copia intermedia vulnerable a esa carrera. Se conserva el filtrado de credenciales entre orígenes; no se desactiva ni omite la prueba.
- **Ktlint:** ordenados los imports de `CastAndProxyTest.kt`; eliminadas líneas vacías sobrantes en `PlexohBackupImportValidatorTest.kt`; colocado el cuerpo de expresión de `LibraryViewModelTest.item` en la línea esperada.
- **Validación de referencia:** #537 pasó la APK Debug arm64-v8a, las pruebas JVM y Robolectric; falló el job combinado de análisis al reportar los errores de formato y una prueba TV (191 de 192 pruebas completadas correctamente). Release se omitió según la política del proyecto.
- **Estado tras la corrección:** cambio funcional y saneamiento de formato agrupados en un único commit para evitar varias ejecuciones por cambios de documentación aislados. Sin build local ni Release. La corrección queda **pendiente de validación CI**; no se declara aprobada hasta que termine la ejecución nueva.

---

# Corrección del navegador — comparación segura de URLs (27 de diciembre de 2026)

- **Rama:** `Remejoras-Cambios`; cambio funcional preparado sobre el HEAD `a640908477dc87bbf68776266377cb67d36f88ba`.
- **Corrección:** `SocialPostUrlMatcher.isSameResourceUrl()` permite equivalencias seguras de esquema/host sin distinguir mayúsculas, puerto predeterminado y fragmento; conserva ruta y query exactas, incluidos tokens. Rechaza URLs inválidas, no HTTP(S) y URLs con credenciales.
- **Integración:** `BrowserViewModel.openDetectedStreamInInternalPlayer()` usa el comparador para `DetectedStream.url` y `preferredDownloadUrl`; no usa coincidencia parcial ni amplía los orígenes permitidos del puente WebView.
- **Regresión añadida:** pruebas de equivalencia de URL y rechazo de ruta, query/token, host/origen, esquemas no HTTP(S), credenciales y URL nula.
- **Validación previa:** CI #531 terminó SUCCESS (JVM, Robolectric, APK Debug Test arm64-v8a y Lint/Detekt/ktlint/Kover); Release omitido. Tras este commit debe ejecutarse la nueva CI. No se ha ejecutado build local.
- **Limitación:** la causa del crash al pulsar Play no está confirmada; la corrección aborda un posible fallo de coincidencia en el traspaso. La prueba física en Samsung SM-A750G / Android 10 sigue pendiente.

---

# Auditoría prioritaria del navegador — revisión estática completada (27 de diciembre de 2026)

- **Base revisada:** rama `Remejoras-Cambios`, HEAD `175ce1c4fab66600f931d3d1e0c88f9e3248ed4c`; CI #530 [SUCCESS](https://github.com/cdg3888/Plexoh-F2/actions/runs/52115774104). Lint/análisis estático, pruebas JVM, Robolectric y APK Debug Test arm64-v8a pasaron; Release se omitió intencionalmente. Al comenzar esta actualización no había ejecuciones activas.
- **Resultado general:** la auditoría estática del recorrido navegador → puente WebView → `BrowserViewModel` → vista previa → coordinador → reproductor queda revisada. **No se confirmó la causa del crash reportado al pulsar Play**; hace falta un registro de fallo o reproducción en el dispositivo para atribuir causa con certeza.
- **Hallazgo concreto pendiente de corrección y test:** `BrowserViewModel.openDetectedStreamInInternalPlayer()` compara `rawUrl.trim()` con `DetectedStream.url` y `preferredDownloadUrl` mediante igualdad literal. Variantes equivalentes de representación pueden impedir el traspaso. Si se corrige, normalizar únicamente esquema/host/puerto predeterminado/fragmento según reglas seguras; conservar ruta y query íntegros (incluidos tokens), no usar coincidencia parcial y no ampliar el origen permitido.
- **Seguridad del puente:** `PlexohWebView.kt` limita llamadas mediante origen normalizado, rechaza userinfo, restringe subframes y vuelve a validar el destino de reproducción como HTTP(S) del mismo origen. El listener se registra con patrón amplio, pero el despacho valida origen y método. **No relajar estos controles**. Los medios cross-origin de CDN no se interceptan automáticamente; pueden seguir el flujo habitual del Sniffer.
- **Integración del reproductor:** `BrowserScreen.kt` crea el elemento con URL detectada y pasa `preview.headers` a `MediaPlayerDialog`; este envía una solicitud al `PlexohActivityCoordinator`, que mantiene una única solicitud activa. No se encontró evidencia estática de doble reproductor ni de pérdida de cabeceras en este traspaso. La resolución real del stream, redirecciones, codec y fallo en el dispositivo aún no están verificados.
- **Cobertura que falta:** no se encontró prueba directa del flujo completo `BrowserViewModel → openDetectedStreamInInternalPlayer → preview`, ni de la interacción del script de Play con la respuesta del puente. Añadir tests unitarios del matching de URL y regresiones para URL desconocida, query/token distinto, origen diferente y cierre/reemplazo de preview antes de afirmar la corrección.
- **Revisión de fullscreen:** la observación antigua de que la orientación podía forzarse cuando las dimensiones eran cero ya no describe el código actual: `MediaPlayerDialog.kt` ahora solo actualiza la orientación automática cuando ancho y alto son mayores que cero, y el toggle también exige dimensiones válidas. Actualizar la anotación histórica; no volver a tratarlo como defecto abierto salvo regresión.
- **Estado de la auditoría:** revisión estática del recorrido terminada; **corrección y pruebas automatizadas pendientes**. La validación física en Samsung SM-A750G / Android 10 sigue pendiente. No se afirma que el crash esté resuelto.
- **Siguiente acción:** implementar la comparación segura con pruebas y revisar cualquier nuevo error de CI; hacerlo en un solo cambio funcional pequeño sobre `Remejoras-Cambios`, sin build local ni Release y sin commit mientras CI esté activa.

---

# Seguimiento operativo — CI #529 aprobada y auditoría transversal en curso (27 de diciembre de 2026)

- **Última CI confirmada:** [CI #529](https://github.com/cdg3888/Plexoh-F2/actions/runs/52113952609), commit `1e781de267f4b0357ca454b2850d9e1eaa5b0361`: **SUCCESS**. Lint/análisis estático, APK Debug Test móvil arm64-v8a, pruebas JVM y Robolectric pasaron; Release se omitió intencionalmente.
- **Cambio validado:** `VideoThumbnailExtractor.kt` ya no registra rutas completas ni el texto libre de excepciones en los tres fallos de extracción de miniaturas. La estrategia de extracción no cambió.
- **Auditoría de CaptureQueueRepository:** el repositorio propaga `CancellationException` y la política tiene prueba unitaria. No se encontró una prueba directa de ciclo de vida del repositorio. Si falla también `updateAnalysisFailure`, solo se registra el fallo y el elemento puede seguir mostrando `ANALYZING` durante la sesión actual; el inicio del repositorio vuelve a considerar elementos `ANALYZING` para reintentar tras reinicio. Pendiente cubrir este caso con test real/fake DAO antes de cambiar la lógica.
- **Auditoría DLNA:** el controlador ya limpia el servidor local si falla el traspaso después de iniciar el servidor. En el árbol de tests revisado no se encontró prueba específica de fallo en `SetAVTransportURI`/`Play`; añadir cobertura antes de tocar esa ruta.
- **Auditoría navegador:** `openDetectedStreamInInternalPlayer` requiere coincidencia exacta con `url` o `preferredDownloadUrl`. Una URL redirigida/normalizada puede no coincidir y dejar que el WebView siga la reproducción; esto es un posible fallo de integración, no una causa demostrada del crash. El puente WebMessage usa listener de origen amplio pero valida el origen/página y el tipo de llamada en el despacho; no relajar estas comprobaciones.
- **Auditoría fullscreen:** se encontró una condición frágil: al entrar en fullscreen, el efecto asigna orientación horizontal cuando `liveMetrics.width >= liveMetrics.height`; si ambas dimensiones aún son cero, esa comparación también resulta verdadera. Requiere prueba de regresión para evitar decidir orientación antes de recibir dimensiones válidas.
- **Auditoría de miniaturas:** el escáner genera miniaturas de vídeo/audio y el repositorio intenta reparar miniaturas ausentes, inválidas o negras. Los tests actuales cubren normalización de rutas y escritura/validación JPEG, pero no reproducen la extracción real de AV1/VP9/audio desde las fuentes importadas. La causa del problema reportado sigue sin confirmarse.
- **Orden de trabajo:** (1) prueba directa de CaptureQueueRepository y persistencia fallida; (2) tests de fallos DLNA; (3) test/fix de orientación fullscreen con métricas desconocidas; (4) pruebas del matcher navegador→reproductor para URL canónica/redirigida sin debilitar el puente; (5) instrumentación/test de miniaturas AV1/VP9/audio. Validación física en Samsung SM-A750G Android 10 sigue pendiente.
- **Estado de esta actualización:** solo se documentan resultados de auditoría y la CI #529 ya completada. La siguiente CI corresponde a este commit documental y aún debe confirmarse.
- **Restricciones:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, no build local ni Release. No iniciar otro commit mientras la siguiente CI esté activa.

---

# Seguimiento operativo — CI #528 aprobada y saneamiento de logs de miniaturas (27 de diciembre de 2026)

- **Última CI validada antes de este cambio:** [CI #528](https://github.com/cdg3888/Plexoh-F2/actions/runs/52112032223), commit `58554c4af092e0f3037260df95c8173b59099014`: **SUCCESS**. Lint/análisis estático, APK Debug arm64-v8a, pruebas JVM y Robolectric pasaron; Release quedó omitida intencionalmente.
- **Cambio de esta revisión:** `VideoThumbnailExtractor.kt` deja de registrar rutas completas de medios en errores de extracción de portada, MediaMetadataRetriever y fallback FFmpeg. Los mensajes conservan el tipo de excepción, sin incluir la ruta ni el texto completo de la excepción.
- **Alcance:** saneamiento de privacidad de logs únicamente; no modifica la estrategia de extracción ni elimina FFmpeg de miniaturas u otras funciones. FFmpeg no se utiliza para separar voces en karaoke.
- **Auditoría de miniaturas aún abierta:** el reescaneo llama a `repairThumbnailIfNeeded` y actualiza `thumbnailPath` cuando genera una miniatura. Sigue pendiente reproducir por qué ciertos archivos AV1/VP9/audio no muestran miniatura tras reescaneo; no atribuir causa sin prueba.
- **Próximas prioridades:** (1) probar ciclo de vida real de `CaptureQueueRepository` para cancelación y fallo del DAO; (2) tests de limpieza de `DlnaTransportController` al fallar `SetAVTransportURI`/`Play`; (3) seguir navegador→reproductor interno sin debilitar validación de origen; (4) prueba de regresión para fullscreen horizontal; (5) validación física pendiente en Samsung SM-A750G Android 10.
- **Validación:** el saneamiento debe pasar una nueva CI Debug/Test. No se afirma éxito hasta que termine. No hay ejecución activa en las últimas ocho runs consultadas antes de este commit.
- **Restricciones:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, no build local ni Release; no hacer otro commit mientras CI esté activa.

---

# Seguimiento operativo — CI #527 aprobada y drenaje seguro de salida DLNA (27 de diciembre de 2026)

- **CI #527:** [ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52110138523), commit `dd6bb63067aabc045bcbfb7e9e1c3eec2df6f825`: **SUCCESS**. APK Debug arm64-v8a, Android Lint/análisis estático, pruebas JVM y Robolectric pasaron; Release quedó omitida. No hay ejecuciones activas al iniciar este lote.
- **Correcciones validadas:** la prueba de persistencia de `DiagnosticLogger` y el formato ktlint quedan aprobados. Los logs DLNA modificados ya no imprimen rutas locales, comandos completos ni salida cruda de FFmpeg.
- **Auditoría adicional:** `DlnaCompatibilityTranscoder.kt` todavía acumulaba hasta 8 KiB de salida de FFmpeg en `outputLog`, aunque nunca la utilizaba. Se elimina esa acumulación y se sigue drenando el stream completo para evitar deadlocks; no se registra el contenido.
- **Validación pendiente:** el cambio de drenaje sin acumulación necesita la siguiente CI Debug/Test. FFmpeg continúa reservado para transcodificación DLNA y otras funciones existentes; no se usa para karaoke.
- **Próximas prioridades:** prueba directa de propagación de cancelación en `CaptureQueueRepository`; auditoría del flujo navegador→reproductor sin relajar controles de origen; pruebas de miniaturas AV1/VP9/audio y fullscreen horizontal; validación física en Samsung SM-A750G Android 10.
- **Restricciones:** solo rama `Remejoras-Cambios`; no tocar `main`, no crear ramas, no build local ni Release. No hacer otro commit mientras CI esté activa.

---

# Seguimiento operativo — CI #526: fallo de test y sanitización DLNA (27 de diciembre de 2026)

- **CI #526:** [ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52088286208), commit `11126f8d43cb3a25e79ebf8479de666fc7dcce1f`. APK Debug arm64-v8a, Android Lint, JVM y Robolectric de su job específico pasaron; el job combinado de análisis estático terminó en fallo porque Kover ejecutó `:app:testTvDebugUnitTest` y falló `DiagnosticLoggerTest.removingIssuePersistsLatestIssueState` (aserción en la línea 242). Release omitida.
- **Causa probable del test confirmada por el código:** al crear y eliminar un issue rápidamente, la escritura asíncrona puede observar la lista ya vacía y no crear el JSON. La ausencia del archivo representa un estado vacío válido; la prueba exigía que el archivo existiera y contenía un array vacío. Se ajusta la condición para aceptar archivo inexistente o JSON vacío, sin cambiar el comportamiento del logger.
- **Formato estático:** CI reportó tres incidencias ktlint en `DiagnosticLoggerTest.kt` (separación antes de anotación, línea en blanco innecesaria y salto de línea tras llave). Se corrigen en el mismo archivo.
- **Privacidad DLNA:** se eliminan rutas locales, salida cruda de FFmpeg y comando completo de los registros del transcoder; se conservan el código de salida y la clase de excepción para diagnóstico. FFmpeg permanece para transcodificación DLNA; no se introduce en karaoke.
- **Cancelación de captura:** la corrección de `CancellationException` sigue incluida, pero aún falta una prueba directa del camino de `CaptureQueueRepository`; el test de política existente no demuestra por sí solo el comportamiento del repositorio.
- **Siguiente paso:** validar estos cambios con la CI Debug/Test; no iniciar otro commit hasta que esa ejecución termine. Después, continuar auditoría navegador→reproductor, cabeceras/redirecciones, DLNA y fullscreen horizontal.
- **Restricciones:** solo rama `Remejoras-Cambios`; no tocar `main`, no crear ramas, no builds locales ni Release.

---

# Seguimiento operativo — propagación de cancelación en cola de captura (27 de diciembre de 2026)

- **CI previa:** #525 SUCCESS ([ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52067778290)); rama `Remejoras-Cambios`, base `c0ebaa889c72e152dfd628f3e6cef63c112b5823`. Se comprobó que no había ejecuciones activas antes de preparar este cambio.
- **Corrección aplicada:** en `CaptureQueueRepository.kt`, el callback `Result.onFailure` ahora vuelve a lanzar `CancellationException` antes de persistir un error de extracción. Esto evita clasificar una cancelación transportada dentro de `Result.failure` como fallo ordinario.
- **Alcance:** cambio mínimo; no altera la política de reintentos ni las funciones de extracción. La ejecución CI posterior debe validar compilación y análisis estático. La prueba de regresión directa de este camino sigue pendiente y queda señalada para el siguiente lote.
- **Siguiente prioridad:** sanitizar los registros de `DlnaCompatibilityTranscoder.kt` para evitar exponer rutas y salida sensible; después cubrir navegador→reproductor y redirecciones/cabeceras.
- **Restricciones:** solo `Remejoras-Cambios`; sin build local ni Release; no iniciar otro commit mientras CI esté activa.

---

# Seguimiento operativo — CI #524 aprobado; próxima auditoría navegador (27 de diciembre de 2026)

- **CI #524:** [ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52066459405), commit `b3b2de7035c79f2caf1b027e19cabed056769c0b`: **SUCCESS**. JVM, Robolectric, APK Debug Test arm64-v8a y Lint/análisis estático pasaron; Release quedó omitida.
- **Cookies:** corregido el error de compilación causado por dos `companion object` en `PlexohCookieManager.kt`. Se consolidaron los límites (2 MiB por archivo, 5 MiB por lote), lectura UTF-8 acotada y conjuntos de cookies en un solo bloque. La compilación y las pruebas automatizadas pasan; falta validar comportamiento en dispositivo.
- **Auditoría siguiente:** navegador→reproductor interno. Puntos a revisar: coincidencia exacta de URL entre URL detectada y `preferredDownloadUrl`, URLs redirigidas/normalizadas, callback de reproducción y manejo de errores de MediaPlayer. Preservar validación de origen del puente WebMessage y restricción de subframes; no relajar seguridad.
- **Estado de otras áreas:** pruebas dirigidas DLNA/Sniffer→Chromecast, privacidad de logs de transcoder, miniaturas de biblioteca y fullscreen horizontal siguen pendientes. Prueba física en Samsung SM-A750G Android 10 pendiente.
- **Restricciones:** rama `Remejoras-Cambios`; no tocar `main`, no crear ramas, no build local ni Release. No hacer otro commit mientras CI esté activa.

---

# Seguimiento operativo — CI #523 falló por compilación de cookies; corrección (27 de diciembre de 2026)

- **CI #523:** [ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52065464680), commit `65796f203f655a06fc8dbc5d7ede3d9f655ca9c1`: **FAILURE** en compilación Kotlin; JVM, Robolectric, APK Debug y Lint fallaron como consecuencia de ese error de compilación. Release quedó omitida.
- **Causa confirmada:** `PlexohCookieManager.kt` contenía dos `companion object`, no permitidos por Kotlin. Los conjuntos `YOUTUBE_AUTH_COOKIE_NAMES` y `INSTAGRAM_AUTH_COOKIE_NAMES` quedaron en el segundo bloque, por lo que también aparecieron referencias sin resolver.
- **Corrección preparada:** consolidar constantes, helper de lectura acotada y conjuntos de cookies en un único `companion object`. Se mantienen los límites de 2 MiB por archivo y 5 MiB por lote, y la propagación de `CancellationException`.
- **Estado:** la corrección requiere una nueva ejecución CI; no se considera validada hasta que termine correctamente.
- **Siguientes prioridades tras CI limpio:** auditoría del flujo navegador→reproductor, fallos/cancelación de DLNA y privacidad de logs, miniaturas y fullscreen horizontal. Prueba física Android 10 / Samsung SM-A750G pendiente.
- **Restricciones:** rama `Remejoras-Cambios`; no modificar `main`, no crear ramas, no builds locales ni Release; no hacer otro commit mientras CI esté activa.

---

# Seguimiento operativo — CI #522 aprobado y siguiente lote (27 de diciembre de 2026)

- **CI #522:** [ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52063957429), commit `db181ac0a5aedca22173dcb1ca3040f27a0e73ec`: **SUCCESS**. Pasaron JVM, Robolectric, compilación APK Debug Test arm64-v8a, Android Lint, detekt, ktlint y Kover. Release quedó omitida.
- **Corrección confirmada:** la normalización de rutas locales y URI `file://` ahora pasa la prueba JVM y Robolectric que había fallado en CI #521. La identidad de URI `content://` sigue separada.
- **Siguiente lote en preparación:** limitar lectura de importación de cookies en `PlexohCookieManager`, con límite por archivo y acumulado por lote, además de preservar cancelaciones de coroutine. Debe validarse en CI antes de considerarlo terminado.
- **Pendiente después del lote:** pruebas dirigidas del handoff navegador→reproductor, fallos/cancelación de DLNA y privacidad de logs; luego integración de miniaturas y fullscreen horizontal. Prueba física en Android 10 / Samsung SM-A750G sigue pendiente.
- **Restricciones:** rama `Remejoras-Cambios`; no modificar `main`, no crear ramas, no builds locales ni Release. No hacer otro commit mientras CI esté activa.

# Seguimiento de CI — corrección de normalización file:// (27 de diciembre de 2026)

- **CI #521** ([ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52055177327), commit `78785cd553c71ef3be78b7c693658259ab7a0368)): **FAILURE**. APK Debug compiló correctamente, pero falló una prueba nueva en JVM y Robolectric: `PlexohDownloadsFolderScannerTest.pathIdentityNormalizesFilePathAndFileUriToSameIdentity`. La comparación mostró que `file://` se interpretó como una ruta relativa dentro del directorio del runner.
- **Corrección aplicada en este lote:** extraer la ruta de URI `file:` mediante `java.net.URI` antes de canonicalizarla, evitando depender de la implementación de `android.net.Uri` usada por tests JVM. Se mantiene el tratamiento de `content://` por separado.
- **Estado:** la corrección aún no está validada; el siguiente CI debe confirmar JVM, Robolectric, Lint y APK Debug. No se ejecuta Release ni build local.
- **Siguiente prioridad tras CI limpio:** limitar la lectura de importación de cookies y añadir pruebas de tamaño/cancelación. La asociación de biblioteca y las miniaturas siguen requiriendo más pruebas de integración; navegador Play, orientación horizontal y Sniffer→Chromecast aún necesitan validación dirigida y física.

---

# Actualización operativa — corrección de identidad de archivos y CI #520 (27 de diciembre de 2026)

- **Rama:** `Remejoras-Cambios`. La ejecución [CI #520](https://github.com/cdg3888/Plexoh-F2/actions/runs/52053424479), commit `eaf775f0833338b2c20dbbbad6eb2a2e5aaba2d9`, terminó **SUCCESS** en APK Debug, JVM, Lint/análisis estático y Robolectric; Release se omitió. No es una validación física.
- **Corrección preparada en este lote:** la deduplicación del escáner pasa a usar identidad de ruta/URI; rutas locales y URI `file://` se normalizan a una ruta canónica, mientras que los documentos `content://` conservan identidad URI. La asociación de registros históricos por nombre+tamaño solo se permite si la firma es única tanto entre candidatos existentes como entre los archivos descubiertos, evitando emparejamientos ambiguos.
- **Pruebas añadidas:** identidades separadas para archivos con igual nombre ubicados en directorios distintos; equivalencia de ruta local y `file://`; separación de URI `content://`; se conserva la prueba de detección HLS. La validación real depende de la nueva CI.
- **Importante:** este cambio no demuestra por sí solo que se haya resuelto la ausencia de miniaturas en todos los formatos; después de CI se debe revisar la importación y la reparación de miniaturas. También siguen pendientes las pruebas físicas del navegador Play, fullscreen horizontal y Sniffer→Chromecast.
- **Corrección de precisión del historial:** el cambio de orientación de `MediaPlayerDialog.kt` afectó **tres** callbacks, no cuatro.
- **Siguiente lote tras CI:** limitar el tamaño de lectura de importación de cookies con pruebas de límite; después continuar la cobertura de handoff del navegador y cleanup DLNA. No iniciar otra ejecución ni commit mientras esta CI esté activa.

---

# Estado operativo actualizado — CI #518 y auditoría ampliada (27 de diciembre de 2026)

- **Rama de trabajo:** `Remejoras-Cambios`. No modificar `main`, no crear ramas y no realizar builds locales ni Release.
- **CI #518:** [ejecución 52050710903](https://github.com/cdg3888/Plexoh-F2/actions/runs/52050710903), commit `e39bb865b2062dd9f5446bdf0b0c571e1d76a00e`: **SUCCESS**. JVM, Robolectric, APK Debug Test arm64-v8a, Android Lint, detekt, ktlint y Kover completaron correctamente; Release quedó omitida. No equivale a validación física.
- **Cambio de código incluido:** limpieza del servidor/estado DLNA cuando falla el inicio de reproducción remota. Falta prueba dirigida de fallo y cancelación en `DlnaTransportController`.
- **Hallazgo confirmado — escaneo de biblioteca:** `PlexohDownloadsFolderScanner.buildFileSignature` usa nombre+tamaño; `scanAllSources` deduplica con esa firma y `RoomLibraryRepository.scanAndImportDownloadsFolderInternal` también asocia registros por esa firma. Archivos distintos con el mismo nombre y tamaño pueden colisionar. Preparar pruebas con ubicaciones distintas, mismo nombre/tamaño, más control de deduplicación de múltiples fuentes del mismo archivo. No corregido aún.
- **Hallazgo de código — orientación:** en `MediaPlayerDialog.kt`, cuatro callbacks de controles de orientación cambian `forceLandscape` directamente en vez de invocar `toggleFullscreenOrientation()`; así no se actualiza `orientationWasManuallyToggled`. Corregir de forma mínima y añadir pruebas dirigidas a la lógica extraída; probar horizontal/vertical, rotación y salida de fullscreen.
- **Navegador/reproducción:** el puente valida origen y limita llamadas de iframes; conservar esas restricciones. La transición HTML5 → puente → `openDetectedStreamInInternalPlayer` → `previewStream` → `MediaPlayerDialog` está localizada. El matching de URL es exacto y puede devolver `false` tras cambios de URL, pero no demuestra la causa del crash. Falta test de handoff y evidencia del fallo en dispositivo/logcat.
- **Miniaturas:** la extracción/validación JPEG y la reparación de miniaturas ya existen. La prueba de escáner actual solo cubre detección de HLS; faltan pruebas de importación/actualización de registros y reescaneo para nombres repetidos, rutas `file://`/ `content://`, AV1/VP9 y carátulas de audio.
- **Backup:** el archivo se limita a 10 MiB y se valida antes de empezar a importar, pero preferencias y DAO se modifican en etapas separadas; no hay rollback global ante fallo intermedio. También se validan tipos, no se restringe explícitamente el esquema de las URL de favoritos/Ver Después/enlaces capturados. Tratar como cobertura de robustez/validación pendiente; revisar compatibilidad con enlaces legítimos antes de restringir esquemas.
- **Privacidad/diagnóstico:** `DlnaCompatibilityTranscoder.kt` registra rutas del comando y parte de la salida FFmpeg; reducir datos de ruta/salida conservando fase, código de salida y error útil. `DiagnosticLogger` ya redacta mensajes/stack traces y tiene pruebas de persistencia y borrado; continuar buscando carreras y comprobar el comportamiento de diagnóstico apagado/Release.
- **Red:** `AndroidManifest.xml` habilita `usesCleartextTraffic=true` globalmente. HTTP puede ser necesario para medios y casting LAN; no deshabilitarlo globalmente sin probar. No se encontró un `network_security_config.xml` con la exploración del árbol de recursos. Auditar posibles restricciones por dominio/local-LAN y redirecciones con credenciales en Media3.
- **Cobertura confirmada:** existen pruebas para política de seguridad del puente WebView, saneamiento de proxy/casting, miniaturas JPEG, normalización de URLs, validación de backups y redacción de diagnóstico. No se encontró una prueba dedicada para el flujo HTML5→reproductor, orientación de `MediaPlayerDialog`, ni cleanup de `DlnaTransportController`.
- **Siguiente fase:** continuar auditoría de reproducción/ciclo de vida y persistencia de biblioteca; preparar una matriz de casos y pruebas antes de cambios funcionales. No marcar como corregido lo que no se haya implementado y validado por CI. Una vez terminado el lote de auditoría, aplicar correcciones pequeñas, esperar cada CI antes del siguiente commit. La prueba física Android 10 / Samsung SM-A750G sigue pendiente.

---

# Actualización operativa — CI #514 completada y siguiente lote (26 de diciembre de 2026)

- **Rama:** `Remejoras-Cambios`.
- **CI #514:** ejecución [52045434035](https://github.com/cdg3888/Plexoh-F2/actions/runs/52045434035), commit `464207fc3218e053af30d1b69a2623ee4e461536`: **SUCCESS**. Pasaron pruebas JVM, compilación APK Debug Test arm64-v8a, Robolectric y Lint/detekt/ktlint/Kover. Release quedó `skipped`. Esto no acredita pruebas físicas ni resuelve por sí solo los crashes reportados.
- **Auditoría adicional del navegador:** `BrowserViewModel.openDetectedStreamInInternalPlayer(rawUrl)` sigue buscando coincidencia exacta contra `DetectedStream.url` o `preferredDownloadUrl`. Si el navegador entrega otra URL tras redirección/normalización, el traspaso puede no encontrar el stream; aún no hay evidencia de que esto sea la causa del crash. No relajar matching ni confianza de origen sin pruebas.
- **Auditoría de cabeceras Media3:** `PlexohMediaCache.kt` configura `setAllowCrossProtocolRedirects(true)` y reutiliza cabeceras filtradas como propiedades predeterminadas. `Cookie` y `Authorization` no se eliminan en `sanitizePlaybackHeaders`. Esto requiere una prueba de redirección cross-origin/HTTPS→HTTP con credenciales señuelo antes de modificar el comportamiento; conservar reproducción autenticada.
- **Auditoría de privacidad:** el redactor tiene pruebas para URLs firmadas, cookies y credenciales. La revisión de `MediaDownloadWorker.kt` sigue pendiente en los caminos de excepciones que envían Throwable directamente a Logcat; no cambiar en bloque logs que aporten diagnóstico útil. El fragmento inspeccionado también contiene logs de exportación/metadata con Throwable y nombre de archivo, que deben evaluarse individualmente.
- **No se hizo todavía un cambio funcional de navegador, Media3, orientación, Chromecast, backup o DLNA en este lote.** Se evita presentar hipótesis como arreglos.
- **Siguiente orden de trabajo:** (1) rastrear callback HTML5 → selección de stream → coordinador → inicialización/cierre del player y preparar prueba de regresión; (2) localizar la ruta exacta del reproductor y cubrir orientación manual/fullscreen horizontal; (3) tests de cleanup de DLNA ante fallo/cancelación; (4) pruebas de redirección Media3 y saneamiento de logs; (5) fault-injection de backup y CaptureQueue; (6) rescan de miniaturas. No hacer otro commit hasta terminar la CI del commit que actualice este maestro. Prueba física Android 10/SM-A750G continúa pendiente.

---

# Estado canónico vigente — 26 de diciembre de 2026

> Esta sección es la referencia operativa actual. Las entradas posteriores a este bloque son historial/evidencia y no deben interpretarse automáticamente como tareas todavía abiertas. Antes de reabrir una tarea, contrastar el código actual, los tests y la ejecución CI más reciente.

## Estado de rama y validación

- **Rama de trabajo autorizada:** `Remejoras-Cambios`. No trabajar sobre `main` ni crear ramas nuevas.
- **Cambios más recientes:** README simplificado en [`c2822fb`](https://github.com/cdg3888/Plexoh-F2/commit/c2822fbfbf28546fb39b2b965df1d4bf969748e7); ajuste de privacidad de cancelaciones en [`464207f`](https://github.com/cdg3888/Plexoh-F2/commit/464207fc3218e053af30d1b69a2623ee4e461536); registro de este cambio en el maestro en el commit actual de esta sección.
- **Última CI funcional confirmada en esta revisión:** Debug Test #511, ejecución [52042258289](https://github.com/cdg3888/Plexoh-F2/actions/runs/52042258289), completada con éxito sobre el commit anterior `b3cbff4`. La actualización solo documental del README no devolvió una ejecución asociada; no atribuirle un resultado de CI que no existe.
- **Alcance validado:** los trabajos incluidos en Debug Test #511 pasaron. Esto no demuestra ausencia de crashes ni valida todos los flujos en dispositivo.
- **No validado:** prueba física Android 10/SM-A750G; reproducción real del vídeo desde navegador; fullscreen horizontal desde Biblioteca/Sniffer/navegador; transmisión Sniffer → Chromecast; APK Release. No generar Release como parte de este trabajo.
- **Regla de ejecución:** no hacer commits mientras haya CI activa; no compilar localmente; correcciones pequeñas y pruebas dirigidas; mantener los flujos existentes de Sniffer/NewPipe/yt-dlp/FFmpeg para sus usos actuales. Karaoke no puede usar FFmpeg como fallback.

## Backlog operativo vigente — orden de prioridad

Los estados describen la evidencia disponible, no una afirmación de que el fallo esté reproducido.

| Prioridad | Área | Estado y siguiente acción |
|---|---|---|
| P0 | Navegador al pulsar Play | **Reportado por el usuario; causa sin confirmar.** Seguir el puente HTML5 → stream detectado → diálogo → coordinator → preparación Media3/LibVLC. Añadir pruebas de matching de URL y de fallo del puente/player; no debilitar validaciones de origen. |
| P0 | Sniffer → Chromecast | **Crash reportado; no reproducido aquí.** La guarda de coordinator añade feedback cuando es null, pero no prueba que resuelva el crash. Inspeccionar callback, sesión, proxy/servidor y limpieza; se necesita diagnóstico Debug/dispositivo para cerrar. |
| P1 | Fullscreen horizontal | **Problema reportado; causa parcial candidata.** Homogeneizar el callback de orientación manual y la lógica automática; cubrir vídeo 16:9, 9:16, dimensiones desconocidas, rotación y restauración en Biblioteca/Sniffer/navegador. |
| P1 | Ciclo de vida DLNA/LAN | **Riesgo estático.** Asegurar cierre del servidor local si falla SetAVTransportURI/Play y al cancelar/finalizar; pruebas de fallo antes/después de iniciar servidor. |
| P1 | Media3 y redirecciones | **Cobertura insuficiente, fuga no demostrada.** Tests same-origin conserva auth; cross-origin elimina Cookie/Authorization; HTTPS→HTTP no filtra credenciales; cubrir HLS y medios autenticados antes de cambiar factories. |
| P1 | Privacidad de Logcat | **Hallazgo estático.** Revisar logs directos de transcodificador y worker que pueden exponer rutas/comandos/Throwable; sustituir por etapa, tipo de error y texto saneado. Auditar emisores y exportación de diagnóstico sin romper el diagnóstico Debug. |
| P1 | Importación de backup | **Riesgo de restauración parcial.** Definir semántica merge/replace y rollback/transaction; inyectar un fallo después de una mutación y comprobar recuperación antes de cambiar implementación. Tratar backups como sensibles. |
| P1 | Biblioteca / miniaturas tras rescan | **Problema reportado; extractor ya valida JPEG.** Seguir la asociación entre scanner, URI, repositorio y thumbnails para `Descargas/Plexoh`; no repetir la hipótesis de que falta compresión JPEG sin nueva evidencia. |
| P1 | Cabeceras del Sniffer | **Privacidad/compatibilidad por verificar.** Rastrear Cookie/Authorization desde detección hasta playback, logs, backup y solicitudes cross-origin; preservar reproducción autenticada. |
| P1 | CaptureQueue | **Manejo de error existente; prueba de integración pendiente.** Probar fallo del DAO al persistir el estado de error, cancelación y recuperación tras reinicio; evitar que un elemento quede en ANALYZING. No reabrir la afirmación ya corregida de que no existe captura de excepción. |
| P2 | Comparación de versión yt-dlp | **Riesgo estático.** `contains` puede comparar mal versiones/sufijos; identificar formato real y añadir casos de prueba antes de reemplazarlo. |
| P2 | Diagnóstico Debug | **Implementación existente; revisar robustez/rendimiento.** Sustituir esperas arbitrarias de tests por sincronización determinista; medir E/S bajo ráfagas antes de optimizar; conservar flush de crash y opción de apagar diagnóstico para ahorrar memoria. En Release no incluir diagnóstico rutinario, salvo el comportamiento mínimo de errores graves acordado. |
| P2 | Manifiesto y seguridad de red | **Revisión pendiente.** Verificar componentes exportados, deep links, concesiones URI, FileProvider y tráfico cleartext antes de cambiar configuración global necesaria para medios heredados. |
| P2 | Actualización de caché | **Decisión funcional pendiente.** El límite de caché se determina al crear el evictor; decidir si los ajustes deben aplicarse en caliente y solo entonces diseñar recreación segura. |
| P2 | Migraciones Room | **Ruta 1→8 ya tiene prueba.** Ampliar solo con fixtures fiables de esquemas intermedios; no marcar tests de migración como ausentes. |

## Cobertura ya existente que no debe repetirse como si faltara

- El workflow Debug Test #511 pasó sus cuatro grupos principales reportados: pruebas JVM, compilación Debug APK, Robolectric y análisis estático/Lint. Revisar el detalle de la ejecución enlazada antes de inferir más alcance.
- `BrowserNavigationPolicyTest` cubre URLs placeholder (`about:blank`) y URLs HTTP/HTTPS reales; el cierre de pestaña aún necesita confirmación física.
- `KaraokeStudioWorkerAndSchedulerTest.concurrentSameFileAndOperationReturnsTheRetainedWorkId` cubre la carrera de trabajo único retenido. No reabrir sin regresión.
- `VideoThumbnailExtractor` ya crea/valida JPEG y tiene pruebas de archivos vacíos/truncados y separación de miniaturas audio/vídeo; el rescan sigue investigándose aguas arriba.
- `PlexohDatabaseMigrationTest` cubre la migración secuencial v1→v8 y preservación de datos.
- `DiagnosticLogger` y `DiagnosticRedactor` ya existen con pruebas; auditar huecos concretos, no proponer reemplazarlos desde cero.
- `DlnaTransportController` todavía necesita pruebas dirigidas de limpieza; los tests existentes de proxy/Cast no sustituyen esos casos.

## Próximo lote de trabajo

1. Completar pruebas dirigidas del navegador→player y corregir el matching de URL solo si los tests confirman el fallo.
2. Corregir el callback de orientación manual con una prueba de regresión para fullscreen horizontal.
3. Añadir pruebas de cleanup del servidor DLNA y corregir los caminos de error confirmados.
4. Sanear los logs directos que revelen rutas/comandos y agregar pruebas de redacción.
5. Añadir tests de redirecciones Media3 preservando la reproducción autenticada.
6. Añadir fault-injection a backup y CaptureQueue antes de cambiar semántica de persistencia.
7. Rastrear el flujo de miniaturas tras rescan desde la biblioteca, y luego verificar yt-dlp/versiones, manifiesto y configuración de caché.
8. Actualizar esta sección después de cada lote con commit, CI exacta, tests ejecutados y validación física pendiente.

---

## Corrección — navegador vuelve a página en blanco al cerrar (2026-12-26)

- Evidencia del usuario: al pulsar la X en una página abierta, la barra muestra `about:blank` y el área de contenido queda completamente blanca, en vez de mostrar la página inicial del navegador.
- Causa identificada en el flujo: `BrowserViewModel.closePage()` limpia la URL de la pestaña y `PlexohWebViewController.closeCurrentPage()` carga `about:blank` para vaciar el WebView. El callback `WebViewClient.onPageStarted()` publicaba ese placeholder a través de `onUrlChanged`, que podía volver a marcarlo como página activa y hacer que `BrowserScreen` mostrara el WebView blanco en vez de `BrowserStartLanding`.
- Corrección aplicada en `PlexohWebView.kt`: ignorar URLs placeholder (vacías o `about:blank`, sin distinguir mayúsculas) en `onPageStarted` y sincronizar los controles de navegación. El estado vacío de la pestaña queda intacto para que se muestre la página inicial.
- Añadido `BrowserNavigationPolicy.kt` y prueba unitaria `BrowserNavigationPolicyTest.kt` para placeholders y URLs HTTP/HTTPS reales.
- Commits funcionales: `099d88295f13a7f846760a4ef7bc490293b628d3`, `16fdcff1f8bd37c864c7f589eb20e1e61f7bf36f`, `2e1ed933e791aa8cca197687d228a320d58f9c5d`.
- Estado: cambio enviado a `Remejoras-Cambios`; pendiente CI Debug. La validación física en Android 10 queda pendiente. No declarar el bug cerrado hasta que CI pase y el usuario confirme que la X vuelve a la página inicial.
- Alcance intencionalmente limitado: no se modificaron pestañas, historial, reglas Shield, Sniffer, Cast ni navegación normal de páginas HTTP/HTTPS.

# Plexoh-F2 — Seguimiento maestro único

## Auditoría adicional dirigida — descargas, caché de reproducción y cola Karaoke (2026-12-26)

- Rama inspeccionada: `Remejoras-Cambios`. Solo auditoría estática; no se modificó código funcional ni se ejecutaron builds locales.
- `MediaDownloadWorker.kt`: el camino general de excepción redacta el mensaje antes de guardarlo en estado/Logcat y registra el throwable por `DiagnosticLogger`, cuyo stacktrace se sanea. Sin embargo, el camino específico de `TimeoutCancellationException` también hace `Log.e(TAG, ..., timeout)`, enviando el throwable directamente a Logcat sin pasar su texto/stacktrace por `DiagnosticRedactor`. Aunque el timeout normal no necesariamente contiene secretos, esto crea una ruta de logging no uniforme; revisar y cubrir con prueba que el mensaje y la cadena de causas no puedan exponer URL/cabeceras. No se cambió todavía.
- `PlexohMediaCache.kt`: las fábricas estática y dinámica permiten redirecciones entre protocolos y aplican las cabeceras filtradas como propiedades predeterminadas. El filtro elimina cabeceras de transporte, pero no excluye `Cookie` ni `Authorization`; en la fábrica dinámica las cabeceras se vuelven a resolver para cada URI abierta, mientras que la fábrica estática reutiliza el mismo mapa. Falta verificar con la versión concreta de Media3 y una prueba de redirección cross-origin si las credenciales se eliminan al cambiar host/protocolo. Hallazgo pendiente de rastreo/prueba; no concluir filtración demostrada ni cambiar la política sin cubrir reproducción protegida.
- `KaraokeWorkScheduler.kt`: la prueba existente `sameFileAndOperationDoesNotCreateDuplicateWorkWhenActive` valida llamadas secuenciales. La consulta de trabajo activo y `enqueueUniqueWork(..., KEEP, request)` son dos operaciones separadas; dos llamadas concurrentes pueden superar ambas la consulta y una puede quedar descartada por `KEEP`, mientras el resultado devuelve el ID del request recién construido. La prueba actual no cubre concurrencia simultánea ni verifica que el ID devuelto corresponda al trabajo persistido en ese caso. Añadir prueba concurrente y ajustar el resultado a la operación realmente persistida antes de cerrar esta brecha.
- Inventario de pruebas: existen `DiagnosticLoggerTest.kt` y `KaraokeStudioWorkerAndSchedulerTest.kt`; el árbol no contiene un test específico identificado como `MediaDownloadWorkerTest` ni `PlexohMediaCacheTest`. Esto no implica ausencia de cobertura indirecta.
- Estado: hallazgos estáticos que requieren pruebas dirigidas; no se declara fuga de credenciales ni duplicación/referencia incorrecta reproducida. Mantener intactos Sniffer, descargas autenticadas, Cast/DLNA y Karaoke IA; no usar FFmpeg como fallback de separación instrumental.


## Corrección y validación — exportación de diagnóstico (2026-12-26)

- Rama: `Remejoras-Cambios`.
- Commit validado: `0831532339cadc19efea913b85b4ebaab98fb0fd` (`fix: serialize diagnostic writes after initial history load`).
- CI #481, run `51989969045`: **success**. APK Debug Test arm64-v8a, pruebas JVM, Robolectric y Lint/detekt/ktlint/Kover pasaron. Release quedó omitido, como corresponde.
- CI #480 falló de forma intermitente en `DiagnosticLoggerTest.immediateExportSnapshotIncludesPersistedHistoryAndRuntimeLogsExactlyOnce` durante la tarea Robolectric TV del job estático; el job separado de tests JVM pasó. Se identificó una carrera probable: un escritor asíncrono podía guardar el buffer de la sesión antes de que la carga inicial fusionara el historial persistido.
- Corrección aplicada: las escrituras asíncronas esperan `initialLoadComplete` antes de tomar `fileMutex` y persistir el búfer. La carga inicial siempre completa la señal en `finally`.
- **Estado:** corrección validada por CI Debug; falta validación física. No ejecutar Release ni build local.
- **Pendiente:** reproducir y capturar el crash al transmitir desde Sniffer a Chromecast con diagnóstico Debug activado. Añadir capturas de excepción no demuestra por sí solo que el crash esté resuelto.

## Auditoría estática inicial — Sniffer → Chromecast (2026-12-26)

- Archivos inspeccionados: `GoogleDlnaScreencastProvider.kt`, `SnifferScreen.kt`, `PlexohActivityCoordinator.kt` y `CastAndProxyTest.kt` en `Remejoras-Cambios`.
- La acción de Sniffer valida la solicitud y la deposita en `PlexohActivityCoordinator`; el proveedor realiza la preparación del stream y conexión/carga en Chromecast. Hay registros de diagnóstico en los caminos de `castMedia`, `castToChromecastDevice` y `loadPendingCast`, incluidos fallos asíncronos del callback de carga.
- Riesgo de observabilidad: un fallo puede producirse antes de llegar al proveedor o en la transición de UI/coordinador; los registros existentes en el proveedor no prueban que se capture el ciclo completo. La auditoría estática no reproduce ni identifica la excepción real del dispositivo.
- No cambiar el flujo de Cast sin el stacktrace real: activar diagnósticos Debug, reproducir desde Sniffer y exportar inmediatamente el historial junto con las incidencias pendientes. Registrar dispositivo/receptor, tipo de stream y momento de la caída sin publicar URLs firmadas, cookies ni cabeceras sensibles.
- Estado: auditoría parcial; prueba física pendiente. No declarar el crash corregido hasta identificar la causa y verificar reproducción.

## Estado operativo vigente

- **Rama de trabajo:** `Remejoras-Cambios`.
- **HEAD actual:** `9a04ddb4604701cac266c388a9e8e1854e1011eb` — `fix: report missing coordinator when casting from sniffer`.
- **CI #509 — run `52035419430`: SUCCESS.** JVM, Robolectric, Lint/detekt/ktlint/Kover y APK Debug Test arm64-v8a finalizaron correctamente; Release quedó `skipped`. [Ver ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52035419430).
- **CI #508 — run `52033970473`: SUCCESS**, commit documental anterior. [Ver ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52033970473).
- **Cambio funcional #509:** `SnifferScreen.kt` ahora informa mediante Snackbar si `activityCoordinator` no está disponible, en lugar de omitir la solicitud de Cast silenciosamente. Esto mejora la observabilidad; **no demuestra que el crash real al transmitir a Chromecast esté solucionado**.
- **Auditoría WebView/Sniffer-Cast (26 dic 2026):** auditoría estática realizada; siguen pendientes pruebas físicas de X/cierre y reapertura del navegador, navegación Browser → Sniffer → Browser y reproducción Sniffer → Chromecast en Android 10.
- **Media3/cache:** en `PlexohMediaCache.kt` se observó `setAllowCrossProtocolRedirects(true)` y no hay exclusión explícita visible de `Cookie`/`Authorization` en el filtro revisado. Esto **no demuestra fuga**. Pendiente comprobar comportamiento real de redirecciones entre hosts y HTTPS → HTTP, y añadir pruebas de regresión específicas sin romper reproducción autenticada.
- **Restricciones operativas:** trabajar solo en `Remejoras-Cambios`; no tocar `main`, no crear ramas, no compilar localmente, no publicar Release y no apilar commits mientras una CI esté activa (`cancel-in-progress: true`).
## 1. Reglas para evitar tareas repetidas

1. Esta sección de estado y la sección 3 (backlog operativo) son la referencia para decidir qué sigue. El historial de CI de la sección 6 es informativo, no una lista de tareas.
2. Cada tarea se cierra una sola vez con evidencia: código inspeccionado, prueba pertinente y CI que valida el commit. Las pruebas físicas se identifican aparte.
3. **No reabrir una prueba ya validada** salvo regresión concreta, cambio de comportamiento o evidencia nueva. Si falta solo prueba física, dejar esa validación residual, no reabrir el trabajo automatizado.
4. Separar siempre: **implementado**, **validado en CI**, **pendiente de auditoría**, **pendiente de prueba física** y **propuesta funcional**.
5. No declarar una auditoría completa si solo se revisó una clase, un test o una muestra de callsites.
6. Antes de empezar una tarea, consultar la lista de pruebas existentes y los últimos commits; añadir solo cobertura nueva que cierre una brecha identificada.
7. Los requisitos de funciones nuevas no prueban que una función esté ausente. Inventariar la implementación real antes de cambiar código.
8. Mantener las versiones de Kotlin/Gradle/AGP/SDK y dependencias, salvo incompatibilidad demostrada.

## 2. Estado validado y cobertura que no debe repetirse

### 2.1 WebView y puente de medios
- **Implementado y cubierto por pruebas automatizadas en CI previas:** migración de `addJavascriptInterface` a `WebMessageListener`, validación de origen/esquema, rechazo de acciones privilegiadas desde iframes, mensajes JSON acotados, cola nativa y control de transferencias Blob/backpressure.
- **CI #380** validó rechazo explícito de operaciones Blob no admitidas; ejecuciones posteriores verdes incluyen la migración y correcciones asociadas.
- **No repetir** pruebas unitarias existentes de origen, esquema, host, puerto, iframes y política same-site sin regresión.
- **Pendiente real:** integración en WebView Android real para navegación, redirecciones, ciclo de vida, Blob, reproducción, vuelta desde Sniffer y fallback cuando no se admite `WEB_MESSAGE_LISTENER`.
- **Pendiente real:** revisar el flujo de `CookieManager.getCookie(targetUrl)` hasta Sniffer/proxy; demostrar que cookies no se filtran a otro origen y que un iframe no confiable no puede forzar el objetivo de inspección.

#### Auditoría consolidada del navegador — 25 dic 2026 (HEAD auditado: `66170f4285a89310a9163363a92f68c7a7448717`)

**Alcance inspeccionado en código:** `PlexohWebView.kt` (puente, cookies, configuración, navegación, descargas Blob, interceptación de red, ciclo de vida y fullscreen auxiliar), `BrowserScreen.kt`, `BrowserViewModel.kt`, `PlexohCookieManager.kt`, `LocalStreamHeaderProxy.kt`, `WebViewBridgeSecurityPolicyTest.kt`, manifiesto y `file_paths.xml`. Es auditoría estática de las fuentes actuales; no equivale a prueba instrumentada sobre WebView Android real.

**Cobertura anterior que se conserva como validada:** puente basado en `WebMessageListener`, normalización de esquema/host/puerto, rechazo de orígenes cruzados, permisos reducidos para iframes y límites/backpressure de Blob ya tienen pruebas automatizadas/historial CI. No reabrir esas mismas pruebas sin regresión. Proxy: Range/HEAD, límites, token, redirecciones, downgrade HTTPS→HTTP y retirada de credenciales cross-origin ya constan como cubiertos en CI previas.

**Hallazgos y límites nuevos de esta pasada:**
- **Puente:** el registro usa `allowedOriginRules = setOf("*")`; la protección real depende de `dispatchMessage → isTrustedWebViewBridgeCaller`, que compara origen normalizado exacto y limita métodos de iframes. Los tests existentes cubren orígenes cruzados, puertos, esquemas y iframes. Mantener el control en cada mensaje; wildcard por sí solo no debe considerarse una allowlist.
- **Compatibilidad del puente:** si `WEB_MESSAGE_LISTENER` no está disponible, el código registra diagnóstico y desactiva el puente privilegiado. El fallback funcional/UX necesita validación real en versiones de WebView antiguas; no reintroducir `addJavascriptInterface` como fallback sin un diseño seguro.
- **Cookies:** hay más de una ruta de obtención: descarga directa por `getCookie(downloadUrl)`, metadatos de medios mediante `buildHeadersForUrl` con comprobación `isSameWebViewSite`, y `shouldInterceptRequest` que enriquece solicitudes observadas con `CookieManager.getCookie(reqUrl)`. La comprobación same-site protege algunas rutas, pero no gobierna todas las rutas de observación. Las cookies devueltas para `reqUrl` son las aplicables a ese destino, pero falta demostrar con integración que no se incorporen cabeceras sensibles a registros persistentes del Sniffer ni que un iframe controle objetivos ajenos. Revisar además el alcance de cabeceras capturadas de solicitudes cross-origin.
- **Configuración de WebView:** JavaScript y DOM storage se habilitan (DOM storage se deshabilita en incógnito); cookies de terceros dependen del ajuste Shield/allowlist; `MIXED_CONTENT_COMPATIBILITY_MODE` y `setSupportMultipleWindows(true)` están activos. No cambiar automáticamente: hace falta probar compatibilidad de sitios y documentar riesgo/efecto del contenido mixto, ventanas emergentes y navegación.
- **Navegación/redirects:** existe política de redirecciones y bloqueo de clics, con excepción temporal/persistente. La revisión estática no demuestra todos los caminos de redirección HTTP, navegación SPA, pestañas emergentes y retorno desde Sniffer. Falta matriz de integración que pruebe navegación principal, subframes, redirects encadenados, popup, back/forward y cambio rápido de pestaña.
- **Blob/descargas:** transferencia por fragmentos limita número de transferencias y memoria, con confirmación de fragmentos y limpieza al destruir WebView. Se necesita probar cancelación/rotación/cambio de pestaña durante transferencia y validar que no queden reservas de memoria atascadas.
- **Ciclo de vida:** el código limpia recursos en `onDispose` y ante `onRenderProcessGone`; queda por validar recomposición, volver Browser→Sniffer→Browser, restauración de pestañas, destrucción del renderer y no duplicación de listeners en dispositivo real.
- **Reproductor interno/fullscreen:** la preferencia de reproductor interno existe y el fullscreen HTML5 se maneja por separado; faltan pruebas físicas 9:16/16:9 y de cabeceras autorizadas, DRM/MSE/blob y orientación. No afirmar que el comportamiento visual está validado por CI JVM.
- **Privacidad de cookies:** `PlexohCookieManager` mantiene cookies importadas en un archivo privado y puede fusionarlas con cookies WebView para exportación/yt-dlp. Es comportamiento sensible existente; no se detectó en esta pasada evidencia suficiente para cambiarlo sin romper sesiones. Deben cubrirse exportación, borrado total, incógnito y separación de sesiones.
- **Manifiesto:** `usesCleartextTraffic=true` global y `MIXED_CONTENT_COMPATIBILITY_MODE` amplían superficie de HTTP. No retirar a ciegas porque Cast/DLNA/servidor LAN y fuentes legítimas pueden depender de HTTP; auditar excepciones por flujo y documentar.

**Estado del navegador después de esta pasada:** auditoría estática ampliada, no cerrada. Se conservan como pendientes reales: (1) instrumentación WebView real para cookies/orígenes/iframes/redirects/Blob/lifecycle; (2) trazado completo de cabeceras sensibles desde interceptación hasta Sniffer/proxy/persistencia; (3) matriz de navegación/ventanas/pestañas y fallback WebView; (4) fullscreen y reproductor interno en dispositivo; (5) compatibilidad HTTP/mixed content y política por origen para HLS/DASH. No se hizo cambio funcional en el navegador en esta auditoría porque faltan pruebas de regresión adecuadas para modificar rutas críticas sin riesgo.

### 2.2 Proxy multimedia, HLS y servidor LAN
Cobertura automatizada ya registrada y validada en distintas CI (incluidas #372, #388, #393, #398, #400–#405, #411 y #422–#423):
- Token de acceso obligatorio por defecto en proxy local tokenizado; rechazo de URL con userinfo.
- Límites HTTP, cabeceras, métodos y rutas; validación MIME; playlist HLS limitada a 2 MiB y respuesta de error para playlist excesiva.
- Range/seek, respuesta 206, rangos inválidos 416, HEAD sin cuerpo y ruta/token desconocido.
- Cancelación de lectura upstream al cerrar el proxy.
- Redirecciones manuales con límite de saltos; redirecciones automáticas desactivadas; rechazo de downgrade HTTPS→HTTP; retirada de Cookie/Authorization/Proxy-Authorization y cabeceras reconocidas como sensibles al cruzar origen.
- Pruebas de credenciales cross-origin en proxy regular y tokenizado, credenciales incrustadas en URL, y preservación de query strings firmadas/escapes porcentuales en reescritura de referencias HLS.
- Reescritura HLS de referencias HTTP(S) relativas/absolutas y conservación de referencias no HTTP(S).
- URL LAN construida con `resolveLanAddress().hostAddress`; test de esquema, host, puerto y ruta tokenizada validado en CI #422. En CI #423 pasó también el conjunto completo de pruebas de regresión y análisis estático.
- **No repetir** los casos concretos anteriores sin una regresión. Estos resultados no demuestran compatibilidad integral HLS/DASH real ni con todos los receptores.

**Pendientes residuales del proxy/LAN:**
- Revisar si los flujos legítimos multi-origen requieren autorización explícita por origen para cabeceras de segmentos/claves HLS/DASH; no restaurar reenvío global de credenciales.
- Probar proveedores HLS/DASH reales: playlists anidadas, segmentos, claves, redirecciones, cabeceras y streams emparejados.
- Revisar ciclo de vida completo del servidor LAN/token en todos los llamadores: inicio, distribución de URL, cierre tras éxito/error/cancelación y ausencia de tokens en logs. CORS comodín es una decisión de compatibilidad que debe evaluarse con receptores, no cambiarse a ciegas.
- Pruebas físicas de Cast/DLNA, redes reales y receptores siguen pendientes.

### 2.3 Diagnósticos y secretos
- **Ya cubierto por pruebas automatizadas en CI #409–#413 y posteriores:** redacción de Authorization/Bearer, Cookie completa (incluidos pares posteriores), secretos y alias como `auth_token`, `bearer_token`, `oauth_token`, `ticket`, `credential`, `secret`, `session_token`, `sid`, `api_token`; firmas URL comunes; credenciales en autoridad URL; sanitización de `exceptionClass` antes de persistencia/exportación; eliminación del cuerpo HTTP remoto de errores de GitHub.
- **No repetir** esos casos de redactor ya cubiertos sin regresión.
- **Cambio reciente en `DiagnosticLogger.kt`, commit `8031a6cd`:** al inicializar, ahora reescribe el archivo de logs existente con contenido saneado y vuelve a guardar los reportes de incidencias saneados después de parsear correctamente el JSON. Los JSON malformados se conservan para diagnóstico. CI #431 y posteriores validan compilación y suites automatizadas, pero aún falta prueba dirigida de migración/saneamiento de archivos antiguos.
- **Pendiente real:** barrido sistemático de todos los callsites de `DiagnosticLogger.record/log`, logs directos, mensajes visibles y exportaciones en todo el repositorio para URLs firmadas, tokens LAN, cookies, cabeceras, rutas privadas y datos personales. Las pruebas del redactor no sustituyen este barrido global.

### 2.4 Cast/DLNA y cancelación
- CI #414 validó limpieza de `pendingCast`, servidor LAN y proxy en callbacks de fallo de inicio/reanudación de sesión.
- CI #417 validó una corrección de propagación de cancelación durante descubrimiento; correcciones posteriores de cancelación y limpieza se integraron y los lotes subsiguientes, incluido #420 y #423, pasaron sus suites automatizadas.
- **No reabrir** las correcciones de callbacks/cancelación ya validadas sin un caso nuevo.
- **Pendiente residual:** evaluar cobertura específica de cancelación de cada operación suspendible cuando los puntos de inyección lo permitan; pruebas físicas de sesiones, desconexión y recuperación con receptores reales.

### 2.5 Descargas, Shorts, actualización y FFmpeg
- Respuesta vacía en descarga secuencial, fallback de actualizador para HTTP 403/429, clasificación de error transitorio frente a ausencia legítima de actualización, y deduplicación de Shorts dentro/entre páginas con preservación de cursor tienen cobertura previa en CI (incluidas #368, #372, #377 y #397).
- Correcciones de ktlint y del test de playlist HLS excesiva quedaron validadas en CI #384.
- Staging cancelable de URI `content://` y limpieza de temporales se incorporaron al código; comprobar el alcance de pruebas existentes antes de abrir otra tarea de cancelación.
- **Pendiente residual:** recuperación de descargas parciales/reanudables, validación de Content-Range y longitud, no promover archivos vacíos/incompletos, cola/progreso al cerrar interfaz y cleanup bajo cancelación real donde no haya cobertura.
- La revisión de fin de paginación/cursor repetido en Shorts sigue pendiente; no repetir la deduplicación ya validada.

### 2.6 Inicio y Ajustes — inventario de código (24 dic 2026)
- `HomeScreen.kt`: el acordeón de herramientas existe y conserva las acciones actuales; en este lote solo se cambia su rótulo visible a “Herramientas”. No se elimina ni reordena ninguna acción.
- `SettingsScreen.kt`: la pantalla “Ajustes y Librerías” ya tiene secciones de Librerías Independientes, Cookies y Sesiones Web, Transmitir a TV, Navegador Web, Media Sniffer y Descargas, Motor de Recorte (Audio y Video), Personalización de Inicio, Turbo/Captura, Seguridad/Respaldo y Diagnóstico. No crear una pantalla de ajustes duplicada.
- `SettingsViewModel.kt`: ya existen setters para tema/acento, tarjeta de portapapeles, accesos directos, motores de recorte, descargas y otras preferencias; `HomeViewModel.kt` expone preferencias de Inicio, accesos directos y estado expandido de Herramientas. Ampliar sobre la arquitectura actual.
- La personalización existente cubre acento de color, tarjeta de portapapeles y accesos directos a sitios. Ordenamiento de tarjetas, búsqueda en Ajustes y categorías plegables siguen siendo propuestas pendientes.
- No se encontraron archivos de pruebas Kotlin con nombres específicos para `HomeScreen` o `SettingsScreen`. Las suites JVM/Robolectric verdes no reemplazan pruebas físicas de interfaz móvil/TV.
- Causas históricas comprobadas en logs: #408 falló en el test de Cookie; #419 por referencia/import de `DiagnosticRedactor`; correcciones posteriores #409 y #420 quedaron verdes. #51587326656 falló por sintaxis en `LocalStreamHeaderProxy.kt`; #51601687936 tuvo aserciones en `CastAndProxyTest.kt:619`; #51665926400 volvió a mostrar `DiagnosticRedactor` sin resolver en `GoogleDlnaScreencastProvider.kt`. La CI #425 verde valida el commit `3f11c1b5` (rótulo de Inicio y maestro), no demuestra por sí sola que esos defectos se hayan corregido en HEAD si sus archivos no cambiaron. Revisar el historial de código asociado antes de cerrar cada incidencia.

## 3. Backlog operativo único — solo trabajo realmente abierto

Los ítems siguientes son pendientes, no afirmaciones de defectos confirmados. Antes de editar, dividir cada ítem en subcasos concretos y marcar por separado los que ya tengan evidencia.

### P0 — Seguridad y privacidad
- [ ] **P0-01 WebView (auditoría estática ampliada el 25 dic; integración aún abierta):** instrumentar navegación/redirects/iframes/Blob/ciclo de vida/fallback; trazar cabeceras y cookies desde interceptación hasta Sniffer/proxy/persistencia; verificar que iframe/SPA no controle objetivos ajenos. Reutilizar pruebas unitarias existentes; no repetirlas sin regresión.
- [ ] **P0-02 Proxy multimedia (residual del navegador):** completar política explícita de autorización de cabeceras por origen para segmentos/claves HLS/DASH y probar proveedores multi-origen reales; no repetir pruebas automatizadas de Range/redirección/filtrado ya validadas. Las redirecciones, downgrade HTTPS→HTTP, Range, cancelación y filtrado de credenciales ya tienen cobertura automatizada; no repetirlas sin regresión.
- [ ] **P0-03 LAN/Cast:** rastrear todos los puntos de inicio/compartición/cierre de URL tokenizada; verificar expiración práctica, limpieza en todos los resultados y que no aparezca el token en logs. Probar CORS y compatibilidad con receptores reales antes de modificar la política.
- [ ] **P0-04 Respaldo:** validación previa de tipos/estructura anidada de `shield` y pruebas negativas/legacy implementadas en `d36344a5`, validadas en CI #427 y confirmadas por las CI posteriores verdes. Auditoría inicial: restauración secuencial no atómica entre preferencias, historial, Shield y tablas Room; allowlist superior se añade en vez de sustituirse; `headersJson` se exporta/importa en claro. Pendiente completar rastreo de persistencia y cobertura de fallos antes de modificar el diseño.
- [ ] **P0-05 Logs/exportaciones:** barrido global de callsites, logs directos, mensajes de UI y exportaciones sigue abierto. Cambio parcial `8031a6cd`: sanea también archivos de diagnóstico heredados al inicializar; CI #431 verde. Falta test dirigido de migración y completar inventario de todos los callsites. No repetir casos ya cubiertos por el redactor.
- [ ] **P0-06 Intents/archivos:** `ShareCaptureActivity` (commit `78b28105`) y `ShareDownloadActivity` (commit `99077d5f`) ahora aceptan solo `ACTION_SEND`/`PROCESS_TEXT`; ambas correcciones validadas en CI #434/#435. Sigue pendiente rastrear URLs con credenciales, destinos loopback/locales en flujos externos, usos reales de FileProvider/permisos y comportamiento Release/Android TV. No declarar cerrada la auditoría completa.

### P1 — Fiabilidad y pérdida de datos
- [ ] Karaoke Studio: ciclo de vida, trabajos duplicados, vuelta a pantalla, WorkManager, estados terminales/retry y cancelación profunda ONNX/FFmpeg.
- [ ] Cola de captura/descargas: persistencia de tareas/progreso ante errores y cierre de interfaz.
- [ ] Descargas reanudables: conservar partes válidas, comprobar Content-Range/longitud, cancelar correctamente y no promover resultados incompletos.
- [ ] Actualizador: frecuencia, HTTP, APK real, ABI y distinción entre “sin actualización” y error transitorio; reutilizar las pruebas ya existentes.
- [ ] Room: migraciones, transacciones, DAOs, restauración y coherencia con preferencias.
- [ ] Procesamiento multimedia/temporales: streams, cancelación, salida acotada, limpieza y errores nativos.
- [ ] Reanudación de reproducción, MediaSession, audio de fondo y PiP sin sesiones duplicadas ni pérdida de posición.

### P2 — Compatibilidad, rendimiento y accesibilidad
- [ ] Cast/DLNA con archivos locales incompatibles, HLS, cabeceras, Range, códecs y transcodificación; no recodificar innecesariamente.
- [ ] Medir Karaoke ONNX en dispositivo real (RAM pico, tiempo, calidad, errores y fallback); no cambiar FFT/modelo/umbrales sin inspeccionar implementación y modelo actuales.
- [ ] Caché multimedia, miniaturas, límites, limpieza y almacenamiento.
- [ ] Accesibilidad, tamaño táctil, TalkBack, D-pad/teclado y rendimiento Android TV.
- [ ] Pruebas Compose UI/instrumentadas donde JVM/Robolectric no cubran interacciones reales.
- [ ] Dependencias y compatibilidad ABI sin actualizaciones masivas.

### Funciones nuevas — backlog de integración
Estas son propuestas que requieren inventario previo; no bloquearlas hasta terminar todas las pruebas físicas.

**Inicio y Herramientas**
- [x] Cambiar el rótulo visible “Herramientas de Sistema” a “Herramientas” sin quitar opciones. Implementado en `app/src/main/java/com/cdgapp/plexoh/ui/screens/home/HomeScreen.kt`; validado por CI #425.
- [ ] Unificar visualmente acceso a Ajustes con “Ajustes y Librerías”, manteniendo una sola pantalla y todas las opciones.
- [ ] Mejorar descubribilidad de acciones frecuentes y navegación móvil/Android TV con D-pad.
- [ ] Personalizar Inicio: ordenar tarjetas, favoritos, ocultar tarjetas solo en Inicio, persistencia local y restauración confirmada.
- [ ] Temas/acento con vista previa, persistencia y contraste; no cambiar automáticamente el diseño actual.

**Ajustes**
- [ ] Categorías plegables y búsqueda por nombre/descripción/valor; el resultado abre categoría y enfoca el control.
- [ ] Preservar opciones, valores, claves de almacenamiento, permisos y comportamiento; no duplicar preferencias.
- [ ] Definir categorías desde controles reales existentes, no desde una lista teórica.

**Navegador**
- [ ] **Pendiente de validación física/instrumentada:** conservar WebView, URL, historial, scroll, pestañas y estado Browser → Sniffer → Browser; comprobar listeners duplicados, renderer perdido, popup/redirects, Blob interrumpido y fallback de WebView. La auditoría estática del 25 dic ya revisó las rutas relevantes.
- [ ] Fullscreen de vídeo 9:16/16:9 desde navegador, Sniffer y biblioteca sin estirar/recortar ni forzar orientación incorrecta.
- [ ] Preferencia persistente de reproductor interno para medios detectados, respetando cabeceras permitidas; documentar límites DRM/blob/MSE.
- [ ] Matriz de integración de User-Agent, buscador, Shield/excepciones, popups/redirecciones, JavaScript/contenido mixto, incógnito, descargas y restauración de pestañas/historial; revisar cabeceras capturadas y cookies en el límite Sniffer/proxy.
- [ ] Evitar listeners duplicados y recargas por recomposición o por abrir/cerrar Sniffer.

**Plexoh Audio Studio**
- [ ] Espacio de trabajo independiente, sin reemplazar Karaoke Studio; biblioteca/proyectos, importación por lotes, cola, progreso, cancelación y resultados.
- [ ] Selector de tareas/modelos y comparación de resultados según capacidades reales.
- [ ] Evaluar edición multipista, mezcla/mastering, normalización, medidores, EQ, compresor/limitador, recorte/unión/división, velocidad con preservación de tono, formatos/metadatos.
- [ ] Explorar restauración, reducción de ruido, BPM/tonalidad, grabación, transcripción y LRC/SRT cuando sean viables.
- [ ] Verificar licencias de código y pesos, tamaño, origen, integridad y compatibilidad antes de integrar modelos. No descargar modelos ni iniciar trabajos pesados sin acción explícita.

**Plexoh Video Studio**
- [ ] Recorte con previsualización, inicio/fin, cancelación y limpieza de temporales.
- [ ] Unión de clips, velocidad, compresión por perfiles, conversión y ajustes de resolución/bitrate/códec.
- [ ] Extraer/reemplazar/sincronizar audio, subtítulos y miniaturas/GIF cuando sea viable.
- [ ] Procesamiento por lotes con progreso, espacio requerido y errores claros.
- [ ] Evaluar Media3 Transformer/MediaCodec; conservar FFmpeg donde se use y evitar recodificación innecesaria. No prometer soporte universal.

**Cola y módulos opcionales**
- [ ] Mostrar progreso y tiempo transcurrido; ETA solo con datos suficientes.
- [ ] Limitar concurrencia para proteger RAM/CPU/batería/almacenamiento.
- [ ] Catálogo opcional con requisitos, tamaño, licencia y descarga bajo demanda.
- [ ] No reemplazar/refactorizar destructivamente Sniffer, NewPipeExtractor, yt-dlp/YTDL, FFmpeg, Media3, LibVLC o Cast/DLNA.

## 4. Criterios de aceptación transversales

- Cada cambio debe registrar: requisito, archivo/método, comportamiento anterior, cambio, prueba de regresión, CI, resultado y riesgo residual.
- CI verde significa solo que los jobs ejecutados pasaron; Release omitido no es Release validado.
- Prueba física se exige para WebView real, proveedores HLS/DASH, Cast/DLNA, Karaoke con archivos reales y navegación Android TV/mando cuando aplique.
- En Karaoke: inspeccionar `OnnxStemSeparatorEngine.kt`, `MdxNetAudioProcessor.kt`, `KaraokeStudioWorker.kt` y pruebas antes de tocar tensor shape, FFT, buffers o modelo. Validar descarga, tamaño, checksum, promoción atómica, cancelación y motivo sanitizado del fallback.
- No descargar modelos grandes ni lanzar tareas pesadas automáticamente.
- Mantener las limitaciones de soporte explícitas; no afirmar compatibilidad universal.

## 5. Próximos pasos en orden

1. **Actualizar continuidad:** estado reconciliado con CI #508 y #509; no repetir la auditoría estática de Navegador/Sniffer-Cast salvo regresión o evidencia nueva.
2. **P0-02 — Media3/redirecciones (siguiente auditoría):** revisar fábricas de `PlexohMediaCache.kt` y cobertura existente; precisar si Media3 reenvía credenciales al cambiar de host o degradar HTTPS a HTTP. Añadir solo pruebas que cubran huecos identificados; no cambiar política de cabeceras hasta demostrar el comportamiento y preservar reproducción autenticada.
3. **P0-03 — LAN/Cast:** rastrear ciclo de vida de URL tokenizada y fallos entre creación del proxy, selección de ruta, conexión de sesión y carga del medio. El crash físico sigue abierto; recoger diagnóstico Debug saneado cuando haya acceso al Samsung SM-A750G.
4. **P0-01 — WebView/Sniffer:** completar trazabilidad de cabeceras/cookies desde interceptación hasta modelo, proxy y persistencia; revisar rutas de popup/Blob/renderer y diseñar matriz de regresión sin duplicar tests existentes.
5. **P0-05 — Diagnóstico:** completar inventario de emisores de errores en navegador, Sniffer/Cast, descargas, reproducción y Karaoke; comprobar escritura/exportación TXT real y toggle Debug. Mantener secretos y URLs firmadas fuera de los registros.
6. **P0-04 — Respaldo:** continuar auditoría de restauración parcial entre preferencias/Room/Shield y tratamiento de `headersJson`; no cambiar formato ni compatibilidad sin plan de migración.
7. **Pruebas físicas pendientes:** navegador X/reapertura, Sniffer → Chromecast y Karaoke ONNX en Android 10/4 GB. CI verde no sustituye estas pruebas.
8. **Funciones nuevas:** tras cerrar los riesgos principales de auditoría, inventariar y probar una herramienta por vez; no iniciar rediseños amplios ni tareas pesadas automáticamente.
## 6. Historial resumido de CI y correcciones relevantes

El historial completo de Actions permanece en GitHub. Esta sección conserva hitos útiles sin convertir cada ejecución en una tarea abierta:

- **#372 / #377:** rangos HTTP LAN y deduplicación de Shorts, respectivamente, validados; no repetir esas pruebas sin regresión.
- **#384:** correcciones localizadas de ktlint y prueba de playlist HLS excesiva validadas.
- **#388 / #393:** reenvío Range del proxy y cancelación de lectura upstream validados.
- **#398 / #400 / #401 / #402:** límites de credenciales cross-origin, rechazo de userinfo y filtrado de Proxy-Authorization; #402 verde.
- **#404 / #405:** comprobación explícita de Proxy-Authorization ausente en solicitudes cross-origin; verde.
- **#408:** fallo de test por salto de línea literal mal formado y fallos de análisis estático; **#409** validó la corrección del test Cookie.
- **#411 / #412 / #413:** cabeceras sensibles cross-origin y endurecimiento del redactor/exportación de diagnósticos validados.
- **#414:** limpieza de recursos al fallar inicio/reanudación de sesión Cast/DLNA validada.
- **#416 / #417 / #420:** correcciones de propagación de cancelación y compilación/tests de sus lotes validados en CI; cobertura específica por operación puede seguir siendo limitada.
- **#419:** fallo de compilación por import faltante corregido y validado en #420.
- **#421 / #422:** pruebas y corrección de URL LAN con host válido; #422 verde.
- **#423:** test/comentario LAN reconciliado y CI completa en success. JVM, Debug, Lint/detekt/ktlint/Kover y Robolectric verdes; Release omitido.
- **#424:** consolidación del maestro en `709d9755`; CI completa en success (JVM, Debug arm64-v8a, Lint/detekt/ktlint/Kover y Robolectric); Release omitido.
- **#425:** cambio del rótulo de Inicio a “Herramientas” validado; no reabrir sin regresión.
- **#439:** run `51729030154`, commit `b6c08d140486a61ee23054414c42c1e1f9a9528f`: JVM, Robolectric, análisis estático y APK Debug arm64-v8a en **success**.
- **#440:** run `51730357334`, commit `7cbcd3c3b518e7a2b267d830a80957031a4302d0`: JVM, Robolectric, análisis estático y APK Debug arm64-v8a en **success**; Release **skipped**. No equivale a prueba física ni Release.
- **#426:** `d36344a5` añadió validación anidada del bloque `shield`; las suites independientes pasaron, pero Kover falló con errores de `MavenArtifactFetcher`. Se detectó que el job combinado carecía de caché Robolectric.
- **#427:** `c83aa4fd` añadió caché de JARs Robolectric al job combinado y terminó con JVM, Robolectric, Lint/detekt/ktlint/Kover y APK Debug arm64-v8a en **success**; Release **skipped**. P0-04 (validación de estructura anidada) queda validado por CI; atomicidad de restauración y `headersJson` siguen pendientes.
- **#428:** CI verde para el commit documental `9845a01d`; todas las comprobaciones ejecutadas pasaron y Release quedó omitido. Sin cambios funcionales respecto al código validado en #427.
- **Siguiente lote:** auditoría de la atomicidad de restauración entre preferencias, Room y Shield, luego tratamiento de `headersJson`; no apilar cambios hasta terminar la CI correspondiente.
- Las ejecuciones fallidas/canceladas se conservan como antecedentes, no como tareas actuales si su causa fue corregida y una CI posterior pasó.
- `main` queda fuera del alcance. No build local, merge ni Release.


## Registro de auditoría — 25 dic 2026 (P0-05)

- **Confirmado por inspección:** la expresión anterior de `DiagnosticRedactor` no reconocía claves JSON entre comillas, porque exigía el separador inmediatamente después del nombre y no contemplaba la comilla de cierre. Se añadió cobertura para claves JSON sensibles entrecomilladas, incluidos `token`, `Authorization` y `Cookie`, preservando las comillas del valor redactado y los valores no sensibles.
- **Prueba añadida:** `redactsQuotedJsonCredentialKeysAndPreservesJsonValueQuotes` en `DiagnosticRedactorTest.kt`. La validación queda **pendiente de CI** hasta que finalice la ejecución disparada por este commit.
- **Truncamiento del log heredado:** la inicialización aplica `takeLast(MAX_LOG_CHARS)` antes de sanear y reescribir. Esto limita el archivo persistido a 256.000 caracteres y puede descartar evidencia antigua; queda pendiente contrastar con el contrato de exportación y la política de retención antes de cambiarlo.
- **P0-05 sigue abierto:** esta corrección cubre un caso específico del redactor; no sustituye el barrido de callsites ni las pruebas de migración del logger.
- **P0-06 sigue abierto:** las actividades de compartir y la política de URL local necesitan auditoría adicional; no se declara mitigado por esta entrega.
- **P0-04 sigue abierto:** restauración parcial y `watchLater.headersJson` requieren rastreo y pruebas antes de corregir.


## Registro de auditoría — 25 dic 2026 (P0-06 / CI #434–#435)

- `ShareCaptureActivity.processIntent`: valida que la acción sea `ACTION_SEND` o `ACTION_PROCESS_TEXT`; commit `78b28105eff4553bc0f0a9e8aefc78b1263b4018`, CI #434 success.
- `ShareDownloadActivity.processSharedIntent`: aplica el mismo control de acción antes de leer extras; commit `99077d5f2ab9be7023e554675f6673fbdc3506ea`, CI #435 success.
- CI #435: JVM, Robolectric, Lint/detekt/ktlint/Kover y APK Debug arm64-v8a success; Release skipped. No es prueba física ni validación Release.
- **P0-06 permanece abierto:** faltan inventario de llamadas a FileProvider y concesiones URI, revisión contextual de URLs con userinfo/loopback/LAN y auditoría de receptores/Android TV. No bloquear genéricamente hosts LAN sin trazar primero los flujos legítimos de Plexoh.
- **Estado operativo:** no hay otra CI funcional activa observada al actualizar este archivo. Esperar a que termine la CI documental que se dispara por esta actualización antes de realizar nuevos commits.


## Registro de auditoría conjunta — 25 dic 2026 (CI #436 y revisión estática)

### CI y alcance
- CI #436, run 51723981102, commit documental 18e6c60c1a5bc550e0ca47a89d95b144b86d1187: **success**. Jobs JVM, Robolectric, análisis estático y APK Debug arm64-v8a completados correctamente; Release quedó omitido.
- Revisado el historial de las últimas diez ejecuciones de `Remejoras-Cambios`: #427–#436 aparecen completadas en success; no había una ejecución activa al iniciar este registro.
- No se hizo build local, no se tocó `main`, no se creó rama y no se cambió código funcional en este pase. La revisión estática no reemplaza pruebas físicas ni permite afirmar que todos los callsites del repositorio estén auditados.

### P0-04 — Backups: hallazgos confirmados
- `PlexohBackupManager.exportBackupJson` serializa `watchLater.headersJson` directamente. La importación lo vuelve a persistir sin filtrar. Puede contener cookies o Authorization de reproducción; el archivo exportado debe tratarse como sensible. No eliminar esas cabeceras sin preservar los flujos protegidos. Pendiente: aviso explícito al exportar y decidir protección/compatibilidad.
- La restauración valida tamaño, versión y estructura antes de escribir, pero después aplica preferencias, historial, Shield, allowlist y DAOs Room en secuencia. No hay una transacción que abarque todos esos sistemas. Un fallo intermedio puede dejar una restauración parcial. No se afirma rollback inexistente como defecto nuevo: es una limitación de diseño ya identificada. Pendiente: estrategia de prevalidación completa, snapshots/rollback o importación por etapas y tests de fallo.
- La allowlist de nivel superior se importa llamando `addToAllowlist` por cada entrada, así que se fusiona con el estado existente, no se reemplaza de manera declarada. Confirmar/documentar si el contrato de respaldo es fusión o restauración exacta antes de cambiarlo.
- Estado: **auditoría de flujo estático confirmada; corrección de atomicidad y contrato de allowlist pendientes**.

### P0-05 — Diagnósticos
- CI #431–#436 validan el código actual y las suites existentes; las pruebas de redactor ya cubren secretos JSON entrecomillados y cabeceras/firmas habituales.
- La inicialización de `DiagnosticLogger` sanea el archivo heredado y conserva como estaba el JSON de incidencias si el parseo falla. El truncamiento con `takeLast(MAX_LOG_CHARS)` puede descartar registros antiguos; no es automáticamente una fuga, pero sí una limitación de retención/forense.
- No existe evidencia suficiente en este pase para cerrar el inventario de todos los callsites de logging/exportación. El buscador de código de GitHub no devolvió resultados útiles; por eso no se declara un barrido global completo. Falta test dirigido del ciclo de vida del logger (archivo heredado, JSON válido y JSON malformado).
- Estado: **redactor validado por CI; migración del logger y barrido global siguen abiertos**.

### P0-06 — FileProvider, intents y URLs
- `FileProvider` está declarado `exported=false` con `grantUriPermissions=true`; `file_paths.xml` incluye `<files-path path="."/>`, que abarca todo el almacenamiento interno privado. Esto no expone por sí solo todos los archivos, pero aumenta el impacto si una URI de archivo interno se concede a un destinatario. No estrechar rutas hasta inventariar cada llamada de creación de URI y cada destinatario.
- La aplicación declara `usesCleartextTraffic=true` global. Es una superficie amplia, pero Plexoh contiene URLs HTTP y servidor LAN/Cast/DLNA; no se puede quitar globalmente sin mapear consumidores y probar regresiones. Evaluar una política de seguridad de red selectiva por dominio/uso.
- Las actividades de compartir tienen validación de acciones en commits validados por #434/#435. Falta inventario completo de callsites FileProvider y de concesiones URI, más prueba Android TV/Release.
- `SocialUrlNormalizer` limita entrada a 1.000.000 caracteres y 100 URLs, normaliza/deduplica y filtra enlaces no descargables en el extractor; no constituye por sí solo una política anti-SSRF. No bloquear hosts privados/loopback globalmente sin separar URLs destinadas a descargas externas de URLs LAN legítimas.
- Estado: **controles de intent implementados; alcance FileProvider, cleartext y política de URL siguen pendientes de rastreo de consumidores**.

### P0-01 / P0-02 — WebView y proxy
- En `PlexohWebView.kt`, el listener WebMessage se registra con reglas de origen `setOf("*")`, pero el callback entrega `sourceOrigin` e `isMainFrame` a la política nativa. La seguridad efectiva depende de esa validación posterior; no cambiar el patrón sin preservar el control y sus pruebas.
- El código usa `CookieManager.getCookie(downloadUrl)` para descargas y `getCookie(reqUrl)` al interceptar recursos. Esto puede ser legítimo para autenticación, pero el flujo completo hasta Sniffer/proxy y las redirecciones no quedó trazado en todos los consumidores; se mantiene abierto el riesgo de filtrado cross-origin hasta probarlo.
- `LocalStreamHeaderProxy` ya tiene cobertura de token, límites, Range, HLS y eliminación de cabeceras sensibles al cambiar de origen. No repetir ni debilitar esas garantías; falta la integración real multi-origen HLS/DASH y la autorización explícita para proveedores que necesitan varios orígenes.
- Estado: **cobertura unitaria previa reconocida; prueba de integración WebView y trazado de cookies siguen abiertos**.

### P0-03 — LAN/Cast/DLNA
- `LanMediaServer` genera un token de 24 bytes mediante `SecureRandom`, codificado Base64 URL-safe sin padding; acepta solo GET/HEAD/OPTIONS en la ruta tokenizada, limita tamaño y cantidad de cabeceras, y valida MIME antes de usarlo en una cabecera HTTP.
- La respuesta CORS usa `Access-Control-Allow-Origin: *`; es compatible con algunos receptores pero permite lectura desde cualquier origen que conozca la URL/token. No cambiarlo sin probar compatibilidad; sí evitar registrar o exponer la URL completa.
- La inspección de esta clase no completa el rastreo de todos los llamadores que inician y cierran el servidor. Pendiente verificar cleanup en todos los caminos y pruebas físicas con receptores reales.
- Estado: **controles locales confirmados; ciclo de vida de todos los llamadores y compatibilidad física abiertos**.

### P1 — Descargas, Room y Karaoke
- `TurboHttpDownloader` conserva la propagación de `CancellationException` en la ruta multiparte y usa archivo de metadatos escrito atómicamente. Valida `Content-Range`, continuidad de ventanas y progreso imposible en funciones con pruebas existentes. La ruta de fallback multiparte borra el parcial/meta y reinicia secuencialmente ante excepciones ordinarias; eso sacrifica progreso previo pero evita reutilizar un parcial potencialmente inconsistente. No se debe convertir una cancelación en fallback.
- `MediaDownloadWorker` repropaga cancelación de WorkManager, clasifica ciertos fallos de red como transitorios y actualiza estado/contadores en rutas de salida. Queda por verificar con pruebas dirigidas la matriz completa de estados y si cada excepción deja el archivo/DB en estado coherente; el log directo de error incluye el objeto throwable y debe considerarse dentro del barrido de secretos.
- `KaraokeStudioWorker` invoca `engine.separateStems` para la separación instrumental y usa el motor para crear vídeo Karaoke; no se observó una llamada directa a FFmpeg en el fragmento de separación. FFmpeg permanece inyectado para la ruta de vídeo/diagnóstico; una inspección parcial no prueba ausencia de fallback dentro de todo el motor ONNX. La promoción de salida usa `publishToPublicDownloads` y luego indexa; quedan pendientes inspección completa de la publicación atómica, cancelación profunda ONNX y prueba con audio real en SM-A750G.
- El test actual de migración Room y las suites de descargas/Karaoke existen; no se declara cubierta toda la matriz de migración, recuperación o ejecución física.
- Estado: **hallazgos estáticos parciales; matrices de fallo/cancelación y validación física siguen abiertas**.

### Cierre honesto de este pase
- No se encontró evidencia suficiente para justificar un cambio funcional seguro y pequeño que cierre de forma completa P0-01 a P0-06 en un solo commit sin rastrear más consumidores. En particular, estrechar FileProvider, cambiar cleartext/CORS o eliminar cabeceras de backup sin ese rastreo podría romper descargas autenticadas, Sniffer, Cast/DLNA o reproducción protegida.
- No marcar P0/P1 como cerrados solo por CI verde. El siguiente lote de implementación debe ser pruebas nuevas del logger y un inventario verificable de llamadas FileProvider/cookies/servidor LAN; después diseñar una restauración de backup recuperable y validar con CI. Las pruebas físicas de WebView, Cast/DLNA y Karaoke requieren dispositivo/receptores reales y quedan separadas de la auditoría estática.


## Registro de continuidad — auditoría posterior a CI #437 (25 dic 2026)

### Ejecución #437 confirmada
- Run `51725936399`, commit `7665ce5af65fe6a947cbdfbedcf17ed43713f2ff`, rama `Remejoras-Cambios`: **success**.
- Jobs verificados: JVM success, Robolectric success, Lint/análisis estático success, APK Debug arm64-v8a success; APK Release skipped.
- Al consultar las últimas 8 ejecuciones de la rama, #437–#430 están completadas en success; no se observó una ejecución activa en esa consulta. No se debe interpretar esto como validación de Release o de hardware real.

### P0-05 — segunda lectura de DiagnosticLogger
- Revisado el ciclo de inicialización y persistencia: lee/sanea el log heredado bajo `fileMutex`; los reportes de incidencias JSON se reescriben únicamente si el documento completo se pudo parsear, y el JSON malformado se conserva.
- `writeIssuesFile(list)` en inicialización se ejecuta dentro del bloqueo ya adquirido y no vuelve a adquirir `fileMutex`; no se encontró deadlock recursivo en esa ruta.
- `log(..., flushSynchronously=true)` escribe directamente el archivo sin adquirir `fileMutex`, mientras las escrituras asíncronas sí usan ese mutex. Esto deja una posible carrera de escritura entre flush síncrono (por ejemplo, crash) y persistencia asíncrona. No se afirma pérdida reproducible sin prueba; añadir test dirigido/estrategia segura de serialización antes de cambiarlo.
- El saneamiento de incidencias se realiza en memoria y después persiste el array parseado; si parseo falla, la excepción se captura y el archivo se mantiene. Falta test de ciclo de vida del logger; no hay un `DiagnosticLoggerTest` en el árbol revisado, solo `DiagnosticRedactorTest`.
- Estado: redactor y CI previa validados; test de migración, carrera de escritura y barrido global de callsites siguen abiertos.

### P1 — segunda lectura de KaraokeStudioWorker
- Para instrumental, el worker llama directamente a `engine.separateStems(...)`; la llamada al `ffmpegBridge` observada en este worker es para diagnóstico y para obtener el bridge, mientras el vídeo usa `engine.createKaraokeVideo(...)`. Esto no demuestra por sí solo que no exista FFmpeg dentro de la implementación completa del motor de vídeo, pero no se observó fallback FFmpeg en la rama de extracción instrumental del worker.
- En cancelación, el worker elimina temporales bajo `NonCancellable` y vuelve a lanzar `CancellationException`; el bloque `finally` también elimina los temporales. La salida pública se publica antes de indexar en biblioteca; un fallo de indexación podría dejar el archivo publicado aunque el trabajo termine en fallo. No se debe borrar automáticamente esa salida válida sin definir contrato de recuperación.
- Falta inspección completa de `publishToPublicDownloads` y del motor ONNX para confirmar atomicidad de publicación y cancelación dentro de inferencia. Prueba física con audio real en SM-A750G sigue pendiente.

### P0-03 — segunda lectura de LanMediaServer
- La clase cierra el socket de escucha, sockets activos y executor al cerrar; el hilo de aceptación llama a `close()` si falla el accept mientras el servidor sigue marcado como activo.
- Para rutas de archivo ordinarias, convierte a ruta canónica y exige que pertenezca a raíces administradas por Plexoh (directorios de archivos privados/cache y carpetas públicas de Descargas/Películas/DCIM). Para `content://`, exige tamaño positivo y abre descriptor al servir; la validez de los permisos URI depende del llamador.
- Se mantienen pendientes los llamadores completos de `start/close`, la exposición CORS `*` y pruebas físicas de receptores; no cambiar CORS ni restringir orígenes sin validar compatibilidad DLNA/Cast.

### P0-06 — limitación de inventario
- Se intentó localizar referencias de `FileProvider`/`getUriForFile` mediante el índice de búsqueda de código conectado, pero devolvió cero resultados no concluyentes. No cuenta como prueba de ausencia de llamadas. El inventario de callsites debe hacerse desde el árbol/código completo antes de tocar `file_paths.xml`.
- No se aplicó cambio funcional en este pase: la evidencia disponible no permite una restricción segura de FileProvider/cleartext/CORS sin trazar todos los consumidores.
- Próximo lote recomendado: obtener inventario verificable de URI grants y consumidores; añadir pruebas específicas de `DiagnosticLogger` para saneamiento de archivo heredado, JSON válido/malformado y concurrencia de escritura; luego ejecutar CI por lote. Mantener intacta la rama `main`, sin builds locales ni Release.


## Registro de continuidad — CI #438 y auditoría dirigida (25 dic 2026)

### CI #438 confirmada
- Run `51727843240`, commit `6926f8a915757e2cf6dd8200d1b76e6b92bcbef4`, rama `Remejoras-Cambios`: **success**.
- Jobs: JVM success, Robolectric success, Lint/análisis estático success, APK Debug Test arm64-v8a success; APK Release skipped.
- No es una prueba física del dispositivo ni una validación de Release.
- Última consulta de ejecuciones de la rama: #438, #437, #436, #435 y #434 completadas con success; no se mostró una ejecución activa en esa consulta.

### P0-06 — lectura directa de configuración FileProvider
- Confirmado en `app/src/main/AndroidManifest.xml`: provider `android:exported=false`, `grantUriPermissions=true`, autoridad `${applicationId}.fileprovider`.
- Confirmado en `app/src/main/res/xml/file_paths.xml`: `external-path` limitado a `Download/`, pero `external-files-path` y `files-path` usan `path="."`; este último cubre el directorio privado de archivos completo.
- Aún falta el inventario completo de emisores URI y flags/grants. La búsqueda indexada por `getUriForFile` devolvió cero resultados, no evidencia ausencia; no restringir paths hasta inspeccionar el árbol y todos los emisores.

### P0-05 — carrera potencial del logger, confirmada en implementación
- Nueva lectura de `DiagnosticLogger.log`: el camino `flushSynchronously=true` ejecuta `logFile.writeText(snapshot)` sin `fileMutex`; el camino normal usa `fileMutex.withLock` y `appendText`/reescritura por límite.
- Esto confirma una falta de serialización entre dos rutas de escritura; todavía no demuestra pérdida/corrupción reproducible. Próximo paso: test dirigido de concurrencia y solución que mantenga flush de crash razonablemente síncrono sin bloquearse indefinidamente. No declarar corregido hasta prueba.

### P1 — publicación de salida Karaoke
- Inspección de `publishToPublicDownloads`: en Android Q+ inserta una fila MediaStore con `IS_PENDING=1`, copia contenido y comprueba bytes > 0 antes de publicar con `IS_PENDING=0`; si falla esa secuencia, intenta borrar la fila insertada. Esto reduce el riesgo de archivos incompletos visibles en esa ruta.
- Para Android anterior a Q, copia a destino público y verifica existencia/tamaño, pero no usa escritura temporal + renombrado atómico; un fallo durante la copia podría dejar un destino parcial. El fallback final usa almacenamiento externo privado de la app y copia directa. Diseñar prueba/recuperación sin borrar una salida válida publicada si falla la indexación posterior.
- El worker publica antes de indexar en biblioteca; la posible discrepancia entre salida publicada y estado del trabajo sigue abierta.

### Próximas tareas — sin cierre prematuro
1. Inventario verificable de `FileProvider`/URI grants en todos los archivos fuente; mapear consumidores antes de cambiar rutas.
2. Añadir pruebas de `DiagnosticLogger` para saneamiento heredado, JSON válido/malformado y concurrencia de escrituras.
3. Revisar callers de `LanMediaServer.start/close` y matriz de cancelación/reintentos de descargas/Karaoke.
4. Mantener las pruebas físicas de WebView multi-origen, Cast/DLNA y separación ONNX en SM-A750G como pendientes explícitos.


## Registro de continuidad — CI #439 y ciclo de vida Cast/DLNA (25 dic 2026)

### CI #439 confirmada
- Run `51729030154`, commit `b6c08d140486a61ee23054414c42c1e1f9a9528f`, rama `Remejoras-Cambios`: **success**.
- Jobs verificados: Compilar APK Debug arm64-v8a, Pruebas Unitarias JVM, Pruebas Robolectric y Lint/Análisis Estático; todos completados con success. Release no forma parte de esta validación.
- La consulta de ejecuciones mostró #439–#434 completadas con success y sin ejecuciones activas en ese momento.

### P0-06 — inventario parcial de emisores de URI
- La búsqueda indexada del repositorio para `getUriForFile`, `grantUriPermission`, `FLAG_GRANT_READ_URI_PERMISSION`, `ClipData.newUri` y `EXTRA_STREAM` devolvió cero resultados; dado que la búsqueda puede limitarse a la rama por defecto, esto **no** demuestra ausencia en `Remejoras-Cambios`.
- Revisadas `ShareCaptureActivity` y `ShareDownloadActivity`: reciben acciones `ACTION_SEND`/ `ACTION_PROCESS_TEXT` y validan la acción; en los fragmentos inspeccionados no se observó uso de FileProvider.
- Estado: configuración del proveedor conocida, inventario de emisores URI sigue sin cerrar. No estrechar `file_paths.xml` todavía.

### P0-03 — seguimiento de ciclo de vida Cast/DLNA
- `DlnaTransportController.play()` cierra la sesión anterior mediante `stop()`; para archivos locales crea `LanMediaServer` y conserva referencia local. `stop()` intenta detener dispositivo y cierra el servidor en `finally`.
- `GoogleDlnaScreencastProvider` mantiene referencias separadas para servidores locales Cast y DLNA; se observan cierres en errores de sesión, preparación de nuevo stream, desconexión, cancelación y fallo/cancelación de transmisión. La inspección estática no prueba todos los interleavings ni la conducta de receptores reales.
- `CastAndProxyTest` incluye pruebas de integración de `LanMediaServer` para Range, HEAD, token desconocido, cabeceras EOF y varias políticas del proxy. No se encontró un test dedicado que compruebe explícitamente cada transición start/close del proveedor.
- Pendiente: test de cierre en error/cancelación y validación física con Chromecast/televisor DLNA real. No cambiar CORS ni la política de servidor sin prueba de compatibilidad.

### Próximas tareas
1. Inspección de callsites restantes de URI y compartir mediante lectura de archivos en la rama activa; las búsquedas indexadas no son concluyentes.
2. Test dedicado de concurrencia y saneamiento heredado de `DiagnosticLogger`.
3. Matriz de cancelación/reintento para `MediaDownloadWorker` y publicación/indexación Karaoke.
4. Pruebas físicas de WebView multi-origen, Cast/DLNA y ONNX en SM-A750G siguen pendientes.

## Registro de continuidad — CI #440 y actualización del maestro (25 dic 2026)

- **CI #439:** run [51729030154](https://github.com/cdg3888/Plexoh-F2/actions/runs/51729030154), commit `b6c08d140486a61ee23054414c42c1e1f9a9528f`, rama `Remejoras-Cambios`: **success**. JVM, Robolectric, análisis estático y APK Debug arm64-v8a completados correctamente.
- **CI #440:** run [51730357334](https://github.com/cdg3888/Plexoh-F2/actions/runs/51730357334), commit `7cbcd3c3b518e7a2b267d830a80957031a4302d0`, rama `Remejoras-Cambios`: **success**. JVM, Robolectric, análisis estático y APK Debug arm64-v8a completados correctamente; Release quedó omitido.
- **Estado de rama antes de esta actualización documental:** HEAD `7cbcd3c3b518e7a2b267d830a80957031a4302d0`. La consulta de las últimas 10 ejecuciones mostró #431–#440 completadas; no había ejecuciones `queued` o `in_progress`.
- **P0-03 Cast/DLNA:** se conserva como auditoría estática parcial. Los callers revisados muestran cierres en rutas de stop/error/cancelación, pero falta test específico de todas las transiciones del proveedor y prueba física con receptor real.
- **P0-05 DiagnosticLogger:** redactor y CI están validados; permanecen abiertas la prueba dirigida de migración de archivos heredados, la carrera potencial entre flush síncrono y escrituras asíncronas, y el barrido global de callsites/exportaciones.
- **P0-06 FileProvider:** la configuración está inspeccionada, pero el inventario de emisores URI y grants no está completo. Las búsquedas indexadas sin resultados no prueban ausencia. No estrechar rutas ni cambiar cleartext/CORS sin mapear consumidores legítimos.
- **No cerrar por CI verde:** P0-01/02 integración WebView y flujo de cookies; P0-04 atomicidad de restauración/headersJson; matrices de fallo/cancelación de descargas/Karaoke; pruebas físicas WebView, Cast/DLNA y ONNX en SM-A750G continúan pendientes.
- **Siguiente paso:** continuar con el inventario verificable de emisores URI y pruebas dirigidas de `DiagnosticLogger`, reutilizando las suites ya verdes y sin reabrir casos cubiertos salvo regresión.


## Ejecución de automatización iniciada — 25 dic 2026 (P0-06)

- **CI #442** (run `51737599379`, commit `9b6162dcb2100a2d5d2c1df26b416b3cd5b28679`) confirmada como **success** en JVM, Robolectric, análisis estático y APK Debug arm64-v8a; Release omitido.
- **Estado de CI antes del cambio:** no se observaron ejecuciones activas en las 30 ejecuciones más recientes consultadas.
- **Hallazgo reproducible P0-06:** `MediaPlayerDialog.kt` convertía `item.filePath` directamente a `File(path)`. Si el valor era `file://...`, se trataba la URI completa como una ruta literal y el archivo válido no se resolvía. Además, `FileProvider.getUriForFile` podía propagar una excepción cuando el archivo no pertenecía a las raíces declaradas.
- **Cambio mínimo:** normalizar URI `file://` a su ruta de sistema de archivos, rechazar rutas vacías/archivos inexistentes/directorios, conservar `content://` y convertir fallos de FileProvider en resultado nulo controlado. No se modificaron `file_paths.xml`, el manifiesto, permisos ni reglas de red.
- **Pruebas añadidas:** `MediaPlayerShareUriTest.kt` cubre ruta normal, URI `file://`, ruta vacía/inexistente y directorio. Resultado pendiente de CI del commit de esta actualización.
- **Riesgo residual:** prueba automatizada no valida apertura/compartición en dispositivos físicos ni todos los consumidores de FileProvider; mantener la auditoría P0-06 abierta.
- **Siguiente paso tras esta CI:** confirmar el resultado real; si falla, analizar logs y corregir el mínimo reproducible. Si pasa, seguir con el inventario restante de FileProvider/intents sin repetir las pruebas de ShareCapture/ShareDownload ya validadas en #434/#435.


## Corrección de regresión — CI #443 (25 dic 2026)

- [CI #443](https://github.com/cdg3888/Plexoh-F2/actions/runs/51739926285) terminó en **failure**: los cuatro tests de `MediaPlayerShareUriTest` fallaron porque el helper invocaba `android.net.Uri.parse` desde JVM sin entorno Android; `ktlint` señaló además orden de imports, import no utilizado y falta de newline final.
- Cambio mínimo preparado: usar `java.net.URI` únicamente para normalizar URI `file:` en `resolveShareFile`; dejar intacta la ruta `content://` del helper de compartir; corregir formato/imports de la prueba.
- La compilación Debug arm64-v8a y Android Lint sí pasaron en #443; esto no sustituye las suites JVM/Robolectric ni el análisis estático completo.
- **Estado de la corrección:** commit y CI nueva pendientes de confirmación. No marcar P0-06 como cerrado; la auditoría de todos los emisores URI y pruebas físicas sigue pendiente.
- **Próximo paso:** validar la CI de la corrección; si falla, inspeccionar logs antes de nuevos cambios. No ejecutar Release ni builds locales.


## Continuidad tras CI #444 — 25 dic 2026

- [CI #444](https://github.com/cdg3888/Plexoh-F2/actions/runs/51744598998), run `51744598998`, commit `3f1bc501889edefafa54cff70256fdab3129b17c`, rama `Remejoras-Cambios`: **success** en JVM, Robolectric, lint/análisis estático y APK Debug arm64-v8a. Release fue omitido.
- La corrección de `resolveShareFile` queda validada por CI para rutas normales, URI `file:`, entradas vacías/inexistentes y directorios. No equivale a validación física de los intents externos ni a inventario completo de FileProvider.
- **Auditoría estática dirigida de `DiagnosticLogger.kt`:** confirmado que `flushSynchronously=true` escribe `logFile` fuera de `fileMutex`, mientras las escrituras asíncronas, la inicialización y `clear()` usan ese mutex. Hay una carrera reproducible por diseño entre el flush síncrono y las operaciones asíncronas; `clear()` también puede competir con entradas encoladas y dejar disco/memoria temporalmente inconsistentes. No se cambia el logger todavía: falta añadir pruebas de concurrencia/clear y definir un mecanismo de serialización que no bloquee ni deadlockee el manejador de crash.
- El logger sí redacciona el contenido cargado del archivo heredado antes de reescribirlo, y redacciona campos al cargar incidencias. Si el JSON de incidencias está malformado, la lectura falla y se conserva el archivo para diagnóstico; la escritura de la lista vacía no se ejecuta porque la excepción salta al `getOrDefault` externo.
- **Próximo paso:** diseñar y probar serialización de escritura/clear de `DiagnosticLogger` sin modificar comportamiento funcional de exportación; en paralelo completar el inventario P0-06 de emisores URI con lectura dirigida de callers. No repetir suites ShareCapture/ShareDownload ya validadas en #434/#435.


## Continuidad de auditoría — CI #445 y barrido URI/DiagnosticLogger (25 dic 2026)

- **CI #445** (run [51746894255](https://github.com/cdg3888/Plexoh-F2/actions/runs/51746894255)), commit `ba8a75d3b0f32aecb7aa41ec7721bc5411475b87`, rama `Remejoras-Cambios`: **success**. En las últimas 12 ejecuciones consultadas, #434–#442 y #444–#445 finalizaron correctamente; #443 es la regresión JVM ya corregida por #444. No había ejecuciones activas en esa consulta. No se ejecutó Release ni build local.
- **P0-05 DiagnosticLogger — revisión ampliada:** se confirma que el flush síncrono de `logFile` escribe fuera de `fileMutex`; puede competir con escrituras asíncronas y con `clear()`. Además, `clear()` elimina archivos mediante una tarea encolada, por lo que una escritura ya encolada puede ejecutarse después y volver a crear contenido. `saveIssuesToDisk` recibe snapshots; dos actualizaciones concurrentes de incidencias podrían escribirse fuera del orden lógico si se encolan desde hilos distintos. Son riesgos de concurrencia derivados del flujo actual; todavía no se han reproducido mediante una prueba de estrés y no deben describirse como fallos observados en producción. No modificar hasta diseñar tests deterministas y proteger el manejador de crash de bloqueos/deadlocks.
- **P0-06 URI/FileProvider — inventario parcial ampliado:** `RoomLibraryRepository.kt` contiene varios `removePrefix("file://")` sensibles a mayúsculas y que no decodifican URI de archivo codificadas (callers alrededor de líneas 598, 666, 670, 686, 815, 826, 980, 1141, 1208 y 1222 en la versión auditada), además de `Uri.parse` para rutas almacenadas. Esto no demuestra que todos sean defectos: falta clasificar si cada valor es una ruta filesystem o una URI real y revisar las pruebas y contratos de almacenamiento antes de tocarlo. `PlexohDownloadsFolderScanner.kt` también parsea el permiso SAF persistido y construye URI de documentos; mantener ese camino separado de rutas locales.
- **P0-04 Backup:** la exportación construye un JSON que incluye `headersJson` de Watch Later. Sigue pendiente confirmar el comportamiento de importación/validación y la atomicidad ante archivo truncado o datos malformados; no se modificó el formato ni se eliminaron cabeceras.
- **Sin cambios funcionales en esta auditoría:** no se alteraron código de reproducción, FileProvider, permisos, WebView, Cast/DLNA ni Karaoke. No se considera cerrada ninguna auditoría física por CI verde.
- **Siguientes pasos concretos:** (1) crear tests dirigidos para orden de escritura/clear y redacción heredada de DiagnosticLogger; (2) clasificar cada caller de `RoomLibraryRepository` por tipo de dato antes de normalizar `file:`; (3) inspeccionar el importador de backup y sus pruebas de fallo; (4) mantener las pruebas físicas de WebView multi-origen, Cast/DLNA y ONNX en SM-A750G como pendientes.


## Auditoría dirigida — URI de biblioteca, backup y logger (25 dic 2026; revisión de HEAD 0601525)

### P0-06 — clasificación de rutas/URI en `RoomLibraryRepository.kt`
Se revisaron los callers relevantes en contexto, no solo coincidencias textuales. **No se modificó código funcional** porque el campo histórico `localFilePath` contiene tanto rutas filesystem como URI `content://`, y una sustitución global podría romper MediaStore/SAF.

- `deleteOwnedLibraryFile` ya separa `content://`, verifica autoridad MediaStore o autoridad del árbol SAF persistido y restringe rutas filesystem a la carpeta pública administrada. Mantener esta protección.
- `renameLibraryItem` detecta esquema `file:` o ruta absoluta, pero construye `File(oldPath)` incluso para `file://...`; este caller merece una prueba y normalización explícita de URI file antes de renombrar.
- El escaneo compara `existingPaths`, genera firmas y obtiene nombres con `removePrefix("file://")`. URI file codificadas pueden no coincidir con su ruta decodificada; los valores `content://` se tratan parcialmente de forma especial. Antes de corregir, añadir pruebas de rutas absolutas, file URI con espacios/Unicode y content URI para evitar mezclar SAF con filesystem.
- La reparación/regeneración de miniaturas y el recorte también usan `removePrefix("file://")`. En thumbnails se comprueba aparte `content://`/URLs remotas en algunos caminos, pero no en todos. No aplicar conversión universal: definir un helper para filesystem path solo tras verificar todos los callers y sus contratos.
- `checkLocalFileExists` reconoce `content://` con ContentResolver; el resto usa `File(path.removePrefix("file://"))`. Es sensible a la representación de URI file y debe cubrirse con pruebas específicas.
- `persistTrimmedPhysicalFile` distingue `content://`; en la rama filesystem elimina prefijo file sin decodificar. Prueba pendiente para reemplazo/recorte de un archivo con URI file, sin cambiar la semántica de eliminación administrada.
- Inventario de coincidencias actual: líneas aproximadas 468–540 (renombrar/eliminar), 598–700 (miniatura/escaneo), 815–826 (regeneración), 980 (limpieza de miniatura), 1112–1141 (persistencia de recorte), 1219–1222 (existencia). El número de línea puede variar; estos rangos describen la revisión realizada, no cierre completo de FileProvider.

### P0-05 — `DiagnosticLogger`
Confirmado en código: el flush síncrono usado por crash escribe fuera de `fileMutex`; `clear()` agenda el borrado bajo el mutex, por lo que tareas anteriores aún en cola pueden volver a escribir; snapshots de incidencias pueden encolarse desde llamadas concurrentes. Son riesgos estáticos, no fallos reproducidos. No se cambió el logger. Próxima prueba determinista debe verificar flush concurrente con append, clear seguido de append, y orden/consistencia de incidencias, sin depender de sleeps ni bloquear el crash handler.

### P0-04 — backup
La suite existente `PlexohBackupImportValidatorTest` cubre versión legacy/actual, estructura superior, tipos anidados, Shield y límite de 10 MiB. No prueba la secuencia completa de importación ni fallos después de modificar preferencias/Shield/tablas. La importación valida primero el JSON completo, pero después actualiza varios almacenes por pasos; la atomicidad global no está garantizada por el código visible. Mantener como riesgo abierto; diseñar pruebas de fallo por etapa antes de cambiar el formato o estrategia de importación.

### Evidencia de CI y siguiente paso
- En la consulta de Actions antes de esta actualización, CI #446 (run `51748428396`) era la última ejecución y estaba en success; no había runs queued/in_progress/waiting/pending.
- Esta actualización es documental, no contiene cambios de Kotlin, configuración ni tests. La nueva CI que se active al guardar el maestro debe comprobarse antes de cualquier otro commit.
- No se hicieron builds locales ni Release. Las pruebas físicas WebView, Cast/DLNA y ONNX en SM-A750G siguen pendientes.


## Continuidad de trabajo — pruebas base de DiagnosticLogger (25 dic 2026)

- Estado previo confirmado antes de preparar el cambio: rama `Remejoras-Cambios`, HEAD `ba9f8de2d24f8fd3944e0d147571be9dcd8cff24`; CI #447 (`51796576118`) completada con `success`. Las 12 ejecuciones más recientes consultadas estaban completadas; no se observó CI activa.
- Se añade `DiagnosticLoggerTest.kt` con dos comprobaciones dirigidas bajo Robolectric: (1) un mensaje con token en URL queda redactado tanto en memoria como en el archivo persistido; (2) un error genera una incidencia pendiente cuyo mensaje y stack trace no exponen el secreto de prueba.
- Estas pruebas cubren el comportamiento base de redacción/persistencia y creación de incidencias; **no** prueban ni resuelven las carreras estáticas entre flush síncrono, escrituras asíncronas y `clear()`. Esas pruebas concurrentes quedan abiertas hasta disponer de un punto de sincronización determinista; no se modifica el logger productivo en este paso.
- No se ejecutaron builds locales ni Release. La validez de compilación y ejecución queda pendiente de la CI que se active tras este commit; no marcar tests como aprobados hasta revisar el resultado real.


## Corrección de prueba de redacción — CI #448 (25 dic 2026)

- [CI #448](https://github.com/cdg3888/Plexoh-F2/actions/runs/51803421987), run `51803421987`, commit `fa3928bd2f1e603f07e562f90b9eea00fe360830`: **failure** en las suites JVM y Robolectric; el job de APK Debug arm64-v8a fue correcto. El fallo puntual fue `DiagnosticLoggerTest.errorLogCreatesRedactedPendingIssue`, línea 48, por el mensaje de excepción de prueba `private-token` sin una clave sensible que permita reconocerlo como secreto.
- Corrección mínima preparada: el mensaje de excepción ahora usa `token=private-token`, de modo que la prueba comprueba que el redactor elimina el valor cuando aparece bajo una clave sensible reconocida. Se conservan las aserciones sobre mensaje de incidencia y stack trace; no se debilitan ni se modifica el logger productivo.
- Alcance: esta prueba valida patrones de redacción reconocidos; no demuestra que cualquier cadena opaca sin contexto pueda identificarse automáticamente como secreto. Las carreras de concurrencia/clear del logger siguen abiertas.
- Verificación previa al commit: rama `Remejoras-Cambios`, HEAD `fa3928bd2f1e603f07e562f90b9eea00fe360830`; las 10 ejecuciones más recientes consultadas están completadas y no hay runs `queued`, `in_progress`, `waiting` ni `pending`.
- Próximo paso: validar el cambio en GitHub Actions. No se ejecutan builds locales ni Release.


## Lote de corrección — resolución de URI file de biblioteca (25 dic 2026)

- **Cambio de código:** `renameLibraryItem` ahora resuelve rutas filesystem absolutas y URI `file://` mediante un helper acotado que decodifica espacios y Unicode. No convierte URI `content://` a rutas de archivo; esa vía sigue usando ContentResolver/SAF.
- **Pruebas añadidas:** ruta absoluta, URI `file://` con espacios, URI con Unicode, rechazo de `content://`, autoridad remota y URI malformada. Son pruebas JVM nuevas; su resultado queda pendiente de GitHub Actions.
- **Alcance limitado:** no se aplicó normalización global a los demás callsites de `RoomLibraryRepository`; el inventario de miniaturas, escaneo y recorte sigue abierto hasta definir pruebas por contrato.
- **DiagnosticLogger:** la prueba de redacción pasó en CI #449; las carreras entre flush síncrono, escrituras asíncronas y `clear()` siguen abiertas. No se cambia la lógica productiva del logger sin pruebas deterministas.
- **Backup:** el validador previo continúa cubierto; no se implementó atomicidad global. La importación modifica preferencias, Shield y tablas por etapas, así que hace falta una estrategia transaccional compatible con los almacenes implicados y pruebas de fallo por etapa antes de cambiar el comportamiento.
- **Pruebas físicas pendientes:** WebView multi-origen, Cast/DLNA y Karaoke/ONNX en SM-A750G. No equivalen a pruebas automatizadas y no se declaran cerradas por CI verde.
- **Restricciones respetadas en este lote:** rama `Remejoras-Cambios`; sin build local ni Release. No iniciar otro commit hasta revisar el resultado de CI.


## Continuidad de auditoría — CI #450 y nuevos hallazgos estáticos (25 dic 2026)

- **Estado de repositorio comprobado antes de esta nota:** rama `Remejoras-Cambios`, HEAD de código `a24cb1a30399c14a2b717c53f974ece373495563`; [CI #450](https://github.com/cdg3888/Plexoh-F2/actions/runs/51811238981) finalizó `success`. En las últimas ejecuciones consultadas no hay runs activos. No se hicieron builds locales ni Release.
- **P0-05 DiagnosticLogger — confirmado en revisión del código vigente:** `log(..., flushSynchronously = true)` escribe el archivo fuera de `fileMutex`; escrituras asíncronas e inicialización sí usan el mutex. `clear()` agenda el borrado, de modo que tareas ya encoladas pueden recrear archivos después. Además, `log()` coordina la lista de incidencias con `synchronized(this)`, pero `removeIssue()` no usa el mismo bloqueo y las escrituras guardan snapshots independientes. Riesgo estático de pérdida/desorden de actualizaciones; aún no se ha reproducido mediante prueba concurrente. No se modificó producción: hace falta una estrategia de serialización y pruebas deterministas que no bloqueen el crash handler.
- **P0-06 biblioteca — nuevo detalle tras CI #450:** el helper `resolveLibraryFilesystemFile` decodifica correctamente URI `file:` para renombrado, pero el inventario muestra callers que todavía usan `removePrefix("file://")` sin decodificar URI ni normalizar mayúsculas, entre ellos `VideoThumbnailExtractor.isImageFileReadable/isImageFileMostlyBlack`, extracción de carátula/audio, extracción de miniatura de vídeo, regeneración de miniaturas, comprobación de existencia y persistencia del recorte. En rutas con espacios/Unicode representadas como URI codificada pueden resolverse a un nombre literal incorrecto. No se aplica reemplazo global: primero separar cada caller por contrato (ruta absoluta, `file:`, `content:`, URL remota) y preservar ContentResolver/SAF.
- **Escáner de Descargas:** conserva URI `content://` para fuentes SAF/MediaStore y usa `ContentResolver`/overloads de `MediaMetadataRetriever` en algunos caminos. En otros, el tratamiento de `file://` sigue eliminando el prefijo manualmente; pendiente añadir cobertura específica de file URI codificada sin cambiar el flujo content URI.
- **P0-04 backup:** la importación valida el JSON completo antes de mutar datos, pero después actualiza preferencias, historial, Shield y varias tablas en etapas separadas. No hay transacción global visible que revierta todas las etapas si una falla después de una escritura. No se cambia comportamiento sin decidir explícitamente la política de reemplazo/mezcla de allowlists y diseñar pruebas de fallo parcial; la suite actual cubre principalmente el validador, no la importación completa.
- **No reabrir:** las pruebas de redacción base del logger aprobadas en CI #449 y la corrección de URI file para renombrado aprobada en CI #450. La cobertura de concurrencia y los demás callers de rutas son brechas distintas, no repetición de las pruebas verdes.
- **Próximo lote de trabajo:** (1) diseñar un punto de serialización único para escrituras y borrado del logger y agregar tests concurrentes deterministas; (2) añadir helper de ruta solo donde el contrato confirma filesystem/file URI, con tests para espacios/Unicode y preservación de content URI; (3) probar fallos parciales del importador de backup y definir la garantía esperada antes de alterar almacenes. Las pruebas físicas WebView, Cast/DLNA y Karaoke/ONNX en SM-A750G continúan pendientes.
- **Estado de esta nota:** documentación de auditoría únicamente; no cambia código de aplicación ni tests. La CI que se active por este commit debe revisarse antes de cualquier commit posterior.


## Auditoría adicional de WebView, miniaturas y servidor LAN — 25 dic 2026

### Hallazgo reproducible corregido — puente JavaScript de WebView
- En `PlexohWebView.kt`, `buildBridgeShimScript()` emitía una llamada a `catch (ignored)` sin el `try {` correspondiente en el bloque de envío `activeBridge.postMessage(...)`. El Java/Kotlin compilaba porque el código afectado es una cadena JavaScript, pero el parser JavaScript del WebView rechaza el script y puede impedir que se instale la fachada `PlexohShieldBridge`, afectando las comunicaciones nativas de protección, detección multimedia y descargas Blob.
- **Corrección mínima aplicada en este lote:** agregar el `try {` que falta antes de recuperar y usar `window.PlexohNativeBridge`, conservando el catch de fallo y su resolución `ok: false`.
- Se añade una prueba de regresión estática a `WebViewBridgeSecurityPolicyTest.kt` que comprueba que el envío está rodeado por try/catch. Esta prueba detecta la omisión exacta; no sustituye una prueba de ejecución con el motor JavaScript real de Android WebView.
- El código queda pendiente de CI tras este commit. No afirmar validación hasta revisar los jobs.

### WebView — límites de la cobertura
- La política de origen normaliza esquema/host/puerto, rechaza credenciales y limita los eventos de iframes a una lista pasiva. El listener se registra con regla de origen `*`, pero la validación nativa compara el origen con la URL vigente antes de despachar cada método; no se cambia esta configuración sin una prueba E2E del ciclo de navegación.
- La revisión estática no verifica comportamiento real de cookies/cabeceras entre CDN y origen, HLS/DASH con múltiples dominios, descargas Blob grandes, pestañas emergentes, recuperación tras cierre del proceso de renderizado ni restauración de navegación. Estas siguen siendo pruebas Android físicas pendientes.
- La prueba nueva inspecciona el texto generado y no valida sintaxis JavaScript completa; agregar ejecución real del script con WebView en dispositivo o un motor JS de test compatible sigue siendo una tarea abierta.

### P0-06 — miniaturas y escáner de Descargas
- Confirmado en `VideoThumbnailExtractor.isImageFileReadable/isImageFileMostlyBlack`: ambas funciones aplican `removePrefix("file://")` y luego `File(...)`, sin decodificar escapes de URI. Rutas codificadas con espacios o caracteres Unicode pueden apuntar a un nombre literal distinto y fallar en validación/detección de imagen.
- Confirmado en `PlexohDownloadsFolderScanner.extractVideoResolutionLabel/extractAudioDurationSeconds`: los caminos `content://` usan `ContentResolver`, pero las demás entradas se pasan a `setDataSource(pathOrUri.removePrefix("file://"))`. Para URI `file:` codificadas falta decodificación explícita. No se hace reemplazo global porque las URI SAF/MediaStore deben seguir en ContentResolver.
- Las pruebas actuales de miniaturas cubren JPEG válido/inválido y separación de carpetas, pero no las entradas URI `file:` codificadas. Añadir pruebas unitarias para espacios/Unicode y preservar el comportamiento de `content://` antes de corregir estos callers.

### Cast/DLNA — revisión estática complementaria
- El servidor LAN limita línea/cantidad/tamaño de cabeceras, valida método y ruta tokenizada, usa token aleatorio de 24 bytes, sanea MIME y valida que archivos filesystem estén dentro de raíces administradas; hay pruebas para MIME malicioso, EOF de cabeceras y token de proxy.
- El servidor se enlaza a `0.0.0.0` y habilita CORS `*` para OPTIONS sobre la ruta tokenizada. Esto parece orientado al acceso desde dispositivos de la LAN y no se marca como defecto confirmado; mantener la comprobación física de que el receptor DLNA reproduce/solicita rangos y que el servidor se cierra al detener o reemplazar la reproducción.
- Las pruebas automatizadas no demuestran compatibilidad de cada TV/receptor con audio, vídeo, cabeceras de rango ni la red real del teléfono. Cast/DLNA físico sigue abierto.

### Estado de ejecución
- Antes de preparar este cambio, HEAD era `c0ab64429e3954b1fcd9907dab71a8f503d46a74`; no había ejecuciones de Actions activas y #451 estaba en success.
- No se hizo build local ni Release. Próximo paso: verificar CI de este cambio; si falla, inspeccionar logs y corregir solo el fallo reproducible. No iniciar otro commit mientras haya CI activa.


## Corrección de CI #452 y normalización acotada de URI multimedia — 25 dic 2026

- **CI #452** (`51819208081`) falló en `bridgeShimGuardsNativePostMessageWithMatchingTryCatch`: la prueba inspeccionaba `buildDocumentStartShieldScript()` en lugar del script real del puente `buildBridgeShimScript()`. Se corrigió el punto de prueba para inspeccionar el generador real; el generador se hizo `internal` únicamente para permitir la prueba. La aserción sigue exigiendo el `try/catch` alrededor de `postMessage`.
- **Miniaturas y metadatos:** añadido `VideoThumbnailExtractor.resolveFilesystemPathOrNull`, que acepta paths sin esquema y URI `file:` locales decodificadas; rechaza `content:` y esquemas remotos. Se aplicó a validación de imágenes, extracción de carátulas, extracción de miniaturas y fallback FFmpeg. El escáner ahora usa el helper en las rutas filesystem, manteniendo `content://` en ContentResolver.
- **Prueba añadida:** rutas `file://` con espacios/Unicode y rechazo de `content://`/URL remota. Estos cambios están preparados en rama y todavía requieren CI; no se consideran aprobados hasta revisar el resultado.
- **Auditoría restante:** `RoomLibraryRepository.kt` conserva callsites de `removePrefix("file://")` en deduplicación, regeneración de miniaturas, limpieza de rutas y persistencia/validación de recortes. Esos callsites siguen abiertos y deben corregirse de forma individual preservando `content://`/SAF. También siguen abiertos los tests deterministas de concurrencia del `DiagnosticLogger`, pruebas de fallo parcial del importador de respaldos y pruebas físicas WebView/Cast-DLNA/Karaoke en SM-A750G.
- No se hicieron builds locales ni Release. Rama obligatoria `Remejoras-Cambios`; no realizar commits posteriores mientras esta CI esté activa.


## Seguimiento de CI #453 y correcciones de prueba/URI — 25 dic 2026

- CI #453 (`51825440367`) terminó en failure. APK Debug arm64-v8a compiló correctamente; JVM y Robolectric fallaron en `bridgeShimGuardsNativePostMessageWithMatchingTryCatch`; el trabajo de análisis estático falló en su paso combinado. Release quedó omitido. La excepción registrada fue `Method toString in org.json.JSONArray not mocked`; esto señala un problema del entorno/prueba, no confirma un defecto funcional del puente.
- La prueba WebView se limita a inspeccionar `buildBridgeShimScript()`, el código pertinente al `try/catch` de `activeBridge.postMessage`, y deja de generar el script de protección no relacionado con esa aserción.
- `RoomLibraryRepository.kt` normaliza los callsites seleccionados con `resolveLibraryFilesystemFile` para decodificar URI `file:` locales; se conserva el valor original si no se resuelve como ruta filesystem y se mantiene el camino específico `content://`. Se formateó el test de URI con espacios/Unicode para evitar líneas excesivas.
- HEAD revisado antes de preparar el lote: `885ed76745c0dcf7bf32255e02f68fa901cd8cd5`; no había ejecuciones queued/waiting/pending/in_progress. Validación queda pendiente de la CI del commit. No se hicieron builds locales ni Release.
- Abiertos: pruebas concurrentes deterministas de `DiagnosticLogger`, pruebas de fallos parciales del importador de respaldos y pruebas físicas WebView multi-origen, Cast/DLNA y Karaoke/ONNX en SM-A750G.


## Auditoría y corrección tras CI #454 — 25 dic 2026

- **CI #454** (`51832036390`) terminó en failure sobre HEAD `11bb962b205429b864b7d0ec19e822ddc047e90c`. APK Debug arm64-v8a compiló; la prueba `bridgeShimGuardsNativePostMessageWithMatchingTryCatch` falló en JVM y Robolectric por comparar indentación literal del script generado con `trimIndent()`. El código fuente sí contiene el `try/catch` alrededor de `activeBridge.postMessage`; el fallo reproducible es la fragilidad de la aserción, no evidencia de un fallo runtime del puente.
- **Corrección mínima preparada:** la prueba localiza declaración, llamada y `catch` por contenido y orden, sin depender de espacios exactos. Conserva comprobaciones de que la llamada y el manejador de error están presentes y ordenados. Pendiente confirmar con CI; no marcar como aprobado hasta que pase.
- **Auditoría estática de DiagnosticLogger:** se confirman riesgos de concurrencia: `flushSynchronously` escribe fuera de `fileMutex`; `clear()` puede competir con escrituras ya encoladas; y actualización/eliminación de `pendingIssues` no comparten una misma sección crítica, además de poder persistirse snapshots fuera de orden. No aplicar un parche de mutex superficial: el crash handler necesita evitar deadlock y el orden de las escrituras debe quedar definido. Requiere diseño serializado y pruebas deterministas.
- **Auditoría estática de PlexohBackupManager:** la validación del JSON ocurre antes de mutar, pero la importación aplica preferencias, historial, filtros/lista permitida y DAOs secuencialmente sin transacción global. Un fallo posterior puede dejar importación parcial. No se implementó rollback ad hoc porque podría sobrescribir datos previos y el proveedor de filtros actualmente tiene semántica de combinación; requiere definir contrato y pruebas de fallos parciales.
- **Estado:** se corrige únicamente la aserción demostrablemente defectuosa. Los dos riesgos anteriores quedan abiertos, sin fingir corrección. No se hicieron builds locales ni Release. Rama exclusiva `Remejoras-Cambios`; esperar la CI de este cambio antes de otro commit.


## Estado actualizado tras CI #455 — 25 dic 2026

- **Rama/HEAD verificados:** `Remejoras-Cambios`, `0e64337a445e385c38245c11dc3be089401f6a70`.
- **CI #455** ([run 51834280686](https://github.com/cdg3888/Plexoh-F2/actions/runs/51834280686)): **success**. APK Debug arm64-v8a, pruebas JVM, Robolectric y análisis estático (Android Lint, Detekt, KtLint y Kover) finalizaron correctamente; Release quedó omitido. Esto valida las suites automatizadas, no las pruebas físicas de WebView ni el comportamiento en dispositivo.
- La corrección de `bridgeShimGuardsNativePostMessageWithMatchingTryCatch` se considera validada en CI: la prueba ya no depende de indentación literal. Sigue pendiente ejecutar el script con WebView Android real.
- **P0-05 DiagnosticLogger sigue abierto:** no se modificó código productivo. Riesgos estáticos: flush síncrono fuera de la serialización de escrituras, `clear()` compitiendo con tareas encoladas y persistencia de snapshots de incidencias fuera de orden. Próximo cambio requiere diseño de orden único que no bloquee el crash handler y pruebas concurrentes deterministas.
- **P0-04 importación de backup sigue abierta:** validación JSON previa sí existe, pero la aplicación de cambios a preferencias, Shield e historial/DAOs es secuencial; atomicidad global no está demostrada. Antes de modificar, definir si cada almacén se reemplaza o combina y diseñar pruebas de fallo por etapa.
- **P0-06 URI de biblioteca:** los cambios recientes normalizan callsites seleccionados, no todo el inventario. Continuar solo con callsites confirmados y tests para rutas absolutas, `file:` codificadas y preservación de `content://`/SAF.
- **Pendientes físicos no cerrados por CI:** WebView multi-origen/cookies/redirects/Blob/lifecycle; Cast/DLNA en receptor real; Karaoke ONNX en SM-A750G con tiempos y memoria medidos.
- No se hicieron builds locales ni Release. No se cambia `main` ni se crean ramas. La CI #455 está terminada y no había ejecuciones activas al preparar esta actualización.


## Actualización operativa tras CI #456 — 25 dic 2026

- **Rama/HEAD comprobados en GitHub:** `Remejoras-Cambios`, `46b79bb3170d11a886ddcd4ed1585ebb62d69a8a` antes de esta actualización documental.
- **CI #456** ([run 51835757116](https://github.com/cdg3888/Plexoh-F2/actions/runs/51835757116)): `success`. APK Debug, pruebas JVM, Robolectric y Lint/análisis estático correctos; Release `skipped`. La CI confirma las suites automatizadas, no las pruebas físicas.
- **CI activa antes de esta actualización:** ninguna en las diez ejecuciones más recientes consultadas. Se verificó la cabeza de rama antes de preparar el cambio.
- **Prioridad de auditoría siguiente:** no repetir las pruebas WebView ya aprobadas. Continuar con (1) diseño y pruebas deterministas de concurrencia del `DiagnosticLogger`, sin bloquear el crash handler; (2) inventario por contrato de los callsites de URI de biblioteca que aún requieran normalización; (3) pruebas de fallos por etapa y definición merge/replace para importación de backups.
- **Pruebas físicas que siguen abiertas:** WebView Android real (cookies, orígenes, redirects, Blob y lifecycle), Cast/DLNA con receptor real y Karaoke/ONNX en SM-A750G. No se declaran cubiertas por CI.
- **Restricciones:** no builds locales ni Release; no tocar `main` ni crear ramas. No iniciar otro commit hasta que finalice la CI disparada por esta actualización.


## Actualización operativa tras CI #457 — 25 dic 2026

- **Rama/HEAD verificados antes de esta nota:** `Remejoras-Cambios`, `19cf84b1b541157cec5e2cdb9b5e69ca9e8e78fe`.
- **CI #457** ([run 51839240871](https://github.com/cdg3888/Plexoh-F2/actions/runs/51839240871)): `success`. APK Debug Test arm64-v8a, pruebas JVM, Robolectric, Android Lint, Detekt, KtLint y Kover correctos; Release `skipped`.
- **CI activa antes de preparar esta actualización:** ninguna en las 15 ejecuciones consultadas. HEAD de la rama coincide con el commit auditado.
- **WebView:** la corrección de la aserción de `try/catch` queda validada en CI. La ejecución del script, cookies multi-origen, redirecciones, Blob y ciclo de vida en WebView Android real siguen pendientes; no repetir los tests unitarios ya verdes sin regresión.
- **DiagnosticLogger — abierto:** flush síncrono escribe fuera de `fileMutex`; `clear()` puede competir con escrituras encoladas; `removeIssue()` no comparte el mismo mecanismo de sincronización que la inserción y snapshots de incidencias pueden persistirse fuera de orden. No cambiar producción hasta diseñar serialización segura para crash handler y pruebas deterministas.
- **Biblioteca/URI — abierto parcialmente:** helper de URI `file:` ya cubre rutas codificadas en los callsites seleccionados; el inventario más amplio debe comprobarse por contrato antes de modificar cada caller, preservando `content://`/SAF. No asumir que la auditoría de tres clases cubre todo el repositorio.
- **Backup — abierto:** el JSON se valida antes de mutar, pero preferencias, Shield y DAOs se actualizan secuencialmente. No se ha implementado atomicidad global; antes, definir semántica merge/replace y pruebas de fallo por etapa.
- **Pruebas físicas pendientes:** WebView en dispositivo Android, Cast/DLNA con receptor real y Karaoke/ONNX en SM-A750G. La CI no cierra estas validaciones.
- **Siguiente orden de trabajo:** (1) actualizar y mantener este archivo maestro; (2) diseñar pruebas deterministas del logger antes de tocar producción; (3) seguir inventario acotado de URI y cobertura de tests; (4) especificar contrato de importación de backups. No builds locales ni Release; no tocar `main`; no hacer commits mientras haya CI activa.


## Registro de continuidad — CI #458 (25 dic 2026)

- CI #458 finalizó con `success` sobre `b0ca465921363bd979d257df2612baeb9d93c1c6`. La rama conserva el árbol completo; no se hizo build local ni Release.
- Se detectó que este archivo aún referenciaba el HEAD anterior (`19cf84b`) aunque la rama estaba en `b0ca465`; esta actualización corrige esa discrepancia.
- **Siguiente trabajo técnico:** diseñar y probar operaciones serializadas para `DiagnosticLogger` (escritura síncrona fuera de `fileMutex`, orden de snapshots, interacción `clear()`/escrituras pendientes y sincronización de `_pendingIssues`). No aplicar un parche superficial que pueda bloquear el crash handler; añadir pruebas deterministas antes de cambiar comportamiento.
- Después: revisar atomicidad/errores por etapas de importación de copias de seguridad sin sobrescribir datos previos. Mantener pendientes físicos separados: WebView real, Cast/DLNA y rendimiento/memoria Karaoke en SM-A750G.

## Estado operativo tras CI #460 — 25 dic 2026

- **Rama/HEAD técnico verificados:** `Remejoras-Cambios`, `83b94f92356a4153e26bd93cf8ba7cd286045aa1`.
- **CI #460** ([run 51864214235](https://github.com/cdg3888/Plexoh-F2/actions/runs/51864214235)): **success**. APK Debug Test solo arm64-v8a, pruebas JVM, Robolectric, Android Lint, Detekt, KtLint y Kover finalizaron correctamente; Release quedó `skipped`. No hubo build local ni Release.
- **Corrección de importación de backup validada por CI:** `PlexohBackupManager.kt` valida los tipos de los 30 campos conocidos de `settings` antes de mutar datos; se añadieron pruebas de tipos incorrectos y combinación válida. La validación de tipos no equivale a validar todos los valores enum ni hace atómica la importación.
- **Backup — sigue abierto parcialmente:** preferencias, Shield y datos de biblioteca/historial se aplican secuencialmente; no existe evidencia de atomicidad global ni pruebas de fallo por etapa. Auditar valores válidos de campos enum/string antes de ampliar el validador, preservando compatibilidad de backups anteriores.
- **DiagnosticLogger — sigue abierto, sin corrección productiva en este lote:** `log(... flushSynchronously = true)` escribe fuera de `fileMutex`; `removeIssue()` no usa el mismo bloqueo que la inserción; snapshots pueden persistirse fuera de orden; la carga inicial puede pisar incidencias de runtime y `clear()` puede competir con escrituras encoladas. La prueba actual es escasa y usa polling. Próximo paso: diseñar serialización que no bloquee el crash handler y añadir pruebas de concurrencia deterministas antes de cambiar la implementación.
- **CI activa al consultar las 10 ejecuciones más recientes:** ninguna; #460 y #459 completadas con éxito. El HEAD de la rama coincide con el commit técnico citado arriba.
- **Pendientes no cerrados por esta CI:** inventario restante de URI de biblioteca; contrato/errores parciales del backup; WebView real (cookies, orígenes, redirecciones, Blob y lifecycle), Cast/DLNA con receptor físico y pruebas de rendimiento/memoria Karaoke/ONNX en SM-A750G. CI verde no sustituye pruebas físicas.
- **Restricciones mantenidas:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, no builds locales ni Release. No hacer commits posteriores mientras la CI disparada por esta actualización documental esté activa.


## Seguimiento operativo — DiagnosticLogger (25 dic 2026)
- **Cambio enviado para validación CI:** serializa el flush síncrono de crash con el mismo `fileMutex` que las escrituras de fondo; invalida escrituras en cola tras `clear()` mediante una generación de logs; hace que las tareas de persistencia lean el estado actual de incidencias al obtener el mutex; utiliza un mismo lock para altas, bajas y reconciliación de incidencias cargadas en `init`.
- Se añadieron pruebas Robolectric para que `clear()` no permita resucitar una escritura encolada y para que la eliminación de una incidencia quede reflejada en disco.
- El cambio **no se considera cerrado hasta que CI termine en verde**. El flush de crash permanece síncrono; no se introduce FFmpeg ni se cambia ningún flujo ajeno al diagnóstico.
- Próximas tareas: auditar valores válidos de campos enum de preferencias antes de ampliar validación del backup; luego recuperación de descargas parciales y matriz de pruebas físicas WebView/Cast/DLNA/ONNX. No declarar pruebas físicas como realizadas sin ejecutarlas.


## Seguimiento de CI #462 y corrección del test de diagnósticos (26 dic 2026)
- CI #462 (`51867026471`, commit `5152aab3`) falló: compilación Debug arm64-v8a y Robolectric pasaron; fallaron la suite JVM/TV y la tarea conjunta de análisis estático.
- El log de CI identifica reglas de formato ktlint en la firma de `DiagnosticLogger.log`, un bloque `ifBlank` y una línea vacía extra en `DiagnosticLoggerTest`. Además, una prueba de persistencia agotó el tiempo de espera con archivos de diagnóstico compartidos por el contexto Robolectric.
- Corrección preparada: aplicar formato Kotlin y aislar el directorio `filesDir` de cada prueba para impedir interferencias entre pruebas concurrentes. Se conserva la cobertura de persistencia.
- Estado: la corrección requiere validación de CI; DiagnosticLogger no se marca cerrado hasta obtener CI verde.


## Seguimiento actualizado — 26 dic 2026 (CI #463)

- **HEAD comprobado:** `5d1059340394d5f7690da8ad8b008178f6c56fdd`, rama `Remejoras-Cambios`.
- **CI #463 / run 51868988234:** `success`. Lint/análisis estático, JVM, Robolectric y APK Debug arm64-v8a correctos; Release omitido. [Ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/51868988234).
- **Corrección mínima de esta actualización:** el test `clearInvalidatesQueuedLogWrites` también usa `isolatedContext()`, evitando compartir el directorio de archivos de la aplicación Robolectric con otras pruebas.
- **Pendiente después de esta corrección:** CI de este commit; pruebas deterministas adicionales de carreras entre `clear()`, escritura síncrona/asíncrona e inicialización del logger; revisar el costo de reescribir el snapshot completo por cada log.
- **Backup:** el validador ya rechaza tipos inválidos, pero aún debe auditarse la validación de valores enum admitidos en preferencias antes de mutar estado. La restauración global sigue sin ser transaccional; no declarar atomicidad.
- **Regla de ejecución:** no hacer más commits mientras la CI del nuevo commit esté activa. Mantenerse en `Remejoras-Cambios`; sin build local ni Release.


## Seguimiento de concurrencia de DiagnosticLogger — 26 dic 2026

- CI #464 (run 51871264640) terminó en success para el padre 03adac3a9d0e503e9ebd692eaa7118fa280d43e4: JVM, Robolectric, lint/análisis y APK Debug arm64-v8a correctos; Release omitida.
- La auditoría estática detectó que el borrado asíncrono de clear() podía eliminar un registro o una incidencia creados inmediatamente después de limpiar. La inicialización también podía mezclar datos antiguos leídos de disco después de un clear() concurrente.
- Corrección mínima preparada en DiagnosticLogger.kt: generación de incidencias, comprobación de generación y estado vacío antes de borrar cada archivo, y comprobación de generación antes de mezclar el estado leído al inicializar. Se mantiene el flush síncrono para errores críticos.
- Se agregaron pruebas Robolectric para que clear() no elimine logs ni incidencias nuevos. Validación pendiente de CI; no se considera cerrado hasta que la ejecución termine en verde.
- Sigue pendiente revisar el coste de reescribir el snapshot completo por cada log y auditar valores enum del respaldo. No hacer otro commit mientras haya CI activa. Mantenerse en Remejoras-Cambios; sin build local ni Release.


## Seguimiento de CI #465 y validación de enums en backups — 26 dic 2026

- CI #465 ([run 51873812290](https://github.com/cdg3888/Plexoh-F2/actions/runs/51873812290)) terminó en **success**: pruebas JVM, Robolectric, Lint/análisis y APK Debug arm64-v8a correctos; Release omitida. HEAD de rama comprobado antes del siguiente cambio: `a44015f0c41442e80b7c420b706285db8167e276`.
- Las pruebas nuevas de `DiagnosticLogger` pasaron en CI. La corrección de carreras entre `clear()`, logs e incidencias queda validada por esas pruebas automatizadas; la revisión de coste por snapshot completo aún queda pendiente.
- **Cambio siguiente preparado:** el validador de backup verifica ahora que los campos enum conocidos de preferencias correspondan a valores reales de sus enums, además de validar tipos. También valida `shield.globalConfig.dohMode` contra `ShieldDohMode`. Se agregaron pruebas para enums desconocidos y se ampliaron los casos válidos.
- Esto evita que una copia con un enum desconocido cambie algunos ajustes y omita silenciosamente otros. No aporta atomicidad global: preferencias, Shield e importación de DAOs siguen ejecutándose por etapas; no se declara rollback ni transacción global.
- Validación de este cambio queda pendiente de CI. No se hizo build local ni Release. Mantener rama `Remejoras-Cambios`; no crear ramas y no hacer otro commit mientras CI esté activa.


## Seguimiento CI #466 y auditoría de restauración parcial — 26 dic 2026

- CI #466 ([run 51875295755](https://github.com/cdg3888/Plexoh-F2/actions/runs/51875295755)) terminó en **success**. Jobs: Lint y análisis estático = success; APK Debug = success; Robolectric = success; JVM = success; Release = skipped.
- Confirmado en código: `importBackupJson` valida el JSON antes de mutar datos, pero después aplica secciones secuencialmente: ajustes, historial musical, Shield, allowlist, favoritos, Ver Después y enlaces capturados. No existe una transacción global; un fallo en una etapa posterior puede dejar etapas anteriores aplicadas.
- Confirmado en código: la importación de Shield combina ciertos mapas/listas con el estado existente; los DAOs usan `upsertAll` para los registros importados. No asumir que el backup reemplaza por completo el estado actual.
- Riesgo funcional pendiente: la función envuelve el proceso en `runCatching`; si una etapa falla después de otras mutaciones, devuelve fallo sin deshacer lo ya aplicado. No implementar rollback improvisado, porque podría borrar datos previos o concurrentes.
- Próxima auditoría: identificar pruebas de `PlexohBackupManager` existentes y diseñar cobertura de fallo por etapa con dependencias controladas. El intento de localizar `PlexohBackupManagerTest.kt` en la ruta convencional devolvió 404; eso no demuestra que no existan pruebas en otra ruta/nombre. Inventariarlas antes de crear nuevas.
- Revisar además validación semántica de campos de registros importados (por ejemplo URL vacía que se descarta y campos opcionales), y exportación interrumpida: el export actual escribe directamente en el URI elegido y puede dejar un archivo incompleto si falla la escritura. Tratar esto como riesgo pendiente, no como defecto corregido.
- No se ha añadido rollback, no se han hecho builds locales ni Release. Rama obligatoria: `Remejoras-Cambios`. Antes de otro commit, verificar que la CI iniciada por esta actualización documental haya terminado.


## Auditoría adicional de validación semántica del backup — 26 dic 2026

- CI #467/run 51877005484 se verificó como success; no había ejecuciones activas al iniciar esta pasada. Rama única: `Remejoras-Cambios`.
- Hallazgo reproducible por inspección: el validador comprobaba que marcas temporales/duración fueran números finitos, pero admitía fracciones y valores negativos; la importación posterior usa `optLong`, lo que puede truncar fracciones y aceptar marcas temporales inválidas.
- Corrección mínima preparada en `PlexohBackupImportValidator`: los campos numéricos de registros (`createdAtMillis`, `addedAtMillis`, `durationSeconds`, `capturedAtMillis`) deben ser enteros finitos no negativos.
- Cobertura añadida para fracciones/negativos y para valores cero/enteros válidos. La validación de CI aún debe confirmar compilación y tests; no se ejecutaron builds locales.
- Límite de arquitectura confirmado: `PlexohBackupManager` importa preferencias, historial, Shield y DAOs de forma secuencial sin transacción común. No se añadió rollback porque las mutaciones cruzan preferencias y varias fuentes persistentes y un rollback improvisado podría sobrescribir cambios concurrentes.
- Exportación: se escribe directamente al `Uri` del proveedor con `openOutputStream`; no existe garantía genérica de escritura atómica para todos los proveedores SAF. No se cambió el protocolo de exportación sin un contrato fiable de reemplazo/renombrado del proveedor. Queda pendiente prueba física con proveedor de documentos y fallo de escritura.
- Prueba de fallo por etapa del manager: no existe test específico del gestor en el directorio de backup y sus dependencias concretas no están abstraídas como una única transacción. No se agregó un test falso ni un refactor amplio; la cobertura de fallos parciales queda pendiente de diseñar inyección/fakes específicos.


## Auditoría de límites Long en registros de backup — 26 dic 2026

- CI #468 (run 51878221726) terminó en `success`; rama `Remejoras-Cambios` verificada y sin ejecuciones activas antes de este cambio.
- La revisión de la validación numérica encontró un borde: comparar solo `Number.toLong()` no demuestra que el valor original quepa en un `Long`; conversiones de valores enormes pueden saturarse. Se ajusta el validador de campos numéricos de registros para comprobar el valor exacto con `BigDecimal`, que debe ser entero, no negativo y como máximo `Long.MAX_VALUE`.
- Se añade una prueba para rechazar `9223372036854775808` y aceptar `9223372036854775807`. Validación pendiente de CI; no se hicieron builds locales ni Release.
- Los números de ajustes tienen un validador separado y se revisarán después de confirmar el alcance de este cambio. Siguen abiertos la importación parcial entre almacenes y la exportación no atómica genérica; no se improvisa rollback.
- Mantener la rama `Remejoras-Cambios`; no tocar `main`, no crear ramas y no hacer otro commit mientras la CI de este cambio esté activa.

## Auditoría de límites Int en ajustes de backup — 26 dic 2026

- CI #469 (run 51879721395) validó con éxito el límite Long de los campos numéricos de registros; no se hicieron builds locales ni Release.
- La revisión confirmó que maxConcurrentDownloads, turboThreadsPerDownload y simpleCacheMaxMb se validaban como enteros finitos, pero sin exigir rango Int; luego importSettingsJson los lee con JSONObject.optInt.
- Corrección mínima: comprobar el valor exacto con BigDecimal, exigiendo un entero dentro de Int.MIN_VALUE..Int.MAX_VALUE, con pruebas negativas para valores fuera del rango.
- La importación secuencial no atómica y la escritura directa al URI SAF siguen pendientes; no implementar rollback global sin un diseño de recuperación seguro.
- Rama obligatoria Remejoras-Cambios; no tocar main, no crear ramas, no builds locales ni Release. Esperar a la CI del próximo commit antes de hacer cualquier otro commit.
## Actualización operativa — 26 dic 2026 (continuidad tras CI #470)

- **Rama verificada:** `Remejoras-Cambios`. La comparación de GitHub confirma que apunta al commit `99f93fe4db783593bcfc9dc2066d9c529cf7e889`; no se detectan commits posteriores en esta rama al momento de la consulta.
- **CI #470:** [run 51880788329](https://github.com/cdg3888/Plexoh-F2/actions/runs/51880788329) terminó en `success`. Debug arm64-v8a, pruebas JVM, Robolectric y análisis estático pasaron; Release quedó `skipped`. No equivale a pruebas físicas.
- **Estado del respaldo:** la validación de campos numéricos de registros dentro de `Long` y ajustes dentro de `Int` está validada por CI #469 y #470, respectivamente. No reabrir esas pruebas sin regresión. Siguen abiertos los riesgos de importación secuencial no transaccional y exportación directa al URI, que puede quedar incompleta si el proveedor interrumpe la escritura.
- **DiagnosticLogger:** las pruebas existentes cubren redacción, persistencia, eliminación de incidencias y casos de `clear()` frente a escrituras posteriores. La revisión estática confirma que el camino normal genera y programa la escritura de un snapshot completo del búfer por cada llamada a `log()`; falta cuantificar el coste y añadir pruebas de concurrencia deterministas para inicialización, `clear()`, escrituras síncronas/asíncronas y snapshots de incidencias. Mantener síncrono el flush del crash handler y no modificar producción hasta que las pruebas estén diseñadas.
- **Auditorías abiertas sin repetir cobertura ya validada:** (1) WebView Android real y rastreo de cookies/cabeceras hasta Sniffer, proxy y persistencia; (2) ciclo de vida y exposición de URL tokenizadas en Cast/DLNA; (3) recuperación y validación de descargas parciales; (4) barrido global de callsites de logs/exportaciones por secretos; (5) pruebas de fallo por etapa en importación/exportación de backups, después de inventariar los tests y definir la semántica merge/replace.
- **Pruebas físicas pendientes:** WebView real (cookies, orígenes, redirecciones, Blob y lifecycle), Cast/DLNA con receptor real y rendimiento/memoria de Karaoke ONNX en SM-A750G. No declarar aprobadas por CI.
- **Restricciones de ejecución:** solo `Remejoras-Cambios`; no modificar `main`, no crear ramas, no builds locales ni Release. No hacer commits mientras haya CI activa; después de este commit documental, esperar a que su CI termine antes de otro commit.

## Auditoría estática integral de bloques abiertos — 26 dic 2026

**Rama examinada:** `Remejoras-Cambios`. **HEAD de código funcional validado:** `99f93fe4db783593bcfc9dc2066d9c529cf7e889` (CI #470 success). **HEAD documental anterior:** `196dfb5ae6885b799e88c8af4094d4cdc4e2966a` (CI #471 success). Se contrastó el backlog con el árbol y el contenido vigente de los motores, Worker, proxy, Sniffer, BrowserViewModel/PlexohWebView, persistencia de cabeceras, respaldo, diagnósticos, Cast/DLNA, actualización, reproducción, cola de captura, Room y Karaoke. La inspección estática no equivale a pruebas instrumentadas ni físicas.

### Hallazgos confirmados y prioridad

1. **P1 — Reanudación real entre ejecuciones no demostrada; evidencia de que hoy se pierde.** `TurboHttpDownloader` sí implementa rangos, metadatos y validación de `Content-Range`, y sus tests cubren rangos incorrectos, fallback y archivos finales. Sin embargo, `NewPipeMediaEngine` crea `newpipe_download_<id>_<uuid>` y lo elimina en `finally`; `YoutubeDLMediaEngine` crea `turbo_temp_<id>_<uuid>` y también lo elimina en `finally`. Por ello, los parciales de esos motores no sobreviven a cancelación/reintento del Worker, aunque el descargador interno pueda reanudar durante la misma invocación. El fallback multiparte de Turbo también borra parcial y metadatos antes de reiniciar secuencialmente ante una excepción ordinaria. **No cambiarlo a un directorio persistente sin contrato de propiedad, limpieza, validación de URL/headers/longitud y tests de reinicio**, para evitar mezclar bytes de dos recursos distintos.

2. **P0 — Riesgo de cabeceras sensibles en reproducción Media3 directa.** `PlexohMediaCache` conserva `Cookie` y `Authorization` en `sanitizePlaybackHeaders` y construye `DefaultHttpDataSource` con `setAllowCrossProtocolRedirects(true)`; esa ruta no aplica el control manual por origen de `LocalStreamHeaderProxy.executeWithSafeRedirects`. Los reproductores Media3 (`MediaPlayerDialog`, `PlexohVideoPlayerPanel` y el factory dinámico de YouTube Hub) pueden consumir headers directamente. La lectura estática no prueba una fuga en ejecución, pero deja una ruta que debe someterse a prueba de redirección same-scheme cross-host y HTTPS→HTTP. **No declarar cerrado P0-02** hasta verificar que Cookie/Authorization/Referer/Origin no se reenvían a un origen no autorizado; no desactivar cabeceras legítimas ni romper HLS/DASH a ciegas.

3. **P0 — Barrido de secretos: hallazgos concretos, inventario global aún abierto.** En `NewPipeMediaEngine` hay mensajes de `DiagnosticLogger.record` que concatenan `cleanUrl` o `videoUrl`; el redactor cubre muchos nombres habituales, pero no garantiza ocultar todo parámetro opaco o firmado. En `MediaDownloadWorker`, mensajes derivados de `progress.errorMessage` llegan a `Log.e` y a `downloadDao.updateStatus`; esas rutas de Logcat/Room no pasan por `DiagnosticRedactor`. Los errores de `DlnaCompatibilityTranscoder` también escriben la línea de comando en Logcat. Los logs centrales sí redaccionan al almacenar/exportar, pero eso no protege las rutas directas. Próxima corrección: registrar host/etapa/código en lugar de URL completa, sanear errores antes de persistirlos y mantener el detalle útil sin rutas privadas ni credenciales. El buscador de código conectado no devolvió un inventario exhaustivo; **no afirmar que todos los callsites del repositorio ya están auditados**.

4. **P0 — Cookies y cabeceras del Sniffer se persisten intencionadamente.** `PlexohWebView.buildHeadersForUrl` añade cookies solo si la URL objetivo y el referer pasan la política same-site; la ruta de interceptación puede capturar cabeceras propias de la petición al recurso. `RealStreamSnifferEngine` elimina cabeceras internas, pero conserva las demás en `DetectedStream.headers`; `SnifferViewModel` las guarda con `HeaderJsonCodec.encode` en Ver Después y `PlexohBackupManager` exporta/importa `headersJson`, URLs originales y normalizadas en JSON sin cifrar. Esto conserva reproducción protegida, pero hace que los backups puedan contener sesiones/cookies y URLs firmadas. No borrar esas cabeceras sin diseñar una alternativa compatible; mantener aviso/almacenamiento seguro y trazado de origen como pendiente.

5. **P0/P1 — Backup: validación previa mejorada, atomicidad no existe.** El validador vive dentro de `PlexohBackupManager.kt` y ya comprueba versión, tamaño máximo de 10 MiB, tipos anidados, enums y rangos `Long`/`Int`; las CI #466–#470 validaron los cambios incrementales. No hay prueba específica de integración del manager en el árbol revisado. La importación aplica settings, historial, Shield/allowlist y DAOs secuencialmente; un error tardío puede dejar datos parcialmente importados. La allowlist superior se fusiona mediante `addToAllowlist`, no reemplaza exactamente. La exportación abre el URI SAF y escribe directamente; una interrupción puede dejar archivo incompleto. **No se implementó rollback improvisado**: primero hay que definir merge/replace y un plan seguro de recuperación por etapa, y probar fallos reales del proveedor de documentos.

6. **P1 — DiagnosticLogger: carreras principales corregidas; rendimiento y pruebas siguen abiertos.** La versión actual serializa escrituras mediante `fileMutex` y usa generaciones para impedir que `clear()` borre logs/incidencias nuevos; las CI #463–#465 pasaron. El camino normal convierte el búfer en snapshot completo por llamada y programa una escritura completa del archivo por llamada; con ráfagas puede generar trabajo redundante y presión de E/S. Las pruebas de `DiagnosticLoggerTest` aún usan `Thread.sleep`/polling en algunos casos, por lo que no son pruebas deterministas de todas las intercalaciones de init/clear/flush. No tocar producción hasta añadir una medición y pruebas de concurrencia deterministas; preservar el flush síncrono del crash handler.

7. **P0/P2 — FileProvider y URIs.** Manifiesto: provider no exportado con grants de URI; `file_paths.xml` mantiene `external-files-path path="."` y `files-path path="."`. Se verificó el uso de `FileProvider.getUriForFile` en el diálogo de reproductor para compartir/abrir archivos y en el actualizador al abrir la APK. Los flags de lectura están presentes en esos intents. El alcance amplio no es exposición pública automática, pero cualquier emisor que conceda una URI a un archivo privado aumenta el impacto. Falta completar inventario exhaustivo de emisores, destinatarios, grants y rutas de entrada, además de probar Android TV/instalación. No estrechar paths antes de verificar todos los consumidores.

8. **P0/P2 — Cast/DLNA y servidor LAN.** `LanMediaServer` usa token aleatorio de 24 bytes, valida ruta exacta, método, MIME, límites de líneas/cabeceras y rangos; CORS es `*` y el servidor escucha en interfaces LAN. El proveedor principal contiene limpieza en caminos de fallo/cancelación, pero la expiración del token depende de cerrar el servidor y no hay prueba física de todos los receptores. `DlnaTransportController.play` también puede crear un servidor local cuando recibe una ruta local directamente; si una acción DLNA falla después de crear ese servidor, esa instancia queda viva hasta una llamada posterior a `stop()`. Verificar si ese camino se usa fuera del proveedor y añadir cleanup en fallo antes de darlo por cerrado. No cambiar CORS ni el protocolo sin probar televisores/receptores reales.

9. **P1 — Carrera en alta de trabajos Karaoke.** `KaraokeWorkScheduler.enqueue` consulta primero si existe trabajo activo y luego llama `enqueueUniqueWork(..., KEEP, request)`; bajo dos llamadas simultáneas, WorkManager puede conservar el trabajo de la otra llamada y descartar el `request.id` recién creado, mientras el método devuelve ese ID como `ENQUEUED_NEW`. Es una ventana check-then-enqueue que puede hacer que la UI observe un ID que no representa el trabajo conservado. No se encontró test dirigido para esta carrera. Corregir consultando el trabajo efectivo después del enqueue y añadir una prueba concurrente con WorkManager de prueba.

10. **P1 — Cola de captura y estados.** `CaptureQueueRepository.launchLinkAnalysis` actualiza a `ANALYZING` antes de extraer metadatos y maneja el `Result` devuelto; no se observa una protección exterior que garantice un estado terminal si la implementación lanza una excepción en lugar de devolver `Result.failure`. Añadir cobertura de excepción inesperada/cancelación y verificar que no queden elementos eternamente en `ANALYZING`. La cola usa intentos en memoria, por lo que ese contador no sobrevive al reinicio del proceso.

11. **P1/P2 — Actualizador de componentes.** `GitHubAppUpdateManager` valida host/esquema inicial y final, tamaño, APK/manifest y SHA-256 cuando GitHub publica digest; mantiene temporal y limpia al terminar. El worker periódico de `LibraryUpdateCheckWorker` ejecuta `updateComponent` para componentes autoactualizables sin pedir confirmación en ese camino. Esto debe contrastarse con la política de actualizaciones manuales del proyecto antes de mantenerlo. `LibraryUpdateManager` compara yt-dlp con `!currentYtdlp.contains(latestYtdlp)`, comparación textual susceptible a falsos positivos/negativos; reemplazar solo después de definir el formato exacto de versión instalado y reutilizar una política de comparación probada. La prueba de APK real/ABI en dispositivo no queda cubierta por CI JVM.

12. **P1/P2 — Caché, Room y reproducción.** `PlexohMediaCache.maxBytes` se calcula una sola vez al construir el objeto; cambiar `simpleCacheMaxMb` durante la sesión no modifica el evictor ya creado hasta recrear la caché/proceso. `PlexohDatabase` está en versión 8 con migraciones 1→8 y `exportSchema=false`; no se encontró una matriz de pruebas de migración completa en los tests revisados, por lo que el historial de migraciones sigue necesitando fixtures de cada versión anterior. El servicio MediaSession libera player/sesión en `onDestroy`; falta prueba instrumentada de reconexión, listeners duplicados, audio de fondo, PiP y restauración de posición. Las rutas directas Media3 requieren además la prueba de redirecciones sensibles del punto 2.

13. **Karaoke ONNX — protección que debe conservarse.** `OnnxStemSeparatorEngine.separateStems` utiliza ONNX para separar stems y devuelve error si no genera un instrumental válido; el código observado no usa FFmpeg como sustituto de la separación IA. FFmpeg sí se usa para decodificar/remuestrear la entrada y exportar el WAV/otro formato, así como para vídeo karaoke, lo que es distinto de usarlo como motor alternativo de separación. La descarga del modelo tiene staging y verificación SHA-256. No cambiar tensor/FFT/modelo ni declarar rendimiento aprobado sin medir memoria/tiempo/calidad en el SM-A750G real.

### Estado tras la auditoría

- **Código modificado en este pase:** ninguno. No se hicieron builds locales ni se publicaron releases.
- **Validado por CI y no reabrir sin regresión:** límites de backup, enums y pruebas existentes de rango/Content-Range, redactor, controles del puente WebView y redirecciones del proxy local.
- **Correcciones de código justificadas para el siguiente lote:** (a) cerrar la ruta directa Media3 con headers sensibles mediante política de redirect por origen y tests; (b) evitar URLs/errores sensibles en logs directos y estados persistidos; (c) resolver la carrera de ID en `KaraokeWorkScheduler`; (d) asegurar estado terminal de análisis de captura ante excepciones; (e) decidir la política de actualización automática; (f) diseñar persistencia de parciales segura, no simplemente quitar el borrado de temporales.
- **Pendiente de auditoría exhaustiva:** inventario global de callsites de logs/exportaciones y de emisores/grants FileProvider; pruebas de fallo por etapa del manager de backup; matriz de migraciones Room; pruebas dirigidas de carrera/estado Worker.
- **Pruebas físicas pendientes y no sustituibles por CI:** WebView Android real (redirects, cookies, Blob, ciclo de vida y fullscreen), proveedores HLS/DASH reales, Cast/DLNA con receptor, instalación APK/ABI y rendimiento/memoria ONNX con audio real en SM-A750G. D-pad/TalkBack/Android TV también requieren dispositivo o pruebas UI instrumentadas.
- **CI al inicio de esta actualización:** últimas 10 ejecuciones consultadas, #471–#462, todas completadas; #471 success y #462 failure histórico ya corregido en ejecuciones posteriores. No había CI activa antes de registrar este informe. Esperar a que termine la CI de este commit documental antes de otro commit.


## Auditoría de seguimiento — 2026-12-26 (segunda pasada)

Esta pasada volvió a leer el código vigente de `Remejoras-Cambios` y contrastó los hallazgos contra los archivos actuales; no se modificó código funcional ni se ejecutaron builds locales.

### Hallazgos confirmados con ubicación

1. **P0 — Redirecciones de Media3 con cabeceras sensibles.** En `app/src/main/java/com/cdgapp/plexoh/data/playback/PlexohMediaCache.kt`, tanto `buildCacheDataSourceFactory` como `DynamicHeaderHttpDataSource.open` activan `setAllowCrossProtocolRedirects(true)`. `sanitizePlaybackHeaders` elimina cabeceras de transporte, pero no elimina `Cookie`, `Authorization`, `Referer` ni `Origin`. La ruta directa Media3 no usa el control de origen de `LocalStreamHeaderProxy`. Confirmado por lectura del archivo actual; todavía no se ha reproducido en una prueba HTTP. No quitar cabeceras indiscriminadamente porque podría romper streams autenticados/HLS/DASH. Próximo paso seguro: pruebas de redirección same-scheme cross-host y HTTPS→HTTP, y política de reenvío por origen antes de cambiar el comportamiento.

2. **P0 — Mensajes de error de descarga se persisten y escriben sin redacción previa.** En `app/src/main/java/com/cdgapp/plexoh/data/worker/MediaDownloadWorker.kt`, las líneas vigentes que procesan `progress.errorMessage` asignan ese texto a `lastFailureMessage`, lo pasan a `downloadDao.updateProgress` y lo escriben directamente en `Log.e` y `DiagnosticLogger.record`. El `catch(Throwable)` también persiste `t.message` mediante `downloadDao.updateStatus`; Logcat recibe el mensaje junto con el throwable. Aunque `DiagnosticLogger` redacta sus propias entradas, eso no protege el Logcat directo ni los campos de error guardados en Room. Corrección mínima propuesta: redactar el texto antes de Logcat y persistencia; no registrar el throwable completo en Logcat cuando pueda contener URL/cabeceras sensibles; mantener el tipo de excepción y contexto de etapa.

3. **P1 — Carrera residual de ID en el scheduler de Karaoke.** En `karaoke-studio/src/main/java/com/cdgapp/plexoh/karaoke/data/worker/KaraokeWorkScheduler.kt`, el método sí espera `enqueueUniqueWork(...).result.get()`, pero devuelve siempre `request.id` con `ENQUEUED_NEW`. Si `ExistingWorkPolicy.KEEP` conserva un trabajo que otra llamada encoló primero, el ID devuelto puede no representar el trabajo efectivo. La espera garantiza que la operación se complete, no que ese request haya sido el aceptado. Falta prueba concurrente; la corrección debe consultar el trabajo efectivo por nombre único y devolver su ID/resultado real.

4. **P1 — Redactor central con cobertura finita de claves.** `DiagnosticRedactor.kt` redacta credenciales de URL, cabeceras conocidas y una lista de parámetros/alias sensibles; los tests cubren firmas y varias variantes. Esto no demuestra que se eliminen todos los parámetros opacos o específicos de proveedores. Los callsites de Logcat/Room descritos arriba además pueden evitar el redactor por completo. Mantener el redactor central y añadir pruebas con parámetros de URL desconocidos/firmados sólo tras definir una estrategia que no borre parámetros inocuos útiles.

5. **P1 — Pruebas pendientes de cola de captura.** `app/src/main/java/com/cdgapp/plexoh/capture/CaptureQueueRepository.kt` marca elementos como `ANALYZING`; falta prueba dirigida que fuerce una excepción inesperada de la implementación de análisis y verifique un estado terminal recuperable. No se afirma todavía que la excepción ocurra en producción.

### Evidencia y límites de esta pasada

- Archivos releídos: `PlexohMediaCache.kt`, `DiagnosticRedactor.kt`, `DiagnosticRedactorTest.kt`, `MediaDownloadWorker.kt`, `DiagnosticLogger.kt`, `KaraokeWorkScheduler.kt` y `CaptureQueueRepository.kt`.
- HEAD de referencia al comenzar: `1d885d67cbfd289b26562c1e3bed6b689abfa994`; rama `Remejoras-Cambios`.
- GitHub Actions #472 (`51894690474`) estaba `completed/success`; las ocho ejecuciones más recientes consultadas no incluían estados activos. No se inició build local, Release ni prueba física.
- En esta pasada no se hizo corrección funcional. Siguiente lote recomendado: corrección y tests de redacción en `MediaDownloadWorker`; después, pruebas y control de origen para redirects Media3. No cambiar simultáneamente los dos subsistemas ni afirmar que el riesgo de redirecciones está corregido hasta que los tests lo demuestren.

## Auditoría de seguimiento — 2026-12-26 (tercera pasada)

### Estado de CI previo
- CI #474, run `51898923188`, commit `dc80c4fd5354c1f14b86d80713963a326314d2aa`: **success**. Lint/análisis estático, APK Debug Test arm64-v8a, JVM y Robolectric pasaron; Release fue omitido. Esto valida el cambio del worker de descarga, no el resto de hallazgos de esta auditoría.
- Auditoría realizada sobre la rama `Remejoras-Cambios`. No se ejecutó build local ni prueba física.

### P0-07 — Redirecciones de reproducción directa Media3: riesgo confirmado por configuración
- En `app/src/main/java/com/cdgapp/plexoh/data/playback/PlexohMediaCache.kt`, `buildCacheDataSourceFactory` y `DynamicHeaderHttpDataSource.open` construyen `DefaultHttpDataSource.Factory`, aplican `setDefaultRequestProperties(filteredHeaders)` y activan `setAllowCrossProtocolRedirects(true)`.
- `sanitizePlaybackHeaders` filtra cabeceras hop-by-hop/transport y algunas de seguridad, pero conserva explícitamente cabeceras de credenciales como `Cookie`, `Authorization`, `Referer` y `Origin`. La fábrica directa no aplica la política manual de redirecciones por origen implementada en `LocalStreamHeaderProxy.executeWithSafeRedirects`.
- **Hallazgo:** la política de redirección de la reproducción directa no queda limitada por la misma revisión explícita de origen que el proxy. La inspección estática confirma la diferencia de control; todavía no confirma mediante reproducción de prueba que una cabecera concreta se filtre en cada variante de redirección.
- **Acción segura pendiente:** añadir pruebas de red local controlada para redirect same-origin, cross-host HTTP→HTTP, HTTPS→HTTP y redirección a un origen que no debe recibir credenciales; comprobar por separado la fábrica estática y la dinámica. Luego diseñar el cambio mínimo que preserve HLS/DASH y proveedores que legítimamente requieren cabeceras por segmento. No quitar cabeceras globalmente ni desactivar redirecciones sin esa matriz.

### P1-07 — Carrera en KaraokeWorkScheduler: confirmada por estructura del flujo
- En `karaoke-studio/src/main/java/com/cdgapp/plexoh/karaoke/data/worker/KaraokeWorkScheduler.kt` se consulta el trabajo activo por nombre único y, después, se llama a `enqueueUniqueWork(..., ExistingWorkPolicy.KEEP, request)`. La consulta y el enqueue son operaciones separadas.
- Después de esperar `Operation.result`, el método devuelve siempre `request.id` con `ENQUEUED_NEW`. En dos llamadas concurrentes, WorkManager puede conservar un trabajo existente por `KEEP` y descartar la nueva solicitud; el ID devuelto por la segunda llamada podría no corresponder al trabajo que realmente se ejecuta.
- No se encontró un test `KaraokeWorkSchedulerTest.kt` en la ruta consultada (404). Esto solo confirma que no existe ese archivo con ese nombre/ruta; no demuestra que no haya cobertura indirecta en otra suite.
- **Acción pendiente:** revisar el árbol de tests de karaoke y añadir cobertura determinista para dos enqueues concurrentes/KEEP, comprobando que el resultado siempre apunta al trabajo efectivo. No cambiar el scheduler hasta confirmar API de WorkManager de prueba disponible y el contrato de UI para `ALREADY_ACTIVE`.

### Alcance de esta pasada
- `LocalStreamHeaderProxy.executeWithSafeRedirects` vuelve a evaluar origen por salto, elimina cabeceras sensibles al cruzar origen y bloquea downgrade HTTPS→HTTP. Es un control existente; no se reabren sus pruebas previas sin regresión.
- `PlexohMediaCacheTest.kt` no existe en la ruta consultada; la carpeta de pruebas de playback solo mostró `SmartPlayerStrategyTest.kt`. No es evidencia de que falten todas las pruebas de integración de playback en otras carpetas.
- No se modificó código funcional en esta pasada. Los dos hallazgos quedan abiertos hasta añadir pruebas dirigidas y validarlos en CI.
- **Siguiente orden:** (1) construir pruebas controladas de red para Media3 redirects y cabeceras; (2) inventariar los tests existentes de Karaoke y añadir test de carrera; (3) solo entonces aplicar cambios mínimos por separado y esperar CI entre commits.

## Auditoría de seguimiento — 2026-12-26 (cuarta pasada)

### Estado CI previo a esta actualización
- Debug Test #475, commit `5bdc55a69abee2471507c4ef4462a89d97f0e10b`: `completed/success`.
- Se consultaron las ocho ejecuciones más recientes visibles; ninguna estaba `queued`, `waiting`, `pending` ni `in_progress` antes de actualizar este documento.
- Esta actualización es documental; debe verificarse la ejecución de CI que genere el commit.

### Corrección del inventario de pruebas de Karaoke
- La búsqueda anterior por `karaoke-studio/src/test/.../KaraokeWorkSchedulerTest.kt` devolvió 404, pero el árbol completo contiene cobertura del scheduler en `app/src/test/java/com/cdgapp/plexoh/karaoke/KaraokeStudioWorkerAndSchedulerTest.kt`.
- La suite prueba tareas activas duplicadas en secuencia, tareas distintas, cancelación y fallos; no se encontró prueba que invoque simultáneamente dos llamadas para el mismo trabajo.
- `app/build.gradle.kts` ya declara `androidx.work:work-testing:2.10.0`, Robolectric y OkHttp MockWebServer. No hace falta agregar dependencias para iniciar pruebas dirigidas.
- Acción pendiente: diseñar una prueba determinista concurrente que valide el ID real persistido y el resultado de ambas llamadas bajo `ExistingWorkPolicy.KEEP`. El hallazgo de carrera sigue abierto; no se ha reproducido en ejecución.

### P1 — CaptureQueueRepository: análisis que puede quedar en ANALYZING
- Archivo: `app/src/main/java/com/cdgapp/plexoh/capture/CaptureQueueRepository.kt`.
- `launchLinkAnalysis` marca el registro como `ANALYZING` antes de ejecutar la extracción. Los manejadores de éxito y fallo están encadenados al `Result` devuelto por el extractor.
- Si `mediaExtractorEngine.extractMetadata`, una operación DAO o el flujo de extracción lanza una excepción en vez de devolver `Result.failure`, la corrutina sale al `CoroutineExceptionHandler` de la clase, que solo registra el error. No se ve un `finally` local que restablezca el estado del registro.
- La inicialización vuelve a considerar registros `PENDING` cuyo `analysisStatus` sea `ANALYZING`, así que puede recuperarse al recrear el repositorio/proceso; no garantiza reintento inmediato dentro de la misma instancia.
- Riesgo: el elemento puede seguir mostrando análisis en curso hasta que ocurra recuperación. La duración del impacto depende de la persistencia y ciclo de vida del repositorio.
- Acción pendiente: pruebas para excepción lanzada por el extractor, cancelación y excepción DAO; definir transición terminal/reintentable sin tragarse `CancellationException`. No se cambió código.

### P1 — Backup: exportación de cabeceras de Ver Después
- Archivo: `app/src/main/java/com/cdgapp/plexoh/data/backup/PlexohBackupManager.kt`.
- La exportación serializa `WatchLaterEntity.headersJson` directamente al JSON del respaldo; la importación vuelve a aceptar ese campo.
- Si ese JSON contiene `Cookie`, `Authorization` u otras credenciales usadas para reproducir streams autenticados, el archivo de respaldo puede transportar esas credenciales en texto legible. La auditoría confirma el camino de datos, no que todos los registros contengan secretos.
- No eliminar el campo a ciegas: puede ser necesario para restaurar streams autenticados y cambiarlo puede afectar la funcionalidad. Definir primero contrato de respaldo (exportación con advertencia/omisión selectiva o tratamiento explícito de secretos), y añadir pruebas de exportación/importación con cabeceras sensibles y no sensibles.
- No se encontró una transacción global que abarque todas las secciones importadas; la importación valida la estructura antes de mutar, pero aplica preferencias, reglas y tablas en pasos secuenciales. Si un paso posterior falla, podría quedar una importación parcial. Confirmar límites transaccionales de cada DAO/proveedor y diseñar prueba de fallo intermedio antes de corregir.

### DiagnosticLogger — revisión actualizada
- Sí existen `DiagnosticLoggerTest.kt` y `DiagnosticRedactorTest.kt`; la suite de logger cubre redacción en memoria/archivo, persistencia de incidencias y carreras con `clear()`.
- La revisión actual confirma que tanto la escritura asíncrona como `flushSynchronously` usan `fileMutex`; por tanto, la sospecha anterior de que el flush síncrono escribía fuera del mutex queda descartada para la versión examinada.
- Cobertura pendiente: concurrencia de varios escritores, JSON de incidencias malformado/heredado y límite de tamaño del archivo de incidencias. No se declara fallo reproducido.

### Estado y orden recomendado
1. Preparar pruebas para excepciones de extracción en CaptureQueue y para concurrencia de Karaoke.
2. Añadir pruebas de exportación/importación de backups con cabeceras sensibles y fallo intermedio.
3. Crear pruebas de red controlada para redirecciones Media3 antes de tocar sus cabeceras.
4. Aplicar correcciones mínimas solo después de que las pruebas demuestren el fallo; ejecutar y revisar CI entre cambios.
- En esta pasada no se modificó código funcional ni se ejecutaron pruebas locales o en dispositivo físico.


## Auditoría de seguimiento — 2026-12-26 (quinta pasada)

### CI y alcance
- Antes de esta actualización se consultaron las cinco ejecuciones más recientes: CI #476 (`51939978660`) y #475 (`51938715385`) figuran `completed/success`; no se encontraron ejecuciones `queued`, `waiting`, `pending` ni `in_progress` en ese conjunto.
- Rama examinada: `Remejoras-Cambios`. Esta pasada fue de lectura estática; no se ejecutaron builds, pruebas locales ni pruebas físicas, y no se modificó código funcional.

### P1 — CaptureQueue: DAO confirma transición explícita a FAILED
- `CapturedLinkDao` está declarado en `app/src/main/java/com/cdgapp/plexoh/data/local/Daos.kt`, no en un archivo independiente llamado `CapturedLinkDao.kt`.
- `markAnalyzing(id)` cambia `analysisStatus` a `ANALYZING` y limpia `analysisError`; `updateAnalysisFailure(id, error)` cambia el estado a `FAILED`. Existe una transición persistente para fallos ordinarios.
- **Corrección de auditoría:** la revisión directa posterior de `launchLinkAnalysis` encontró que sí existe un `catch (error: Exception)` local que intenta guardar `analysisStatus = FAILED` mediante `updateAnalysisFailure` y registra errores de persistencia/diagnóstico. Por tanto, la afirmación anterior de ausencia de manejo local era incorrecta y queda reemplazada.
- La cobertura sigue pendiente: no hay archivo de test dedicado a `CaptureQueueRepository` en el árbol consultado.
- Pruebas recomendadas: extractor que lanza excepción, excepción durante la persistencia y cancelación; comprobar que se propaga `CancellationException` y que una falla de DAO al registrar el error no se confunde con un fallo de extracción. El riesgo ahora es de cobertura/robustez, no de ausencia del `catch`.

### P1 — Karaoke scheduler: falta prueba de llamadas simultáneas
- `KaraokeWorkScheduler.enqueueOrObserveExisting` consulta trabajos activos por nombre único y luego ejecuta `enqueueUniqueWork(..., ExistingWorkPolicy.KEEP, request)`: son operaciones separadas.
- Tras esperar la operación de WorkManager, devuelve `request.id` con `ENQUEUED_NEW` sin volver a consultar qué trabajo quedó asociado al nombre único. Bajo concurrencia, el resultado podría no representar el trabajo conservado por `KEEP`.
- `KaraokeStudioWorkerAndSchedulerTest.kt` cubre duplicados secuenciales y tareas distintas; no se encontró prueba de dos invocaciones simultáneas para el mismo nombre.
- Acción pendiente: prueba concurrente determinista y corrección solo si se confirma el contrato esperado de WorkManager. No se afirma que la carrera ya se haya reproducido.

### P1 — Backup: falta evidencia de atomicidad de importación
- `PlexohBackupManager.importBackupJson` valida el JSON antes de modificar datos, pero después importa preferencias, Shield, allowlist y tablas en pasos separados.
- `PlexohBackupImportValidatorTest.kt` cubre límites de tamaño, versión y estructura/tipos; no prueba reversión de secciones anteriores cuando falla un paso posterior.
- No se localizó un test dedicado a `PlexohBackupManager` en el árbol completo. La presencia de operaciones DAO individuales no demuestra una transacción global entre preferencias, proveedor Shield y tablas Room.
- `watchLater[].headersJson` se exporta y se vuelve a importar sin tratamiento selectivo de credenciales. No quitarlo a ciegas porque podría ser necesario para streams autenticados. Definir el contrato de seguridad/compatibilidad y probar cabeceras sensibles/no sensibles y fallo intermedio antes de cambiar el formato.

### Inventario y siguientes pasos
- El árbol contiene pruebas para migraciones Room, estrategia de reproducción, validación de backups y worker/scheduler de Karaoke. No se localizaron archivos dedicados a `CaptureQueueRepository`, `PlexohBackupManager` ni `PlexohMediaCache`.
- Media3 redirects sigue abierto: requiere pruebas de red controlada para same-origin, cross-host, HTTPS→HTTP y cabeceras sensibles. No quitar cabeceras globalmente antes de esas pruebas.
1. Añadir pruebas dirigidas para excepciones/cancelación de CaptureQueue y corregir recuperación sin tragarse cancelaciones.
2. Añadir prueba concurrente del scheduler y validar el ID real conservado por WorkManager.
3. Diseñar pruebas de backup para secretos y fallo intermedio, definiendo antes el contrato.
4. Añadir pruebas controladas de red para Media3 redirects y después aplicar corrección mínima.
5. Ejecutar CI después de cada cambio funcional y registrar evidencia. No declarar validación física hasta probar en dispositivo real.

## Corrección — exportación de diagnóstico espera la carga inicial (2026-12-26)

- Se añadió una señal de finalización de la carga inicial del historial. La exportación espera esa señal antes de capturar el búfer en memoria, por lo que no debe exportar vacío/incompleto si se solicita inmediatamente tras iniciar el logger.
- Se conserva una única fuente para el contenido exportado (búfer fusionado), sin concatenar archivo y memoria por separado; así se evita duplicar eventos que ya hayan sido persistidos y estén también en memoria.
- Se agregaron pruebas Robolectric para historial previo + eventos de la sesión actual sin duplicados.
- Se detectó y corrigió una carrera adicional: el escritor asíncrono espera a que la carga inicial finalice antes de persistir el buffer actual.
- **Validación:** CI #481 (`51989969045`) pasó APK Debug arm64-v8a, JVM, Robolectric y análisis estático. Release omitido. Prueba física pendiente.


## Auditoría global — segunda fase y corrección de estado WebView (2026-12-26)

### Validación de la pasada anterior
- CI #488 / run `51997249832` finalizó con `success` para el commit `36ccf3d6044f6cd1e9d9b8b0694859b21ec5427b`. Esto valida los controles automatizados de esa revisión, pero no la prueba física del navegador.
- La inspección posterior confirmó que `WebPageState` conservaba `currentUrl`, `currentHost`, `currentTitle` y `currentThumbnailUrl` cuando el WebView cargaba `about:blank`. Esos metadatos podían identificar la página anterior después de cerrar la pestaña. No se afirma que se haya explotado; es un riesgo de estado obsoleto.

### Corrección mínima añadida
- En `PlexohWebView.kt`, `WebPageState.clearCurrentPage()` limpia URL, host, título, miniatura y caché de directorios de segmentos, preservando `currentUserAgent` porque corresponde a la configuración del WebView.
- En `onPageStarted`, cuando la URL es un placeholder (`about:blank` o vacía), se limpia el estado de página antes de retornar y sincronizar los controles. Así se evita mantener identidad del sitio anterior al mostrar la página inicial.
- Nuevo test `BrowserPageStateTest.kt`: verifica limpieza de metadatos y de la caché de segmentos.
- Commits: `9f80d3b38fb48727510a8e7e6977a0b891ebf7a1` y `14de8aac3b2a886b79318d1ab2b9ade1b7ff1b72`.
- Estado: corrección enviada a `Remejoras-Cambios`; pendiente CI de estos commits y prueba física en Android 10. No declarar el bug cerrado hasta completar ambas.

### Auditoría global — clasificación de hallazgos
- Confirmado por inspección estática: `detekt` y `ktlint` tienen `ignoreFailures = true`; revisar si las infracciones deben bloquear la CI, sin desactivar controles ni convertir todas las advertencias en errores de golpe.
- Confirmado por flujo de datos: `PlexohBackupManager` exporta `WatchLaterEntity.headersJson`; definir tratamiento de cabeceras sensibles antes de cambiar compatibilidad o eliminar cabeceras.
- Confirmado por estructura de importación: el backup aplica secciones en pasos; no se encontró evidencia de una transacción global entre preferencias, proveedores Shield y tablas Room. Añadir prueba de fallo intermedio y definir consistencia esperada.
- Confirmado por estructura: `CaptureQueueRepository` no tiene test dedicado en el árbol inspeccionado; probar excepciones del extractor/DAO y cancelación, preservando la propagación de `CancellationException`.
- Confirmado por estructura: `KaraokeWorkScheduler` hace consulta de trabajo existente y encolado en operaciones separadas; falta prueba de invocaciones simultáneas para el mismo nombre único.
- Media3 redirects/cabeceras: sigue como riesgo pendiente de pruebas de red controlada para mismo origen, cambio de host y HTTPS→HTTP. No retirar cabeceras globalmente sin prueba que preserve reproducción.
- Privacidad de logs: la inspección de `MediaDownloadWorker` confirma redacción central en los caminos principales; cualquier sospecha previa de filtrado general debe considerarse acotada, no un fallo confirmado. Revisar específicamente rutas de timeout y excepciones antes de corregir.
- Cobertura: el árbol revisado tiene pruebas JVM/Robolectric, pero no se localizó una suite `src/androidTest`; esto no invalida CI, pero deja pendientes los escenarios de WebView/Cast y rendimiento ONNX en dispositivo real.
- Workflows: se identificaron varios workflows de build/publicación; antes de Release hay que revisar sus triggers, permisos y condiciones de publicación. No ejecutar Release en esta fase.

### Orden de trabajo
1. Esperar CI para la limpieza del estado WebView y revisar cualquier fallo antes de nuevos cambios.
2. Si CI pasa, validar cierre de pestaña en dispositivo Android 10; probar también volver atrás, nueva pestaña y navegación HTTP/HTTPS normal.
3. Añadir pruebas de CaptureQueue y concurrencia de Karaoke.
4. Añadir pruebas de backup para cabeceras sensibles y fallo intermedio, definiendo primero el contrato de seguridad/compatibilidad.
5. Crear pruebas controladas de red para redirecciones Media3; corregir solo el comportamiento que se demuestre inseguro.
6. Auditar triggers/permisos de workflows y hacer que las comprobaciones de calidad críticas fallen de forma explícita.
7. Mantener separados: defectos reproducidos, riesgos estáticos y validaciones físicas pendientes.


## Estado actualizado tras CI de la corrección WebView (2026-12-26)

- CI #489, run `51998617098`, terminó en `success` para el commit `e2901f6ce9fc149cc2b7bc100f798b662b1ce847`.
- Jobs aprobados: lint/análisis estático, compilación APK Debug, pruebas JVM y Robolectric. Release fue omitido.
- La corrección `WebPageState.clearCurrentPage()` y `BrowserPageStateTest` están incluidas en el historial validado por esa ejecución.
- El bug del navegador no se considera completamente cerrado hasta probar en el Samsung Galaxy A7 2018 / Android 10: cerrar X, volver atrás, abrir una pestaña nueva y navegar normalmente.
- Próxima auditoría de código: revisar cobertura y robustez real de `CaptureQueueRepository` (sin repetir el hallazgo ya corregido en este documento), después concurrencia de `KaraokeWorkScheduler`, pruebas de backup y redirecciones Media3.


## Auditorías siguientes — scheduler Karaoke, backup, proxy y workflows (2026-12-26)

### 1. KaraokeWorkScheduler — defecto de concurrencia corregido, prueba pendiente
- Revisión directa confirmó que el flujo primero consulta trabajo activo y después llama a `enqueueUniqueWork(..., ExistingWorkPolicy.KEEP, request)`. Dos invocaciones simultáneas pueden superar la consulta inicial; con `KEEP`, WorkManager puede conservar la solicitud de la otra invocación y descartar la nueva, pero el código anterior devolvía siempre `request.id`.
- Esto era un defecto de consistencia del ID retornado: la UI podía observar un UUID que no correspondía al trabajo retenido por WorkManager.
- Cambio enviado a la rama: tras esperar el enqueue, vuelve a consultar el trabajo único y devuelve el ID retenido, distinguiendo `ENQUEUED_NEW` de `ALREADY_ACTIVE`. La consulta contempla también que el trabajo termine muy rápido antes de leer su estado.
- Commits funcionales: `278b158e3da778152c3880c969ad360be64403ce`, `83fc85a91d1e06b7af0555870406849f5c730595`.
- Pendiente: CI y prueba de concurrencia con WorkManager Test/ejecutor controlado. No declarar validado hasta que pasen.

### 2. Backup — alcance real de la auditoría
- Existe `PlexohBackupImportValidatorTest.kt` (Robolectric) con cobertura de versión, estructura, tipos, configuración Shield y límite de 10 MiB. La afirmación anterior de que no había pruebas de backup era incorrecta; el vacío está en pruebas de integración del gestor completo y en fallos a mitad de importación.
- `PlexohBackupManager.exportBackupJson` exporta `WatchLaterEntity.headersJson` sin transformación. Estas cabeceras pueden incluir cookies/tokens para streams autenticados. No es una fuga automática a un servidor: el archivo es elegido por el usuario, pero quien obtenga el backup podría leerlas.
- Antes de cambiar el formato, definir compatibilidad: advertir que el backup contiene credenciales, ofrecer exportación sin cabeceras sensibles o redacción reversible solo si se diseña un contrato explícito. No quitar cabeceras silenciosamente porque rompería reproducción restaurada.
- La importación valida el documento completo primero, pero luego aplica ajustes, historial, Shield y tablas de forma secuencial. No hay una transacción única que abarque DataStore, Shield y Room; un fallo posterior puede dejar una restauración parcial. Diseñar pruebas de fallo por etapa y documentar/implementar rollback solo si las interfaces lo permiten de forma segura.

### 3. LocalStreamHeaderProxy / Cast
- Hay cobertura existente en `CastAndProxyTest.kt` para token de acceso, cabeceras HTTP truncadas, reescritura HLS, límites de tamaño y otras condiciones del proxy. No afirmar ausencia general de pruebas de proxy.
- La implementación desactiva redirecciones automáticas de OkHttp y usa `executeWithSafeRedirects`; mantiene filtro de cabeceras sensibles después de combinar cabeceras base y por URL cuando cambia el origen de confianza. Falta revisar en detalle las pruebas de redirección entre orígenes y HTTPS→HTTP para confirmar qué combinaciones se bloquean y cuáles conservan compatibilidad.
- No se hizo prueba física de Chromecast ni se recibió el stacktrace del cierre reportado; ese defecto sigue sin causa confirmada.

### 4. Workflows y política de publicación
- `release-apk.yml` publica únicamente si `github.ref == refs/heads/main`; su permiso `contents: write` se limita al job de publicación. Esto es una barrera positiva, no una publicación ocurrida en esta auditoría.
- `Validación completa sin publicar.yml` es manual, tiene `contents: read`, compila Debug y, si hay secretos de firma, compila un Release como artefacto sin publicarlo. Por tanto, no usar ese workflow durante la fase actual sin autorización explícita para la validación Release.
- `app/build.gradle.kts` configura `detekt.ignoreFailures = true` y `ktlint.ignoreFailures = true`. Hoy esos dos controles no son barreras obligatorias; decidir reglas críticas y aplicarlas por etapas, sin desactivar el resto de CI.
- El valor predeterminado `plexohGithubRepo` sigue siendo `cdg3888/Plexoh-Update`; el repositorio final de distribución no está confirmado. No cambiarlo hasta decisión explícita del usuario.

### 5. Próximos pasos actualizados
1. Esperar CI de los dos commits del scheduler y revisar logs/jobs.
2. Añadir prueba de regresión para dos llamadas concurrentes al scheduler; si la infraestructura de prueba no soporta el caso, registrar esa limitación y probar el contrato de consulta/retorno de ID.
3. Añadir pruebas de integración de `PlexohBackupManager` para fallo intermedio y manejo explícito de cabeceras sensibles sin romper restauración de medios.
4. Revisar `executeWithSafeRedirects` junto con pruebas MockWebServer para mismo origen, cambio de host, downgrade HTTPS→HTTP y no reenvío de Cookie/Authorization.
5. Mantener la prueba física de navegador y el diagnóstico real de Cast como pendientes separados de CI.


## Auditoría de seguimiento — backups y redirecciones del proxy (2026-12-26)

### Estado CI revisado
- CI #496, run `52003851985`, commit `e077dcac13c46b66ceab9f13216be347bab4feea`, rama `Remejoras-Cambios`: terminó `success`. Incluye análisis estático, APK Debug, pruebas JVM y Robolectric; Release quedó omitido. No equivale a prueba física.

### Backup — límites confirmados
- Relectura directa de `PlexohBackupManager.kt`: `importBackupJson` ejecuta `PlexohBackupImportValidator.validate(root)` antes de cualquier escritura; después aplica ajustes, historial, Shield, allowlist y tablas por etapas. Un fallo de etapa posterior puede dejar cambios previos aplicados.
- Las operaciones `upsertAll` de los DAO de Favoritos, Ver Después y Captured Links no están coordinadas con DataStore ni con `ShieldFilterProvider` por una transacción global. No debe prometerse restauración atómica ni rollback con la arquitectura actual.
- Exportación e importación conservan `watchLater[].headersJson` sin filtrar. La inspección confirma el flujo del campo, no que todos los respaldos incluyan credenciales. No se cambió el formato: antes de hacerlo hay que definir si la interfaz advertirá que puede contener cookies/tokens o si ofrecerá una opción explícita sin cabeceras.
- La suite `PlexohBackupImportValidatorTest.kt` cubre validación y límites del archivo, pero no prueba el gestor completo ni los fallos intermedios. No se añadió una prueba artificial que simule atomicidad que las interfaces no ofrecen.

### Proxy de reproducción / redirecciones
- Revisión de `LocalStreamHeaderProxy.kt` y `CastAndProxyTest.kt`: el proxy desactiva redirecciones automáticas de OkHttp, sigue redirecciones manualmente, bloquea downgrade HTTPS→HTTP y elimina cabeceras de credenciales al cambiar de origen. Hay pruebas existentes de credenciales en URLs registradas y redirecciones cross-origin, tanto con token como sin token.
- No se localizó un caso de prueba dedicado que fuerce explícitamente el downgrade HTTPS→HTTP; las pruebas de redirección revisadas usan servidores MockWebServer HTTP. Esto queda como brecha de cobertura, no como fallo de implementación confirmado.
- Siguiente prueba útil: servidor HTTPS de prueba con certificado de MockWebServer, redirección a HTTP y aserción de que no se solicita el destino inseguro; conservar también los casos de credenciales cross-origin ya existentes. No se tocó la implementación del proxy.

### Próximos pasos
1. Añadir prueba HTTPS→HTTP con infraestructura TLS de MockWebServer y ejecutar CI.
2. Diseñar prueba del gestor de backups con dependencias falsas/fallas por etapa; si no es viable sin refactor amplio, documentar el límite y no fingir rollback.
3. Definir advertencia/opción explícita para cabeceras potencialmente sensibles sin romper la restauración actual.
4. Mantener pendientes las pruebas físicas del navegador y el diagnóstico del crash de Chromecast.


## Prueba de regresión — redirección HTTPS → HTTP del proxy (2026-12-26)

- Rama: `Remejoras-Cambios`.
- Se añadió `localProxyRejectsHttpsToHttpDowngradeRedirect` a `CastAndProxyTest.kt`: servidor HTTPS de prueba con certificado local confiable para el cliente de prueba, redirección a un servidor HTTP separado y aserción de que el proxy devuelve la respuesta de redirección sin contactar el destino HTTP.
- Se declara `okhttp-tls` en la misma versión 4.12.0 de OkHttp, solo como dependencia de pruebas; no se añade a la app de producción.
- No se modificó `LocalStreamHeaderProxy`: la inspección ya mostraba el bloqueo del downgrade; este cambio añade cobertura de regresión.
- Validación: pendiente de GitHub Actions. No se ejecutaron builds locales ni Release. La prueba física de Cast sigue pendiente.


## Validación CI — prueba de redirección HTTPS → HTTP (26-12-2026)

- La ejecución [Debug Test #498](https://github.com/cdg3888/Plexoh-F2/actions/runs/52011029647) terminó en fallo: la APK Debug arm64-v8a compiló, pero falló `localProxyRejectsHttpsToHttpDowngradeRedirect` en Mobile y TV.
- Causa identificada en la prueba: se consultaba `insecureServer.url(...)` antes de iniciar explícitamente el servidor. MockWebServer puede iniciarse automáticamente al obtener una URL, causando `IllegalArgumentException: start() already called` al volver a llamar `start()`.
- Corrección: iniciar el servidor HTTP antes de construir la cabecera `Location` y eliminar el segundo inicio. No cambia el código funcional del proxy.
- Estado: pendiente de nueva validación CI; no considerar aprobada hasta que pasen las pruebas Mobile, TV y análisis estático.


## Estado consolidado de tareas y CI #499 (26-12-2026)

### Validación automatizada confirmada
- CI [#499 / run 52015172958](https://github.com/cdg3888/Plexoh-F2/actions/runs/52015172958), commit `a6f9d708357efb5a535ac2faeba4b29356e46acb`, terminó en `success`.
- Aprobados: pruebas JVM, Robolectric Mobile y TV, Android Lint, detekt, ktlint, Kover y compilación del APK Debug Test arm64-v8a. Release quedó omitido.
- Esto sustituye el estado histórico “pendiente de CI” de la prueba HTTPS→HTTP: el test `localProxyRejectsHttpsToHttpDowngradeRedirect` ya pasó en esa ejecución.
- La prueba concurrente `concurrentSameFileAndOperationReturnsTheRetainedWorkId` está presente en `KaraokeStudioWorkerAndSchedulerTest.kt`; CI #499 confirma que la suite actual pasó, pero no reemplaza una prueba en dispositivo ni garantiza todos los patrones posibles de concurrencia.

### Acciones adicionales de esta pasada
- Se añadirá en Ajustes una advertencia explícita de que el respaldo JSON puede contener cabeceras de reproducción con cookies/tokens. El respaldo sigue conservando las cabeceras para no romper medios autenticados; la advertencia no cifra el archivo ni elimina secretos.
- Se evita escribir el objeto de excepción de timeout de descarga directamente en Logcat, porque una cadena de causas podría contener URLs o datos sensibles. El diagnóstico central sigue registrando el error mediante su ruta de saneamiento.
- La importación del respaldo sigue sin atomicidad global entre preferencias, Shield y Room. No se promete rollback. La advertencia de exportación es mitigación informativa; la opción de exportar sin cabeceras requiere un diseño de compatibilidad separado.
- Media3: la fábrica de caché todavía permite redirecciones entre protocolos y aplica cabeceras predeterminadas. No se modificó ese comportamiento sin una prueba de red controlada que demuestre el manejo de cabeceras cross-origin; sigue pendiente.
- CaptureQueue: el código conserva el `catch` local que registra `FAILED` y vuelve a propagar `CancellationException`. Sigue faltando una suite dedicada que provoque fallos del extractor y del DAO; no se declara esa cobertura completada.
- Pruebas físicas pendientes: cerrar pestaña con X y volver al inicio en Android 10; probar Cast desde Sniffer y recoger diagnóstico real del crash; medir rendimiento/RAM del Karaoke IA en el dispositivo. CI no cubre esos escenarios físicos.

### Próxima secuencia
1. Revisar CI del commit que contiene estas mitigaciones y corregir cualquier fallo antes de nuevos cambios.
2. Añadir prueba controlada de red para redirecciones Media3, comprobando mismo origen, cambio de host y HTTPS→HTTP y preservando reproducción autenticada.
3. Añadir pruebas aisladas de CaptureQueue para excepción de extractor, fallo de persistencia y cancelación.
4. Diseñar pruebas del gestor de respaldos con fallo intermedio. No implementar una falsa atomicidad: el rollback entre DataStore, Shield y Room requiere interfaces/arquitectura compatibles.
5. Probar la advertencia de respaldo y decidir, en una iteración posterior, si se añade una opción explícita “incluir cabeceras de reproducción”.
6. Completar pruebas físicas de navegador, Cast y Karaoke; mantener Debug y Release separados.

## Seguimiento CI #500 — fallo de persistencia de diagnóstico (2026-12-26)

- Commit probado: `ea4f8e812f5dd2e871d9879cce1432d79cb67136`; rama `Remejoras-Cambios`.
- CI #500: falló el job `Lint y Analisis Estatico`; 174 pruebas de TV completadas, 1 fallo: `DiagnosticLoggerTest.removingIssuePersistsLatestIssueState` en la línea 180. Pruebas JVM generales, Robolectric Mobile/TV y compilación APK Debug arm64-v8a finalizaron correctamente. Android Lint y ktlint también finalizaron correctamente; el job falló al ejecutar pruebas de TV.
- Causa probable inspeccionada: una carga inicial de `plexoh_pending_issues.json` puede conservar un snapshot anterior; si se elimina una incidencia durante esa carga, el merge de inicialización podría reinsertarla porque `removeIssue` no invalidaba `issueGeneration`. Esta hipótesis se corrige incrementando la generación al eliminar una incidencia.
- Estado de la corrección: cambio acotado en `DiagnosticLogger.removeIssue`; pendiente de CI. No afirmar resuelto hasta que la prueba y el workflow completo pasen.
- No se ejecutaron builds locales ni pruebas físicas. Mantener pendientes las auditorías de respaldos, redirecciones Media3, CaptureQueueRepository y validación física.


## Auditoría de respaldos — coherencia de límites de exportación (2026-12-26)

- Rama: `Remejoras-Cambios`; auditoría dirigida de `PlexohBackupManager.kt` y `PlexohBackupImportValidatorTest.kt`.
- Hallazgo reproducible por inspección: la importación rechazaba archivos mayores de 10 MiB, pero la exportación escribía el JSON sin comprobar su tamaño. Si la colección de enlaces/capturas crecía lo suficiente, la app podía generar un respaldo que luego ella misma no aceptaba restaurar.
- Corrección acotada: serializar una sola vez a UTF-8, validar que el tamaño exportado esté entre 1 byte y el límite de 10 MiB y solo entonces abrir/escribir el destino. Se añadieron pruebas para el límite exacto, el tamaño cero y el exceso de un byte.
- No se modificó la estructura del respaldo ni el campo `headersJson`; se conserva compatibilidad con elementos autenticados. La protección/exclusión de credenciales y la importación parcialmente aplicada siguen pendientes.
- Estado de esta corrección: enviada a CI; no declarar validada hasta que pase.


## Auditoría dirigida — errores de análisis de CaptureQueue (2026-12-26)

- Rama: `Remejoras-Cambios`.
- Hallazgo confirmado por inspección: el extractor devuelve `Result<MediaMetadata>`; si el propio `Result` contiene una `CancellationException`, el antiguo bloque `onFailure` la persistía como error de análisis en lugar de propagar la cancelación. Además, el texto de error podía incluir URL/cabeceras y se guardaba directamente en la base de datos.
- Corrección acotada: nueva política `CaptureAnalysisFailurePolicy` propaga `CancellationException`, redacta el texto con `DiagnosticRedactor` antes de persistirlo y mantiene el mensaje de agotamiento de intentos.
- Pruebas nuevas: redacción de token en URL, redacción de Cookie y propagación de cancelación.
- Estado: cambio enviado a CI; no declarar validado hasta que pasen JVM/Robolectric, análisis estático y APK Debug arm64-v8a.
- No se afirma que estén cubiertos todos los fallos del DAO/extractor; la prueba de integración del ciclo completo de CaptureQueue continúa pendiente.
- Siguiente: después de esta CI, abordar una única auditoría funcional por commit. Media3 sigue pendiente de pruebas controladas de redirección (mismo origen, cambio de host y HTTPS→HTTP); no cambiar a ciegas las cabeceras ni la compatibilidad de streams autenticados. La importación de respaldos continúa sin atomicidad global entre preferencias, Shield y Room. Las pruebas físicas de navegador, Cast y Karaoke siguen separadas de CI.

## Auditoría consolidada de pendientes — 26-12-2026

### Estado CI y cambios recientes
- CI #503 (4b743887fc5897bd5fb6fa5c146bd915e499d2c9) terminó en success: JVM, Robolectric Mobile/TV, Android Lint, detekt, ktlint, Kover y APK Debug Test arm64-v8a. Release fue omitido.
- Revisión posterior de CaptureQueueRepository detectó que la rama catch (error: Exception) todavía persistía error.message sin pasar por CaptureAnalysisFailurePolicy. La misma rama también podía tragarse una CancellationException ocurrida al intentar persistir el fallo.
- Corrección posterior en 0bae97365b713f9b22dc54e67218e4c1d544a317: el error capturado se sanea con CaptureAnalysisFailurePolicy.message; la cancelación al persistir se vuelve a propagar. Esta corrección posterior aún no tiene CI confirmada; no declarar validada. La integración GitHub no devolvió una ejecución asociada al commit durante esta auditoría, por lo que queda pendiente comprobar/ejecutar CI desde GitHub Actions.

### Hallazgos de Media3 y proxy local
- PlexohMediaCache.kt contiene dos fábricas DefaultHttpDataSource.Factory con setAllowCrossProtocolRedirects(true) y cabeceras predeterminadas filtradas. La inspección confirma riesgo de conservar cabeceras de reproducción en redirecciones; el filtro de cabeceras no equivale a una política de origen.
- No se cambió la fábrica Media3 a ciegas: deshabilitar todas las redirecciones entre protocolos podría romper URLs HTTP que redirigen a HTTPS, y no resolvería por sí solo las redirecciones a otro host.
- LocalStreamHeaderProxy.kt usa redirecciones manuales, bloquea HTTPS→HTTP y elimina cabeceras sensibles cuando cambia el origen. CastAndProxyTest.kt ya contiene pruebas de redirección cross-origin y downgrade para el proxy local; CI #499 pasó. Estas pruebas no cubren las fábricas Media3.
- Falta una prueba controlada específica para Media3 que verifique cabeceras recibidas en mismo origen, host distinto y downgrade, además de reproducción autenticada. Mantener el cambio de Media3 pendiente hasta disponer de una prueba que ejercite la implementación real, no solo una función auxiliar.

### Auditoría de CaptureQueue
- La política CaptureAnalysisFailurePolicy cubre redacción de token, Cookie y propagación de cancelación; CI #503 valida el primer cambio.
- La rama de excepciones lanzadas ahora usa la misma política, pero la última modificación no está validada por CI.
- Persisten riesgos funcionales que requieren pruebas del ciclo completo: fallo de extractMetadata, excepción del DAO al marcar/guardar el resultado, cancelación real de la coroutine durante extracción y cancelación al persistir. Los tests unitarios de la política no sustituyen esas pruebas. No refactorizar la cola ni sus dependencias sin diseñar dobles de prueba que mantengan el comportamiento actual.

### Auditoría de respaldos
- El exportador valida el JSON serializado UTF-8 (1 byte a 10 MiB) antes de abrir el destino; la prueba de límites está en PlexohBackupImportValidatorTest.kt y CI #502 pasó.
- La importación valida tamaño, versión y estructura antes de cambiar datos. Después modifica en secuencia preferencias/historial, Shield/allowlist y varias tablas Room.
- No existe atomicidad global entre DataStore/Preferences, Shield y Room. Si una operación de persistencia falla a mitad, parte de la restauración puede quedar aplicada. No se debe prometer rollback ni simularlo solo con runCatching.
- watchLater.headersJson se exporta y restaura para conservar reproducción autenticada; puede contener cookies/tokens. El aviso de privacidad ya existente es una mitigación informativa, no cifrado. Siguen pendientes una opción explícita para excluir cabeceras y un diseño de compatibilidad para restauración parcial. No cambiar el formato del backup ni quitar cabeceras automáticamente en esta pasada.

### Diagnóstico
- DiagnosticLogger sanea origen, ubicación, mensaje, texto de excepción y stack trace antes de almacenar/exportar; al cargar historial anterior también reescribe los logs saneados. El toggle está condicionado por BuildConfig.DEBUG; los errores graves con source Crash siguen admitidos aunque el diagnóstico detallado esté desactivado.
- La política de redacción cubre credenciales comunes y parámetros sensibles conocidos, pero no puede garantizar que cualquier secreto arbitrario o codificado sea detectado. No incluir URLs privadas ni datos del usuario en nuevos mensajes de diagnóstico.
- DiagnosticLoggerTest cubre redacción en memoria/archivo, exportación sin duplicados y persistencia/eliminación de incidencias. La corrección de generación para no reinsertar incidencias fue validada en CI #503.

### Pendientes que requieren el dispositivo físico
- Navegador: cerrar pestaña con X, volver a inicio y abrir otra pestaña en Android 10.
- Sniffer → Chromecast: obtener el diagnóstico del crash real; CI no reproduce la sesión ni la red del teléfono.
- Karaoke ONNX: medir tiempo, RAM y progreso en Samsung Galaxy A7 2018 (SM-A750G). No usar FFmpeg para separación y no extrapolar las pruebas de audio de 20 segundos a todos los archivos.
- Sin conexión ADB remota ni archivo de diagnóstico transferido, no es posible recuperar automáticamente el Logcat físico desde GitHub/Codespaces.

### Orden operativo actualizado
1. Confirmar CI de 0bae97365b713f9b22dc54e67218e4c1d544a317 antes de apilar cambios.
2. Diseñar/añadir prueba de red Media3 que ejercite las cabeceras reales y preserve reproducción autenticada; corregir según evidencia.
3. Añadir pruebas de ciclo completo de CaptureQueue, incluidos fallos del DAO y cancelación; luego CI.
4. Probar los límites de restauración parcial y diseñar opción de exclusión de cabeceras sin romper compatibilidad.
5. Completar navegador, Chromecast y Karaoke en el teléfono cuando haya acceso físico.
6. Mantener todo en Remejoras-Cambios; no tocar main, no publicar Release ni integrar herramientas nuevas hasta cerrar las auditorías prioritarias.


## Diagnóstico en tiempo real — pruebas de interruptor, errores y exportación TXT (2026-12-26)

- Revisión de la UI existente: `SettingsScreen.kt` ya contiene el interruptor Debug-only “Diagnóstico detallado”, una vista viva alimentada por `diagnosticLogs`, y las acciones Copiar, Exportar .txt y Limpiar. No se creó un segundo panel ni se duplicó el mecanismo existente.
- Se añadieron pruebas en `DiagnosticLoggerTest.kt` para verificar: (1) los eventos normales dejan de añadirse al apagar el diagnóstico y vuelven al encenderlo; (2) los eventos de tipo `Crash` siguen registrados aunque el diagnóstico detallado esté apagado; (3) el flujo vivo incluye errores y clase de excepción; (4) el snapshot de exportación incluye el evento una sola vez y redacta tokens tanto en la vista como en el TXT.
- La vista en tiempo real refleja eventos que llegan a `DiagnosticLogger`; esto no garantiza por sí solo capturar fallos de cualquier módulo si sus rutas de error nunca llaman al registrador. Sigue pendiente una auditoría de emisores/catch/logging para localizar esos caminos sin instrumentación.
- Estado actualizado tras CI #506 (run 52027852511, commit fe2c3cd6) y CI #507 (run 52032546181, commit documental 57f127ed): JVM, Robolectric, Lint/análisis estático y APK Debug arm64-v8a terminaron en success; Release fue omitido deliberadamente. La CI #507 valida la actualización documental de la auditoría navegador/Sniffer, no una corrección funcional ni una prueba física. No se ejecutaron builds locales.
- Restricciones: rama `Remejoras-Cambios`; no modificar `main`, no publicar Release, evitar secretos en registros y mantener el buffer acotado para no aumentar innecesariamente el uso de RAM.


## Auditoría estática enfocada — Navegador y Sniffer/Cast (2026-12-26, revisión de HEAD fe2c3cd)

**Alcance actual:** lectura de `PlexohWebView.kt`, `BrowserScreen.kt`, `BrowserViewModel.kt`, `SnifferScreen.kt`, `SnifferViewModel.kt`, `PlexohActivityCoordinator.kt`, `GoogleDlnaScreencastProvider.kt` y `CastAndProxyTest.kt`. No se ejecutaron builds, pruebas, CI nuevas ni pruebas en dispositivo; no se modificó código funcional.

### Navegador — hallazgos

- **WEB-A01 — cierre X / página inicial:** la protección de `about:blank` está presente en `onPageStarted`: limpia el estado de la página y no publica el placeholder como navegación. El arreglo está en el código actual, pero sigue sin prueba física Android 10. En `onPageFinished` no hay una exclusión equivalente explícita para el placeholder; conviene cubrir ese callback en una prueba de regresión, sin asumir que sea la causa del crash.
- **WEB-A02 — recuperación de renderer:** `onRenderProcessGone` registra el evento, limpia Blob y WebViews temporales, quita el listener y destruye el renderer; intenta recrear el WebView si no hubo otro fallo en los últimos 10 segundos. Si vuelve a fallar dentro de ese intervalo, evita el bucle y deja recarga manual. Pendiente validar que no se pierdan la pestaña activa, los controles y el fullscreen.
- **WEB-A03 — ventana emergente temporal:** `onCreateWindow` crea un WebView temporal con JavaScript habilitado y cookies de terceros desactivadas, y programa limpieza a los 10 segundos. Las rutas de redirección/descarga limpian el WebView; falta prueba de que todas las rutas de popup bloqueado, popup permitido, cierre temprano y timeout liberen el recurso exactamente una vez.
- **WEB-A04 — errores y diagnóstico:** `onReceivedError` y `onReceivedHttpError` registran únicamente fallos de marco principal. Los fallos de segmentos y subrecursos no aparecen como error principal, por diseño actual; diferenciar en diagnóstico errores de página y de medio para poder investigar HLS/DASH sin inundar la interfaz.
- **WEB-A05 — cabeceras/cookies hacia Sniffer:** `shouldInterceptRequest` recopila cabeceras no volátiles, añade Referer/Origin/User-Agent y obtiene Cookie para la URL solicitada antes de llamar a `inspectNetworkRequest`. No se confirmó una fuga; falta verificar que la captura no persista secretos indebidamente y que el origen del recurso se mantenga separado del origen de la página. La redacción del logger no equivale a redacción de los headers almacenados en el modelo Sniffer.
- **WEB-A06 — navegación/ciclo de vida:** la lógica de navegación principal y la temporal de popups tienen políticas diferentes. Falta una matriz instrumentada para redirects encadenados, ventanas, back/forward, cambio rápido de pestaña, retorno Browser→Sniffer→Browser, rotación y descargas Blob canceladas. No cambiar las políticas Shield ni el puente sin esas pruebas.

### Sniffer → Chromecast/DLNA — hallazgos

- **CAST-A01 — solicitud que no llega al coordinador (riesgo funcional confirmado por inspección):** `SnifferScreen.requestCast()` valida el stream y después llama con safe-call a `activityCoordinator?.requestScreencast(...)`. Si `LocalActivityCoordinator.current` es null, la acción no muestra error ni feedback: el toque puede parecer ignorado. No demuestra el crash reportado, pero sí una ruta de fallo silencioso. Corrección propuesta mínima: mostrar Snackbar si el coordinador es null y registrar un evento de diagnóstico no sensible; comprobar además que el proveedor de CompositionLocal cubra todas las rutas de Sniffer.
- **CAST-A02 — diagnóstico del proveedor:** `GoogleDlnaScreencastProvider` registra fallos en preparación/inicio de Cast y en el callback de resultado remoto; gestiona estado Error y libera proxy/servidor en varios caminos. Esto mejora observabilidad, pero no prueba que se capture una excepción ocurrida antes del proveedor ni una excepción fatal fuera de `Exception`.
- **CAST-A03 — sesión asíncrona:** `castToChromecastDevice` puede devolver éxito tras seleccionar una ruta, antes de que la sesión y la carga de medio terminen. El resultado definitivo llega por listeners/callbacks. La prueba de integración debe distinguir “ruta seleccionada”, “sesión conectada” y “medio cargado/rechazado”, y verificar que la UI refleje cada transición.
- **CAST-A04 — estado pendiente y recursos:** el stream pendiente, el servidor LAN y el proxy de cabeceras se limpian en los caminos principales de fallo/cancelación/sesión terminada. Falta probar fallos entre creación del proxy, selección de ruta, inicio de sesión y callback remoto, incluyendo cancelar o iniciar dos solicitudes seguidas; no se encontró evidencia estática suficiente para atribuir el crash a una línea concreta.
- **CAST-A05 — crash real aún no reproducido:** el problema Sniffer→Chromecast sigue abierto. No declarar solucionado sin exportación TXT/diagnóstico de la APK Debug en el Samsung Galaxy A7 (Android 10), incluyendo etapa exacta, tipo de stream y stacktrace saneado. No incluir URL firmada, cookies ni cabeceras privadas.
- **CAST-A06 — DLNA y Chromecast comparten recursos pero tienen caminos distintos:** conservar ambos flujos; no rediseñar ni eliminar FFmpeg del resto de la app. Karaoke sigue sin usar FFmpeg como fallback de separación IA.

### Plan de cierre, ordenado por prioridad

1. Corregir el feedback silencioso de `activityCoordinator == null` con cambio mínimo y test de la rama de ausencia; antes del commit, comprobar que no haya CI activa.
2. Añadir pruebas dirigidas para la política de callbacks `about:blank` y limpieza de WebView temporal, solo si pueden probarse sin instrumentación Android real.
3. Añadir pruebas del proveedor/coordinador para transiciones de Cast, callback de carga fallida, cancelación y dos solicitudes consecutivas; reutilizar tests existentes y no duplicar cobertura.
4. Auditar el punto donde se persisten los headers de Sniffer, especialmente Cookie/Authorization, separado de la redacción de logs.
5. Validar en dispositivo físico la X del navegador y Sniffer→Chromecast con diagnóstico Debug activado. Sin dispositivo/Logcat, esos dos puntos permanecen pendientes.

**Resultado de esta pasada:** auditoría estática ampliada completada; no se ejecutó ni se cambió código funcional. Hallazgo accionable prioritario: ausencia de feedback cuando el coordinador de actividad es null. Crash Chromecast: causa todavía desconocida.

---

## Auditoría de continuidad — 26 dic 2026 (revisión directa de HEAD)

**Base revisada:** rama `Remejoras-Cambios`, HEAD `2522a363b075f5c81320ea49100c5f800e9d8c88`. La última ejecución visible al revisar la rama fue Debug Test #510, resultado `success`, sobre ese mismo SHA. No se observaron ejecuciones activas en las diez más recientes consultadas. Esta anotación no sustituye las pruebas físicas ni afirma que los bugs visuales/de reproducción estén resueltos.

### Reconciliaciones necesarias con hallazgos anteriores

- **Karaoke — actualizar el estado antiguo de la sección 9:** el código actual de `KaraokeWorkScheduler.enqueueOrObserveExisting` consulta el trabajo efectivo después de `enqueueUniqueWork(..., KEEP, ...)` y devuelve el ID retenido. Además, `KaraokeStudioWorkerAndSchedulerTest.kt` contiene `concurrentSameFileAndOperationReturnsTheRetainedWorkId`, que coordina dos llamadas simultáneas y verifica ID compartido, un único trabajo activo y resultados distintos. Por tanto, la afirmación anterior de que no existía una prueba dirigida a la carrera está desactualizada en HEAD auditado. CI #510 pasó; conservar la prueba y evitar reabrir este punto salvo regresión.
- **CaptureQueue — actualizar el estado antiguo de la sección 10:** el bloque actual de análisis captura excepciones no cancelables, intenta guardar un estado de fallo mediante `updateAnalysisFailure` y registra por separado un fallo de persistencia. La cancelación se vuelve a lanzar. La hipótesis anterior de que no había manejo de excepción exterior no describe por completo el código actual. Sigue pendiente una prueba de fallo del DAO al persistir el estado de fallo y comprobar que ningún elemento queda permanentemente en `ANALYZING`; el contador de intentos sigue siendo en memoria.
- **Base CI:** las ejecuciones #508, #509 y #510 aparecen completadas con éxito; #504 aparece cancelada. No se debe inferir validación física a partir de estos resultados.

### Hallazgos confirmados en esta revisión estática

1. **Navegador → reproductor interno (P1):** `BrowserViewModel.openDetectedStreamInInternalPlayer` localiza el stream mediante igualdad exacta de URL contra `url` o `preferredDownloadUrl`. Una discrepancia puede hacer que la solicitud no se asocie al stream detectado y el WebView continúe con reproducción nativa. Esto es un riesgo funcional, no una causa demostrada del crash reportado. Falta prueba integral desde evento HTML5 Play hasta la preparación Media3/LibVLC.
2. **Pantalla completa (P1):** en la rama fullscreen de Media3, `onToggleOrientation` alterna directamente `forceLandscape`, mientras que el callback compartido marca `orientationWasManuallyToggled`. Un cambio posterior de métricas puede volver a imponer la orientación automática. Es una incoherencia concreta; la causa completa del fallo al entrar en fullscreen horizontal sigue sin confirmarse.
3. **DLNA (P1):** `DlnaTransportController.play` puede crear y guardar un `LanMediaServer` antes de ejecutar `SetAVTransportURI` y `Play`. Si las acciones fallan, `activeDevice` puede no quedar establecido y el servidor local puede seguir vivo hasta una llamada posterior a `stop()`. Añadir cleanup en fallo con pruebas que fallen en ambas acciones, evitando duplicar la limpieza del proveedor principal.
4. **Registros directos (P1 privacidad):** `DlnaCompatibilityTranscoder` escribe `$command` y la excepción completa en Logcat; el comando contiene rutas locales. En `MediaDownloadWorker`, caminos de cancelación pasan el Throwable completo a `Log.i`. La redacción del `DiagnosticLogger` no sanea retroactivamente esas llamadas directas. Registrar etapa, código/clase y mensaje saneado sin comando ni rutas privadas.
5. **Media3/redirecciones (P1 seguridad/compatibilidad):** `PlexohMediaCache` configura `setAllowCrossProtocolRedirects(true)` y aplica cabeceras predeterminadas que pueden incluir Cookie/Authorization. No se ha demostrado una fuga en Plexoh, pero falta cobertura que verifique retención de credenciales same-origin, eliminación cross-origin y bloqueo de downgrade HTTPS→HTTP, incluyendo HLS y streams autenticados. No retirar las cabeceras globalmente sin alternativa probada.
6. **Backup (P1 integridad/privacidad):** `PlexohBackupManager.importBackupJson` valida antes de mutar, pero luego aplica preferencias, Shield/allowlist y DAOs en secuencia sin una transacción global/rollback. Un error tardío puede producir una restauración parcial. El backup puede incluir `headersJson`, URLs de streams y enlaces capturados; tratar el archivo exportado como sensible. Antes de cambiar comportamiento, definir merge/replace y estrategia de recuperación.
7. **DiagnosticLogger (P1 rendimiento/pruebas):** redacción, serialización de escrituras y generaciones de limpieza existen. Cada evento normal genera un snapshot del búfer y programa escritura del archivo; bajo ráfagas puede producir E/S redundante. `DiagnosticLoggerTest` todavía usa `Thread.sleep`/polling en al menos una prueba de limpieza. Medir antes de optimizar y reemplazar esperas arbitrarias por sincronización determinista, preservando el flush síncrono de crash.
8. **Migraciones Room:** existe `PlexohDatabaseMigrationTest` que crea una base versión 1, migra hasta versión 8 y verifica preservación de datos/uso de nuevas tablas. Esto cubre la ruta secuencial 1→8, pero no prueba por separado cada versión de origen intermedia ni una matriz completa de esquemas históricos. No describir la cobertura como inexistente; ampliarla solo si se dispone de fixtures fiables.
9. **Actualizaciones de componentes:** `LibraryUpdateManager.checkAllUpdates` compara yt-dlp con `!currentYtdlp.contains(latestYtdlp)`, una comparación textual que puede clasificar mal versiones con sufijos/subcadenas. Definir primero el formato real de la versión instalada y probar versiones con sufijos antes de cambiar la comparación. Verificar además que el worker periódico de comprobación solo compruebe y solicite confirmación conforme a la preferencia del usuario; no inferir autoactualización solo por el nombre de la clase.
10. **Sniffer/cabeceras y backups:** `RealStreamSnifferEngine` conserva cabeceras que no sean internas en `DetectedStream.headers`; el uso de cabeceras puede ser necesario para reproducir medios protegidos. Falta prueba de integración que demuestre que cookies/cabeceras no terminan en registros no saneados o se reenvían a otro origen. No eliminar credenciales sin preservar reproducción autenticada.
11. **Servidor LAN:** `LanMediaServer` tiene token aleatorio, validación de ruta/método/cabeceras y soporte Range. `Access-Control-Allow-Origin: *` amplía el acceso desde navegadores, pero el token limita la solicitud al recurso anunciado. No cambiar CORS sin probar receptores y el flujo WebView; probar cierre de servidor en fallos de construcción/arranque y fin de Cast/DLNA.
12. **Biblioteca/caché:** `PlexohMediaCache` calcula el límite de caché al construir el objeto; cambios en `simpleCacheMaxMb` durante la sesión no alteran el evictor existente hasta recrear la caché. Definir si el ajuste debe aplicarse en caliente; si sí, diseñar recreación segura sin cerrar una caché en uso.

### Próximas acciones automáticas, en orden

1. Completar matriz estática y pruebas existentes del flujo navegador→reproductor y fullscreen horizontal; proponer cambios mínimos antes de tocar esas rutas.
2. Añadir pruebas de limpieza de `DlnaTransportController` y sanear registros directos de rutas/comandos, con regresiones específicas.
3. Diseñar y ejecutar tests de redirecciones Media3 sin perder reproducción autenticada.
4. Añadir fallos controlados para importación de backup, persistencia de CaptureQueue y carga de diagnóstico; mantener comportamiento actual hasta que los tests definan la corrección.
5. Reconciliar el estado histórico de las secciones anteriores en una edición controlada, sin borrar evidencia histórica ni repetir auditorías que ya tienen prueba actual.

**Límites de esta revisión:** estática contra archivos de la rama y lectura del historial de Actions. No se editó código funcional, no se hizo build local, no se generó Release ni se probó un dispositivo físico.


## Corrección mínima de privacidad en cancelaciones — 26 dic 2026

- **Archivo:** `app/src/main/java/com/cdgapp/plexoh/data/worker/MediaDownloadWorker.kt`.
- **Cambio:** las dos ramas de cancelación ya no pasan el objeto Throwable completo a `Log.i`; registran solo el identificador interno de tarea y la clase de excepción. Así se evita que el stack trace/causa completa exponga rutas o URLs en Logcat.
- **Commit:** [`464207f`](https://github.com/cdg3888/Plexoh-F2/commit/464207fc3218e053af30d1b69a2623ee4e461536).
- **CI:** la consulta de ejecuciones asociadas al commit no devolvió runs. Por tanto, este cambio queda **pendiente de validación CI**, no se declara probado. No se hizo build local ni prueba física.
- **Alcance:** cambio de logging en las dos ramas de cancelación; no altera reintentos, cancelación ni resultado de WorkManager. Otros emisores de Logcat todavía deben auditarse.



## Auditoría comercial consolidada — navegador, Shield y preparación de producto (27-12-2026)

### Evidencia de repositorio y CI
- Rama autorizada: `Remejoras-Cambios`.
- HEAD auditado: `d1e360b96025dfa53af55e286bed2acb6082825a`.
- CI Debug Test #532: [run 52119866010](https://github.com/cdg3888/Plexoh-F2/actions/runs/52119866010), `success`; la #531 también terminó en `success`. Al consultar las últimas 8 ejecuciones no había ninguna en estado `in_progress` o `queued`.
- La CI verde confirma únicamente los jobs automatizados de esa ejecución. No confirma el crash al pulsar Play, la navegación real, los anuncios/redirecciones de sitios agresivos, la orientación horizontal ni el comportamiento en el Samsung Galaxy A7 2018 / Android 10.
- El cambio de coincidencia segura de URL de stream ya está en HEAD y CI #532 pasó. No volver a auditar esa corrección como tarea nueva salvo regresión; permanece pendiente el recorrido integral real HTML5 Play → puente JS → detección → reproductor interno.

### Hallazgo nuevo a seguir — configuración de bloqueo por sitio
- En `PlexohWebView.kt`, el bloque que calcula la configuración efectiva establece `effectiveAds = false` y `effectiveAntiAdblock = false` cuando `isSiteAllowlisted` es verdadero (la misma excepción se aplica a varias protecciones de esa ruta). Esto puede ser intencional para sitios de confianza, pero no equivale a una excepción limitada para superar una pantalla anti-adblock: una allowlist puede apagar varias capas a la vez.
- Clasificación: riesgo de diseño/UX por verificar, no vulnerabilidad confirmada. Antes de modificarlo, seguir el origen de `isSiteAllowlisted`, el modelo de configuración por sitio, la persistencia y la UI; distinguir claramente “sitio permitido” de “excepción temporal y limitada”. No desactivar globalmente el bloqueo ni debilitarlo por defecto.
- La protección contra anuncios, popups, pestañas de fondo, redirecciones, rastreadores y anuncios de vídeo debe probarse como un conjunto de funciones independientes. Un sitio que detecta adblock no debe provocar automáticamente que se desactive el escudo entero.

### Próxima auditoría técnica prioritaria del navegador
1. **Aislamiento de eventos por pestaña (riesgo estático):** los callbacks URL/título/progreso que llegan desde `PlexohWebView` no incluyen `tabId`; `BrowserViewModel.onWebViewUrlChanged` y `onWebViewTitleChanged` actualizan la pestaña activa, y el progreso modifica estado global. Revisar todas las llamadas y el ciclo de vida antes de cambiar firmas. Si se confirma la ruta de eventos tardíos, asociar cada callback al ID propietario y actualizar estado global solo cuando esa pestaña siga activa. Añadir pruebas deterministas. No atribuirle el crash sin evidencia.
2. **Matriz de Shield/adblock:** reglas de red y filtrado DOM; bloqueo de popups y pestañas de fondo; redirecciones HTTP/HTTPS y esquemas no web; anti-adblock; anuncios de vídeo; allowlist y ajustes por dominio; excepciones de permisos; consumo de CPU/memoria y posibles observadores/timers repetidos. Cubrir interacciones, no solo pruebas unitarias de reglas.
3. **Navegación aislada (función futura, no implementada):** sesión separada de cookies/almacenamiento/caché; controles de redirección y ventanas emergentes; confirmación visible antes de destinos externos; descargas controladas; sin puente JavaScript privilegiado en sitios no confiables; permiso temporal por dominio y opción de salir/limpiar sesión. Una WebView separada por sí sola no debe anunciarse como sandbox de proceso ni como aislamiento absoluto. Evaluar compatibilidad y coste de mantenimiento antes de construirla.
4. **Reproducción/crash:** localizar todas las rutas del botón Play, callbacks del puente, renderer destruido, selección de Media3/LibVLC, headers/cookies, Blob y cambios de pestaña. Añadir diagnóstico saneado que no registre URLs completas, cookies, tokens ni rutas privadas. Para cerrar el crash hace falta un caso reproducible o log de diagnóstico sin datos sensibles y, finalmente, prueba física.
5. **Seguridad de navegación:** revisar `WebViewClient`, `WebChromeClient`, `shouldOverrideUrlLoading`, `onCreateWindow`, descargas, intents externos, certificados/errores TLS, mixed content, permisos de cámara/micrófono/geolocalización, `file://`/content/data/blob/javascript URLs y puente JS. No alterar flujos de medios legítimos sin regresiones.
6. **Media3 / cabeceras y redirecciones:** pendiente probar la implementación real con mismo origen, cambio de host y HTTPS→HTTP, incluyendo HLS y reproducción autenticada. No reenviar Authorization/Cookie entre orígenes, pero tampoco quitarlos de forma global sin verificar streams protegidos.
7. **UX y estabilidad del navegador:** ciclo de vida de WebView al cerrar X/volver/crear pestañas/restaurar sesión; fullscreen vertical y horizontal; teclado/URL input; descargas; reproducción interna y retorno al navegador; páginas pesadas y renderer crash. Prueba física pendiente.

### Auditoría global para salida comercial — puertas de calidad
No hay base para dar una fecha exacta ni afirmar “lista para vender” solo con CI verde. Evaluar y cerrar estas puertas con evidencia:
- **P0 estabilidad:** crash de Play y Sniffer→Chromecast reproducidos/solucionados o aislados; orientación horizontal; no pérdida de estado al navegar/cerrar/restaurar pestañas.
- **P1 seguridad y privacidad:** cabeceras entre orígenes, WebView/JS bridge, logs sin URLs/tokens/rutas, backups con datos sensibles y recuperación ante importación parcial, limpieza de servidores LAN/DLNA y permisos.
- **P1 funciones principales:** descargas y reproducción en formatos compatibles; biblioteca/miniaturas tras escaneo; HLS/DASH y streams autenticados; karaoke IA con tiempo/RAM/errores medidos en hardware objetivo.
- **P1 calidad de producto:** migraciones Room, pruebas de errores y cancelación, accesibilidad, estados vacíos/errores, restauración y manejo de almacenamiento limitado.
- **P2 distribución comercial:** privacidad y licencias de dependencias/modelos, permisos declarados, versión/branding, firma y recuperación de claves, canal de distribución, política de actualizaciones, soporte y matriz mínima de dispositivos. Release permanece separada de Debug y no se considera validada aquí.
- **Regla anti-duplicación:** antes de repetir cualquier prueba, comprobar su resultado más reciente en este archivo, el test correspondiente y CI asociada. Repetir solo por cambios en código relevante, fallo nuevo o falta de evidencia vigente. Mantener por separado “CI”, “test unitario”, “prueba manual” y “prueba en dispositivo”.

### Estimación de preparación
- Estado actual: **proyecto en estabilización avanzada, aún no certificado como comercialmente listo**. Hay correcciones y varias CI Debug exitosas, pero permanecen bloqueantes funcionales y pruebas físicas importantes.
- La estimación debe expresarse por hitos, no por días: (1) cerrar P0 navegador/Cast/fullscreen; (2) cerrar P1 seguridad, privacidad y datos; (3) completar regresión de funciones principales; (4) validar en dispositivos físicos; (5) preparar y validar el proceso de distribución Release. Solo tras la evidencia de cada hito se podrá recalcular el trabajo restante con mayor precisión.
- Esta revisión no cambió código funcional, no ejecutó build local, no generó Release ni afirmó pruebas físicas.



## Corrección de propiedad de callbacks del navegador — 27 dic 2026

- **Base:** rama `Remejoras-Cambios`, commit previo `e05791655bafc8f556e34a10a7d83da5f55d984e`; CI Debug Test #533 finalizó con `success` antes de estos cambios.
- **Hallazgo:** los callbacks de URL, título, progreso y User-Agent procedentes de una WebView no incluían identidad de pestaña. Un callback tardío podía actualizar el estado global de otra pestaña seleccionada.
- **Cambio mínimo:** `BrowserScreen.kt` captura el ID de la pestaña propietaria en esos cuatro callbacks; `BrowserViewModel.kt` descarta callbacks cuyo ID no coincide con la pestaña activa; se añade `BrowserTabCallbackPolicy` y pruebas unitarias para identidad coincidente, identidad diferente e IDs vacíos.
- **Archivos:** `BrowserScreen.kt`, `BrowserViewModel.kt`, `BrowserTabCallbackPolicy.kt`, `BrowserTabCallbackPolicyTest.kt`.
- **Estado:** commit `bc0c98922baf1167bc4125b867683021047ec160`; CI Debug Test #534 terminó con `success` (27-12-2026). La validación física sigue pendiente. No se afirma que resuelva el crash al pulsar Play: esa causa aún no está reproducida. Shield por sitio y la sesión privada siguen siendo tareas separadas y abiertas.
- **Verificación requerida:** CI Debug Test completa; después, en Android 10, alternar dos pestañas con navegación/cargas simultáneas y confirmar que URL, título y progreso siempre pertenecen a la pestaña visible. Mantener los logs saneados.


## Corrección de privacidad de errores WebView — 27 dic 2026

- **Rama:** `Remejoras-Cambios`.
- **Hallazgo confirmado:** el diagnóstico de errores de carga de página principal registraba la URL completa y la descripción del error. Una URL puede incluir parámetros de sesión o tokens; la descripción puede contener detalles innecesarios.
- **Cambio funcional:** el registro conserva la clasificación y el código numérico, pero omite URL y descripción. El callback HTTP separado sigue recibiendo la URL internamente para reconocer respuestas 401/403 de Instagram/Facebook; no se registra en ese cambio.
- **Alcance:** privacidad del diagnóstico de errores de carga WebView; no corrige ni se atribuye el crash al pulsar Play.
- **Validación:** CI Debug Test #535 terminó con `success` sobre commit `0ce9b368b3e385e8b28ddae7dbefbd64ce5d3719` (27-12-2026). Sin build local ni prueba física; este resultado valida los jobs automatizados, no el crash al pulsar Play.


## Corrección de excepciones granulares de Shield — 27 dic 2026

- **Rama:** `Remejoras-Cambios`.
- **Hallazgo confirmado en código:** al cambiar un único módulo de un dominio en allowlist, la implementación eliminaba la entrada de allowlist y asignaba `false` a todos los demás módulos sin override explícito. Esto podía apagar popups, pestañas de fondo, redirecciones y otros controles cuando el usuario solo quería cambiar el bloqueo de anuncios.
- **Cambio de código:** al convertir un dominio de allowlist total a controles por módulo, inicializar los demás módulos con la política global vigente y aplicar la excepción únicamente al módulo solicitado.
- **Regresión añadida:** `changingOneModuleOnAllowlistedSitePreservesOtherGlobalProtections` usa `deemixweb.com` como caso de prueba y verifica que desactivar ADS conserve POPUPS, pestañas de fondo, redirecciones, trackers y cookies de terceros según el modo STRICT.
- **Validación:** CI Debug Test #536 terminó con `success` sobre commit `8cd53d1c36e01fb4e4cdfdedf2408e2911fe26a7` (27-12-2026): APK Debug, Lint/Análisis estático, Robolectric y pruebas JVM aprobados; Release omitido conforme a la política del proyecto. Sin build local ni prueba física. La prueba automatizada no garantiza el comportamiento de todos los sitios; se debe verificar en WebView real.


## UI de excepciones por módulo de Shield — 27 dic 2026

- **Hallazgo:** las dos hojas de ajustes de Shield del navegador recibían `currentSiteShieldConfig` incluso cuando el sitio estaba en la lista blanca total. Como la configuración efectiva de ese sitio se encontraba deshabilitada, los controles por módulo podían aparecer desactivados y no ofrecer una ruta clara para convertir la excepción global en excepciones granulares.
- **Cambio de código:** mientras el sitio siga en allowlist, las hojas de ajustes muestran la configuración global como base. Al cambiar un módulo, el proveedor convierte el sitio a reglas granulares preservando la política global para los módulos no seleccionados.
- **Archivos:** `BrowserScreen.kt`, `RealShieldFilterProvider.kt`, `RealShieldFilterProviderTest.kt`.
- **Validación:** pendiente CI del commit que contiene este ajuste. Sin build local ni prueba física; confirmar posteriormente el flujo de controles en WebView Android real.


# Auditoría del navegador — restricción adicional del puente WebView (27 de diciembre de 2026)

- **Base:** `Remejoras-Cambios` en `3a92bb00b0bd618c6ef8b811a711acf49b545edc`; CI #538 terminó correctamente y no había ejecuciones activas al preparar este lote.
- **Hallazgo:** `WebViewCompat.addWebMessageListener` registraba `PlexohNativeBridge` con la regla global `*`. La validación nativa ya comparaba origen, esquema, host y puerto y restringía los eventos de subframes, pero la regla global permitía inyectar el objeto puente también en esquemas no web antes de que la validación rechazara llamadas.
- **Cambio:** limitar la inyección del puente a `http://*` y `https://*`; se conserva la validación exacta de origen en `isTrustedWebViewBridgeCaller` y no se amplían los permisos de subframes. Se agregan pruebas unitarias para evitar volver a `*` y excluir `file://*`/`content://*`.
- **Alcance:** endurecimiento defensivo; no cambia el bloqueo de anuncios, las descargas ni los permisos de navegación. La regla amplia dentro de HTTP/HTTPS se mantiene para que el navegador siga funcionando con sitios arbitrarios.
- **Estado:** cambio de código y pruebas preparado en un único commit con este archivo maestro. Pendiente de CI; no se declara validado hasta que finalice. Sin build local, sin Release y sin prueba física del dispositivo.


---

# Auditoría del navegador — aislamiento de avisos tardíos entre pestañas (27 de diciembre de 2026)

- **Base:** rama `Remejoras-Cambios`, commit `5811af81bdb2db348008eb6af18efa7496a74b9f`; CI #539 finalizó SUCCESS antes de este cambio y no había ejecuciones activas al preparar el lote.
- **Hallazgo:** los callbacks de `onHttpErrorReceived` y `onShieldBlockedNotice` no estaban asociados a la identidad de la pestaña. Una respuesta HTTP tardía (por ejemplo, 401/403) o un aviso de bloqueo de un WebView anterior podía actualizar el aviso visible en la pestaña actualmente seleccionada.
- **Corrección aplicada:** `BrowserScreen.kt` ahora verifica `BrowserTabCallbackPolicy.isCurrentTab(activeTab.id, viewModel.uiState.value.activeTabId)` antes de aplicar esos dos callbacks a la UI. No cambia las reglas de bloqueo, navegación ni las descargas.
- **Cobertura existente:** `BrowserTabCallbackPolicyTest.kt` ya verifica que se acepten únicamente callbacks de la pestaña activa y que se rechace identidad vacía. La nueva integración usa esa política para los dos callbacks previamente sin protección.
- **Pendiente de validación:** este cambio todavía requiere CI. No se ejecutó build local ni Release; la prueba física en Android 10 sigue pendiente.
- **Siguiente auditoría:** revisar callbacks de ventanas emergentes y el ciclo de vida de WebView temporal; comprobar especialmente que su limpieza no afecte una descarga legítima ni deje callbacks obsoletos.


# Corrección de carrera al eliminar incidencias de diagnóstico — 27 de diciembre de 2026

- **Base:** rama `Remejoras-Cambios`, commit `9216902edbb4acc4fcf3c4896e79b1c0605bc151`; CI #540 finalizó con fallo en la prueba TV `DiagnosticLoggerTest.removingIssuePersistsLatestIssueState` y ktlint señaló el formato de `isolatedContext()`.
- **Causa técnica identificada:** la inicialización podía reescribir el archivo de incidencias a partir de una instantánea leída antes de que `removeIssue()` o `clear()` invalidaran esa generación. Esa escritura de arranque podía resucitar temporalmente una incidencia eliminada y competir con su guardado asíncrono.
- **Corrección funcional:** la reescritura del archivo inicial ahora comprueba la generación de incidencias bajo `issueLock`; si hubo una eliminación o limpieza durante la carga, no escribe la instantánea obsoleta.
- **Prueba reforzada:** `removingIssuePersistsLatestIssueState` espera primero a que la incidencia esté realmente persistida y después exige que el archivo exista con una lista vacía tras eliminarla. También se corrige el formato ktlint de `isolatedContext()`.
- **Validación:** pendiente de CI Debug Test. No se ejecutó build local ni Release; tampoco se considera validado el comportamiento en dispositivo físico.


## Corrección de aislamiento de ventanas emergentes y descargas blob — 27 dic 2026

- **Base:** rama `Remejoras-Cambios`, HEAD `5715d71645103564312b2d070b68daa09c6d61c1`; CI Debug Test #541 finalizó con SUCCESS antes de este lote. No había ejecuciones activas al iniciar la edición.
- **Hallazgos corregidos:** el listener de descargas de la ventana emergente enviaba las URLs blob a la WebView principal, aunque el blob pertenece al documento que lo creó; la ventana emergente no registraba el canal de mensajería ni aplicaba los scripts DOM de Shield.
- **Cambios:** la ventana temporal usa su propia WebView como contexto de descarga; registra el listener de mensajería con las mismas reglas HTTP/HTTPS y conserva la validación exacta de origen del puente; al terminar la carga aplica las protecciones DOM de anuncios, popups/pestañas en segundo plano, trackers, fingerprinting, anuncios de vídeo y anti-adblock según la configuración del dominio; el canal del puente se elimina antes de destruir la WebView. Para una descarga blob no se destruye inmediatamente la ventana; se mantiene el límite de limpieza de 10 segundos.
- **Límites:** los scripts DOM de esta ventana se aplican en `onPageFinished`, no antes del primer render; esto no sustituye el filtrado de red completo de la WebView principal. Si el origen del popup no pasa la validación exacta del puente, la transferencia privilegiada se rechaza de forma segura. No se declara resuelto el ciclo de vida de descargas blob hasta CI y prueba real con una página que las use.
- **Validación:** CI Debug Test #542 terminó con SUCCESS sobre `ea9bb961278f6bbd06ad3d235d42e50a50f013cb` (APK Debug, Lint/Análisis estático, Robolectric y pruebas JVM aprobados; Release omitido). La prueba física de descarga blob continúa pendiente.


## Auditoría de contexto de solicitudes de recursos WebView — 27 dic 2026

- **Base:** rama `Remejoras-Cambios`, HEAD `ea9bb961278f6bbd06ad3d235d42e50a50f013cb`; CI Debug Test #542 terminó SUCCESS y no había ejecuciones activas al preparar el cambio.
- **Hallazgo:** `shouldInterceptRequest()` obtenía el host del documento usando primero `pageState.currentHost/currentUrl`, estado mutable que puede pertenecer a la navegación anterior mientras llegan solicitudes tardías. También trataba `Origin` como si fuera una URL de documento, aunque puede ser `null` o carecer de ruta.
- **Corrección mínima:** resolver contexto por solicitud con esta prioridad: `Referer` HTTP(S) válido, URL actual de la WebView propietaria y, por último, URL de respaldo de estado. Se usa el contexto resuelto para clasificar host/terceros y para el contexto de referencia del sniffer; no se cambia la política de cookies ni se reenvían credenciales entre orígenes.
- **Pruebas añadidas:** `WebViewRequestContextPolicyTest` cubre prioridad de Referer, fallback cuando Referer falta/no es válido y rechazo de esquemas no web o placeholders.
- **Límites:** esto reduce el uso de estado obsoleto, pero no hace atómica la navegación ni demuestra el comportamiento de todos los iframes; políticas de referrer del sitio pueden omitir el encabezado. CI y prueba física siguen siendo necesarias.
- **Validación inicial:** CI #543 (`ee9f7f6`) falló: las tres pruebas nuevas llamaban a `android.net.Uri.parse`, no disponible en tests JVM sin mock Android; por eso fallaron móvil y TV. El APK Debug compiló correctamente. El trabajo de análisis estático también terminó fallando al ejecutar tareas Kover que dependían de las pruebas fallidas, no se confirmó un fallo independiente de ktlint/detekt.
- **Corrección del fallo de pruebas:** se sustituye `android.net.Uri` por `java.net.URI`, de modo que la política es pura JVM y valida URL HTTP/HTTPS con host. La nueva ejecución debe confirmar el arreglo; no se hizo build local ni Release.


## Seguimiento de CI #543 — corrección de prueba JVM

- **Ejecución:** [Debug Test #543](https://github.com/cdg3888/Plexoh-F2/actions/runs/52174041236), commit `ee9f7f617467a9c6529785e4fe8a08827a18df57`, finalizó FAILURE.
- **Causa confirmada:** las 3 pruebas de `WebViewRequestContextPolicyTest` fallaron porque Android `Uri.parse` no está disponible en la suite JVM estándar sin mock; las suites móvil y TV fallaron por esos mismos casos. El APK Debug sí compiló.
- **Análisis estático:** el trabajo acabó fallando cuando las tareas de Kover alcanzaron las suites de pruebas fallidas; no se ha aislado evidencia de un error independiente de ktlint/detekt.
- **Acción correctiva:** cambiar el helper a `java.net.URI` y validación pura JVM; lanzar una nueva CI Debug Test y confirmar sus resultados antes de marcar la corrección como validada.


## Seguimiento CI #544 y auditoría de redirecciones en ventanas emergentes — 27 dic 2026

- **CI #544:** [ejecución 52175624357](https://github.com/cdg3888/Plexoh-F2/actions/runs/52175624357), commit `8c6738f96a44da372072911080fae302c5e9d91e`, terminó **SUCCESS**. Pruebas JVM, Robolectric, APK Debug y Lint/Análisis estático aprobaron; Release quedó omitido. La sustitución de `android.net.Uri` por `java.net.URI` resolvió el fallo de las pruebas JVM del lote anterior.
- **Hallazgo adicional:** el callback de redirección de una WebView temporal de popup tomaba `pageState.currentHost/currentUrl` y `pageState.currentHost` para decidir permisos y misma-origen. Ese estado puede corresponder a la pestaña principal y no al documento que abrió el popup.
- **Corrección preparada para integrar:** usar la URL HTTP(S) actual de la propia WebView temporal como contexto de redirección y derivar de ella el host. No se toma el host de la pestaña principal como sustituto si la URL del popup no es válida. Se mantienen las excepciones existentes para descargas directas `blob:`/`data:` y el control de redirecciones persistentes.
- **Estado de validación:** CI #544 valida el helper de contexto de solicitudes, no esta corrección nueva de redirecciones. La corrección del popup necesita su propia CI Debug Test antes de marcarse como validada; sigue pendiente la prueba física en Android 10.
- **Próximas auditorías:** revisar el filtrado de solicitudes de red de los popups, contenido mixto HTTPS/HTTP y limpieza/ciclo de vida de WebView temporal. Mantener cambios funcionales agrupados con este maestro; no lanzar commits mientras haya CI activa. Sin build local ni Release.


## Auditoría de solicitudes de red en ventanas emergentes — 27 dic 2026

- **Base:** rama `Remejoras-Cambios`, HEAD `fec4c4ce093c7440e5a68a88a46ecaf5c2cd9e43`; CI #545 terminó SUCCESS y no había ejecuciones activas al preparar este lote.
- **Hallazgo confirmado:** el cliente de la WebView temporal aplicaba el escudo DOM al terminar de cargar, pero no implementaba `shouldInterceptRequest()`; por ello, las subsolicitudes del popup no pasaban por las evaluaciones nativas de anuncios, trackers, anuncios de vídeo, red estricta y DoH que sí usa la pestaña principal.
- **Cambio funcional preparado:** añadir al cliente del popup un filtro nativo para subrecursos HTTP/HTTPS, usando la URL de documento de esa WebView y sin recurrir al estado mutable de la pestaña principal. Mantiene navegación del documento principal en `shouldOverrideUrlLoading`, excluye el tráfico no HTTP(S), preserva APIs JSON/XHR del mismo sitio, medios/transmisiones y CDN social, y registra bloqueos mediante el proveedor existente. No añade una segunda WebViewClient ni cambia el dispatch de descargas.
- **Contenido mixto:** se conserva por ahora `MIXED_CONTENT_COMPATIBILITY_MODE`. Cambiarlo globalmente a `NEVER_ALLOW` puede romper sitios con segmentos HLS/audio/vídeo HTTP; debe evaluarse como lote separado con pruebas de compatibilidad, no como endurecimiento ciego.
- **Validación:** este cambio necesita CI Debug Test propia. Después, comprobar popup con anuncios/trackers y descarga de archivo/blob en Android 10. Sin build local ni Release.


## Endurecimiento de acceso local en WebView — 27 dic 2026

- **Base verificada:** rama `Remejoras-Cambios`, commit `8e294ef277298e61fc499992ff92e209f9ddbc6c`; CI #546 terminó **SUCCESS** (JVM, Robolectric, lint/análisis estático y APK Debug aprobados; Release omitida). No había ejecuciones activas al preparar el cambio.
- **Hallazgo:** la configuración del navegador no establecía explícitamente `allowFileAccess` ni `allowContentAccess`; los valores predeterminados de WebView permiten acceso local que no necesita una página web remota. La ventana emergente tampoco fijaba estos controles.
- **Corrección funcional:** establecer ambos permisos en `false` tanto en la WebView principal como en la temporal de popups. Se conserva JavaScript, almacenamiento DOM según modo incógnito, cookies, puente validado por origen y el listener de descargas HTTP(S)/blob/data. No se cambia `usesCleartextTraffic` ni el modo de contenido mixto en este lote.
- **Riesgo/compatibilidad:** las páginas locales `file://` y recursos `content://` incrustados en el documento WebView dejarán de poder leerse; el flujo normal del navegador está limitado a URLs web y las descargas se despachan mediante el listener nativo. Confirmar con CI y prueba física de navegación/descarga antes de cerrar la tarea.
- **Validación:** pendiente de CI propia; no se hizo build local ni Release. Prueba física Android 10 pendiente.
- **Siguiente auditoría:** revisar limpieza/ciclo de vida de popups y luego mapear los consumidores HTTP y el contenido mixto antes de considerar restricciones de red por origen.

## Auditoría consolidada y correcciones agrupadas — 27 dic 2026

- **Base auditada:** rama `Remejoras-Cambios`, HEAD previo `0e15227f17786d921476d2acd066c66e9ae3ec77`; CI #547 (`52182750976`) terminó SUCCESS. No se realizaron builds locales ni Release.
- **Correcciones incluidas en este commit (CI pendiente):**
  - Puente temporal de popups: valida el origen usando la URL de la WebView emisora y limita los métodos privilegiados del popup a transferencia Blob y avisos del Escudo; el temporizador de limpieza se renueva con actividad de transferencia para evitar cortar archivos grandes por el timeout fijo.
  - Sniffer HLS: en redirecciones entre orígenes elimina también cabeceras de credenciales personalizadas (API keys/tokens), no solo Cookie/Authorization/Proxy-Authorization; se amplía la prueba MockWebServer.
  - Actualizaciones: la comprobación periódica deja de instalar componentes automáticamente; las instalaciones quedan en la acción explícita de Ajustes. Se elimina también la ruta de actualización de yt-dlp disparada automáticamente durante la inicialización. La comparación de versiones usa igualdad normalizada exacta, evitando coincidencias por subcadena.
  - Diagnósticos Karaoke: se sanea texto de error antes de publicarlo, se evitan URLs/rutas habituales y secretos en el informe, y se retiran stack traces directos de Logcat para estos fallos.
- **Pendientes no corregidos sin pruebas específicas:** redirecciones y cabeceras de Media3 (incluido downgrade HTTPS→HTTP); atomicidad global de importación de respaldos; pruebas de integración de CaptureQueue y DLNA/Cast; validación física de WebView Blob en Android 10, miniaturas AV1/VP9 y rendimiento/memoria de ONNX en el SM-A750G; matriz de compatibilidad para HTTP/contenido mixto.
- **Nota de validación:** las pruebas nuevas y la CI del commit agrupado deben terminar antes de cerrar estas correcciones como verificadas. La auditoría estática no sustituye pruebas físicas ni demuestra la ausencia de regresiones.


## Corrección del bloqueo de compilación CI #549 — 27 dic 2026

- **Ejecución de origen:** [Debug Test #549](https://github.com/cdg3888/Plexoh-F2/actions/runs/52188404443), commit base `dc4f4b7ed7aa44009eb3f1e27ee8958dba240c1f`, finalizó FAILURE.
- **Causa confirmada en los logs de Mobile y TV:** `MediaTrimmerEngine.kt:300` llamaba a `ensureInitialized(triggerBackgroundUpdate = false)`, aunque `YtDlpEngineInitializer.ensureInitialized()` ya no acepta ese parámetro. Los fallos de Lint/análisis, JVM, Robolectric y APK Debug fueron consecuencia de esta misma compilación fallida; no se consideran cuatro defectos independientes.
- **Corrección mínima:** quitar el argumento obsoleto y conservar `ensureInitialized()`. Esto solo inicializa yt-dlp/FFmpeg y no invoca `updateNow()`; por tanto no se reintroduce actualización automática.
- **Auditoría transversal:** el árbol de la rama contiene un solo callsite en `MediaTrimmerEngine.kt` para este uso antiguo. No se ha reintroducido el parámetro en el inicializador.
- **Validación pendiente:** ejecutar CI Debug Test sobre este commit. No se hizo build local ni Release; no se marca como resuelto hasta revisar el resultado completo de CI.
- **Otras auditorías abiertas, no causantes de #549:** regex y tests de saneamiento de diagnósticos Karaoke; redirecciones Media3 con credenciales; atomicidad de importación del backup; persistencia/concurrencia de CaptureQueue; pruebas de integración DLNA/LAN; Blob WebView y pruebas físicas Android 10; miniaturas AV1/VP9 y ONNX en dispositivo.


## Auditoría de saneamiento de diagnósticos Karaoke — 27 dic 2026

- **Hallazgo reproducible por inspección de regex:** el patrón anterior de secretos se detenía en espacios; con `Authorization: Bearer <token>` podía ocultar la palabra `Bearer` y dejar el token real visible. La cabecera Cookie también podía dejar expuestos pares adicionales separados por punto y coma.
- **Corrección agrupada:** separar el tratamiento de Cookie/Set-Cookie, Authorization/Proxy-Authorization y secretos en asignaciones. Añadir pruebas de regresión para Bearer, Proxy-Authorization, cookies múltiples y preservar la detección de rutas locales después de la cabecera.
- **Estado:** corrección enviada para validación en CI; no se afirma que los tests pasen hasta ver el resultado del workflow. Sin build local ni Release.
- **Pendientes de auditoría:** redirecciones Media3 y eliminación de credenciales entre orígenes/downgrade HTTPS→HTTP; atomicidad de importación de respaldos; persistencia/concurrencia de CaptureQueue; integración DLNA/LAN; ciclo de vida de popup/Blob y pruebas físicas WebView Android 10; miniaturas AV1/VP9 y rendimiento ONNX en SM-A750G.


## Corrección del fallo de saneamiento en CI #552 — 27 dic 2026

- **Ejecución revisada:** [Debug Test #552](https://github.com/cdg3888/Plexoh-F2/actions/runs/52196138916), commit `e06e39bb644035632bbcda0e160b908a654bb013`, terminó FAILURE. Lint/análisis estático, APK Debug y Robolectric aprobaron; falló una prueba JVM.
- **Causa confirmada:** `diagnosticAuthorizationPattern` estaba declarado como regex raw Kotlin con barras invertidas duplicadas (`\\b`, `\\s`). En una cadena raw eso busca barras literales, por lo que no detecta las cabeceras Authorization/Proxy-Authorization; el test `redactsBearerTokenAndProxyAuthorizationValue` detectó el defecto.
- **Corrección mínima:** usar escapes regex simples dentro de la cadena raw (`\b`, `\s`) para que se interpreten como límite de palabra y espacios. Se conservan las pruebas de regresión existentes y no se cambia la política de registro fuera de este saneador.
- **Estado de validación:** corrección preparada para CI; todavía no marcar como resuelta hasta revisar una ejecución nueva. No se hicieron builds locales ni Release.
- **Próximo bloque de auditoría tras CI:** WebView popup/ciclo de vida y descargas Blob; luego redirecciones Media3 y credenciales, importación de respaldos, CaptureQueue y DLNA/LAN.


---

# Auditoría y corrección de redirecciones HTTP de Media3 (27 de diciembre de 2026)

- **Base:** rama `Remejoras-Cambios`, HEAD `342f2dc9816055c127e669d21a88d92c5765270c`; CI #553 finalizó SUCCESS.
- **Hallazgo confirmado:** las dos fábricas de `PlexohMediaCache.kt` habilitaban explícitamente `setAllowCrossProtocolRedirects(true)`. Esto permitía redirecciones entre HTTP y HTTPS, incluyendo la posibilidad de degradar una solicitud HTTPS a HTTP.
- **Corrección funcional:** ambas fábricas ahora configuran `setAllowCrossProtocolRedirects(false)`, manteniendo las cabeceras filtradas, los timeouts y las fábricas de caché. No se cambia FFmpeg, Sniffer ni la lógica de extracción.
- **Validación pendiente:** requiere CI en GitHub Actions; no se hizo build local ni Release. Tras CI, verificar reproducción HLS y URLs con redirección en fuentes compatibles.
- **Auditorías abiertas:** ciclo de vida/cierre de popups WebView y Blob; restauración parcialmente fallida de respaldos; deduplicación y persistencia de reintentos CaptureQueue; pruebas de integración de DLNA/LAN; reproducción del fallo de miniaturas AV1/VP9 en Android 10.


## Auditoría y correcciones de ciclo de vida WebView y reparación de miniaturas — 28 dic 2026

- **Base comprobada:** rama `Remejoras-Cambios`, HEAD previo `034a2fcce6d8722b97bcbe90b130a97c275bc781`; CI #554 terminó SUCCESS (Robolectric, lint/análisis, JVM y APK Debug aprobados; Release omitida).
- **Hallazgo WebView:** la ventana temporal de popup no tenía un `WebChromeClient` propio para `onCloseWindow()`. Si una página ejecutaba `window.close()`, la limpieza podía quedar pendiente hasta otra ruta de cierre o el timeout.
- **Corrección WebView:** asignar un cliente a la ventana temporal y llamar a la limpieza centralizada al cerrar esa ventana. Se mantienen el timeout de respaldo, el puente de origen validado y la excepción temporal para transferencia Blob.
- **Hallazgo de miniaturas:** durante el reescaneo, la asociación heredada por nombre+tamaño podía quedar ambigua si varios archivos compartían firma; aun así, el camino de ruta ya existente intentaba reparar la miniatura usando esa coincidencia ambigua, o no reparaba nada. Se añade un índice por identidad exacta de ruta y se prioriza antes de la coincidencia heredada; la política de no asociar por nombre+tamaño cuando hay colisiones se mantiene.
- **Validación pendiente:** estas correcciones requieren su propia CI Debug Test. No se hizo build local ni Release. Las pruebas físicas de cierre/Blob en WebView y miniaturas AV1/VP9 en Samsung SM-A750G Android 10 siguen pendientes.
- **Auditorías aún abiertas:** evitar análisis duplicados concurrentes en CaptureQueue y probar persistencia fallida/cancelación; diseñar una estrategia de importación de respaldo resistente a fallos parciales sin asumir una transacción única entre DataStore/Room/Shield; ampliar pruebas DLNA para errores de protocolo y cierre (ya existe una prueba de integración de rangos, token desconocido y HEAD en `CastAndProxyTest`); comprobar compatibilidad de Media3 con redirecciones legítimas/HLS y credenciales entre orígenes. La revisión estática no sustituye pruebas físicas.


---

# Continuidad actualizada — CI #555 y nueva ronda de auditoría pendiente (28 de diciembre de 2026)

- **Base verificada antes de esta actualización:** rama `Remejoras-Cambios`, HEAD `adf7c5ba09ffc79af5fac07493c6612e33863976` (`Fix popup close cleanup and thumbnail path matching`).
- **Última CI confirmada:** [CI #555](https://github.com/cdg3888/Plexoh-F2/actions/runs/52203955630), **SUCCESS**. La #554 también terminó SUCCESS; la #552 falló y la #553 corrigió el problema de redacción de diagnósticos. Entre las diez ejecuciones más recientes consultadas no había runs en curso ni en cola.
- **Cambios funcionales ya presentes en HEAD:** limpieza centralizada de popup WebView cuando se cierra con `window.close()`; priorización de identidad de ruta exacta al reparar miniaturas para evitar asociaciones ambiguas por nombre+tamaño. La CI #555 valida el estado del commit indicado, pero no sustituye las pruebas físicas.
- **Estado del maestro:** el contenido previo no incluía todavía el resultado de CI #555 y seguía describiendo la validación de la corrección como pendiente. Esta sección deja registrada la evidencia más reciente y evita tratar la #555 como una ejecución aún pendiente. No se modifica ni se reescribe el historial anterior.
- **Siguiente fase — auditoría estática antes de corregir:** 
  1. `CaptureQueueRepository`: determinar si puede iniciarse más de un análisis simultáneo para el mismo ID; verificar transiciones `ANALYZING/PENDING/FAILED`, persistencia fallida y cancelación/reinicio. Diferenciar riesgos de defectos reproducibles.
  2. Importación de respaldos en `PlexohBackupManager`: seguir `headersJson` hasta su consumidor y comprobar qué ocurre si falla una escritura intermedia. No asumir que DataStore, Shield y Room comparten transacción.
  3. Proxy local/LAN y DLNA: inspeccionar cierre, cancelación de sockets/llamadas, errores de protocolo y limpieza si fallan `SetAVTransportURI` o `Play`; contrastar con las pruebas existentes.
  4. WebView: revisar el predicado real de confianza del puente y cada método expuesto; comprobar el alcance de `MIXED_CONTENT_COMPATIBILITY_MODE` sin relajar la validación de origen.
  5. Miniaturas y HLS: determinar si la comprobación ligera de legibilidad puede aceptar imágenes truncadas y bloquear la reparación; verificar redirecciones HTTP(S) legítimas, preservación de tokens/rangos y eliminación de credenciales al cambiar de origen.
  6. Workflow Debug Test: revisar todos los jobs y condiciones para confirmar que las rutas de Debug no ejecuten Release por accidente y que el APK de prueba mantenga el objetivo arm64-v8a.
- **Pruebas físicas pendientes:** Samsung SM-A750G con Android 10 para WebView popup/Blob y miniaturas de medios AV1/VP9/audio. No afirmar que estas rutas están verificadas por CI.
- **Política de cambios:** esta fase es auditoría, sin cambios de código ni correcciones hasta cerrar y clasificar los hallazgos. Mantenerse en `Remejoras-Cambios`; no crear ramas, no ejecutar builds locales ni Release y no hacer commits funcionales mientras haya CI activa. Agrupar futuras correcciones funcionales con la actualización del maestro para reducir ejecuciones documentales aisladas.


## Correcciones agrupadas — Robolectric y validación de miniaturas (28 de diciembre de 2026)

- **Base:** rama `Remejoras-Cambios`, HEAD previo `2a5422bb7cdaffb1bb1cdade87b2cf3decb5d19d`. La consulta previa al cambio confirmó que las diez ejecuciones más recientes estaban terminadas; no se detectó CI activa al preparar este lote.
- **Workflow Robolectric:** el job ignoraba el input `flavor` y ejecutaba siempre las pruebas unitarias de mobile y TV. Se cambia para respetar `mobile` o `tv`; con `todos` mantiene ambas suites. No se altera la selección del build APK ni se activa Release.
- **Miniaturas:** `isImageFileReadable()` ya no se limita a comprobar dimensiones; después de leerlas decodifica una muestra acotada y libera el bitmap. Esto permite que la reparación detecte más archivos truncados o corruptos sin cargar la imagen completa en memoria.
- **Validación:** cambios preparados para CI Debug Test. No se ejecutó build local ni Release. La CI debe confirmar compilación y pruebas; las pruebas físicas de AV1/VP9/audio en Samsung SM-A750G Android 10 siguen pendientes.
- **Pendientes no resueltos en este lote:** deduplicación concurrente y persistencia de reintentos en CaptureQueue; importación de backup ante fallo intermedio; integración de errores/cierre DLNA/LAN; revisión profunda de handlers WebView y prueba física de popup/Blob. No se marcan como corregidos.


## Auditoría estática de CaptureQueue — concurrencia de análisis (28 de diciembre de 2026)

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `3b1d07e7ba1498b286326e97a4b00e997ce04449`. No había ejecuciones GitHub Actions en cola ni activas antes de esta actualización.
- **CI más reciente confirmada:** [Debug Test #557](https://github.com/cdg3888/Plexoh-F2/actions/runs/52221472075), commit `3b1d07e7ba1498b286326e97a4b00e997ce04449`, **SUCCESS**. Jobs de APK Debug, lint/análisis estático, Robolectric y JVM aprobaron; Release quedó omitido.
- **Archivos auditados:** `app/src/main/java/com/cdgapp/plexoh/capture/CaptureQueueRepository.kt`, `CaptureAnalysisFailurePolicy.kt` y `app/src/test/java/com/cdgapp/plexoh/capture/CaptureAnalysisFailurePolicyTest.kt`.
- **Hallazgo para reproducir, no declarado aún como defecto confirmado:** `launchLinkAnalysis(id, ...)` puede ser invocado por la recuperación inicial, `captureFromText` al encontrar enlaces existentes, `reanalyzeItem` y la ruta de inserción concurrente. `analysisSemaphore = Semaphore(2)` limita el paralelismo global, pero el código auditado no mantiene una colección de IDs con análisis en curso ni una exclusión mutua por ID. `analysisAttempts` sincroniza el contador, pero no deduplica trabajos activos. Dos llamadas para el mismo ID podrían ejecutar extracciones duplicadas y competir al persistir el resultado/estado.
- **Cobertura encontrada:** hay pruebas de saneamiento de mensajes de fallo y propagación de cancelación en `CaptureAnalysisFailurePolicyTest`; no se encontró una prueba específica de concurrencia/deduplicación del repositorio en el árbol de tests consultado. Por tanto, el impacto es una hipótesis estática sólida, pero requiere una prueba determinista antes de corregir.
- **Acción siguiente:** diseñar una prueba con extractor controlado que lance dos solicitudes de análisis para el mismo ID y cuente invocaciones; verificar también cancelación, retry y estado persistido. Si se reproduce, aplicar deduplicación por ID con limpieza garantizada en `finally` y probar reintentos sin bloquear otros IDs. No se cambió código funcional en este lote.
- **Restricciones:** sin build local ni Release; no se alteran Sniffer, NewPipe, yt-dlp, FFmpeg general, Cast/DLNA ni la separación IA de karaoke. Pruebas físicas siguen fuera del alcance de CI.


## Corrección dirigida — falsos positivos del Shield y opción removeparam (28 de diciembre de 2026)

- **Base:** rama `Remejoras-Cambios`, commit anterior `a07769b4bf88144079b8c0576924ed7b534b90b1`; las ejecuciones más recientes consultadas estaban completadas y no había una ejecución activa.
- **Reglas removeparam:** `RuleOptions.parse` reconocía `removeparam` como opción no implementada, pero no la incluía en `hasUnsupportedOnly`. Una regla cuya única opción fuera `removeparam` podía convertirse en una regla de bloqueo ordinaria. Se añadió esa opción a la detección de opciones no soportadas y pruebas para `removeparam=utm_source` y `removeparam`.
- **Patrón explícito de scripts del Shield:** se restringió el patrón basado en rutas a solicitudes de terceros; las rutas de primera parte no deben bloquearse solo por llamarse `gtm.js`, `analytics.js`, etc.
- **Anuncios de YouTube:** el patrón de ruta `youtube.com/pagead`/`googlevideo.com/videoplayback` ahora solo se evalúa si el host real es `youtube.com` o un subdominio, o `googlevideo.com` o un subdominio. Se añadieron pruebas de regresión para URLs ajenas que contienen esas cadenas en la ruta.
- **Alcance y límites:** corrección estática con pruebas añadidas. La ejecución [Debug Test #580](https://github.com/cdg3888/Plexoh-F2/actions/runs/52415590745) terminó **SUCCESS** en la rama `Remejoras-Cambios`, commit `b409233e2113ec8beafbc89203c252f888d5cba7`; Lint/análisis estático, Robolectric, pruebas JVM y APK Debug aprobaron; Release quedó omitido. No se ejecutaron builds locales ni Release.
- **División de archivos grandes:** se mantiene como trabajo separado, sin refactor masivo en este lote. Plan de extracción incremental: primero inventariar límites funcionales y dependencias de archivos de más de 1.000 líneas; luego extraer clases/helpers puros de bajo acoplamiento conservando nombres públicos, inyección Hilt y paquetes; cada extracción debe ir acompañada de pruebas y una ejecución CI independiente. Priorizar `RealShieldFilterProvider.kt` (constantes/patrones y evaluación), `MediaDownloadWorker.kt` (construcción de notificaciones/estado de proceso solo tras mapear dependencias) y `CaptureQueueRepository.kt` (helpers puros de codificación/deduplicación), sin dividir composables de pantalla por simple conteo de líneas.


## Cierre de validación CI — Shield (28 de diciembre de 2026)

- **Estado confirmado:** la ejecución #580 terminó `SUCCESS` en `Remejoras-Cambios` para el commit `b409233e2113ec8beafbc89203c252f888d5cba7`.
- **Jobs:** Lint y análisis estático, Robolectric, pruebas unitarias JVM y compilación APK Debug completados correctamente; Release omitido conforme a las restricciones del proyecto.
- **Conclusión:** las correcciones de `removeparam` y de los patrones de detección del Shield quedan validadas por CI. La validación CI no sustituye pruebas físicas en el dispositivo.
- **Siguiente foco:** auditoría de `CaptureQueueRepository` con pruebas deterministas de deduplicación/concurrencia y estados, seguida de la revisión restante de `MediaDownloadWorker`. No afirmar un defecto de concurrencia hasta reproducirlo.


## Corrección dirigida — transiciones de estado de descargas (28 de diciembre de 2026)

- **Hallazgo confirmado por inspección:** las rutas de cancelación, timeout y reintento consultaban el estado actual y luego ejecutaban una actualización separada. Entre ambas operaciones, una descarga podía pasar a `COMPLETED`; la actualización posterior podía sobrescribir ese estado con `QUEUED` o `FAILED`.
- **Corrección aplicada:** se añadió `DownloadDao.updateStatusUnlessTerminal`, una actualización SQL atómica que no modifica filas ya `COMPLETED` ni `PAUSED`. Se utiliza en los caminos de reintento/cancelación y en la salida por timeout.
- **Archivos afectados:** `app/src/main/java/com/cdgapp/plexoh/data/local/Daos.kt`, `app/src/main/java/com/cdgapp/plexoh/data/worker/MediaDownloadWorker.kt`.
- **Validación pendiente:** CI de Debug (lint/análisis estático, pruebas JVM, Robolectric y APK Debug). No se ejecutó build local ni Release. Aún falta una prueba determinista de la carrera y una prueba de integración del DAO; no declarar cerrada esa cobertura hasta añadirla y verla pasar.
- **CaptureQueueRepository:** continúa pendiente una prueba determinista de deduplicación/concurrencia y verificación del estado tras cancelación. La inspección actual no basta para afirmar que el problema se reproduce.
- **Siguiente auditoría:** revisar el resto de las rutas de estado y la consistencia entre `enqueueDownload` y la actualización `QUEUED`; después continuar con la auditoría por límites de módulos antes de dividir archivos grandes.


## Corrección dirigida — proteger progreso y metadatos frente a estados terminales (29 de diciembre de 2026)

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `66ec11b001331e86c8d06d6820d7a173a68dde21`. La ejecución [Debug Test #582](https://github.com/cdg3888/Plexoh-F2/actions/runs/52424627224) estaba completada con `SUCCESS`; no había ejecuciones en cola ni activas al preparar este lote.
- **Hallazgo confirmado por inspección SQL:** `DownloadDao.updateProgress` escribía `status` incondicionalmente por ID. Un evento tardío del motor podía revertir una fila `COMPLETED` o `PAUSED`. El worker también persistía metadatos mediante `upsert(item.copy(...))`, reemplazando la fila entera con una instantánea tomada al inicio de `doWork`.
- **Cambio aplicado en este lote:** sustituir la escritura de progreso por `updateProgressUnlessTerminal`, SQL atómico que excluye `COMPLETED` y `PAUSED`; guardar metadatos con `updateMetadataUnlessTerminal`, que actualiza solo los campos de metadatos y no reemplaza el resto de la entidad; cambiar las rutas de error final y espera de Wi-Fi a `updateStatusUnlessTerminal` para evitar sobrescribir estados terminales.
- **Alcance:** cambios mínimos en `Daos.kt` y `MediaDownloadWorker.kt`. No se modifican NewPipe, yt-dlp, Sniffer, karaoke ni FFmpeg.
- **Validación:** commit de este lote sujeto a CI Debug Test (lint/análisis estático, JVM, Robolectric y APK Debug); no se ejecutó build local ni Release. La CI por sí sola no demuestra la carrera; queda pendiente añadir pruebas de DAO deterministas para progreso tardío, metadatos y estados `COMPLETED/PAUSED`.
- **Siguiente tarea después de CI:** añadir cobertura determinista con la infraestructura de Room/Robolectric existente; luego auditar y probar la deduplicación de análisis por ID en `CaptureQueueRepository`. No marcar estos riesgos como cerrados antes de las pruebas.

## Reconciliación de continuidad — CI #584 y próximos focos (29 de diciembre de 2026)

- **Rama:** `Remejoras-Cambios`.
- **HEAD validado:** `862d6cd5d44ab486e162a5f86a56e4db8ab418e7`, commit `test: cover terminal download state protections`.
- **CI Debug Test #584:** [ejecución 52436888055](https://github.com/cdg3888/Plexoh-F2/actions/runs/52436888055) terminó `SUCCESS`. Aprobados: `Pruebas Robolectric`, `Pruebas Unitarias (JVM)`, `Compilar APK Debug` (solo arm64-v8a) y `Lint y Analisis Estatico` (Android Lint, detekt, ktlint y Kover). `Compilar APK Release` quedó `skipped`, de acuerdo con las restricciones del proyecto.
- **Cobertura añadida:** `app/src/test/java/com/cdgapp/plexoh/data/local/DownloadDaoTerminalStateTest.kt`; prueba que progreso/metadatos/estado tardíos no alteran filas `COMPLETED` o `PAUSED`, y que una descarga no terminal acepta actualizaciones legítimas. La ejecución #584 valida esta prueba junto al resto de los jobs.
- **Reconciliación de estados históricos:** las entradas anteriores que dejaron la validación de las correcciones del Shield como pendiente quedan supersedidas por CI #580 `SUCCESS`. La protección de estados terminales y la corrección de transiciones quedan validadas por #582 y #583 `SUCCESS`; la cobertura determinista adicional de progreso/metadatos/estado terminal queda validada por #584 `SUCCESS`. Se conserva la historia de cada entrada, sin eliminar registros previos.
- **Riesgo aún abierto — `DownloadDao.markCompleted`:** la consulta actual actualiza por ID sin condicionar el estado previo. El worker puede validar/exportar el archivo y después invocar `markCompleted`; debe probarse si una pausa explícita puede ocurrir en ese intervalo y ser sobrescrita. No declarar defecto reproducido ni cambiar semántica hasta diseñar una prueba determinista que incluya el resultado del DAO y la respuesta del worker.
- **Riesgo aún abierto — `CaptureQueueRepository`:** `analysisSemaphore = Semaphore(2)` limita la concurrencia global, pero no deduplica explícitamente análisis activos por ID. Dos lanzamientos del mismo ID podrían competir; es hipótesis estática hasta reproducirla con extractor controlado. Diseñar prueba de doble lanzamiento, cancelación y retry; si se confirma, aplicar deduplicación por ID con limpieza garantizada y sin bloquear IDs diferentes.
- **Siguiente orden de trabajo:** (1) prueba determinista de deduplicación concurrente de `CaptureQueueRepository`; (2) prueba de carrera pausa/finalización para `markCompleted`; (3) revisar coherencia de transiciones de `QUEUED`, cancelación, timeout y retry; (4) inventariar archivos grandes y extraer helpers de bajo acoplamiento en cambios pequeños, con CI independiente por lote; (5) validación física en Samsung Galaxy A7 2018 / Android 10.
- **Restricciones vigentes:** solo rama `Remejoras-Cambios`; no tocar `main`; no build local ni Release; no commits mientras una ejecución CI esté activa; conservar Sniffer/NewPipe/yt-dlp y FFmpeg para herramientas generales; no usar FFmpeg para karaoke IA.
- **Porcentaje global de auditoría:** no actualizado porque aún no existe un inventario cuantificado y verificable de todos los componentes y criterios. No estimar porcentaje sin ese denominador.

## Corrección dirigida — deduplicación de análisis de captura por ID (29 de diciembre de 2026)

- **Base:** rama `Remejoras-Cambios`, HEAD previo `c3c36c00d2d3698eccdf3704159c3b5a28083223`; la CI #584 terminó `SUCCESS` y no había ejecuciones activas al iniciar este lote.
- **Hallazgo estático:** `analysisSemaphore = Semaphore(2)` limita trabajos simultáneos en general, pero no impide que varias llamadas a `launchLinkAnalysis` extraigan metadatos del mismo ID. La duplicación era un riesgo posible, no un fallo previamente reproducido.
- **Cambio mínimo:** introducir `AnalysisInFlightRegistry`, sincronizado por ID; `launchLinkAnalysis` reclama el ID antes de tomar el semáforo y lo libera en `finally`. Esto evita trabajos duplicados del mismo ID, mantiene paralelismo entre IDs distintos y libera la marca tras terminar o cancelar el trabajo una vez que entra al bloque de ejecución.
- **Pruebas nuevas:** `AnalysisInFlightRegistryTest` cubre rechazo de doble lanzamiento por ID, independencia entre IDs y reutilización tras liberar la marca. Esta prueba valida el registro; la integración real con extractor/DAO sigue requiriendo una prueba de repositorio controlada cuando la infraestructura de test permita sustituir esas dependencias.
- **Archivos del lote:** `app/src/main/java/com/cdgapp/plexoh/capture/CaptureQueueRepository.kt`, `app/src/main/java/com/cdgapp/plexoh/capture/AnalysisInFlightRegistry.kt`, `app/src/test/java/com/cdgapp/plexoh/capture/AnalysisInFlightRegistryTest.kt`.
- **Validación:** pendiente de CI Debug Test; no build local ni Release. No declarar el lote cerrado hasta revisar compilación, lint, JVM y Robolectric.
- **Siguiente foco:** carrera de `DownloadDao.markCompleted` frente a pausa concurrente; inspeccionar semántica del worker y añadir cobertura determinista antes de cambiar el SQL.



## Corrección de compilación — paquete de AnalysisInFlightRegistry (29 de diciembre de 2026)

- **Incidente verificado:** la ejecución [Debug Test #586](https://github.com/cdg3888/Plexoh-F2/actions/runs/52438282665) terminó en `failure` sobre HEAD `5c693434add896504a17caf373a3fcd8c58d3bf4`. El error fue `Unresolved reference: AnalysisInFlightRegistry` en `CaptureQueueRepository.kt` y se propagó a los jobs dependientes.
- **Causa raíz confirmada por inspección del archivo:** `AnalysisInFlightRegistry.kt` estaba ubicado en el directorio del paquete `com.cdgapp.plexoh.capture`, pero no declaraba `package com.cdgapp.plexoh.capture`. Se agrega la declaración explícita; no se cambia la lógica del registro ni el repositorio.
- **Validación previa:** las cinco ejecuciones más recientes consultadas estaban completadas; no había CI activa ni en cola al preparar este commit. HEAD fue comprobado antes de editar.
- **Validación posterior:** pendiente de la nueva CI Debug Test. No ejecutar build local ni Release y no dar por cerrada la deduplicación hasta que compilación, pruebas JVM, Robolectric y análisis estático terminen correctamente.
- **Siguiente trabajo tras CI verde:** investigar con prueba determinista la posible carrera entre pausa y `DownloadDao.markCompleted`; mantener intactas las funciones existentes y registrar la evidencia en este archivo maestro.


## Validación CI #587 y protección de finalización frente a pausa (29 de diciembre de 2026)

- **CI confirmada:** [Debug Test #587](https://github.com/cdg3888/Plexoh-F2/actions/runs/52439969514), commit `6a3a3d1e7987a99b1eebd9f6d2b9941a6e5a1670`, terminó `SUCCESS`. APK Debug, JVM, Robolectric y lint/análisis estático aprobaron; Release quedó `skipped`.
- **Paquete de CaptureQueue:** la declaración de paquete de `AnalysisInFlightRegistry.kt` queda validada en compilación. Las pruebas unitarias del registro pasan; la prueba de integración del repositorio con extractor controlado sigue pendiente.
- **Hallazgo de descarga:** `markCompleted` actualizaba por ID sin proteger estados terminales. Se cambia a una actualización SQL condicionada para no sobrescribir `PAUSED` ni reescribir una fila ya `COMPLETED`; devuelve número de filas afectadas.
- **Pruebas agregadas:** una prueba confirma que una finalización tardía no cambia una descarga pausada; otra confirma que una descarga no terminal sí puede completarse. Validación pendiente de CI tras este commit; no se ejecuta build local ni Release.
- **Siguientes pasos:** revisar el resultado de la nueva CI; luego completar prueba de integración de CaptureQueueRepository y auditar las transiciones de descarga restantes. La extracción de helpers de archivos grandes se hará en lotes pequeños, tras inventario de dependencias.
- **Restricciones:** únicamente `Remejoras-Cambios`; no commits mientras haya CI activa; no tocar `main`; no modificar funciones de Sniffer/NewPipe/yt-dlp ni usar FFmpeg para karaoke IA.


## Actualización de continuidad — CI #588 y siguientes tareas (29 de diciembre de 2026)

- **Rama y HEAD funcional:** `Remejoras-Cambios`, commit `1be84cd5a2cd0a1466d117a622ce4add097fbcfb` (`fix: preserve paused downloads on late completion`).
- **CI Debug Test #588:** [ejecución 52442286276](https://github.com/cdg3888/Plexoh-F2/actions/runs/52442286276) terminó `SUCCESS` para el HEAD anterior. Jobs confirmados: Lint y análisis estático, Compilar APK Debug, Pruebas Unitarias (JVM) y Pruebas Robolectric = `success`; Compilar APK Release = `skipped`. No se ejecutó build local ni Release.
- **Validación cerrada en CI:** la protección de `DownloadDao.markCompleted` frente a finalizaciones tardías quedó compilada y probada con `DownloadDaoTerminalStateTest`: una fila `PAUSED` no se modifica (0 filas afectadas) y una descarga no terminal puede pasar a `COMPLETED` (1 fila afectada). Esto valida el DAO y la suite CI, pero no sustituye la validación física en el dispositivo.
- **Historial reciente reconciliado:** #587 y #588 `SUCCESS`; #586 `FAILURE` por referencia no resuelta de `AnalysisInFlightRegistry`, corregida al declarar el paquete correcto y validada por #587; #585 fue cancelada. Se conserva el historial, no se borran entradas previas.
- **Estado de ejecución al actualizar:** la consulta de las 20 ejecuciones más recientes de la rama no muestra ejecuciones `queued` ni `in_progress`. Se puede registrar esta actualización documental; la escritura del maestro generará una nueva ejecución CI que deberá revisarse antes de cualquier otro commit.
- **Siguientes tareas, en orden:**
  1. Esperar y revisar la CI disparada por esta actualización del maestro; no hacer otro commit mientras esté activa o en cola.
  2. Añadir prueba de integración determinista de `CaptureQueueRepository` con extractor controlado: doble lanzamiento para el mismo ID, independencia entre IDs distintos, cancelación/limpieza y retry. El test actual de `AnalysisInFlightRegistry` no demuestra por sí solo la integración completa con repositorio, extractor y DAO.
  3. Auditar las transiciones restantes de descargas (`QUEUED`, cancelación, timeout, pausa, reintento y finalización), verificando actualizaciones atómicas y eventos tardíos; añadir pruebas específicas antes de declarar cada riesgo cerrado.
  4. Inventariar archivos grandes y dependencias antes de dividirlos. Extraer helpers puros y de bajo acoplamiento en lotes pequeños, con pruebas y CI por lote; no hacer refactor masivo.
  5. Continuar auditoría pendiente de WebView/seguridad de origen, miniaturas y HLS/redirecciones, condiciones de Debug Test y pruebas físicas en Samsung SM-A750G (Android 10), según el inventario previo.
- **Pendientes que siguen abiertos:** integración real de `CaptureQueueRepository`; pruebas físicas WebView popup/Blob y miniaturas AV1/VP9/audio; revisión restante de transiciones de descarga; inventario cuantificado de archivos grandes y componentes de auditoría. No atribuir un porcentaje global de auditoría sin inventario completo con denominador verificable.
- **Restricciones:** trabajar solo en `Remejoras-Cambios`; no modificar `main`, no crear ramas, no ejecutar build local ni Release, no hacer commits con CI activa; conservar Sniffer/NewPipe/yt-dlp y FFmpeg para herramientas generales; no usar FFmpeg para extracción IA de karaoke.


## Auditoría estática — cancelación y presupuesto de reintentos de CaptureQueue (29 de diciembre de 2026)

- **Base verificada antes de actualizar:** rama `Remejoras-Cambios`, HEAD `108307a90dcba09651477c3eca2cbfc9bc7122af`. La CI #589 ([run 52450214285](https://github.com/cdg3888/Plexoh-F2/actions/runs/52450214285)) terminó `SUCCESS`; la consulta posterior no mostró ejecuciones en cola ni activas.
- **Archivos revisados:** `app/src/main/java/com/cdgapp/plexoh/capture/CaptureQueueRepository.kt`, `AnalysisInFlightRegistry.kt`, `AnalysisInFlightRegistryTest.kt` y métodos relacionados de `CapturedLinkDao` en `Daos.kt`.
- **Hallazgo concreto de código:** `launchLinkAnalysis` incrementa `analysisAttempts[id]` antes de iniciar la extracción. Si la coroutine se cancela, el `catch (CancellationException)` propaga la cancelación, pero no revierte ni limpia ese contador. La ruta de éxito sí elimina el contador; la ruta de fallo de extracción lo conserva para limitar reintentos.
- **Impacto potencial:** cancelaciones de trabajo —por ejemplo, cierre/liberación del repositorio o cancelación del scope— pueden consumir el presupuesto de `MAX_ANALYSIS_ATTEMPTS = 3` aunque no hayan representado fallos reales del extractor. Tras varias cancelaciones, el siguiente análisis podría marcar el enlace como agotado sin tres fallos reales de extracción. El flujo exacto debe probarse antes de cambiar la semántica.
- **Estado:** hallazgo estático reproducible por lectura; todavía no hay prueba de integración del repositorio que demuestre el resultado persistido tras cancelar y volver a intentar. No se cambió código funcional en esta fase.
- **Siguiente acción técnica:** añadir una prueba determinista con extractor suspendible/controlado: iniciar análisis, cancelar mientras extrae, relanzar el análisis y comprobar que la cancelación no agota el presupuesto ni deja el registro en estado incorrecto; comprobar también que el registro in-flight se libera y que un fallo real sí consume un intento. Si la prueba confirma el problema, ajustar la limpieza del contador únicamente para cancelaciones y ejecutar CI Debug Test.
- **Otros riesgos de CaptureQueue aún abiertos:** la prueba actual de `AnalysisInFlightRegistry` cubre exclusión por ID, pero no la integración completa con repositorio/DAO; siguen pendientes cancelación y retry integrados. La actualización de estados `QUEUED` después de encolar descargas requiere revisión de resultados parciales y fallos de persistencia.
- **Siguientes pasos generales:** (1) prueba de integración de cancelación/retry; (2) deduplicación concurrente a nivel de repositorio; (3) auditoría de transiciones de descargas; (4) inventario de archivos grandes antes de extraer helpers; (5) pruebas físicas WebView/miniaturas/HLS en SM-A750G Android 10.
- **Restricciones:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, no builds locales ni Release; no commits funcionales mientras CI esté activa. Esta actualización documental disparará una nueva CI, que debe terminar antes de otro commit.


## Corrección dirigida — no consumir reintentos por cancelación de análisis (29 de diciembre de 2026)

- **Base comprobada:** rama `Remejoras-Cambios`, HEAD `45e678c1c2037576fa825102b4d08128a7506412`; las ejecuciones recientes estaban finalizadas y no había CI activa/en cola al preparar este cambio.
- **Hallazgo:** `launchLinkAnalysis` incrementaba `analysisAttempts[id]` antes de extraer metadatos y propagaba `CancellationException` sin restaurar ese intento. El contador podía conservar un intento que no correspondía a un fallo real.
- **Corrección mínima:** al capturar una cancelación, revertir solo el intento actual si sigue siendo el valor esperado; si era el primer intento, retirar la entrada. Se conservan intentos anteriores y se propaga la cancelación. La limpieza de `analysisInFlight` permanece en `finally`.
- **Pruebas añadidas:** reversión de un intento sin tocar otros IDs; eliminación del primer intento; protección frente a una reversión obsoleta que no coincide con el contador actual.
- **Archivos:** `CaptureQueueRepository.kt`, `CaptureAnalysisFailurePolicy.kt`, `CaptureAnalysisFailurePolicyTest.kt` y este archivo maestro.
- **Estado de validación:** corrección y pruebas escritas; todavía **no validadas por CI**. La CI nueva debe completar Debug APK, JVM, Robolectric y lint/análisis estático; Release queda fuera. No se ejecutan builds locales.
- **Siguiente auditoría:** revisar la consistencia de `enqueueSingleItem` y `enqueueSelectedForDownload` cuando el enqueue tiene éxito pero falla la persistencia de estado `QUEUED`; después continuar con transiciones de descarga y pruebas de integración de CaptureQueue.
- **Restricciones:** solo `Remejoras-Cambios`; no tocar `main`, no crear ramas, no commits mientras CI esté activa, preservar funciones existentes y no usar FFmpeg para karaoke IA.


## Auditoría de consistencia — encolado de capturas y descargas (29 de diciembre de 2026)

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `0ecceb971ffffccc85465b5e990d10b634eedba5`. Las últimas 10 ejecuciones consultadas estaban completadas; no había jobs `queued` ni `in_progress` antes de preparar esta actualización.
- **Archivos revisados:** `CaptureQueueRepository.kt`, `RoomLibraryRepository.kt` y el contrato `LibraryRepository.kt`.
- **Hallazgo 1 — confirmación asíncrona insuficiente:** `LibraryRepository.enqueueDownload()` devuelve `Unit`. La implementación `RoomLibraryRepository.enqueueDownload()` crea una entidad `QUEUED` y luego ejecuta `downloadDao.upsert(entity)` y `enqueueWork(id)` dentro de `repoScope.launch`. Por tanto, `CaptureQueueRepository.enqueueSingleItem()` y la rama de un solo elemento de `enqueueSelectedForDownload()` actualizan inmediatamente la captura de origen a `QUEUED` sin esperar a la persistencia. Una excepción en la coroutine no puede comunicarse al llamador mediante el contrato actual. Es un riesgo confirmado por el flujo estático; todavía no se ha reproducido con una prueba de fallo.
- **Hallazgo 2 — lotes con resultado agregado:** `enqueueBulkBatch()` normaliza y deduplica URLs, omite las ya completadas, persiste las nuevas entidades dentro de una transacción y solicita `enqueueWork` por elemento. `BulkEnqueueResult` informa cantidades, no la correspondencia URL → resultado. El caller solo marca todas las capturas `QUEUED` si `newQueuedCount == snapshot.size`; ante duplicados o aceptación parcial no puede identificar qué filas de origen actualizar.
- **Hallazgo 3 — semántica que debe distinguirse:** la transacción de Room confirma la escritura de las entidades, pero la llamada a WorkManager no demuestra por sí sola que el trabajo haya terminado de programarse correctamente. Una solución debe separar, como mínimo, persistencia confirmada, duplicado preexistente y fallo de persistencia; no debe presentar el mero retorno de una llamada asíncrona como garantía de descarga iniciada.
- **Decisión de diseño antes de cambiar el contrato:** no convertir de golpe `enqueueDownload()` en suspend ni cambiar todos sus llamadores sin inventariarlos. Primero añadir una vía suspendible y compatible para los flujos que requieren confirmación, implementar la persistencia de forma esperable en `RoomLibraryRepository`, definir cómo reportar fallos de programación de WorkManager y revisar los consumidores existentes para no romper pantallas ajenas a CaptureQueue. Para lotes, ampliar el resultado con estados por URL o un identificador estable por elemento, conservando compatibilidad cuando sea viable.
- **Pruebas necesarias antes del cambio funcional:** (1) fallo de `upsert` no marca la captura como `QUEUED`; (2) éxito de persistencia actualiza solo la captura correspondiente; (3) lote mixto con duplicados no pierde ni marca incorrectamente filas; (4) fallo al programar WorkManager queda representado de forma coherente; (5) excepción y cancelación no dejan estados de origen falsamente confirmados.
- **Estado:** auditoría estática completada para el contrato y los dos caminos de encolado. No se ha modificado aún el código funcional porque falta completar el inventario de consumidores y establecer una prueba determinista de error. No declarar el riesgo resuelto.
- **CI de referencia:** Debug Test #591 ([run 52460369724](https://github.com/cdg3888/Plexoh-F2/actions/runs/52460369724), commit `0ecceb971ffffccc85465b5e990d10b634eedba5`) terminó `cancelled` también en el segundo intento. En el intento previo, APK Debug y JVM pasaron, mientras Robolectric y análisis estático quedaron cancelados; no existe aprobación global de esa CI. La actualización del maestro generará una nueva ejecución que debe completarse antes de otro commit.
- **Siguiente tarea:** inventariar los llamadores de `enqueueDownload()` y las implementaciones/mocks de `LibraryRepository`; luego implementar la vía de encolado confirmado con pruebas en un lote pequeño. Tras CI, continuar la auditoría de transiciones de descarga y la integración de `CaptureQueueRepository`.
- **Restricciones:** solo `Remejoras-Cambios`; no crear ramas ni tocar `main`; no build local ni Release; no commits mientras CI esté activa o en cola; preservar Sniffer/NewPipe/yt-dlp y FFmpeg para herramientas generales, sin usar FFmpeg para karaoke IA.


## Continuación — inventario de consumidores y cobertura de pruebas del encolado (29 de diciembre de 2026)

- **CI confirmada:** Debug Test #592, ejecución [52524273079](https://github.com/cdg3888/Plexoh-F2/actions/runs/52524273079), sobre HEAD `6aace2217eaab347046cdb37d25ac96813028fc1`, terminó `success`. Pasaron JVM, Robolectric, APK Debug Test solo `arm64-v8a` y lint/detekt/ktlint/kover. Release se omitió. Esta ejecución valida el estado actual previo a la corrección funcional del encolado; no prueba que el riesgo descrito abajo esté resuelto.
- **Contrato comprobado:** `app/src/main/java/com/cdgapp/plexoh/domain/contracts/LibraryRepository.kt`; `enqueueDownload()` sigue devolviendo `Unit`, no es suspendible.
- **Implementación comprobada:** `app/src/main/java/com/cdgapp/plexoh/data/repository/RoomLibraryRepository.kt`; `enqueueDownload()` persiste y solicita WorkManager desde `repoScope.launch`. `enqueueWork()` llama `workManager.enqueueUniqueWork(...)` sin esperar el resultado de la operación. Por tanto, una nueva API suspendible puede confirmar la persistencia Room, pero no debe describir la llamada a WorkManager como confirmación definitiva de que el trabajo quedó ejecutándose.
- **Consumidores identificados:** `CaptureQueueRepository.kt`, `ShareDownloadActivity.kt`, `BrowserViewModel.kt`, `HomeViewModel.kt`, `LibraryViewModel.kt`, `ShortsViewModel.kt` y `SnifferViewModel.kt`; el flujo por lotes lo consume `BulkDownloadViewModel.kt`. El fake común está en `app/src/test/java/com/cdgapp/plexoh/testutil/TestFakes.kt`. No cambiar la firma existente sin revisar cada contexto de llamada.
- **Brecha de pruebas:** en el árbol actual no aparecen pruebas dedicadas de `CaptureQueueRepository` ni pruebas específicas de integración para la confirmación de persistencia/WorkManager. Hay pruebas de políticas de análisis, pero no cubren el estado falso `QUEUED` en estos caminos.
- **Decisión para el siguiente cambio:** añadir una API suspendible compatible para el flujo de captura que espere a la persistencia y propague fallos; mantener `enqueueDownload()` sin cambios para los consumidores existentes. No marcar la captura de origen `QUEUED` si la persistencia falla. Para WorkManager, reportar explícitamente el límite de confirmación de su API y no confundir encolado solicitado con ejecución iniciada. Diseñar pruebas con dependencias inyectables/fakes deterministas antes de extender el cambio a los lotes.
- **Estado:** inventario inicial de consumidores completado y falta de cobertura identificada. No se ha aplicado aún el cambio funcional ni se declara resuelto el riesgo.
- **Siguiente paso:** implementar el método suspendible compatible y pruebas de éxito/fallo en un lote pequeño; actualizar este maestro y dejar que Debug Test valide el commit. No hacer otro commit hasta que la nueva CI termine.


## Corrección funcional — persistencia confirmada en la cola de capturas (29 de diciembre de 2026)

- **Base comprobada:** rama `Remejoras-Cambios`, HEAD previo `f39139db2768b26b43d4c4594f0f0f9a36f7a1a1`; CI #593 terminó `SUCCESS` y no había ejecuciones posteriores en cola/activas al iniciar el cambio.
- **Riesgo corregido:** los flujos de un único elemento en `CaptureQueueRepository` marcaban la captura como `QUEUED` inmediatamente después de invocar una API que persistía de forma asíncrona y devolvía `Unit`. Un fallo de Room no podía llegar al llamador.
- **Cambio:** se añade `LibraryRepository.enqueueDownloadPersisted(...): Result<Unit>` como API suspendible compatible. La implementación Room espera a `downloadDao.upsert` y devuelve fallo si la persistencia falla; el contrato anterior `enqueueDownload()` se conserva para los consumidores existentes y ahora delega en la nueva vía desde su scope de fondo.
- **WorkManager:** el éxito de la nueva API significa que la fila quedó persistida, no que el worker haya comenzado. La solicitud de WorkManager se intenta después de persistir; si esa solicitud lanza una excepción, la fila se conserva y se registra para recuperación posterior. No se afirma ejecución iniciada.
- **Capturas:** `enqueueSingleItem` y el caso unitario de `enqueueSelectedForDownload` solo cambian el estado de origen a `QUEUED` si la nueva API devuelve éxito. Ante fallo de persistencia, conservan el estado anterior y devuelven `false`/cero.
- **Compatibilidad de pruebas:** `FakeLibraryRepository` implementa la API suspendible y registra la llamada, sin cambiar la API existente.
- **Pruebas/limitaciones:** no se ejecutó build local. La cobertura automatizada de integración para forzar fallo real de Room y comprobar el estado de origen sigue pendiente; esta implementación debe validarse con CI Debug Test antes de darla por cerrada.
- **Siguiente paso:** comprobar compilación, pruebas JVM, Robolectric y lint/análisis estático en la nueva CI. Si está verde, añadir una prueba de integración controlada de fallo de persistencia y continuar la revisión de lotes con duplicados y transiciones restantes.
- **Restricciones:** solo esta rama; no modificar `main`, no crear ramas, no ejecutar Release ni builds locales, no hacer commits mientras CI esté activa.


## Corrección de duración del job JVM/Kover tras CI #597 (29 de diciembre de 2026)

- **Base:** rama `Remejoras-Cambios`, HEAD previo `ec9b056b049fffeb03c04849925aa39c92ed1054`. La CI [#597](https://github.com/cdg3888/Plexoh-F2/actions/runs/52626612067) terminó cancelada; los jobs Robolectric, análisis estático y APK Debug fueron correctos, pero el paso JVM/Kover fue cancelado cerca de los 30 minutos. El log termina con `The operation was canceled`; no se atribuye con certeza a timeout o concurrencia.
- **Corrección del workflow:** se amplía el límite del job JVM de 30 a 40 minutos para acomodar suites y reportes Kover en un runner con caché Gradle fría.
- **Reducción de trabajo redundante:** se elimina la invocación inicial `./gradlew tasks --all` usada solo para descubrir Kover. CI #596 ya confirmó que existen `:app:koverXmlReportMobileDebug` y `:app:koverXmlReportTvDebug`; se invocan explícitamente junto con las tres suites JVM, en una sola llamada Gradle y con `--max-workers=1`.
- **Lo que no se afirma todavía:** el cambio requiere CI nueva. No se ejecutó build local ni Release. No se modificó la política de concurrencia porque la #597 no demuestra que otra ejecución la cancelara.
- **Siguiente tarea funcional:** continuar la auditoría de `YoutubeDLMediaEngine.executeCancellableMetadataCommand` con extracción mínima y pruebas directas de salida, fallo, cancelación y limpieza; preservar la semántica existente y no usar FFmpeg para karaoke.
- **Restricciones:** solo esta rama; mantener el archivo maestro como registro de evidencia; no declarar validado hasta que la nueva CI termine.


## Seguimiento de CI #600 — suite JVM cancelada por límite de tiempo (30 de diciembre de 2026)

- **Rama/commit comprobados:** `Remejoras-Cambios`, commit `1a225c4c9d66b403dcedd354fb17136c833ed7e3` (`fix: reset capture analysis state after cancellation`).
- **Evidencia CI:** [Debug Test #600](https://github.com/cdg3888/Plexoh-F2/actions/runs/52650076752) terminó `cancelled`. El job `Pruebas Unitarias (JVM)` comenzó a las 00:55:46 UTC y fue cancelado a las 01:36:11 UTC; su configuración tenía `timeout-minutes: 40`. El paso conjunto de pruebas + Kover fue cancelado, mientras que los pasos `if: always()` sí publicaron reportes.
- **Resultados parciales:** los XML recuperados incluyen 213 pruebas, con 0 fallos, 0 errores y 0 omitidas; la prueba nueva `CapturedLinkDaoAnalysisStatusTest` figura con 2 pruebas correctas. Estos resultados solo cubren las pruebas que llegaron a generar XML y **no** demuestran que toda la suite JVM/TV o ambos reportes Kover finalizaran.
- **Otros jobs #600:** APK Debug Test arm64-v8a, Lint/Detekt/ktlint y Robolectric terminaron `success`; Release quedó `skipped`.
- **Corrección de CI aplicada:** se amplía el límite del job JVM de 40 a 60 minutos. Se conserva una única invocación Gradle para las suites y Kover, `--continue`, `--max-workers=1` y el carácter bloqueante de los fallos. No se dividen jobs ni se duplican compilaciones en esta corrección mínima.
- **Validación pendiente:** confirmar en una ejecución nueva que terminan las suites JVM (incluida TV) y Kover; comprobar el test de cancelación del análisis de capturas. No se declara validado el commit anterior por la ejecución cancelada. No se hicieron builds locales ni Release.
- **Siguiente paso después de esta CI:** si la suite sigue excediendo 60 minutos, revisar marcas temporales y tareas exactas de Gradle antes de decidir una separación de tareas; no ocultar fallos ni hacer tests opcionales.


## Diagnóstico de CI #601 — ejecución JVM detenida en pruebas Android TV (30 de diciembre de 2026)

- **Rama/commit comprobados:** `Remejoras-Cambios`, commit `9c71335795b5a92d54d8aa33c2bb669e01c43b6e` (`ci: allow more time for JVM tests and record cancelled run`). No se detectaron ejecuciones posteriores activas o en cola al preparar este registro.
- **Evidencia:** [Debug Test #601](https://github.com/cdg3888/Plexoh-F2/actions/runs/52656381115) terminó `cancelled`. El paso Gradle conjunto se canceló cerca de las 02:40:17 UTC, al llegar al límite de 60 minutos.
- **Tarea identificada:** el log indica que `:app:testTvDebugUnitTest` comenzó a las 01:47:38 UTC y no produjo una finalización antes de la cancelación. El comando de CI no usaba `--info`, así que el registro disponible no identifica el método de prueba concreto ni permite distinguir entre una prueba bloqueada y una prueba extremadamente lenta. No se atribuye todavía a una prueba específica.
- **Resultados de los otros jobs:** Robolectric, Lint/Detekt/ktlint y APK Debug Test arm64-v8a terminaron `success`; Release quedó `skipped`. Los XML parciales incluyen resultados Mobile sin fallos en los informes generados, pero no hay XML de TV y no se generó cobertura Kover; por ello la suite JVM completa continúa sin validar.
- **Acción diagnóstica mínima:** se añade `--info` al comando de pruebas JVM para que la próxima ejecución registre más detalle de las tareas y eventos de pruebas. No se cambia el límite de tiempo, no se hacen tests opcionales ni se ocultan fallos.
- **Siguiente decisión:** inspeccionar el log de la nueva ejecución para identificar la prueba concreta. Solo entonces separar o corregir la prueba/tarea que se confirme como causa. No se ejecutaron builds locales ni Release.
- **Restricciones:** mantener exclusivamente `Remejoras-Cambios`, no crear ramas, no hacer commits mientras CI esté activa/en cola, preservar funciones existentes y no usar FFmpeg para separación vocal de karaoke.

## Resultado de CI #602 — diagnóstico JVM/TV y reportes completos (30 de diciembre de 2026)

- **Rama/commit:** `Remejoras-Cambios`, commit `cbd9201d01aa432730e57114d27bc020bc5bca8e` (`ci: add JVM test diagnostics and record TV timeout`).
- **Resultado global:** [Debug Test #602](https://github.com/cdg3888/Plexoh-F2/actions/runs/52672079861) terminó `success`. Jobs confirmados: Pruebas Unitarias (JVM) `success`, Lint/Detekt/ktlint `success`, APK Debug arm64-v8a `success`, Robolectric `success`; Release `skipped` según la configuración.
- **Hallazgo del diagnóstico:** con `--info`, la tarea `:app:testTvDebugUnitTest` terminó correctamente. Gradle registró `BUILD SUCCESSFUL in 5m 41s` para el comando conjunto JVM/Kover; el XML y HTML de TV se generaron. Esto contradice la hipótesis de que la tarea TV quede siempre bloqueada, pero no permite determinar por sí solo qué causó el comportamiento de #601.
- **Artefactos disponibles:** [reportes unitarios](https://github.com/cdg3888/Plexoh-F2/actions/runs/52672079861/artifacts/18207682895), [cobertura Kover](https://github.com/cdg3888/Plexoh-F2/actions/runs/52672079861/artifacts/18209175194), [reporte Lint](https://github.com/cdg3888/Plexoh-F2/actions/runs/52672079861/artifacts/18209135326), [reportes Robolectric](https://github.com/cdg3888/Plexoh-F2/actions/runs/52672079861/artifacts/18207999112), [APK Debug arm64-v8a](https://github.com/cdg3888/Plexoh-F2/actions/runs/52672079861/artifacts/18208238732). Los artefactos están publicados; el total exacto de pruebas y el porcentaje de cobertura no se copian en este registro porque no se han extraído y verificado sus resúmenes numéricos.
- **Conclusión:** el cambio de diagnóstico queda validado por CI #602. No se aumenta de nuevo el timeout ni se hacen pruebas opcionales. No se ejecutó build local ni Release.
- **Siguiente tarea funcional:** retomar el riesgo pendiente de confirmación de encolado en lotes y transiciones de CaptureQueue: revisar el contrato de `enqueueBulkBatch`, la correspondencia URL→resultado y los estados de origen cuando hay duplicados o aceptación parcial; diseñar pruebas deterministas antes de cambiar comportamiento. Mantener la compatibilidad del método `enqueueDownload()` y no afirmar que WorkManager ya ejecuta el trabajo solo porque se persistió la fila.
- **Restricciones:** exclusivamente `Remejoras-Cambios`; no crear ramas ni tocar `main`; no commits mientras CI esté activa/en cola; no build local ni Release; preservar módulos existentes y no usar FFmpeg para separación vocal de karaoke.


## Eliminación de la variante Android TV — cambios aprobados (30 de diciembre de 2026)

- **Autorización:** se recibió aprobación explícita para retirar la variante de aplicación Android TV y los recursos/código exclusivos que ya no se necesiten, conservando la aplicación móvil y las funciones de transmisión a Chromecast/Smart TV mediante Cast/DLNA.
- **Base comprobada antes del cambio:** rama `Remejoras-Cambios`, HEAD `69e32e3ae6eb3a69b4423b675e90248fdcf28f1c`; Debug Test #603 [terminó correctamente](https://github.com/cdg3888/Plexoh-F2/actions/runs/52673520023). Se verificó que no había ejecuciones de Actions en cola o activas antes de preparar el cambio.
- **Cambios del lote:** retirar el flavor `tv` de `app/build.gradle.kts`; limitar la tarea agregada `testDebugUnitTest`, Kover, Lint, Robolectric y compilación Debug a móvil; adaptar los cinco workflows de CI/build/release a tareas móviles; hacer que el workflow Debug manual genere solo el APK móvil `arm64-v8a`; retirar `app/src/tv/AndroidManifest.xml` y `app/src/tv/res/drawable/tv_banner.xml`; actualizar README y este registro.
- **Compatibilidad preservada intencionalmente:** no borrar `TvAndAdaptiveSupport.kt`, porque sus funciones de foco/adaptación se utilizan en pantallas móviles; conservar Chromecast, DLNA, reproductores, Sniffer, NewPipe, yt-dlp, FFmpeg para herramientas generales y karaoke IA sin FFmpeg.
- **Limitación importante:** el éxito de CI #603 corresponde al estado anterior y no valida esta eliminación. No se ejecutó build local ni Release. La validación de este lote queda pendiente de la nueva CI Debug tras el commit.
- **Siguiente paso:** revisar la CI Debug del commit resultante (pruebas JVM móviles, Robolectric, APK Debug móvil arm64-v8a, Lint/Detekt/ktlint/Kover); si falla, corregir únicamente el error reproducible con cambios mínimos y volver a validar.
- **Restricciones:** únicamente `Remejoras-Cambios`; no tocar `main`, no crear ramas, no compilar localmente ni ejecutar Release y no hacer commits mientras Actions esté activa/en cola.


## Corrección posterior a CI #604 — configuración Gradle

- **Resultado observado:** CI #604 [falló](https://github.com/cdg3888/Plexoh-F2/actions/runs/52779691491) en JVM, Robolectric, Lint/análisis estático y APK Debug. Los registros de los cuatro trabajos muestran la misma causa: `Cannot add task 'testDebugUnitTest' as a task with that name already exists`.
- **Causa raíz:** después de retirar los flavors, Android Gradle Plugin ya registra la tarea estándar `testDebugUnitTest`; el registro manual en `app/build.gradle.kts` duplica su nombre y bloquea la configuración de `:app`.
- **Corrección mínima preparada:** eliminar únicamente el bloque personalizado `tasks.register("testDebugUnitTest")`. Se conservan las tareas de pruebas móviles y la configuración de Kover. No se cambia código funcional de la aplicación.
- **Validación pendiente:** nueva CI Debug sobre el commit correctivo. No se ejecuta build local ni Release. No crear commits mientras Actions esté activa o en cola.


## Diagnóstico y corrección de CI #605 — tareas obsoletas tras retirar Android TV (30 de diciembre de 2026)

- **Estado comprobado antes de corregir:** rama `Remejoras-Cambios`, HEAD `5ebf8ce0147387a0d14eba44c0b7c7f2c5dce15a`. Las diez ejecuciones más recientes de Actions consultadas estaban terminadas; no había ejecuciones activas/en cola en esa consulta.
- **Evidencia:** [Debug Test #605](https://github.com/cdg3888/Plexoh-F2/actions/runs/52783693244) terminó `failure` antes de ejecutar las pruebas y la compilación: los workflows llamaban tareas con flavor inexistente (`testMobileDebugUnitTest`, `lintMobileDebug`, `assembleMobileDebug`). También quedaban referencias antiguas en Kover y rutas de artefactos APK/Lint.
- **Corrección aplicada en este commit:** adaptar los cinco workflows a las tareas sin flavor (`testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`, `koverXmlReportDebug`) y rutas actuales de salida; mantener `-PdebugTestArm64Only=true` para el APK Debug de validación. En `app/build.gradle.kts`, alinear la lista de exclusión de instrumentación Kover con `testDebugUnitTest` y `testReleaseUnitTest`.
- **Alcance:** configuración de CI y reportes; no se cambió lógica funcional móvil. Se mantienen las tareas Release solo como configuración existente; no se ejecuta Release. No se compila localmente.
- **Validación pendiente:** la nueva ejecución Debug debe confirmar que se resuelven las tareas y que pasan pruebas JVM, Robolectric, Lint/Detekt/ktlint/Kover y APK Debug arm64-v8a. No declarar el lote validado hasta que finalice.
- **Restricciones:** solo `Remejoras-Cambios`; no crear ramas ni modificar `main`; no commits mientras Actions esté activa/en cola; preservar funciones móviles y no usar FFmpeg para karaoke IA.


## Correcciones tras CI #606 — compilación móvil y manifiesto de Karaoke (30 de diciembre de 2026)

- **Evidencia:** [Debug Test #606](https://github.com/cdg3888/Plexoh-F2/actions/runs/52787701899) terminó `failure`. La compilación reportó `Unresolved reference: FLAVOR` en `GitHubAppUpdateManager.kt`; Android Lint reportó que falta el tipo `dataSync` del servicio en primer plano al analizar `KaraokeStudioWorker.kt`.
- **Corrección Kotlin:** quitar la dependencia de `BuildConfig.FLAVOR`, porque la app ya no define flavors. La selección de APK sigue validando ABI y host/URL; al quedar solo la app móvil, no se filtra por nombre de flavor.
- **Corrección de manifiesto:** añadir el manifiesto de `:karaoke-studio` con la declaración de `SystemForegroundService` como `dataSync` y `tools:node="merge"`, coherente con la declaración que ya existe en el manifiesto de la app. No se cambia el comportamiento del worker ni se relajan sus comprobaciones.
- **Limpieza del workflow:** evitar procesar dos veces el mismo XML de Lint, actualizar el texto del resumen para la variante Debug y corregir la ruta de diagnóstico de APK para buscar dentro de `app/build/outputs/apk`.
- **Alcance:** solo actualización móvil, manifiesto del módulo Karaoke, workflow Debug y este registro. Se preservan las funciones móviles existentes, Cast/DLNA y la separación vocal por IA sin FFmpeg.
- **Validación:** antes del cambio se comprobó que no había ejecuciones activas/en cola y que la rama seguía en `1a0a90f3c227d34c81f6510bfcd6e20cc51e370a`. No se compila localmente ni se ejecuta Release. El cambio requiere CI Debug posterior; no se considerará validado hasta que todos los jobs requeridos terminen correctamente.
- **Siguiente paso:** revisar el resultado de la nueva CI; si aparece otro error, corregir solo la causa demostrada y actualizar este registro.


## Correcciones tras CI #607 — pruebas móviles y selección segura de APK (30 de diciembre de 2026)

- **Evidencia:** [Debug Test #607](https://github.com/cdg3888/Plexoh-F2/actions/runs/52828014610) terminó `failure` sobre `43df6c671f22c20b492171d2172c24077d551923`. La APK Debug arm64-v8a y Lint/Detekt/ktlint pasaron; JVM y Robolectric fallaron.
- **Causa 1 — prueba de actualizador:** `ConcurrencyAndUpdaterTest.kt` aún consultaba `BuildConfig.FLAVOR`, eliminado al retirar los flavors. La prueba ahora asume la variante móvil única y conserva el caso de rechazo de assets TV.
- **Causa 2 — selector de APK:** al dejar el filtro de flavor vacío, un asset TV con el ABI correcto podría ser elegido si la Release contiene ambos tipos. Se añade rechazo explícito de nombres de asset TV, manteniendo la validación ABI, URL/host, tamaño y SHA-256.
- **Causa 3 — tarea Robolectric equivocada:** `KaraokeUiResumptionTest.kt` existe en `app/src/test/java/com/cdgapp/plexoh/karaoke/`, pero el workflow ejecutaba el filtro sin especificar módulo, lo que también lanzaba `:karaoke-studio:testDebugUnitTest` y fallaba con “No tests found”. La tarea queda explícitamente como `:app:testDebugUnitTest`, conservando el filtro de clase.
- **Impacto:** cambios limitados al selector del actualizador, su prueba, la tarea Robolectric y este registro. No se elimina ni se omite ninguna prueba; no se cambia el manifiesto ni la configuración de Release. Se preservan las funciones móviles.
- **Validación previa al commit:** se verificó que no había ejecuciones `in_progress` ni `queued` en `Remejoras-Cambios` y que el HEAD seguía en `43df6c671f22c20b492171d2172c24077d551923`.
- **Validación pendiente:** el cambio requiere nueva CI Debug. No se ejecutó build local ni Release; no declarar corregido definitivamente hasta revisar todos los jobs.


## Correcciones dirigidas: límites y timeout de miniaturas FFmpeg (30 de diciembre de 2026)

- **Rama:** `Remejoras-Cambios`; base auditada `72bcd22f69aa1c6e7bd8e71bb661a88d882f1ab3`. CI #610 (`52870991727`) terminó `success`; no había ejecuciones `queued`, `waiting`, `pending` ni `in_progress` al comenzar este lote.
- **Riesgo corregido:** la copia de URIs `content://` para extraer miniaturas podía crecer sin límite y usaba un nombre temporal compartido. Ahora usa un temporal único y copia hasta 2 GiB como máximo; si el origen excede el límite, se descarta la operación y se elimina el temporal.
- **Riesgo corregido:** FFmpeg podía bloquear el reescaneo al leer toda su salida antes de esperar el proceso. Ahora stdout/stderr se redirigen a un archivo temporal, se reduce el nivel de log a errores y cada intento tiene timeout de 30 segundos; al expirar se termina el proceso y se limpia el log. La extracción conserva los dos intentos existentes y no cambia el uso de FFmpeg en otras herramientas.
- **Pruebas añadidas:** la copia acotada rechaza una entrada que supera el límite sin escribir bytes por encima de él y acepta una entrada que cabe exactamente en el límite.
- **Archivos previstos en este lote:** `app/src/main/java/com/cdgapp/plexoh/data/worker/VideoThumbnailExtractor.kt`, `app/src/test/java/com/cdgapp/plexoh/data/worker/VideoThumbnailExtractorTest.kt` y este archivo maestro.
- **Validación pendiente:** el código se debe validar en CI Debug tras el commit. No se ejecutan compilaciones locales ni Release. Esto no cierra todavía la auditoría completa de miniaturas: faltan pruebas del timeout real del proceso, extracción FFmpeg fallida y limpieza concurrente, además de la regresión de reescaneo Room para rutas antiguas y VP9/AV1.
- **Siguiente bloque pendiente:** pruebas de recuperación de miniaturas en Room, promoción/restauración del APK del actualizador, coherencia de reintentos de la cola de capturas y pruebas directas del método de metadatos yt-dlp. Revisar de nuevo Actions y HEAD antes de cualquier siguiente commit.

## Resultado de CI #608 y auditoría de encolado de Capture Queue (30 de diciembre de 2026)

- **Rama/HEAD inspeccionado:** `Remejoras-Cambios`, commit `273b531e28ab29ff67691c4b21beee76a11d274b` (`fix: repair mobile updater tests and Robolectric task`).
- **CI #608:** [Debug Test #608](https://github.com/cdg3888/Plexoh-F2/actions/runs/52831130288) terminó `success` para ese HEAD. Jobs JVM, Robolectric, Lint/Detekt/ktlint/Kover y APK Debug arm64-v8a aprobaron; Release quedó `skipped`. Esto valida las correcciones del lote #607 en CI, no las pruebas físicas del dispositivo.
- **Auditoría de `CaptureQueueRepository.enqueueSelectedForDownload`:** el método toma un snapshot por ID, usa `enqueueDownloadPersisted` para un elemento y marca la fila `QUEUED` solo si el resultado confirma persistencia; para varios elementos llama `LibraryRepository.enqueueBulkBatch` y solo cambia todas las filas de origen cuando `newQueuedCount == snapshot.size`. Un resultado parcial deja visibles las filas de captura, evitando afirmar que se encolaron todas.
- **Contrato revisado en `RoomLibraryRepository.enqueueBulkBatch`:** normaliza URLs, quita duplicados por clave canónica/normalización, excluye URLs que ya están en descargas existentes o en cola, persiste el lote y las filas de descarga dentro de una transacción y devuelve un conteo, no la lista exacta de URLs aceptadas. Los títulos y miniaturas se buscan por URL normalizada. No se encontró evidencia suficiente para afirmar un fallo reproducible en la ruta actual.
- **Cobertura encontrada:** `AnalysisInFlightRegistryTest` prueba que el análisis se deduplica por ID y que IDs diferentes pueden avanzar en paralelo. No se encontró una prueba de repositorio específica que cubra la correspondencia de URLs/títulos/miniaturas, duplicados canónicos heredados y resultados parciales del encolado por lote.
- **Decisión:** no cambiar lógica de producción por una hipótesis. El contrato de conteo limita la atribución de aceptación parcial por URL, y `enqueueWork` se solicita dentro del bloque transaccional; antes de alterar este diseño se necesitan pruebas deterministas del repositorio que distingan persistencia de filas, deduplicación y programación de WorkManager.
- **Siguiente tarea:** añadir cobertura aislada y determinista para `enqueueBulkBatch` y la transición de estado de las filas de captura, con URLs equivalentes canónicas, elementos ya en cola/completados y persistencia completa frente a fallo. Si las pruebas muestran una inconsistencia, corregirla mínimamente. No repetir las suites que CI #608 ya validó, salvo que la nueva prueba las requiera.
- **Cambios funcionales en esta auditoría:** ninguno. No se ejecutaron builds locales ni Release. Se preservan Sniffer, NewPipe, yt-dlp, FFmpeg general, Media3, Cast/DLNA y karaoke IA sin fallback FFmpeg.
- **Validación de esta actualización documental:** el cambio del maestro requiere la nueva CI Debug; no se considerará validado hasta comprobar el resultado de esa ejecución.
- **Restricciones:** exclusivamente `Remejoras-Cambios`; no modificar `main`, no crear ramas, no duplicar workflows y no hacer commits mientras haya cualquier ejecución queued/waiting/pending/in_progress.


## Corrección de compatibilidad API 24 en la captura de logs FFmpeg (30 de diciembre de 2026)

- **Incidencia CI #611:** [Debug Test #611](https://github.com/cdg3888/Plexoh-F2/actions/runs/52874601024) falló en `:app:lintDebug` con 6 errores y 100 advertencias. El primer error reportado fue `NewApi` en `VideoThumbnailExtractor.kt:476`: `ProcessBuilder.redirectOutput(File)` requiere API 26 y la app admite API 24.
- **Corrección aplicada:** se elimina `redirectOutput(File)`; stdout/stderr combinados se drenan en un hilo lector hacia un archivo temporal, mientras el proceso conserva el timeout de 30 segundos y la terminación forzada si no responde. Se espera al lector como máximo 2 segundos para que la limpieza no bloquee indefinidamente.
- **Compatibilidad:** no se eleva minSdk y no se altera la política de FFmpeg de otras herramientas.
- **Archivos modificados:** `app/src/main/java/com/cdgapp/plexoh/data/worker/VideoThumbnailExtractor.kt` y este archivo maestro.
- **Validación pendiente:** CI #611 no valida esta corrección porque corresponde al commit anterior. Se necesita una nueva ejecución Debug para confirmar que Lint ya no informa este error y revelar los otros errores existentes. No se ejecuta build local ni Release.


## Segunda corrección de compatibilidad API 24 en FFmpeg (30 de diciembre de 2026)

- **Resultado CI #612:** [Debug Test #612](https://github.com/cdg3888/Plexoh-F2/actions/runs/52876497372) terminó con fallo en Android Lint: 5 errores y 100 advertencias. Las pruebas JVM, Robolectric y la compilación APK Debug móvil `arm64-v8a` finalizaron correctamente; Release quedó omitido.
- **Causa confirmada:** la primera corrección quitó `ProcessBuilder.redirectOutput(File)`, pero dejó llamadas a `Process.waitFor(timeout, unit)` y `Process.destroyForcibly()`, también incompatibles con API 24.
- **Corrección aplicada en esta revisión:** se sustituye la espera temporizada por sondeo de `Process.exitValue()` con plazo monotónico y pausas cortas; el timeout sigue limitado a 30 segundos y la espera de terminación a 2 segundos. En API 24 se usa `destroy()` sin una espera ilimitada ni llamadas a API 26.
- **Límites conocidos:** `Process.destroy()` es la opción pública disponible para este nivel de API; si el proceso nativo no termina, el código evita bloquear indefinidamente y la extracción se declara fallida. Se conserva el drenaje de stdout/stderr y la validación JPEG.
- **Archivos:** `app/src/main/java/com/cdgapp/plexoh/data/worker/VideoThumbnailExtractor.kt` y este maestro.
- **Validación pendiente:** requiere nueva CI Debug; no se ejecutó build local ni Release. Antes del commit se comprobó que no había ejecuciones Actions activas o en cola.


## Correcciones de límites de descargas y redirecciones WebView (30 de diciembre de 2026)

- **Rama/base:** `Remejoras-Cambios`, base `524358d13c77f176d18ac3a3b15ee80f60329b02`. Antes del cambio se comprobó que las diez ejecuciones más recientes estaban terminadas; no había ejecuciones activas o en cola.
- **Descargas `data:` y `blob:`:** se añaden límites antes de recortar/decodificar la entrada (32.000.000 caracteres codificados), límite previo conservador para datos percent-encoded (6.000.000 caracteres) y comprobación final de 24.000.000 bytes. Se mantienen los flujos existentes de guardado local y los límites actuales de Blob.
- **Transferencias Blob fragmentadas:** cada transferencia pendiente recibe un timeout de inactividad de 60 segundos que se renueva al recibir fragmentos. Se retiran los callbacks al completar, abortar o limpiar el WebView; la expiración libera el buffer pendiente y notifica el fallo. Los payloads ya entregados al guardado asíncrono conservan el presupuesto hasta el callback de finalización.
- **Redirecciones sociales:** se añade una comprobación en cada respuesta de redirección de OkHttp; el siguiente destino debe ser una URL HTTP(S) de una plataforma social admitida antes de que OkHttp continúe. Se añade una regresión que comprueba que el destino externo de prueba no recibe la solicitud.
- **Archivos modificados:** `BrowserViewModel.kt`, `SocialUrlNormalizer.kt`, `PlexohWebView.kt`, `SocialUrlNormalizerTest.kt` y este maestro.
- **Pendiente de validación:** CI Debug debe comprobar compilación, lint y pruebas. No se ejecuta build local ni Release. No se restringen todavía las raíces FileProvider ni el tráfico HTTP global: requieren terminar el rastreo de URI compartidos y clasificar usos legítimos para evitar romper descargas, navegación o servidores locales.
- **Próxima revisión:** confirmar que el timeout Blob y la política de redirecciones pasan CI; completar el rastreo de `FileProvider.getUriForFile`/permisos concedidos y la matriz de uso HTTP. No considerar cerrada la auditoría de seguridad hasta completar esas dos áreas.


## Corrección de redirecciones del actualizador — validación previa al siguiente lote (30 de diciembre de 2026)

- **Auditoría previa:** el descargador de APK validaba el host de la URL inicial y el destino final, pero OkHttp seguía automáticamente redirecciones; por ello, un host intermedio no permitido podía recibir una solicitud antes del rechazo final.
- **Corrección preparada:** el descargador de APK usa un cliente sin redirecciones automáticas y sigue cada salto manualmente. Cada destino se valida por esquema permitido, host incluido en la lista de confianza y ausencia de credenciales URL antes de enviar la siguiente petición. Se limita la cadena a cinco redirecciones y se cierran las respuestas intermedias.
- **Prueba de regresión añadida:** el servidor permitido responde con una redirección hacia un segundo servidor no autorizado; la prueba exige que la descarga falle y que el servidor externo registre cero peticiones.
- **Archivos del lote:** `GitHubAppUpdateManager.kt`, `ConcurrencyAndUpdaterTest.kt` y este archivo maestro.
- **Impacto esperado:** mejora de seguridad limitada a descargas de APK del actualizador. Se mantiene la lista de hosts permitidos y la verificación de tamaño, estructura APK y SHA-256. No cambia el flujo de navegación web ni la lógica de otras descargas.
- **Validación:** no se ejecutó build local ni Release. Debe validarse mediante CI Debug en esta rama; si falla, corregir solo la causa reproducible y repetir la ejecución. No publicar otro commit mientras Actions esté activa/en cola.


## Corrección de la prueba de redirección del actualizador y estado de auditorías (30 de diciembre de 2026)

- **CI #615:** [run 52883432421](https://github.com/cdg3888/Plexoh-F2/actions/runs/52883432421) terminó `failure`. La APK Debug móvil arm64-v8a, Robolectric y el trabajo de Lint/Detekt/ktlint terminaron correctamente; falló una prueba JVM entre 216. Release quedó omitido.
- **Causa raíz del fallo de prueba:** `updaterRejectsUntrustedRedirectBeforeRequestingDestination` utilizaba dos MockWebServer cuyos `hostName` son `localhost`. Como la lista permitida se construía con el nombre del servidor de origen, la URL de destino también coincidía en el host aunque el servidor fuera distinto.
- **Corrección mínima:** el `Location` de redirección del servidor externo se construye con host `127.0.0.1`, manteniendo el servidor de origen como `localhost`. Se conserva la aserción de que el destino no autorizado recibe cero peticiones. Es una corrección del escenario de prueba; el fallo por sí solo no prueba una vulnerabilidad en producción.
- **Validación previa al commit:** la rama seguía en `c157b324afcbfb0fe35e76db9636c004c0b04cde`; las ejecuciones recientes consultadas estaban terminadas y no había ejecuciones activas/en cola. No se ejecutó build local ni Release.
- **Auditorías aún abiertas, no declaradas corregidas:**
  1. Limitar texto compartido antes de concatenar, deduplicar, analizar y persistir en `ShareCaptureActivity.kt`, `ShareDownloadActivity.kt` y `CaptureQueueRepository.kt`; evitar almacenar el texto completo repetido por cada URL.
  2. Terminar el rastreo de todos los usos de `FileProvider` antes de estrechar las raíces de `file_paths.xml`; preservar instalación de APK y compartir/importar medios.
  3. Auditar los clientes HTTP, navegador, HLS y servicios locales antes de modificar `usesCleartextTraffic=true`; no desactivar HTTP globalmente sin comprobar compatibilidad.
  4. Añadir pruebas para entradas `data:` malformadas/excesivas y ciclo de vida de `blob:` (finalización, aborto, timeout y desbordamiento).
  5. Revisar las infracciones actuales de Detekt/ktlint y solo después hacer que el análisis estático sea bloqueante, evitando ocultar deuda existente.
- **Siguiente paso:** esperar CI de este commit, inspeccionar todos los jobs y corregir únicamente fallos reproducibles. No crear commits mientras Actions esté activa/en cola. Mantener los cambios en `Remejoras-Cambios`; no modificar `main`, no crear ramas, no compilar localmente ni ejecutar Release.


## Corrección prioritaria del crash de WebView — eliminación de accesos desde el hilo de recursos (31 de diciembre de 2026)

- **Estado inicial verificado:** rama `Remejoras-Cambios`, HEAD `884b5125e142241be8e1a7d3c194d8b1ab3adc23`; CI #622 ([run 52905758195](https://github.com/cdg3888/Plexoh-F2/actions/runs/52905758195)) finalizó `success`; no había ejecuciones activas ni en cola al preparar este cambio.
- **Causa raíz:** el log reporta `A WebView method was called on thread 'ThreadPoolForeg'`. En `PlexohWebView.kt`, ambos `shouldInterceptRequest()` consultaban `view?.url` / `wv?.url`, aunque Android ejecuta ese callback fuera del hilo UI. Esto coincide con el crash observado.
- **Corrección mínima:** la pestaña principal usa `pageState.currentUrl` (estado `@Volatile`) como fallback y conserva la prioridad del `Referer` específico de la solicitud. La ventana emergente mantiene su propia URL en `AtomicReference`, actualizada desde `onPageStarted` y `onPageFinished`; la interceptación y la evaluación de redirecciones ya no leen propiedades del WebView para obtener el contexto de página.
- **Pruebas de regresión:** `WebViewRequestContextPolicyTest` ahora expresa el contrato de URL explícitamente rastreada, en lugar de asumir que el callback puede leer la URL del objeto WebView. No se desactivan reglas del Escudo ni la interceptación.
- **Archivos del lote:** `PlexohWebView.kt`, `WebViewRequestContextPolicy.kt`, `WebViewRequestContextPolicyTest.kt` y este archivo maestro.
- **Validación CI completada:** ejecución #623 ([run 52907648363](https://github.com/cdg3888/Plexoh-F2/actions/runs/52907648363)) terminó `success` en la rama correcta. Pasaron Pruebas Robolectric, Pruebas Unitarias JVM/Kover, Lint/Detekt/ktlint y Compilar APK Debug Test (solo arm64-v8a); Release quedó `skipped`, como se requiere. Artefactos de pruebas, análisis y APK publicados.
- **Pendiente de confirmación en dispositivo:** CI no puede garantizar por sí sola que el navegador abra sin crash en el teléfono real. Instalar el artefacto `Debug-Test-arm64-v8a` de la ejecución #623 y probar apertura, navegación, subrecursos y popups. No se ejecutó build local ni Release.


## Auditoría y corrección del resolver DNS-over-HTTPS (31 de diciembre de 2026)

- **Rama/base:** `Remejoras-Cambios`, base `9adeb5a6cffe98d45149e270f5ba9415f19308ad`. Las ejecuciones #620–#624 consultadas estaban terminadas; antes de publicar el commit se volverá a comprobar que no haya ejecuciones activas o en cola.
- **Hallazgos confirmados:** el resolver deduplicaba consultas solo por host y la caché también ignoraba el endpoint DoH. Al cambiar de modo, una consulta anterior podía seguir ejecutándose y volver a escribir su resultado después de vaciar la caché. Además, el parser toleraba registros DNS truncados y podía interpretar una respuesta malformada como bloqueo.
- **Corrección mínima aplicada:** se incorpora una generación de configuración para descartar resultados de consultas iniciadas antes del cambio de modo; las claves de caché y consultas en curso incluyen endpoint/configuración. El parser rechaza paquetes que no sean respuestas DNS o estén truncados, y devuelve fallo ante registros de respuesta incompletos en vez de continuar con datos inválidos. Se conserva el fallback existente a DNS del sistema ante fallo de resolución.
- **Validación pendiente:** CI Debug debe validar compilación, lint y pruebas; no se ejecutó build local ni Release. La confirmación de comportamiento DoH en red real queda pendiente porque no debe dependerse de consultas externas en pruebas unitarias.
- **Auditorías aún abiertas:** aislamiento real de cookies de incógnito (CookieManager es compartido por proceso); ciclo de vida/guardado de estado al desalojar WebViews del LRU; trazado de cabeceras/cookies hacia Sniffer; compatibilidad HLS/DASH multi-origen; cancelación y límites de transferencias Blob/data; revisión FileProvider y tráfico HTTP; confirmación del crash WebView en dispositivo físico.


## Continuación de auditoría exhaustiva del navegador — ciclo de vida, cookies y puente nativo (31 de diciembre de 2026)

- **Base verificada:** rama `Remejoras-Cambios`, commit `9d8d01ca`; CI #626 ([run 53004346853](https://github.com/cdg3888/Plexoh-F2/actions/runs/53004346853)) terminó correctamente en pruebas Robolectric, JVM/Kover, APK Debug y análisis estático; Release quedó omitido intencionalmente. No había ejecuciones activas/en cola al registrar este análisis.
- **Hallazgo confirmado — controlador retenido al cerrar pestaña:** `BrowserViewModel.closeTab(tabId, controller)` elimina la pestaña de `uiState.tabs`, pero no elimina `tabId` de `webViewControllers`. El mapa LRU tiene límite de tres controladores, así que un controlador cerrado puede retener su WebView hasta que sea desalojado o se destruya el ViewModel. Esto puede retener memoria, carga de página y recursos de red innecesariamente. No se modificó aún porque debe diseñarse la liberación coordinada con el `DisposableEffect` para evitar destruir el WebView antes de guardar el estado o mientras Compose todavía lo usa.
- **Hallazgo confirmado — incógnito no aísla cookies de primera parte:** cada WebView ejecuta `CookieManager.getInstance().setAcceptCookie(true)`; `LOAD_NO_CACHE`, `domStorageEnabled = false` y desactivar cookies de terceros no crean un almacén de cookies separado. `PlexohCookieManager` y las funciones de descarga también consultan el `CookieManager` global. Por tanto, la etiqueta de cierre “sesión limpiada” no demuestra que las cookies de la sesión incógnita se hayan aislado o eliminado. No borrar globalmente cookies al cerrar incógnito, porque afectaría las sesiones normales. Se requiere decidir una estrategia compatible con Android WebView y definir claramente qué garantías ofrece el modo incógnito.
- **Puente JavaScript nativo:** el canal principal usa `WebViewCompat.addWebMessageListener` y compara origen normalizado (esquema, host y puerto), rechaza credenciales en URL y limita los métodos permitidos desde iframes y popups. Las pruebas `WebViewBridgeSecurityPolicyTest` cubren orígenes cruzados, puertos, esquemas y restricciones de popups. La regla de inyección `http://*`/`https://*` es amplia por diseño, pero el filtro nativo debe seguir siendo la barrera efectiva; falta comprobar comportamiento real de navegación y mensajes tardíos en el dispositivo.
- **Riesgos de privacidad por revisar:** `PlexohCookieManager.getCombinedCookieHeader()` combina cookies del WebView y archivo Netscape usando dominio, pero no filtra de forma explícita por ruta, expiración y atributo Secure antes de combinar; verificar si cada consumidor usa ese resultado solo para extracción autorizada y evitar envío de cookies a destinos no correspondientes. La descarga directa del navegador sí obtiene la cookie de la URL destino y limita el referer/cookie del puente Blob a mismo sitio registrable.
- **Siguientes pruebas:** agregar prueba unitaria de cierre/desalojo de controladores; prueba que asegure que las pestañas restantes preservan estado al cerrar otra; probar incógnito → login normal → cierre incógnito → navegación normal; revisar usos de `getCombinedCookieHeader` y `createTemporaryYtDlpCookiesFile`; prueba física de abrir URL, navegar, popups, cerrar/reabrir pestañas y comprobar ausencia de crash.
- **Estado:** auditoría continúa abierta; estos hallazgos no deben marcarse como corregidos hasta implementar cambios mínimos y validar con CI. Sin compilación local ni Release; no se modificó `main` ni se creó rama.


## Auditoría de duplicados de Biblioteca y fiabilidad de miniaturas (31 de diciembre de 2026)

- **Rama y estado previo:** revisión de `Remejoras-Cambios`. La última ejecución visible antes de registrar esta auditoría fue CI #627 ([run 53012090701](https://github.com/cdg3888/Plexoh-F2/actions/runs/53012090701)), terminada en `success`; no había ejecuciones activas/en cola en la consulta de Actions. No se ejecutó compilación local ni Release.
- **Síntoma informado por el usuario:** Biblioteca muestra dos veces un mismo archivo de audio o vídeo. Se solicita además verificar que las miniaturas se generen, persistan y carguen correctamente.
- **Causa candidata fuerte — identidad entre fuentes:** `PlexohDownloadsFolderScanner.scanAllSources()` combina SAF, MediaStore (Downloads, Video, Audio e Images) y sistema de archivos. Su deduplicación usa `buildPathIdentity(pathOrUri)`: unifica rutas y `file://`, pero mantiene una URI `content://` como identidad distinta de la ruta física del mismo archivo. En consecuencia, una misma pieza física encontrada por fuentes distintas puede sobrevivir a `distinctBy`. La reconciliación posterior usa nombre+tamaño solo si la firma es inequívoca; `discoveredSignatureCounts` puede contar dos representaciones del mismo archivo como dos candidatos y volver ambigua la firma, permitiendo que se importen dos entidades con UUID distintos. Es una causa plausible respaldada por el flujo de código, pero falta confirmar en qué combinación de fuentes ocurre en el dispositivo del usuario.
- **Riesgo de una corrección demasiado amplia:** no deduplicar solo por nombre+tamaño globalmente, porque pueden existir archivos distintos con el mismo nombre y tamaño en carpetas diferentes. La corrección debe usar identidad de ubicación estable (incluyendo ruta relativa/identificador de documento cuando exista), reconocer representaciones equivalentes entre fuentes y conservar archivos realmente distintos.
- **Persistencia/Room:** `RoomLibraryRepository.scanAndImportDownloadsFolderInternal()` usa snapshots de elementos completados y añade entidades nuevas a `toUpsert`; el ID de una importación nueva se genera con UUID. La lista de escaneados se deduplica por identidad de URI/ruta, no hay todavía una prueba de integración que simule el mismo archivo hallado como ruta física y como URI MediaStore/SAF y verifique que termina en una sola entidad.
- **Miniaturas — controles ya presentes:** `VideoThumbnailExtractor.kt` separa directorios `thumbnails/audio`, `thumbnails/video` y `thumbnails/images`; limita dimensiones al extraer carátulas de audio, valida JPEG escrito y rechaza imágenes truncadas/ilegibles. `RoomLibraryRepository.repairThumbnailIfNeeded()` intenta reparar miniaturas locales ausentes/ilegibles o volátiles al reescanear audio/vídeo. `LibraryComponents.kt` muestra un icono de respaldo cuando Coil falla al cargar `thumbnailPath`. `MediaDownloadWorker.extractMediaMetadata()` diferencia extensiones de audio, imagen y vídeo y extrae carátulas de audio separadamente.
- **Límites de la validación existente:** `VideoThumbnailExtractorTest.kt` cubre límites de copia, directorios distintos, escritura JPEG y validación de archivos dañados, pero no prueba extracción real de carátulas desde archivos de audio ni cuadros de vídeos reales/códecs variados; tampoco valida una miniatura de extremo a extremo desde escaneo/importación hasta carga en Compose/Coil. `PlexohDownloadsFolderScannerTest.kt` comprueba identidades de rutas y URI `file://`, pero no la deduplicación entre fuentes equivalentes. La corrección de miniaturas debe mantener la separación audio/vídeo y no usar FFmpeg como método de extracción de karaoke; los fallbacks existentes de vídeo son un área distinta.
- **Posible segundo problema de miniaturas:** `repairThumbnailIfNeeded()` considera `content://` como una miniatura remota/no local y omite validar si ese recurso de imagen sigue siendo legible. Esto puede ser intencional para imágenes del proveedor, pero debe verificarse si se usa también para carátulas de audio/vídeo; no cambiar sin rastrear los productores de `thumbnailPath`.
- **Plan de corrección y pruebas:** (1) agregar pruebas de equivalencia entre rutas/MediaStore/SAF cuando la ubicación física sea verificable; (2) probar archivos distintos con igual nombre/tamaño en carpetas diferentes; (3) asegurar que un reescaneo repetido no aumenta el número de filas completadas; (4) probar miniatura ausente, ilegible, en caché volátil y válida; (5) verificar clasificación por MIME/extensión para audio/vídeo; (6) probar fallback visual de Coil; (7) validar con CI Debug arm64-v8a, JVM/Robolectric y análisis estático. Confirmar después en el Galaxy A7 real con varios audios y vídeos, incluido uno con carátula embebida y otro sin carátula.
- **Estado:** auditoría abierta; no se modificó código ni se declara corregido el duplicado. Este registro documenta hallazgos y el plan de regresión. Mantener los cambios de código en `Remejoras-Cambios`, no crear ramas, no tocar `main`, no hacer build local ni Release y no publicar commits mientras Actions esté activa/en cola.


## Auditoría ampliada de identidad de Biblioteca y ciclo de miniaturas (31 de diciembre de 2026)

- **Base y CI:** rama `Remejoras-Cambios`, HEAD previo `cd280d5f`; CI #628 (run 53014377214) terminó `success`. Consulta de las últimas ejecuciones: no había runs activos ni en cola al comenzar esta pasada. Revisión estática remota; no se hizo build local, Release ni prueba en dispositivo.
- **Duplicados — ruta de reproducción sustentada por el código:** `scanAllSources()` agrega resultados de SAF, MediaStore (Downloads/Video/Audio/Images) y recorrido del sistema de archivos. La deduplicación inicial usa `buildPathIdentity()`: rutas y `file://` se canonicalizan, pero cada URI `content://` se mantiene como identidad URI. Por tanto, el mismo archivo físico visto por SAF y MediaStore puede sobrevivir a `distinctBy` si sus URI son distintas.
- **La reconciliación no garantiza que ese caso se fusione:** `scanAndImportDownloadsFolderInternal()` calcula `discoveredSignatureCounts` con nombre+tamaño. Si dos fuentes describen el mismo archivo, el recuento puede ser 2; la coincidencia por firma exige `discoveredSignatureCounts[signature] == 1`. Al no coincidir la identidad URI, ambas representaciones pueden terminar en entidades con UUID distintos. Esto es un defecto de diseño demostrado por la ruta de código y una explicación fuerte del síntoma, aunque no se ha capturado aún un inventario del teléfono que confirme qué proveedores originaron cada duplicado.
- **Pruebas ausentes:** `PlexohDownloadsFolderScannerTest` prueba path vs `file://`, separación de rutas distintas con igual nombre/tamaño y separación de content URIs, pero no modela la misma ubicación física representada por SAF + MediaStore + filesystem. Próxima corrección: introducir una clave de ubicación física/relativa cuando se pueda demostrar equivalencia; conservar URI como identidad cuando no se pueda probar que dos referencias apuntan al mismo archivo. Añadir pruebas que también protejan archivos distintos en carpetas diferentes con mismo nombre/tamaño. No deduplicar globalmente por nombre+tamaño.
- **Importación/DB:** cada nuevo candidato usa `UUID.randomUUID()`; la transacción persiste el lote, pero no existe una restricción única de base de datos sobre ubicación física. La UI de `completedItems` hace `distinctBy { it.id }`, lo que no elimina duplicados lógicos con UUID distintos. Esto explica por qué la capa de presentación no los corrige por sí sola.
- **Miniaturas — ruta actual:** el escáner genera carátula embebida para `MUSIC`, fotograma para `VIDEO`, y usa la propia URI del recurso para `IMAGE`; audio/vídeo tienen directorios separados bajo `filesDir/thumbnails`. El extractor valida la salida JPEG decodificándola, rechaza datos vacíos/truncados y comprueba que los fotogramas de vídeo no sean mayormente negros. La regeneración elimina miniaturas huérfanas solo dentro del árbol administrado y conserva las rutas aún referenciadas.
- **Hallazgo de cobertura importante:** las pruebas actuales de `VideoThumbnailExtractorTest` validan copia acotada, resolución de URI, separación de directorios y validación de JPEG; no verifican extracción real desde archivos de audio/vídeo, que la miniatura se persista en Room tras escanear, ni que Coil vuelva a cargarla en Compose después de reparar caché. CI verde prueba lógica unitaria existente, no la cadena completa.
- **Riesgo condicional de `content://`:** `repairThumbnailIfNeeded()` clasifica cualquier miniatura `content://` como remota y no valida su decodificabilidad ni regenera esa ruta. Esto es aceptable para imágenes intencionalmente servidas por un proveedor, pero debe comprobarse que las categorías AUDIO/VIDEO nunca guardan por error la URI del medio como `thumbnailPath` en vez de una miniatura generada. No hay evidencia aún de que este sea el fallo observado.
- **Riesgo de reparación incompleta:** si la extracción no puede producir una miniatura (por ejemplo, códec/contenedor no compatible o URI sin permiso), el método mantiene la ruta anterior o nula; la UI muestra el fallback de Coil, pero el fallo no queda necesariamente visible al usuario. Añadir resultados/logs comprobables por elemento y pruebas con archivo inaccesible, sin carátula embebida, fotograma negro inicial y URI content persistente.
- **Plan de trabajo ordenado:** (1) agregar tests de duplicado multi-origen y archivos homónimos distintos; (2) corregir deduplicación con una clave física segura, evitando heurísticas destructivas; (3) añadir pruebas de reconciliación idempotente en dos escaneos consecutivos; (4) probar reparación y persistencia de miniaturas, con caso `content://`; (5) ejecutar CI Debug arm64-v8a, pruebas JVM/Robolectric y análisis estático. Validar después en el Galaxy A7 real con audios con/sin carátula y vídeos H.264/VP9/AV1 que el dispositivo pueda decodificar.
- **Estado:** auditoría ampliada documentada; no se modificó código funcional ni se declara resuelto el problema. Mantener `Remejoras-Cambios`, no crear ramas, no tocar `main`, no hacer build local ni Release y no publicar commits mientras Actions esté activa/en cola.


## Correcciones funcionales — Biblioteca (31-12-2026)
- CI previo: ejecución #629 (53017341283) finalizada correctamente sobre Remejoras-Cambios; se comprobó que no había ejecuciones activas/en cola antes de escribir.
- Corregido en código: RoomLibraryRepository.isThumbnailPathReferenced() consulta las referencias activas/completadas después de actualizar la entidad. La reparación y la regeneración manual ya no borran una miniatura antigua administrada si otro elemento todavía la referencia.
- Corregido en código: la regeneración manual excluye explícitamente los elementos de vídeo HLS por extensión/formato/ruta, evitando enviarlos a extracción de fotogramas.
- Corregido en UI: los mensajes del banner de regeneración hablan de archivos multimedia y no solo de vídeos, porque el proceso también examina audio.
- Pendiente de validar: pruebas automatizadas y CI del commit actual. No se afirma todavía que las correcciones compilen ni que estén verificadas en dispositivo.
- Pendiente del siguiente ciclo: deduplicación física SAF/MediaStore/sistema de archivos; recuperación del estado de error de Coil tras regenerar una miniatura en la misma ruta; pruebas de referencias compartidas, HLS y escaneos repetidos.
- Restricciones mantenidas: rama Remejoras-Cambios; no se toca main; no build local ni Release; sin cambios en FFmpeg de karaoke ni en módulos existentes.


## Correcciones de deduplicación y recuperación de miniaturas — 31 de diciembre de 2026

- **Estado previo comprobado:** rama `Remejoras-Cambios`, HEAD `cae684f0f4121e54efe14b11c13aab621a134291`; CI #630 (run 53019028526) finalizó como `cancelled` en el job de pruebas JVM. Robolectric, lint/análisis estático y compilación Debug concluyeron correctamente, pero la suite JVM completa no quedó validada. No había ejecuciones activas/en cola al preparar este lote.
- **Deduplicación física más segura:** `DiscoveredDownloadFile` admite una pista opcional de ruta física. `buildPathIdentity()` prioriza esa pista, mapea documentos SAF del volumen primario `primary:` a una ruta local y mantiene URI de proveedores desconocidos como identidades separadas. MediaStore intenta leer `MediaStore.MediaColumns.DATA` como pista opcional (puede ser nula/no disponible); el recorrido filesystem aporta la ruta real. No se usa nombre+tamaño como identidad global y se mantienen separados los archivos en rutas distintas.
- **Pruebas añadidas:** identidad equivalente entre ruta local y documento SAF del almacenamiento primario; equivalencia entre URI MediaStore y ruta filesystem cuando se proporciona una pista física; las pruebas existentes continúan protegiendo la separación de archivos homónimos y de URI de contenido distintas.
- **Recuperación de carátulas de audio:** reparación y regeneración generan una ruta versionada mediante un nombre de salida único por operación, para que Compose/Coil observe un `thumbnailPath` nuevo tras reparar una carátula que falló en la misma ruta. La eliminación de archivos anteriores continúa sujeta a la comprobación de referencias.
- **Limitaciones deliberadas:** la ruta `DATA` está obsoleta y no se garantiza que el proveedor la entregue; no se deducen rutas de volúmenes extraíbles ni proveedores arbitrarios. Registros duplicados históricos con URI MediaStore sin ruta física podrían requerir una reconciliación adicional con metadatos verificables.
- **Validación pendiente:** ejecutar CI completo sobre este lote. No se hizo build local, Release ni prueba física. No declarar resuelto en dispositivo hasta comprobarlo en el Galaxy A7.

## Corrección de identidad SAF en pruebas JVM — 31 de diciembre de 2026

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `4f91b5c78b50c48cf39b9a026ef9c9553a104c6d`; CI #631 (run 53031808407) falló solo en JVM, prueba `PlexohDownloadsFolderScannerTest.pathIdentityMapsPrimaryExternalStorageSafDocumentToFilesystemPath`. APK Debug, Robolectric y lint/análisis estático pasaron; Release quedó omitido.
- **Causa reproducida en CI:** la lógica dependía de `android.net.Uri.parse/lastPathSegment`, que no implementa el análisis real de URI en el stub Android de las pruebas JVM. La URI SAF se trataba como ruta de archivo relativa y no coincidía con la ruta física.
- **Cambio mínimo:** `PlexohDownloadsFolderScanner.buildPathIdentity` ahora analiza primero con `java.net.URI`, extrae el document ID decodificado después de `/document/` y conserva Android Uri como fallback. Para el entorno JVM sin `Environment.getExternalStorageDirectory()`, usa la ruta primaria estándar solo como fallback; en dispositivo mantiene la ruta real devuelta por Android. No usa nombre+tamaño para fusionar archivos ni altera proveedores desconocidos.
- **Prueba:** se conserva el caso de equivalencia SAF↔ruta física y los casos que mantienen separadas rutas distintas y URI content distintas. La nueva CI debe demostrar que el caso que falló vuelve a pasar.
- **Estado:** corrección enviada para validación; no se ejecutó build local ni Release y no se afirma resuelta hasta que termine la CI Debug. La validación física de escaneo repetido y miniaturas sigue pendiente en Galaxy A7.


## Corrección de fallback Android en identidad SAF — 31 de diciembre de 2026

- **Base comprobada:** rama `Remejoras-Cambios`, HEAD `32d67843c5af12c642d5e2d50d710987b052434a`; CI #632 (53051144074) falló con 228 pruebas JVM ejecutadas y una fallida. Debug, Robolectric y lint/análisis estático pasaron; Release fue omitido.
- **Causa concreta:** `pathIdentityMapsPrimaryExternalStorageSafDocumentToFilesystemPath` falló porque `Environment.getExternalStorageDirectory()` lanzó `Method ... not mocked` en el entorno JVM local. La llamada no estaba protegida.
- **Cambio mínimo preparado:** envolver únicamente la llamada al framework con `runCatching`; cuando no esté disponible, conservar el fallback `/storage/emulated/0`. En dispositivo se sigue prefiriendo el directorio real del almacenamiento primario. No se cambia la identidad de proveedores desconocidos ni se fusiona por nombre/tamaño.
- **Validación:** CI nueva pendiente; no se hizo compilación local, Release ni prueba física. La deduplicación de registros históricos y la cadena completa de miniaturas siguen sin confirmación en dispositivo.
- **Restricciones:** mantener esta rama, no tocar `main`, no iniciar cambios adicionales hasta revisar la siguiente ejecución de Actions.


## Pruebas directas de deduplicación multi-origen — 31 de diciembre de 2026

- **Base verificada:** HEAD `6833f44a3b2853c3e5988e9b6276404f37400f3e`; CI #633 (53057092052) pasó: pruebas JVM, Robolectric, lint/análisis estático y compilación Debug; Release omitido.
- **Siguiente lote:** se extrajo la operación de deduplicación ya usada por `scanAllSources` a una función interna pura, conservando el orden por prioridad de origen y la identidad basada en ruta física/URI. Se añaden pruebas directas para (a) conservar la representación de mayor prioridad cuando MediaStore y filesystem apuntan a la misma ruta, y (b) mantener dos rutas físicas diferentes aunque compartan nombre y tamaño.
- **Alcance:** no cambia la política de identidad ni introduce fusión global por nombre+tamaño; solo permite probar explícitamente la lógica aplicada al lote de candidatos.
- **Validación pendiente:** CI nueva requerida. Esto no sustituye una prueba integrada de dos escaneos reales ni la validación física de miniaturas en el Galaxy A7. No se hizo build local ni Release.
- **Restricciones:** rama `Remejoras-Cambios`, sin cambios en `main`; no hacer otro commit mientras Actions esté activa/en cola.


## Corrección de alcance de cookies del navegador — 1 de enero de 2027

- **Base:** CI #634 (run 53059752778) terminó correctamente en `Remejoras-Cambios`: JVM, Debug, lint/análisis estático y Robolectric en éxito; Release omitido.
- **Cambio aplicado:** `getCombinedCookieHeader()` consulta solo la URL solicitada y filtra cookies Netscape por dominio, regla de subdominios, ruta, Secure y expiración. Se eliminó la consulta de cookies en hosts alternativos para estos flujos.
- **Exportación yt-dlp:** se conservan las líneas Netscape originales de cookies importadas que coinciden con la URL destino. Las cookies WebView se consultan únicamente para la URL destino y se exportan como host-only, con ruta acotada y expiración de sesión, porque `getCookie()` no expone sus atributos originales.
- **Pruebas añadidas:** dominio exacto/subdominios, límites de ruta, Secure, expiración, cookies de sesión y entradas/URL inválidas.
- **Validación pendiente:** el lote requiere CI tras el commit. No se hizo build local, Release ni prueba física. No continuar con el siguiente lote hasta revisar Actions.
- **Límite conocido:** no se pueden reconstruir los atributos originales de cookies WebView a partir del encabezado devuelto; el comportamiento se restringe deliberadamente para no ampliar dominio, ruta ni duración.


## Corrección conservadora de duplicados visibles en Biblioteca — 1 de enero de 2027

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `fe6594e169f3f4740d1aee39f4c84ed8fb3af8fa`; CI #635 (run 53077455475) terminó en éxito para JVM, Robolectric, lint/análisis estático y compilación Debug; Release omitido.
- **Cambio funcional:** el flujo `completedItems` elimina de la lista visible las filas completadas que tienen la misma identidad estable de ubicación, conservando la fila más reciente. Las filas sin ruta local se mantienen separadas por ID. No se borran filas de Room ni archivos físicos en este lote.
- **Protección contra falsos positivos:** no se usa nombre+tamaño para deduplicar. Archivos ubicados en carpetas distintas siguen apareciendo por separado aunque compartan nombre y tamaño.
- **Pruebas añadidas:** ruta física frente a `file://` de la misma ubicación; archivos distintos con igual nombre/tamaño; filas sin ubicación local.
- **Limitación explícita:** esto corrige duplicados visibles cuando las rutas se pueden normalizar a la misma identidad. No consolida todavía registros históricos que apunten al mismo archivo mediante URI `content://` de proveedores distintos sin una ruta física verificable; no se debe declarar resuelto todo el problema hasta cubrir ese caso y revisar miniaturas/subtítulos compartidos.
- **Validación:** pendiente de la CI generada por este commit. Sin build local, sin Release y sin prueba física en el Galaxy A7.


## Supervisión automática — estado de CI y auditoría de redirecciones (1 de enero de 2027)

- **Rama/HEAD comprobados antes de actualizar:** `Remejoras-Cambios`, `4f11555de3f12739bbff06de752a77bf37cbb3f7`. Las últimas ejecuciones consultadas no tenían runs en cola ni activos.
- **CI #638:** run [53101305799](https://github.com/cdg3888/Plexoh-F2/actions/runs/53101305799), commit `4f11555de3f12739bbff06de752a77bf37cbb3f7`, finalizó `success` en APK Debug, pruebas JVM, Robolectric y lint/análisis estático. Release quedó omitido.
- **CI #637:** run [53099530990](https://github.com/cdg3888/Plexoh-F2/actions/runs/53099530990), commit `d04ec0e770ba98124943bdacffa4d45b7c17868f`, falló en los cuatro jobs. Los logs de jobs y la comparación de commits identifican un error sintáctico concreto: `PlexohBackupManager.kt:4:37 — imports are only allowed in the beginning of file`. El commit siguiente movió `shouldImportLegacyRootShieldAllowlist` debajo de los imports y corrigió la indentación; #638 valida ese arreglo.
- **Auditoría siguiente — redirecciones y cabeceras sensibles:** se inspeccionaron `LocalStreamHeaderProxy.kt`, `CastAndProxyTest.kt` y `PlexohCookieManager.kt`. `executeWithSafeRedirects` desactiva redirecciones automáticas, limita el número de saltos, bloquea downgrade HTTPS→HTTP y elimina cabeceras de credenciales cuando cambia el origen. Ya existe prueba de redirección entre dos MockWebServer para Cookie/Authorization, y otra prueba de cabeceras de otro origen.
- **Hallazgo residual:** `Referer` no se clasifica como cabecera de credenciales y permanece en redirecciones entre orígenes. Una prueba existente lo conserva para compatibilidad del proveedor. Esto demuestra el comportamiento, no una fuga de credenciales confirmada; el Referer puede contener ruta o parámetros sensibles, pero eliminarlo o reducirlo podría romper streams que dependen de él.
- **Decisión segura:** no cambiar la política funcional de Referer sin una prueba que defina el contrato esperado. Próximo paso: añadir una prueba específica de redirección cross-origin que capture el Referer recibido (incluyendo ruta/query) y decidir después, con evidencia y revisión de compatibilidad, si se debe conservar, reducir a origen o retirar. No registrar valores reales de cookies/tokens en logs.
- **Estado:** CI #638 valida el HEAD previo; esta actualización documental requiere su propia CI. No se ejecutó build local ni Release, no se tocó `main` y no se creó rama.


## Nueva función — orden persistente de sitios favoritos (1 de enero de 2027)

- **Base verificada:** rama `Remejoras-Cambios`, HEAD previo `a00f0851f6a660e6e8d6bf16505006f1587b2b41`; últimas ejecuciones consultadas finalizadas, sin ejecuciones activas/en cola.
- **Integración:** almacén DataStore dedicado para guardar el orden de los IDs de favoritos sin modificar el esquema Room ni alterar `createdAtMillis`.
- **Interfaz:** controles accesibles para mover cada sitio arriba/abajo; el orden alimenta el administrador y los accesos fijados en Inicio. Los favoritos nuevos se colocan al principio y al eliminar un favorito se limpia su ID persistido.
- **Compatibilidad:** favoritos antiguos sin orden guardado conservan orden por fecha hasta que se reordenen. No se cambia el formato de respaldo ni el comportamiento de navegación.
- **Validación pendiente:** debe comprobarse con GitHub Actions (Debug, JVM, Robolectric y Lint); no se ejecutó build local ni Release. Tras validar, continuar la auditoría exhaustiva de funciones integradas y reconciliar las notas históricas del navegador con las correcciones posteriores.


## Diagnóstico JVM, navegador y biblioteca — 1 de enero de 2027

- **Rama:** `Remejoras-Cambios`.
- **CI revisada:** ejecución #643 (`53224428467`), commit `82d897327a1192a3d01160e9c3a06b65bd174470`; Debug APK, Robolectric y lint finalizaron correctamente; la tarea JVM fue cancelada. El registro muestra inicio de `:app:testDebugUnitTest` a las 00:46:36 UTC del 2 de enero y no permite identificar una prueba concreta responsable. No afirmar que la suite JVM está resuelta.
- **Acción aplicada:** commit `db4170192c5be20bb405597e7412142eed6f8839` en `app/build.gradle.kts`. Se configuró el registro de eventos individuales de pruebas (started/passed/skipped/failed) y excepciones completas para que una ejecución futura permita aislar la última prueba iniciada. No se habilitaron streams estándar para evitar ruido excesivo.
- **Validación pendiente:** confirmar CI para el commit nuevo y usar sus registros/reportes para aislar la prueba lenta. No se ejecutó build local ni Release.
- **Auditoría navegador:** `PlexohWebView.kt` ya evita leer propiedades del WebView en el interceptor principal; el popup usa `AtomicReference` y actualiza URL desde callbacks de navegación. Falta reproducir navegación en dispositivo/CI y validar aislamiento de cookies incógnitas; no borrar globalmente cookies normales.
- **Auditoría biblioteca:** el escáner deduplica por identidad de ubicación y el repositorio repara miniaturas inválidas o ausentes. Existe riesgo no reproducido cuando varias URI `content://` representan el mismo archivo físico sin una pista de ruta física. Falta prueba de integración escaneo → Room → reparación de miniatura → interfaz.
- **Siguientes pasos:** revisar la nueva ejecución y sus logs por prueba; después añadir pruebas específicas de navegación/popup y de la biblioteca, preservando archivos distintos aunque compartan nombre/tamaño. No considerar corregidos los problemas sin resultados verificables.


## Validación dirigida — contexto de solicitudes WebView y ventanas emergentes (1 de enero de 2027)

- **Base:** rama `Remejoras-Cambios`; CI #645 (`53231506580`) terminó correctamente. No había ejecuciones activas ni en cola al iniciar esta tarea.
- **Revisión del código actual:** el `shouldInterceptRequest()` principal no consulta propiedades del WebView; resuelve el contexto con el Referer de la solicitud y el estado de página rastreado. El interceptor del popup usa un `AtomicReference<String?>` propio y `resolveRequestPageUrl()`, sin leer `wv.url` en el hilo de recursos.
- **Pruebas añadidas:** el test de política ahora comprueba que el contexto del popup se usa si falta Referer y que una URL rastreada inválida se descarta a favor de un fallback HTTP(S) válido.
- **Commit de pruebas:** `84ca8fc7262490a8f4b6d985b4b5bafda78093e5`.
- **Pendiente de validación:** esperar GitHub Actions para confirmar que compila y pasan las nuevas pruebas. Esta prueba unitaria no demuestra que el crash original esté resuelto en un dispositivo real.
- **Pendiente del navegador:** aislamiento de cookies de incógnito, pruebas reales de navegación/popup, redirecciones entre hosts y medición de DoH/blob. No se cambió la política global de cookies ni las cabeceras de red.
- **Restricciones:** no build local ni Release; mantener la rama `Remejoras-Cambios`; no hacer más commits mientras haya CI activa o en cola.

## Estado verificado — deduplicación MediaStore sin DATA y CI #649 (2 de enero de 2027)

- **Rama/commit:** `Remejoras-Cambios`, commit `85a509362ccac8368b66aff2f1efeff59f6d2bca` — [CI #649](https://github.com/cdg3888/Plexoh-F2/actions/runs/53238333687).
- **Corrección de compilación:** CI #648 falló por dos secuencias de escape Kotlin inválidas en `PlexohDownloadsFolderScanner.kt`; se corrigieron los literales de barra y barra inversa en el commit indicado.
- **Validación del commit 85a50936:** CI #649 finalizó `success`: compilación APK Debug Test arm64-v8a, pruebas JVM, Robolectric, Android Lint, Detekt y ktlint completaron correctamente. Release quedó omitido según la política del proyecto. Esto valida compilación y suites existentes, pero no demuestra todavía que la deduplicación MediaStore funcione en todos los casos reales.
- **Pendiente de biblioteca:** añadir pruebas de regresión para `buildPrimaryExternalStoragePathHint` (volumen principal, rutas dentro/fuera de Download/Plexoh, nombres inválidos y archivos homónimos en carpetas distintas); verificar la identidad persistida en Room y la deduplicación en la interfaz. No afirmar resuelto el duplicado visible hasta tener evidencia específica.
- **Pendiente de miniaturas:** validar el recorrido de reescaneo → metadatos/miniatura → Room → interfaz para archivos locales y codecs VP9/AV1; comparar con la ruta de descarga integrada.
- **Pendiente de navegador:** el riesgo de acceso al WebView desde `shouldInterceptRequest` fue corregido en el código revisado, pero el crash original todavía requiere pruebas de navegación/popup y validación en dispositivo; siguen pendientes cookies de incógnito y otras pruebas de integración descritas arriba.
- **Siguiente acción:** implementar pruebas de regresión de biblioteca con cambios mínimos, después ejecutar CI; no hacer commits mientras Actions esté activa/en cola. Mantener solo `Remejoras-Cambios`; sin builds locales ni Release.


## Auditoría de caché y duración de pruebas JVM — 2 de enero de 2027

- **Rama/base:** `Remejoras-Cambios`, HEAD previo `9513a0ff708c28ef0ed983833395c26b042ae7fc`; CI #652 (run `53241587630`) seguía activa durante la inspección, con el job JVM en curso y los jobs Debug, Robolectric y lint/análisis estático completados correctamente. No se pudo cancelar mediante las acciones disponibles en esta sesión.
- **Hallazgo confirmado:** `gradle.properties` ya contiene `org.gradle.caching=true` y `org.gradle.configuration-cache=true`; además, `gradle/actions/setup-gradle@v6` está configurado en el workflow y administra caché de Gradle User Home. Por tanto, la línea `Caching not enabled for AarTransform` no demuestra por sí sola que toda la caché de Gradle esté apagada ni identifica la causa del retraso.
- **Problema de configuración confirmado:** el paso JVM pasaba `--no-configuration-cache`, anulando expresamente la propiedad de caché de configuración para esa ejecución. También usaba `--info`, generando registros detallados de bajo valor operativo.
- **Cambio mínimo aplicado al workflow:** se sustituye el bloqueo de caché por `--configuration-cache`, se hace explícito `--build-cache` (coherente con `org.gradle.caching=true`) y se usa `--console=plain` en lugar de `--info`. Se conserva `--max-workers=1`, las dos suites, Kover, `--continue` y los reportes; no se cambian módulos ni pruebas.
- **Expectativa realista:** la caché de configuración puede ahorrar tiempo en ejecuciones posteriores si las tareas y plugins usados son compatibles; la primera ejecución debe crearla y puede no ser más rápida. El build cache ayuda con outputs de tareas elegibles. Ninguno garantiza eliminar el mensaje específico de `AarTransform`; ese mensaje requiere analizar su contexto completo si persiste.
- **Validación pendiente:** el cambio requiere CI. Si el configuration cache informa incompatibilidades, corregirlas de forma mínima o retirar solo esa opción con evidencia; no declarar aceleración hasta comparar duración de los pasos. Sin build local ni Release.


## Corrección de rutas relativas del escáner de biblioteca — 2 de enero de 2027

- **Base verificada:** rama `Remejoras-Cambios`, HEAD `8c4d067b31db76e4d6abbe1f099f11c232cd5ab2`. Antes de escribir se consultaron las ejecuciones recientes de Actions; no había ejecuciones activas ni en cola.
- **Fallo reproducible en CI #653** ([run 53246667507](https://github.com/cdg3888/Plexoh-F2/actions/runs/53246667507)): dos pruebas JVM fallaron en `PlexohDownloadsFolderScannerTest`, ambas porque `buildPrimaryExternalStoragePathHint` no aceptó rutas relativas válidas bajo `Download/Plexoh/`. El resto de comprobaciones principales de ese run (Lint/análisis estático, compilación Debug y Robolectric) pasó; las pruebas JVM finalizaron con 244 tests y 2 fallos.
- **Corrección aplicada en código:** la validación de `RELATIVE_PATH` y la extracción de carpeta Bulk usan la constante literal `Download`, que es el nombre estándar de la carpeta de descargas en MediaStore, en vez de depender de `Environment.DIRECTORY_DOWNLOADS` durante pruebas JVM. No se modificó la identidad/deduplicación de archivos ni la extracción de miniaturas.
- **Alcance deliberadamente mínimo:** se conserva la validación de volumen primario, nombre de archivo y prefijo/carpeta Plexoh. No se cambian los permisos ni las rutas físicas.
- **Validación pendiente:** ejecutar GitHub Actions sobre este commit y confirmar que las dos pruebas fallidas pasan; no se hizo build local ni Release. Hasta que termine CI, esta corrección no se considera validada.
- **Caché Gradle:** CI #653 guardó la entrada de configuración, pero el log de `setup-gradle` informó caché mejorada en modo solo lectura y cero entradas restauradas/guardadas en esta rama. No se habilitó escritura cruzada entre ramas sin revisar antes las implicaciones de seguridad/configuración.


## Validación de la corrección del escáner — CI #655 — 2 de enero de 2027

- **Commit validado:** `263a3b65b98ca9040cedb835766df606f791ec94` en `Remejoras-Cambios`.
- **Ejecución:** [CI #655](https://github.com/cdg3888/Plexoh-F2/actions/runs/53248281270) terminó con resultado **success**.
- **Resultados comprobados:** pruebas unitarias JVM y Kover móvil finalizaron correctamente (`BUILD SUCCESSFUL in 4m 43s`); Lint/Detekt/ktlint, Robolectric y compilación APK Debug arm64-v8a también pasaron. Release quedó omitido conforme a la política del proyecto.
- **Conclusión:** la corrección de las rutas relativas pasó la suite JVM completa en el commit final. Se confirma validación de CI, no prueba en dispositivo físico.
- **Siguiente paso de auditoría:** continuar con el reporte de duplicados y miniaturas de la biblioteca (separar identidad física de archivo y disponibilidad de thumbnail), sin alterar la lógica ya validada. Después seguir con la auditoría de seguridad e integración del WebView. No iniciar cambios mientras haya CI activa/en cola; mantener la rama `Remejoras-Cambios`, sin builds locales ni Release.


---

## Plan maestro — nuevas herramientas de audio/vídeo y edición multipista (2 de enero de 2027)

**Estado general: PLANIFICADO; no declarar implementado hasta revisar código, integrar por etapas y validar CI.** Se registra esta petición para conservar el alcance completo. Rama autorizada: `Remejoras-Cambios`. Se comprobó que no había ejecuciones de GitHub Actions activas ni en cola antes de esta actualización documental.

### Objetivo funcional

Añadir un estudio multimedia local, inspirado en las funciones de edición de InShot y en la mezcla DJ multipista, sin reemplazar ni romper las herramientas existentes. Reutilizar motores actuales cuando sea viable y evitar duplicar dependencias.

### A. Editor de vídeo

- [ ] Importar uno o varios vídeos locales mediante el selector de documentos de Android.
- [ ] Línea de tiempo visual con clips, vista previa, selección de posición y gestión de proyectos.
- [ ] Recortar inicio/final, dividir, eliminar, duplicar, reordenar y combinar fragmentos de varios vídeos.
- [ ] Cambiar orientación, rotar, redimensionar y exportar a proporciones horizontal, vertical y cuadrada.
- [ ] Añadir audio de fondo, sustituir o silenciar el audio original, ajustar volumen, sincronizar y aplicar fundidos.
- [ ] Añadir texto, imágenes superpuestas y filtros/efectos compatibles; considerar transiciones entre clips en una fase posterior.
- [ ] Mostrar progreso, tiempo transcurrido, tamaño estimado/final, errores y cancelación segura.
- [ ] Guardar el proyecto para continuar después y recuperar la exportación tras cierre o interrupción cuando sea posible.

### B. Compresión y conversión de vídeo

- [ ] Herramienta «Comprimir por tamaño objetivo»: introducir tamaño deseado en MB y estimar bitrate total, reservando presupuesto para audio y contenedor.
- [ ] Comprobar el tamaño exportado; si excede el objetivo, permitir un nuevo intento con parámetros ajustados cuando sea viable. No prometer un tamaño exacto si los límites de calidad o duración lo impiden.
- [ ] Perfiles de resolución (por ejemplo, 1080p/720p/480p), calidad/bitrate, frecuencia de cuadros y códec, limitados a las capacidades reales del dispositivo y del motor.
- [ ] Conversión de contenedor/códec, rotación y reducción de resolución; verificar que cambiar extensión sin recodificar nunca se presente como conversión real.
- [ ] Probar H.264, VP9, AV1 y formatos de audio según soporte efectivo del dispositivo, sin prometer codificación por hardware universal.
- [ ] Validar archivo de salida, duración, pistas y tamaño; no sustituir ni borrar el original sin confirmación explícita.

### C. Herramientas de audio

- [ ] Recortar, dividir, unir y reordenar fragmentos de audio.
- [ ] Ajustar volumen/ganancia, normalización cuando sea viable, fundidos de entrada/salida y silencios.
- [ ] Extraer audio de vídeo y reemplazar/mezclar la pista de audio de un vídeo.
- [ ] Convertir formatos compatibles, elegir calidad/bitrate y comprobar el resultado.
- [ ] Mostrar forma de onda, selección precisa, preescucha y posición de reproducción.
- [ ] Mantener separadas la edición normal de audio y la separación vocal por IA del Karaoke; no usar FFmpeg como fallback para la extracción instrumental de Karaoke.

### D. Mezclador DJ / estudio multipista

- [ ] Proyecto con varias pistas y clips de audio independientes, movibles y recortables.
- [ ] Mezclar fragmentos de canciones distintas para crear un mix; controlar ganancia/volumen por pista.
- [ ] Fundidos cruzados, fundidos de entrada/salida, panorámica estéreo y preescucha.
- [ ] BPM/tempo y cambio de tono; permitir cambiar tempo sin alterar necesariamente el tono cuando la biblioteca elegida lo permita.
- [ ] Alineación manual de compases y, si es viable, detección/estimación de BPM.
- [ ] Ecualización y efectos básicos, priorizando consumo bajo de CPU y memoria.
- [ ] Exportar mezcla final a formatos de audio compatibles; prevenir clipping y avisar si se produce saturación.
- [ ] Sincronizar pistas y previsualizar con rendimiento aceptable en el dispositivo de referencia de gama baja.

### E. Cola y resiliencia de procesamiento

- [ ] Cola secuencial de tareas para reducir presión de RAM y CPU; permitir cancelar una tarea sin corromper las demás.
- [ ] Progreso real cuando el motor lo exponga; distinguir entre progreso indeterminado y porcentaje calculado.
- [ ] Guardar estado/proyecto y limpiar archivos temporales o parciales en cancelaciones y fallos.
- [ ] Ejecutar trabajo prolongado en segundo plano con notificación cuando corresponda y respetando las restricciones de Android.
- [ ] Diagnóstico útil sin telemetría, servicios externos, URLs privadas, tokens ni datos sensibles en logs.
- [ ] Probar archivos dañados, sin permisos, de gran tamaño, con pistas ausentes y combinaciones incompatibles.

### F. Librerías candidatas — solo código abierto y auditoría previa obligatoria

| Componente | Uso previsto | Licencia/orientación | Decisión |
|---|---|---|---|
| AndroidX Media3 Transformer | Transcodificación, composición y efectos de vídeo compatibles con Android | Apache-2.0 | Candidata prioritaria; inspeccionar versión ya presente antes de añadir/actualizar. |
| FFmpeg ya integrado | Compresión avanzada, filtros, remux, concat/mezcla y conversiones no cubiertas por Media3 | LGPL/GPL según configuración y componentes compilados; algunos códecs pueden tener condiciones adicionales | Reutilizar la integración existente; auditar build flags, binarios y avisos legales. No añadir una segunda distribución redundante. |
| SoundTouch | Cambio de tempo/tono y velocidad para edición y mezclas | LGPL-2.1 según distribución del proyecto; confirmar versión y empaquetado concretos | Candidata para prototipo de audio/DJ; revisar obligaciones de enlace y redistribución. |
| Oboe | Reproducción/monitorización de baja latencia en C++ | Apache-2.0 | Opcional; integrar solo si ExoPlayer/AudioTrack no satisfacen la reproducción sincronizada requerida. |
| Media3/ExoPlayer y APIs Android existentes | Preescucha y reproducción de medios | Revisar licencia de la versión ya usada | Reutilizar antes de añadir otro reproductor. |
| Videomator (solo referencia técnica/UX) | Estudiar patrones de editor multipista, timeline y exportación | AGPL-3.0 indicada por el proyecto; confirmar estado/licencia actual | No añadir como dependencia ni copiar código sin análisis jurídico específico; preferir implementación propia si AGPL no encaja. |

**Reglas de licencias:** “repositorio público” no basta. Antes de incorporar cada dependencia registrar URL oficial, versión exacta, licencia de esa versión, dependencias transitivas, avisos/NOTICE, condiciones de distribución de binarios y situación de códecs/patentes. No incluir bibliotecas propietarias, SDK de publicidad/analítica, servicios de nube ni descargas obligatorias de modelos/códecs sin aprobación. No afirmar que todos los códecs sean libres solo porque FFmpeg lo sea.

### G. Arquitectura sugerida

- UI/Timeline propia en Compose; los proyectos y clips son metadatos editables, no copias de los medios originales.
- Capa de dominio con operaciones de edición independientes de UI; exportadores intercambiables Media3/FFmpeg según capacidad.
- Motor multipista de audio separado, con SoundTouch como candidato de DSP y Oboe solo si hace falta baja latencia.
- Reutilizar Room/DataStore existentes para proyectos, preferencias y cola si encaja con el esquema actual; inspeccionar primero para no duplicar almacenamiento.
- Mantener el original intacto, escribir a un archivo temporal y publicar el resultado solo después de validar la exportación.
- Diseñar perfiles de calidad y límites de memoria para dispositivos modestos; evitar cargar archivos completos en RAM.

### H. Orden propuesto

1. Auditar módulos, dependencias y licencias ya existentes (Media3, FFmpeg, MediaCodec, audio y almacenamiento); registrar inventario y oportunidades de reutilización.
2. Implementar/validar primero compresión de vídeo con tamaño objetivo, conversión y recorte sencillo.
3. Añadir recorte/unión de clips y audio de fondo con una exportación estable.
4. Añadir editor multipista y proyectos persistentes.
5. Prototipar mezcla DJ, BPM/tempo, cambio de tono, crossfade y exportación; decidir SoundTouch/Oboe a partir de pruebas.
6. Integrar cola/progreso/cancelación y pruebas de errores.
7. Realizar auditoría exhaustiva final de regresiones en Sniffer, NewPipe, yt-dlp, FFmpeg, Media3/LibVLC, biblioteca, descargas y Karaoke.

### I. Restricciones de aceptación

- Mantener toda modificación en `Remejoras-Cambios`; no modificar `main` ni crear ramas nuevas.
- No quitar ni rediseñar módulos existentes; cambios mínimos y compatibles.
- No ejecutar builds locales ni Release. Validar con GitHub Actions en Debug, JVM, Robolectric y análisis estático según el workflow.
- No hacer commits de código/documentación mientras haya Actions activa o en cola.
- Actualizar este maestro con archivos tocados, commit, CI y resultado de cada etapa.
- El éxito de CI no sustituye pruebas físicas en el Samsung Galaxy A7 2018 / Android 10; medir tiempos, memoria y estabilidad en dispositivo real.
- Este registro es una especificación de alcance; ninguna casilla se considera terminada hasta que haya evidencia de implementación y validación.

### J. Registro de esta actualización documental

- Rama verificada: `Remejoras-Cambios`.
- HEAD base verificado: `7ec34ea91f52a33e05ec71cd3b53633ca733d9d6`.
- Última CI consultada antes de la escritura: #656, run `53249229371`, finalizó `success`; la CI #655, run `53248281270`, también finalizó `success`.
- Cambio de esta sección: solo documentación del alcance solicitado; no se modificó código funcional, no se ejecutó build local ni Release.
- La escritura documental genera un nuevo commit y su propia CI; no se considerará validada por las ejecuciones anteriores.


## Auditoría de herramientas de audio/vídeo existentes — 2 de enero de 2027

**Estado: auditoría estática inicial completada; no se modificó código funcional.** Revisión realizada en la rama `Remejoras-Cambios`, HEAD base `a89e70fba524e5b2bce502991ad1934b7b5ce602`. La última ejecución consultada fue CI #657 (`53250100514`), finalizada `success`; no había ejecuciones activas/en cola al registrar este informe. La CI verde valida ese commit anterior, no este nuevo registro documental ni las funciones multimedia en un dispositivo real.

### Inventario observado

- **Reproducción:** están declarados Media3/ExoPlayer y LibVLC. `SmartPlayerStrategy` envía archivos locales a LibVLC, streams HTTP/HTTPS/RTMP/RTSP y HLS a Media3, y manifiestos DASH a LibVLC; la preferencia manual prevalece. Existe prueba unitaria para esas decisiones, pero no equivale a comprobar códecs, streams autenticados o estabilidad física.
- **Recorte:** existe `MediaTrimmerEngine` y UI `MediaTrimmerSheet`. Es una operación de un único intervalo inicio/fin, no un editor de timeline multipista. Permite seleccionar motor FFmpeg/Media3 según preferencias y fallback. El camino FFmpeg usa `-c copy` para recorte de vídeo/audio general, lo que evita recodificar pero puede limitar precisión en límites de fotograma/clave y compatibilidad según el contenedor/códec. No se observó en el código revisado una herramienta de compresión por tamaño objetivo ni un flujo de conversión configurable por perfiles.
- **Extracción de audio:** el recorte puede generar audio desde vídeo; el camino primario configurado para extracción es FFmpeg y Media3 es fallback opcional. Esto es edición multimedia general, no debe conectarse como fallback al separador vocal IA de Karaoke.
- **Efectos de audio:** `PlexohAudioEffectsManager` administra Equalizer y BassBoost de Android ligados a una sesión de reproducción. Son efectos de escucha en reproducción; no se encontró evidencia en este inventario de renderizar esos efectos dentro de un archivo exportado, ni de forma de onda, edición no destructiva, mezcla multipista, BPM/tempo, pitch-shift o crossfade de proyecto.
- **DLNA:** existe `DlnaCompatibilityTranscoder` para compatibilidad de reproducción/streaming. No es un editor general ni demuestra por sí solo la disponibilidad de una función de transcodificación elegible por el usuario.
- **Miniaturas:** `VideoThumbnailExtractor` ya separa directorios de audio/vídeo/imágenes, valida que la salida JPEG sea decodificable y acota la copia de URI de contenido. Hay pruebas Robolectric para esas utilidades. Falta validar en dispositivo y con archivos reales el recorrido completo reescaneo → metadatos/miniatura → biblioteca, especialmente VP9/AV1 y URI `content://`.
- **Información técnica:** `MediaTechnicalInfoExtractor` lee metadatos locales cuando Android puede exponerlos; eso es inspección, no conversión ni prueba exhaustiva de soporte de codecs.
- **Dependencias:** Media3 Transformer 1.5.1 ya está declarado; también están declarados `youtubedl-android:library` y `:ffmpeg` 0.18.1, LibVLC 3.6.5 y NewPipe Extractor v0.27.1. No se observó SoundTouch ni Oboe en el catálogo de dependencias revisado. La declaración de dependencias no demuestra por sí sola qué codecs/flags FFmpeg contiene ni la licencia exacta de los binarios redistribuidos; esto sigue pendiente de inventario de licencias/artefactos.
- **Pruebas existentes vistas:** hay pruebas para estrategia de reproductor y validación de miniaturas. No se confirmó en esta revisión una matriz de pruebas de exportación que cubra límites exactos, archivos dañados, espacio insuficiente, cancelación, pistas ausentes, tamaño objetivo, salida reproducible y codecs de hardware/software.

### Hallazgos y prioridad

1. **Prioridad alta — seguridad y resiliencia de exportación:** revisar límites de duración reales contra la duración de origen, temporales y limpieza, permisos/URI, espacio disponible, validación de salida y comportamiento ante cancelación/fallo. El motor FFmpeg cancela el proceso desde la coroutine, pero se debe verificar la ruta completa y agregar timeout explícito para operaciones que puedan quedar bloqueadas.
2. **Prioridad alta — precisión del recorte:** documentar que `-c copy` puede no cortar en un punto exacto cuando depende de keyframes; diseñar pruebas y decidir cuándo ofrecer recodificación compatible, sin convertir silenciosamente ni elevar consumo de memoria.
3. **Prioridad alta — soporte real de exportación:** confirmar capacidades del Media3 Transformer/MediaCodec por dispositivo y formato; no inferir soporte AV1/VP9 de que el reproductor pueda decodificarlos. Validar salida con pistas/duración/tamaño.
4. **Prioridad alta — licencias de binarios:** auditar paquete FFmpeg, flags de compilación, códecs incluidos, avisos y obligaciones de redistribución antes de ampliar su uso.
5. **Prioridad media — miniaturas y biblioteca:** añadir/confirmar prueba de integración para reescaneo y URI de contenido; ejecutar casos reales VP9/AV1 en el Samsung de referencia.
6. **Prioridad media — nueva edición:** reutilizar primero Media3 Transformer para un prototipo acotado de compresión/conversión/recorte; después diseño de clips/proyectos. Mantener el motor de mezcla multipista separado de efectos de reproducción y de Karaoke IA.
7. **Prioridad media — rendimiento:** medir tiempo, temperatura/memoria y tamaño de salida en el Samsung Galaxy A7 2018 antes de seleccionar FFmpeg/Media3 para cada operación.

### Conclusión de alcance

Ya existen reproductores, extracción/descarga, efectos de reproducción, recorte de un intervalo, compatibilidad DLNA y herramientas de miniaturas/metadatos. **No se considera implementado** el editor estilo InShot, el compresor por tamaño objetivo, la conversión configurable de vídeo/audio, la edición multipista, el mezclador DJ ni los efectos renderizados en archivos. No se añadió dependencia nueva ni se modificó código funcional en esta auditoría.

### Próxima etapa

Antes de integrar funciones nuevas, revisar el resto de `MediaTrimmerEngine` y `DlnaCompatibilityTranscoder` para verificar timeout/cancelación, precisión, validación de salida y publicación atómica; luego añadir pruebas específicas mínimas. Después realizar auditoría de licencias FFmpeg y reutilización de Media3 Transformer. Mantener las restricciones del plan multimedia: solo `Remejoras-Cambios`, sin builds locales ni Release y sin commits mientras Actions esté activa/en cola.


## Segunda pasada de auditoría multimedia: recorte y DLNA — 2 de enero de 2027

**Estado: revisión estática ampliada completada; no se cambió código funcional.** Base: rama `Remejoras-Cambios`, HEAD previo `21ddc62e9fc263485b5f1e2019c5c1ee4f6b3b85`. CI #658 (`53259563399`) finalizó `success` para ese commit documental. No había ejecuciones activas/en cola antes de este registro. Esta auditoría es estática: los riesgos señalados requieren pruebas específicas antes de declararlos reproducidos.

### Hallazgos nuevos de prioridad alta

1. **Recorte sin validar el intervalo contra la duración del medio:** `MediaTrimmerEngine.trimMedia` normaliza inicio a cero y fin a, como mínimo, inicio + 500 ms, pero en el fragmento revisado no comprueba que inicio/fin estén dentro de la duración real. Puede provocar errores de exportación o resultados más cortos que los solicitados. Agregar validación de duración y casos de origen sin duración/metadatos legibles.
2. **No hay timeout global visible en los dos motores de recorte:** el proceso FFmpeg espera salida y código de terminación, con cancelación ligada a la coroutine, pero no se observa límite temporal explícito. Media3 Transformer también espera callbacks sin timeout de operación. Añadir timeout cancelable y limpieza garantizada; no introducir timeouts arbitrarios sin considerar archivos grandes/dispositivo lento.
3. **Corte por copia de flujos:** FFmpeg usa `-ss` antes de `-i` y `-c copy` para recorte general. La posición exacta depende del índice/keyframes y del contenedor; no prometer precisión de fotograma. Definir/pruebar política de recodificación opcional o informar la limitación.
4. **Copia de URI content:// en DLNA sin límite de tamaño:** `DlnaCompatibilityTranscoder.prepareCompatibleFile` copia la entrada con `input.copyTo(output)` a `cacheDir` sin límite de bytes, comprobar espacio disponible o cancelación dentro del bucle. En archivos grandes puede consumir todo el almacenamiento de caché. Debe usar copia acotada, revisar espacio disponible y borrar el temporal si la copia falla.
5. **Timeout y cancelación de transcodificación DLNA:** `runTranscodeLocked` drena el stdout/stderr y espera `waitFor()` sin timeout explícito. `cancelActiveTranscode()` cancela mediante una referencia global `activeProcess`; la asociación entre una petición concreta y el proceso activo no se identifica por trabajo, por lo que hay que probar carreras entre llamadas concurrentes/cancelación. La salida se acepta si el proceso retorna 0 y el archivo no está vacío; no se valida que contenga pistas decodificables/duración razonable.
6. **Temporales DLNA:** las entradas `dlna_src_*.tmp` permanecen en caché hasta la limpieza de archivos antiguos; añadir `finally` para limpiar el temporal de la petición una vez completado el transcode, sin borrar archivos que otra petición aún utilice.

### Hallazgos de prioridad media

- `MediaTechnicalInfoExtractor` clasifica `file://` con `removePrefix("file://")` en vez de normalizar URI y decodificar espacios/escapes; puede no leer correctamente rutas con espacios o caracteres escapados. Unificar la normalización con utilidades URI seguras y añadir pruebas para ruta absoluta, `file://` con espacios, `content://` y permisos revocados.
- El extractor técnico oculta excepciones de `MediaExtractor` y `MediaMetadataRetriever` y devuelve valores por defecto. Es tolerante, pero la interfaz debe distinguir “no disponible/no compatible” de valores cero cuando sea importante para la conversión.
- El archivo DLNA en caché se reutiliza por hash de ruta y `lastModified`, comprobando únicamente que exista y no esté vacío. Para evitar resultados incompletos/caducados, considerar un marcador de finalización o validar el contenedor antes de reutilizarlo.
- El transcodificador fuerza H.264/libx264 + AAC y parámetros de perfil/CRF, pero no se ha confirmado que el binario distribuido contenga `libx264`. Si no está disponible, la transcodificación falla y se devuelve el original; la experiencia de usuario debe indicar explícitamente que no se pudo convertir en lugar de dar por hecho que el archivo ya es compatible.
- Miniaturas: ya hay validación de JPEG y tamaños de decodificación reducidos en validación; todavía falta prueba de integración en archivos de vídeo/audio reales y del recorrido completo de reescaneo. No se ha demostrado que los problemas de VP9/AV1 estén resueltos en el teléfono.

### Elementos que sí están presentes

- El recorte elimina la salida temporal tras errores/finalización y propaga `CancellationException`; el camino FFmpeg destruye el proceso ante cancelación y ante fallos de lectura/callback.
- Media3 Transformer tiene listener de finalización/error, progreso y llamada a `cancel()` al cancelar la coroutine.
- DLNA serializa la transcodificación con `Mutex`, drena la salida del proceso para evitar bloqueo de tubería y elimina el archivo de salida si el proceso falla.
- Los tests vistos de miniaturas validan límites de copia, directorios distintos y JPEG corruptos/truncados. No cubren los casos de integración anteriores.

### Orden de corrección recomendado (no ejecutado todavía)

1. Añadir pruebas deterministas para límites de recorte, cancelación/timeout y limpieza de temporales.
2. Corregir copia de URI DLNA para acotarla y limpiar siempre; definir semántica de cancelación por petición y timeout.
3. Validar salidas exportadas (pistas/duración/formato cuando se pueda) antes de publicar/reutilizar.
4. Normalizar URI en información técnica y verificar con tests de espacios/escapes/permisos.
5. Auditar licencia/configuración efectiva del FFmpeg distribuido y disponibilidad de `libx264`/AAC.
6. Solo tras esos controles, empezar compresión por tamaño objetivo y conversión con Media3 Transformer; mantener intacta la extracción instrumental de Karaoke IA y las funciones Sniffer/NewPipe/yt-dlp.

No se modificaron módulos funcionales, dependencias ni configuración de build en esta pasada. Mantener la rama `Remejoras-Cambios`; no builds locales ni Release, y no commits mientras Actions esté activa/en cola.


## Auditoría exhaustiva continuada — 2 de enero de 2027 (pasada de seguimiento)

**Rama:** `Remejoras-Cambios`. **Estado:** auditoría en curso; esta actualización documenta evidencia estática y no afirma que los riesgos se hayan reproducido. Se comprobó que las últimas ocho ejecuciones visibles de Actions en esta rama estaban completadas; la #659 (`53261727764`) está cancelada. No se lanzó una ejecución nueva.

### Shield / prueba JVM bloqueada

- La prueba `RealShieldFilterProviderTest.trackerExplicitScriptPatternDoesNotBlockFirstPartyResource` quedó registrada como `STARTED` y no emitió `PASSED` ni `FAILED` antes de la cancelación de la ejecución #659. No es correcto considerar esta prueba aprobada ni concluir que su método sea la causa raíz.
- `RealShieldFilterProvider` inicia una `CoroutineScope(SupervisorJob() + Dispatchers.IO)` en el constructor y en `init` lanza tareas para cargar allowlist/reglas y programar sincronización automática. `release()` cancela el scope. La prueba crea y cierra Room in-memory por caso y usa preferencias/directorio `shield_rules` compartidos dentro del contexto Robolectric. Esto justifica revisar carreras de inicialización, limpieza y estado compartido, pero todavía no demuestra una carrera.
- `applyProtectionMode(STRICT)` delega en `updateConfig`; la URL de primera parte de la prueba no requiere una consulta de red en el propio `evaluateTrackerRequest`. Se debe inspeccionar `updateConfig`, el método de evaluación completo, el XML de resultados y los hilos del worker antes de proponer una corrección.
- El workflow tiene `timeout-minutes: 20` para el job JVM y ejecuta `testDebugUnitTest --continue --no-configuration-cache --max-workers=1`. En la ejecución cancelada el test anterior de la misma clase terminó correctamente; la siguiente no produjo resultado. No se debe debilitar ni eliminar la prueba para acelerar CI.

### Sniffer: detección frente a filtros visuales

- `SnifferScreen.kt` presenta chips de `SnifferMediaTypeFilter` (ALL y categorías); `SnifferViewModel.groupedStreams` combina el flujo `detectedStreams` con configuración de filtros y aplica `RealStreamSnifferEngine.filterStreams`. Esto demuestra filtrado de presentación, no un interruptor de activación del detector.
- En `RealStreamSnifferEngine.inspectNetworkRequest`, la petición se analiza y se añade a `_detectedStreams`; si es HLS/DASH, también puede lanzar `inspectManifestResolutionsAsync`. No se observó en el camino inspeccionado una configuración de categorías habilitadas que impida la detección antes de analizar y registrar recursos.
- **Requisito pendiente de implementación/verificación:** apagar una categoría debe detener su detección activa, eliminar resultados existentes de esa categoría y evitar que tareas asíncronas en vuelo los vuelvan a insertar; al reactivar, respetar el requisito de actualización de página/full detection. Deben agregarse pruebas de apagado, limpieza, carrera de manifest async y preservación de otras categorías. Los filtros de calidad/formato/duración deben seguir siendo filtros de presentación independientes.
- Mantener pendiente la configuración de perfiles de detección por dominio (p. ej. audio en un dominio y vídeo/imágenes en otro) y la auditoría del puente WebView, redirecciones, credenciales, HLS/DASH y envío a Chromecast.

### Biblioteca y descargas: precisión de la auditoría

- En la versión actual revisada de `RoomLibraryRepository`, `enqueueDownloadPersisted` guarda `sourceUrl`, plataforma calculada desde esa URL, categoría y metadatos de la descarga; la fila queda persistida antes de pedir a WorkManager que programe el trabajo. Si el enqueue falla, conserva la fila para recuperación. Esto es una protección existente, no prueba por sí sola de que cada descarga completada produzca exactamente un elemento de biblioteca.
- En `LibraryViewModel` actual se mapea `entity.pageUrl` a `WatchLaterItem.pageUrl`; por tanto, la afirmación antigua de que ese mapeo siempre escribe una URL vacía debe tratarse como no verificada en el estado actual. Aún falta seguir el origen de `pageUrl` desde la detección/descarga hasta la entidad y probar enlaces originales, deduplicación y exportación genérica de enlaces.
- Sigue pendiente verificar que los chips de plataforma vacíos no aparezcan, que el reescaneo de la carpeta sea idempotente, que los archivos fallidos/incompletos no se publiquen y que las miniaturas de VP9/AV1/audio se regeneren después del reescaneo.

### Recorte y DLNA: confirmación estática de riesgos

- `MediaTrimmerEngine.trimMedia` limita el inicio a cero y fuerza una duración mínima de 500 ms, pero en el fragmento inspeccionado no valida inicio/fin contra la duración real del medio. No se observó timeout global explícito para toda la operación. FFmpeg con `-ss` previo a `-i` y `-c copy` no garantiza precisión de fotograma.
- `DlnaCompatibilityTranscoder.prepareCompatibleFile` copia `content://` a caché con `input.copyTo(output)` sin límite explícito, comprobación de espacio ni cancelación dentro del bucle. `runTranscodeLocked` usa `waitFor()` sin timeout visible y valida salida por código cero/archivo no vacío. La cancelación se realiza mediante una referencia compartida `activeProcess`; hay que probar su semántica con peticiones concurrentes.
- El temporal `dlna_src_*.tmp` se limpia por una rutina de antigüedad/tamaño, no necesariamente al finalizar cada petición. Confirmar limpieza inmediata segura y no borrar un archivo todavía en uso.
- Estos puntos siguen siendo hallazgos de revisión estática; falta añadir pruebas deterministas de timeout/cancelación, espacio insuficiente, fallos de copia, validez de pistas y archivos temporales.

### Próximas tareas priorizadas

1. Investigar la causa raíz del test JVM con reportes y análisis de `updateConfig`/evaluación/initialization; no cambiar la lógica de producción ni desactivar pruebas sin evidencia.
2. Diseñar pruebas de engine para interruptores de categorías del Sniffer y evitar repoblación asíncrona.
3. Completar el recorrido de `pageUrl`, exportación de enlaces y deduplicación de descargas/biblioteca.
4. Añadir pruebas de límites, timeout/cancelación y limpieza para recorte y DLNA.
5. Continuar la auditoría del puente del navegador, HLS/DASH, Chromecast, miniaturas y herramientas multimedia; registrar aparte los riesgos no reproducidos.

**Restricciones vigentes:** no usar `main`, no crear ramas, no hacer builds locales, no ejecutar Release, no usar FFmpeg para extracción instrumental de Karaoke IA, preservar NewPipe/yt-dlp y las funciones existentes, y no escribir código/commits mientras Actions esté activa o en cola.


## Corrección agrupada — exportación del Sniffer y continuidad de auditoría (2 de enero de 2027)

- **Rama:** `Remejoras-Cambios`; base revisada: `6f4565e2cf24455795e6dcd50629b38e6667f0a9`, CI #660 correcta.
- **Corrección aplicada:** en `SnifferViewModel.exportSelectedToUri()`, la apertura del destino de exportación ahora falla explícitamente si `ContentResolver.openOutputStream(uri)` devuelve `null`. Antes, el bloque podía considerarse exitoso sin haber escrito contenido. La escritura usa UTF-8 explícitamente.
- **Alcance:** cambio puntual; no modifica filtros, detección de medios, cola de descargas ni otros exportadores.
- **Validación pendiente:** ejecutar el flujo Debug Test en GitHub Actions y añadir/confirmar una prueba de regresión para destino no disponible. No se ejecutó build local ni Release.
- **Auditoría en curso:** revisar el control de detección por categoría del Sniffer, tareas asíncronas de inspección HLS, contexto de peticiones WebView emergentes, concurrencia de descargas parciales, rutas de recorte, límites de memoria para carátulas y compatibilidad DLNA. Los riesgos estáticos no se consideran defectos confirmados hasta probarlos.
- **No modificar sin pruebas adicionales:** política global HTTP/mixed-content, aislamiento de cookies de incógnito y URL de página de elementos de biblioteca; requieren verificar compatibilidad y semántica antes de corregir.


## Diagnóstico acotado del atasco JVM — 2 de enero de 2027

- **Estado previo verificado:** rama `Remejoras-Cambios`, HEAD `10a19b31151bdff3b9c72f8bae73db3816348cc7`. La ejecución #661 (`53290428257`) está terminada como `cancelled`; Robolectric, Lint/análisis estático y APK Debug finalizaron correctamente. No hay ejecución activa en el listado consultado.
- **Problema:** el log de JVM se detuvo en `RealShieldFilterProviderTest > youtubeVideoAdPatternRequiresYouTubeOrGoogleVideoHost STARTED`, sin `PASSED` ni `FAILED`. El hecho no identifica por sí solo si se atasca el cuerpo del test, el setup/teardown o el worker de Gradle.
- **Cambio de diagnóstico:** se añade un límite JUnit de 30 segundos solo a esta prueba y marcadores de fase alrededor de `applyProtectionMode`, `evaluateVideoAdRequest` y la aserción. La prueba y su expectativa funcional se conservan; no se omite ni se debilita. Los marcadores permiten localizar la última fase completada en el próximo log.
- **Límite de la corrección:** esto acota el tiempo del método y mejora la evidencia, pero no se declara una causa raíz ni una corrección de producción confirmada. Si el atasco ocurre en `@Before`, `@After` o fuera del hilo de prueba, se deberá instrumentar ese ciclo por separado según los logs.
- **Validación:** pendiente de la ejecución GitHub Actions que genere este cambio. No se ejecutó build local ni Release. No iniciar una segunda ejecución mientras la nueva CI esté activa.


## Resultado de validación — diagnóstico JVM (CI #662, 2 de enero de 2027)

- **Commit validado:** `625047cb42b2de7ca5282a6ccdf2d62ea81b460b`.
- **Ejecución:** [Debug Test #662](https://github.com/cdg3888/Plexoh-F2/actions/runs/53304723869), concluida con éxito.
- **Jobs:** Pruebas Unitarias (JVM) = success; Pruebas Robolectric = success; Lint y Análisis Estático = success; Compilar APK Debug = success; Release = skipped según la configuración prevista.
- **Evidencia clave:** `youtubeVideoAdPatternRequiresYouTubeOrGoogleVideoHost STARTED` seguido de `PASSED`; el job JVM informa `BUILD SUCCESSFUL in 4m 52s`. En esta ejecución el atasco no se reprodujo.
- **Conclusión prudente:** el límite y los marcadores de diagnóstico no alteraron la expectativa funcional y la prueba pasó. Esto no demuestra la causa del atasco anterior ni garantiza que no vuelva a ocurrir. Mantener la prueba; si se repite, recopilar log completo y fases antes de modificar producción.
- **Siguiente prioridad:** continuar auditoría exhaustiva por lotes empezando por interruptores de detección por categoría del Sniffer y la carrera de inspección asíncrona HLS/DASH; después verificar flujo de URL original/deduplicación de biblioteca, límites/cancelación de recorte y DLNA, y puente WebView. Hacer cambios mínimos respaldados por pruebas, preservar funciones existentes y no tocar el tema de fotos como material de investigación.
- **Restricciones:** rama `Remejoras-Cambios`; sin build local ni Release; no iniciar trabajo de escritura mientras haya CI activa o en cola.
