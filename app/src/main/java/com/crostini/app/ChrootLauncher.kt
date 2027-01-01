package com.crostini.app

import android.content.Context
import java.io.File

/**
 * Invokes the native `chroot_launcher` executable as root. The launcher
 * itself lives in applicationInfo.nativeLibraryDir (packaged as
 * libchroot_launcher.so — see CMakeLists.txt for why), which is only
 * readable/executable by this app's uid and by root, never world-writable.
 */
class ChrootLauncher(private val context: Context, private val root: RootManager) {

    private val launcherBinary: String
        get() = File(context.applicationInfo.nativeLibraryDir, "libchroot_launcher.so").absolutePath

    /**
     * Launch [command] (already resolved, e.g. from a .desktop Exec= line)
     * inside the chroot. [env] are extra KEY=VALUE pairs beyond the
     * launcher's built-in PATH/HOME/TERM defaults — this is where you'd add
     * DISPLAY / WAYLAND_DISPLAY and the bind-mounted GPU driver paths once
     * the display-server piece (phase 2) exists.
     *
     * Returns the combined stdout/stderr of the launch (useful for the
     * scaffold's debug log; a later version should instead pipe this into
     * the session UI / a proper log view).
     */
    fun launch(rootfsDir: File, workdir: String, command: List<String>, env: Map<String, String>): String {
        if (!root.isRooted && !root.open()) {
            return "ERROR: su was denied (temporary root may have expired)"
        }

        val envFile = File(context.cacheDir, "launch_env_${System.currentTimeMillis()}.txt")
        envFile.writeText(env.entries.joinToString("\n") { "${it.key}=${it.value}" })

        val quotedCmd = command.joinToString(" ") { "'${it.replace("'", "'\\''")}'" }
        val shellCmd = buildString {
            append("chmod 755 '$launcherBinary'; ")
            append("'$launcherBinary' '${rootfsDir.absolutePath}' '$workdir' '${envFile.absolutePath}' -- $quotedCmd")
        }
        val result = root.exec(shellCmd)
        envFile.delete()
        return result
    }
}
