package com.crostini.app

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lists launchable apps found inside the chroot's .desktop files — this is
 * the "app drawer" the project asked for, equivalent to Crostini's Linux
 * apps folder. Phase 2 (Wayland compositor) is what makes tapping one of
 * these actually show a GPU-accelerated window instead of just a log dump.
 */
class AppDrawerActivity : AppCompatActivity() {

    private val entries = mutableListOf<DesktopEntry>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_drawer)

        val listView = findViewById<ListView>(R.id.appListView)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        listView.adapter = adapter

        listView.setOnItemClickListener { _, _, position, _ ->
            launchEntry(entries[position])
        }

        scanDesktopEntries()
    }

    private fun scanDesktopEntries() {
        lifecycleScope.launch {
            val app = application as CrostiniApp
            val root = RootManager.get()

            val output = withContext(Dispatchers.IO) {
                val dirs = listOf(
                    "${app.rootfsDir.absolutePath}/usr/share/applications",
                    "${app.rootfsDir.absolutePath}/usr/local/share/applications",
                    "${app.rootfsDir.absolutePath}/root/.local/share/applications"
                )
                val find = dirs.joinToString(" ") { "'$it'" }
                // Print each file's content separated by a NUL-safe marker.
                root.exec("for f in $find/*.desktop; do [ -f \"\$f\" ] && echo '---ENTRY---' && cat \"\$f\"; done 2>/dev/null")
            }

            entries.clear()
            output.split("---ENTRY---").forEach { chunk ->
                DesktopEntry.parse(chunk)?.let { if (!it.noDisplay) entries.add(it) }
            }

            adapter.clear()
            if (entries.isEmpty()) {
                adapter.add(getString(R.string.no_apps_found))
            } else {
                adapter.addAll(entries.map { it.name })
            }
        }
    }

    private fun launchEntry(entry: DesktopEntry) {
        lifecycleScope.launch {
            val app = application as CrostiniApp
            val launcher = ChrootLauncher(this@AppDrawerActivity, RootManager.get())

            val result = withContext(Dispatchers.IO) {
                // NOTE: no DISPLAY / WAYLAND_DISPLAY set yet — see SessionActivity.
                // GUI apps will currently fail to open a display; this wiring
                // becomes a real window once the phase-2 compositor lands.
                launcher.launch(
                    rootfsDir = app.rootfsDir,
                    workdir = "/root",
                    command = entry.exec.split(" ").filter { it.isNotBlank() },
                    env = mapOf(
                        "DISPLAY" to ":0",
                        "WAYLAND_DISPLAY" to "wayland-0"
                    )
                )
            }
            Toast.makeText(this@AppDrawerActivity, getString(R.string.launch_result_fmt, entry.name), Toast.LENGTH_SHORT).show()
            android.util.Log.d("ChrootLaunch", "launch ${entry.name} -> $result")
        }
    }
}
