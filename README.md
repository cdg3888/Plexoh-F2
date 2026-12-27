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
4. **Soportes de Nuevas Plataformas:** Extender el soporte de TV para ofrecer una navegación por D-Pad más fluida en vistas secundarias del navegador y el gestor de descargas.\n5. **Navegación aislada (propuesta):** evaluar una sesión separada para sitios con anuncios/redirecciones agresivos, con excepciones por dominio acotadas y sin desactivar globalmente Plexoh Shield. Esta función aún no está implementada.


---

## Estado del proyecto y auditorías

El estado operativo, los hallazgos técnicos, las correcciones, las pruebas, los enlaces de CI y el backlog se mantienen únicamente en [`SEGUIMIENTO_MAESTRO_PLEXOH_F2.md`](SEGUIMIENTO_MAESTRO_PLEXOH_F2.md). Este documento evita duplicar allí el historial de auditorías.

- Rama de trabajo prevista: `Remejoras-Cambios`.
- CI Debug Test #532 pasó en el commit `d1e360b96025dfa53af55e286bed2acb6082825a`; [ver ejecución](https://github.com/cdg3888/Plexoh-F2/actions/runs/52119866010). Esto valida solo los trabajos automatizados ejecutados por ese workflow.
- El crash al reproducir vídeo en el navegador, fullscreen horizontal y Sniffer → Chromecast siguen abiertos como incidencias que requieren validación funcional y/o física. El navegador/Shield está bajo auditoría prioritaria; las propuestas futuras y el estado detallado viven en el archivo maestro.
- No se declara validado un APK Release ni una prueba en dispositivo físico por el mero hecho de que CI pase.

Antes de corregir una incidencia, consulta el archivo maestro para comprobar evidencia reciente y evitar repetir auditorías ya cerradas.
