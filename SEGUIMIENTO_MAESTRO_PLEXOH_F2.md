# Plexoh-F2 — Seguimiento maestro único

**Repositorio:** https://github.com/cdg3888/Plexoh-F2  
**Rama de trabajo:** `Remejoras-Cambios`  
**Corte documental:** 2026-12-24 (base auditada `92cd8654f8198c54c8e73b12dbb5e94719dd3630`; lote de correcciones localizado en curso)  
**Último CI:** #375 (`51497205248`) terminó **failure** en análisis/cobertura al fallar descargas de artefactos de prueba (`MavenArtifactFetcher.java:129`, `java.io.IOException`). Debug y las tareas JVM/Robolectric independientes pasaron; no se considera validación verde.  
**Propósito:** fuente única para el estado de auditorías, correcciones, validación, integración y nuevas funciones.

> **Reglas de seguridad del proyecto**
> - Trabajar en `Remejoras-Cambios`; no modificar `main`, fusionar ramas ni publicar Releases sin autorización explícita.
> - No cancelar ejecuciones de CI en curso para acelerar el trabajo.
> - No afirmar que algo está terminado por la sola existencia de código. Diferenciar implementado, probado en CI, validado físicamente y pendiente.
> - Antes de editar un módulo, inspeccionar el código y las pruebas actuales. Hacer cambios localizados, no reescrituras generales.
> - No actualizar Kotlin, Gradle, AGP, SDK o dependencias por rutina; solo si se demuestra una incompatibilidad.
> - No eliminar funciones existentes ni debilitar validaciones para hacer pasar pruebas.
> - No ejecutar compilaciones locales: la validación de build/test se realiza en GitHub Actions.
> - No exponer tokens, cookies, cabeceras privadas, URLs firmadas ni rutas sensibles en logs o informes.
> - Mantener NewPipeExtractor, yt-dlp, FFmpeg, Media3, LibVLC, Sniffer, Shield, Cast/DLNA y sus contratos existentes salvo correcciones justificadas y con regresiones cubiertas.

## 1. Cómo interpretar los estados

- **HECHO EN CÓDIGO:** cambio localizado o función visible en el código; no implica que CI pase.
- **VALIDADO EN CI:** ejecución correspondiente al commit que contiene el cambio terminó correctamente y se revisaron sus trabajos.
- **VALIDACIÓN FÍSICA PENDIENTE:** comportamiento que requiere probarse en un teléfono o Android TV real.
- **PENDIENTE:** tarea no cerrada o evidencia insuficiente.
- **POR RECONCILIAR:** documentación antigua dice pendiente, pero hay cambios posteriores que deben compararse con el HEAD actual.
- **PROPUESTA:** función solicitada aún sin evidencia de implementación completa.

No usar “completado” sin indicar qué evidencia lo respalda.

## 2. Estado actual de rama y CI

- Rama de trabajo: `Remejoras-Cambios`.
- HEAD verificado: `f10573350f030611a36dde37e2fdbc8175595704`. El lote ONNX quedó integrado y CI #374 terminó **success**.
- `main` permanece fuera del alcance de estos cambios.
- Run `51495438048` (#374), commit `f10573350f030611a36dde37e2fdbc8175595704`: **success**. APK Debug, lint/análisis estático, Robolectric y JVM unit tests terminaron correctamente; APK Release fue omitido. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51495438048.
- Run `51497205248` (#375), commit documental `92cd8654f8198c54c8e73b12dbb5e94719dd3630`: **failure**. El trabajo de análisis/cobertura volvió a ejecutar pruebas y registró 72 errores asociados a `MavenArtifactFetcher.java:129` / `java.io.IOException` al descargar artefactos. La causa ambiental es probable, pero no está demostrada. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51497205248.
- Run `51492979699` (#373), commit documental `dc5e0b178a14eaa3f042cdd206d7cf699333aec2`: **success**. Lint/análisis estático, APK Debug, Robolectric y JVM unit tests terminaron correctamente; APK Release fue omitido. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51492979699.
- Run `51490612235` (#372), commit `98fc892f3a837e5d65d4066529b874ec833dcd01`: **success**. APK Debug, Lint/análisis estático, Robolectric y JVM unit tests terminaron correctamente. APK Release fue omitido por las condiciones del workflow; no se considera validado. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51490612235.
- Run `51488350164` (#371), commit anterior `6eafa41ddb65b6c592a9cfbd70d91372b8af689a`: **failure**. No representa el HEAD actual; #372 revalidó los tests y el código del HEAD.
- Run `51479052371` (#368), commit `7810632e9691ab27c68d8851629915c5fc59cb4f`, también terminó **success** y valida los cambios de código contenidos en ese commit; #369 es documental.
- La validación de tipos anidados de favoritos, watchLater y capturedLinks está **validada en CI** en #368.
- Runs #365 y #366 (`51474717165`, `51474723272`) fueron cancelados y son históricos; no describen el estado del HEAD actual.
- No hay evidencia de validación física en teléfono o Android TV para este corte.
- La prueba de regresión LAN (Range válido 206, rangos inválidos 416, ruta/token desconocido 404 y HEAD sin cuerpo) y el rechazo de rangos explícitos malformados/invertidos están **validados en CI #372**.

**Regla de actualización:** consultar el HEAD y la ejecución asociada antes de cada nuevo cambio; no marcar como verde por inferencia y no declarar validación física sin dispositivo real.

- [x] El CI #371 detectó que el test LAN generaba CRLF literal doblemente escapado y expiraba por timeout; corregido en este commit junto con el rechazo de rangos explícitos malformados/invertidos. #371 también falló en varias pruebas de Karaoke por `MavenArtifactFetcher.java:129`; queda pendiente determinar si es fallo de descarga de artefactos/entorno o regresión, sin atribuirlo aún al cambio LAN.

## 3. Correcciones recientes ya incorporadas al código — reconciliar y validar

Las siguientes correcciones aparecen en el historial reciente de `Remejoras-Cambios`. No repetirlas sin encontrar una regresión concreta.

### 3.1 WebView y payloads Blob
- [x] Limitar el tamaño agregado de los payloads Blob pendientes y de los guardados activos.
- [x] Reservar la cuota durante el guardado asíncrono y liberarla con callback idempotente, también en cancelación.
- [x] Limpiar transferencias pendientes al destruir WebView sin liberar indebidamente la cuota de guardados que continúan activos.
- [x] Validar URL de medios con HTTP(S) estricto.
- [x] Exigir mismo origen para solicitudes de reproducción interna automática.
- [ ] **Riesgo abierto:** `addJavascriptInterface` no autentica de forma fiable el frame/origen llamador. La validación de la URL proporcionada por JavaScript no acredita la identidad del llamador. Auditar todos los métodos expuestos y diseñar una migración a un canal con origen/frame verificable, compatible con los Android admitidos, o retirar operaciones nativas sensibles de la interfaz global. No integrar el cambio de puente sin verificar los contratos de todos los métodos y los flujos Blob/reproducción.
- [ ] Añadir pruebas específicas para invocaciones desde iframe, navegación entre orígenes, redirecciones y llamadas a cada método sensible.
- [x] Inventario confirmado en `PlexohWebView.kt` (HEAD `efb87aca723c2aa0ffeed4e600e3afa831d37667`): 17 métodos `@JavascriptInterface`, registrados globalmente como `PlexohShieldBridge`; el grupo Blob consta de 6 métodos, además del método de reproducción interna y el cambio de URL SPA.
- [x] Efectos identificados: eventos Shield; cambio de URL/título/miniatura; guardado de publicaciones sociales; registro e inspección de medios; lectura de cookies para cabeceras; transferencia Blob hacia descarga.
- [x] Riesgo confirmado: `addJavascriptInterface` no autentica de forma fiable el frame/origen llamador. Validar URL o comparar con `pageState.currentUrl` no identifica quién llamó.
- [ ] Riesgo adicional que requiere diseño y pruebas: las notificaciones de medios construyen cabeceras con `CookieManager.getCookie(targetUrl)` y las entregan al sniffer. Antes de migrar el puente, verificar que el flujo de inspección/proxy no reenvíe cookies o credenciales a otro origen ni permita que una página/iframe no confiable fuerce la selección de URL objetivo.
- [ ] Migración segura: evaluar `WebViewCompat.addWebMessageListener` con reglas de origen explícitas, exigir `isMainFrame` y validar `sourceOrigin`; definir un despacho JSON tipado para los métodos sin retorno. No usar regla `*` como control de acceso.
- [ ] Compatibilidad crítica antes de retirar el puente antiguo: `buildInternalVideoPlayerScript` espera un retorno booleano síncrono para decidir si pausa el vídeo; Blob usa llamadas por fragmentos de gran tamaño. Diseñar respuestas asíncronas para reproducción y transporte Blob con límites antes de cambiar la interfaz.
- [ ] Añadir pruebas para origen/puerto/esquema, iframe, navegación/redirección y validación de cada tipo de mensaje; comprobar fallback cuando `WEB_MESSAGE_LISTENER` no esté soportado en el WebView instalado.

### 3.2 Descargas HTTP
- [x] Añadir rechazo de respuesta vacía en descarga secuencial con longitud desconocida y prueba con respuesta chunked vacía.
- [x] La corrección de respuesta vacía está incluida en el historial previo a #368; #368 terminó success. No se ha aislado aquí un test físico de descarga real.
- [ ] Revisar escenarios de recuperación tras fallo parcial, reanudación, rangos inválidos, cancelación y preservación del archivo parcial; añadir solo cobertura que no exista ya.

### 3.3 Proxy HLS/DASH y servidor LAN
- [x] Limitar playlists HLS a 2 MiB y devolver HTTP 413 si exceden el máximo.
- [x] Preservar referencias HLS no HTTP(S) sin abortar el procesamiento de la playlist.
- [x] Responder HTTP 400 ante cabeceras HTTP truncadas en el proxy y servidor LAN.
- [x] Endurecer lectura de línea de solicitud, ruta, métodos, cantidad y tamaño total de cabeceras.
- [x] Manejar solicitudes Range y respuestas 416 para rangos inválidos en el servidor LAN.
- [x] CI #372 valida los cambios recientes de rangos LAN y el encuadre HTTP de la prueba.
- [ ] Auditar CORS, token de transmisión, acceso desde otras aplicaciones/red local, redirecciones, credenciales, Range/seek y cancelación.
- [x] Prueba de regresión LAN: Range válido (206), rangos inválidos (416), ruta/token desconocido (404) y HEAD sin cuerpo; validada en CI #372.
- [ ] Probar HLS/DASH real con segmentos, playlists anidadas, claves, redirecciones y cabeceras requeridas.

### 3.4 FFmpeg y recorte
- [x] Hacer cancelable el staging de URI `content://`, copiar por bloques, sincronizar escritura y borrar temporales si falla o se cancela.
- [x] Evitar registrar la ruta privada completa en el diagnóstico de rechazo de fuentes remotas.
- [ ] Validar CI y comprobar limpieza de temporales bajo cancelación real.

### 3.5 Versiones, actualizador y CI
- [x] Comparar versiones normalizadas de yt-dlp exactamente, sin aceptar prefijos ambiguos.
- [x] Añadir cobertura del fallback del actualizador ante HTTP 403/429 para no tratar una página HTML como APK.
- [x] Retirar `continue-on-error` y `|| true` que ocultaban fallos en workflows de lint/análisis.
- [x] Pruebas directas de `AppUpdateCheckWorker.doWork()` en `ConcurrencyAndUpdaterTest.kt`: HTTP 500 transitorio devuelve retry sin registrar comprobación exitosa; ausencia legítima de nueva versión devuelve success y registra la fecha.
- [ ] Revisar artefactos y ABI para las variantes Mobile/TV; comprobar que el APK provenga del SHA y workflow esperados.

### 3.6 YouTube Hub / Shorts
- [x] Deduplicar elementos repetidos dentro de cada página de Shorts.
- [x] Preservar el cursor de paginación cuando la petición upstream falla.
- [x] Corregir import de `ShortsPaginationPolicy` en `ShortsViewModel.kt`.
- [x] CI del HEAD actual confirmado en run #372.
- [x] Corregir deduplicación entre páginas consecutivas por identidad canónica del vídeo, conservando el elemento existente primero; añadir regresión en `ShortsPaginationPolicyTest`. CI pendiente.
- [ ] Revisar fin real de paginación y comportamiento ante cursor repetido.

### 3.7 Otros cambios registrados en commits anteriores
- [x] Se añadió comparación exacta de versión normalizada para yt-dlp y pruebas.
- [x] Se corrigió el fallback del actualizador para no ofrecer una URL de página Release como instalador APK.
- [x] Se endurecieron límites de lectura HTTP y HLS en proxy/LAN.
- [ ] Verificar cada elemento anterior contra el HEAD y el run final antes de cambiar su estado a **VALIDADO EN CI**.

## 4. Auditorías pendientes, ordenadas por prioridad

### P0 — Seguridad y privacidad
- [ ] Cerrar el diseño del puente JavaScript WebView: inventariar todos los métodos `@JavascriptInterface`, qué acciones nativas pueden ejecutar y qué datos reciben; no confiar en `pageUrl` enviado por el propio JavaScript.
- [ ] Verificar que navegación externa, iframes, redirecciones y páginas no confiables no puedan solicitar descargas, transferencias Blob, cambios de URL, reproducción ni otras acciones privilegiadas.
- [ ] Auditar credenciales y cabeceras en proxy de medios: no reenviar `Cookie`/`Authorization` a otro origen; revisar URLs firmadas y redirecciones.
- [ ] Auditar servidor LAN: token, CORS, exposición en Wi-Fi, acceso desde otras aplicaciones, métodos HTTP, rutas y respuestas de error.
- [ ] Auditar exportación/importación de respaldo: lectura acotada, versión y esquema, validación antes de escribir, comportamiento ante JSON corrupto y restauración parcial. Los headers guardados pueden contener credenciales: documentar el riesgo sin borrar silenciosamente datos que la función necesita.
- [x] Ampliar `DiagnosticRedactor` para firmas comunes de CDN/AWS/Google (`sig`, `signature`, `X-Amz-*`, `X-Goog-*`, `hdnea`, `hdnts`, `auth_key`, `jwt`) y añadir regresión; CI pendiente.
- [ ] Confirmar que tokens de GitHub, cookies, parámetros de URL, rutas privadas y datos personales no se exporten ni se escriban en logs.
- [ ] Revisar intents/enlaces externos, FileProvider, permisos y entradas de archivos; comprobar el comportamiento de release y Android TV.
- [x] Fijar y verificar SHA-256 de los modelos FAST y HIGH_QUALITY tanto al descargar como al reutilizar caché. Los valores se contrastaron con los metadatos Xet publicados por Hugging Face: https://huggingface.co/Politrees/UVR_resources/blob/main/models/MDXNet/UVR_MDXNET_9482.onnx y https://huggingface.co/seanghay/uvr_models/blob/main/UVR-MDX-NET-Inst_HQ_3.onnx. Pendiente CI del lote; la verificación de hash no sustituye la auditoría separada de licencia, origen y compatibilidad.

### P1 — Fiabilidad, pérdida de datos y trabajos de fondo
- [ ] Revisar el ciclo de vida de Karaoke Studio: trabajos duplicados, recuperación al volver a la pantalla, estados de WorkManager, errores terminales/retry y cancelación profunda de ONNX/FFmpeg.
- [ ] Verificar que la cola de captura/descargas no pierda tareas ni progreso al fallar una descarga o al cerrar la interfaz.
- [ ] Revisar descarga reanudable: conservar partes válidas ante fallo, validar Content-Range y longitud, no promover archivos vacíos y no publicar un archivo incompleto como final.
- [ ] Revisar actualizador: distinción entre “sin actualización” y error temporal, límites de frecuencia, respuesta HTTP, APK real y compatibilidad ABI.
- [ ] Revisar migraciones Room, transacciones, DAOs, restauración y coherencia entre base de datos y preferencias.
- [ ] Revisar procesos de medios y temporales: cancelación, cierre de streams, salida acotada, cleanup y errores nativos.
- [ ] Revisar reanudación de reproducción, MediaSession, audio en segundo plano y PiP sin duplicar sesiones ni perder posición.

### P2 — Compatibilidad y rendimiento
- [ ] Validar Cast/DLNA con archivos locales incompatibles, streams HLS, cabeceras, Range, códecs y transcodificación; no forzar recodificación sin necesidad.
- [ ] Medir Karaoke ONNX en dispositivo físico: RAM pico, tiempo, calidad, errores y fallback; no cambiar FFT, modelo, umbrales o filtros a partir de prompts antiguos sin verificar el modelo actual.
- [ ] Revisar caché multimedia, miniaturas, límites, limpieza de archivos antiguos y consumo de almacenamiento.
- [ ] Revisar accesibilidad, tamaños táctiles, TalkBack, navegación D-pad/teclado y rendimiento en Android TV.
- [ ] Añadir pruebas Compose UI/instrumentadas donde las pruebas unitarias no cubran interacción real.
- [ ] Revisar dependencias y compatibilidad ABI sin actualizar versiones de forma masiva.

## 5. Funciones nuevas solicitadas — backlog de integración

Estas son **propuestas/requisitos**, no declaraciones de que estén ausentes del código. Para cada función, primero inventariar implementación actual, pantallas, preferencias y pruebas; después completar únicamente lo que falte.

### 5.1 Inicio y Herramientas
- [ ] Cambiar el rótulo visible “Herramientas de Sistema” a “Herramientas” sin quitar opciones ni acciones.
- [ ] Unificar visualmente el acceso superior a Ajustes con “Ajustes y Librerías”, manteniendo una única pantalla y todas las funciones.
- [ ] Hacer que acciones frecuentes sean fáciles de encontrar sin eliminar herramientas existentes.
- [ ] Adaptar orientación y navegación a móvil y Android TV; mantener controles por mando/D-pad.
- [ ] Permitir personalizar Inicio: ordenar tarjetas como YouTube Hub y Music Hub, elegir accesos favoritos, ocultar tarjetas solo de Inicio, guardar el diseño localmente y restaurarlo mediante acción confirmada.
- [ ] Añadir temas/acento con vista previa, persistencia y buen contraste; no cambiar el tema ni el diseño actual automáticamente.

### 5.2 Ajustes
- [ ] Organizar ajustes en categorías plegables y añadir búsqueda por nombre/descripción/valor.
- [ ] Al seleccionar un resultado, abrir su categoría y enfocar el control correcto.
- [ ] Mantener todas las opciones, valores, claves de almacenamiento, permisos y comportamiento actual; no duplicar almacenes de preferencias.
- [ ] Categorías sugeridas: Apariencia/Inicio; Privacidad/Shield; Descargas; Sniffer y motores; Reproducción/Transmisión; Recorte/Conversión; Audio/Karaoke; Rendimiento; Privacidad avanzada; Diagnósticos y actualizaciones. Ajustar a los controles reales.

### 5.3 Navegador
- [ ] Validar que Browser → Sniffer → Browser conserve WebView, URL, historial, scroll, pestañas y estado siempre que Android y el sitio lo permitan.
- [ ] Probar fullscreen para vídeos 9:16 y 16:9 desde navegador, Sniffer y biblioteca; no recortar, estirar ni forzar orientación incorrecta.
- [ ] Completar preferencia persistente de reproductor interno para medios detectados; respetar headers permitidos y no prometer soporte universal para DRM/blob/MSE.
- [ ] Completar ajustes propios del navegador: User-Agent, buscador, Shield y excepciones por sitio, popups/redirecciones, JavaScript y contenido mixto con advertencias, privacidad/incógnito, descargas y restauración de pestañas/historial.
- [ ] No duplicar listeners ni recargar páginas por recomposición o por abrir/cerrar Sniffer.

### 5.4 Plexoh Audio Studio
- [ ] Crear espacio de trabajo independiente sin reemplazar el flujo actual de Karaoke Studio.
- [ ] Biblioteca/proyectos, importación individual y por lotes, cola, progreso real, cancelación segura y resultados.
- [ ] Selector de tareas/modelos: quitar voz, instrumental y stems soportados por cada modelo; comparación de resultados.
- [ ] Explorar edición multipista, solo/mute, mezcla/mastering, normalización, medidores, EQ, compresor/limitador, recorte/unión/división, velocidad preservando tono, formatos y metadatos.
- [ ] Explorar restauración, reducción de ruido, BPM, tonalidad, grabación, transcripción y letras LRC/SRT cuando sean viables.
- [ ] Evaluar alternativas abiertas como Demucs/ONNX; verificar por separado licencia del código y pesos, tamaño, compatibilidad, origen e integridad.
- [ ] No descargar modelos grandes ni iniciar trabajos pesados sin acción explícita; no degradar la calidad de separación actual para acelerar.

### 5.5 Plexoh Video Studio
- [ ] Recortar con previsualización, selección de inicio/fin, cancelación y limpieza de temporales.
- [ ] Unir clips, controlar velocidad, comprimir por perfiles claros, convertir formatos y ajustar resolución/bitrate/códec.
- [ ] Extraer, sustituir o sincronizar audio; manejar subtítulos y crear miniaturas/GIF si es viable.
- [ ] Procesamiento por lotes con progreso, espacio requerido, resultado real y errores claros.
- [ ] Evaluar Media3 Transformer/MediaCodec para operaciones compatibles; conservar FFmpeg donde ya se utiliza y evitar recodificación innecesaria.
- [ ] No prometer compatibilidad universal de códecs ni recorte sin recodificación para todo archivo.

### 5.6 Cola de tareas y módulos opcionales
- [ ] Mostrar progreso y tiempo transcurrido; estimar tiempo restante solo cuando existan datos suficientes.
- [ ] Limitar concurrencia para evitar agotar RAM, CPU, batería y almacenamiento.
- [ ] Añadir módulos opcionales/catálogo con requisitos, tamaño, licencia, almacenamiento y descarga bajo demanda.
- [ ] No reemplazar ni refactorizar destructivamente Sniffer, NewPipeExtractor, yt-dlp/YTDL, FFmpeg, Media3, LibVLC o Cast/DLNA para introducir estas funciones.

## 6. Requisitos técnicos de Karaoke que requieren decisión basada en evidencia

Los antiguos TXT contienen parámetros contradictorios: por ejemplo, valores diferentes para `stereotools=mlev`, tamaños mínimos del modelo de 20 MB frente a 50 MB y distintas propuestas de FFT. No copiar ninguno automáticamente.

- [ ] Leer la implementación real de `OnnxStemSeparatorEngine.kt`, `MdxNetAudioProcessor.kt`, `KaraokeStudioWorker.kt` y sus pruebas.
- [ ] Confirmar modelo, tensor shape, tasa de muestreo, número exacto de bins y contrato esperado antes de cambiar FFT o buffers.
- [ ] Verificar descarga con redirecciones, tamaño esperado, archivo temporal, checksum cuando esté disponible y promoción atómica.
- [ ] Distinguir fallo de red, modelo inválido, incompatibilidad nativa, falta de memoria, cancelación y error FFmpeg.
- [ ] El fallback debe indicar el motor real utilizado y el motivo sanitizado, sin filtrar tokens ni rutas privadas.
- [ ] Medir calidad y rendimiento en dispositivo real antes de cambiar parámetros de separación.

## 7. Matriz mínima de validación para cerrar tareas

Por cada corrección, registrar: requisito, archivo/método, cambio, test de regresión, run de CI y resultado, riesgo residual y prueba física si corresponde.

- [x] CI del HEAD `98fc892` revisado: JVM, Robolectric, Lint/Detekt/Ktlint/Kover y APK Debug en success; APK Release omitido por condición del workflow.
- [ ] Pruebas JVM, Robolectric, lint, Detekt/Ktlint y builds Mobile/TV según los workflows reales.
- [ ] Pruebas de actualización y descarga: 403/429, error transitorio, respuesta vacía, respuesta parcial, reanudación y archivo final.
- [ ] Pruebas de proxy/LAN: EOF, límites de cabeceras, playlist grande, URI no HTTP, redirección y credenciales cross-origin.
- [ ] Pruebas de WebView: iframe/origen, navegación, acciones sensibles, blobs, ciclo de vida y vuelta desde Sniffer.
- [ ] Pruebas de persistencia: importación inválida, versión no soportada, restauración y migración Room.
- [ ] Pruebas físicas: Browser → Sniffer → Browser; vídeos verticales/horizontales; reproducción en segundo plano; Cast/DLNA; Karaoke con archivo real; Android TV y mando.

## 8. Procedimiento de trabajo para cada siguiente tarea

1. Consultar este archivo y el código actual; no reabrir auditorías cerradas sin un motivo nuevo.
2. Confirmar SHA de la rama y si hay CI en curso.
3. Seleccionar el pendiente más prioritario con evidencia concreta.
4. Revisar implementación y pruebas antes de editar.
5. Aplicar corrección localizada y añadir/ajustar regresiones.
6. Esperar CI automática; inspeccionar logs si falla y corregir la causa real.
7. Actualizar el estado de esta tarea en este archivo, sin crear otro informe paralelo.
8. No declarar validación física sin una prueba real del usuario/dispositivo.

## 9. Consolidación documental realizada

Este archivo sustituye como fuente operativa a los antiguos documentos separados de seguimiento, auditoría y planes. El README se mantiene como presentación e instrucciones de instalación, no como segunda lista de pendientes.

Los TXT históricos de prompts se consolidan aquí como requisitos resumidos; las instrucciones que nombran Plexoh-F1, que prohíben pruebas o compilación incluso en CI, o que contradicen el código actual no se aplican literalmente. La documentación histórica se elimina de la rama de trabajo después de esta consolidación. Se conserva el archivo de runtime `app/src/main/assets/default_shield_rules.txt`, porque no es documentación: forma parte de los recursos de la aplicación.

**Siguiente tarea P0:** completar la migración del puente JavaScript de WebView a mensajería con origen/frame verificable, respuestas asíncronas y Blob con confirmación por fragmentos. No reabrir las correcciones de Shorts o redacción de firmas ya incorporadas en el lote actual; validar en CI antes de marcarlas como verificadas. APK Release y pruebas físicas siguen pendientes.
