package dev.lab.pureshell

import android.content.Context
import android.os.Build
import java.io.File

/**
 * First-launch setup: unpack the bundled shell binary into the app's data
 * directory and make it executable.
 *
 * All binaries are built under the Apache License 2.0. No external GPL
 * dependencies are bundled.
 */
internal class Bootstrap(private val ctx: Context) {

    data class Paths(val binDir: File, val libDir: File, val prog: File, val sh: File)

    val linker: String = "/system/bin/linker64"

    /** Extract the shell binary once. Guarded by a stamp file. */
    fun prepare(): Paths {
        val root = File(ctx.filesDir, "root")
        val binDir = File(root, "bin").apply { mkdirs() }
        val libDir = File(root, "lib").apply { mkdirs() }
        val prog = File(binDir, "sh")
        val stamp = File(root, ".extracted")

        if (!stamp.exists() || !prog.exists()) {
            // ABI-aware asset: x86_64 emulators get bin/x86_64/sh; ARM64
            // devices keep the historical bin/sh. Fall back to bin/sh if the
            // ABI-specific asset is absent from this build.
            val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: ""
            val abiAsset = when (primaryAbi) {
                "x86_64" -> "bin/x86_64/sh"
                "x86" -> "bin/x86/sh"
                "armeabi-v7a" -> "bin/armeabi-v7a/sh"
                else -> null
            }
            val asset = if (abiAsset != null) {
                try { ctx.assets.open(abiAsset).close(); abiAsset }
                catch (_: Exception) { "bin/sh" }
            } else "bin/sh"
            extract(asset, prog)
        }
        prog.setExecutable(true, false)
        return Paths(binDir, libDir, prog, File(binDir, "sh"))
    }

    private fun extract(asset: String, dest: File) {
        ctx.assets.open(asset).use { input ->
            dest.outputStream().use { out -> input.copyTo(out) }
        }
        dest.setExecutable(true, false)
        dest.setReadable(true, false)
    }

    /**
     * Environment for the child process. PATH points at our bin dir first so
     * the applet symlinks win, then /system/bin so Android tools remain
     * reachable.
     */
    /**
     * Environment for the SYSTEM shell mode: Android's own mksh (/system/bin/sh, MirOS
     * licence) with the platform's toybox applets. Deliberately no LD_LIBRARY_PATH into
     * our bundled lib dir - this mode must not load the BusyBox libraries at all, which
     * is what makes its execution path free of bundled GPL code.
     */
    fun systemEnv(home: File, term: String = "xterm-256color"): Array<String> = arrayOf(
        "PATH=/system/bin:/system/xbin",
        "HOME=${home.absolutePath}",
        "PWD=${home.absolutePath}",
        "TMPDIR=${home.absolutePath}/tmp",
        "TERM=$term",
        "PS1=\\$ ",
        "LANG=C",
        "SHELL=/system/bin/sh",
        "ANDROID_DATA=/data",
        "EXTERNAL_STORAGE=/sdcard"
    )

    fun childEnv(home: File, libDir: File, term: String = "xterm-256color"): Array<String> = arrayOf(
        "PATH=${home.absolutePath}/bin:/system/bin:/system/xbin",
        "LD_LIBRARY_PATH=${libDir.absolutePath}",
        "HOME=${home.absolutePath}",
        "PWD=${home.absolutePath}",
        "TMPDIR=${home.absolutePath}/tmp",
        "TERM=$term",
        "PS1=\\u@\\h:\\w\\$ ",
        "LANG=C",
        "SHELL=${home.absolutePath}/bin/sh",
        "ANDROID_DATA=/data",
        "EXTERNAL_STORAGE=/sdcard",
        // Debug channel for the native child. After forkpty the child may only
        // make async-signal-safe calls, so it cannot log through JNI or liblog;
        // it appends markers here instead.
        "PURESHELL_TRACE=${home.absolutePath}/trace.log"
    )
}
