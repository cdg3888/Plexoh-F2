package com.cdgapp.plexoh.karaoke

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.work.WorkInfo
import com.cdgapp.plexoh.karaoke.data.worker.KaraokeJobUiItem
import com.cdgapp.plexoh.ui.screens.home.HomeHeader
import com.cdgapp.plexoh.ui.screens.home.KaraokeTasksDialog
import com.cdgapp.plexoh.ui.theme.PlexohTheme
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class KaraokeUiResumptionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeHeaderShowsActiveTaskBadgeAndOpensDialogWhenReturningToScreen() {
        var openedTasks = false

        composeRule.setContent {
            PlexohTheme {
                HomeHeader(
                    isAdBlockEnabled = true,
                    activeKaraokeCount = 1,
                    onOpenKaraokeTasks = { openedTasks = true },
                    onOpenShield = {},
                    onOpenThemes = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_karaoke_tasks_button").assertIsDisplayed()
        composeRule.onNodeWithText("1").assertIsDisplayed()

        composeRule.onNodeWithTag("home_karaoke_tasks_button").performClick()
        composeRule.waitForIdle()
        assertTrue(openedTasks)
    }

    @Test
    fun homeHeaderHidesTaskButtonWhenNoActiveTasksExist() {
        composeRule.setContent {
            PlexohTheme {
                HomeHeader(
                    isAdBlockEnabled = false,
                    activeKaraokeCount = 0,
                    onOpenKaraokeTasks = {},
                    onOpenShield = {},
                    onOpenThemes = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_karaoke_tasks_button").assertDoesNotExist()
    }

    @Test
    fun karaokeTasksDialogDisplaysResumedProgressAndTriggersCancellationAndPrune() {
        val activeId = UUID.randomUUID()
        val failedId = UUID.randomUUID()
        var cancelledId: UUID? = null
        var pruned = false

        val activeTask = KaraokeJobUiItem(
            id = activeId,
            title = "Canción en Progreso",
            stage = "Separando voces con IA",
            progress = 64,
            state = WorkInfo.State.RUNNING
        )
        val failedTask = KaraokeJobUiItem(
            id = failedId,
            title = "Canción Fallida",
            stage = "Falló",
            progress = 0,
            state = WorkInfo.State.FAILED,
            errorMessage = "El proceso anterior se interrumpió al cerrarse la aplicación."
        )

        composeRule.setContent {
            PlexohTheme {
                KaraokeTasksDialog(
                    activeKaraokeTasks = listOf(activeTask),
                    failedKaraokeTasks = listOf(failedTask),
                    onCancelTask = { cancelledId = it },
                    onPruneFailed = { pruned = true },
                    onOpenKaraokeStudio = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Canción en Progreso").assertIsDisplayed()
        composeRule.onNodeWithText("Separando voces con IA (64%)").assertIsDisplayed()
        composeRule.onNodeWithText("Canción Fallida (Falló)").assertIsDisplayed()
        composeRule.onNodeWithText("El proceso anterior se interrumpió al cerrarse la aplicación.").assertIsDisplayed()

        composeRule.onNodeWithTag("karaoke_cancel_task_$activeId").performClick()
        composeRule.onNodeWithTag("karaoke_prune_failed_button").performClick()
        composeRule.waitForIdle()

        assertEquals(activeId, cancelledId)
        assertTrue(pruned)
    }

    @Test
    fun homeHeaderShowsFailedTaskBadgeWhenOnlyFailedTasksExist() {
        var openedTasks = false

        composeRule.setContent {
            PlexohTheme {
                HomeHeader(
                    isAdBlockEnabled = false,
                    activeKaraokeCount = 0,
                    failedKaraokeCount = 2,
                    onOpenKaraokeTasks = { openedTasks = true },
                    onOpenShield = {},
                    onOpenThemes = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_karaoke_tasks_button").assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()

        composeRule.onNodeWithTag("home_karaoke_tasks_button").performClick()
        composeRule.waitForIdle()
        assertTrue(openedTasks)
    }
}
