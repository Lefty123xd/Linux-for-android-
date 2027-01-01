package com.crostini.app

import android.app.Application
import java.io.File

class CrostiniApp : Application() {

    /** Where the Linux rootfs lives: app-private storage, never /sdcard, never system. */
    val rootfsDir: File by lazy { File(filesDir, "rootfs") }

    val isRootfsInstalled: Boolean
        get() = File(rootfsDir, "bin/sh").exists()

    override fun onCreate() {
        super.onCreate()
        rootfsDir.mkdirs()
    }
}
