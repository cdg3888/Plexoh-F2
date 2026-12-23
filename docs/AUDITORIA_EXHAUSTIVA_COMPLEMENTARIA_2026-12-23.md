# Auditoría exhaustiva complementaria de Plexoh-F2

**Fecha:** 2026-12-23  
**Rama revisada:** `Remejoras-Cambios`  
**HEAD revisado:** `7db78aa1ba219cc39bd4dbc35eb67ad21b9ce637`  
**Alcance:** revisión estática del árbol, workflows, proxy/caché de reproducción, actualización de app, normalización de URLs, diagnósticos, servidor LAN, Gradle/ABI y cobertura visible. No se publicaron Releases, no se ejecutó el workflow de limpieza y no se modificó código funcional.

## Resumen ejecutivo

La CI #257 terminó con éxito: [run 51212017223](https://github.com/cdg3888/Plexoh-F2/actions/runs/51212017223). Es una validación de los jobs ejecutados (pruebas JVM, Lint/análisis, Robolectric y Debug), no una prueba de Release ni de funcionamiento físico.

La comparación GitHub de `main` contra esta rama indica que `Remejoras-Cambios` está **282 commits por delante y 20 por detrás**; las ramas están divergidas. No debe hacerse merge ni copiar cambios de forma masiva sin una revisión funcional por archivo.

### Prioridades

1. **Alta — publicación accidental posible:** dos workflows de ejecución manual tienen `publish_release: default: true`, permiso `contents: write` y publican si se selecciona `apk-release` o `todo-completo` y los secretos de firma están configurados. No se ejecutaron.
2. **Alta — firma no obligatoria en workflows de distribución:** `All in One.yml` y `Apk Debug Release & Test.yml` continúan si `apksigner` falla (`|| true`) o si no está instalado. El workflow `release-apk.yml` también continúa si no encuentra `apksigner`. El workflow `Validación completa sin publicar.yml` sí falla cuando no puede verificar la firma.
3. **Alta — credenciales en proxy:** el proxy elimina Cookie/Authorization de `baseHeaders` al cruzar de origen cuando exige token, pero combina después `perUrlHeaders[targetUrl]`. El filtro final `isForwardableHeader` solo valida lista/nombre y no comprueba el origen; puede volver a introducir credenciales. Falta demostrar la ruta concreta de explotación en reproducción real, pero la omisión de política por origen en el código está confirmada.
4. **Alta — WebView JavaScript bridge:** el hallazgo previo sobre `PlexohShieldBridge` expuesto a páginas cargadas sigue pendiente de mitigación/prueba de origen. No se afirma robo de cookies demostrado.
5. **Media-alta — actualizador:** el fallback por página web puede devolver una URL HTML de Releases como si fuera URL de APK. El worker también devuelve éxito ante errores de consulta y registra versión notificada antes de comprobar el permiso de notificaciones.
6. **Media — estabilidad/RAM:** playlist HLS completa convertida a String y luego a bytes; transferencias Blob grandes en WebView; `largeHeap=true`; FFmpeg/ONNX y varias ABI sin prueba física por ABI.
7. **Media — calidad de CI:** detekt, ktlint y cobertura están configurados como no bloqueantes en parte de la CI. Una CI verde no demuestra que esos análisis estén limpios ni que la cobertura alcance un umbral.

## Hallazgos detallados

### A. Workflows y cadena de distribución

- `.github/workflows/All in One.yml`: `publish_release.default=true`, `permissions.contents=write`, y paso de publicación cuando `inputs.publish_release == true`. El selector manual ofrece `apk-release` y `todo-completo`; si hay secretos de firma, una ejecución manual puede publicar un Release por omisión. **Confirmado por YAML; no se ejecutó.**
- `.github/workflows/Apk Debug Release & Test.yml`: mismo patrón de publicación por defecto y permiso de escritura.
- En ambos workflows, `apksigner verify ... || true` ignora una firma inválida; si no encuentra `apksigner`, solo emite advertencia y sigue. No es una verificación obligatoria.
- `.github/workflows/release-apk.yml`: limita el job a `refs/heads/main`, pero el push elegible a `main` publica automáticamente un Release. El paso de firma solo verifica cuando encuentra `apksigner`; si falta, sigue. La intención de publicar automáticamente debe ser deliberada y documentada.
- `.github/workflows/Validación completa sin publicar.yml`: tiene `contents: read`, no crea Release y falla si no encuentra `apksigner`. Es el modelo más seguro para validar distribución sin publicar; actualmente compila/verifica solo Release móvil, no TV ni todas las ABI.
- La CI principal configura `contents: read`, una mejor opción de mínimo privilegio. Los workflows que compilan Debug también conservan `contents: write` aunque no necesitan escribir en el repositorio salvo la publicación.
- `detekt.ignoreFailures=true`, `ktlint.ignoreFailures=true` y pasos con `continue-on-error: true` hacen que los avisos de estilo/cobertura no bloqueen la CI. Separar «ejecución correcta» de «calidad sin incidencias» y publicar umbrales explícitos.
- `Validación completa sin publicar.yml` usa versiones anteriores de varias acciones (`checkout@v4`, `setup-gradle@v4`, `cache@v4`, `upload-artifact@v4`) frente a los workflows actualizados. No es un fallo funcional confirmado, pero aumenta divergencia y carga de mantenimiento.
- Los workflows fijan `GRADLE_OPTS=-Dorg.gradle.jvmargs=-Xmx2560m...` en ciertos pasos/archivos, mientras `gradle.properties` declara `-Xmx3584m`. Este override puede hacer que la compilación use un heap menor al esperado y reintroducir OOM en Release. Confirmar el valor efectivo en los logs antes de ajustarlo.
- `Cancelar y Limpiar.yml` puede cancelar ejecuciones y borrar runs/cachés; debe mantenerse como operación manual protegida. No se ejecutó.
- Los nombres de acciones no están todos alineados entre workflows; normalizar solo tras validar compatibilidad y evitar cambios simultáneos de lógica de release.

### B. Proxy HLS/DASH y cabeceras

- `LocalStreamHeaderProxy` usa token solo cuando `requireAccessToken=true`; el modo LAN usa token y se liga a `0.0.0.0`, pero los consumidores deben comprobar que todo uso con interfaz LAN exige token.
- En modo con token, se filtran `Cookie` y `Authorization` de `baseHeaders` cuando el destino cambia de origen. Luego se mezclan los encabezados específicos de URL y `isForwardableHeader` permite esos nombres desde `LAN_CAST_HEADERS` sin comprobar si el origen del encabezado coincide con `rootOrigin`. Aplicar una única política de origen después de combinar todos los encabezados y también revisar redirecciones HTTP.
- OkHttp sigue redirecciones; la comprobación actual de origen se realiza sobre el URL objetivo inicial, no sobre cada salto efectivo de redirección. Se necesitan pruebas de redirección a otro host con Cookie/Authorization y política explícita para el destino final.
- El proxy reescribe playlists HLS en memoria usando `body.string()`, luego genera bytes y responde con Content-Length nuevo. No existe un límite de tamaño de playlist visible en este camino. Añadir límites de bytes/tiempo y pruebas de playlists grandes/concurrencia.
- Para respuestas no HLS, el proxy puede anunciar `Accept-Ranges: bytes` si el upstream no lo declara. Debe comprobarse que las peticiones Range y Content-Range sean consistentes; un encabezado anunciado no garantiza que el servidor remoto soporte seek.
- `extractTargetUrl` limita destinos a URLs previamente registradas, lo cual reduce el riesgo de proxy abierto; mantener pruebas de token inválido, URL no registrada, host distinto, claves HLS, segmentos, HEAD, OPTIONS, Range y cierre/cancelación.
- La prueba `CastAndProxyTest` valida CORS, tipo de contenido y reescritura HLS, pero no cubre fuga de credenciales por origen ni redirecciones. **Cobertura insuficiente confirmada por los tests visibles.**
- `PlexohMediaCache.sanitizePlaybackHeaders` excluye cabeceras de transporte, pero conserva Cookie/Authorization y habilita redirecciones cross-protocol. No demuestra por sí solo fuga; probar Media3 con playlist/segmentos/redirects de orígenes múltiples y aplicar cabeceras dinámicas por URL si hace falta.

### C. Actualizador de aplicación

- `GitHubAppUpdateManager.checkForUpdate()` usa la página `/releases/latest` como fallback si la API falla por límites. Cuando detecta una etiqueta mayor, crea `AppReleaseUpdate` con `apkUrl` igual a la página HTML, no a un asset APK. El consumidor puede intentar descargar HTML como APK. **Defecto lógico confirmado por el código; falta test de regresión.**
- El selector de asset cae finalmente en el primer archivo con extensión APK aunque no coincida con flavor ni ABI. Puede ofrecer APK incompatible si la Release mezcla variantes. Preferir coincidencia exacta y, si no existe, ofrecer la página de Releases en UI sin tratarla como descarga directa.
- La validación de URL exige HTTPS y host permitido en el enlace inicial, pero deben probarse redirecciones finales del CDN y la integridad del archivo descargado. SHA-256 es opcional si el Release no publica digest; sin digest no hay comprobación criptográfica de integridad contra un hash esperado.
- `AppUpdateCheckWorker` registra timestamp y devuelve `Result.success()` si `checkForUpdate()` devuelve fallo; un error transitorio no activa retry. También guarda `lastNotifiedAppVersion` antes de verificar permiso de notificaciones; con permiso denegado puede no mostrar aviso y no volver a notificar esa versión. Tests faltantes para error transitorio, permiso denegado, actualización pendiente y reintento.
- La versión semántica se convierte a versionCode mediante `major * 1_000_000 + minor * 1_000 + patch`. No se ve restricción de minor/patch a menos de 1000; componentes grandes pueden colisionar entre versiones distintas. Añadir validación de límites o una codificación de versionCode sin colisiones.

### D. URL compartidas y normalización

- `extractAllHttpUrls` analiza todo el texto con regex y no establece límites explícitos visibles de longitud de texto, número de URLs o tamaño de cada URL. Entrada muy grande puede consumir CPU/memoria y crear muchas solicitudes posteriores. Añadir límites de entrada, número de candidatos y longitud.
- `resolveShortShareUrl` sigue redirecciones HTTP(S) para candidatos de redes sociales. El host final puede diferir del inicial; no se observa una política explícita de bloqueo de loopback, IP privada, link-local o destinos internos. No se afirma SSRF explotable en la arquitectura Android, pero debe probarse y limitarse para evitar solicitudes a destinos no previstos.
- La validación de host de los motores de descarga que usan `contains` en vez de parsear hostname exacto puede aceptar dominios engañosos; reemplazar por parsing URI, host exacto/subdominios permitidos y pruebas como `youtube.com.example.org`.
- Las pruebas actuales cubren deduplicación y una redirección canónica, pero no límites, host inesperado, redirección a IP privada, URLs malformadas o cadenas enormes.

### E. WebView, privacidad y diagnósticos

- El puente `PlexohShieldBridge` expone métodos nativos a JavaScript de las páginas WebView. Verificar si cada método sensible valida origen confiable y contexto de navegación; evitar exponer operaciones de descarga/reproducción/archivo a cualquier página arbitraria. Limitar el tamaño y concurrencia de Blob; los límites actuales permiten entradas muy grandes y picos de memoria.
- `android:usesCleartextTraffic=true` permite HTTP en claro globalmente. Puede ser necesario para streams/sitios heredados, pero credenciales y contenido HTTP pueden observarse o modificarse en tránsito. Inventariar usos antes de restringir por Network Security Config; no cambiar sin pruebas de compatibilidad.
- `android:largeHeap=true` no corrige fugas y puede enmascarar presión de RAM. Medir con memoria baja, ONNX, WebView, listas HLS y descargas simultáneas.
- `file_paths.xml` expone rutas amplias a través de FileProvider: Download, todos los archivos externos específicos de la app y todo el directorio interno `files/`. El provider no está exportado y requiere grants, mitigación importante; auditar todos los callsites para no emitir URI de archivos internos arbitrarios.
- Los archivos de backup excluyen bases de datos, preferencias y archivos tanto para nube como transferencia de dispositivo. Es privacidad restrictiva, pero biblioteca, cola y preferencias no se restaurarán; confirmar intención del producto.
- `DiagnosticLogger` persiste mensajes, excepciones, stack traces, ubicación de clase/método y resumen de dispositivo; algunos mensajes pueden contener rutas/títulos/URLs. Los informes pendientes se guardan en JSON en almacenamiento interno y el envío a GitHub incluye resumen de dispositivo, ubicación, mensaje y stacktrace. No se envían automáticamente según el código revisado, pero el usuario debe tener una vista previa/consentimiento explícito y redacción de datos personales/URLs/tokens antes de compartir.
- `GitHubIssueReporter` recibe token como argumento y lo manda en Authorization. No se observó un token incrustado en este archivo. Revisar dónde se solicita/almacena el token, que no se registre nunca en logs y que el error HTTP no incluya datos sensibles de respuesta. Además, la operación está envuelta en `runCatching` dentro de `withContext`; como `runCatching` captura también `CancellationException`, una cancelación de la coroutine puede transformarse en `Result.failure` en lugar de propagarse. Añadir manejo explícito que vuelva a lanzar cancelación.
- `ShareDownloadActivity` es exportada por su función de compartir y recibe texto de otros apps. Tratar todo texto/URL entrante como no confiable; mantener límites y evitar que extras o metadata no validados alteren rutas locales.

### F. Servidor LAN / DLNA / MediaSession

- `LanMediaServer` abre un servidor HTTP en `0.0.0.0` con token aleatorio en la ruta, timeout y límites de cabeceras. Es una protección razonable para uso temporal, pero el token viaja en claro por HTTP en la LAN y puede filtrarse por historial/logs; probar expiración/cierre al terminar casting, múltiples clientes, Range, archivo vacío, URI de entrada y cambio de red.
- Las cabeceras CORS son `Access-Control-Allow-Origin: *`; para un servidor que solo sirve el archivo compartido puede ser necesario para algunos receptores, pero debe limitarse si no hace falta. El token sigue siendo el control de acceso principal.
- Servicios MediaSession exportados son normales para controladores externos. Probar comandos estándar, acciones personalizadas, colas, URLs externas y si el control remoto permite cambiar a recursos inesperados; exportación por sí sola no confirma una vulnerabilidad.
- Descubrimiento DLNA usa HTTP en URLs de control de dispositivos. Validar host/IP de las descripciones SSDP y prevenir redirecciones a destinos no locales cuando se realicen solicitudes de control. Falta prueba con dispositivos reales.

### G. Descargas, medios y FFmpeg/ONNX

- `TurboHttpDownloader` tiene tests de Content-Range y fallback, pero faltan casos de fallo de segmento multihilo, cancelación en cada etapa, escritura metadata interrumpida, reanudación tras cierre, cambio de tamaño del servidor, falta de espacio y verificación de integridad. No conservar un .part multihilo como si fuera válido sin metadata de ventanas completas.
- La metadata JSON se escribe sin reemplazo atómico; un cierre abrupto puede dejarla corrupta. Considerar escritura temporal + rename atómico y test de recuperación.
- `effectiveThreads=threads.coerceIn(4,8)` puede subir una preferencia de 1 hilo a 4; confirmar que eso sea intencional en dispositivos de pocos recursos.
- `MediaTrimmerEngine` registra título/ruta y datos de recorte en diagnósticos. Asegurar que rutas con nombres privados se redacten antes de compartir logs. Revisar cancelación de proceso, espera de salida en API 24/25 y límites de captura de stdout/stderr.
- `OnnxStemSeparatorEngine` puede fallar por presión de memoria y no necesariamente hacer fallback a FFmpeg. El worker comprueba salida final, pero no hay prueba física de audio largo, OOM, cancelación y cleanup de temporales. Mantener calidad de separación; medir antes de cambiar parámetros/modelo.
- El árbol no contiene bibliotecas `.so` de FFmpeg/ONNX vendorizadas como archivos fuente; la disponibilidad depende de artefactos Maven/Gradle y empaquetado. La existencia de dependencia declarada no prueba que cada ABI incluya todas las bibliotecas requeridas. Inspeccionar APK Release por ABI y ejecutar una operación FFmpeg real en arm64 y al menos una ABI de 32 bits si se distribuye.
- `app/build.gradle.kts` habilita ABI `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64` con APK splits y `isUniversalApk=false`. Un único APK arm64 o un build Debug arm64 no valida las cuatro distribuciones.
- `CompositeMediaExtractorEngine` y yt-dlp deben probar fallback con excepción, cancelación y archivo temporal parcial para asegurar limpieza y que la segunda fuente no reciba estado incompleto.
- El inicializador de yt-dlp debe probar errores de actualización/rate limit y no marcar éxito cuando la actualización falla; validar atomicidad de reemplazo del binario y no interrumpir un proceso activo.

### H. Gradle, configuración y estructura del repositorio

- `compileSdk=35`, `targetSdk=35`, `minSdk=24`, Java source/target 17 y CI con JDK 21. Esto es coherente en principio, pero no sustituye prueba de runtime API 24, permisos de notificación, foreground service y compatibilidad TV.
- `lint.checkReleaseBuilds=false` significa que Lint no bloquea la construcción Release por configuración; se ejecuta Lint Debug en CI. Definir si Release debe tener análisis dedicado antes de distribuir.
- `app/proguard-rules.pro` mantiene reglas amplias para bibliotecas con reflexión/JNI. No reducirlas hasta comparar mapping/tamaño y ejecutar pruebas Release; tampoco confundir ofuscación con protección absoluta contra ingeniería inversa.
- `app/applet/app/src/main/java/.../PlexohNavigation.kt` es un archivo de cero bytes fuera del módulo Gradle incluido; junto a scripts Python duplicados de actualización de navegación parece un artefacto/experimento huérfano. No es prueba de fallo del APK actual, pero confunde mantenimiento. Revisar si debe archivarse/eliminarse en una tarea separada.
- La rama está 282 commits por delante y 20 por detrás de `main`. Antes de integrar, generar lista de commits exclusivos y hacer revisión por función (navegación, descarga, casting, playback, karaoke, workflows); no asumir que estar más adelantada implica contener todas las correcciones de main.
- La documentación README y el catálogo de dependencias no bastan para certificar ausencia de telemetría. Se necesita inspección del árbol de dependencias resuelto, manifest merger, inicializadores y comportamiento de red en runtime.

## Matriz mínima de validación pendiente

1. **Proxy:** base headers + per-URL headers en mismo y distinto origen; redirección entre hosts; HLS master/media playlist, AES key, segmentos, query relativa, Range/seek, HEAD/OPTIONS, playlist grande, token inválido, cerrar proxy durante solicitud.
2. **Actualizador:** API 403/429, 5xx/offline, release sin asset, flavors/ABI múltiples, HTML fallback, digest ausente/incorrecto, redirección CDN, permiso de notificaciones denegado y reintentos WorkManager.
3. **WebView:** navegación a host externo, bridge desde página hostil, popup, render-process-gone, Blob al límite, fullscreen/rotación, restaurar estado, descargas y permiso de almacenamiento.
4. **Descargas:** Range ignorado, 206 incorrecto, conexión interrumpida, espacio insuficiente, cancelar en cada fase, reanudar después de matar proceso, metadata truncada, integridad final.
5. **Karaoke:** audio real de 30 s, 3 min y largo; cancelación; OOM simulado; FFmpeg inexistente/no ejecutable; salida cero bytes; cleanup; tiempos y memoria; validar formato final.
6. **Release:** validar firma obligatoria y SHA-256 en artefactos sin publicar; inspeccionar APKs Mobile/TV y todas las ABI; comprobar que ninguna ejecución de validación crea tags/releases.
7. **LAN/DLNA:** token, expiración/cierre, Range, múltiples clientes, cambio de Wi-Fi, URL SSDP hostil, controles externos MediaSession.
8. **Privacidad:** vista previa y consentimiento de reportes; redacción de URLs/rutas/tokens; comprobar que no haya analítica transitiva ni logs de secretos.

## Límites de esta auditoría

Esta es una auditoría estática del contenido accesible en GitHub y de los resultados de CI disponibles. No ejecuté el código localmente, no inspeccioné un APK Release recién construido, no hice pruebas de red con dispositivos externos y no probé hardware real. Por eso los defectos descritos como confirmados se refieren a lógica/configuración visible; la explotabilidad, el impacto real y las regresiones de dispositivo necesitan las pruebas enumeradas.

**Estado:** análisis complementario documentado; no se marcaron hallazgos como reparados. No se modificó código funcional, no se fusionaron ramas y no se publicó ninguna versión.


### I. Cancelación y contratos de coroutine

- `GitHubIssueReporter.sendIssueToGitHub()` usa `runCatching` para envolver la solicitud completa. En Kotlin, `runCatching` captura `CancellationException` igual que otras excepciones; una cancelación puede quedar convertida en fallo de resultado. Corregir el contrato de cancelación y añadir prueba con coroutine cancelada.
- Auditar los usos de `runCatching` en operaciones de red, procesos nativos, workers y repositorios: distinguir errores recuperables de cancelación, no convertir cancelación en éxito y garantizar limpieza de recursos en `finally`. No es correcto reemplazar indiscriminadamente todos los `runCatching`; debe hacerse por ruta y con pruebas.


### Actualización de estado — primera corrección del proxy (2026-12-23)

En `Remejoras-Cambios` se corrigió el orden de filtrado de cabeceras de `LocalStreamHeaderProxy`: ahora se combinan las cabeceras base y las específicas de URL, y después se eliminan `Cookie` y `Authorization` para destinos fuera del origen confiable en modo tokenizado. Se añadieron dos pruebas de regresión en `CastAndProxyTest.kt`: credenciales por URL hacia otro origen y redirección entre hosts.

**Estado de validación:** las pruebas se añadieron al repositorio, pero aún no se consideran aprobadas hasta que la CI de la nueva revisión termine y se inspeccionen sus resultados. Esta corrección no demuestra por sí sola la seguridad completa del proxy; siguen pendientes pruebas adicionales de HLS/DASH, Range/seek, cancelación y otros escenarios de redirección. No se publicó una versión ni se modificó `main`.
