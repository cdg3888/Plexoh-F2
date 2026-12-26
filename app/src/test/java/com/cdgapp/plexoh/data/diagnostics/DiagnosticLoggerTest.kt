package com.cdgapp.plexoh.data.diagnostics

import android.content.Context
import android.content.ContextWrapper
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DiagnosticLoggerTest {
    @Test
    fun logRedactsSecretsFromMemoryAndPersistedFile() {
        val context = isolatedContext()
        val logFile = File(context.filesDir, DiagnosticLogger.FILE_NAME)
        logFile.delete()
        val logger = DiagnosticLogger(context)

        try {
            logger.log("UnitTest", "Request https://example.com/video?access_token=private-token&quality=720")

            assertTrue(logger.logs.value.contains("quality=720"))
            assertFalse(logger.logs.value.contains("private-token"))
            awaitCondition {
                logFile.exists() && logFile.readText().contains("quality=720")
            }
            val persisted = logFile.readText()
            assertFalse(persisted.contains("private-token"))
            assertTrue(persisted.contains("access_token=[REDACTED]"))
        } finally {
            logger.release()
        }
    }

    @Test
    fun immediateExportSnapshotIncludesPersistedHistoryAndRuntimeLogsExactlyOnce() = runBlocking {
        val context = isolatedContext()
        val logFile = File(context.filesDir, DiagnosticLogger.FILE_NAME)
        logFile.writeText("persisted-history-entry\n")
        val logger = DiagnosticLogger(context)
        try {
            logger.log("UnitTest", "runtime-entry")
            val exported = logger.snapshotForExport()
            assertTrue(exported.contains("persisted-history-entry"))
            assertTrue(exported.contains("runtime-entry"))
            assertEquals(1, Regex("persisted-history-entry").findAll(exported).count())
            assertEquals(1, Regex("runtime-entry").findAll(exported).count())
        } finally {
            logger.release()
        }
    }

    @Test
    fun immediateExportSnapshotWaitsForInitialLoadAndIncludesNewEvents() = runBlocking {
        val context = isolatedContext()
        val logFile = File(context.filesDir, DiagnosticLogger.FILE_NAME)
        logFile.writeText("previous-session-entry\n")
        val logger = DiagnosticLogger(context)
        try {
            logger.log("UnitTest", "new-session-entry")
            val exported = logger.snapshotForExport()
            assertTrue(exported.contains("previous-session-entry"))
            assertTrue(exported.contains("new-session-entry"))
            assertEquals(1, Regex("previous-session-entry").findAll(exported).count())
            assertEquals(1, Regex("new-session-entry").findAll(exported).count())
        } finally {
            logger.release()
        }
    }

    @Test
    fun errorLogCreatesRedactedPendingIssue() {
        val context = isolatedContext()
        File(context.filesDir, DiagnosticLogger.ISSUES_FILE_NAME).delete()
        val logger = DiagnosticLogger(context)

        try {
            logger.log("UnitTest", "Failed request token=private-token", IllegalStateException("token=private-token"))

            val issue = logger.pendingIssues.value.first()
            assertEquals("UnitTest", issue.source)
            assertFalse(issue.message.contains("private-token"))
            assertFalse(issue.stackTrace.contains("private-token"))
        } finally {
            logger.release()
        }
    }

    @Test
    fun clearInvalidatesQueuedLogWrites() {
        val context = isolatedContext()
        val logFile = File(context.filesDir, DiagnosticLogger.FILE_NAME)
        logFile.delete()
        val logger = DiagnosticLogger(context)
        try {
            logger.log("UnitTest", "queued-before-clear")
            logger.clear()
            Thread.sleep(100)
            assertEquals("", logger.logs.value)
            assertTrue(!logFile.exists() || logFile.readText().isEmpty())
        } finally {
            logger.release()
        }
    }

    @Test
    fun clearDoesNotDeleteLogWrittenAfterClear() {
        val context = isolatedContext()
        val logFile = File(context.filesDir, DiagnosticLogger.FILE_NAME)
        val logger = DiagnosticLogger(context)
        try {
            logger.clear()
            logger.log("UnitTest", "written-after-clear")
            awaitCondition { logFile.exists() && logFile.readText().contains("written-after-clear") }
            assertTrue(logger.logs.value.contains("written-after-clear"))
        } finally {
            logger.release()
        }
    }

    @Test
    fun clearDoesNotDeleteIssueCreatedAfterClear() {
        val context = isolatedContext()
        val issuesFile = File(context.filesDir, DiagnosticLogger.ISSUES_FILE_NAME)
        val logger = DiagnosticLogger(context)
        try {
            logger.clear()
            logger.log("UnitTest", "issue-after-clear", IllegalStateException("after-clear"))
            awaitCondition {
                runCatching {
                    val issues = org.json.JSONArray(issuesFile.readText())
                    (0 until issues.length()).any {
                        issues.getJSONObject(it).optString("message").contains("issue-after-clear")
                    }
                }.getOrDefault(false)
            }
            assertTrue(logger.pendingIssues.value.any { it.message.contains("issue-after-clear") })
        } finally {
            logger.release()
        }
    }
    @Test
    fun removingIssuePersistsLatestIssueState() {
        val context = isolatedContext()
        val issuesFile = File(context.filesDir, DiagnosticLogger.ISSUES_FILE_NAME)
        issuesFile.delete()
        val logger = DiagnosticLogger(context)
        try {
            logger.log("UnitTest", "Failed request token=private-token", IllegalStateException("token=private-token"))
            val issueId = logger.pendingIssues.value.first().id
            logger.removeIssue(issueId)
            awaitCondition { logger.pendingIssues.value.none { it.id == issueId } }
            awaitCondition {
                runCatching { org.json.JSONArray(issuesFile.readText()).length() == 0 }.getOrDefault(false)
            }
        } finally {
            logger.release()
        }
    }

    private fun isolatedContext(): Context {
        val application = RuntimeEnvironment.getApplication()
        val directory = File(application.cacheDir, "diagnostic-test-" + UUID.randomUUID()).apply { mkdirs() }
        return object : ContextWrapper(application) {
            override fun getFilesDir(): File = directory
        }
    }

    private fun awaitCondition(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!condition() && System.nanoTime() < deadline) {
            Thread.sleep(10)
        }
        assertTrue("Condition was not satisfied within 5 seconds", condition())
    }
}
