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


## Auditoría focalizada de FFmpeg, yt-dlp y actualizador — 2026-12-22

Se añadió el informe `docs/AUDITORIA_FFMPEG_YTDLP_GITHUB_API_2026-12-22.md` en la rama `Remejoras-Cambios`. Registra los síntomas del usuario, archivos inspeccionados, hipótesis y pruebas necesarias. Punto importante: la versión declarada `youtubedl-android:ffmpeg:0.18.1` coincide con una incidencia upstream abierta sobre `libc++_shared.so` ausente del payload FFmpeg. Se inspeccionó el APK Debug arm64-v8a del run #245 y sí contiene `libc++_shared.so`; hay que verificar Release y la resolución dinámica antes de atribuirle el fallo. El error `I/O operation on closed file` de yt-dlp y el HTTP 403 del actualizador de Plexoh se tratan como fallos distintos hasta demostrar relación. No se modificó código funcional ni se validó el arreglo en dispositivo.
