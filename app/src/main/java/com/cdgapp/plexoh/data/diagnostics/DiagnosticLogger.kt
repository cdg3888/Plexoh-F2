package com.cdgapp.plexoh.data.diagnostics

import android.content.Context
import android.os.Build
import com.cdgapp.plexoh.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

data class DiagnosticIssueReport(
    val id: String,
    val timestamp: String,
    val source: String,
    val exactLocation: String,
    val exceptionClass: String,
    val message: String,
    val stackTrace: String,
    val deviceSummary: String
)

@Singleton
class DiagnosticLogger @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val logFile = File(context.filesDir, FILE_NAME)
    private val diagnosticPreferences = context.getSharedPreferences("plexoh_diagnostics", Context.MODE_PRIVATE)
    private val _enabled = kotlinx.coroutines.flow.MutableStateFlow(
        BuildConfig.DEBUG && diagnosticPreferences.getBoolean(KEY_ENABLED, true)
    )
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private val issuesFile = File(context.filesDir, ISSUES_FILE_NAME)
    private val lock = Any()
    private val issueLock = Any()
    private var logGeneration = 0L
    private var issueGeneration = 0L
    private val fileMutex = Mutex()
    private val initialLoadComplete = CompletableDeferred<Unit>()
    private val ioScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
    private val inMemoryBuffer = StringBuilder()
    private val _logs = MutableStateFlow("")
    val logs: StateFlow<String> = _logs.asStateFlow()

    private val _pendingIssues = MutableStateFlow<List<DiagnosticIssueReport>>(emptyList())
    val pendingIssues: StateFlow<List<DiagnosticIssueReport>> = _pendingIssues.asStateFlow()

    init {
        instance = this
        val initializationLogGeneration = synchronized(lock) { logGeneration }
        val initializationIssueGeneration = synchronized(issueLock) { issueGeneration }
        ioScope.launch {
            try {
                val (initialLogs, initialIssues) = fileMutex.withLock {
                val logsText = runCatching {
                    if (logFile.exists()) {
                        val original = logFile.readText()
                        val sanitized = DiagnosticRedactor.redact(original).takeLast(MAX_LOG_CHARS)
                        // Sanitize legacy files on disk too; otherwise old secrets remain at rest
                        // even though the in-memory view and later exports are redacted.
                        if (sanitized != original) logFile.writeText(sanitized)
                        sanitized
                    } else {
                        ""
                    }
                }.getOrDefault("")

                val issuesList = runCatching {
                    if (issuesFile.exists()) {
                        val jsonArray = JSONArray(issuesFile.readText())
                        val list = mutableListOf<DiagnosticIssueReport>()
                        for (i in 0 until jsonArray.length()) {
                            val obj = jsonArray.getJSONObject(i)
                            list.add(
                                DiagnosticIssueReport(
                                    id = obj.optString("id", UUID.randomUUID().toString()),
                                    timestamp = obj.optString("timestamp", ""),
                                    source = DiagnosticRedactor.redact(obj.optString("source", "")),
                                    exactLocation = DiagnosticRedactor.redact(obj.optString("exactLocation", "")),
                                    exceptionClass = DiagnosticRedactor.redact(obj.optString("exceptionClass", "")),
                                    message = DiagnosticRedactor.redact(obj.optString("message", "")),
                                    stackTrace = DiagnosticRedactor.redact(obj.optString("stackTrace", "")),
                                    deviceSummary = DiagnosticRedactor.redact(obj.optString("deviceSummary", ""))
                                )
                            )
                        }
                        // Rewrite only after the whole JSON document parsed successfully. Keep
                        // malformed files intact for diagnosis instead of replacing them with [].
                        synchronized(issueLock) {
                            // A removal/clear that happens during startup must not be overwritten
                            // by the stale issue snapshot that was just loaded from disk.
                            if (initializationIssueGeneration == issueGeneration) {
                                runCatching { writeIssuesFile(list) }
                            }
                        }
                        list
                    } else {
                        emptyList()
                    }
                }.getOrDefault(emptyList())

                Pair(logsText, issuesList)
            }

            if (initialLogs.isNotEmpty() && initializationLogGeneration == synchronized(lock) { logGeneration }) {
                synchronized(lock) {
                    val runtimeTail = inMemoryBuffer.toString()
                    inMemoryBuffer.setLength(0)
                    inMemoryBuffer.append(initialLogs)
                    inMemoryBuffer.append(runtimeTail)
                    if (inMemoryBuffer.length > MAX_LOG_CHARS) {
                        inMemoryBuffer.delete(0, inMemoryBuffer.length - MAX_LOG_CHARS)
                    }
                    _logs.value = inMemoryBuffer.toString()
                }
            }
                synchronized(issueLock) {
                    if (initializationIssueGeneration == issueGeneration) {
                        val runtimeIssues = _pendingIssues.value
                        val merged = (runtimeIssues + initialIssues).distinctBy { it.id }.take(25)
                        _pendingIssues.value = merged
                        if (merged != initialIssues) saveIssuesToDisk()
                    }
                }
            } finally {
                initialLoadComplete.complete(Unit)
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        // Detailed diagnostics are Debug-only. Release retains uncaught-crash capture.
        val effective = BuildConfig.DEBUG && enabled
        diagnosticPreferences.edit().putBoolean(KEY_ENABLED, effective).apply()
        _enabled.value = effective
        if (effective) log("Diagnóstico", "Diagnóstico detallado activado")
    }

    fun installCrashHandler() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            log("Crash", "Hilo ${thread.name}", error, flushSynchronously = true)
            previousHandler?.uncaughtException(thread, error)
        }
    }

    fun extractAppLocation(error: Throwable?): String {
        val traces = error?.stackTrace ?: Thread.currentThread().stackTrace
        val frame = traces.firstOrNull { trace ->
            val cls = trace.className
            cls.startsWith("com.cdgapp.plexoh") && !cls.contains("DiagnosticLogger")
        } ?: traces.firstOrNull()
        return if (frame != null) {
            val fileName = frame.fileName ?: "Unknown"
            val line = frame.lineNumber
            val method = frame.methodName
            "$fileName:$line ($method)"
        } else {
            "Ubicación nativa / externa"
        }
    }

    private fun getDeviceSummary(): String {
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val maxMb = runtime.maxMemory() / (1024 * 1024)
        return "Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT}), App v${BuildConfig.VERSION_NAME}, RAM: ${usedMb}MB/${maxMb}MB"
    }

    fun log(
        source: String,
        message: String,
        error: Throwable? = null,
        flushSynchronously: Boolean = false
    ) {
        // Release keeps only uncaught fatal exceptions; detailed events are Debug-only.
        if (!_enabled.value && source != "Crash") return
        val safeSource = DiagnosticRedactor.redact(source)
        val exactLocation = DiagnosticRedactor.redact(extractAppLocation(error))
        val safeMessage = DiagnosticRedactor.redact(message)
        val stackTrace = DiagnosticRedactor.redact(error?.stackTraceToString().orEmpty())
        val safeErrorMessage = DiagnosticRedactor.redact(error?.message ?: error?.javaClass?.simpleName.orEmpty())
        val entry = buildString {
            append(timestamp())
            append(" [")
            append(safeSource)
            append("] [")
            append(exactLocation)
            append("] ")
            append(safeMessage)
            if (error != null) {
                append(": ")
                append(safeErrorMessage)
                appendLine()
                append(stackTrace)
            }
        }

        val snapshot: String
        val generation: Long
        synchronized(lock) {
            inMemoryBuffer.append(entry).append('\n')
            if (inMemoryBuffer.length > MAX_LOG_CHARS) {
                inMemoryBuffer.delete(0, inMemoryBuffer.length - MAX_LOG_CHARS)
            }
            snapshot = inMemoryBuffer.toString()
            generation = logGeneration
            _logs.value = snapshot
        }

        if (error != null || source == "Crash") {
            val issueReport = DiagnosticIssueReport(
                id = UUID.randomUUID().toString(),
                timestamp = timestamp(),
                source = safeSource,
                exactLocation = exactLocation,
                exceptionClass = DiagnosticRedactor.redact(error?.javaClass?.name ?: "Exception"),
                message = safeMessage + if (error != null) ": $safeErrorMessage" else "",
                stackTrace = stackTrace.ifBlank {
                    DiagnosticRedactor.redact(Thread.currentThread().stackTrace.joinToString("\n"))
                },
                deviceSummary = getDeviceSummary()
            )
            synchronized(issueLock) {
                _pendingIssues.value = (listOf(issueReport) + _pendingIssues.value)
                    .distinctBy { it.id }
                    .take(25)
                saveIssuesToDisk()
            }
        }

        if (flushSynchronously) {
            runCatching {
                runBlocking {
                    fileMutex.withLock {
                        val currentSnapshot = synchronized(lock) {
                            if (generation == logGeneration) inMemoryBuffer.toString() else null
                        }
                        if (currentSnapshot != null) {
                            logFile.parentFile?.mkdirs()
                            logFile.writeText(currentSnapshot)
                        }
                    }
                }
            }
        } else {
            ioScope.launch {
                // Prevent a queued runtime write from replacing persisted history before init merges it.
                initialLoadComplete.await()
                fileMutex.withLock {
                    runCatching {
                        val currentSnapshot = synchronized(lock) {
                            if (generation == logGeneration) inMemoryBuffer.toString() else null
                        }
                        if (currentSnapshot != null) {
                            logFile.parentFile?.mkdirs()
                            logFile.writeText(currentSnapshot)
                            if (logFile.length() > MAX_DISK_BYTES) {
                                logFile.writeText(currentSnapshot.takeLast(MAX_LOG_CHARS))
                            }
                        }
                    }
                }
            }
        }
    }

    fun removeIssue(issueId: String) {
        synchronized(issueLock) {
            // Invalidate the startup snapshot so an issue removed during initial disk loading
            // cannot be merged back into the active pending-issues list.
            issueGeneration++
            _pendingIssues.value = _pendingIssues.value.filterNot { it.id == issueId }
            saveIssuesToDisk()
        }
    }

    private fun saveIssuesToDisk() {
        ioScope.launch {
            fileMutex.withLock {
                runCatching {
                    val currentIssues = synchronized(issueLock) { _pendingIssues.value }
                    issuesFile.parentFile?.mkdirs()
                    writeIssuesFile(currentIssues)
                }
            }
        }
    }

    private fun writeIssuesFile(issues: List<DiagnosticIssueReport>) {
        issuesFile.parentFile?.mkdirs()
        val jsonArray = JSONArray()
        issues.forEach { issue ->
            val obj = JSONObject().apply {
                put("id", issue.id)
                put("timestamp", issue.timestamp)
                put("source", issue.source)
                put("exactLocation", issue.exactLocation)
                put("exceptionClass", issue.exceptionClass)
                put("message", issue.message)
                put("stackTrace", issue.stackTrace)
                put("deviceSummary", issue.deviceSummary)
            }
            jsonArray.put(obj)
        }
        issuesFile.writeText(jsonArray.toString())
    }

    fun clear() {
        val clearedLogGeneration = synchronized(lock) {
            logGeneration++
            inMemoryBuffer.setLength(0)
            _logs.value = ""
            logGeneration
        }
        val clearedIssueGeneration = synchronized(issueLock) {
            issueGeneration++
            _pendingIssues.value = emptyList()
            issueGeneration
        }
        ioScope.launch {
            fileMutex.withLock {
                runCatching {
                    val logsStillCleared = synchronized(lock) {
                        logGeneration == clearedLogGeneration && inMemoryBuffer.isEmpty()
                    }
                    if (logsStillCleared && logFile.exists()) logFile.delete()
                    val issuesStillCleared = synchronized(issueLock) {
                        issueGeneration == clearedIssueGeneration && _pendingIssues.value.isEmpty()
                    }
                    if (issuesStillCleared && issuesFile.exists()) issuesFile.delete()
                }
            }
        }
    }

    fun release() {
        ioScope.cancel()
    }

    internal suspend fun snapshotForExport(): String {
        // Wait for the persisted history to be merged before taking one in-memory snapshot.
        // Do not concatenate disk + memory: runtime entries may already be in both.
        initialLoadComplete.await()
        return synchronized(lock) { inMemoryBuffer.toString() }
    }

    suspend fun exportTo(context: Context, uri: android.net.Uri) {
        val snapshot = snapshotForExport()
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
            it.write(snapshot)
        } ?: error("No se pudo exportar el archivo de diagnóstico")
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date())

    companion object {
        const val FILE_NAME = "plexoh_diagnostico.txt"
        const val ISSUES_FILE_NAME = "plexoh_pending_issues.json"
        private const val KEY_ENABLED = "detailed_enabled"
        private const val MAX_LOG_CHARS = 256_000
        private const val MAX_DISK_BYTES = 512_000L

        @Volatile
        private var instance: DiagnosticLogger? = null

        fun record(source: String, message: String, error: Throwable? = null) {
            instance?.log(source, message, error)
        }
    }
}
