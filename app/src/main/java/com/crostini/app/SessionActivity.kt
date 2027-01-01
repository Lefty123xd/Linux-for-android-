package com.crostini.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * PLACEHOLDER for phase 2: this is where the Wayland compositor surface
 * lives. Plan (not yet implemented in this scaffold):
 *
 *  1. A GLSurfaceView (or SurfaceView) hosts a minimal Wayland compositor
 *     written in C/C++ (e.g. using wlroots, cross-compiled for Android/
 *     Bionic) that renders composited client buffers straight into this
 *     view's Surface via EGL — this is the direct-GPU-access path, no VM,
 *     no virtio-gpu, no network protocol in between.
 *  2. The compositor listens on a UNIX socket inside the chroot's /tmp
 *     (bind-mounted so both sides can see it) and sets WAYLAND_DISPLAY to
 *     point at it before ChrootLauncher execs the target app.
 *  3. For the app's rendering to actually reach the real GPU, the rootfs
 *     needs Mesa (or the vendor's proprietary EGL/GLES libs) bind-mounted in
 *     from the host — which exact paths depends on the phone's SoC
 *     (Exynos/Snapdragon vendor partitions differ), so this step is
 *     necessarily device-specific and will need to be probed at runtime.
 *
 * Until this exists, ChrootLauncher-started GUI apps will fail to connect to
 * a display. Headless/CLI apps (the other half of "Crostini-like") already
 * work end-to-end with the current scaffold.
 */
class SessionActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Intentionally minimal until the compositor piece is built.
    }
}
