package com.crostini.app

import java.io.File
import java.net.URL

/**
 * Downloads and unpacks a minimal arm64 Linux rootfs, then prepares it for
 * chrooting. Alpine's official "minirootfs" is used as the default: it's a
 * few MB, arm64-musl, and has a real package manager (apk) so you can later
 * `apk add` a desktop environment, Mesa, etc. Swap ALPINE_URL for a Debian/
 * Ubuntu rootfs tarball if you'd rather have glibc + apt.
 *
 * None of this touches /system, /vendor, the boot image, or recovery — it is
 * entirely files under this app's own private storage. Root is needed only
 * to create device nodes and to chroot into it afterwards, not to install it.
 */
class RootfsInstaller(private val root: RootManager, private val rootfsDir: File) {

    companion object {
        // Pin a specific version; check alpinelinux.org for the current one.
        const val ALPINE_VERSION = "3.20.3"
        const val ALPINE_URL =
            "https://dl-cdn.alpinelinux.org/alpine/v3.20/releases/aarch64/" +
            "alpine-minirootfs-$ALPINE_VERSION-aarch64.tar.gz"
    }

    sealed class Progress {
        data class Downloading(val percent: Int) : Progress()
        object Extracting : Progress()
        object SettingUpMounts : Progress()
        object Done : Progress()
        data class Failed(val reason: String) : Progress()
    }

    fun install(onProgress: (Progress) -> Unit) {
        try {
            if (!root.isRooted && !root.open()) {
                onProgress(Progress.Failed("su was denied — temporary root may have expired; re-run your exploit and try again"))
                return
            }

            val tarball = File(rootfsDir.parentFile, "rootfs.tar.gz")
            downloadWithProgress(ALPINE_URL, tarball) { pct ->
                onProgress(Progress.Downloading(pct))
            }

            onProgress(Progress.Extracting)
            rootfsDir.mkdirs()
            // tar is present on stock Android (toybox); root is needed so that
            // device-file ownership (uid/gid from the tarball) is preserved.
            val extractOut = root.exec(
                "tar -xzf '${tarball.absolutePath}' -C '${rootfsDir.absolutePath}' && echo EXTRACT_OK"
            )
            if (!extractOut.contains("EXTRACT_OK")) {
                onProgress(Progress.Failed("extraction failed: $extractOut"))
                return
            }
            tarball.delete()

            onProgress(Progress.SettingUpMounts)
            setUpPseudoFilesystems()
            writeResolvConf()

            onProgress(Progress.Done)
        } catch (e: Exception) {
            onProgress(Progress.Failed(e.message ?: "unknown error"))
        }
    }

    /**
     * Bind-mount /proc, /sys, /dev and friends from the real system into the
     * rootfs so normal Linux programs (which expect them to exist) work.
     * These are bind mounts, not moves — nothing is taken away from the host.
     */
    private fun setUpPseudoFilesystems() {
        val r = rootfsDir.absolutePath
        val cmds = listOf(
            "mkdir -p $r/proc $r/sys $r/dev $r/dev/pts $r/tmp",
            "mountpoint -q $r/proc || mount -t proc proc $r/proc",
            "mountpoint -q $r/sys  || mount -o bind /sys $r/sys",
            "mountpoint -q $r/dev  || mount -o bind /dev $r/dev",
            "mountpoint -q $r/dev/pts || mount -o bind /dev/pts $r/dev/pts",
            "chmod 1777 $r/tmp"
        )
        cmds.forEach { root.exec("$it; echo done") }
    }

    private fun writeResolvConf() {
        val resolv = File(rootfsDir, "etc/resolv.conf")
        root.exec("mkdir -p '${resolv.parentFile?.absolutePath}'")
        root.exec("printf 'nameserver 8.8.8.8\\nnameserver 1.1.1.1\\n' > '${resolv.absolutePath}'")
    }

    private fun downloadWithProgress(urlStr: String, dest: File, onPercent: (Int) -> Unit) {
        val conn = URL(urlStr).openConnection()
        conn.connect()
        val total = conn.contentLengthLong
        var downloaded = 0L
        conn.getInputStream().use { input ->
            dest.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    output.write(buf, 0, n)
                    downloaded += n
                    if (total > 0) onPercent(((downloaded * 100) / total).toInt())
                }
            }
        }
    }

    /** Tears down the bind mounts. Call before deleting the rootfs, or on app exit. */
    fun teardownMounts() {
        val r = rootfsDir.absolutePath
        listOf("$r/dev/pts", "$r/dev", "$r/sys", "$r/proc").forEach {
            root.exec("umount '$it' 2>/dev/null; echo done")
        }
    }
}
