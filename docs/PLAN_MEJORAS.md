# Plan de Ejecución y Auditoría Técnica: Mejoras en Plexoh

Este documento detalla el diagnóstico técnico y el plan paso a paso para implementar las 5 mejoras solicitadas, respetando íntegramente las reglas arquitectónicas y de diseño descritas en el `README.md`.

---

## 1. Reglas Clave Extraídas del `README.md`
- **Estrategia Híbrida de Reproductores:** Respetar el enrutamiento (`SmartPlayerStrategy`) entre LibVLC y Media3 ExoPlayer.
- **Identidad de Vistas (`AndroidView`):** Uso de `key(...)` y `onRelease`, evitando `movableContentOf` en vistas pesadas (PlayerView, VLCVideoLayout, WebView).
- **Concurrencia y Límites Acotados:** Uso seguro de semáforos, pools de hilos y cachés en memoria con límites estrictos.
- **Integridad de Base de Datos Room:** Mantener compatibilidad con esquema v8 (migraciones explícitas si aplica).
- **Restricción de Compilación:** No ejecutar compilaciones locales ni Gradle (delegado a GitHub Actions).

---

## 2. Diagnóstico y Causas Raíz (Auditoría Estática)

### 2.1. Sistema de Miniaturas y Carátulas (Biblioteca y Regenerador)
- **Causa Raíz de Colisión:** Las miniaturas extraídas por lotes o por URLs similares a menudo reutilizan nombres basados en hashes débiles o nombres genéricos de archivo (`thumb.jpg`), provocando sobreescrituras.
- **Solución Propuesta:** Derivar el nombre del archivo de miniatura exclusivamente utilizando el hash `SHA-256` del `mediaId` o `sourceUrl` (`file(thumbnailsDir, "${sha256(item.id)}.jpg")`).
- **Cadena de Respaldo AV1 / Codecs / Audio:** 
  1. Intentar extracción nativa con `MediaMetadataRetriever`.
  2. Si retorna nulo o falla por incompatibilidad de códec (AV1 en hardware antiguo), invocar a `FFmpeg` (`youtubedl-ffmpeg` / proceso binario) para extraer un frame clave (`ffmpeg -ss 00:00:01 -i input -vframes 1 output.jpg`).
  3. Para archivos de audio (FLAC, WAV, MP3), extraer carátulas embebidas con `FFmpeg` (`ffmpeg -i input -an -vcodec copy album_art.jpg`) si `MediaMetadataRetriever` no detecta carátula (`METADATA_KEY_ALBUM_ART`).
- **Invalidación de Coil:** Al regenerar miniaturas, invocar explícitamente `ImageLoader.memoryCache?.clear()` y `ImageLoader.diskCache?.clear()` para la clave específica en Coil.

### 2.2. Controles de Mantenimiento y Energía ("Herramientas de Sistema" en HomeScreen)
- **Limpieza Segura de Caché:** Borrar únicamente directorios temporales de caché (`context.cacheDir`, `context.externalCacheDir`, cachés de Coil en disco), vaciar cachés de WebView (`WebView.clearCache(true)`) y Sniffer temporal, calculando el tamaño en MB liberados para notificar al usuario mediante un `Snackbar` o `Toast`. Nunca tocar `filesDir/app_downloads`, bases de datos ni DataStore.
- **Apagado y Cierre de Segundo Plano:** Detener servicios de reproducción activos (`MusicPlaybackController`, `YouTubeHubPlaybackManager`, workers de `WorkManager` y listeners de red/sniffer), limpiar estados y ejecutar `activity.finishAffinity()` o `exitProcess(0)` de forma limpia.

### 2.3. Bloqueador DNS Cifrado — AdGuard DoH (`Escudo y Motores`)
- **Causa Raíz:** Las peticiones de red o solicitudes del WebView no están enrutando correctamente las comprobaciones de resolución a través del filtro de `AdGuardDohResolver` o `shouldInterceptRequest`, lo que incrementa el contador estadístico de consultas pero no bloquea activamente a nivel de cliente HTTP/WebView.
- **Corrección:** Integrar la verificación de dominios bloqueados en `shouldInterceptRequest` del navegador y en el interceptor OkHttp, comprobando contra el caché DoH de AdGuard y retornando una respuesta vacía con código de bloqueo o `NXDOMAIN` cuando el dominio esté en lista negra, incrementando reactivamente el contador de dominios bloqueados.

### 2.4. YouTube Hub — Reproducción en Segundo Plano al Salir
- **Gestión de Salida (`BackHandler`):** Interceptar la pulsación de retroceso cuando `YouTube Hub` esté reproduciendo un video activo.
- **DataStore Preferences:** Añadir propiedades `backgroundPlayEnabled` (Boolean) y `backgroundPlayPromptAnswered` (Boolean) en el DataStore de preferencias. Si `!backgroundPlayPromptAnswered`, mostrar un diálogo nativo en Compose (`Sí` / `No`). Si se selecciona Sí, guardar `backgroundPlayEnabled = true` y `backgroundPlayPromptAnswered = true` y permitir que el servicio continúe reproduciendo en segundo plano. Si No, pausar/detener la reproducción y marcar `backgroundPlayEnabled = false` y `backgroundPlayPromptAnswered = true`.

### 2.5. YouTube Shorts — Paginación Infinita
- **Causa Raíz:** El feed de Shorts actualmente se limita a una única página inicial de resultados de `NewPipeExtractor` sin gestionar llamadas consecutivas a `nextPage`.
- **Solución:** Implementar control de paginación infinita en `ShortsViewModel`, detectando cuando el usuario visualiza elementos cercanos al final de la lista actual (umbral de 3-4 ítems restantes), ejecutando `getMoreItems()` de forma asíncrona mediante corrutinas, controlando con un flag `isLoadingMore` para evitar condiciones de carrera, deduplicando por ID de video y añadiendo fallback a consultas relacionadas si se agota la paginación.

---

## 3. Plan de Ejecución Paso a Paso (Checklist)

| Paso | Módulo / Archivo Afectado | Descripción de la Modificación | Garantía de No Regresión |
| :--- | :--- | :--- | :--- |
| **1** | `VideoThumbnailExtractor.kt`, `RoomLibraryRepository.kt`, `LibraryViewModel.kt` | Nombres de miniaturas basados en SHA-256 de `mediaId`. Fallback con FFmpeg para AV1 y carátulas de audio. Invalidación de caché de Coil. | Conserva compatibilidad con Room DB y archivos existentes sin romper vistas de biblioteca. |
| **2** | `HomeScreen.kt`, `HomeViewModel.kt`, `SettingsScreen.kt` | Añadir sección de "Herramientas de Sistema" con botones "Limpiar caché" (cálculo de MB liberados) y "Apagar app / Detener segundo plano". | Operaciones acotadas estrictamente a directorios temporales; no afecta descargas ni ajustes. |
| **3** | `AdGuardDohResolver.kt`, `RealShieldFilterProvider.kt`, `PlexohWebView.kt` | Conectar correctamente la interceptación DoH de AdGuard con `shouldInterceptRequest` e incremento reactivo del contador de dominios bloqueados. | No altera la navegación legítima ni rompe las reglas de exclusión de listas blancas. |
| **4** | `ShortsScreen.kt`, `YouTubeHubSettingsStore.kt`, `PlexohPreferences.kt` | Añadir `BackHandler` en YouTube Hub, diálogo de preferencia de reproducción en segundo plano y persistencia en DataStore. | Respeta la experiencia de usuario y permite cambiar la opción posteriormente en ajustes. |
| **5** | `ShortsViewModel.kt`, `NewPipeMediaEngine.kt` | Implementar paginación infinita (`nextPage`), control `isLoadingMore`, deduplicación de IDs y precarga por umbral. | Mantiene la estabilidad del feed vertical sin saturación de memoria ni peticiones duplicadas. |

---

## 4. Estado Actual: Esperando Aprobación
Este documento ha sido registrado en `docs/PLAN_MEJORAS.md`. No se ha modificado ningún archivo de código fuente (`.kt`, `.xml`, `.gradle`). Por favor, revisa este plan y otorga tu **aprobación explícita** para proceder con la ejecución de los cambios en el código.
