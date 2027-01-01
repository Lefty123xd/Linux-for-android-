/*
 * chroot_launcher — run as root (via `su -c`), never in-process in the app.
 *
 * Usage:
 *   chroot_launcher <rootfs-dir> <workdir-in-chroot> <env-file> -- <cmd> [args...]
 *
 * What it does, in order:
 *   1. unshare(CLONE_NEWNS)   — get a private mount namespace, so any further
 *      mount() calls here do NOT affect the real host namespace. (The bind
 *      mounts for /proc /sys /dev done by RootfsInstaller happen BEFORE this,
 *      in the shared namespace, precisely so they're visible to the chroot;
 *      this unshare only isolates what happens from this point on.)
 *   2. chroot(rootfs-dir) + chdir(workdir)
 *   3. Drop the supplementary/real/effective... actually we deliberately do
 *      NOT drop to an unprivileged uid here: Alpine/Debian userland mostly
 *      expects to run its init-less "just exec programs" model as whatever
 *      uid the .desktop Exec= line implies. If you want per-app non-root
 *      users, add a `sudo`/`su` package inside the rootfs and call that from
 *      the Exec= line instead of doing uid-dropping here.
 *   4. execve() the requested command with a clean environment loaded from
 *      env-file (one KEY=VALUE per line) plus a few fixed essentials.
 *
 * This never flashes, modifies, or reads anything under /system, /vendor,
 * /boot, or recovery — it only manipulates the *mount namespace of this one
 * process* and then execs inside it.
 */

#define _GNU_SOURCE
#include <sched.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/mount.h>

#define MAX_ENV 256

static char *read_env_file(const char *path, char *envp[], int *count) {
    FILE *f = fopen(path, "r");
    if (!f) return NULL;
    char line[1024];
    while (fgets(line, sizeof(line), f) && *count < MAX_ENV - 1) {
        size_t len = strlen(line);
        if (len && line[len - 1] == '\n') line[len - 1] = '\0';
        if (!*line) continue;
        envp[(*count)++] = strdup(line);
    }
    fclose(f);
    envp[*count] = NULL;
    return NULL;
}

int main(int argc, char *argv[]) {
    if (argc < 6 || strcmp(argv[4], "--") != 0) {
        fprintf(stderr,
            "usage: %s <rootfs-dir> <workdir> <env-file> -- <cmd> [args...]\n",
            argv[0]);
        return 2;
    }

    const char *rootfs = argv[1];
    const char *workdir = argv[2];
    const char *envfile = argv[3];
    char **cmd_argv = &argv[5];

    if (geteuid() != 0) {
        fprintf(stderr, "chroot_launcher: must run as root (invoke via su -c)\n");
        return 1;
    }

    // Step 1: private mount namespace for everything from here on.
    if (unshare(CLONE_NEWNS) != 0) {
        perror("unshare(CLONE_NEWNS)");
        return 1;
    }
    // Make our view of mounts private so later changes don't leak back out,
    // and vice versa nothing from the host leaks new mounts into us either.
    mount(NULL, "/", NULL, MS_PRIVATE | MS_REC, NULL);

    // Step 2: chroot + chdir.
    if (chroot(rootfs) != 0) {
        perror("chroot");
        return 1;
    }
    if (chdir(workdir) != 0) {
        // fall back to / inside the rootfs if the requested workdir is missing
        chdir("/");
    }

    // Step 3: build environment.
    char *envp[MAX_ENV];
    int n = 0;
    read_env_file(envfile, envp, &n);
    // Ensure the essentials exist even if the env file didn't set them.
    int has_path = 0, has_home = 0, has_term = 0;
    for (int i = 0; i < n; i++) {
        if (!strncmp(envp[i], "PATH=", 5)) has_path = 1;
        if (!strncmp(envp[i], "HOME=", 5)) has_home = 1;
        if (!strncmp(envp[i], "TERM=", 5)) has_term = 1;
    }
    if (!has_path && n < MAX_ENV - 1) envp[n++] = strdup("PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
    if (!has_home && n < MAX_ENV - 1) envp[n++] = strdup("HOME=/root");
    if (!has_term && n < MAX_ENV - 1) envp[n++] = strdup("TERM=xterm-256color");
    envp[n] = NULL;

    // Step 4: exec.
    execve(cmd_argv[0], cmd_argv, envp);
    perror("execve");
    return 1;
}
