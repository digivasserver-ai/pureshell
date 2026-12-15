// PureShell - a Linux shell on Android with NO proot and NO ptrace.
//
// Why this exists: proot intercepts every syscall via ptrace to rewrite paths and
// fake root. That layer is a simulation, and in this lab it was also where an
// unexplained killer (signal 36) lived. This app execs real Android-native binaries
// directly through /system/bin/linker64, so there is no interception layer at all.
//
// Verified preconditions on the target device (Samsung S24 FE, Android 17/SDK 37; compileSdk 36):
//   /dev/kvm exists but SELinux denies it to shell  -> VM route is closed, hence this
//   /system/lib64/libc.so exports forkpty/openpty/login_tty -> the JNI PTY layer works
//   No VirtualizationService                                -> no AVF fallback

plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}