package com.crostini.app

import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.util.UUID

/**
 * Thin wrapper around a single persistent `su` shell.
 *
 * We deliberately do NOT shell out to a fresh `su -c "..."` per command: on a
 * device running off a temporary kernel-exploit root (no daemon like
 * Magisk's su, no persistent grant), every `su` invocation re-triggers
 * whatever grants the exploit currently manages. Keeping one long-lived su
 * process and piping commands into its stdin is both faster and more
 * reliable, and is the same pattern Termux's own root tools use internally
 * (we are not using Termux, just the same well-understood technique).
 */
class RootManager private constructor() {

    private var process: Process? = null
    private var stdin: DataOutputStream? = null
    private var stdout: BufferedReader? = null

    val isRooted: Boolean
        get() = process != null

    /** Attempt to open a root shell. Returns true if `su` granted access. */
    @Synchronized
    fun open(): Boolean {
        if (process != null) return true
        return try {
            val p = ProcessBuilder("su")
                .redirectErrorStream(true)
                .start()
            stdin = DataOutputStream(p.outputStream)
            stdout = BufferedReader(InputStreamReader(p.inputStream))
            process = p

            // Sanity check: id should report uid=0
            val marker = UUID.randomUUID().toString()
            val out = exec("id; echo $marker")
            out.contains("uid=0") && out.contains(marker)
        } catch (e: Exception) {
            close()
            false
        }
    }

    /**
     * Run a shell command in the persistent root shell and return combined
     * stdout/stderr, blocking until the command's echoed end-marker appears.
     */
    @Synchronized
    fun exec(command: String): String {
        val si = stdin ?: return ""
        val so = stdout ?: return ""
        val marker = "__CROSTINI_DONE_${UUID.randomUUID()}__"
        si.writeBytes("$command\n")
        si.writeBytes("echo $marker\n")
        si.flush()

        val sb = StringBuilder()
        while (true) {
            val line = so.readLine() ?: break
            if (line == marker) break
            sb.append(line).append('\n')
        }
        return sb.toString()
    }

    @Synchronized
    fun close() {
        try {
            stdin?.writeBytes("exit\n")
            stdin?.flush()
        } catch (_: Exception) { }
        process?.destroy()
        process = null
        stdin = null
        stdout = null
    }

    companion object {
        @Volatile private var instance: RootManager? = null
        fun get(): RootManager =
            instance ?: synchronized(this) {
                instance ?: RootManager().also { instance = it }
            }
    }
}
