# Auditoría transversal continuada — registro de lectura, hallazgos y candidatos a división (28 de diciembre de 2026)

- **Rama de documentación:** `Plexoh-Update-Code`. El archivo maestro se actualiza preservando el contenido previo completo. HEAD consultado antes de documentar: `0b43c9da8b9905610f2801ffb9a214b69f4019d8`; CI #562 [SUCCESS](https://github.com/cdg3888/Plexoh-F2/actions/runs/52286547851). Las ejecuciones recientes consultadas estaban completadas; no se observó una CI activa antes de esta actualización.
- **Alcance de este registro:** auditoría estática y lectura de fragmentos de código. No se modificaron archivos de implementación ni se ejecutaron pruebas locales. No se declara validación funcional de los hallazgos.
- **Inventario/porcentaje:** se conserva el cálculo provisional previo de 80,6 % (29/36 archivos grandes parcialmente examinados; 7 pendientes de comenzar en el inventario anterior). Se detectó además `PlexohVideoPlayerPanel.kt` como archivo de 30.152 bytes que debe conciliarse con el inventario actual. No aumentar el porcentaje hasta terminar integralmente archivos del inventario reconciliado. El número de líneas es aproximado por fragmentos solicitados; no es un acumulado de líneas únicas.

## Fragmentos examinados en este tramo

- `karaoke-studio/src/main/java/com/cdgapp/plexoh/karaoke/data/ai/MdxNetAudioProcessor.kt`: fragmentos de procesamiento ONNX/ISTFT, FFT, lectura de cabecera WAV, lectura PCM y escritura de cabecera (solicitudes de líneas 1–180, 380–620 y 620–760; la salida efectiva de algunas llamadas fue parcial). Hallazgos: la ruta de entrada vacía puede producir WAV válido estructuralmente pero sin muestras; conversión de contador `Long` a `Int` para el tamaño WAV sin límite visible; el lector PCM calcula marcos completos a partir de bytes leídos y no informa explícitamente de una lectura truncada/no alineada; el lector WAV usa valores por defecto y no se observó validación completa de formato PCM/bit depth antes de interpretar bytes como PCM16. Confirmar el flujo completo y pruebas antes de cerrar.
- `karaoke-studio/src/main/java/com/cdgapp/plexoh/karaoke/data/ai/OnnxStemSeparatorEngine.kt`: fragmento final 380–526 y revisión previa del flujo de conversión, cancelación y limpieza. Se observó cierre de sesión/opciones y propagación de cancelación en el finalizador; conversión FFmpeg a WAV 44,1 kHz, estéreo, PCM16 como preparación para ONNX; no se debe confundir conversión de entrada con separación de stems. Pruebas existentes leídas, no ejecutadas.
- `karaoke-studio/src/test/java/com/cdgapp/plexoh/karaoke/OnnxStemSeparatorEngineTest.kt`: líneas 1–181. Casos revisados: cancelación después de conversión sin fallback de separación, fallo ONNX sin instrumental falso y limpieza de WAV temporales, cancelación de descarga de modelo y cancelación de mux. Añadir caso de WAV sin muestras/salida inválida y límites de tamaño.
- `app/src/main/java/com/cdgapp/plexoh/data/shield/RealShieldFilterProvider.kt`: fragmentos 250–430, 600–900, 900–1160 y 1160–1420. Revisión de carga de listas, allowlist, evaluación de solicitudes, excepciones persistentes de redirección, importación/exportación y persistencia. Hallazgo: las rutas de archivo y URI `content://` usan `readText()` sin límite visible, mientras las descargas de URL tienen límite. El escritor de reglas usa `activeRulesFile.writeText(content)`, sin escritura atómica visible; un corte durante la escritura podría dejar archivo parcial. `readStreamBounded` limita lo acumulado, pero si alcanza el máximo no distingue explícitamente entre archivo exacto al límite y contenido truncado adicional.
- `app/src/test/java/com/cdgapp/plexoh/data/shield/RuleMatcherTest.kt`: líneas 1–260. Cubre formato hosts, excepciones, opciones de red, dominio, redirecciones, selectores cosméticos, JSON y extracción de host/dominio registrable. No se encontró en el fragmento una regresión específica para la opción `$document`.
- `app/src/test/java/com/cdgapp/plexoh/data/shield/RealShieldFilterProviderTest.kt`: se solicitó un fragmento inicial 1–240; la respuesta de la herramienta en este tramo no quedó disponible en el registro de lectura visible, por tanto no contabilizar como revisión completa.
- `app/src/main/java/com/cdgapp/plexoh/ui/components/PlexohVideoPlayerPanel.kt`: archivo de 30.152 bytes; fragmentos solicitados alrededor de 1–170, 120–280, 281–440 y 440–650. Se observó ExoPlayer, data source cacheada con cabeceras, fallback ante errores de codec/contenedor y liberación de player/vista en el fragmento final. Falta completar el archivo de forma secuencial y comprobar cambios de lista/cabeceras, listeners, callbacks tardíos, índice actual y lifecycle.
- `app/src/test/java/com/cdgapp/plexoh/data/shield/RuleMatcherTest.kt` y `RealShieldFilterProviderTest.kt`: inspección estática solamente; no se ejecutaron.

## Hallazgos acumulados que siguen abiertos o requieren reconfirmación

1. **Alta — opción `$document` en `RuleMatcher.kt`:** `resourceTypeFlag(DOCUMENT)` devuelve `FLAG_DOCUMENT`, pero la máscara positiva examinada no incluye ese flag y el filtro por tipo solo se aplica si la máscara positiva no es cero. Por ello, las reglas `$document` podrían no restringir al tipo DOCUMENT. Añadir prueba positiva y negativa de regresión.
2. **Alta — validación de salida Karaoke:** comprobar que el WAV de salida contenga muestras y duración esperada; no basta con que el archivo tenga más de cero bytes. Evitar reportar éxito para WAV de 44 bytes sin audio.
3. **Media/alta — tamaño WAV:** validar límites antes de convertir tamaños `Long` a `Int`; documentar o manejar el límite del contenedor RIFF/WAV.
4. **Media — WAV/PCM malformado:** validar RIFF/WAVE, formato PCM, bit depth, canales, offsets/tamaños de chunks y lecturas parciales. El lector actual usa defaults para sample rate/canales cuando la cabecera es corta; confirmar si el llamador siempre garantiza WAV normalizado.
5. **Media — carga de reglas locales:** aplicar límite de bytes a archivo y `content://`, rechazar exceso en lugar de leer ilimitadamente. Considerar lectura atómica/temporal al persistir reglas y preservar el último archivo válido ante fallo.
6. **Media — descarga de listas:** detectar explícitamente si el cuerpo excede `maxBytes`; ahora la lectura termina al alcanzar el límite y puede aceptar contenido truncado si el parser todavía encuentra reglas válidas.
7. **Media — normalización/allowlist de Shield:** revisar `normalizeAllowlistHost`, `DomainUtils.extractHost` y `registrableDomain`; probar hosts malformados, puertos, userinfo, sufijos públicos como `co.uk`, y equivalencias de subdominios. No afirmar todavía que el caso `co.uk` sea explotable sin confirmar el normalizador real.
8. **Media — cookies:** `rootCookieDomain()` usa comprobaciones `endsWith("youtube.com")`/equivalentes sin frontera de etiqueta, y `analyzeSessions()` usa `contains(token)`; probar dominios señuelo como `evilyoutube.com`. Revisar escritura no atómica, errores ocultos y caducidades inválidas.
9. **Media — motores de medios:** revisar comprobaciones de URL basadas en substring en NewPipe y clasificación de URLs de YouTube/DLNA; preferir comparación de hostname con límites de subdominio. Auditar propagación de `CancellationException` y carreras de resultados obsoletos.
10. **Media — tareas asíncronas:** revisar `BrowserViewModel.saveEncodedLocalDownload()` por callback de finalización potencialmente doble; `BulkDownloadViewModel` y `ShareDownloadActivity` por estados de envío sin `finally`; importación TXT sin límite de tamaño; resultados de búsqueda que puedan llegar fuera de orden.
11. **Media — reproductor y proxy:** en `PlexohVideoPlayerPanel.kt`, completar auditoría de lifecycle y callback de fallback. En `GoogleDlnaScreencastProvider.kt`, revisar carreras de desconexión/cancelación y la clasificación de YouTube por substring de URL.
12. **Media — WebView:** la respuesta `new Response('', {status: 204})` debería revisarse porque las respuestas 204 no admiten cuerpo; revisar también callbacks dobles `reader.onerror/onloadend` y tareas tardías tras cierre de pestaña. No debilitar la validación de origen del puente.
13. **Media — biblioteca:** revisar reparación de miniaturas/orfandad y carreras de escaneo en `RoomLibraryRepository.kt`; la causa del fallo de miniaturas AV1/VP9/audio importadas no está confirmada.
14. **Media — estado de música:** revisar propagación de cabeceras en precarga, guardas contra resultados obsoletos y cancelación en `MusicPlaybackController.kt` y `HomeViewModel.kt`.

## Candidatos a dividir para facilitar futuras auditorías

Estos son candidatos estructurales, no propuestas para refactorizar ahora. No dividir archivos hasta revisar dependencias, visibilidad, pruebas y riesgo de regresión; priorizar cambios mecánicos pequeños y conservar APIs públicas.

- `PlexohWebView.kt` (~221 KB): separar por responsabilidades el puente/origen seguro, interceptación y transformación de respuestas, blobs/descargas, inyección/observadores DOM y gestión de pestañas; mantener el contrato de seguridad del puente en un módulo claramente testeable.
- `ShortsScreen.kt` (~202 KB) y `ShortsViewModel.kt` (~96 KB): extraer componentes visuales puros y coordinadores de estado/paginación en unidades testeables, sin cambiar navegación ni comportamiento.
- `BrowserScreen.kt` (~93 KB), `BrowserViewModel.kt` (~50 KB) y `PlexohNavigation.kt` (~60 KB): separar barra/controles, gestión de pestañas, flujo de detección→preview→reproductor y navegación; conservar validación de origen y cabeceras.
- `SettingsScreen.kt` (~81 KB), `MusicHubSheet.kt` (~77 KB), `HomeScreen.kt` (~76 KB), `LibraryScreen.kt` (~71 KB): dividir por secciones composables y subcomponentes con parámetros explícitos, no trasladar lógica de negocio de forma amplia.
- `BulkDownloadScreen.kt` (~35 KB) y `BulkDownloadViewModel.kt` (~35 KB): separar parseo/validación de entrada, análisis de enlaces y orquestación de descargas; añadir límites de tamaño y pruebas antes de mover lógica.
- `CaptureQueueScreen.kt` (~42 KB), `SnifferScreen.kt` (~33 KB), `LibraryComponents.kt` (~33 KB) y `PlexohVideoPlayerPanel.kt` (~30 KB): candidatos secundarios a extraer componentes visuales/estados de reproducción, solo si la auditoría integral confirma acoplamiento alto.
- `RealShieldFilterProvider.kt`: separar normalización de hosts, carga/persistencia de listas y evaluación de reglas tras añadir pruebas; mantener los controles de allowlist y precedencia.
- `MdxNetAudioProcessor.kt`: separar en clases internas testeables el parser/lector WAV, conversión PCM y STFT/FFT/ISTFT; medir memoria y rendimiento en dispositivo antes de cambiar el algoritmo.
- `OnnxStemSeparatorEngine.kt`: separar gestión del modelo/sesión, preparación de audio y ciclo de vida de temporales solo tras asegurar cancelación y limpieza.
- Archivos con cadenas de texto enormes o responsabilidades múltiples deben priorizarse por complejidad y acoplamiento, no solo por número de bytes. Antes de extraer, añadir pruebas de contrato; no crear nuevas ramas.

## Próximas acciones de auditoría

1. Reconciliar el inventario de archivos grandes con el árbol actual y enumerar exactamente los 7 pendientes; no asumir que la lista histórica sigue vigente.
2. Completar lectura secuencial de `PlexohVideoPlayerPanel.kt` y confirmar los fragmentos pendientes de `RealShieldFilterProviderTest.kt`.
3. Encontrar y revisar la implementación real de `DomainUtils`; añadir casos de pruebas sugeridos, sin modificar código hasta presentar el lote de correcciones.
4. Revisar `MdxNetAudioProcessor.kt` completo, especialmente cabecera WAV, límites de tamaño y comportamiento de lectura truncada.
5. Continuar por los archivos grandes restantes, registrando ruta, rangos de líneas leídos, hallazgos, prioridad y estado de verificación.
6. Mantener la cobertura provisional en 80,6 % hasta que el inventario actualizado permita un cálculo reproducible. No reportar como líneas únicas el volumen aproximado leído.
7. No ejecutar builds locales ni Release. Antes de cualquier commit, comprobar que no haya CI activa y respetar la rama de trabajo indicada por el usuario.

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

# Reorganización estructural — primera extracción de YouTube Hub (28 de diciembre de 2026)

- **Rama aislada:** `Plexoh-Update-Code`; base de trabajo `3b1d07e7ba1498b286326e97a4b00e997ce04449`. No se modifican `main` ni `Remejoras-Cambios`.
- **Cambio:** extraer `YouTubeHubSettingsSheet`, `HubSettingsSectionCard`, `HubSettingItem`, `HubShareDownloadQualitySetting` y `HubStartupCategorySetting` desde `ShortsScreen.kt` hacia `app/src/main/java/com/cdgapp/plexoh/ui/screens/shorts/YouTubeHubSettings.kt`.
- **Criterio de conservación:** mantener firmas, callbacks, textos, estilos, estado local `remember` y comportamiento de selección/eliminación de sugerencias; no alterar lógica de reproducción.
- **Alcance:** primera extracción estructural, sin rediseño funcional. La extracción no se considera validada hasta que termine CI.
- **Validación previa:** al preparar el cambio, la rama no tenía ejecuciones de GitHub Actions registradas. No se realizaron builds locales ni Release.
- **Pendiente:** revisar diff y resultado de CI; si falla, corregir de forma mínima antes de extraer otro bloque.


# Reorganización de Shorts — validación CI y corrección del primer fallo (28 de diciembre de 2026)

- **Rama aislada:** `Plexoh-Update-Code`; no se modifican `main` ni `Remejoras-Cambios`.
- **Primera extracción:** funciones de ajustes de YouTube Hub movidas desde `ShortsScreen.kt` a `YouTubeHubSettings.kt`.
- **CI habilitada para la rama:** el workflow existente `.github/workflows/android-ci Compilación y Pruebas.yml` ahora incluye `Plexoh-Update-Code` en su filtro de `push`; no se creó un workflow duplicado.
- **Ejecución inicial:** [#558](https://github.com/cdg3888/Plexoh-F2/actions/runs/52230338922) falló en compilación Mobile y TV, y por dependencia también fallaron pruebas y Lint. Causa confirmada: referencia sin importar `androidx.compose.material.icons.rounded.Close` en `YouTubeHubSettings.kt:314`.
- **Corrección aplicada:** agregado el import explícito `androidx.compose.material.icons.rounded.Close` en commit `1f967479fbcb0b0250c0176af3b70fca12a5ddf0`.
- **CI #560 validada:** [ejecución 52231687328](https://github.com/cdg3888/Plexoh-F2/actions/runs/52231687328), sobre commit `46c420010a4290801049021cc773a472ffa3577a`. Pruebas JVM, Robolectric, Lint/detekt/ktlint/Kover y compilación APK Debug arm64-v8a finalizaron correctamente; Release quedó omitida según la política del proyecto.
- **Incidencia corregida:** la ejecución #558 falló por el import de `Close`; se añadió el import y la ejecución #560 confirmó la corrección.
- **Siguiente extracción preparada:** mover `YouTubeHubNavigationDrawerSheet`, `YouTubeHubChannelsSectionView`, `YouTubeHubSavedSectionView` y `YouTubeHubHistorySectionView` a `app/src/main/java/com/cdgapp/plexoh/ui/screens/shorts/YouTubeHubLibrarySections.kt`, preservando firmas, callbacks, textos y comportamiento.
- **Validación de esta segunda extracción:** pendiente de CI tras el commit estructural. No se ejecutó build local ni Release.


# Reorganización de Shorts — segunda extracción: navegación, canales, guardados e historial (28 de diciembre de 2026)

- **Rama:** `Plexoh-Update-Code`; base verificada `46c420010a4290801049021cc773a472ffa3577a`. Se comprobó que no había ejecuciones CI activas antes de preparar el cambio.
- **Archivos:** `app/src/main/java/com/cdgapp/plexoh/ui/screens/shorts/ShortsScreen.kt` y nuevo `app/src/main/java/com/cdgapp/plexoh/ui/screens/shorts/YouTubeHubLibrarySections.kt`; actualización de este archivo maestro.
- **Alcance:** mover cuatro composables visuales a un archivo de responsabilidad específica. Las funciones pasan de `private` a `internal` para permitir su uso desde `ShortsScreen.kt`; sus parámetros y lógica interna se conservan.
- **Validación anterior:** CI #560 pasó en su totalidad para JVM, Robolectric, análisis estático y APK Debug arm64-v8a; Release quedó omitida.
- **Estado de esta extracción:** cambios agrupados en un único commit; pendiente de ejecutar y revisar CI. No se hicieron builds locales ni Release.

# Reorganización estructural — segunda extracción validada y auditoría del siguiente archivo (28 de diciembre de 2026)

- **Rama y HEAD validado:** `Plexoh-Update-Code`, commit `e26da855a4ab6b1bf2e033aab3a1e196f7120958`. Se confirmó que no quedan ejecuciones activas asociadas a esta rama antes de registrar la siguiente fase.
- **CI #561:** [SUCCESS](https://github.com/cdg3888/Plexoh-F2/actions/runs/52282574913). Pasaron pruebas unitarias JVM, Robolectric, Android Lint + detekt/ktlint/Kover y APK Debug Test Mobile arm64-v8a. Release se omitió conforme a la política; no se hicieron builds locales.
- **Extracción validada:** `YouTubeHubNavigationDrawerSheet`, `YouTubeHubChannelsSectionView`, `YouTubeHubSavedSectionView` y `YouTubeHubHistorySectionView` viven ahora en `YouTubeHubLibrarySections.kt`. `ShortsScreen.kt` bajó de 4.446 a 4.005 líneas en esta extracción (441 líneas menos); se preservaron las firmas y la lógica interna, ampliando visibilidad a `internal` para llamadas entre archivos.
- **Próximo candidato de auditoría:** `app/src/main/java/com/cdgapp/plexoh/ui/screens/browser/PlexohWebView.kt`, aproximadamente 4.360 líneas / 221 KB. Se elige por tamaño, pero es un componente sensible: combina `PlexohJavascriptBridge`, estado y controlador de WebView, callbacks de navegación/descargas/intercepción y múltiples scripts JavaScript.
- **Hallazgo estructural inicial:** el archivo contiene responsabilidades distinguibles: (1) puente y transferencias Blob con límites de tamaño, (2) controlador y ciclo de vida del WebView, (3) callbacks de navegación, ventanas emergentes y descargas, (4) reglas/respuestas de intercepción y Shield, (5) construcción de scripts JavaScript para puente, privacidad, anti-popup, anuncios y detección de medios. Esos grupos son candidatos de separación tras revisar referencias y visibilidad; no se debe mover código sin mapear primero sus dependencias.
- **Guardas de seguridad a preservar:** las funciones de validación de origen del puente (`isTrustedWebViewBridgeCaller`, `normalizedWebViewOrigin`, `isSameWebViewSite`), límites de transferencias Blob, filtrado de cabeceras por destino y reglas de interceptación. La presencia de reglas de origen comodín para el listener no basta por sí sola para concluir vulnerabilidad: el despacho valida caller/origen y método; la auditoría debe seguir el flujo completo.
- **Estado de auditoría:** inventario estructural inicial completado; todavía no se ha movido ni modificado `PlexohWebView.kt`. Pendiente revisar el código por secciones y clasificar dependencias compartidas, puntos de entrada y pruebas antes de proponer la primera extracción.
- **Siguiente paso:** auditar en detalle `PlexohJavascriptBridge` y las transferencias Blob; después revisar callbacks de WebView/interceptación y scripts. Separar primero las piezas de menor acoplamiento y añadir los tests existentes o necesarios antes de extraer. No realizar cambios funcionales en esta fase de auditoría.
- **Restricciones:** mantener la rama aislada `Plexoh-Update-Code`; no tocar `main` ni `Remejoras-Cambios`, no crear ramas adicionales, no compilar localmente ni ejecutar Release y no hacer commits mientras haya una CI activa.


# Auditoría adicional — cookies y reproductor de vídeo; candidatos de división (28 de diciembre de 2026)

- **Rama auditada:** `Plexoh-Update-Code`.
- **HEAD comprobado antes de esta anotación:** `2be0777b7a517e0869458d2409c0fe0ab6a3cf6f`.
- **CI previa:** [Debug Test #563 — SUCCESS](https://github.com/cdg3888/Plexoh-F2/actions/runs/52312309056), sobre el HEAD indicado. Consulta de las diez ejecuciones más recientes: todas completadas; no se observó una ejecución activa antes de esta actualización documental.
- **Alcance:** lectura estática del archivo completo `PlexohCookieManager.kt` (679 líneas), prueba `PlexohCookieManagerReadBoundedTest.kt` (36 líneas) y archivo completo `PlexohVideoPlayerPanel.kt` (642 líneas). Sin builds locales, sin Release, sin cambios de implementación ni pruebas ejecutadas localmente.

## Hallazgos: `PlexohCookieManager.kt`

1. **Alta — frontera de dominio insuficiente en `rootCookieDomain()`.** Para varias plataformas usa `clean.endsWith("youtube.com")` (y equivalentes para Instagram, Facebook, Google, TikTok, X/Twitter) sin exigir igualdad exacta o un punto de separación. Por tanto, nombres como `evilyoutube.com` pueden clasificarse como `youtube.com`. El mismo archivo contiene otras funciones que sí usan comprobaciones con frontera (`host == domain || host.endsWith(".$domain")`), por lo que la política es inconsistente. Confirmado estáticamente; falta prueba de regresión del flujo de exportación/uso.
2. **Media/alta — detección de sesión por coincidencia parcial.** `analyzeSessions()` usa `dom.contains(token)` para atribuir cookies a plataformas. Un dominio señuelo que contenga `youtube.com`, `instagram.com` u otro token puede contribuir a un resumen de sesión falso. El resumen no prueba autenticación válida, pero puede mostrar un estado incorrecto.
3. **Media — lectura del archivo maestro sin límite.** Las importaciones individuales pasan por `readBoundedUtf8` (2 MiB por archivo; lote de 5 MiB), pero `readMasterCookies()` lee el archivo persistido con `file.readText()`, y otras rutas leen el archivo completo con `readLines()`. El límite de entrada no protege estas lecturas posteriores si el archivo maestro crece o se corrompe.
4. **Media — escritura directa no atómica.** `importRawCookies()` usa `netscapeCookiesFile.writeText(netscapeContent)` antes de terminar la inyección de cookies en WebView y actualizar el estado. Un fallo durante la escritura puede dejar el archivo incompleto; un fallo posterior puede dejar persistencia y estado en memoria desincronizados. No se ha demostrado una interrupción real.
5. **Cobertura de pruebas:** `PlexohCookieManagerReadBoundedTest.kt` contiene cuatro pruebas útiles para UTF-8, límite exacto, exceso y límite no positivo. No cubre fronteras de dominio señuelo, falsos positivos de `analyzeSessions`, lectura del archivo maestro acumulado ni recuperación ante fallo de escritura.
6. **Candidatos de división del archivo (679 líneas):**
   - **Primero, bajo acoplamiento:** extraer la política pura de dominio (`rootCookieDomain`, `canonicalMergeDomain`, clasificación de hosts y selección de URLs) a `CookieDomainPolicy.kt`, tras añadir pruebas para dominio exacto, subdominio válido y dominio señuelo.
   - **Segundo:** extraer parseo/serialización Netscape y fusión/deduplicación a `NetscapeCookieCodec.kt` con un modelo de cookie interno compartido. Mantener límites de tamaño y compatibilidad del formato.
   - **Tercero, opcional:** aislar persistencia atómica del archivo maestro en un pequeño almacén; mantener importación, inyección WebView, preferencias y `sessionState` en el coordinador hasta que los contratos estén probados.
   - **No dividir todavía:** `importRawCookies()` mezcla persistencia, inyección WebView y actualización de preferencias/estado. Separarla sin pruebas de fallos parciales podría cambiar el orden observable de importación. La extracción propuesta es estructural, no una autorización para cambiar comportamiento.

## Revisión de `PlexohVideoPlayerPanel.kt` (642 líneas)

- **Media — efecto de carga y sustitución de reproductor:** el reproductor se crea con `remember(headers)`, mientras la carga de elementos depende de `LaunchedEffect(items, initialIndex)`. Si cambian las cabeceras y la lista/índice permanecen iguales, puede crearse otra instancia de ExoPlayer sin que ese efecto vuelva a cargar/preparar los elementos en la nueva instancia. Requiere prueba de recomposición con cambio de cabeceras antes de corregir.
- **Media — reanudación automática:** el observador de ciclo de vida ejecuta `play()` en `ON_RESUME` cuando no está en PiP, sin una condición visible que distinga una pausa voluntaria anterior. Puede reanudar contenido que el usuario había pausado. Confirmar con prueba de lifecycle y estado de reproducción.
- **Puntos positivos observados:** el listener se elimina en `DisposableEffect`; el player se libera al disponer; el callback de fallback usa `rememberUpdatedState` para evitar capturar una lambda obsoleta. No se ejecutaron pruebas de dispositivo.

## Decisión de división y orden de trabajo

1. **Prioridad estructural máxima:** `PlexohWebView.kt` (~221 KB; puente JavaScript/origen, ciclo de vida WebView, callbacks, intercepción y scripts). Dividir por límites claros, empezando por código puro o scripts aislados; conservar las validaciones de origen, límites Blob y filtrado de cabeceras. Es más grande y sensible que CookieManager, por lo que exige mapa de referencias antes de mover código.
2. **Prioridad alta:** continuar la extracción gradual de `ShortsScreen.kt` y `ShortsViewModel.kt`. Ya hay dos extracciones validadas para YouTube Hub; preservar esa estrategia de lotes pequeños, con CI después de cada lote y sin cambiar comportamiento.
3. **Prioridad media:** `PlexohCookieManager.kt`, primero pruebas de frontera de dominio y codec; luego extracción de funciones puras. No realizar la división antes de definir contratos.
4. **Prioridad media:** `PlexohVideoPlayerPanel.kt`; extraer controles visuales solo después de resolver y probar el efecto de carga y el estado de pausa/reanudación.
5. **Regla de tamaño:** preferir 2–4 archivos con responsabilidades cohesivas por área, no multiplicar archivos pequeños ni mover lógica sensible en un solo lote.

## Métricas y límites de esta tanda

- `PlexohCookieManager.kt`: 679/679 líneas recibidas en la lectura completa.
- `PlexohCookieManagerReadBoundedTest.kt`: 36/36 líneas recibidas.
- `PlexohVideoPlayerPanel.kt`: 642/642 líneas recibidas en la lectura completa.
- Total recibido en estos tres archivos: **1.357 líneas** (no incluye líneas del maestro ni lecturas de rangos repetidos en otros turnos).
- Cobertura global de archivos grandes: se mantiene **80,6 % provisional** (29/36 parciales según el inventario histórico). No subir el porcentaje: el inventario requiere reconciliación con el árbol actual y el criterio de cobertura integral.
- Estado: hallazgos estáticos pendientes de pruebas; ninguna corrección funcional aplicada. El siguiente bloque será la auditoría profunda de `PlexohWebView.kt`, comenzando por el puente JavaScript y las transferencias Blob, y registrando rangos realmente leídos.


## Continuación de auditoría — verificación de pendientes y cierre de tanda (28 de diciembre de 2026)

- **Rama comprobada:** `Plexoh-Update-Code`.
- **CI antes de actualizar este registro:** última ejecución consultada #564, run ID `52320725242`, estado `completed / success`; las cinco ejecuciones recientes visibles estaban completadas, sin una ejecución activa al iniciar esta tanda. [Ejecución #564](https://github.com/cdg3888/Plexoh-F2/actions/runs/52320725242).
- **Inventario actual consultado:** árbol recursivo de la rama. Se mantienen como métricas distintas el total de archivos del repositorio y los archivos fuente grandes; no se publica un porcentaje global nuevo porque el registro histórico mezcla archivos parcialmente revisados, rangos solicitados cuya salida no siempre fue íntegra y criterios de tamaño/inventario que deben reconciliarse. No se atribuye como auditado un archivo por el mero hecho de haberlo listado.
- **Cambios de implementación:** ninguno. Esta tanda es auditoría estática; no se ejecutaron pruebas locales ni builds. Los hallazgos nuevos se registran como pendientes de prueba/corrección, no como fallos ya reproducidos en ejecución.

### Verificaciones realizadas en esta tanda

1. `app/src/main/java/com/cdgapp/plexoh/ui/components/PlexohVideoPlayerPanel.kt`: lectura de las secciones de inicialización del reproductor, listeners, construcción de la lista de MediaItem, ciclo de vida y controles de reproducción.
   - **Riesgo funcional a probar:** si se omite un elemento de `items` por URI vacía/no válida, la lista `mediaItems` ya no conserva necesariamente los mismos índices que `latestItems`. En `onMediaItemTransition`, si no se encuentra el `mediaId`, se usa `currentMediaItemIndex` y luego se indexa `latestItems`; esto podría notificar el elemento equivocado tras una omisión. Prueba sugerida: lista con un elemento intermedio no reproducible y transición a los siguientes elementos.
   - **Riesgo de comportamiento a validar:** el observer pausa en `ON_PAUSE` y llama incondicionalmente a `play()` en `ON_RESUME` cuando no hay PiP. Verificar que volver a la app no reanude contenido que el usuario había pausado manualmente antes de salir.
   - **Puntos positivos observados:** liberación de ExoPlayer y del observer en `onDispose`; eliminación de listener en `DisposableEffect`; fallback separado para errores de códec/contenedor; actualización de métricas con callbacks recientes vía `rememberUpdatedState`.
   - **Estado:** revisión estática parcial registrada; no cerrar como validado hasta comprobar el resto de interacciones y pruebas.

2. `app/src/main/java/com/cdgapp/plexoh/ui/screens/browser/BrowserViewModel.kt`, función `saveEncodedLocalDownload` (líneas 1160–1220 aproximadamente).
   - **Defecto de callback confirmado por inspección:** `onFinished` se invoca desde el bloque `finally` de la coroutine y también desde `job.invokeOnCompletion`. Cuando la coroutine se ejecuta normalmente, ambas rutas pueden invocar el callback, por lo que la finalización no es exactamente-una-vez. Esto es especialmente relevante para el presupuesto/limpieza de transferencias Blob en WebView. No se cambió código.
   - **Prueba sugerida:** contar invocaciones en éxito, error de decodificación, error de guardado y cancelación antes/durante la ejecución; establecer contrato de una sola invocación y cubrir la cancelación antes de que el cuerpo empiece.

3. `app/src/main/java/com/cdgapp/plexoh/data/shield/RuleMatcher.kt`:
   - **Hallazgo confirmado por código:** `FLAG_DOCUMENT` está fuera de `POSITIVE_TYPE_MASK`, aunque `resourceTypeFlag(DOCUMENT)` devuelve ese flag. Además, el parser asigna `document`, `doc` y `all` al mismo flag. El filtro de tipo positivo solo se aplica cuando la máscara positiva es distinta de cero, de modo que esas opciones no restringen las reglas como su nombre sugiere y `all` no se diferencia de `document`. Añadir pruebas de tipo DOCUMENT y tipos no-documento para ambas opciones antes de corregir.
   - **Limitación de dominio confirmada:** `DomainUtils.registrableDomain` mantiene una lista manual de ocho sufijos multi-etiqueta; no implementa una Public Suffix List completa. El resultado puede ser incorrecto para sufijos no incluidos. No se ha demostrado en esta tanda un bypass concreto; mapear consumidores y añadir casos de prueba antes de cambiarlo.

4. `app/src/main/java/com/cdgapp/plexoh/domain/model/ShieldAndStreamModels.kt`:
   - **Inconsistencia de estado confirmada:** `isAnyShieldActive` considera `dohMode != OFF` como protección activa, pero `protectionMode` devuelve `OFF` cuando todos los módulos de filtrado están apagados, incluso si DoH sigue activado. Definir explícitamente si DoH debe contar como modo de protección y cubrir los cuatro casos (módulos apagados/encendidos × DoH apagado/encendido).

5. Tests de Shield:
   - Confirmada existencia de `RuleMatcherTest.kt` y `RealShieldFilterProviderTest.kt`. Los fragmentos visibles cubren opciones de reglas comunes, hosts, allowlist, listas desde archivo/URL, redirecciones y backups.
   - No se encontraron en el inventario actual tests con nombres `DomainUtilsTest`, `ShieldAndStreamModelsTest` ni `PlexohVideoPlayerPanelTest`. Esta ausencia por nombre no excluye pruebas indirectas en otras clases.
   - Pendientes de añadir/correr: regresiones `$document/$all`, dominios señuelo, límite de tamaño para importación de reglas, callback Blob exactamente-una-vez, cambio de modo DoH durante consulta activa y transiciones del reproductor con elementos omitidos.

### Estado actualizado de los pendientes prioritarios

- **Alta:** corregir y probar el callback de finalización potencialmente doble en `BrowserViewModel.saveEncodedLocalDownload`; pruebas específicas de `$document/$all`; completar validación de WAV de salida y límites en Karaoke.
- **Media/alta:** límites de lectura/importación y persistencia atómica de reglas de Shield; confirmar los casos de dominio señuelo en cookies y hosts; validar redirecciones antes de realizar solicitudes externas en resolución de enlaces sociales.
- **Media:** mapping de índices/lifecycle del reproductor; semántica de modo DoH; sufijos públicos; límites de descarga binaria y cancelación/cleanup en motores multimedia.
- **División de archivos:** no comenzar divisiones adicionales en esta tanda. Mantenerlas como segunda fase tras priorizar defectos, añadir pruebas de contrato y proponer el lote de cambios. Conservar APIs y comportamiento existente.
- **Porcentaje y líneas:** sigue pendiente el inventario reconciliado que relacione cada archivo grande con rangos efectivamente leídos y líneas únicas. No usar 99 % como cobertura global ni sumar rangos solapados. El porcentaje global queda sin certificar hasta ese recuento.


## Continuación de auditoría — extracción de imágenes sociales y motores yt-dlp (28 de diciembre de 2026)

- **Rama:** `Plexoh-Update-Code`.
- **CI anterior a esta actualización:** ejecución #565, run ID `52334430516`, finalizó `completed / success`. [Ejecución #565](https://github.com/cdg3888/Plexoh-F2/actions/runs/52334430516).
- **Cambios de código:** ninguno; solo se amplía el registro de auditoría. No se ejecutaron builds ni pruebas locales.
- **Archivos revisados en esta tanda:** `SocialImageExtractor.kt` (621 líneas, lectura completa), secciones de `PlexohCookieManager.kt` (incluidas las funciones de dominio raíz, importación, limpieza y análisis de sesiones), `YoutubeDLMediaEngine.kt` (EOF confirmado en 2387 líneas; secciones 1641–2387 y repaso de formato/playlist) y tests disponibles de `YtDlpDownloadPolicy` / `YtDlpBinaryInstaller`.

### Hallazgos nuevos

1. **Alta — posible envío de cookies a host de imagen no confiable.** En `SocialImageExtractor.extractAndDownload`, el `cookieHeader` obtenido de la página de origen se pasa a `downloadBinaryImage` para cada URL extraída. Esta función combina ese valor con las cookies obtenidas para el host de la imagen y construye el encabezado `Cookie` de la solicitud a `imageUrl`. A su vez, `isAcceptableHighResImage` permite URLs porque la cadena completa contiene `.jpg`, `.webp` o `.png`, sin exigir en todos los casos un host CDN autorizado. Una página o HTML manipulado podría introducir una URL de imagen de otro host y provocar que se le envíen cookies de origen. Es un riesgo sustentado por el flujo de datos; todavía no se ha reproducido con un servidor de prueba. **Corrección propuesta:** validar esquema y host de cada destino, aplicar allowlist por plataforma y no reenviar cookies de la página origen a un host distinto; añadir test con servidor de origen y servidor externo que compruebe que el segundo nunca recibe cookies.
2. **Alta — falta de límites explícitos en descargas de imagen.** `fetchText` consume `resp.body?.string()` completo y `downloadBinaryImage` copia el cuerpo entero con `input.copyTo(out)` sin un límite de bytes visible. Una respuesta enorme puede agotar memoria (HTML) o almacenamiento (imagen). Añadir límites por tipo de respuesta, comprobar `Content-Length` cuando exista y cortar el flujo al superar el máximo; probar también respuestas chunked sin longitud declarada. Definir límites compatibles con imágenes de alta resolución legítimas.
3. **Media — clasificación de Facebook por subcadena.** `SocialImageExtractor.isFacebookUrl` usa `contains("facebook.com")`, `contains("fb.watch")` o `contains("fb.com")` sobre la URL completa, en lugar de validar host y límites de etiqueta. Puede clasificar como Facebook una URL externa con esos textos en ruta/consulta o un host señuelo. Sustituir por parseo de host y allowlist con sufijo de dominio delimitado, tras agregar pruebas.
4. **Alta — canonicalización insegura de dominio raíz en cookies.** `PlexohCookieManager.rootCookieDomain` clasifica mediante `clean.endsWith("instagram.com")`, `endsWith("facebook.com")`, `endsWith("youtube.com")`, etc., sin exigir igualdad o punto previo. Hosts como `evilinstagram.com` pueden asignarse a la familia de cookies de Instagram. Otras rutas de código usan comprobaciones con límites de dominio, por lo que la política no es consistente. Cambiar a `host == domain || host.endsWith(".$domain")` y cubrir todos los proveedores con dominios señuelo.
5. **Media — opciones de calidad para video vertical.** En `YtDlpFormatMapper.parseVideoOptions`, la dimensión presentada como `height` se calcula con el mínimo entre ancho y alto. Para un video vertical (por ejemplo, 1080×1920) eso puede mostrar una etiqueta de 1080p en vez de la altura real 1920. No se encontraron tests con nombres específicos para `YtDlpFormatMapper`, `YoutubeDLMediaEngine` o el parser de playlists en el inventario de esta rama. Añadir pruebas de metadatos horizontal/vertical y selección de formatos antes de cambiar la semántica visible.
6. **Media — fallback de miniatura depende del orden de origen.** `YoutubeDLPlaylistParser.extractBestThumbnail` toma primero el campo `thumbnail` y, si no existe, recorre `thumbnails` desde el último elemento al primero, sin comparar dimensiones o calidad. La calidad del resultado depende del orden que entregue la fuente. Validar con fixtures en distintos órdenes y elegir por dimensiones cuando estén disponibles.
7. **Media — ausencia de límites de tamaño al leer cookies.** Se confirma que `importRawCookies` procesa `rawText` completo y `readMasterCookies` usa `file.readText()` sin límite explícito. La lectura acotada existente cubre una ruta de URI, no todas las rutas de importación/archivo maestro. Aplicar límites compartidos antes de parsear, conservando el límite de la prueba existente y el formato Netscape.

### Pruebas pendientes añadidas al inventario

- [ ] SocialImageExtractor: cookies de origen nunca se envían a una CDN/host externo.
- [ ] SocialImageExtractor: respuesta HTML e imagen sobredimensionadas, incluyendo transferencia chunked.
- [ ] SocialImageExtractor: hosts señuelo y URL con `facebook.com` solo en ruta/query.
- [ ] PlexohCookieManager: `evilinstagram.com`, `evilfacebook.com`, `evilyoutube.com` y hosts legítimos/subdominios.
- [ ] YtDlpFormatMapper: dimensiones landscape/portrait, formatos sin ancho/alto y tamaños estimados.
- [ ] YoutubeDLPlaylistParser: miniaturas en orden inverso, sin dimensiones, URL vacía o inválida.
- [ ] PlexohCookieManager: límite de bytes aplicado tanto a importación raw como a archivo maestro.

### Métrica de auditoría

El árbol de `Plexoh-Update-Code` consultado contiene 222 archivos de tipo blob. `YoutubeDLMediaEngine.kt` tiene 2387 líneas y se confirmó su EOF. Esta cifra es solo un inventario del árbol, no una cobertura de auditoría. El porcentaje global permanece **sin certificar** hasta reconciliar archivo por archivo los rangos realmente leídos, los solapamientos y el alcance exacto de la auditoría. No se infiere que el repositorio entero esté auditado por el hecho de haber examinado los archivos principales.


## Continuación de auditoría — normalización social y políticas NewPipe (28 de diciembre de 2026)

- **Rama:** `Plexoh-Update-Code`.
- **CI previa:** ejecución #566, run ID `52336573177`, completada con `success` para el commit `bdb9057c9620d86fee357f382c54f5fedcc0bf09`. No se observó una CI activa antes de esta actualización.
- **Cambios de código:** ninguno. Se actualiza únicamente este registro de auditoría; no se ejecutaron builds ni pruebas locales.
- **Archivos revisados:** `SocialUrlNormalizer.kt`, `SocialUrlNormalizerTest.kt`, `ShortsPaginationPolicyTest.kt`, secciones de `NewPipeMediaEngine.kt` y `PlexohVideoPlayerPanel.kt`. La lectura de `SocialUrlNormalizer.kt` y ambas suites de pruebas recibidas fue completa; la lectura de NewPipe continúa por rangos y no se declara completo el archivo.

### Hallazgos nuevos

1. **Alta — redirecciones seguidas antes de validar cada destino.** `SocialUrlNormalizer.resolveShortShareUrl` crea un OkHttpClient con `followRedirects(true)` y `followSslRedirects(true)`. La validación `isAllowedResolvedSocialUrl` se aplica después de que la solicitud ya siguió la cadena. La prueba `resolveShortShareUrlFollowsRedirectToCanonicalPost` incluye un caso de redirección a `example.com` y comprueba que el resultado final se rechaza, pero no comprueba que el cliente no haya contactado ese destino. Por tanto, el rechazo del resultado no evita la petición intermedia; una URL social manipulada podría inducir solicitudes a hosts externos o destinos locales. **Corrección propuesta:** resolver redirecciones manualmente, validar cada Location antes de seguirla y rechazar hosts no autorizados; probar que un destino no permitido no recibe ninguna solicitud.
2. **Media — posible doble codificación en canonicalización de URLs.** `canonicalizeSocialHost` construye una nueva `URI` usando `uri.rawPath`, `uri.rawQuery` y `uri.rawFragment` en el constructor de componentes que vuelve a escapar componentes. Los escapes existentes como `%2F` o `%20` pueden convertirse en `%252F` o `%2520` al canonicalizar hosts móviles (`m.instagram.com`, `m.youtube.com`, etc.). Las pruebas actuales cubren canonicalización sin una matriz suficiente de componentes percent-encoded. **Corrección propuesta:** preservar el URI raw con una sustitución segura únicamente del host, o reconstruir usando componentes decodificados; agregar pruebas de ida y vuelta para path/query codificados, caracteres Unicode y fragmentos.
3. **Media — validación del esquema y host en `NewPipeMediaEngine.supportsUrl`.** La función usa `lower.contains("youtube.com/")`, `contains("youtu.be/")` y `contains("music.youtube.com/")` sobre la cadena completa. Esto no valida el host y puede producir falsos positivos para URLs externas que incluyan esas cadenas en ruta, consulta o nombre de host. **Corrección propuesta:** parsear la URI, limitar a HTTP(S) y comparar el host exacto o subdominio legítimo con frontera de punto; cubrir dominios señuelo.
4. **Media — cuerpos HTTP completos sin límite explícito en downloader NewPipe.** `OkHttpNewPipeDownloader.execute` consume `resp.body?.string()` y devuelve el texto entero a NewPipe. En el bloque revisado no se observó un límite de bytes, aunque el cliente tiene timeouts. Un timeout no limita el tamaño de una respuesta rápida. **Corrección propuesta:** introducir límite para respuestas de extracción y error explícito ante exceso, sin truncamiento silencioso; validar respuestas con y sin `Content-Length`.
5. **Media — semántica de altura para vídeo vertical.** `NewPipeDownloadPolicy.videoHeight` usa `minOf(width, height)` cuando ambas dimensiones existen. Esto equivale al lado menor, no a la altura de un vídeo vertical, y puede afectar etiquetas, agrupación de variantes y selección según resolución objetivo. El criterio podría ser intencional para una resolución normalizada, por lo que no cambiarlo sin definir el contrato de UI/selección y agregar pruebas horizontales y verticales.

### Verificación de pruebas y límites de la conclusión

- `ShortsPaginationPolicyTest.kt` cubre offsets, páginas sin repetición, límites de página, deduplicación de IDs de YouTube y mezcla entre proveedor primario y fallback. No se observó un defecto evidente en los casos presentes; no se ejecutó la suite.
- `SocialUrlNormalizerTest.kt` cubre normalización, deduplicación, claves canónicas y un redirect controlado. El test del redirect externo verifica el valor devuelto, pero no verifica ausencia de acceso al destino rechazado.
- En el árbol consultado no se encontró una suite con nombre específico para `NewPipeMediaEngine` ni para `PlexohVideoPlayerPanel`; esto no descarta cobertura indirecta.
- Se confirma el hallazgo previo del reproductor: el observador de ciclo de vida llama a `exoPlayer.play()` en `ON_RESUME` fuera de PiP; verificar con prueba que una pausa manual no se pierda al volver a primer plano.

### Métrica

El árbol recursivo consultado contiene 222 blobs. Esta tanda no permite certificar cobertura global: el porcentaje y las líneas únicas auditadas siguen **sin certificar** hasta reconciliar archivos, rangos recibidos y solapamientos. No se modificó código ni se ejecutó una compilación local.


### Continuación de auditoría — WebView: descarga Blob, red estricta y scripts de medios (28 de diciembre de 2026)

**Alcance inspeccionado:** `app/src/main/java/com/cdgapp/plexoh/ui/screens/browser/PlexohWebView.kt` (líneas 3200–4360, además de segmentos de scripts cercanos), `app/src/main/AndroidManifest.xml`, `RealStreamSnifferEngine.kt` y pruebas `WebViewBridgeSecurityPolicyTest.kt` / `WebViewRequestContextPolicyTest.kt`. Revisión estática; no se ejecutaron pruebas ni compilaciones locales.

#### Hallazgos nuevos de esta tanda

1. **Media — límite Blob aplicado después de cargar el cuerpo completo.** `buildBlobFetchScript` hace `fetch(targetUrl)`, convierte la respuesta completa a `Blob` con `resp.blob()` y solo después comprueba `blob.size > 24000000`. El límite impide continuar el traspaso, pero no impide que una respuesta excesiva se haya descargado y almacenado previamente en memoria. En dispositivos con memoria limitada puede causar presión de memoria/OOM. Propuesta: limitar el flujo mientras se consume, abortar al exceder el máximo y probar respuestas sin `Content-Length` fiable; mantener el límite funcional de 24 MB salvo decisión explícita.

2. **Media — respuesta sintética posiblemente inválida al bloquear fetch.** En `buildAntiPopupScript`, `shouldBlockStrictFetchOrXhr` retorna `new Response('', { status: 204, statusText: 'No Content' })`. La API Fetch prohíbe un cuerpo no nulo para estado 204, por lo que el constructor puede lanzar `TypeError` en vez de entregar la respuesta sintética esperada. Propuesta: usar un cuerpo nulo para 204 o elegir un estado compatible con cuerpo, y añadir una prueba que evalúe la rama bloqueada en WebView/entorno JS.

3. **Media — cobertura de políticas de red estricta incompleta en pruebas visibles.** Las suites localizadas verifican origen del puente y contexto de petición, pero no se identificó en los archivos inspeccionados una prueba dedicada a `shouldBlockStrictFetchOrXhr` ni a la respuesta sintética. Esto es una brecha de pruebas observada, no prueba de ausencia de otras coberturas indirectas.

4. **Media — `usesCleartextTraffic=true` global.** El manifiesto principal permite tráfico HTTP sin cifrar para la aplicación entera. Puede ser requisito para compatibilidad con streams, servidores LAN/DLNA u orígenes heredados; no cambiar globalmente sin inventariar dependencias y probar las funciones que usan HTTP. Evaluar política de seguridad de red más específica y excepciones justificadas.

5. **Pendiente de seguimiento — cabeceras de autenticación del Sniffer.** `PlexohWebView.kt` recupera cookies de la URL de petición y las incorpora al contexto de solicitud; `RealStreamSnifferEngine.kt` representa flujos detectados y cabeceras asociadas. La inspección de esta tanda no demuestra exposición a un host no autorizado ni persistencia insegura. Hace falta seguir el flujo de datos hasta almacenamiento, logs, exportación y reproducción para determinar alcance y posibles mitigaciones sin romper medios autenticados.

#### Verificaciones positivas y límites

- `WebViewBridgeSecurityPolicyTest.kt` incluye casos de esquema, host, puerto, origen coincidente y permisos diferenciados para iframes; `WebViewRequestContextPolicyTest.kt` prioriza el Referer válido y rechaza contextos no web. No se ejecutaron.
- `buildSocialPostObserverScript` valida hostname mediante igualdad o sufijo con punto para YouTube, Instagram, Facebook y TikTok; en este segmento no se observó el error de subcadena de host completo.
- `buildBlobFetchScript` ya valida el tamaño final, trocea cargas grandes y trata errores de transferencia. El defecto identificado es específicamente que el límite de tamaño llega después de materializar el Blob.
- Los observadores DOM usan límites para ciertos lotes (p. ej., hasta 30 publicaciones, 60 imágenes y 10 URLs JSON-LD por escaneo). No se concluye fuga de memoria solo por el uso de `MutationObserver`; requiere medir ciclo de vida/navegaciones.
- No se modificó código ni se ejecutaron compilaciones locales.

#### Métrica

El árbol consultado sigue conteniendo 222 blobs. El porcentaje global y las líneas únicas auditadas permanecen **sin certificar**, porque no existe aún una reconciliación completa por archivo/rango y solapamientos. Este registro es una tanda de revisión, no certifica cobertura integral.


### Tanda de auditoría — Sniffer, respaldo y proxy de reproducción (28-12-2026)

#### Hallazgos confirmados / seguimiento

1. **Alta — cabeceras sensibles persistidas y exportadas en «Ver Después».** Se completó el rastreo del flujo: `RealStreamSnifferEngine.recordSocialPost()` asigna `headers` directamente a `DetectedStream`; `SnifferViewModel.savePendingToWatchLater()` codifica el mapa mediante `HeaderJsonCodec.encode()`; `WatchLaterEntity.headersJson` persiste el valor en Room; `PlexohBackupManager.exportBackupJson()` incluye `headersJson` en cada elemento `watchLater`; la importación lo vuelve a guardar. El codec solo omite claves/valores en blanco y no redacta Cookie, Authorization ni alias de tokens. Esto demuestra exposición potencial dentro del archivo de respaldo generado por el usuario, no una transmisión automática a terceros. Revisar también el origen de las cabeceras en todas las rutas de captura, sin eliminar las necesarias para reproducir streams autenticados.
2. **Media — sanitización inconsistente de cabeceras al capturar publicaciones sociales.** `inspectNetworkRequest` y `recordPassiveMedia` llaman a `sanitizeInternalHeaders`, que actualmente solo elimina `INTERNAL_SOURCE_HEADER`; `recordSocialPost` no llama a esa función. Confirmado para la cabecera interna y como inconsistencia de flujo. No ampliar el alcance a credenciales sin revisar quién invoca `recordSocialPost` y qué mapa le entrega.
3. **Media — exportación TXT/M3U8 de Sniffer omite cabeceras.** `SnifferViewModel.exportSelectedToUri()` escribe URL/título, pero no `headersJson`. Esto evita exportar esas cabeceras por esta ruta específica, aunque puede hacer que ciertos streams autenticados no sean reproducibles desde los archivos exportados. No cambiar sin definir el formato/compatibilidad esperados.
4. **Seguimiento de protección — respaldo Android automático.** `AndroidManifest.xml` declara `fullBackupContent="@xml/backup_rules"` y `dataExtractionRules="@xml/data_extraction_rules"`. `backup_rules.xml` excluye explícitamente bases de datos y otros dominios. Es una mitigación positiva para la ruta de respaldo clásico; falta verificar el contenido completo de `data_extraction_rules.xml` y la política aplicable a Android moderno. La exportación manual de `PlexohBackupManager` es independiente de estas exclusiones.
5. **Verificación positiva — proxy de reproducción.** `LocalStreamHeaderProxy.executeWithSafeRedirects()` desactiva redirecciones automáticas y elimina cabeceras de credenciales al cambiar de origen; el proxy LAN combina cabeceras y filtra credenciales después de combinar las fuentes cuando el destino no coincide con el origen de confianza. El proxy limita líneas/cabeceras entrantes y el tamaño de manifiestos HLS a 2 MiB. No se encontró evidencia en estos tramos de que las credenciales se reenvíen intencionalmente entre orígenes.
6. **Pendiente — política de credenciales en base de datos y respaldo manual.** Room usa `plexoh.db` y el constructor mostrado no configura cifrado explícito. Esto no demuestra por sí solo exposición explotable: la protección real depende también del sandbox Android, el estado del dispositivo y los destinos de exportación elegidos por el usuario. Definir una política de redacción/retención de cabeceras y verificar rutas de eliminación antes de proponer cambios.
7. **Pendiente — dimensión vertical.** Se confirma en `RealStreamSnifferEngine.kt` el uso de `minOf(width, height)` para producir `effectiveHeight`; en imágenes también se utiliza la dimensión menor para filtros de tamaño. Para vídeo vertical, usar el lado corto como “altura” puede representar incorrectamente la resolución. Definir si la UI quiere altura codificada real, lado largo o clase de resolución antes de corregir.

#### Estado de CI y proceso

- La ejecución #568 (`52342984581`) terminó correctamente; las ejecuciones #567–#564 también aparecen como completadas con éxito al momento de esta revisión.
- No se modificó código funcional ni se ejecutaron builds locales.
- Esta actualización documenta hallazgos de auditoría solamente. El porcentaje global y las líneas únicas auditadas siguen sin certificar hasta reconciliar la cobertura por archivo y rango.


### Auditoría complementaria — reglas de respaldo y eliminación de Ver Después (2026-12-28)

- **Verificación positiva confirmada — respaldo automático Android excluye datos privados locales.** Se leyeron completos `app/src/main/res/xml/backup_rules.xml` y `app/src/main/res/xml/data_extraction_rules.xml`. Ambos excluyen `root`, `file`, `database`, `sharedpref`, `external` y los dominios equivalentes `device_*`; el segundo aplica las exclusiones tanto a `cloud-backup` como a `device-transfer`. Esto mitiga la copia automática de la base Room por estas reglas. No mitiga la exportación manual JSON de `PlexohBackupManager`, que incluye `watchLater[].headersJson`.
- **Confirmación de eliminación por registro — sin operación de borrado masivo en WatchLaterDao.** `WatchLaterDao` solo declara `deleteById(id)` para `watch_later_items`; al borrar una fila, sus `headersJson` desaparecen junto con ella. No hay método `clearAll` en este DAO, por lo que no se debe asumir que la pantalla ofrece una limpieza completa. Queda pendiente rastrear todos los consumidores/UI y verificar el comportamiento de eliminación en la interfaz.
- **Flujo de captura social verificado.** `recordYouTubeShortVisit()` delega directamente a `recordSocialPost()`; este último construye `DetectedStream` asignando el mapa recibido a `headers` sin llamar a `sanitizeInternalHeaders()`. La llamada confirma la ruta para Shorts, pero el origen y el contenido real de ese mapa requieren rastrear los callers antes de clasificar exposición efectiva de credenciales.
- **Importación de respaldo conserva cabeceras.** `importBackupJson()` toma `headersJson` del objeto importado y lo vuelve a insertar en Room sin redacción en este punto. El validador general de tamaño/estructura no equivale a una política de secretos; cualquier mitigación debe preservar las cabeceras que sean necesarias para streams autenticados.
- **Estado de CI:** ejecución #569, run `52347141857`, commit `fa7401e899b47a48d073c488570256b0c58154c6`, terminó con `success`. Esta tanda es documentación de auditoría; no se modificó código funcional ni se ejecutaron builds locales.


### Auditoría complementaria — cabeceras en cola musical de Ver Después (2026-12-28)

- **Hallazgo confirmado — pérdida de cabeceras al convertir Ver Después en cola musical.** En `LibraryViewModel.playWatchLaterMusicQueue()`, cada `WatchLaterItem` se transforma en `MediaMetadata` copiando URL, título, playlist/plataforma y duración, pero no `item.headers`. `MediaMetadata.playbackHeaders` tiene valor predeterminado `emptyMap()`. En `MusicPlaybackController.playAt()`, el proxy de cabeceras solo se registra cuando `track.playbackHeaders` no está vacío (y la URL HTTP no es de `googlevideo.com`). Por ello, un stream de Ver Después que requiera cabeceras personalizadas puede perderlas en reproducción musical. El riesgo está confirmado por el flujo estático; el fallo en reproducción real aún requiere una prueba de runtime con un recurso que exija cabeceras.
- **Cobertura de pruebas insuficiente para este caso.** `LibraryViewModelTest.watchLaterItemCanBeDownloadedQueuedAndDeleted()` verifica descarga y navegación al hub, pero no comprueba que la cola musical conserve las cabeceras. Recomendación de cambio mínimo, tras revisión: pasar `playbackHeaders = item.headers` al construir `MediaMetadata` y añadir una prueba que verifique el comportamiento de cola/reproducción con cabeceras, cuidando no registrar secretos en logs.
- **Alcance y excepciones.** Las pistas de YouTube Music insertadas desde `HomeViewModel` pueden tener `headersJson=null`; no debe suponerse que todas las entradas necesitan cabeceras. El cambio propuesto conserva las cabeceras existentes solo para los elementos que ya las tienen.
- **CI:** la ejecución #570 (`52358149773`) terminó con `success` en la rama `Plexoh-Update-Code`. No se ejecutaron builds locales ni se modificó código funcional en esta revisión.

### Auditoría complementaria — importación de respaldo y coherencia de allowlist (2026-12-28)

- **Hallazgo confirmado — la lista de permitidos se exporta en dos secciones y se procesa dos veces al importar.** `PlexohBackupManager.exportBackupJson()` escribe `shieldAllowlist` desde `ShieldAllowlistDao` y también incorpora `shield` usando `RealShieldFilterProvider.exportShieldBackupJson()`, que vuelve a escribir la allowlist en `shield.allowlist`. En la importación se procesa primero `shield.allowlist` mediante `importShieldBackupJson()` y después `shieldAllowlist` mediante llamadas individuales a `addToAllowlist()`. La persistencia parece idempotente por host normalizado/clave, pero el contador `importedCount` puede contar los mismos hosts dos veces y el trabajo se duplica. No se ha demostrado corrupción de datos. Propuesta: conservar compatibilidad con ambos formatos históricos, deduplicar hosts entre secciones para el procesamiento y el conteo, y añadir prueba de regresión antes de tocar código funcional.
- **Riesgo de restauración parcial, confirmado por estructura del flujo; impacto en fallo aún no reproducido.** `importBackupJson()` valida el JSON antes de empezar, pero luego modifica preferencias, configuración/allowlist del Shield y varias tablas Room secuencialmente. No hay una transacción global que abarque todos esos subsistemas; si una operación posterior falla, `runCatching` devuelve error pero los cambios anteriores pueden permanecer. Dentro de `importShieldBackupJson()`, además, algunas secciones se aplican secuencialmente y la importación de reglas personalizadas captura su excepción localmente. No afirmar que ocurre en ejecución sin una prueba de inyección de fallos. Investigar una estrategia mínima de staging/rollback o aclarar en UI que la restauración puede ser parcial.
- **Límite de exportación aplicado tarde.** El exportador construye el árbol JSON completo y lo serializa a un `ByteArray` antes de comprobar el máximo de 10 MiB. La importación sí limita la lectura antes de materializar todo el contenido. El límite evita escribir respaldos incompatibles, pero no evita el pico de memoria durante la exportación; riesgo de recursos, no explotación demostrada.
- **Métrica de esta tanda:** inspeccionados los tramos relevantes de `PlexohBackupManager.kt` y `RealShieldFilterProvider.kt`, aproximadamente 520 líneas únicas de los rangos revisados. El inventario del árbol de la rama consultada contiene 222 blobs, 211 archivos de tipos relevantes y 178 archivos Kotlin/Java. El porcentaje global de auditoría y el total de líneas únicas acumuladas siguen sin certificarse hasta reconciliar todos los archivos y rangos con el historial del maestro.
- **CI previa:** la ejecución #571 (`52360578615`) terminó con `success` antes de esta actualización documental. No se modificó código funcional ni se ejecutaron builds locales.


### Continuación de auditoría — Shield: límites de entrada y persistencia (28-12-2026)

- Revalidada la ruta `loadRulesFromFile()`: tanto la lectura de archivos como la de URI `content://` usa `readText()` sin límite explícito en esa ruta. Riesgo estático de consumo elevado de memoria ante una entrada grande; no se ha reproducido.
- Revalidada `readStreamBounded()`: deja de leer al alcanzar `maxBytes`, pero no comprueba si existe al menos un byte adicional. Puede aceptar como completa una lista truncada si el prefijo sigue generando reglas válidas. Este punto complementa el hallazgo existente de truncamiento; no debe contabilizarse como hallazgo independiente duplicado.
- Revalidada `applyAndPersistRules()`: analiza el contenido, luego escribe con `activeRulesFile.writeText(content)` y solo después sustituye `compiledRules` y actualiza estadísticas/preferencias. La escritura no es atómica; un fallo durante la escritura podría dejar el archivo persistido parcial sin completar la actualización en memoria. No reproducido.
- Cobertura revisada en `RealShieldFilterProviderTest.kt` (líneas 1–240 devueltas por GitHub): hay pruebas de carga desde archivo/URL y listas inválidas, pero en el fragmento revisado no aparecen pruebas específicas de entrada por encima del límite, detección de exceso de bytes ni fallo de escritura a mitad de operación. No se afirma que no existan en otros archivos.
- Estado: auditoría estática; no se ejecutaron tests ni builds locales. Corrección mínima propuesta para una fase posterior: lectura acotada de archivos locales/URI, rechazo explícito al exceder el máximo y escritura mediante archivo temporal más reemplazo atómico cuando el sistema de archivos lo permita, con pruebas de regresión antes de modificar código funcional.


### Continuación de auditoría — WebView, puente JavaScript y observadores multimedia (28-12-2026)

#### Alcance revisado

- Revisados de forma progresiva los tramos de `app/src/main/java/com/cdgapp/plexoh/ui/screens/browser/PlexohWebView.kt`, desde el inicio hasta los helpers finales (tramos consultados hasta la zona de la línea 4.360; el contenido se obtuvo por rangos, no se declara cobertura completa de cada línea ni pruebas ejecutadas).
- Revisadas las pruebas `WebViewBridgeSecurityPolicyTest.kt` y `WebViewRequestContextPolicyTest.kt`.
- Se revisaron políticas de origen del puente, permisos de métodos desde iframes y popups, estado de página, captura de cabeceras, procesamiento de descargas Blob, interceptación de solicitudes, decisiones de redirección, limpieza de WebView temporal, y scripts JS de Shield/Sniffer/observación de medios.
- No se ejecutaron tests ni builds locales. No se modificó código funcional.

#### Verificaciones positivas

1. El puente principal usa `WebViewCompat.addWebMessageListener` con orígenes web HTTP/HTTPS y vuelve a comprobar el origen normalizado contra el documento que llama. La política compara esquema, host y puerto efectivo; rechaza orígenes opacos, URL con credenciales y métodos privilegiados desde iframes no principales.
2. La política de popup restringe los métodos del puente y evita que una ventana temporal altere directamente el estado de navegación de la pestaña principal. Las transferencias Blob tienen un máximo de ventanas temporales pendientes y una limpieza temporizada.
3. La lectura de URL de descarga rechaza esquemas distintos de HTTP/HTTPS/Blob/Data antes de derivar el flujo correspondiente. Los nombres de archivo se limpian de separadores y caracteres de ruta.
4. El estado de directorios de segmentos inspeccionados tiene límite de 64 entradas y sincroniza el acceso.
5. Los observadores JS de medios acotan sus conjuntos de deduplicación y los lotes de inspección de elementos multimedia. Los observadores DOM no se clasifican como fuga demostrada sin evidencia de retención o acumulación entre navegaciones.

#### Hallazgos / riesgos que deben mantenerse diferenciados

1. **Riesgo de memoria ya documentado — Blob materializado antes de comprobar su tamaño.** `buildBlobFetchScript()` ejecuta `fetch(...).then(resp => resp.blob())` y solo después comprueba `blob.size > 24.000.000`. Por tanto, el límite evita continuar el procesamiento de un Blob demasiado grande, pero no evita que el cuerpo completo se materialice primero en memoria. Reconfirmación del hallazgo histórico; no contarlo como nuevo. La solución debe investigar lectura/transferencia con límite efectivo y preservar compatibilidad de descargas.
2. **Riesgo de memoria asociado — múltiples representaciones de Blob.** El flujo convierte Blob a Data URL/base64 y después transfiere/copia cadenas entre JavaScript, puente nativo y callback de guardado. Los presupuestos de caracteres no equivalen directamente al pico de memoria real: las cadenas, buffers y representaciones intermedias pueden coexistir. Riesgo estático; no se midió memoria en ejecución.
3. **Hallazgo de baja severidad — detección de URL de Shorts por subcadena.** `isYouTubeShortUrl(url)` comprueba si la URL completa contiene `youtube.com/shorts/`, en vez de analizar esquema y hostname. Una URL de otro host que incluya esa cadena en la ruta o query puede recibir la variante de User-Agent destinada a Shorts. Impacto esperado limitado al User-Agent; requiere prueba de regresión antes de corregir. No se debe convertir en una restricción que rompa enlaces legítimos.
4. **Riesgo de compatibilidad ya documentado — respuesta HTTP 204 con cuerpo vacío.** En el script anti-popup/Strict Network se usa `new Response('', { status: 204, statusText: 'No Content' })`. Las implementaciones Fetch que prohíben cuerpos para estados 204 pueden lanzar `TypeError`; ya figuraba en los hallazgos previos y no debe duplicarse. Confirmar con prueba JS o entorno compatible antes de modificarlo.
5. **Privacidad a verificar — callback de error HTTP de página principal.** `onReceivedHttpError()` entrega la URL completa de la solicitud principal a `onHttpErrorReceived`. Las query strings pueden contener identificadores o tokens. No se confirma exposición sin revisar los consumidores del callback; rastrear sus usos antes de concluir impacto o proponer redacción.
6. **Observadores y estado por documento.** Los scripts de observación se protegen con flags por documento y limitan algunas colecciones; aun así, las funciones se concentran en un único archivo y mezclan puente, gestión de WebView, redirecciones, Shield, descarga Blob, detección de medios y scripts JS extensos. Esto refuerza que `PlexohWebView.kt` es un candidato prioritario para planificación de división por responsabilidades, no autoriza una extracción automática sin mapear dependencias y pruebas.

#### Pruebas existentes examinadas

- `WebViewBridgeSecurityPolicyTest.kt` cubre reglas de origen, esquema/host/puerto, iframes, política de cookies por sitio, métodos de popup, origen de documento popup y protección básica del puente JS.
- `WebViewRequestContextPolicyTest.kt` cubre prioridad del Referer válido, fallback al WebView propietario y rechazo de contextos no web.
- En los archivos de prueba revisados no se observó cobertura específica para presión de memoria Blob antes del límite, nombre de host de Shorts falso positivo, retención de query strings en errores HTTP ni ciclo de vida prolongado de los observadores. Esto describe únicamente los tests consultados; no certifica ausencia en todo el repositorio.

#### Inventario preliminar para división de código

El árbol actual de la rama contiene 222 blobs (sin truncamiento de la respuesta de árbol). Los archivos con mayor tamaño en bytes incluyen `PlexohWebView.kt`, `ShortsScreen.kt`, `NewPipeMediaEngine.kt`, `YoutubeDLMediaEngine.kt`, `ShortsViewModel.kt`, `BrowserScreen.kt`, `SettingsScreen.kt`, `MusicHubSheet.kt`, `HomeScreen.kt` y `RealStreamSnifferEngine.kt`. El tamaño en bytes no se debe presentar como número de líneas; falta medir líneas reales de cada candidato.

Prioridad preliminar de análisis:
- `PlexohWebView.kt`: puente y estado de página; controlador/ciclo de vida WebView; política de interceptación y redirecciones; descarga Blob; generadores de scripts Shield/Sniffer; observadores multimedia/sociales. Separar solo después de identificar funciones compartidas y visibilidad.
- `ShortsScreen.kt` y `ShortsViewModel.kt`: revisar UI, navegación, estado y lógica de captura por responsabilidades.
- `NewPipeMediaEngine.kt` y `YoutubeDLMediaEngine.kt`: separar coordinación, resolución de formatos, parsing/progreso y ejecución/diagnósticos únicamente si el código real confirma cohesión suficiente.
- `RealStreamSnifferEngine.kt`: revisar límites entre captura de solicitudes, normalización/cabeceras, deduplicación y persistencia.

Esta es una lista inicial basada en el árbol y la inspección parcial, no un inventario definitivo de archivos de 4.000 líneas. El siguiente paso es medir líneas reales y auditar cada candidato antes de proponer cambios.

#### Estado de GitHub Actions

- La ejecución #573 (`52371555867`), commit `41ef08e7338e06c2e133dab9f230fc7f0ce6e5da`, terminó con `success`.
- En la consulta posterior, las últimas cinco ejecuciones visibles (#569–#573) estaban completadas con éxito y no aparecía ninguna en `queued` o `in_progress`.
- Esta entrada es documentación de auditoría. No se ejecutaron pruebas ni builds locales.
- El porcentaje global y las líneas únicas auditadas acumuladas continúan **sin certificar** hasta reconciliar inventario, rangos y solapamientos.


### Continuación de auditoría — YouTube Hub / Shorts: pantalla, ViewModel y paginación (28-12-2026)

#### Alcance consultado

- `app/src/main/java/com/cdgapp/plexoh/ui/screens/shorts/ShortsScreen.kt`: revisados varios rangos desde el inicio hasta aproximadamente la línea 760; quedan tramos posteriores por examinar. No declarar el archivo completamente auditado.
- `app/src/main/java/com/cdgapp/plexoh/ui/screens/shorts/ShortsViewModel.kt`: revisados rangos iniciales y tramos hasta aproximadamente la línea 2.160, incluyendo estado, cargas de categoría/búsqueda/canales, paginación, resolución de streams, precarga, selección de audio y calidad, reproducción, historial, descargas y guardados. No declarar el archivo completamente auditado.
- `app/src/test/java/com/cdgapp/plexoh/data/engines/newpipe/ShortsPaginationPolicyTest.kt`: revisado el contenido completo visible.
- No se ejecutaron pruebas ni builds locales; no se modificó código funcional.

#### Verificaciones positivas

1. La carga de búsqueda/categoría/canal utiliza generaciones para ignorar resultados obsoletos y cancela trabajos previos.
2. La paginación valida el token, estado de carga y generación; los resultados se deduplican mediante `ShortsPaginationPolicy.uniqueByVideo`, conservando la aparición previa.
3. `ShortsPaginationPolicyTest` incluye pruebas de offsets, tamaños negativos, páginas fuera de rango, ausencia de siguiente página, deduplicación entre URLs equivalentes de YouTube, duplicados en límites de página y combinación de proveedores.
4. Se limita la cantidad de algunas estructuras de estado y claves de precarga; las resoluciones fuera de ventana se cancelan, con URLs protegidas para reproducción/selección activa.
5. El listener del ciclo de vida de la pantalla se elimina en `onDispose`; el listener de ExoPlayer también se elimina en `onDispose`.

#### Hallazgos que requieren seguimiento

1. **Posible error de feedback al borrar un elemento guardado.** `deleteSavedYouTubeItem(id)` ejecuta `runCatching { watchLaterDao.deleteById(id) }` e informa “Elemento eliminado de Guardados” incluso si la operación falla. Hallazgo estático confirmado en el fragmento revisado; impacto: interfaz puede afirmar éxito sin que se haya eliminado. Revisar el contrato de DAO y añadir prueba de éxito/fallo antes de corregir.
2. **Posible cancelación de coroutine absorbida.** `toggleFollowChannel()` captura `Exception` sin un caso previo para `CancellationException`. Si la coroutine se cancela durante el trabajo, la cancelación podría convertirse en un mensaje de error en lugar de propagarse. Hallazgo estático; confirmar el comportamiento real y alinear con otros métodos del ViewModel que sí vuelven a lanzar cancelación.
3. **Feedback de limpieza de historial no verifica el resultado.** `clearWatchHistory()` usa `runCatching { youtubeHistoryDao.clearHistory() }` y notifica “Historial de YouTube Hub limpiado” independientemente de fallo. Mismo patrón que el hallazgo de borrado, pero operación distinta; comprobar manejo de errores y pruebas.
4. **Guardado en playlist sin manejo explícito de error visible.** `saveToPlaylist()` llama a `watchLaterDao.upsert` dentro de coroutine y solo actualiza feedback después; una excepción puede terminar el trabajo sin notificación clara. Riesgo estático; verificar si el DAO/dispatcher o capas superiores ya gestionan el error.
5. **Riesgo de mantenibilidad y división.** `ShortsScreen.kt` combina estado Compose, ciclo de vida/PiP, navegación, drawer, UI de listas, reproductor, descargas, detalles y diálogos. `ShortsViewModel.kt` combina carga/paginación, resolución/precarga, reproducción/audio, historial, ajustes, comentarios, guardados y descargas. Son candidatos claros a un plan de extracción por responsabilidades, pero no se deben dividir sin completar el mapeo del resto del archivo, referencias cruzadas y pruebas.

#### Pruebas pendientes recomendadas

- DAO de guardados: eliminación exitosa y fallo de eliminación; comprobar el mensaje mostrado.
- DAO de historial: limpieza exitosa y fallo; no mostrar éxito ante error.
- Seguir/dejar de seguir canal: cancelación de coroutine y error real del repositorio de ajustes.
- Guardar en playlist: fallo de `upsert` y feedback apropiado.
- ViewModel: resultados de carga obsoletos, cambio rápido de pestaña/categoría, cancelación de resolución y paginación repetida.
- No asumir que las pruebas propuestas están ausentes del repositorio completo; solo se inspeccionó directamente `ShortsPaginationPolicyTest.kt` en este bloque.

#### Inventario de división — Shorts

- `ShortsScreen.kt` (202 KB según árbol): medir líneas reales y revisar todo el archivo. Candidatos conceptuales: barras/drawer, feed de Shorts, reproductor de vídeo, listas de vídeos, diálogos/hojas de detalle y helpers de presentación.
- `ShortsViewModel.kt` (96 KB según árbol): medir líneas reales y revisar todo el archivo. Candidatos conceptuales: coordinador de feed/paginación, gestor de resolución y precarga, selección/reproducción de audio/vídeo, acciones de guardados/historial/descargas y ajustes. Antes de extraer, comprobar si parte de la lógica ya existe en `YouTubeHubPlaybackManager`, `NewPipeMediaEngine` u otros componentes.
- La lista de candidatos se basa en el árbol y el contenido inspeccionado; el tamaño en bytes no equivale a líneas y no certifica que estos archivos superen 4.000 líneas.

#### CI

- Antes de esta actualización, la ejecución #574 (`52378316367`) para el registro WebView había terminado con éxito.
- No se ejecutaron pruebas locales ni builds. La auditoría es estática y parcial.
- Porcentaje global y total de líneas únicas auditadas siguen sin certificarse hasta reconciliar todos los archivos y rangos.


---

# Auditoría continuada — recuperación de yt-dlp, procesamiento FFmpeg y controles de Shorts (28 de diciembre de 2026)

- **Base inspeccionada:** rama `Plexoh-Update-Code`; código fuente leído desde GitHub. CI #575 terminó **SUCCESS** (commit `42b56efd0cfff01e6e9a027bcfc1a3efe2508150`) y las diez ejecuciones más recientes consultadas están completadas; no había ejecución activa antes de esta actualización.
- **Alcance:** auditoría estática; no se cambió código funcional, no se ejecutaron pruebas locales, builds ni Release. Los hallazgos requieren pruebas de regresión antes de corregirse.

## Hallazgos nuevos o reconfirmados

1. **Alta — recuperación de binario yt-dlp sin validar la copia de seguridad.** En `app/src/main/java/com/cdgapp/plexoh/data/engines/ytdlp/YtDlpBinaryInstaller.kt`, `recoverInterruptedInstall()` tiene una rama `!target.exists() && backup.exists()` que renombra la copia de seguridad al destino y marca ejecutable sin llamar antes a `isValidBinary(backup)`. La rama alternativa valida el backup, pero esta no. Si el backup está truncado o corrupto y falta el destino, se puede restaurar un binario inválido y retrasar la detección hasta la ejecución. **Cobertura:** `YtDlpBinaryInstallerTest.kt` prueba recuperación de backup válido con destino ausente y backup válido con destino inválido; no se observó caso para backup inválido con destino ausente. Propuesta: validar el backup antes de restaurarlo y definir un error explícito que preserve los archivos recuperables; agregar pruebas para backup truncado/cabecera inválida y verificar que no se declare recuperación exitosa.
2. **Alta — salida de FFmpeg acumulada sin límite y proceso sin limpieza garantizada por cancelación.** En `YoutubeDLMediaEngine.executeCommand()` (aprox. líneas 1475–1515), cada línea del proceso se añade a un `StringBuilder` sin límite; la cadena completa se materializa después. Una operación larga o muy verbosa puede consumir memoria de forma creciente. El proceso se inicia dentro de `runCatching`, pero no hay `finally` visible que destruya el proceso si la coroutine se cancela o la lectura falla. El bloque `runCatching` también puede convertir `CancellationException` en `Result.failure` en vez de propagar la cancelación. Propuesta: salida acotada, terminación/cierre del proceso en `finally`, espera limitada y propagación explícita de cancelación; conservar suficientes últimas líneas para diagnóstico. Confirmar con pruebas de cancelación y salida extensa antes de modificar.
3. **Media — coste de escaneo del directorio en progreso de descarga.** El lector de progreso recorre recursivamente `downloadDirectory.walkTopDown()`, filtra archivos y suma tamaños en un ciclo periódico (aprox. cada segundo). En descargas HLS con muchos segmentos puede repetir trabajo proporcional al número de archivos y competir con la descarga. Medir/validar primero; considerar intervalo adaptativo o limitar el recorrido sin degradar ETA/progreso.
4. **Media — restauración de binario y permisos.** En recuperación, el permiso ejecutable se aplica después del renombrado; si `setExecutable` falla, el destino ya ha cambiado. La rutina debe dejar el estado de recuperación explícito y comprobable, y las pruebas deben cubrir fallo de permisos/renombrado cuando el entorno de test permita simularlo.
5. **Media/baja — interacción de búsqueda y cancelación.** `search()` usa `extractMetadata(...).map { listOf(it) }.recover { emptyList() }`; el flujo de `extractMetadata` repropaga explícitamente `CancellationException` en los reintentos examinados, así que no se registra como defecto confirmado en este punto. Mantenerlo como verificación positiva, no como hallazgo de cancelación.
6. **Media — controles de búsqueda temporal en Shorts.** Se inspeccionaron las secciones finales de `ShortsScreen.kt` (líneas 3561–4005) y controles de calidad/audio (2960–3200). Los sliders de búsqueda de vídeo actualizan posición local durante el arrastre y hacen `seekTo` al terminar; el control de progreso de página llama a `onSeekTo` en cada cambio de valor, lo que puede emitir muchas búsquedas durante un arrastre. Es candidato a mejora de fluidez, no defecto funcional demostrado. Las barras de segmentos SponsorBlock deben probarse con rangos vacíos, invertidos, fuera de duración y cerca del final para asegurar que el dibujo no se sale del ancho.
7. **Positivo — ejecución de metadatos yt-dlp.** La salida estándar y de error se conserva mediante buffers acotados; la cancelación registrada destruye el proceso y el waiter hace limpieza final de lectores/estado. En la extracción de metadatos se repropaga la cancelación en los reintentos examinados. Esto contrasta con la ruta separada de procesamiento FFmpeg y no debe generalizarse a ella.

## Alcance y estado de lectura

- `YtDlpBinaryInstaller.kt`: archivo completo leído.
- `YtDlpBinaryInstallerTest.kt`: archivo completo leído; cuatro pruebas visibles, ninguna cubre backup inválido con destino ausente.
- `YoutubeDLMediaEngine.kt`: revisados los bloques de extracción de metadatos/cancelación (aprox. 250–510) y ejecución de FFmpeg (aprox. 1475–1550), además de bloques de descarga previamente auditados. No se considera una lectura secuencial completa de todo el archivo.
- `ShortsScreen.kt`: revisados los bloques 2960–3200 y 3561–4005; no se declara cerrada toda la auditoría de la pantalla.
- No se certifica porcentaje global ni líneas únicas nuevas. Mantener el porcentaje provisional existente hasta reconciliar inventario y lecturas completas.

## Próximo tramo

1. Completar auditoría secuencial de `ShortsScreen.kt` y comprobar interacciones entre pausa manual, PiP y ciclo de vida.
2. Revisar el resto de `YoutubeDLMediaEngine.kt`, especialmente todos los caminos de terminación de procesos y temporales, y localizar pruebas de procesamiento.
3. Trazar cómo se usan `VideoFormat.height` y `resolutionLabel` para confirmar si la resolución basada en el lado corto en vídeos verticales es una convención deliberada.
4. Antes de cualquier corrección, presentar un lote pequeño con archivos y pruebas concretas; no hacer refactor amplio ni cambiar la extracción instrumental Karaoke a FFmpeg.

## Auditoría adicional — actualización de cabeceras en streams detectados (2026-12-28)

- **Prioridad media — posible persistencia de cabeceras antiguas en RealStreamSnifferEngine.inspectNetworkRequest().** En app/src/main/java/com/cdgapp/plexoh/data/sniffer/RealStreamSnifferEngine.kt, en la rama que fusiona una detección nueva con un stream existente (aprox. líneas 225–235), la expresión `cleanHeaders + existing.headers` hace que los valores de `existing.headers` prevalezcan cuando una clave aparece en ambos mapas (Kotlin Map.plus prioriza el mapa de la derecha). Si el sitio renueva un valor como Referer o una cabecera de sesión para la misma URL normalizada, se puede conservar el valor viejo. Esto puede provocar descargas con contexto de solicitud obsoleto; no demuestra por sí solo un fallo de autenticación, ya que la validez depende del origen y de la cabecera.
- **Corrección candidata, no aplicada:** decidir explícitamente la precedencia y probar que cabeceras nuevas sustituyan valores antiguos mientras que cabeceras ausentes no borran las necesarias. Agregar prueba unitaria que detecte la misma URL primero con cabeceras A y luego con cabeceras B, y compruebe el resultado fusionado.
- **Cobertura relacionada:** RealStreamSnifferEngineTest.kt ya prueba detección de protocolos, asociación de pistas, manifiestos HLS/DASH y filtros; en el tramo leído no se encontró una prueba específica para actualizar cabeceras de un stream ya detectado.
- **Estado CI:** ejecución #576 completada con éxito; al consultar las últimas 12 ejecuciones no había ejecuciones queued ni in_progress. No se modificó código funcional. Este registro es documentación de auditoría únicamente.

---

# Auditoría continuada — consistencia de Cola de Captura y programación de descargas (28 de diciembre de 2026)

- **Rama:** `Plexoh-Update-Code`.
- **CI previa:** #577 completada con SUCCESS en `429247898495e2da66349ffa47bd9fa04d5204b6`; las ocho ejecuciones más recientes consultadas estaban completadas. No se ejecutaron builds ni pruebas locales.
- **Alcance:** revisión estática de `CaptureQueueRepository.kt`, `RoomLibraryRepository.kt`, `LibraryRepository.kt`, `Daos.kt`, `Entities.kt`, `PlexohDatabase.kt` y secciones de `ShareDownloadActivity.kt`. No se cambió código funcional.

## Hallazgos nuevos

1. **Media — carrera de duplicados por clave canónica en Cola de Captura.** `CapturedLinkEntity` declara índice único sobre `normalizedUrl`, pero `canonicalMediaKey` tiene índice no único. `captureFromText()` consulta previamente por URL/clave canónica y después llama a `insertIgnore()`; esa secuencia no está agrupada en una transacción que serialice las capturas concurrentes. Dos solicitudes concurrentes para URLs normalizadas diferentes del mismo medio pueden superar la comprobación y crear filas distintas con la misma clave canónica. El índice único de URL no evita ese caso. **No reproducido en runtime.** Antes de corregir, revisar compatibilidad de claves históricas y migración Room; una restricción única podría fallar si ya existen duplicados canónicos.
2. **Media-alta — fallo de una URL puede abortar el lote de captura.** En `CaptureQueueRepository.captureFromText()`, las URL se procesan secuencialmente y las operaciones de resolución, consulta de biblioteca/cola e inserción no tienen un `try/catch` ordinario individual alrededor de cada elemento. Una excepción puede detener el procesamiento posterior después de haber insertado elementos anteriores, dejando un resultado parcial sin `CaptureInsertResult` para el llamador. Corrección candidata: aislar fallos por elemento y devolver/resumir errores parciales, sin absorber `CancellationException`. No se ha reproducido en dispositivo.
3. **Media — estado de captura puede adelantarse al resultado real de la descarga.** Confirmado en el contrato `LibraryRepository.enqueueDownload()` (`Unit`) y en `RoomLibraryRepository.enqueueDownload()`: el método inicia `repoScope.launch { downloadDao.upsert(entity); enqueueWork(id) }` y retorna antes de persistir/programar. `CaptureQueueRepository.enqueueSingleItem()` y la rama de un solo elemento de `enqueueSelectedForDownload()` marcan después la fila capturada como `QUEUED` y devuelven éxito sin recibir confirmación de persistencia o WorkManager. Una excepción dentro de la coroutine se registra por el handler, pero no se comunica al llamador. Esto puede dejar un enlace marcado como encolado aunque no se haya creado correctamente la descarga. Corrección candidata: introducir resultado de encolado verificable y migrar los llamadores de forma compatible; no cambiar el contrato hasta revisar todos sus usos.
4. **Media — coordinación DB/WorkManager no atómica.** `RoomLibraryRepository.enqueueDownload()` persiste el elemento y llama después a `enqueueWork()` dentro de una coroutine sin transacción explícita que coordine ambos sistemas. `enqueueWork()` usa `enqueueUniqueWork("plexoh_dl_$downloadId", ExistingWorkPolicy.REPLACE, request)`. Si la programación falla después del upsert, la fila puede quedar en estado `QUEUED` sin trabajo programado hasta que actúe la recuperación. La recuperación intenta reparar elementos activos/interrumpidos comparando su estado con WorkManager; esto reduce el riesgo, pero no hace atómica la operación ni garantiza reparación inmediata. Revisar además carreras entre recuperación y reintentos antes de cambiar la política de trabajo único.
5. **Media — guardar en Ver Después y marcar la captura son dos escrituras separadas.** `saveSelectedToWatchLater()` ejecuta `watchLaterDao.upsertAll(entities)` y después `capturedLinkDao.updateStatusForIds(..., "SAVED")`. Si la segunda escritura falla, los elementos ya están guardados pero siguen figurando en la cola de captura. Ambas tablas pertenecen a `PlexohDatabase`, por lo que se debe valorar una transacción Room única para ambas operaciones, manteniendo fuera de ella cualquier trabajo externo. Además, `watch_later_items` no tiene índice único de `streamUrl` y se asigna un UUID nuevo por guardado: guardar repetidamente la misma selección puede producir duplicados. Confirmar si ese comportamiento es deliberado antes de cambiarlo.
6. **Media — política REPLACE de WorkManager merece prueba de concurrencia.** `enqueueWork()` usa `ExistingWorkPolicy.REPLACE`. Una segunda programación con el mismo ID único reemplaza el trabajo existente, potencialmente cancelándolo. El ID normalmente es UUID nuevo, pero la recuperación y los caminos de reintento usan el ID persistido; comprobar que no puedan competir con un trabajo que acaba de ser encolado. Es un riesgo de coordinación, no un fallo confirmado.

## Evidencia positiva y límites

- `CapturedLinkDao.insertIgnore()` protege contra duplicados exactos de `normalizedUrl` mediante el índice único de Room.
- `DownloadDao.findActiveOrCompletedMatch()` incluye estados COMPLETED, QUEUED, DOWNLOADING y PROCESSING y compara URL o clave canónica; esa consulta sirve para deduplicación de biblioteca, pero no impone unicidad en la tabla de captura.
- `recoverInterruptedDownloads()` busca trabajo único ENQUEUED/RUNNING y reencola los elementos activos sin trabajo visible. Su resultado depende de la consulta a WorkManager y no equivale a una transacción distribuida.
- No se ejecutaron pruebas locales ni se reprodujeron carreras. Los puntos anteriores son hallazgos de análisis estático y requieren pruebas de concurrencia, fallos de persistencia y fallos de programación antes de corregirse.
- El porcentaje global de auditoría y el total de líneas únicas leídas permanecen **sin certificar**; no incrementar el porcentaje provisional por estos fragmentos.

## Próximas comprobaciones

1. Buscar todos los usos de `LibraryRepository.enqueueDownload()` y definir una estrategia de resultado explícito que no rompa módulos existentes.
2. Revisar las pruebas de `CaptureQueueRepository`, los DAO y la configuración de Room; añadir pruebas de concurrencia para clave canónica y de fallo parcial por URL.
3. Evaluar transacción conjunta entre Ver Después y Cola de Captura, y decidir si la aplicación debe permitir duplicados de `streamUrl` por lista.
4. Revisar las rutas de recuperación/reintento que llaman a `enqueueWork()` antes de recomendar cambios en `ExistingWorkPolicy.REPLACE`.
5. No modificar implementación hasta presentar un lote pequeño de correcciones y pruebas de regresión; no ejecutar builds locales ni Release.
