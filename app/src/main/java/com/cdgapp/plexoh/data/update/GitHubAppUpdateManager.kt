package com.cdgapp.plexoh.data.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.core.content.FileProvider
import com.cdgapp.plexoh.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

data class AppReleaseUpdate(
    val versionName: String,
    val releaseNotes: String,
    val apkUrl: String,
    val sha256: String?,
    val releasePageUrl: String = "",
    val assetSizeBytes: Long = 0L
)

@Singleton
class GitHubAppUpdateManager internal constructor(
    private val context: Context,
    baseHttpClient: OkHttpClient,
    private val latestReleaseUrl: String,
    private val allowedDownloadHosts: Set<String>,
    private val allowInsecureHttpForTest: Boolean,
    private val availableBytesProvider: (File) -> Long,
    private val installerLauncher: ((File) -> Unit)?,
    private val latestReleasePageUrl: String = PUBLIC_RELEASES_PAGE_URL
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        baseHttpClient: OkHttpClient
    ) : this(
        context = context,
        baseHttpClient = baseHttpClient,
        latestReleaseUrl = LATEST_RELEASE_URL,
        allowedDownloadHosts = ALLOWED_DOWNLOAD_HOSTS,
        allowInsecureHttpForTest = false,
        availableBytesProvider = { dir ->
            try {
                StatFs(dir.absolutePath).availableBytes
            } catch (_: Throwable) {
                -1L
            }
        },
        installerLauncher = null
    )

    private val httpClient = baseHttpClient.newBuilder().build()
    private val downloadHttpClient = baseHttpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun checkForUpdate(): Result<AppReleaseUpdate?> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(latestReleaseUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Plexoh-Android-App")
                .build()

            var release: JSONObject? = null
            var apiFailedWith403 = false

            httpClient.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    // return null
                } else if (response.code == 403 || response.code == 429) {
                    apiFailedWith403 = true
                } else if (!response.isSuccessful) {
                    error("GitHub respondió HTTP ${response.code} al buscar actualizaciones.")
                } else {
                    val body = response.body?.string() ?: error("GitHub devolvió una respuesta vacía.")
                    release = JSONObject(body)
                }
            }

            if (release == null) {
                val webUrl = latestReleasePageUrl
                val fallbackRequest = Request.Builder()
                    .url(webUrl)
                    .header("User-Agent", "Plexoh-Android-App")
                    .build()

                httpClient.newCall(fallbackRequest).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("GitHub respondió HTTP ${response.code} al consultar la página de Releases.")
                    }
                    val finalUrl = response.request.url.toString()
                    val tagSegment = finalUrl.substringAfterLast("/releases/tag/", "").trim()
                    if (tagSegment.isNotBlank()) {
                        val versionName = tagSegment.removePrefix("v").removePrefix("V")
                        val comparison = AppReleaseVersion.compare(versionName, BuildConfig.VERSION_NAME)
                        if (comparison != null && comparison > 0) {
                            // A release web page is not an APK. Never expose it as a
                            // downloadable update: downloadAndInstall() must receive a
                            // validated asset URL from the GitHub Releases API.
                            error(
                                "Se detectó Plexoh v$versionName, pero GitHub no permitió obtener " +
                                    "el enlace directo y verificable del APK. Abre GitHub Releases " +
                                    "e inténtalo de nuevo más tarde."
                            )
                        }
                    }
                }
                if (apiFailedWith403) {
                    error("Se alcanzó el límite de peticiones a la API de GitHub (HTTP 403). Intenta más tarde o abre GitHub Releases.")
                }
                return@withContext Result.success(null)
            }

            val versionName = release.optString("tag_name").removePrefix("v").removePrefix("V")
            val comparison = AppReleaseVersion.compare(versionName, BuildConfig.VERSION_NAME)
                ?: error("La versión publicada '$versionName' no tiene formato semántico X.Y.Z.")
            if (comparison <= 0) return@withContext Result.success(null)

            val abi = Build.SUPPORTED_ABIS.firstNotNullOfOrNull { supportedAbi ->
                supportedAbi.takeIf { it in SUPPORTED_ABIS }
            } ?: error("No hay una APK de Plexoh disponible para la arquitectura de este dispositivo.")

            val assets = release.optJSONArray("assets")
                ?: error("La release no contiene archivos APK.")
            val assetList = (0 until assets.length()).map { assets.getJSONObject(it) }
            // La app distribuida es solo móvil. Rechazar explícitamente assets antiguos
            // de Android TV para no seleccionar una APK incompatible por compartir ABI.
            val asset = assetList.firstOrNull { obj ->
                val name = obj.optString("name", "").lowercase(Locale.US)
                val isTvAsset = name.contains("-tv-") || name.startsWith("plexoh-tv-")
                val matchesAbi = name.endsWith("-$abi.apk", ignoreCase = true) || name.contains("-$abi")
                !isTvAsset && matchesAbi
            } ?: error(
                "La release $versionName no incluye una APK compatible con la arquitectura $abi."
            )

            val downloadUrl = asset.optString("browser_download_url")
            val uri = Uri.parse(downloadUrl)
            val validScheme = uri.scheme == "https" || (allowInsecureHttpForTest && uri.scheme == "http")
            val host = uri.host?.lowercase(Locale.US).orEmpty()
            if (!validScheme || host !in allowedDownloadHosts) {
                error("La URL de descarga de la APK no es un enlace HTTPS válido de GitHub.")
            }

            val htmlUrl = release.optString("html_url").trim().takeIf { raw ->
                val parsed = runCatching { Uri.parse(raw) }.getOrNull()
                parsed?.scheme == "https" && parsed.host?.equals("github.com", ignoreCase = true) == true
            } ?: PUBLIC_RELEASES_PAGE_URL

            Result.success(
                AppReleaseUpdate(
                    versionName = versionName,
                    releaseNotes = release.optString("body").orEmpty().trim(),
                    apkUrl = downloadUrl,
                    sha256 = asset.optString("digest")
                        .takeIf { it.startsWith("sha256:", ignoreCase = true) }
                        ?.substringAfter(':'),
                    releasePageUrl = htmlUrl,
                    assetSizeBytes = asset.optLong("size", 0L).coerceAtLeast(0L)
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun downloadAndInstall(update: AppReleaseUpdate): Result<Unit> =
        withContext(Dispatchers.IO) {
            val directory = File(context.filesDir, "app_updates")
            val temporaryFile = File(directory, "Plexoh-update.apk.tmp")
            try {
                if (!directory.exists() && !directory.mkdirs()) {
                    error("No se pudo preparar el directorio de actualización.")
                }
                if (update.assetSizeBytes < 0L || update.assetSizeBytes > MAX_UPDATE_APK_SIZE_BYTES) {
                    error("El tamaño publicado de la APK excede el límite de seguridad permitido.")
                }
                val requiredBytes = if (update.assetSizeBytes > 0L) {
                    update.assetSizeBytes + MIN_FREE_SPACE_BUFFER_BYTES
                } else {
                    MIN_FALLBACK_FREE_SPACE_BYTES
                }
                val availableBytes = availableBytesProvider(directory)
                if (availableBytes >= 0L && availableBytes < requiredBytes) {
                    val neededMb = (requiredBytes / (1024.0 * 1024.0)).toInt().coerceAtLeast(1)
                    error("Espacio insuficiente en almacenamiento para descargar la actualización (se requieren al menos $neededMb MB libres).")
                }

                val apkFile = File(directory, "Plexoh-update.apk")
                // AppReleaseUpdate can be constructed outside checkForUpdate(); validate
                // its initial URL before any network request, not only after redirects.
                val initialUri = Uri.parse(update.apkUrl)
                val initialSchemeAllowed = initialUri.scheme == "https" ||
                    (allowInsecureHttpForTest && initialUri.scheme == "http")
                val initialHost = initialUri.host?.lowercase(Locale.US).orEmpty()
                if (!initialSchemeAllowed || initialHost !in allowedDownloadHosts ||
                    !initialUri.userInfo.isNullOrEmpty()
                ) {
                    error("La URL inicial de descarga no es un destino permitido.")
                }
                val request = Request.Builder()
                    .url(update.apkUrl)
                    .header("User-Agent", "Plexoh-Android-App")
                    .build()

                executeValidatedDownload(request).use { response ->
                    if (!response.isSuccessful) {
                        error("No se pudo descargar la APK (HTTP ${response.code}).")
                    }
                    val body = response.body ?: error("GitHub no devolvió el archivo APK.")
                    body.byteStream().use { input ->
                        temporaryFile.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var totalBytes = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (totalBytes > MAX_UPDATE_APK_SIZE_BYTES - count) {
                                    error("La descarga supera el tamaño máximo permitido para una APK.")
                                }
                                if (update.assetSizeBytes > 0L &&
                                    totalBytes > update.assetSizeBytes - count
                                ) {
                                    error("La descarga supera el tamaño de APK publicado por GitHub.")
                                }
                                output.write(buffer, 0, count)
                                totalBytes += count
                            }
                        }
                    }
                }

                if (!temporaryFile.isFile || temporaryFile.length() == 0L) {
                    error("La descarga de la APK quedó vacía.")
                }
                if (update.assetSizeBytes > 0L && temporaryFile.length() != update.assetSizeBytes) {
                    error("El tamaño de la APK descargada no coincide con el tamaño publicado.")
                }
                ZipFile(temporaryFile).use { zip ->
                    if (zip.getEntry("AndroidManifest.xml") == null) {
                        error("El archivo descargado no parece ser una APK válida.")
                    }
                }
                update.sha256?.let { expected ->
                    val actual = temporaryFile.inputStream().use { input ->
                        val digest = MessageDigest.getInstance("SHA-256")
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            digest.update(buffer, 0, count)
                        }
                        digest.digest().joinToString("") {
                            "%02x".format(Locale.ROOT, it.toInt() and 0xff)
                        }
                    }
                    if (!actual.equals(expected, ignoreCase = true)) {
                        error("La verificación SHA-256 de la APK no coincide.")
                    }
                }

                // Keep the previous verified APK until the new file has been promoted.
                val backupFile = File(directory, "Plexoh-update.apk.previous")
                if (backupFile.exists() && !backupFile.delete()) {
                    error("No se pudo limpiar la copia anterior de la APK.")
                }
                val hadPreviousApk = apkFile.exists()
                if (hadPreviousApk && !apkFile.renameTo(backupFile)) {
                    error("No se pudo proteger la APK descargada anteriormente.")
                }
                if (!temporaryFile.renameTo(apkFile)) {
                    if (hadPreviousApk && !backupFile.renameTo(apkFile)) {
                        error("Falló la actualización y no se pudo restaurar la APK anterior.")
                    }
                    error("No se pudo activar la nueva APK descargada.")
                }
                if (backupFile.exists() && !backupFile.delete()) {
                    // The new APK is valid and active; retain the backup rather than
                    // report failure after promotion succeeded.
                    backupFile.deleteOnExit()
                }
                withContext(Dispatchers.Main) {
                    installerLauncher?.invoke(apkFile) ?: openInstaller(apkFile)
                }
                Result.success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            } finally {
                if (temporaryFile.exists()) temporaryFile.delete()
            }
        }

    /** Follows redirects manually so an untrusted intermediate host never receives the APK request. */
    private fun executeValidatedDownload(initialRequest: Request): Response {
        var request = initialRequest
        repeat(MAX_DOWNLOAD_REDIRECTS + 1) { redirectIndex ->
            val url = request.url
            val schemeAllowed = url.scheme == "https" ||
                (allowInsecureHttpForTest && url.scheme == "http")
            if (!schemeAllowed || url.host.lowercase(Locale.US) !in allowedDownloadHosts ||
                url.username.isNotEmpty() || url.password.isNotEmpty()
            ) {
                error("La redirección de GitHub apunta a un destino no permitido.")
            }
            val response = downloadHttpClient.newCall(request).execute()
            if (!response.isRedirect) return response
            val location = response.header("Location")
            val redirectedUrl = location?.let { url.resolve(it) }
            if (redirectIndex >= MAX_DOWNLOAD_REDIRECTS || redirectedUrl == null) {
                response.close()
                error("GitHub devolvió una redirección inválida o excedió el límite permitido.")
            }
            val target = redirectedUrl
            val targetSchemeAllowed = target.scheme == "https" ||
                (allowInsecureHttpForTest && target.scheme == "http")
            if (!targetSchemeAllowed || target.host.lowercase(Locale.US) !in allowedDownloadHosts ||
                target.username.isNotEmpty() || target.password.isNotEmpty()
            ) {
                response.close()
                error("GitHub redirigió la descarga a un destino no permitido.")
            }
            response.close()
            request = request.newBuilder().url(target).build()
        }
        error("Se excedió el límite de redirecciones al descargar la APK.")
    }

    private fun openInstaller(apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(apkUri, APK_MIME_TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(installIntent)
        } catch (notFound: ActivityNotFoundException) {
            throw IllegalStateException(
                "No se encontró un instalador de paquetes compatible en el dispositivo.",
                notFound
            )
        } catch (sec: SecurityException) {
            throw IllegalStateException(
                "Android bloqueó la instalación; habilita 'Instalar aplicaciones desconocidas' para Plexoh.",
                sec
            )
        }
    }

    companion object {
        private val LATEST_RELEASE_URL =
            "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
        val PUBLIC_RELEASES_PAGE_URL =
            "https://github.com/${BuildConfig.GITHUB_REPO}/releases/latest"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val MIN_FREE_SPACE_BUFFER_BYTES = 12L * 1024L * 1024L
        private const val MIN_FALLBACK_FREE_SPACE_BYTES = 20L * 1024L * 1024L
        private const val MAX_UPDATE_APK_SIZE_BYTES = 1L * 1024L * 1024L * 1024L
        private const val MAX_DOWNLOAD_REDIRECTS = 5
        private val ALLOWED_DOWNLOAD_HOSTS = setOf("github.com", "release-assets.githubusercontent.com")
        private val SUPPORTED_ABIS = setOf("arm64-v8a")
    }
}
