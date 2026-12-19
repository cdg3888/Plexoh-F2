package com.cdgapp.plexoh

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.cdgapp.plexoh.data.preferences.PlexohPreferences
import com.cdgapp.plexoh.ui.navigation.PlexohApp
import com.cdgapp.plexoh.ui.state.PlexohActivityCoordinator
import com.cdgapp.plexoh.ui.theme.PlexohTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var activityCoordinator: PlexohActivityCoordinator

    @Inject
    lateinit var preferences: PlexohPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNavigationIntent(intent)

        lifecycleScope.launch {
            activityCoordinator.pipEnterRequestCounter.drop(1).collect {
                enterPlexohPipMode()
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lifecycleScope.launch {
                combine(
                    activityCoordinator.canEnterPipOnLeave,
                    activityCoordinator.pipAspectRatio
                ) { canEnter, _ -> canEnter }.collect { canEnter ->
                    runCatching {
                        setPictureInPictureParams(
                            if (canEnter) {
                                buildPipParams(autoEnter = true)
                            } else {
                                buildPipParams(autoEnter = false)
                            }
                        )
                    }
                }
            }
        }

        setContent {
            PlexohTheme {
                PlexohApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        activityCoordinator.onAppForegrounded()
        checkPendingAppUpdateToast()
    }

    private fun checkPendingAppUpdateToast() {
        val pendingVersion = preferences.state.value.pendingAppUpdateToastVersion
        if (pendingVersion.isNotBlank()) {
            val comparison = com.cdgapp.plexoh.data.update.AppReleaseVersion.compare(pendingVersion, BuildConfig.VERSION_NAME) ?: 0
            if (comparison > 0) {
                android.widget.Toast.makeText(
                    this,
                    "Nueva versión de Plexoh (v$pendingVersion) disponible en Ajustes",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
            preferences.setPendingAppUpdateToastVersion("")
        }
    }

    override fun onStop() {
        super.onStop()
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode
        if (!isChangingConfigurations && !inPip) {
            activityCoordinator.onAppBackgrounded()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && activityCoordinator.canEnterPipOnLeave.value) {
            enterPlexohPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        activityCoordinator.setInPipMode(isInPictureInPictureMode)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPipParams(autoEnter: Boolean): PictureInPictureParams {
        val (w, h) = activityCoordinator.pipAspectRatio.value
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(w.coerceAtLeast(1), h.coerceAtLeast(1)))
        val sourceRect = Rect().apply { window.decorView.getGlobalVisibleRect(this) }
        if (!sourceRect.isEmpty) {
            builder.setSourceRectHint(sourceRect)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }

    private fun enterPlexohPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                enterPictureInPictureMode(
                    buildPipParams(autoEnter = activityCoordinator.canEnterPipOnLeave.value)
                )
            }
        }
    }

    private fun handleNavigationIntent(intent: Intent?) {
        val targetRoute = intent?.getStringExtra(EXTRA_TARGET_ROUTE) ?: return
        if (targetRoute.isNotBlank()) {
            activityCoordinator.requestNavigateToRoute(targetRoute)
            intent.removeExtra(EXTRA_TARGET_ROUTE)
        }
    }

    companion object {
        const val EXTRA_TARGET_ROUTE = "plexoh_target_route"
    }
}
