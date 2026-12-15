package dev.lab.pureshell

import android.content.Context
import android.os.Build
import java.io.File
import java.security.MessageDigest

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

    /**
     * Extract the shell binary when the packaged asset differs from the one on
     * disk.
     *
     * The stamp records a fingerprint of the ASSET, not merely "this was
     * extracted once". An earlier version wrote a bare marker, so reinstalling
     * an updated APK kept the previous `sh` on disk forever (`stamp.exists()
     * && prog.exists()` stayed true across every update). The app then ran a
     * stale shell behind a current package - observed on device 2026-12-13:
     * APK asset 32,136 bytes, extracted binary still 11,144 bytes.
     */
    fun prepare(): Paths {
        val root = File(ctx.filesDir, "root")
        val binDir = File(root, "bin").apply { mkdirs() }
        val libDir = File(root, "lib").apply { mkdirs() }
        val prog = File(binDir, "sh")
        val stamp = File(root, ".extracted")

        val asset = selectAsset()
        val wanted = assetFingerprint(asset)
        val current = if (stamp.exists()) {
            try { stamp.readText().trim() } catch (_: Exception) { "" }
        } else ""

        if (!prog.exists() || current != wanted) {
            extract(asset, prog)
            // A partial write only costs one extra extraction on next launch.
            stamp.writeText(wanted)
        }
        prog.setExecutable(true, false)
        return Paths(binDir, libDir, prog, File(binDir, "sh"))
    }

    /**
     * ABI-aware asset: x86_64 emulators get bin/x86_64/sh; ARM64
     * devices use the historical bin/sh. Fall back to bin/sh if the
     * ABI-specific asset is absent from this build.
     */
    private fun selectAsset(): String {
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: ""
        val abiAsset = when (primaryAbi) {
            "x86_64" -> "bin/x86_64/sh"
            "x86" -> "bin/x86/sh"
            "armeabi-v7a" -> "bin/armeabi-v7a/sh"
            else -> null
        }
        return if (abiAsset != null) {
            try { ctx.assets.open(abiAsset).close(); abiAsset }
            catch (_: Exception) { "bin/sh" }
        } else "bin/sh"
    }

    /** SHA-256 + byte count of the packaged asset. */
    private fun assetFingerprint(asset: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var size = 0L
        ctx.assets.open(asset).use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
                size += n
            }
        }
        val hex = md.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return "$hex:$size"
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
