package com.crostini.app

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var actionButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        progressBar = findViewById(R.id.progressBar)
        actionButton = findViewById(R.id.actionButton)

        checkRootAndState()
    }

    private fun checkRootAndState() {
        lifecycleScope.launch {
            statusText.text = getString(R.string.checking_root)
            val rooted = withContext(Dispatchers.IO) { RootManager.get().open() }

            if (!rooted) {
                statusText.text = getString(R.string.no_root_found)
                actionButton.isEnabled = false
                return@launch
            }

            val app = application as CrostiniApp
            if (app.isRootfsInstalled) {
                statusText.text = getString(R.string.rootfs_ready)
                actionButton.text = getString(R.string.open_app_drawer)
                actionButton.setOnClickListener {
                    startActivity(Intent(this@MainActivity, AppDrawerActivity::class.java))
                }
            } else {
                statusText.text = getString(R.string.rootfs_not_installed)
                actionButton.text = getString(R.string.install_linux)
                actionButton.setOnClickListener { startInstall() }
            }
        }
    }

    private fun startInstall() {
        actionButton.isEnabled = false
        progressBar.visibility = ProgressBar.VISIBLE

        lifecycleScope.launch {
            val app = application as CrostiniApp
            val installer = RootfsInstaller(RootManager.get(), app.rootfsDir)

            withContext(Dispatchers.IO) {
                installer.install { progress ->
                    runOnUiThread { renderProgress(progress) }
                }
            }
        }
    }

    private fun renderProgress(progress: RootfsInstaller.Progress) {
        when (progress) {
            is RootfsInstaller.Progress.Downloading -> {
                statusText.text = getString(R.string.downloading_fmt, progress.percent)
                progressBar.progress = progress.percent
            }
            is RootfsInstaller.Progress.Extracting ->
                statusText.text = getString(R.string.extracting)
            is RootfsInstaller.Progress.SettingUpMounts ->
                statusText.text = getString(R.string.setting_up_mounts)
            is RootfsInstaller.Progress.Done -> {
                statusText.text = getString(R.string.rootfs_ready)
                progressBar.visibility = ProgressBar.GONE
                actionButton.isEnabled = true
                actionButton.text = getString(R.string.open_app_drawer)
                actionButton.setOnClickListener {
                    startActivity(Intent(this@MainActivity, AppDrawerActivity::class.java))
                }
            }
            is RootfsInstaller.Progress.Failed -> {
                statusText.text = getString(R.string.install_failed_fmt, progress.reason)
                progressBar.visibility = ProgressBar.GONE
                actionButton.isEnabled = true
            }
        }
    }
}
