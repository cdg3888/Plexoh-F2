# Plexoh

## Documento único de seguimiento

El único registro operativo de correcciones, auditorías realizadas y pendientes, cambios por integrar, funciones nuevas, pruebas y estado de CI es [`SEGUIMIENTO_MAESTRO_PLEXOH_F2.md`](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md). Este README queda como presentación y guía de instalación del proyecto; no mantiene una segunda lista de tareas. Los antiguos documentos de auditoría y planificación se consolidaron en ese archivo.

**Plexoh** es una suite multimedia avanzada y navegador web para Android desarrollada en **Kotlin** y **Jetpack Compose (Material 3)**. Implementa arquitectura **MVVM + Clean Architecture**, inyección de dependencias con **Hilt**, un motor dual de extracción (**NewPipeExtractor** + **yt-dlp/FFmpeg**), un escudo bloqueador multinivel (*Plexoh Shield*), motor de reproducción híbrido (**Media3 ExoPlayer** + **LibVLC**), gestión avanzada de descargas multihilo (*TurboHttpDownloader*), bases de datos persistentes en **Room DB (v8)** y soporte completo Multi-APK (versiones optimizadas para dispositivos **Móviles** y **Android TV**).

---

## Características Principales

1. **Navegador Web Integrado y Escudo (*Plexoh Shield*)**
   - Navegación multipestaña con modo Incógnito aislado, cambio dinámico de *User-Agent* (Móvil / Escritorio) y buscador configurable.
   - **Plexoh Shield**: Bloqueo granular en 10 categorías (anuncios, popups, pestañas en segundo plano, redirecciones de clic, anuncios de video, rastreadores, cookies de terceros, huella digital y anti-adblock).
   - Resolución DNS-over-HTTPS (DoH) integrada (RFC 8484) basada en AdGuard con caché de dominios en memoria.
   - Sincronización automática/manual de listas de bloqueo (hot-swap) e importación desde URLs o archivos locales.

2. **Media Sniffer Avanzado**
   - Interceptación pasiva de tráfico de red e inspección del DOM WebView para capturar streams de video directos (`MP4`, `WEBM`, `MKV`), manifiestos adaptativos **HLS (`.m3u8`)** y **DASH (`.mpd`)**, pistas de audio e imágenes en alta resolución.
   - Filtros avanzados por tipo de medio, calidad mínima, duración y formato, con previsualización, selección de calidad y exportación.

3. **Extracción Dual y Descargas Turbo**
   - Selección de motor de extracción (`AUTO`, `NEWPIPE`, `YTDLP`) para YouTube, Shorts y música.
   - Soporte para subtítulos, etiquetas ID3 y extracción de carruseles e imágenes de alta resolución en redes sociales (Instagram, Facebook).
   - **TurboHttpDownloader**: Descargas HTTP segmentadas en paralelo (4 a 8 hilos) con soporte de rangos y reanudación, orquestadas mediante WorkManager y restricciones configurables (Wi-Fi).
   - Captura rápida desde portapapeles y acciones de compartir mediante `ShareCaptureActivity` y servicio en primer plano.

4. **YouTube Hub, Shorts y Music Hub Hi-Res**
   - Reproductor vertical con gestos de deslizamiento para Shorts, historial persistente, canales seguidos y soporte para **SponsorBlock**.
   - **Music Hub**: Pestañas de exploración, música local y cola, con descargas en FLAC, WAV y MP3, insignias Hi-Res/Lossless, temporizador de apagado y ecualizador de 5 bandas con Bass Boost y Virtualizer.

5. **Estrategia Híbrida de Reproducción (SmartPlayerStrategy)**
   - **Archivos locales y DASH (`.mpd`)**: Enrutados a **LibVLC** para máxima compatibilidad de códecs (evitando problemas de decodificación hardware VP9/AV1 en algunos SoC).
   - **Streams remotos HTTP(S)/HLS**: Enrutados a **Media3 ExoPlayer** con caché local (`SimpleCache`) y fallback automático de códecs a LibVLC en caso de error de decodificación.
   - **Picture-in-Picture (PiP)** automático y exclusividad de reproducción mediante `PlaybackCoordinationBus`.

6. **Biblioteca Local, Room DB, Respaldo JSON y Cast**
   - Biblioteca gestionada con Room (v8) con escaneo automático de la carpeta `Download/Plexoh`, extracción de miniaturas y bloqueo biométrico/PIN opcional.
   - Respaldo y restauración local completa en formato JSON (favoritos, listas, reglas del escudo y preferencias).
   - Transmisión simultánea a dispositivos **Chromecast** (Google Cast SDK) y **Smart TVs DLNA** mediante servidor HTTP local seguro (`LanMediaServer`) y proxy de cabeceras (`LocalStreamHeaderProxy`).

7. **Recorte Híbrido Local de Audio y Video**
   - Motor dual de recorte (`MediaTrimmerEngine`): FFmpeg (`-c copy`) para cortes rápidos sin pérdida de audio y **Media3 Transformer** para video con vista previa en bucle, ajuste fino y actualización automática de almacenamiento y base de datos.

8. **Estudio Karaoke e IA Stems (`:karaoke-studio`)**
   - Módulo independiente (`:karaoke-studio`) para separación de pistas mediante Inteligencia Artificial (`OnnxStemSeparatorEngine` con ONNX Runtime Android y modelos UVR-MDX-NET descargados bajo demanda).
   - Exportación flexible de pistas instrumentales (`WAV`, `FLAC`, `MP3`) y generación de videos karaoke en MP4.
   - Buscador y sincronizador de letras en formato `.lrc` mediante la API de **LRCLIB**, con reproductor dedicado (`KaraokePlayerScreen`), teleprompter sincronizado, control de tono (Pitch) y ajuste fino de offset temporal.

---

## Stack Tecnológico

| Capa / Dominio | Tecnologías y Librerías Clave |
| :--- | :--- |
| **Lenguaje y Runtime** | Kotlin `2.0.21`, Java `17` (Desugaring desugar_jdk_libs `2.1.5`) |
| **UI y Arquitectura** | Jetpack Compose (BOM `2025.02.00`), Material 3, Navigation Compose `2.8.5`, MVVM + Clean Architecture |
| **Inyección de Dependencias** | Hilt `2.52`, Hilt Work `1.2.0` |
| **Persistencia** | Room `2.6.1` (v8 con migraciones explícitas), DataStore Preferences `1.1.3`, WorkManager `2.10.0` |
| **Reproducción y Multimedia** | Media3 (ExoPlayer / Session / Transformer) `1.5.1`, LibVLC (`libvlc-all`) `3.6.5`, OkHttp `4.12.0` |
| **Extracción y Web** | `youtubedl-android` `0.18.1` + FFmpeg, NewPipeExtractor `v0.27.1`, Coil `2.7.0`, AndroidX WebKit |
| **IA & Stems Processing** | ONNX Runtime Android `1.19.2`, LRCLIB API |
| **Conectividad / Cast** | Google Cast Framework `21.5.0`, MediaRouter `1.7.0`, SSDP/DLNA UPnP custom discovery |
| **Análisis de Código** | Detekt `1.23.8`, ktlint `12.1.2`, Kover `0.9.1`, Dependency Analysis `2.19.0` |
| **Pruebas (Testing)** | JUnit `4.13.2`, Robolectric `4.14.1`, Coroutines Test `1.9.0`, MockWebServer `4.12.0` |

---

## Estructura del Proyecto

Raíz del código fuente: `app/src/main/java/com/cdgapp/plexoh/`

```text
com.cdgapp.plexoh/
├── PlexohApplication.kt                # Inicialización Hilt, WorkManager y Coil
├── MainActivity.kt                     # Actividad principal (BiometricPrompt, Edge-to-Edge, PiP)
├── capture/                            # Servicios y repositorios de captura y portapapeles
├── data/
│   ├── backup/                         # PlexohBackupManager (Exportación/Importación JSON)
│   ├── cast/                           # Proveedor Chromecast y motor de descubrimiento/transmisión DLNA
│   ├── cookies/                        # PlexohCookieManager (Sincronización Netscape y WebView)
│   ├── diagnostics/                    # Logger circular de diagnóstico y gestión de errores
│   ├── engines/                        # Motores de extracción (NewPipe, YtDlp), TurboHttpDownloader, Trim
│   ├── local/                          # Base de datos Room (v8), entidades (8 tablas) y DAOs
│   ├── network/                        # Control de conectividad de red
│   ├── playback/                       # Estrategia SmartPlayer, caché, gestores de audio/video y proxy
│   ├── preferences/                    # Preferencias de usuario y DataStore
│   ├── repository/                     # Repositorio de biblioteca y escáner de archivos
│   ├── shield/                         # Escudo bloqueador de anuncios, filtros y resolución DoH
│   ├── sniffer/                        # Motor de intercepción y estimación de streams
│   ├── update/                         # Actualizador de APKs vía GitHub Releases
│   ├── url/                            # Normalizador de URLs sociales
│   └── worker/                         # Workers de descarga en segundo plano y extracción de miniaturas
├── di/                                 # Módulos Hilt (DatabaseModule, EngineModule)
├── domain/                             # Contratos de interfaces y modelos de datos de dominio
├── security/                           # Ayudante de autenticación biométrica y PIN
└── ui/
    ├── components/                     # Componentes reutilizables (reproductores, hojas modulares, recortador)
    ├── navigation/                     # Configuración de navegación Compose y barra de pestañas
    ├── screens/                        # Pantallas principales (Browser, Library, Settings, Shield, Shorts, Sniffer, etc.)
    ├── state/                          # Coordinador de actividad y estados globales
    └── theme/                          # Sistema de diseño Material 3 y 26 paletas de color
```

---

## Requisitos e Instalación

### Prerrequisitos
- **Android Studio Ladybug** o superior (recomendado).
- **Android SDK Platform 35** (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`).
- **JDK 17** (o JDK 21 configurado en Gradle).

### Pasos para Ejecutar en Local
1. Clona el repositorio en tu máquina local.
2. Abre Android Studio y selecciona **Open an Existing Project** apuntando a la raíz del proyecto.
3. Espera a que Gradle sincronice las dependencias automáticamente.
4. Para compilar y ejecutar la variante móvil de depuración en un emulador o dispositivo físico:
   ```bash
   ./gradlew assembleMobileDebug
   ```
5. Para ejecutar la suite de pruebas unitarias y Robolectric localmente:
   ```bash
   ./gradlew testDebugUnitTest
   ```

### Variables de Entorno y Secretos (CI/CD)
El proyecto no requiere claves locales en `local.properties` para desarrollo diario. Para los workflows de GitHub Actions (firmado de APKs de Release), se deben configurar los siguientes secretos en el repositorio de GitHub:
- `KEYSTORE_BASE64`: Certificado JKS codificado en Base64.
- `KEYSTORE_PASSWORD`: Contraseña del almacén de claves.
- `KEY_ALIAS`: Alias de la clave de firma.
- `KEY_PASSWORD`: Contraseña de la clave de firma.
- `DEPENDABOT_AUTOMERGE_TOKEN`: Token opcional para auto-merge de PRs de dependencias.

---

## Uso y Comandos Principales

La aplicación se controla íntegramente mediante su interfaz gráfica táctil o por mando en Android TV. Desde la línea de comandos (Gradle Wrapper), puedes ejecutar tareas comunes:

- **Compilar Debug Móvil:** `./gradlew assembleMobileDebug`
- **Compilar Release Móvil:** `./gradlew assembleMobileRelease`
- **Compilar APK de Android TV:** `./gradlew assembleTvDebug` / `./gradlew assembleTvRelease`
- **Ejecutar Pruebas Unitarias:** `./gradlew testDebugUnitTest`
- **Análisis estático (Detekt & Ktlint):** `./gradlew detekt ktlintCheck`

---

## Roadmap y Mejoras Futuras Recomendadas

Basado en la auditoría estática del código fuente, se proponen las siguientes líneas de mejora técnica y evolución:

1. **Ampliación de Pruebas UI e Instrumentadas:** Incrementar la cobertura de pruebas de interfaz de usuario mediante Jetpack Compose UI Test (`androidx.compose.ui.test`) para flujos críticos de navegación, el reproductor multimedia y los filtros del escudo.
2. **Optimización de Evicción de Caché:** Implementar políticas de limpieza automática en segundo plano para el almacenamiento de `SimpleCache` cuando el volumen multimedia supere los umbrales configurados por el usuario.
3. **Accesibilidad (TalkBack):** Auditar y enriquecer sistemáticamente todas las etiquetas de accesibilidad (`contentDescription`) y tamaños mínimos de objetivo táctil (48dp) en elementos interactivos complejos de los modales de ecualización y recorte.
4. **Soportes de Nuevas Plataformas:** Extender el soporte de TV para ofrecer una navegación por D-Pad más fluida en vistas secundarias del navegador y el gestor de descargas.


---

## Auditoría de estado y plan de evolución (2026-12-22)

> **Importante:** este documento describe lo que declaran los archivos de configuración y el historial técnico disponible. Una función presente en el código o mencionada en documentación no se considera validada en un teléfono. El estado funcional debe confirmarse con pruebas de código, CI y dispositivo real. Esta auditoría documental no elimina, sustituye ni desactiva ninguna función o dependencia existente.

### Estado del proyecto y módulos

| Área | Implementación declarada / visible en configuración | Estado que falta confirmar |
|---|---|---|
| Aplicación Android | Kotlin, Compose Material 3, Hilt; módulo `:app` | Recorrido de inicio, navegación, estados de error y regresión móvil/TV en dispositivo |
| Navegador WebView | Pantallas de navegador, captura/compartir URL y preferencias de privacidad | Pestañas, incógnito, cookies, UA, redirecciones y persistencia de cada ajuste |
| Plexoh Shield | Código organizado bajo `data/shield`; listas y controles de bloqueo descritos | Cobertura real de las categorías, DoH, actualizaciones de listas y falsos positivos |
| Extracción y descargas | NewPipeExtractor, yt-dlp-android, FFmpeg integrado en la dependencia, OkHttp, WorkManager y Turbo HTTP Downloader | URLs por plataforma, reanudación, rangos HTTP, cancelación, tareas en segundo plano, subtítulos y metadatos |
| YouTube Hub / Shorts | Funciones descritas en README y motor de extracción seleccionable | Arranque, recomendaciones/relacionados, errores por cambios del sitio y comportamiento en sesiones largas |
| Music Hub | Biblioteca/cola y herramientas de audio descritas | Compatibilidad real de FLAC/WAV/MP3, metadatos, ecualizador, temporizador y reproducción en segundo plano |
| Reproducción | Media3 ExoPlayer, Media3 Session y LibVLC declarados | Selección de motor, fallback, codecs por dispositivo, PiP, audio focus, rotación y Android TV |
| Media Sniffer | Área `data/sniffer` declarada | Detección real de MP4, HLS/M3U8, DASH/MPD y pistas; no confundir playlists con segmentos |
| Biblioteca local | Room, escáner, repositorio, miniaturas y respaldo JSON declarados | Migraciones, permisos/URI, duplicados, restauración, miniaturas y formatos en dispositivo |
| Cast / DLNA | Google Cast SDK y código DLNA/servidor local declarados | Descubrimiento, compatibilidad de TVs, cabeceras, acceso seguro y transmisión efectiva |
| Recorte de medios | FFmpeg y Media3 Transformer aparecen en el stack | Verificar qué motor usa cada ruta, precisión, sincronía, rotación, audio, exportación y actualización de biblioteca |
| Estudio Karaoke / IA | Módulo `:karaoke-studio`, ONNX Runtime Android 1.19.2 y modelos UVR-MDX-NET bajo demanda según README | Rendimiento y memoria en dispositivo, calidad sin artefactos, cancelación, selección real de modelo, exportación y diagnóstico |
| Diagnósticos / actualizador | Áreas de diagnóstico y actualización descritas en código/documentación | Retención, privacidad de logs, verificación de integridad y destino de actualización configurable |
| Temas visuales | Sistema de tema/paletas descrito en README | Inventariar paletas realmente disponibles, vista previa, contraste y consistencia móvil/TV |

### Estructura de módulos y archivos clave

```text
Plexoh/
├── settings.gradle.kts                 # Incluye :app y :karaoke-studio
├── build.gradle.kts                    # Plugins Gradle raíz
├── gradle.properties                   # Memoria, caché, concurrencia y propiedades
├── gradle/libs.versions.toml            # Catálogo central de versiones y dependencias
├── app/
│   ├── build.gradle.kts                # Android app, sabores mobile/tv, ABI, Release y tests
│   └── src/main/
│       ├── AndroidManifest.xml         # Permisos, actividades, servicios y providers
│       └── java/com/cdgapp/plexoh/
│           ├── PlexohApplication.kt    # Inicialización de la app
│           ├── MainActivity.kt         # Actividad principal
│           ├── capture/                # Captura por compartir/portapapeles
│           ├── data/                   # Motores, Room, red, reproducción, escaneo y workers
│           ├── di/                     # Inyección Hilt
│           ├── domain/                 # Modelos y contratos de dominio
│           ├── security/               # PIN/biometría
│           └── ui/                     # Navegación, pantallas, componentes, estado y tema
├── karaoke-studio/
│   ├── build.gradle.kts                # Biblioteca Android para Estudio Karaoke
│   └── src/main/java/                  # Procesamiento ONNX, workers y UI de karaoke
├── config/detekt/                      # Configuración de análisis estático
├── .github/workflows/                  # CI; inventariar nombres y pasos exactos en auditoría
└── SEGUIMIENTO_MAESTRO_PLEXOH_F2.md          # Seguimiento único de tareas, hallazgos y validaciones
```

La estructura anterior es un mapa por módulos/áreas, no un inventario exhaustivo de cada archivo Kotlin. La auditoría de archivos debe producir el listado exacto desde el árbol Git de la rama y vincular cada clase a su función y sus pruebas.

### Configuración y dependencias declaradas

- **Android:** AGP 8.7.2, Kotlin 2.0.21, Java/JVM 17, compileSdk/targetSdk 35, minSdk 24; sabores `mobile` y `tv`; splits por ABI.
- **UI/arquitectura:** Jetpack Compose BOM 2025.02.00, Material 3, Navigation Compose 2.9.8, Hilt 2.52 y KSP 2.0.21-1.0.27.
- **Datos/tareas:** Room 2.6.1, DataStore Preferences 1.1.3, WorkManager 2.10.0 y Kotlin Coroutines 1.9.0.
- **Multimedia:** Media3 1.5.1 (ExoPlayer, HLS, UI, Session, Database, DataSource y Transformer), LibVLC 3.6.5, youtubedl-android 0.18.1 con artefacto FFmpeg, NewPipeExtractor v0.27.1 y OkHttp 4.12.0.
- **IA de audio:** ONNX Runtime Android 1.19.2 declarado en `:karaoke-studio`; los modelos son recursos independientes y deben auditarse por separado.
- **Otros:** Coil 2.7.0, AndroidX WebKit 1.12.1, Biometric 1.1.0, Google Cast Framework 21.5.0, JUnit 4.13.2 y Robolectric 4.14.1.
- **Calidad:** Detekt 1.23.8, ktlint 12.1.2, Kover 0.9.1 y Dependency Analysis 2.19.0.

Estas son versiones declaradas en el catálogo de Gradle; no equivalen a un SBOM resuelto ni prueban que todas las dependencias se usen efectivamente. No se deben subir versiones en bloque ni eliminar dependencias durante la auditoría. Hay que detectar usos reales, transitivas, licencias, tamaño del APK, CVE, duplicados y compatibilidad antes de proponer cambios.

### Funciones nuevas solicitadas — todavía no implementadas por este documento

1. **Suite de audio organizada:** centro de herramientas con separación vocal/instrumental, selección de modelos de IA abiertos verificados, comparación de modelos, limpieza/restauración, conversión, edición y mezcla; módulos pesados descargables bajo demanda.
2. **Suite de vídeo:** recortar/unir clips, compresión por tamaño/calidad/resolución/bitrate, conversión de contenedores y perfiles, extracción/reemplazo/sincronización de audio y tareas por lotes. Evaluar primero Media3 Transformer/MediaCodec nativo; conservar FFmpeg para las funciones existentes.
3. **Catálogo de módulos:** indicar licencia de código y de pesos/modelos, fuente, versión, tamaño de descarga, espacio requerido, RAM estimada, ABI, formatos, checksum, instalación/desactivación/desinstalación y actualización. Los modelos son datos verificados, no código remoto arbitrario.
4. **Solo herramientas/modelos open source para nuevas integraciones de IA:** verificar licencia de repositorio, licencia de cada modelo/peso, restricciones de uso, compatibilidad Android/ONNX, mantenimiento, rendimiento y coste de almacenamiento antes de incluirlos. No considerar un servicio gratuito como open source automáticamente.
5. **Inicio personalizable:** más temas visuales con vista previa; mantener pulsado YouTube Hub, Music Hub y otras tarjetas para reordenar; elegir herramientas favoritas/accesos rápidos; ocultar tarjetas sin eliminar ni desactivar funciones; persistir la configuración y ofrecer restablecimiento limitado al diseño.
6. **Cola de trabajos unificada:** tareas de audio/vídeo con estado, porcentaje, tiempo transcurrido/restante cuando sea estimable, cancelar/reintentar, resultados, historial y límites de concurrencia para no saturar dispositivos con poca RAM.

### Límites conocidos y advertencias de esta auditoría

- `minSdk = 24`: Android 7.0 como mínimo declarado; confirmar compatibilidad real de cada biblioteca nativa y modelo. No rebajar ni elevar el mínimo sin análisis de impacto.
- El manifiesto declara `android:usesCleartextTraffic="true"`, `android:largeHeap="true"` y `REQUEST_INSTALL_PACKAGES`. Revisar necesidad y alcance por función; documentarlo, pero no retirar permisos ni cambiar políticas sin pruebas y autorización.
- El código de la app declara Cast de Google, por lo que no se debe afirmar que todas las dependencias actuales son open source. El requisito de código abierto se aplica a las nuevas herramientas/modelos que se propongan integrar, salvo que el usuario solicite expresamente una auditoría distinta de las dependencias existentes.
- La propiedad Gradle `plexohGithubRepo` tiene valor por defecto `cdg3888/Plexoh-Update`. El repositorio definitivo de distribución no se debe fijar como decisión del proyecto hasta que se confirme; verificar el destino del actualizador antes de publicar.
- La auditoría documental no ha ejecutado tests, no ha probado la app y no confirma que todas las funciones descritas en la introducción funcionen en todos los dispositivos.

### Política de cambios

**No quitar funciones, módulos ni dependencias por iniciativa propia.** Primero inventariar, medir, agrupar y detectar solapamientos; después proponer ajustes de organización, configuración y rendimiento que mantengan las funciones existentes. Las integraciones nuevas deben ser modulares y opcionales cuando sean pesadas. Cualquier retirada futura requiere autorización explícita.



### Inventario real de Git (corte: commit `678d53fb`, 2026-12-22)

Se consultó el árbol recursivo de la rama y se obtuvieron **327 entradas: 209 archivos y 118 directorios**, incluidos **150 archivos Kotlin**. El árbol no está truncado. Esto es un inventario estructural real; aún no significa que cada uno de esos archivos haya sido revisado línea por línea.

- Hay 7 workflows en `.github/workflows/`: `All in One.yml`, `Apk Debug Release & Test.yml`, `Cancelar y Limpiar.yml`, `Validación completa sin publicar.yml`, `android-ci Compilación y Pruebas.yml`, `merge-dependabot.yml` y `release-apk.yml`.
- Se encontró un archivo Kotlin de **0 bytes** en `app/applet/app/src/main/java/com/cdgapp/plexoh/ui/navigation/PlexohNavigation.kt`, junto con scripts Python de edición de navegación en `app/applet/`. Debe determinarse si es una copia experimental/artefacto auxiliar o si algún proceso depende de ella. No se elimina automáticamente.
- Existe el archivo `app/src/main/assets/default_shield_rules.txt`, además de recursos/manifiestos y configuración específica de mobile/TV; deben incluirse en las revisiones de Shield y empaquetado.
- Los resultados de CI varían por commit. En el momento del inventario, el run #143 [Debug Test](https://github.com/cdg3888/Plexoh-F2/actions/runs/50965416006) para el commit `678d53fb` estaba **pending**; el run #142 del commit `f045d7e3` estaba cancelado. No se declara validado este cambio hasta que finalice una ejecución apropiada.


### Hallazgos confirmados al revisar archivos de implementación (revisión estática parcial)

- **Inicio actual:** `HomeScreen.kt` ya contiene YouTube Hub, Music Hub, carrusel, sitios favoritos y acordeón de herramientas. `HomeViewModel.kt` ya gestiona agregar sitios, mostrarlos/ocultarlos de Inicio y administrar favoritos. En los bloques revisados no se encontró un sistema de arrastrar y soltar/reordenar tarjetas de YouTube Hub/Music Hub ni selección arbitraria de herramientas como accesos rápidos. Por tanto, la personalización pedida amplía lo existente; no debe reemplazar el gestor de sitios favoritos.
- **Temas:** `Theme.kt` ya implementa paleta base y selección de acento; `HomeScreen.kt` y la navegación tienen selectores rápidos de tema. La tarea es auditar todas las opciones reales y ampliar/organizar el sistema conservando las opciones actuales.
- **Recorte:** `MediaTrimmerEngine.kt` contiene una cadena de motores y fallback entre FFmpeg y Media3; el README debe describirlo como implementación presente, pero el éxito de cada formato/flujo requiere pruebas.
- **Karaoke:** `OnnxStemSeparatorEngine.kt` usa actualmente `FfmpegBridge` para preparar/convertir la entrada y comandos FFmpeg alrededor del procesamiento ONNX. Esto confirma que la migración de ese flujo a procesamiento multimedia nativo **no está completada**. La instrucción es conservar FFmpeg en el resto de Plexoh y sustituir solo las operaciones del flujo karaoke cuando se haya implementado y validado un equivalente nativo.
- **Modelos de IA:** `KaraokeQualityProfile.kt` define perfiles FAST y HIGH_QUALITY con distintos modelos, geometría FFT y overlap, y selecciona perfil según memoria/dispositivo o preferencia guardada. Falta confirmar mediante pruebas que el selector visible, el perfil ejecutado, la descarga y el resultado real coincidan; también falta auditar la licencia de cada peso/modelo.
- **Navegación:** el archivo activo `app/src/main/java/com/cdgapp/plexoh/ui/navigation/PlexohNavigation.kt` tiene contenido; el homónimo dentro de `app/applet/` está vacío. No se ha borrado ni alterado el archivo auxiliar.


### Hallazgos adicionales: integraciones reales y workflows

- **Cast:** el código de DI vincula `ScreencastProvider` a `GoogleDlnaScreencastProvider`; existe además `StubScreencastProvider` que devuelve `UnsupportedOperationException` y no está vinculado por el módulo de DI revisado. Determinar si el stub es una alternativa de pruebas/feature flag o residuo, sin eliminarlo automáticamente.
- **Actualizador:** `GitHubAppUpdateManager` consulta Releases del repositorio configurado en `BuildConfig.GITHUB_REPO`; el valor por defecto de Gradle es `cdg3888/Plexoh-Update`. Verificar el destino antes de cualquier distribución.
- **yt-dlp:** `YtDlpEngineInitializer` inicializa yt-dlp y FFmpeg y programa comprobaciones/actualizaciones del canal NIGHTLY. Auditar cuándo se ejecuta, latencia de inicio, política de red y fallback antes de optimizarlo.
- **Workflows:** se confirmó que hay flujos manuales que pueden compilar Release y, según la opción elegida, publicar GitHub Release; `release-apk.yml` se dispara en push a `main` y por ejecución manual; `Cancelar y Limpiar.yml` puede cancelar ejecuciones y tiene una acción combinada de limpieza. Revisar cuidadosamente permisos y condiciones. Esta auditoría no ha ejecutado ninguna acción de publicación, cancelación o limpieza.


### Auditoría técnica ampliada (inspección estática; no equivale a pruebas de ejecución)
- **Arquitectura comprobada:** dos módulos Gradle: `:app` (aplicación Android) y `:karaoke-studio` (biblioteca interna). Kotlin/Compose, Hilt/KSP, Room, WorkManager, Media3, yt-dlp-android + FFmpeg, NewPipe Extractor, OkHttp, LibVLC y Google Cast aparecen declarados en la configuración revisada.
- **Configuración Android:** AGP 8.7.2, Kotlin 2.0.21, Java/JVM 17, compileSdk 35, targetSdk 35 y minSdk 24. Hay flavors `mobile` y `tv`, splits ABI, y `isUniversalApk = false`; por tanto, el empaquetado esperado produce APKs separados por ABI/plataforma, no un APK universal por defecto.
- **Calidad automatizada:** `lint.checkReleaseBuilds = false`, Detekt `ignoreFailures = true` y ktlint `ignoreFailures = true`. Esto permite que algunos avisos estáticos no bloqueen la compilación; evaluar un perfil estricto por CI sin perjudicar el flujo de desarrollo.
- **Memoria de compilación:** `gradle.properties` fija heap de Gradle en 2560 MiB, Kotlin daemon en 1280 MiB y dos workers. Es una configuración potencialmente pesada para un PC de 4 GB; no modificar hasta probar perfiles separados de CI y máquina local.
- **Seguridad/permisos a revisar:** el Manifest declara permisos de red, multicast Wi-Fi, wake lock, arranque, foreground services, notificaciones, instalación de paquetes, biometría y acceso de almacenamiento legado condicionado por API. También declara `usesCleartextTraffic="true"`. No es automáticamente un defecto en una app que trata URLs/streams, pero requiere documentar la necesidad, limitar HTTP sin cifrar donde sea viable y comprobar componentes exportados e intent filters.
- **Inicio y rendimiento:** `YtDlpEngineInitializer` inicializa yt-dlp y FFmpeg y puede programar actualización de canal NIGHTLY en segundo plano según preferencias/intervalo. Medir por separado inicio frío, tiempo de inicialización, red y extracción; no asumir que el actualizador es el cuello de botella.
- **Actualizador de Plexoh:** valida esquema HTTPS y host permitido para la URL de APK y admite comprobación SHA-256 si el release aporta digest. Si falta digest, el código permite continuar sin verificación SHA-256; evaluar exigir checksum publicado como mejora de integridad. El repositorio por defecto configurado sigue siendo `cdg3888/Plexoh-Update`, sin fijarlo como destino definitivo.
- **Recorte multimedia:** `MediaTrimmerEngine` implementa fallback entre motor primario y secundario y usa Media3 Transformer además de la ruta FFmpeg. Deben cubrirse cancelación, archivo temporal, audio/video, formatos contenedor/codecs y validez del resultado en pruebas reales.
- **Karaoke:** `OnnxStemSeparatorEngine` descarga/cacha modelos ONNX, valida dimensiones/tensores contra el perfil y usa ONNX Runtime; sigue utilizando `FfmpegBridge` para preparar WAV, exportar instrumental y crear vídeo de karaoke. Esto confirma que la migración completa a APIs nativas no está terminada; FFmpeg debe seguir presente para el resto de la app.
- **Pantalla principal:** `HomeScreen.kt` usa `combinedClickable`, muestra YouTube Hub, Music Hub, favoritos y acordeón de herramientas; `HomeViewModel` persiste tema/acento y favoritos de sitios. En el código inspeccionado no se ha confirmado un sistema de arrastrar y reordenar las tarjetas de Hub ni de fijar herramientas arbitrarias como favoritos de ejecución. La personalización solicitada sigue pendiente.
- **Tests existentes:** el árbol contiene tests unitarios para Cast/proxy, descarga, paginación Shorts, migración Room, estrategia de reproducción, escaneo de biblioteca, filtros de escudo, sniffer, normalización URL, concurrencia/actualizador, thumbnails y karaoke. La presencia de tests no acredita que estén pasando en el commit actual; consultar resultado de CI.
- **Limitación de esta fase:** es una inspección estática de configuración y archivos principales. Aún falta recorrer todos los archivos fuente, mapear llamadas por función, contrastar licencias de dependencias/modelos y ejecutar la matriz de pruebas; los elementos no probados se deben marcar como “por verificar”, no como operativos.


---

## Estado de auditoría técnica (2026-12-22)

La descripción de funciones de este README es un mapa de arquitectura y no implica que cada ruta haya sido validada en un dispositivo. La auditoría exhaustiva está en curso en [`SEGUIMIENTO_MAESTRO_PLEXOH_F2.md`](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md), donde se separan funciones declaradas, evidencia de CI, pruebas pendientes y nuevas propuestas.

- **Conservación funcional:** la estrategia es organizar, ajustar y mejorar el proyecto existente. No se eliminan motores o dependencias de forma preventiva.
- **Validación CI:** Debug Test #143 (commit `678d53fb7ac04c46def8726daa6293beb91474e7`) figura como cancelado; no debe presentarse como compilación o pruebas aprobadas.
- **Seguridad y compatibilidad:** siguen pendientes la revisión contextual de permisos/componentes exportados, tráfico HTTP claro, uso de heap ampliado y dependencias nativas/licencias.
- **Funciones nuevas propuestas, no declaradas como terminadas:** personalización de Inicio con pulsación prolongada y reordenamiento persistente de tarjetas; herramientas favoritas configurables; más temas; suite modular de audio/vídeo; selección de modelos de IA de código abierto verificados; módulos pesados descargables bajo demanda.
- **Compatibilidad multimedia:** conservar FFmpeg para sus usos existentes. Cualquier migración nativa debe limitarse a las operaciones expresamente seleccionadas, comparar resultados y superar regresión antes de cambiar el flujo por defecto.


### Auditoría funcional de descargas (estado: en curso)
La inspección estática confirma motores NewPipe/yt-dlp con fallback, descarga HTTP por rangos/reanudación, cola WorkManager y límite de concurrencia. Hay pruebas de rangos y Content-Range, pero todavía faltan pruebas de cancelación/reanudación real, red intermitente, espacio insuficiente y validación end-to-end en dispositivo. Los hallazgos detallados y tareas están en [`SEGUIMIENTO_MAESTRO_PLEXOH_F2.md`](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md). No se ha declarado aprobada la ejecución CI del HEAD actual.


### Auditoría funcional: Shield y Media Sniffer (en curso)
La inspección estática confirma motores de filtrado de reglas, allowlist/excepciones, DoH y detección de flujos MP4/HLS/DASH con análisis de manifiestos. Existen tests unitarios relevantes, pero falta validar navegación y descargas reales, redes adversas, expiración de URLs y comportamiento en sesiones largas. El detalle y las pruebas pendientes están en [`SEGUIMIENTO_MAESTRO_PLEXOH_F2.md`](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md); no se considera aprobada la validación de dispositivo ni el CI del HEAD actual.

### Auditoría funcional de reproducción y sesiones multimedia (en curso)
La lectura estática confirma servicios Media3 con MediaSession, controlador de música, reproductor YouTube con preloader y recuperación acotada de algunos errores, coordinación entre fuentes y proxy HTTP local/LAN para streams con headers. La selección automática envía RTMP/RTSP a Media3, pero la configuración de dependencias revisada no declara un módulo RTMP explícito: queda pendiente comprobar compatibilidad real. También faltan pruebas de ciclo de vida, fondo, DASH/HLS protegidos, cast, redirecciones y reproducción en dispositivo. No se afirma que la reproducción end-to-end ni el CI del HEAD actual estén aprobados. El checklist detallado está en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).

### Auditoría funcional de YouTube Hub / Shorts (en curso)
La inspección estática confirma ajustes persistidos con DataStore, carga por categorías/búsqueda/canales, paginación con token y guardas de generación, deduplicación por URL, precarga limitada y tests de política de paginación. Queda pendiente probar feeds reales, tokens repetidos/páginas vacías, cambios rápidos de contexto, recuperación de DataStore, PiP/fondo y sesiones largas en dispositivo. El detalle está en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md); no se afirma que CI o pruebas end-to-end estén aprobadas.

### Auditoría de biblioteca y base Room (en curso)
La lectura estática confirma Room v8, migraciones 1→8, DAOs observables, deduplicación por URL/clave canónica, transacción para lotes y recuperación de descargas al iniciar. Falta probar migraciones desde bases históricas, cierres inesperados entre Room y WorkManager, archivos externos/permisos revocados y duplicados canónicos heredados. No se ha validado integridad de base en dispositivo ni CI del HEAD actual. Detalles en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Auditoría de Cast/DLNA y modelos de karaoke IA (2026-12-22)
La inspección estática confirma descubrimiento SSDP/UPnP, control DLNA, servidor LAN con token y soporte de rangos, proxies para streams con cabeceras y transcodificación de compatibilidad. Las pruebas existentes inspeccionadas cubren el proxy y la selección del servicio AVTransport, pero no demuestran cast end-to-end en una TV. Pendiente: probar ciclo de vida de servidores/proxies, archivos SAF de tamaño desconocido, Range/seek, desconexión, cancelación FFmpeg y seguridad en Wi-Fi compartido.

Karaoke dispone de perfiles FAST y HIGH_QUALITY, validación de dimensiones ONNX, procesamiento por fragmentos, progreso/ETA, control de concurrencia y limpieza/cancelación en el worker. Riesgo prioritario: los perfiles consultados no fijan un SHA-256/firma para verificar la integridad y procedencia de los pesos descargados desde espejos HTTPS. Añadir verificación criptográfica y documentar licencia/procedencia antes de considerar cerrada esa parte. Falta validar calidad, artefactos, memoria y duración por modelo en dispositivo físico.

La pantalla principal incluye accesos a hubs y herramientas; Ajustes presenta numerosas secciones en una lista larga. La búsqueda global y el colapso por secciones no quedaron confirmados en el tramo auditado; se mantienen como objetivos de ergonomía junto con favoritos/reordenamiento persistentes de herramientas, sin quitar funciones existentes. En la última consulta, el workflow Debug Test seguía en curso; no se afirma CI verde ni validación física. Detalles y checklist en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).



### Auditoría de UI, navegación y respaldo (2026-12-22)
La lectura estática confirma que Inicio permite ocultar la tarjeta de portapapeles y accesos de sitios, pero no se encontró en los flujos revisados una configuración para ordenar tarjetas o fijar herramientas favoritas. Ajustes está organizado en una lista larga de secciones; los encabezados revisados son visuales y no colapsables, y no se encontró búsqueda global. Se mantienen como mejoras solicitadas, conservando todos los controles actuales.

El respaldo JSON versión 2 incluye datos de favoritos, Ver Después, enlaces capturados, Shield y ajustes; algunas entradas de Ver Después pueden llevar `headersJson` con tokens/cookies. La importación usa `readText()` sin límite de tamaño visible y aplica secciones a varios DAOs sin transacción global ni validación de versión claramente obligatoria en el método inspeccionado. Son riesgos de robustez/privacidad que requieren tests y decisiones de producto, no vulnerabilidades explotadas confirmadas. Detalle y checklist en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md) y [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Auditoría adicional de reproducción y tareas de Karaoke (2026-12-22)
El reproductor YouTube Hub implementa reintentos acotados para errores de superficie/codec, red y HTTP 403, además de fallback AVC cuando existe variante compatible. El servicio administra MediaSession y el controlador musical cancela sus jobs y cierra el proxy al liberarse. Falta validar fondo/PiP/audio focus y cambios rápidos de fuente en dispositivo. La carga de artwork usa `bytes()` sin límite explícito observado; limitar tamaño/dimensiones es una mejora de robustez pendiente. El selector dirige RTMP/RTSP a Media3, pero la compatibilidad real no está demostrada por el test de estrategia.

Los tests Robolectric de Karaoke cubren scheduler, duplicados, cancelación, limpieza temporal, fallos e interfaz de progreso. Falta prueba de concurrencia para una posible carrera entre consultar trabajo activo y encolar con KEEP, además de muerte real de proceso y validación acústica/rendimiento en hardware. Detalle en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Auditoría de persistencia Room y DAOs (2026-12-22)
La base Room está en versión 8 y dispone de migraciones encadenadas 1→8; existe una prueba Robolectric que migra una base v1 con datos semilla y valida operaciones posteriores. La inspección detectó tareas pendientes de prueba: política de retención del historial (la consulta muestra hasta 60 entradas, sin purga visible en el DAO), actualización o no de metadatos al recapturar una URL, prioridad determinista en coincidencias canónicas múltiples y sincronización entre filas Room, archivos y WorkManager. La migración v7→v8 no rellena las claves canónicas de filas antiguas; el repositorio conserva un fallback de búsqueda. Son puntos por validar, no errores reproducidos. Checklist en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md) y detalle en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Auditoría adicional YouTube Hub: paginación y ajustes (2026-12-22)
El ViewModel implementa cancelación/generaciones para evitar aplicar muchas respuestas antiguas y existen tests de política de paginación/deduplicación. Queda pendiente validar integración con feeds reales: en la concatenación de páginas se compara la URL exacta, por lo que aliases del mismo vídeo podrían duplicarse; también se deben probar tokens repetidos, páginas vacías, errores/reintentos y cambios rápidos de categoría. Canales y sugerencias se guardan como JSON en DataStore y el decodificador usa lista vacía ante JSON malformado; falta definir recuperación/diagnóstico y comprobar que la carga inicial se recupera ante errores de DataStore. No se han reproducido fallos; checklist en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md) y detalle en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Auditoría adicional de seguridad, diagnósticos y release (2026-12-22)
La revisión estática confirmó que el navegador usa JavaScript bridge para funciones integradas, acepta mixed content en modo compatibilidad y el manifest permite cleartext global; son decisiones que requieren pruebas de compatibilidad y endurecimiento evaluado, no vulnerabilidades explotadas. La transferencia de blobs tiene un límite alto y acumula Base64 en memoria, y el FileProvider declara raíces amplias que conviene revisar en todos sus emisores. Las cookies de sesión y los informes de diagnóstico pueden contener credenciales o datos de contexto: faltan pruebas de redacción, consentimiento, límites de importación y limpieza. En CI, la validación manual falla si no encuentra apksigner, mientras que el release solo verifica si lo encuentra; conviene unificar una política de fallo obligatorio. También deben revisarse las tareas de lint que no bloquean release y verificar el destino efectivo de actualizaciones sin fijar aún el repositorio definitivo de distribución. No se ejecutaron pruebas dinámicas ni se declara CI verde. Ver [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md) y [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Auditoría de actualizador, URLs, caché y letras (2026-12-22)
El actualizador valida HTTPS, host, versión y estructura APK, y verifica SHA-256 cuando GitHub publica el digest. Se detectó una discrepancia de configuración que requiere confirmar: el selector declara solo ARM64 aunque Gradle genera splits para varias ABI. También faltan pruebas para digest ausente, límite de bytes descargados y actualización completa en dispositivo. La normalización social tiene lógica canónica, pero necesita pruebas de URLs adversarias y validación independiente por consumidor. La caché/proxy de reproducción y el parser de letras necesitan pruebas de límites, cancelación y carreras. No se ejecutó una actualización real. Ver [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md) y [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Auditoría de cola de captura y herramientas multimedia (2026-12-22)
Se identificó un riesgo prioritario en Smart Batch: el ViewModel elimina todos los enlaces pendientes tras llamar al encolado, sin usar el conteo retornado para determinar cuáles se aceptaron. Si el resultado es parcial o cero, podría perderse de la vista un enlace no encolado. Está documentado como hallazgo por flujo estático y necesita un test específico; el código aún no se cambió. También quedan pruebas de recorte FFmpeg/Media3, protección del original, cancelación, limpieza de caché con reproducción activa y estimaciones HLS/DASH. Ver [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md) y [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Auditoría de ciclo de vida, audio y TV (2026-12-22)
La aplicación inicia una precarga asíncrona de YouTube Hub que puede resolver y precachear un stream antes de que el usuario abra esa sección; debe medirse su impacto en datos, CPU y RAM. También faltan pruebas de PiP por versión Android, coordinación entre reproductores, persistencia del ecualizador, compatibilidad efectiva de protocolos por motor, liberación del reproductor de vista previa del recortador y navegación D-pad completa en TV. El código estático confirma la lógica base, no el funcionamiento de todos esos escenarios. Ver [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md) y [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Navegador Web: pendientes funcionales reportados (2026-12-22)

El navegador todavía tiene incidencias que deben resolverse antes de considerar cerrada su UX:
- **Recarga involuntaria:** al salir del navegador o abrir Media Sniffer, la página puede actualizarse sola. La causa raíz no está confirmada; se requiere instrumentar Browser → Sniffer → Browser sin perder URL, scroll, pestañas ni estado.
- **Fullscreen vertical:** corregir el vídeo vertical en todos los puntos de entrada, especialmente Biblioteca y vídeos del Sniffer, verificando Media3 y LibVLC, relación de aspecto, rotación y retorno.
- **Reproductor interno:** añadir una preferencia del navegador para abrir en el reproductor de Plexoh los vídeos al pulsar Play, con interruptor persistente y fallback cuando el sitio/formato no permita extraer el stream.
- **Ajustes propios del navegador:** botón compacto de engranaje/menú sándwich para reproductor, User-Agent, buscador, Shield/excepciones, popups/redirecciones, privacidad/cookies, pestañas y descargas; reutilizar las preferencias existentes.

Estos puntos son requisitos pendientes, no funciones declaradas como implementadas. El detalle de diagnóstico y criterios de cierre está en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md) y el checklist operativo en [SEGUIMIENTO_MAESTRO_PLEXOH_F2.md](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md).


### Correcciones iniciales de navegador y pantalla completa (2026-12-22)
Se aplicó un primer lote en `Remejoras-Cambios`: reutilización limitada de WebViews para evitar recargar la página al salir a Sniffer y volver, panel de navegador accesible por engranaje, preferencia persistente para abrir en el reproductor interno los vídeos HTML5 que ya haya identificado el Sniffer, y orientación de fullscreen basada en las dimensiones del vídeo cuando están disponibles. La preferencia de reproductor interno queda desactivada por defecto.

**Validación pendiente:** la CI del commit final y pruebas físicas de Browser → Sniffer → Browser, incógnito/pestañas, vídeos 9:16 y 16:9 desde Biblioteca/Sniffer/navegador, rotación y retorno. La reproducción interna automática depende de una coincidencia exacta con una URL ya detectada; MSE/blob, DRM y medios no detectados no están garantizados. El panel actual es inicial y todavía debe ampliarse con el resto de ajustes del navegador.
