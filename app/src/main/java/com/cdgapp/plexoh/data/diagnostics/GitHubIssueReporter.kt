package com.cdgapp.plexoh.data.diagnostics

import com.cdgapp.plexoh.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

@Singleton
class GitHubIssueReporter @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    suspend fun sendIssueToGitHub(report: DiagnosticIssueReport, githubToken: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val token = githubToken.trim()
            require(token.isNotBlank()) { "GitHub token is blank" }

            val repo = BuildConfig.GITHUB_REPO.ifBlank { "cdg3888/Plexoh-Update" }
            val url = "https://api.github.com/repos/$repo/issues"

            // Redact at the export boundary as well, including reports created by older app versions.
            val safeSource = DiagnosticRedactor.redact(report.source)
            val safeLocation = DiagnosticRedactor.redact(report.exactLocation)
            val safeMessage = DiagnosticRedactor.redact(report.message)
            val safeStackTrace = DiagnosticRedactor.redact(report.stackTrace)
            val safeDeviceSummary = DiagnosticRedactor.redact(report.deviceSummary)
            val safeExceptionClass = DiagnosticRedactor.redact(report.exceptionClass).substringAfterLast('.')
            val title = "[Bug][$safeSource] $safeExceptionClass en $safeLocation"
            val body = buildString {
                appendLine("### Reporte Automático de Diagnóstico Plexoh")
                appendLine()
                appendLine("**Dispositivo:** $safeDeviceSummary")
                appendLine("**Ubicación:** `$safeLocation`")
                appendLine("**Módulo/Fuente:** `$safeSource`")
                appendLine("**Excepción:** `$safeExceptionClass`: $safeMessage")
                appendLine()
                appendLine("#### StackTrace")
                appendLine("```text")
                appendLine(safeStackTrace.take(4500))
                appendLine("```")
            }

            val json = JSONObject().apply {
                put("title", title)
                put("body", body)
                put("labels", JSONArray().apply {
                    put("bug")
                    put("auto-diagnostic")
                })
            }

            val requestBody = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .post(requestBody)
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("GitHub API error HTTP ${response.code}")
                }
                val respJson = JSONObject(responseBody)
                respJson.optString("html_url").takeIf { it.isNotBlank() } ?: error("Missing html_url in response")
            }
        }.onFailure { error ->
            // runCatching catches CancellationException too; preserve structured
            // cancellation so callers and WorkManager can stop promptly.
            if (error is CancellationException) throw error
        }
    }
}
