package io.github.muserooms.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.util.Log
import io.github.muserooms.R
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.ui.MainActivity

class MuseRoomsService : Service() {
    override fun dump(fd: java.io.FileDescriptor, writer: java.io.PrintWriter, args: Array<out String>) {
        CallDiagnostics.snapshot().forEach { writer.println(it) }
        MuseRoomsRuntime.ancsDump().forEach { writer.println(it) }
    }

    companion object {
        const val CHANNEL_ID = "muserooms_resident"
        /** The channel before the app was renamed: removed so the settings show one. */
        private const val LEGACY_CHANNEL_ID = "echomuse_resident"
        const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, MuseRoomsService::class.java)
            context.startForegroundService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        toForeground()
        MuseRoomsRuntime.initialize(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Started again once the microphone is allowed or the screen is open: it may be used from then on.
        toForeground()
        MuseRoomsRuntime.initialize(this)
        MuseRoomsRuntime.refreshPermissions()
        return START_STICKY
    }

    /**
     * From Android 14 on, a service that names the microphone stops the app when the microphone is not allowed yet,
     * or when nothing of the app is on the screen, as after a boot.
     */
    private fun toForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return startForeground(NOTIFICATION_ID, notification)
        val special = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        val allowed = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (allowed && runCatching { startForeground(NOTIFICATION_ID, notification, special or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) }
                .onFailure { Log.i("MuseRooms", "the service waits for the microphone: ${it.javaClass.simpleName}") }.isSuccess) return
        startForeground(NOTIFICATION_ID, notification, special)
    }

    override fun onDestroy() {
        MuseRoomsRuntime.closeSoundPlayer()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        createNotificationChannel()
        if (android.os.Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification())
        }
        MuseRoomsRuntime.onConfigurationChanged()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notif_content_text))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }
}
