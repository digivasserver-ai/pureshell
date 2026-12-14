package dev.lab.pureshell

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import java.io.File

/**
 * Interactive privileged shell session backed by PrivClient's Shizuku
 * newProcess. Streams are pipes (RemoteProcess has no tty): no winsize,
 * no job control, no Ctrl-C line discipline — Ctrl-C byte (0x03) is just
 * data to the shell, which mksh-as-pipe ignores. Labelled as such in the UI.
 * The normal PTY session (bundled/system) remains the real terminal.
 */
class PrivSession(
    private val ctx: Context,
    private val onUpdate: () -> Unit,
    private val onExit: (code: Int, signal: Int) -> Unit
) {
    val emu = TerminalEmulator(80, 24)
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    private var proc: PrivClient.RemoteProc? = null
    private var stdinStream: ParcelFileDescriptor.AutoCloseOutputStream? = null
    private val writeLock = Any()

    fun start() {
        running = true
        feedText("priv: attaching to Shizuku (shell uid)...\r\n")
        Thread {
            val ok = PrivClient.ensureAttached(ctx, ctx.filesDir)
            if (!ok || !running) {
                feedText("priv: attach FAILED - see priv_test.log\r\n")
                running = false
                main.post { onExit(-1, 0) }
                return@Thread
            }
            val home = ctx.filesDir.absolutePath
            val env = arrayOf(
                "PATH=/system/bin:/system/xbin",
                "HOME=$home", "PWD=$home", "TMPDIR=$home/tmp",
                "TERM=xterm-256color", "PS1=\$ ", "SHELL=/system/bin/sh"
            )
            val rp = PrivClient.spawnRemote(arrayOf("/system/bin/sh", "-l"), env, home)
            if (rp == null || !running) {
                feedText("priv: spawn FAILED - see priv_test.log\r\n")
                running = false
                main.post { onExit(-1, 0) }
                return@Thread
            }
            proc = rp
            stdinStream = ParcelFileDescriptor.AutoCloseOutputStream(rp.stdin)
            feedText("priv: shell-uid session live (pipe streams, no tty)\r\n")
            startReader(rp.stdout)
            startReader(rp.stderr)
            val exit = PrivClient.waitExit(rp.binder, 86400)
            if (running) {
                running = false
                main.post { onExit(exit, 0) }
            }
        }.start()
    }

    private fun startReader(pfd: ParcelFileDescriptor) {
        Thread {
            try {
                val input = ParcelFileDescriptor.AutoCloseInputStream(pfd)
                val buf = ByteArray(8192)
                while (running) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    try { File(ctx.filesDir, "pty_raw.log").appendBytes(buf.copyOf(n)) } catch (_: Exception) {}
                    synchronized(emu) { emu.feed(buf, n) }
                    main.post(onUpdate)
                }
            } catch (_: Exception) {}
        }.start()
    }

    private fun feedText(s: String) {
        val b = s.toByteArray(Charsets.UTF_8)
        synchronized(emu) { emu.feed(b, b.size) }
        main.post(onUpdate)
    }

    fun input(bytes: ByteArray) {
        val stream = stdinStream ?: return
        synchronized(writeLock) {
            try { stream.write(bytes); stream.flush() } catch (_: Exception) {}
        }
    }

    fun stop() {
        running = false
        proc?.let { PrivClient.destroyRemote(it.binder) }
        try { stdinStream?.close() } catch (_: Exception) {}
    }
}
