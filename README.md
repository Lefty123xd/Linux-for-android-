# Crostini-for-Android — v0.1 scaffold

A standalone Android app (no Termux dependency anywhere) that installs a real
Linux rootfs into a chroot using root, and is meant to grow into a
Crostini-like "Linux apps" experience with a GPU-accelerated app drawer.

## What works right now

- Root check via a persistent `su` shell (`RootManager`)
- Downloads and extracts an Alpine Linux arm64 rootfs into the app's private
  storage, sets up bind-mounted `/proc /sys /dev`, and a `resolv.conf`
  (`RootfsInstaller`)
- A native `chroot_launcher` binary (compiled via NDK/CMake) that does
  `unshare(CLONE_NEWNS)` + `chroot()` + `execve()` as root, invoked from
  Kotlin via a single `su -c` call (`ChrootLauncher`)
- Scans the chroot's `/usr/share/applications/*.desktop` files and lists them
  as an "app drawer" (`AppDrawerActivity`, `DesktopEntry`)
- Launching a CLI/headless program from that list already works end-to-end

## What does NOT work yet

- **GUI apps have no display to draw into.** Tapping a GUI app's `.desktop`
  entry will currently fail at the point it tries to open a display. See the
  long comment in `SessionActivity.kt` for the concrete plan: a Wayland
  compositor rendering into a `GLSurfaceView` via EGL, with Mesa/vendor GPU
  libraries bind-mounted into the rootfs from the host. This is genuinely the
  hardest remaining piece and is device-specific (Exynos vs. Snapdragon GPU
  driver paths differ).
- No per-app sandboxing/permissions UI, no resizing/multi-window, no app
  icons (just names) yet.
- `RootfsInstallService` is a stub — installs currently run in `MainActivity`
  via a coroutine, not truly backgrounded.

## Building — no laptop, no Android Studio

This repo includes `.github/workflows/build-apk.yml`, which builds a debug
APK in GitHub's cloud and hands you a downloadable artifact. Everything
below can be done from your phone's browser:

```
1. On github.com, create a new empty repository (no README/gitignore).
2. Open that repo's "Code" tab -> "Codespaces" -> "Create codespace on main".
   This opens a full Linux terminal in your browser — it's a throwaway cloud
   machine, not your laptop and not Android Studio.
3. In the Codespace, drag-and-drop CrostiniAndroid.zip into the file
   explorer sidebar to upload it, then in the terminal:
       unzip CrostiniAndroid.zip
       mv CrostiniAndroid/* CrostiniAndroid/.github .
       rmdir CrostiniAndroid
       git add -A
       git commit -m "initial scaffold"
       git push
4. Go to the repo's "Actions" tab. The "Build APK" workflow runs
   automatically on that push (takes a few minutes the first time — it's
   installing the Android SDK components fresh).
5. When it finishes, open the run and download the "crostini-debug-apk"
   artifact — that's a zip containing app-debug.apk. Download it straight to
   your phone and open it to install (you'll need "install unknown apps"
   allowed for your browser/Files app).
6. On first launch it will ask `su` for root — grant it.
7. Tap "Install Linux" (downloads ~3 MB Alpine minirootfs over the network).
8. Tap "Open Linux Apps" — CLI tools you `apk add` inside will show up once
   they ship a .desktop file; most base-Alpine packages don't, so for a first
   test, `apk add nano` and just confirm root/chroot/exec works via Logcat,
   then iterate toward phase 2 (the compositor) for real GUI apps.
```

If you ever do get access to a machine with Android Studio, you can of
course just open the folder there instead — the workflow file doesn't get
in the way of that.

## Safety notes this scaffold respects

- Nothing here flashes, modifies, or reads `/system`, `/vendor`, the boot
  image, or recovery — every mount/chroot operation targets only files under
  this app's own private storage.
- No bootloader unlock, no custom recovery, no modified boot image — it only
  calls `su`, using the root you already obtained via the kernel exploit.
