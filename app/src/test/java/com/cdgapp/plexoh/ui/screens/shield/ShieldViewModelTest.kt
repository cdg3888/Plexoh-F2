package com.cdgapp.plexoh.ui.screens.shield

import com.cdgapp.plexoh.domain.model.FilterUpdateResult
import com.cdgapp.plexoh.domain.model.ShieldDohMode
import com.cdgapp.plexoh.domain.model.ShieldProtectionMode
import com.cdgapp.plexoh.testutil.FakeMediaExtractorEngine
import com.cdgapp.plexoh.testutil.FakeShieldFilterProvider
import com.cdgapp.plexoh.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ShieldViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var shieldProvider: FakeShieldFilterProvider
    private lateinit var extractorEngine: FakeMediaExtractorEngine
    private lateinit var viewModel: ShieldViewModel

    @Before
    fun setUp() {
        shieldProvider = FakeShieldFilterProvider()
        extractorEngine = FakeMediaExtractorEngine()
        viewModel = ShieldViewModel(shieldProvider, extractorEngine)
    }

    @Test
    fun protectionModeAndDohChangesUpdateShieldConfig() = runTest {
        viewModel.applyProtectionMode(ShieldProtectionMode.STRICT)
        assertTrue(viewModel.shieldConfig.value.blockStrictNetwork)
        assertTrue(viewModel.shieldConfig.value.blockFingerprinting)

        viewModel.applyProtectionMode(ShieldProtectionMode.OFF)
        assertFalse(viewModel.shieldConfig.value.blockAds)

        viewModel.applyProtectionMode(ShieldProtectionMode.BALANCED)
        assertTrue(viewModel.shieldConfig.value.blockAds)
        assertFalse(viewModel.shieldConfig.value.blockStrictNetwork)

        viewModel.setDohMode(ShieldDohMode.ADGUARD_DOH)
        assertEquals(ShieldDohMode.ADGUARD_DOH, viewModel.shieldConfig.value.dohMode)
    }

    @Test
    fun allowlistManagementClearsInputAndEmitsFeedback() = runTest {
        viewModel.onManualAllowlistHostChange("  trusted.example  ")
        viewModel.addAllowlistHost()

        assertEquals(listOf("trusted.example"), viewModel.allowlistedHosts.value)
        assertEquals("", viewModel.uiState.value.manualAllowlistHost)
        assertEquals("Sitio agregado a lista blanca", viewModel.uiState.value.feedbackBanner)

        viewModel.removeAllowlistHost("trusted.example")
        assertTrue(viewModel.allowlistedHosts.value.isEmpty())

        viewModel.dismissBanner()
        assertNull(viewModel.uiState.value.feedbackBanner)
    }

    @Test
    fun customUrlAndExtractorUpdatesHandleSuccessAndFailureFeedback() = runTest {
        viewModel.onCustomFilterUrlChange("https://filters.example.com/list.txt")
        shieldProvider.nextUrlResult = Result.success(
            FilterUpdateResult(250, 10, "https://filters.example.com/list.txt", "Filtros cargados OK")
        )
        viewModel.updateFilterLists()

        assertEquals("https://filters.example.com/list.txt", shieldProvider.lastLoadedUrl)
        assertEquals("Filtros cargados OK", viewModel.uiState.value.feedbackBanner)

        viewModel.onCustomFilterUrlChange("")
        shieldProvider.nextAllListsResult = Result.failure(IllegalStateException("Sin red"))
        viewModel.updateFilterLists()
        assertEquals("Sin red", viewModel.uiState.value.feedbackBanner)

        extractorEngine.updateResult = Result.success("yt-dlp actualizado")
        viewModel.updateExtractorEngine()
        assertEquals("yt-dlp actualizado", viewModel.uiState.value.feedbackBanner)
    }
}
