package com.cdgapp.plexoh.data.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cdgapp.plexoh.BuildConfig
import com.cdgapp.plexoh.MainActivity
import com.cdgapp.plexoh.data.preferences.PlexohPreferences
import com.cdgapp.plexoh.data.update.AppReleaseVersion
import com.cdgapp.plexoh.data.update.GitHubAppUpdateManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class AppUpdateCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val appUpdateManager: GitHubAppUpdateManager,
    private val preferences: PlexohPreferences
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val result = appUpdateManager.checkForUpdate()
        if (result.isFailure) {
            // Treat network/API errors as transient so WorkManager can retry instead
            // of silently recording a failed check as a successful one.
            return Result.retry()
        }
        preferences.recordAppUpdateCheckTimestamp()
        val update = result.getOrNull() ?: return Result.success()

        val comparison = AppReleaseVersion.compare(update.versionName, BuildConfig.VERSION_NAME) ?: 0
        val lastNotified = preferences.state.value.lastNotifiedAppVersion

        if (comparison > 0 && update.versionName != lastNotified) {
            preferences.setLastNotifiedAppVersion(update.versionName)
            preferences.setPendingAppUpdateToastVersion(update.versionName)
            showUpdateNotification(update.versionName)
        }

        return Result.success()
    }

    private fun showUpdateNotification(versionName: String) {
        val context = applicationContext
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Actualizaciones de Plexoh",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notificaciones de nuevas versiones de Plexoh"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        if (!canNotify) return

        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_TARGET_ROUTE, "settings")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_upload)
            .setContentTitle("Nueva actualización de Plexoh (v$versionName) disponible")
            .setContentText("Toca para descargar e instalar desde Ajustes")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "plexoh_updates"
        private const val NOTIFICATION_ID = 9002

        fun schedulePeriodicCheck(workManager: WorkManager) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(3, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                "plexoh_app_update_periodic_check",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
