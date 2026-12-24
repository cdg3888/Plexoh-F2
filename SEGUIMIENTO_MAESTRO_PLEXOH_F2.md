# Plexoh-F2 — Seguimiento maestro único

## Estado reconciliado — 2026-12-24, HEAD `814d2676590e2a67093cc3e5c24248a835268400`

- CI #422, run [51673495319](https://github.com/cdg3888/Plexoh-F2/actions/runs/51673495319): **success** sobre `814d2676590e2a67093cc3e5c24248a835268400`. Compilación Debug, pruebas JVM, Robolectric y Lint/análisis estático terminaron correctamente. APK Release fue **skipped**; no es validación Release ni prueba física.
- La corrección de `LanMediaServer.kt` usa `resolveLanAddress().hostAddress` para construir una URL LAN válida; el test comprueba esquema, host, puerto y ruta tokenizada. Queda validada en CI #422.
- Auditoría del proxy: las redirecciones automáticas están desactivadas; el seguimiento manual limita saltos, rechaza esquemas distintos de HTTP(S), bloquea downgrade HTTPS→HTTP y elimina cabeceras de credenciales al cambiar de origen. La cobertura de regresión específica para downgrade HTTPS→HTTP sigue pendiente.
- El redactor de diagnósticos ya tiene pruebas para cookies, credenciales en autoridad, tokens, claves de API y parámetros de URL firmadas; no duplicar esas pruebas. Continuar buscando formatos de secreto no cubiertos y revisar atributos URI HLS complejos.
- Se corrigió el comentario de un test LAN que afirmaba admitir IPv6, aunque el selector de dirección anunciado filtra IPv4.
- Próximo paso: agregar pruebas específicas solo donde falte cobertura y el setup actual lo permita; documentar limitaciones de test TLS si requieren una dependencia adicional. La compatibilidad física de receptores sigue pendiente.
- Rama de trabajo `Remejoras-Cambios`; `main` intacta. Sin build local, merge ni publicación Release.

---

# Plexoh-F2 — Seguimiento maestro único

## Estado reconciliado más reciente — 2026-12-24, HEAD `b0302140a98d8fcd4ee94e56e78ec3127e9ae5bb`

- CI #420, run `51668318952`: **success** para el SHA actual. Jobs completados correctamente: compilación APK Debug arm64-v8a, pruebas unitarias JVM (Mobile y TV), Robolectric (Mobile y TV), Android Lint, detekt/ktlint y cobertura Kover. APK Release fue **omitido**, por lo que no se considera validado. No hay validación física en teléfono/Android TV.
- La CI #419 fallida queda resuelta en el HEAD actual: se añadió el import de `DiagnosticRedactor` en `GoogleDlnaScreencastProvider.kt`, corrigiendo la referencia no resuelta que impedía compilar Mobile y TV.
- Commit actual: [`b030214`](https://github.com/cdg3888/Plexoh-F2/commit/b0302140a98d8fcd4ee94e56e78ec3127e9ae5bb). Ejecución: https://github.com/cdg3888/Plexoh-F2/actions/runs/51668318952.
- Auditoría de lectura actual de `LocalStreamHeaderProxy.kt`, `LanMediaServer.kt` y `CastAndProxyTest.kt`: existen controles de token, límites de solicitudes, validación MIME, CORS para receptores, Range, HLS, cierre/cancelación de proxy y eliminación de cabeceras sensibles entre orígenes. Siguen pendientes pruebas dirigidas para redirecciones cross-origin (incluida la eliminación de credenciales), bloqueo HTTPS→HTTP, atributos URI HLS complejos y compatibilidad física de receptores. No se han declarado defectos nuevos confirmados en estos puntos; son brechas de cobertura/auditoría.
- Próxima prioridad: revisar el manejo de redirecciones y cabeceras en el proxy, agregar regresiones específicas si el código confirma una brecha y ejecutar CI antes de cerrar el lote.
- `main` permanece intacta. No se realizaron compilaciones locales, merge ni publicación Release.

**Repositorio:** https://github.com/cdg3888/Plexoh-F2  
**Rama de trabajo:** `Remejoras-Cambios`  
**Corte documental:** 2026-12-24 (reconciliado hasta CI #413; HEAD `9f3884d0a607300747715a35a578400c08296428` antes de este registro)  
**Último CI completado:** #413 (`51641048032`) **success** sobre `9f3884d0a607300747715a35a578400c08296428`: Debug, JVM, Robolectric y Lint/Análisis Estático pasaron; Release fue omitido.  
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


## Estado reconciliado — 2026-12-24, HEAD `1d8465adb449eb6c7ee06e41baa6cdf8135bc77b`

- CI #418, run `51664082657`: **success** para `1d8465adb449eb6c7ee06e41baa6cdf8135bc77b`; Debug, pruebas JVM, Robolectric y Lint/Análisis Estático según el workflow. Release omitido; no equivale a validación Release ni física. https://github.com/cdg3888/Plexoh-F2/actions/runs/51664082657
- Correcciones recientes de cancelación: commits `447b70c`, `00a4b22d` y `1d8465ad`; los runs #416, #417 y #418 terminaron success.
- Auditoría nueva: los errores visibles de Cast/DLNA podían exponer mensajes de excepción sin aplicar el redactor, a diferencia de los registros persistidos. Se aplica el redactor también a mensajes visibles y al detalle de rechazo de Cast; se añade prueba de regresión para URL firmada y cookie.
- Este lote nuevo queda **pendiente de CI** hasta que la ejecución asociada a su commit termine y se inspeccionen los jobs. `main` no se modifica; sin build local ni Release.

## Estado reconciliado de HEAD — 2026-12-24 (prioridad sobre notas históricas)

- Rama: `Remejoras-Cambios`; HEAD anterior a este commit: `f54624de6f4b67fdde93c02df5c1d2ee13f0a886`.
- CI #415, run `51653031715`: **success** sobre `f54624de6f4b67fdde93c02df5c1d2ee13f0a886`. Debug, JVM, Robolectric y Lint/Análisis Estático pasaron; Release fue omitido. https://github.com/cdg3888/Plexoh-F2/actions/runs/51653031715
- `main` no se modifica; no se hizo build local, merge ni Release.
- Última auditoría funcional encontró que varios métodos `suspend` de Cast/DLNA atrapaban `CancellationException` como error ordinario. Se corrige en este commit con limpieza de recursos y propagación de cancelación; pendiente de CI.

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
- HEAD verificado al inicio de este lote: `ae7a2ab1d0b80c11ee8bdd73bb8859bd8fcf219f`. CI #397 validó la corrección del fixture de playlist HLS: Debug, JVM, Robolectric y Lint/Análisis Estático pasaron; Release fue omitido. CI #396 falló por ese fixture mal escapado. El nuevo lote de endurecimiento de credenciales cross-origin se documentará con su resultado de CI.
- `main` permanece fuera del alcance de estos cambios.
- Run `51495438048` (#374), commit `f10573350f030611a36dde37e2fdbc8175595704`: **success**. APK Debug, lint/análisis estático, Robolectric y JVM unit tests terminaron correctamente; APK Release fue omitido. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51495438048.
- Run `51497205248` (#375), commit documental `92cd8654f8198c54c8e73b12dbb5e94719dd3630`: **failure**. El trabajo de análisis/cobertura volvió a ejecutar pruebas y registró 72 errores asociados a `MavenArtifactFetcher.java:129` / `java.io.IOException` al descargar artefactos. La causa ambiental es probable, pero no está demostrada. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51497205248.
- Run `51499604073` (#376), commit `7a41097c86c66bd975be7ce4aeed936cb6703520`: **cancelled** automáticamente al avanzar la rama; no fue una cancelación manual ni una validación de código. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51499604073.

- Run `51501313818` (#378), commit `469103113bb9c0b067d7696912457c66b5581448`: **success**. Validó el lote del puente WebView/cookies same-site en Debug, JVM, Robolectric y Lint; Release omitido. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51501313818.
- Run `51504437290` (#379), commit `628d34181bdc603da7f6e1cd4625a84c1c671096`: **success**. Validó el token obligatorio por defecto en el proxy local, junto con las pruebas incluidas; Release omitido. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51504437290.
- Run `51507317186` (#380), commit `5e290eb1be4a5c2ee7e247f3f52d59c3950c866a`: **success**. Validó el rechazo explícito de operaciones Blob no aceptadas por el puente; Debug, JVM, Robolectric y Lint/Análisis Estático pasaron; Release omitido. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51507317186.
- Run `51499664142` (#377), commit `0f25b63cad9d578d5735bf5bc7e6cbff932143e9`: **success** en Debug, JVM, Robolectric y Lint/Análisis Estático; APK Release omitido. Validó redacción de firmas y deduplicación de Shorts, no el puente nuevo. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51499664142.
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
- [x] Auditoría e implementación integradas: reemplazo de la interfaz global por `WebMessageListener`, validación de origen HTTP(S), rechazo de acciones privilegiadas desde iframes, mensajes JSON acotados y cola nativa limitada. CI del lote actual pendiente.
- [x] Añadidas pruebas unitarias para origen, esquema, host, puerto, iframes y política same-site.
- [ ] Pruebas de integración en WebView real para navegación, redirecciones, Blob, ciclo de vida y fallback cuando no se admite `WEB_MESSAGE_LISTENER`.
- [x] Inventario previo: 17 métodos `@JavascriptInterface`; en el lote actual ya no se registran mediante `addJavascriptInterface`.
- [x] Efectos identificados: eventos Shield; cambio de URL/título/miniatura; guardado de publicaciones sociales; registro e inspección de medios; lectura de cookies para cabeceras; transferencia Blob hacia descarga.
- [ ] Riesgo adicional que requiere diseño y pruebas: las notificaciones de medios construyen cabeceras con `CookieManager.getCookie(targetUrl)` y las entregan al sniffer. Antes de migrar el puente, verificar que el flujo de inspección/proxy no reenvíe cookies o credenciales a otro origen ni permita que una página/iframe no confiable fuerce la selección de URL objetivo.
- [x] Migración inicial integrada: despacho JSON tipado; `setOf("*")` solo permite navegar por cualquier sitio y no funciona como autorización.
- [x] Compatibilidad inicial integrada: el reproductor espera una respuesta asíncrona y Blob confirma cada fragmento con backpressure; límites de tamaño/transferencias se mantienen.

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
  La auditoría restante de CORS/token/credenciales/HLS real queda consolidada en P0-02 y P0-03 abajo; no repetir las pruebas de rangos ya validadas en CI #372.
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
  La validación de ABI y variantes Mobile/TV se mantiene como criterio de compatibilidad en P2.

### 3.6 YouTube Hub / Shorts
- [x] Deduplicar elementos repetidos dentro de cada página de Shorts.
- [x] Preservar el cursor de paginación cuando la petición upstream falla.
- [x] Corregir import de `ShortsPaginationPolicy` en `ShortsViewModel.kt`.
- [x] CI del HEAD actual confirmado en run #372.
- [x] Corregida deduplicación entre páginas consecutivas por identidad canónica, conservando el elemento existente primero; CI #377 success.
- [ ] Revisar fin real de paginación y comportamiento ante cursor repetido.

## 4. Auditorías pendientes, ordenadas por prioridad

### P0 — Seguridad y privacidad
- [ ] **P0-01 WebView:** validar en la CI de este lote y probar navegación, redirecciones, iframes, Blob, reproducción y fallback en WebView real; no reintroducir `addJavascriptInterface`. Los iframes del mismo origen solo pueden enviar eventos pasivos de bloqueo/detección.
- [ ] **P0-02 Proxy multimedia:** auditar autenticación local, cabeceras y credenciales cross-origin, URLs firmadas, redirecciones, Range/seek y cancelación.
- [ ] **P0-03 Servidor LAN/Cast:** revisar token, CORS, exposición en Wi-Fi, rutas/métodos HTTP, expiración y HLS/DASH real.
- [ ] **P0-04 Respaldo:** mantener lectura acotada y validación previa; revisar restauración parcial y advertir que `headersJson` puede incluir cookies/credenciales.
- [x] Redacción de firmas CDN/AWS/Google integrada con prueba de regresión; CI #377 success.
- [ ] **P0-05 Logs y exportaciones:** revisar todos los callsites para tokens, cookies, parámetros/path firmados, rutas privadas y datos personales; la prueba del redactor no sustituye esta auditoría.
- [ ] **P0-06 Intents y archivos:** validar entradas ACTION_SEND/PROCESS_TEXT, rechazar URLs con credenciales y destinos loopback/locales en flujos externos, revisar FileProvider/permisos y comprobar Release/Android TV.
- [x] SHA-256 de modelos FAST/HIGH_QUALITY verificado en código y pruebas; CI #373/#374 terminó success. La auditoría separada de licencia, origen y compatibilidad sigue pendiente.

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

## 6. Criterios de aceptación de Karaoke (vinculados a P1, no son tareas duplicadas)

Los antiguos TXT contienen parámetros contradictorios: por ejemplo, valores diferentes para `stereotools=mlev`, tamaños mínimos del modelo de 20 MB frente a 50 MB y distintas propuestas de FFT. No copiar ninguno automáticamente.

- Leer la implementación real de `OnnxStemSeparatorEngine.kt`, `MdxNetAudioProcessor.kt`, `KaraokeStudioWorker.kt` y sus pruebas.
- Confirmar modelo, tensor shape, tasa de muestreo, número exacto de bins y contrato esperado antes de cambiar FFT o buffers.
- Verificar descarga con redirecciones, tamaño esperado, archivo temporal, checksum cuando esté disponible y promoción atómica.
- Distinguir fallo de red, modelo inválido, incompatibilidad nativa, falta de memoria, cancelación y error FFmpeg.
- El fallback debe indicar el motor real utilizado y el motivo sanitizado, sin filtrar tokens ni rutas privadas.
- Medir calidad y rendimiento en dispositivo real antes de cambiar parámetros de separación.

## 7. Matriz de validación (criterios, no tareas duplicadas)

Por cada corrección, registrar: requisito, archivo/método, cambio, test de regresión, run de CI y resultado, riesgo residual y prueba física si corresponde.

- [x] CI del HEAD `98fc892` revisado: JVM, Robolectric, Lint/Detekt/Ktlint/Kover y APK Debug en success; APK Release omitido por condición del workflow.
- Pruebas JVM, Robolectric, lint, Detekt/Ktlint y builds Mobile/TV según los workflows reales.
- Pruebas de actualización y descarga: 403/429, error transitorio, respuesta vacía, respuesta parcial, reanudación y archivo final.
- Pruebas de proxy/LAN: EOF, límites de cabeceras, playlist grande, URI no HTTP, redirección y credenciales cross-origin.
- Pruebas de WebView: iframe/origen, navegación, acciones sensibles, blobs, ciclo de vida y vuelta desde Sniffer.
- Pruebas de persistencia: importación inválida, versión no soportada, restauración y migración Room.
- Pruebas físicas: Browser → Sniffer → Browser; vídeos verticales/horizontales; reproducción en segundo plano; Cast/DLNA; Karaoke con archivo real; Android TV y mando.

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

**Siguiente tarea P0:** continuar con P0-02 (proxy multimedia): auditar autenticación, credenciales cross-origin, URLs firmadas, redirecciones, Range/seek y cancelación. La validación automatizada del puente WebView está verde en CI, pero la prueba de integración en WebView real sigue pendiente. La redacción de firmas y deduplicación de Shorts ya pasaron CI #377. APK Release y pruebas físicas siguen pendientes.


## 8. Actualización de ejecución y correcciones — CI #381 a #384 (2026-12-24)

- CI #381 (`51509245822`) sobre `da90ad60c295c1b407c357268753b36f210c8a5f`: **failure**. Detectó errores ktlint en `MediaTrimmerEngine.kt` y `PlexohWebView.kt`, y la prueba `localProxyRejectsOversizedHlsPlaylistWithoutBufferingItUnbounded` falló con `NoSuchElementException` cerca de `CastAndProxyTest.kt:198`. No considerar esa ejecución como validación verde. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51509245822.
- Correcciones integradas en la rama de trabajo:
  - Formato ktlint localizado en `app/src/main/java/com/cdgapp/plexoh/media/MediaTrimmerEngine.kt`.
  - Ajustes de saltos de línea ktlint en `app/src/main/java/com/cdgapp/plexoh/ui/browser/PlexohWebView.kt`.
  - En `app/src/test/java/com/cdgapp/plexoh/data/cast/CastAndProxyTest.kt`, la prueba de playlist HLS excesiva consume el cuerpo de la respuesta dentro de `response.use` antes de cerrar recursos. Esto corrige la secuencia de limpieza observada, pero no demuestra por sí solo la causa raíz original.
- CI #384 (`51514185495`) sobre `e6fde3d029e33e71ca26234e4d870928d90b9ff7`: **success**. Trabajos revisados: `Pruebas Robolectric`, `Pruebas Unitarias (JVM)`, `Compilar APK Debug` y `Lint y Analisis Estatico` = success; `Compilar APK Release` = skipped. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51514185495. La prueba de proxy/HLS y el lint quedaron cubiertos por el conjunto exitoso de CI, aunque la ejecución no demuestra reproducción HLS/DASH real ni validación física.
- `main` permanece intacta en `4082132a54d7e5ecaa54790fc7eacd72671b42f6`; HEAD de `Remejoras-Cambios` validado en #384: `e6fde3d029e33e71ca26234e4d870928d90b9ff7`.
- Siguen pendientes las auditorías P0-02 a P0-06 y las validaciones de integración/dispositivo físico descritas en este documento. No repetir la corrección ktlint ni el consumo del cuerpo de respuesta salvo que aparezca una regresión concreta.


## 10. Reconciliación del estado — CI #385 (2026-12-24)

- CI #385 (`51516206277`) sobre el commit documental `784dd47da8f4fc9aebf7a309bd552f1f1712c295`: **success**. Debug, JVM, Robolectric y Lint/Análisis Estático pasaron; Release fue omitido. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51516206277.
- Estado de rama antes de esta actualización: `784dd47da8f4fc9aebf7a309bd552f1f1712c295`; `main` sigue intacta en `4082132a54d7e5ecaa54790fc7eacd72671b42f6`.
- Se corrige la prioridad documental: el próximo análisis de código será P0-02, proxy multimedia. P0-01 cuenta con CI automatizada verde, pero no se cierra la validación en WebView real ni las pruebas físicas.


## 11. Estado actual — CI #388 y prueba Range del proxy (2026-12-24)

- HEAD de `Remejoras-Cambios`: `629ad452e0b8ee6cfc74098d212c1921f4677e0a`. `main` continúa intacta en `4082132a54d7e5ecaa54790fc7eacd72671b42f6`.
- Añadida prueba `localProxyForwardsRangeRequestsForSeek` en `app/src/test/java/com/cdgapp/plexoh/data/cast/CastAndProxyTest.kt`: verifica que el proxy reenvía `Range: bytes=2-5`, mantiene HTTP 206 y conserva Content-Range, Content-Length y cuerpo parcial.
- CI #388 (`51522260712`) sobre el commit anterior terminó **success**: JVM, Robolectric, Debug y Lint/Análisis Estático pasaron; Release fue omitido. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51522260712. Esta prueba queda validada en CI; no demuestra reproducción física ni completa toda la auditoría P0-02.
- P0-02 sigue pendiente para revisar cancelación, URLs firmadas, credenciales/cabeceras, redirecciones y comportamiento de error; evitar repetir la prueba Range recién validada sin una regresión concreta.
- Siguiente paso: continuar la revisión del ciclo de vida/cancelación del proxy y cubrir únicamente los casos sin pruebas existentes. Mantener la regla de no apilar commits mientras haya una CI activa.


## 12. Cancelación del proxy multimedia — regresión pendiente de CI (2026-12-24)

- Se detectó un hueco de ciclo de vida: cerrar el socket del cliente y ejecutar `shutdownNow()` no garantizaba cancelar explícitamente una llamada OkHttp bloqueada leyendo el origen.
- Cambio preparado en `app/src/main/java/com/cdgapp/plexoh/data/playback/LocalStreamHeaderProxy.kt`: registrar llamadas ascendentes activas, cancelarlas en `close()` y retirar la llamada al terminar el procesamiento de la respuesta o si falla la ejecución. Las llamadas intermedias de redirección se retiran al cerrar su respuesta.
- Nueva prueba `closingProxyCancelsAnActiveUpstreamRead` en `app/src/test/java/com/cdgapp/plexoh/data/cast/CastAndProxyTest.kt`: simula una respuesta ascendente lenta y comprueba que la lectura termina al cerrar el proxy.
- Commit base: `c45e332918f7eda9d8931448e22779c5467783c3`; CI #389 (`51551348990`) pasó en ese commit base. La modificación aún no está validada por CI; registrar el resultado real antes de cerrar la tarea.
- Sin compilaciones locales, sin cambios en `main`, sin merge ni publicación. La validación física continúa pendiente.


### Actualización de estado — CI #390 fallida y corrección de sintaxis (2026-12-24)
- La ejecución CI #390 (`51568787571`) sobre `6ffd2d78f0bf5a1defa0ec4ed4f81f6ad37eee6d` terminó **failure**: [ver ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/51568787571).
- Causa confirmada en los cuatro jobs: error de sintaxis Kotlin en `LocalStreamHeaderProxy.kt` (línea 298: `Expecting 'catch' or 'finally'`; errores derivados en líneas 501 y 600). Los jobs de compilación, Robolectric, Lint y pruebas JVM fallaron antes de completar sus tareas por este error común; Release quedó omitido.
- Corrección aplicada en commit `fefc7be4c089e046b05bed849602e1182ab6bfc1` (`fix: correct proxy cancellation block syntax`): se retiró una llave de cierre extra antes del `finally` del bloque que gestiona la respuesta upstream. No se ha validado todavía por CI.
- El commit de corrección no aparece aún asociado a una nueva ejecución de Actions; no declarar la regresión resuelta hasta que una ejecución valide compilación, tests y lint.
- **Estado actual:** cancelación de llamadas upstream implementada pero pendiente de validación automatizada. No avanzar a otra modificación funcional hasta verificar esta corrección. `main` permanece sin cambios; no se hizo build local, merge ni release.


## 13. Estado actual — CI #393 valida corrección de sintaxis del proxy (2026-12-24)

- HEAD de `Remejoras-Cambios`: `cd2ea6db1287f87bf07df3cd2cacd69aac533182` (`fix: restore response use block closure`).
- CI #393 (`51593503770`) terminó **success**: `Compilar APK Debug`, `Pruebas Unitarias (JVM)`, `Pruebas Robolectric` y `Lint y Analisis Estatico` pasaron. `Compilar APK Release` fue omitido por la condición del workflow. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51593503770.
- CI #392 (`51587326656`) falló por el bloque de respuesta sin cierre correcto; la ejecución #391 (`51587288704`) quedó cancelada automáticamente al avanzar la rama. La corrección final de llaves está validada por #393.
- La cancelación explícita de llamadas upstream al cerrar el proxy y el test `closingProxyCancelsAnActiveUpstreamRead` quedaron incluidos en el commit validado por #393. Esto valida compilación y tests automatizados en CI; no demuestra por sí solo el comportamiento en red/dispositivo físico ni cierra toda P0-02.
- P0-02 sigue pendiente para auditar credenciales/cabeceras cross-origin, URLs firmadas, redirecciones, Range/seek y cancelación; evitar repetir pruebas ya cubiertas salvo regresión concreta.
- No se detectaron ejecuciones más recientes activas en la consulta de Actions antes de actualizar este archivo. Esta actualización documental puede iniciar una nueva CI; no añadir otro commit hasta que finalice.
- `main` permanece fuera del alcance y sin cambios; no se hicieron builds locales, merge ni Release.


## 14. Estado actual — CI #394 y reconciliación de P0-02 (2026-12-24)

- HEAD de la rama antes de esta actualización: `adec017570ce8390e02aab1e3d588f3876aa0337`.
- CI #394 (`51595922744`) terminó **success**: Compilar APK Debug, Pruebas Unitarias (JVM), Pruebas Robolectric y Lint/Análisis Estático = success; Compilar APK Release = skipped. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51595922744.
- `main` permanece intacta en `4082132a54d7e5ecaa54790fc7eacd72671b42f6`.
- Revisión de `LocalStreamHeaderProxy.kt` y `CastAndProxyTest.kt` confirma que ya existen regresiones automatizadas para: Range/206 y cabeceras de seek; cancelación de lectura upstream al cerrar; filtrado de Cookie/Authorization tras redirección cross-origin tanto con proxy tokenizado como regular; filtrado de credenciales por URL en modo tokenizado; rechazo de URL local sin token válido; y reescritura básica de playlist HLS.
- La lógica de redirección manual desactiva redirecciones automáticas de OkHttp, rechaza degradación HTTPS→HTTP y elimina Cookie/Authorization/Proxy-Authorization al cambiar de origen. No repetir esos casos sin una regresión concreta.
- Hueco de cobertura por completar dentro de P0-02: añadir prueba específica de preservación de query strings firmadas (por ejemplo, parámetros de firma y expiración) al reescribir referencias HLS relativas/absolutas y verificar que no se registran ni imprimen las URLs firmadas completas en diagnósticos. Antes de modificar, revisar utilidades de redacción/logs existentes y añadir solo tests que cubran comportamiento ausente.
- También queda pendiente comprobar propagación prevista de cabeceras a segmentos y claves HLS sin ampliar credenciales a orígenes no confiables; definir la política según el origen y la configuración actual antes de tocar código.
- La cancelación del proxy está validada por CI #393; no se declara cerrada toda P0-02. No hay validación física en dispositivo.
- Esta actualización documental dispara una nueva ejecución de CI. No añadir commits mientras la ejecución asociada esté queued/in_progress, por la política `cancel-in-progress: true`.


## 10. Seguimiento de P0-02 — alcance de credenciales en proxy multimedia (2026-12-24)

- [x] Revisada la implementación actual de `LocalStreamHeaderProxy.kt`: el modo con token ya comparaba el origen objetivo con el primer origen registrado, pero el modo sin token consideraba confiables todos los orígenes registrados. En HLS, referencias de segmentos/claves se registran sin cabeceras por URL, pero las cabeceras base podían incluir Cookie/Authorization y alcanzar otro origen.
- [x] Corrección localizada preparada en este lote: fijar el origen inicial para ambos modos y retirar Cookie/Authorization cuando la URL objetivo registrada no coincide con ese origen; se conservan cabeceras no secretas permitidas como User-Agent. Añadida regresión para el modo sin token y cabeceras por URL.
- [x] CI #398 validó el cambio: Debug, JVM, Robolectric y Lint/Análisis Estático pasaron; Release fue omitido. Esto valida la regresión automatizada añadida, no el comportamiento en todos los proveedores reales.
- [ ] Revisar flujos legítimos multi-origen que requieran un diseño explícito de autorización por origen; no reintroducir el reenvío global de credenciales como solución rápida.
- [ ] HLS/DASH real, pruebas físicas y APK Release siguen pendientes.


## 11. Actualización tras CI #398 (2026-12-24)

- HEAD de `Remejoras-Cambios`: `66ed0f1f2adad1eb4894648830fe55dda39504f6`.
- CI #398: éxito en Debug, JVM, Robolectric y Lint/Análisis Estático; Release omitido. URL: https://github.com/cdg3888/Plexoh-F2/actions/runs/51605792487
- `main` verificada sin cambios: `4082132a54d7e5ecaa54790fc7eacd72671b42f6`.
- Siguiente tarea técnica: auditar cómo se registran las URLs HLS/DASH multi-origen y definir una política explícita de credenciales por origen; añadir regresiones para URL firmada y redacción de secretos en logs solo donde falte cobertura. No declarar P0-02 cerrado hasta completar la revisión de flujos legítimos y pruebas específicas.
- No se hizo prueba física, APK Release ni validación integral con proveedores HLS/DASH reales.


## 12. Estado reconciliado — CI #400 a #402 y credenciales cross-origin (2026-12-24)

- HEAD verificado de `Remejoras-Cambios`: `68d3671bd85ca9a1de1878a03d7e961d2f806c3e` (`test: cover cross-origin proxy credentials`). La comparación de la rama con este SHA dio `identical`.
- `main` sigue fuera del alcance; SHA de referencia conocido: `4082132a54d7e5ecaa54790fc7eacd72671b42f6`. No se hizo merge, release ni build local.
- CI #400 (`51609694008`) sobre `6622a4dc30ba5cd1f7f5e5c74b313661281a2d6f`: success. Se añadió rechazo de URLs del stream que contienen credenciales incrustadas (`userinfo`).
  Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51609694008
- CI #401 (`51611620887`) sobre `edd358e2d6cc5708a9f39eaadbff005f84c12e0d`: success. El filtrado cross-origin ahora elimina también `Proxy-Authorization`, además de `Cookie` y `Authorization`.
  Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51611620887
- CI #402 (`51613296826`) sobre el HEAD actual: **success**. Jobs verificados: Compilar APK Debug, Pruebas Unitarias (JVM), Pruebas Robolectric y Lint/Análisis Estático = success; Compilar APK Release = skipped.
  Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51613296826
- Regresiones añadidas en `CastAndProxyTest.kt`: el proxy regular no reenvía `Proxy-Authorization` a una URL registrada de otro origen; `registerUrl` rechaza una URL con usuario/contraseña incrustados y devuelve un mensaje que identifica el problema. Estas pruebas quedaron incluidas en CI #402 verde.
- **P0-02 continúa abierta.** No repetir pruebas ya verdes para Range/206, cancelación upstream, redirecciones cross-origin y filtrado de las tres cabeceras sin una regresión nueva. Pendiente inspeccionar preservación de query strings firmadas durante reescritura HLS, redacción de URLs/secretos en logs y política de cabeceras para segmentos/claves multi-origen.
- Después de esta actualización documental, esperar a que termine su CI automática antes de cualquier otro commit, porque el workflow usa `cancel-in-progress: true`.
- Sin prueba física en teléfono/Android TV, sin validación de proveedores HLS/DASH reales y sin APK Release validada.


## 13. Revisión posterior del código HLS — corrección del estado pendiente (2026-12-24)

- Al inspeccionar el HEAD `68d3671bd85ca9a1de1878a03d7e961d2f806c3e`, se confirmó que `CastAndProxyTest.kt` **ya contiene** `localProxyPreservesSignedQueryParametersWhenRewritingHlsReferences`. Verifica referencias relativas y absolutas, parámetros de firma/expiración y preservación de escapes porcentuales después de reescribir la playlist.
- La prueba forma parte del código presente en el HEAD validado por CI #402; por tanto, la preservación de query strings firmadas en esa ruta está **cubierta por prueba automatizada en CI #402** y no debe volver a listarse como prueba faltante salvo que aparezca una regresión. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51613296826.
- Revisión estática de `LocalStreamHeaderProxy.kt`: la reescritura HLS resuelve referencias con `URI.resolve` y registra únicamente referencias HTTP(S); no se encontraron llamadas de logging en este archivo. Esto **no** sustituye la auditoría global de logs en otros módulos.
- Pendientes reales de P0-02: (1) auditoría global de logs y diagnósticos para asegurar que no impriman URLs firmadas/secretos; (2) determinar y probar la política de cabeceras para segmentos y claves HLS/DASH multi-origen sin filtrar credenciales a orígenes no confiables; (3) validación con proveedores reales y dispositivo físico.
- No se modificó código funcional en esta revisión; solo se corrigió el registro documental para evitar repetir una prueba que ya existe.

## 14. Reconciliación CI #404–#405 y cobertura de Proxy-Authorization (2026-12-24)

- CI #404 (run ID `51615031115`) terminó con **success**. Pruebas Unitarias (JVM), Compilar APK Debug, Pruebas Robolectric y Lint/Análisis Estático: success. Compilar APK Release: skipped. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51615031115.
- Tras finalizar #404, se actualizó `app/src/test/java/com/cdgapp/plexoh/data/cast/CastAndProxyTest.kt` para añadir `assertNull(received.getHeader("Proxy-Authorization"))` en `regularProxyDoesNotForwardCredentialsToCrossOriginRegisteredUrl`. El diff del commit confirma que es un cambio exclusivamente de prueba; no modifica el comportamiento de producción.
- Commit: `fa171bca9d6e90844fccc1ee656a0bf4287bd0ca`, mensaje `test: assert proxy authorization is stripped cross-origin`.
- CI #405 (run ID `51616701323`) terminó con **success**. Pruebas Unitarias (JVM), Compilar APK Debug, Pruebas Robolectric y Lint/Análisis Estático: success. Compilar APK Release: skipped. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51616701323.
- La nueva comprobación directa de `Proxy-Authorization` queda cubierta por CI #405. No repetir esta tarea salvo regresión.
- Pendientes de P0-02: auditoría global de logs/diagnósticos para URLs firmadas y secretos; revisar la política de cabeceras para segmentos y claves HLS/DASH multi-origen sin filtrar credenciales; validar proveedores reales y dispositivo físico. No declarar P0-02 cerrada.
- Pendiente además evaluar CORS y el alcance del token de `LanMediaServer` con foco en compatibilidad Cast/DLNA antes de cambiar su comportamiento.
- No se validó APK Release ni se hicieron pruebas físicas. `main` permanece fuera del alcance; no hubo merge ni publicación.
- Esta actualización documental crea una nueva ejecución de CI. No añadir más commits mientras esa ejecución esté queued/in_progress por `cancel-in-progress: true`.

## 15. Auditoría de redacción de secretos — hallazgo y corrección (2026-12-24)

- Revisión de `DiagnosticRedactor.kt` y `DiagnosticRedactorTest.kt` en `Remejoras-Cambios`: el redactor ya cubría `token`, `access_token`, `refresh_token`, firmas habituales HLS y credenciales URL, pero no reconocía los alias `auth_token`, `bearer_token` y `oauth_token` porque el guion bajo forma parte de una palabra para la expresión regular.
- Corrección preparada: añadir esos tres patrones explícitos y una prueba de regresión que comprueba que se ocultan sus valores y se conserva el parámetro no sensible `quality=720`.
- Esta modificación todavía requiere CI verde antes de considerarse validada.
- Alcance de auditoría: se inspeccionaron los puntos centrales de persistencia/exportación de diagnósticos y llamadas seleccionadas que registran URLs. No se considera completa la auditoría de todos los llamadores de `DiagnosticLogger.record`; falta barrido sistemático del árbol completo y revisar valores que se muestran directamente en UI o se envían a servicios.
- Pendientes: revisar la política de cabeceras de segmentos/claves HLS/DASH multi-origen; evaluación de CORS/token de `LanMediaServer` con pruebas de compatibilidad Cast/DLNA; auditoría de mensajes de error visibles y del cuerpo de errores de GitHub API; pruebas físicas/proveedores reales y APK Release.
- No se modificó `main`, no hubo merge ni publicación.

## 16. Auditoría adicional de secretos en cabeceras Cookie y errores de GitHub API (2026-12-24)

- Hallazgo confirmado en `DiagnosticRedactor.kt`: el patrón anterior para `Cookie:` terminaba en el primer punto y coma; las cookies siguientes en la misma cabecera podían quedar visibles si sus nombres no coincidían con los patrones de secretos.
- Corrección: redactar la cabecera Cookie completa hasta el fin de línea y añadir prueba que verifica que se oculten pares posteriores y se conserve el texto de la siguiente línea.
- Hallazgo adicional en `GitHubIssueReporter.kt`: el error HTTP incorporaba el cuerpo completo de respuesta de GitHub a la excepción. Se elimina ese cuerpo del mensaje de error para no propagar contenido remoto innecesario a diagnósticos; se conserva el código HTTP.
- La corrección requiere CI verde. No se deben crear más commits mientras la ejecución quede activa.
- Sigue pendiente el barrido sistemático de todos los llamadores de diagnóstico, la revisión HLS/DASH multi-origen y CORS/token de LAN/Cast/DLNA. No cerrar P0-02; Release y pruebas físicas siguen pendientes.
- No se modificó `main`, no hubo merge ni publicación.



## 17. Reconciliación CI #408 — prueba Cookie mal formada y siguiente corrección

- CI #408 (`51623342198`) terminó en **failure**. Rama `Remejoras-Cambios`, HEAD evaluado `0cac5aff393340985e723a9503d817bf03dd435e`. URL: https://github.com/cdg3888/Plexoh-F2/actions/runs/51623342198.
- La compilación APK Debug de prueba (arm64-v8a) pasó. Las pruebas unitarias JVM y Robolectric fallaron por la misma regresión: `DiagnosticRedactorTest.redactsEntireCookieHeaderWithoutLeakingLaterCookiePairs`, línea 75.
- Causa identificada en el test: la entrada usa `\\n` (barra invertida literal + n) donde se requiere `\n` para representar un salto de línea real. Así, `next=visible` queda en la misma línea que la cabecera Cookie y la aserción falla. Corrección localizada: cambiar únicamente la entrada del test a un salto de línea real; conservar la redacción de la cabecera Cookie completa.
- El trabajo de análisis estático también falló en la ejecución #408; el log de detekt presenta numerosas infracciones de complejidad/tamaño en archivos ajenos a este cambio. Separar y revisar el resultado exacto de detekt/ktlint después de corregir el test; no asumir que queda resuelto por corregirlo.
- Los logs también muestran respuestas HTTP 429 de Maven Central durante la ejecución. Registrar como ruido de infraestructura observado, no como causa demostrada de los fallos de pruebas.
- No crear nuevos commits mientras una ejecución asociada esté queued/in_progress. Tras la corrección, revisar todos los jobs y actualizar este archivo con evidencia. No afirmar validación hasta obtener CI verde.
- P0-02 sigue abierta. Continúan pendientes la auditoría global de llamadas de diagnóstico, política de cabeceras HLS/DASH multi-origen, evaluación CORS/token de LAN/Cast/DLNA, validación con proveedores reales/dispositivo físico y APK Release. `main` no debe modificarse.


## 18. Reconciliación CI #409 — regresión de Cookie corregida

- CI #409 (`51626384950`) terminó en **success** sobre `4ad5b26970b99344a4ef7c9d26e4b0f57a415402` en `Remejoras-Cambios`: [ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/51626384950).
- Trabajos revisados: Pruebas Unitarias JVM **success**, Pruebas Robolectric **success**, Lint y Análisis Estático **success**, Compilar APK Debug **success**. Compilar APK Release quedó **skipped**; no está validada.
- La corrección de `DiagnosticRedactorTest.redactsEntireCookieHeaderWithoutLeakingLaterCookiePairs` quedó validada en CI: ahora la entrada contiene un salto de línea real, permitiendo verificar que la cabecera Cookie se oculta completa sin ocultar la siguiente línea.
- Se conserva el cambio de seguridad de `DiagnosticRedactor.kt` para redactar todos los pares de la cabecera Cookie, y el cambio en `GitHubIssueReporter.kt` para no propagar el cuerpo de error HTTP de GitHub.
- CI #408 se conserva como antecedente fallido; no se borra del historial. La prueba corregida y los controles estáticos pasan en #409.
- Próximo trabajo, sin repetir estas pruebas: barrido sistemático de `DiagnosticLogger.record` y logs directos; luego política de cabeceras HLS/DASH entre orígenes y evaluación CORS/token de `LanMediaServer` sin romper Cast/DLNA. P0-02 sigue abierta. Validación física, proveedores reales y APK Release siguen pendientes.
- `main` no fue modificado, no hubo merge ni publicación.


## 19. Auditoría de cabeceras de credenciales entre orígenes — corrección pendiente de CI (2026-12-24)

- Hallazgo confirmado al revisar `LocalStreamHeaderProxy.kt`: el filtrado cross-origin eliminaba solo `Cookie`, `Authorization` y `Proxy-Authorization`. Cabeceras de autenticación alternativas, como `X-Api-Key`, `X-Auth-Token` y `X-Playback-Token`, podían cruzar el límite de origen cuando estaban en `baseHeaders` o `perUrlHeaders`.
- Corrección localizada: centralizar la clasificación de cabeceras sensibles y aplicarla tanto al combinar cabeceras en una solicitud cross-origin como al seguir redirecciones. Se conservan cabeceras no credenciales como `Referer` para no romper proveedores que las requieren.
- Prueba de regresión añadida en `CastAndProxyTest.kt`: registra primero un origen confiable, solicita un recurso desde otro origen e inspecciona las cabeceras que realmente recibe el segundo servidor.
- Estado: **implementado en la rama, pendiente de CI**. No cerrar P0-02 ni declarar la corrección validada hasta revisar todos los trabajos de la ejecución asociada.
- No se modificó `main`, no hubo merge ni publicación. La validación física, el APK Release y la compatibilidad con proveedores reales siguen pendientes.


## 20. CI #411 verde y siguiente endurecimiento de diagnósticos (2026-12-24)

- CI #411 (`51628796447`) sobre `22d1cc2efa1eecd590295e4c85235c213619be8e`: **success**. JVM, Robolectric, Lint/Análisis Estático y APK Debug pasaron; APK Release quedó `skipped`. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51628796447.
- La corrección cross-origin de cabeceras sensibles en `LocalStreamHeaderProxy.kt` queda validada por CI #411. No demuestra compatibilidad con todos los proveedores ni reemplaza pruebas físicas.
- Nueva auditoría del redactor encontró alias de credenciales no cubiertos explícitamente: `ticket`, `credential(s)`, `secret`, `session`, `session_token`, `sid` y `api_token`. Se amplía el patrón y se agregan pruebas para que estos valores se oculten y se conserven parámetros no sensibles como `quality=720` e `id=123`.
- Se endurece el límite de exportación en `GitHubIssueReporter.kt`: `exceptionClass` pasa por `DiagnosticRedactor` antes de usarse en el título/cuerpo del issue. El cuerpo HTTP remoto continúa excluido de errores exportables.
- Estado de esta corrección: **implementada, pendiente de CI**. No marcar como validada hasta revisar todos los jobs de la nueva ejecución.
- Próximos pendientes sin repetir tareas verdes: barrido sistemático de llamadores de diagnóstico y logs directos; completar política de cabeceras HLS/DASH multi-origen; auditar CORS/token del servidor LAN y compatibilidad Cast/DLNA. P0-02 sigue abierta. APK Release, proveedores reales y pruebas físicas siguen pendientes.
- Rama base de este lote: `22d1cc2efa1eecd590295e4c85235c213619be8e`. `main` no se modifica; sin merge ni publicación.


## 21. CI #412 verde y hallazgo de persistencia inmediata de excepción (2026-12-24)

- CI #412 (run ID `51632618055`) sobre `1013f9ec4c73b3b7ee3c5cc1d5359b030f40826f`: **success**. Jobs revisados: Pruebas Unitarias JVM, Pruebas Robolectric, Compilar APK Debug y Lint/Análisis Estático = success; Compilar APK Release = skipped. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51632618055.
- La ampliación de alias sensibles en `DiagnosticRedactor.kt`, sus pruebas y la sanitización de `exceptionClass` en el límite de exportación de `GitHubIssueReporter.kt` quedan validadas por CI #412.
- Auditoría del flujo de `DiagnosticLogger.log` encontró un hueco distinto: `message`, `stackTrace`, fuente y ubicación se redactaban antes de guardar el informe, pero `exceptionClass` se añadía al informe en memoria/persistencia con el nombre de clase sin pasar primero por el redactor. El exportador lo saneaba después, pero el objeto pendiente inmediato y el JSON local podían contener ese valor crudo.
- Corrección localizada en este lote: redactar `error.javaClass.name` antes de construir `DiagnosticIssueReport`. Se conserva la sanitización de exportación como segunda barrera. Requiere una nueva ejecución de CI antes de marcarla validada.
- Pendientes principales: barrido sistemático de todos los llamadores de diagnóstico y logs directos; política de cabeceras HLS/DASH multi-origen; CORS/token de `LanMediaServer` y compatibilidad Cast/DLNA. P0-02 sigue abierta. APK Release, proveedores reales y pruebas en teléfono/Android TV siguen pendientes.
- No se modificó `main`, no hubo merge ni publicación. No realizar otro commit hasta que la ejecución de CI de este lote termine.


## 22. CI #413 verde y auditoría inicial de servidor LAN/Cast (2026-12-24)

- CI #413 (run ID `51641048032`) sobre `9f3884d0a607300747715a35a578400c08296428`: **success**. JVM, Robolectric, Lint/Análisis Estático y APK Debug pasaron; APK Release quedó `skipped`. Enlace: https://github.com/cdg3888/Plexoh-F2/actions/runs/51641048032.
- Queda validada por CI la corrección en `DiagnosticLogger.kt`: el nombre de clase de la excepción se redacta antes de construir el informe pendiente y guardarlo, manteniendo la redacción de exportación como defensa adicional.
- Auditoría inicial de `LanMediaServer.kt`: la ruta de recurso requiere el token aleatorio de 24 bytes codificado en Base64 URL-safe; métodos admitidos para contenido son GET/HEAD y OPTIONS valida también la ruta; se limitan tamaño y cantidad de cabeceras, se valida MIME para evitar inyección CR/LF y se limita la transmisión de archivos a ubicaciones administradas por Plexoh o URI de contenido con tamaño comprobable. No se confirma en esta pasada un defecto que justifique cambiar código a ciegas.
- Riesgo/decisión pendiente: CORS usa `Access-Control-Allow-Origin: *` deliberadamente para compatibilidad de receptores locales. El token de la URL actúa como credencial bearer; debe mantenerse aleatorio, no registrarse en logs ni compartirse fuera del flujo de casting, y el servidor debe cerrarse al terminar el envío. Verificar esos ciclos de vida en los llamadores y pruebas.
- `LocalStreamHeaderProxy.kt` tiene token de acceso opcional configurable (`requireAccessToken`, por defecto true), limita métodos/headers y elimina cabeceras sensibles al cruzar orígenes. Falta terminar auditoría de redirecciones y reescritura HLS/DASH con credenciales.
- Siguiente: rastrear los puntos de inicio/cierre de `LanMediaServer`, los sitios donde se comparte su URL y logs directos de diagnóstico; después completar redirecciones/HLS/DASH. P0-02 sigue abierta. APK Release y pruebas reales en teléfono/Android TV siguen pendientes.
- No se modificó `main`, no hubo merge ni publicación.

## 23. Auditoría de ciclo de vida Cast y limpieza de recursos en fallos de sesión (2026-12-24)

- CI #414 (`51647110232`) terminó en **success** sobre `f6f1f9420f976dfcd11a5cf61d63be77540f8ed6`; JVM, Robolectric, análisis estático y APK Debug pasaron. APK Release quedó `skipped`. [Ejecución #414](https://github.com/cdg3888/Plexoh-F2/actions/runs/51647110232).
- Hallazgo confirmado en `GoogleDlnaScreencastProvider.kt`: los callbacks `onSessionStartFailed` y `onSessionResumeFailed` actualizaban el estado de error pero no limpiaban `pendingCast`, `castLocalServer` ni `castHeaderProxy`. Si una sesión fallaba después de preparar el recurso, el servidor/proxy local podía seguir escuchando y la URL bearer podía seguir activa sin una sesión de reproducción útil.
- Corrección aplicada: ambos callbacks ahora descartan `pendingCast`, cierran y nulifican el servidor LAN y el proxy de cabeceras antes de publicar el error. Los cierres existentes en desconexión, fin de sesión, cancelación y errores de preparación se mantienen.
- Auditoría de `LocalStreamHeaderProxy.kt`: redirecciones automáticas de OkHttp están deshabilitadas y los saltos se procesan manualmente; se rechaza degradar HTTPS a HTTP, hay límite de 10 saltos y se eliminan cabeceras de credenciales al cambiar de origen. La reescritura HLS está limitada a playlists de hasta 2 MiB y conserva referencias HTTP(S) relativas/absolutas y query strings firmadas. La política actual evita propagar credenciales a CDN de otro origen; esto puede requerir pruebas de compatibilidad con proveedores reales.
- Riesgo residual: CORS comodín en el proxy LAN sigue siendo una decisión de compatibilidad; la protección depende del token URL y del ciclo de vida del servidor. Revisar aún todos los puntos de diagnóstico/logs y comprobar reescritura HLS con proveedores reales. DASH con cabeceras/streams de audio emparejados se rechaza explícitamente en validación, mientras que DASH público sin cabeceras sigue una ruta directa; falta validación física con receptores.
- Estado de la corrección del callback: **pendiente de CI**. No marcar como validada hasta revisar todos los jobs. P0-02 continúa abierta; APK Release y pruebas físicas en teléfono/Android TV siguen pendientes.
- No se modificó `main`, no hubo merge ni publicación.


## 24. Auditoría de cancelación estructurada en Cast/DLNA (2026-12-24)

- **Hallazgo:** `performDiscovery`, `castMedia`, `castToChromecastDevice` y `castToDlnaDevice` capturaban excepciones amplias sin tratar primero `CancellationException`. Como consecuencia, una cancelación de coroutine podía convertirse en un `Result.failure`/estado de error o continuar con trabajo posterior, en vez de propagarse al caller.
- **Corrección integrada en código en este commit:** añadir ramas explícitas para `CancellationException` antes de `Exception`. En las operaciones de envío, cerrar servidores/proxies locales y limpiar el cast pendiente antes de volver a lanzar la cancelación. En descubrimiento, propagar la cancelación para que `startDiscovery` pueda cancelar el deferred y ejecutar su limpieza `finally`.
- **Cobertura:** no se añadió todavía una prueba dedicada que cancele cada operación de forma controlada. CI debe confirmar compilación, tests existentes y análisis; después se debe añadir cobertura específica si la arquitectura de pruebas permite inyectar los transportes/frameworks sin instrumentación pesada.
- **Estado:** cambio funcional pendiente de CI. No declarar P0-03 cerrado: siguen pendientes revisión completa de callbacks de sesión, política de exposición de URLs con token, compatibilidad HLS/DASH y pruebas físicas en receptor/teléfono.
- **Siguiente auditoría:** revisar todos los `DiagnosticLogger.record/log` y mensajes de estado de Cast/DLNA para evitar filtrar URLs firmadas, token LAN, cookies, cabeceras o mensajes upstream; revisar además cancelación de operaciones asíncronas y las pruebas HLS multi-origen sin repetir casos ya validados.
- No tocar `main`, no hacer merge ni Release y no ejecutar build local.

## 25. Corrección de cancelación absorbida durante descubrimiento Cast (2026-12-24)

- Auditoría posterior a CI #416 detectó que `performDiscovery()` todavía usaba dos bloques `runCatching` dentro de `withContext(Dispatchers.Main)`. Kotlin `runCatching` captura `Throwable`, por lo que podía convertir una `CancellationException` en un fallo ordinario y evitar que la cancelación llegara al `catch` externo.
- Corrección aplicada en `GoogleDlnaScreencastProvider.kt`: ambos bloques se reemplazaron por `try/catch` explícitos; `CancellationException` se vuelve a lanzar y las excepciones ordinarias mantienen el registro diagnóstico y el comportamiento de descubrimiento tolerante a fallos.
- CI #416 (run ID `51656338376`) sobre el padre `447b70cab191f52c730c50587340a8f49401b2dd` terminó en **success** en el segundo intento. Esta nueva corrección aún requiere su propia ejecución CI; no está validada todavía.
- Cobertura dedicada para cancelación de `CastContext`/MediaRouter sigue pendiente de evaluar según los puntos de inyección disponibles. No afirmar cobertura específica por el solo hecho de que el CI general pase.
- Próximo paso tras CI verde: revisar callbacks de sesión y exposición de errores/URLs firmadas; mantener abiertas las pruebas físicas, compatibilidad con proveedores reales y APK Release. P0-02/P0-03 no se cierran con este cambio.
- Solo se actualizará la rama `Remejoras-Cambios`; `main` permanece intacta, sin merge ni publicación.

## Estado reconciliado más reciente — CI #417 y auditoría de cancelación (2026-12-24)

- HEAD validado antes de esta nueva corrección: `00a4b22d16f92d595a3412d5578f43e39f7e5ef7` (`fix: preserve cancellation during cast discovery`). CI #417, run `51662152455`, terminó **success**: APK Debug, JVM, Robolectric y Lint/Análisis Estático pasaron; APK Release fue omitido. https://github.com/cdg3888/Plexoh-F2/actions/runs/51662152455
- Auditoría posterior encontró otro punto en `GoogleDlnaScreencastProvider.castToChromecastDevice()`: `runCatching { dlnaTransport.stop() }` podía capturar `CancellationException` de la operación suspendible y continuar con el cambio a Chromecast aunque el llamador hubiera cancelado.
- Corrección preparada en el siguiente commit: usar `try/catch`, propagar `CancellationException` y seguir tolerando excepciones ordinarias al detener DLNA para no bloquear una nueva sesión Chromecast. La limpieza de recursos de Chromecast ya está en el catch externo de cancelación.
- Estado de esta corrección: implementada en código y enviada a CI en un commit separado; **no validada hasta que su ejecución asociada termine success**. No hay prueba unitaria específica de esta secuencia; evaluar cobertura de regresión viable tras revisar los puntos de inyección, sin afirmar que el CI general prueba la cancelación de este método.
- Próxima auditoría: buscar todos los `runCatching` que envuelvan llamadas suspend en los módulos Cast/DLNA y confirmar que no absorban cancelación; después revisar mensajes de error y exposición de URLs/credenciales. Pruebas físicas y APK Release siguen pendientes.
- Solo trabajar en `Remejoras-Cambios`; `main` permanece intacta, sin merge ni publicación.
