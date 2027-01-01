package com.crostini.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Foreground service so the rootfs download/extract survives the user
 * switching away from MainActivity. MainActivity currently drives the
 * install in-process via lifecycleScope for simplicity in this scaffold;
 * wire this service in once you want installs to keep going in the
 * background (swap the lifecycleScope.launch in MainActivity for
 * startService + a progress broadcast/LiveData from here).
 */
class RootfsInstallService : Service() {

    private val channelId = "crostini_install"

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            channelId, "Linux install", NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.installing_linux))
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .build()
        startForeground(1, notification)

        val app = application as CrostiniApp
        val installer = RootfsInstaller(RootManager.get(), app.rootfsDir)
        Thread {
            installer.install { /* TODO: broadcast progress / update notification */ }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }.start()

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
