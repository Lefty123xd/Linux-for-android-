cmake_minimum_required(VERSION 3.22.1)
project(crostini_native C)

# We build a real native EXECUTABLE (not a JNI .so loaded in-process), because
# this binary needs to run as root via `su -c`, and the app's own process is
# never root. Android's packager only ships files named lib*.so from
# jniLibs/<abi>/, so we deliberately name the executable output libchroot_launcher.so
# — it is still a normal ELF executable, just packaged/installed the way an .so is.
# At runtime we chmod +x the copy under applicationInfo.nativeLibraryDir and
# invoke it directly as a root subprocess (see ChrootLauncher.kt).

add_executable(chroot_launcher chroot_launcher.c)

set_target_properties(chroot_launcher PROPERTIES
    OUTPUT_NAME "chroot_launcher"
    SUFFIX ".so"
)

target_link_options(chroot_launcher PRIVATE -pie)
