package dev.lab.pureshell

import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * Owns one shell session: the native PTY, the emulator, and the reader loop.
 *
 * Design note on why the reader is a thread and not a coroutine on Dispatchers.IO:
 * nativeRead() blocks in read(2) on a non-blocking master fd, so it returns EAGAIN when
 * idle rather than parking. A tight retry loop would spin the CPU. The thread therefore
 * sleeps briefly on EAGAIN, which is cheap and predictable on a phone.
 */
class ShellSession(
    private val ctx: Context,
    private val onUpdate: () -> Unit,
    private val onExit: (code: Int, signal: Int) -> Unit
) {

    private val main = Handler(Looper.getMainLooper())
    private val boot = Bootstrap(ctx)
    private val pty = PtyNative()

    lateinit var emu: TerminalEmulator
        private set

    @Volatile private var running = false
    private var readerThread: Thread? = null

    val isRunning: Boolean get() = running
    var spawnRc: Int = 0
        private set

    /**
     * Start a shell session.
     *
     * @param shellPath Optional override for the shell executable path. If null, uses
     *   the bundled busybox `sh` symlink from [boot.prepare()]. Pass
     *   `/system/bin/sh` to use the device's mksh shell instead.
     */
    fun start(rows: Int, cols: Int, shellPath: String? = null) {
        // System mode must not even UNPACK the bundled userland: no GPL bytes are
        // touched at runtime, not just not loaded. Bundled mode keeps the old path.
        val paths = if (shellPath == null) boot.prepare() else null
        File_paths.ensureTmp(ctx)

        emu = TerminalEmulator(cols, rows)
        running = true

        // -l only for the SYSTEM shell. The bundled PureShell shell has no login
        // flag: it treats "-l" as a script path, prints "-l: No such file or
        // directory" and exits 127 (VERIFIED 2026-12-18 via run-as: the same shell
        // runs a piped command fine with no args). -i was tried too (2026-12-13).
        val args = if (shellPath != null) arrayOf("-l") else arrayOf<String>()
        val rc: Int
        if (shellPath != null) {
            // System shell (/system/bin/sh = mksh, MirOS licence): exec it directly and
            // give it the SYSTEM environment. Deliberately no linker64 and no
            // LD_LIBRARY_PATH into our bundled lib dir - that is what keeps the
            // bundled GPL userland out of this execution path entirely.
            val env = boot.systemEnv(ctx.filesDir)
            rc = pty.spawn(shellPath, "", shellPath, args, env, rows, cols, directExec = true)
        } else {
            val p = paths!!  // non-null in this branch by construction
            val env = boot.childEnv(ctx.filesDir, p.libDir)
            rc = pty.spawn(boot.linker, p.libDir.absolutePath, p.sh.absolutePath, args, env, rows, cols)
        }
        if (rc <= 0) {
            running = false
            spawnRc = rc
            onExit(rc, 0)
            return
        }

        readerThread = Thread({ readLoop() }, "pty-reader").apply {
            isDaemon = true
            start()
        }
    }

    private fun readLoop() {
        val buf = ByteArray(8192)
        var eagain = 0
        while (running) {
            val n = try { pty.read(buf) } catch (_: Exception) { -1 }
            when {
                n > 0 -> {
                    eagain = 0
                    try { java.io.File(ctx.filesDir, "pty_raw.log").appendBytes(buf.copyOf(n)) } catch (_: Exception) {}
                    synchronized(emu) { emu.feed(buf, n) }
                    flushReplies()
                    main.post(onUpdate)
                    pty.poll()?.let { st ->
                        running = false
                        main.post { onExit(st[0], st[1]) }
                        return
                    }
                }
                n == 0 -> {
                    running = false
                    main.post { onExit(0, 0) }
                    return
                }
                else -> {
                    eagain++
                    if (eagain % 10 == 0) {
                        pty.poll()?.let { st ->
                            running = false
                            main.post { onExit(st[0], st[1]) }
                            return
                        }
                    }
                    try {
                        if (eagain < 100) Thread.sleep(5) else Thread.sleep(50)
                    } catch (_: InterruptedException) {
                        // Thread was interrupted (e.g., during stop()), exit gracefully
                        running = false
                        return
                    }
                }
            }
        }
    }

    private fun flushReplies() {
        val r = synchronized(emu) {
            if (emu.pendingReplies.isNotEmpty()) {
                val s = emu.pendingReplies.toString()
                emu.pendingReplies.setLength(0)
                s
            } else null
        }
        if (r != null) pty.write(r)
    }

    fun input(bytes: ByteArray) {
        try { pty.write(bytes) } catch (_: Exception) {}
    }

    fun input(s: String) = input(s.toByteArray(Charsets.UTF_8))

    fun resize(rows: Int, cols: Int) {
        if (pty.pid > 0) pty.resize(rows, cols)
    }

    fun stop() {
        running = false
        try { pty.close() } catch (_: Exception) {}
        readerThread?.interrupt()
        readerThread = null
    }
}

private object File_paths {
    fun ensureTmp(ctx: Context) {
        val t = java.io.File(ctx.filesDir, "tmp")
        if (!t.exists()) t.mkdirs()
    }
}
