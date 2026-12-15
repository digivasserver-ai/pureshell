package dev.lab.pureshell

import android.content.Context
import android.os.Looper
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Which shell executes a one-shot command.
 *
 * - [BUNDLED]: the Apache-2.0 shell shipped in this SDK. Small and auditable with
 *   no GPL; supports quoting, variables, arithmetic, substitution, `;` `&&` `||`,
 *   pipelines and redirection, parameter expansion, compound commands
 *   (`if`/`for`/`while`/`case`), functions, heredoc and `trap ... EXIT`
 *   (differential vs dash: 24/24, arm64-v8a). NOT job control, trap signals
 *   other than EXIT, or a `read` builtin. Unsupported constructs fail loudly.
 *   This is the default: an embedding app gets the Apache-2.0 shell out of the box.
 * - [SYSTEM]: the platform `/system/bin/sh` (mksh). Full POSIX syntax, present on
 *   every Android device. Opt in when a script needs full POSIX (job control etc.).
 */
enum class ShellMode { SYSTEM, BUNDLED }

/**
 * PureShell — Shell as a Capability for Android.
 *
 * Initialize once with an application context:
 *   PureShell.init(context)
 *
 * One-shot commands use separate stdout/stderr pipes. Interactive sessions
 * use a real PTY, whose streams are intentionally merged.
 */
object PureShell {

    /** Exit code returned when [runScript] reaches its timeout. */
    const val EXIT_TIMEOUT = 124

    /** Maximum stderr retained by [runStreaming]. */
    const val STDERR_CAP_BYTES = 64 * 1024

    /** Maximum characters buffered before a streaming line is delivered in fragments. */
    const val MAX_STREAM_LINE_CHARS = 64 * 1024

    /**
     * Maximum interactive write permitted from the main thread. This bounds,
     * but does not eliminate, possible PTY-buffer blocking.
     */
    const val MAX_MAIN_THREAD_WRITE_BYTES = 16 * 1024

    private const val STDERR_TRUNCATED_MARKER =
        "[pureshell: stderr truncated; showing last 64 KiB]\n"

    /** Stable public result type for one-shot commands. */
    data class ShellResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val durationMs: Long
    )

    /**
     * Result for streaming commands.
     *
     * This is deliberately not a [ShellResult]: stdout is delivered through
     * the callback and is not retained. Only the last 64 KiB of stderr is
     * retained, with [stderrTruncated] as the machine-readable signal.
     */
    data class StreamingResult(
        val exitCode: Int,
        val durationMs: Long,
        val stderrTail: String,
        val stderrTruncated: Boolean
    )

    @Volatile
    private var appContext: Context? = null

    private val drainExecutor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "pureshell-drain").apply { isDaemon = true }
    }

    /**
     * Initialize PureShell. Stores only the application context.
     *
     * @throws IllegalStateException if PureShell has already been initialized.
     */
    @Synchronized
    fun init(context: Context) {
        check(appContext == null) { "PureShell already initialized" }
        val applicationContext = context.applicationContext
        File(applicationContext.filesDir, "tmp").mkdirs()
        appContext = applicationContext
    }

    private fun initializedContext(): Context =
        appContext ?: throw IllegalStateException("PureShell.init(context) not called")

    private fun requireBackgroundThread(method: String) {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "PureShell.$method() blocks; call from a background thread"
        }
    }

    /**
     * Runs [command] synchronously and captures stdout and stderr separately.
     *
     * This captures the complete output in memory. Use [runStreaming] for
     * potentially large output. Must be called from a background thread.
     */
    fun run(command: String, shellMode: ShellMode = ShellMode.BUNDLED): ShellResult {
        requireBackgroundThread("run")
        val startNs = System.nanoTime()
        val outcome = execute(
            args = shellArgs(command, null, shellMode),
            timeoutMs = null,
            lineCallback = null,
            shellMode = shellMode
        )
        return ShellResult(
            exitCode = outcome.exitCode,
            stdout = outcome.stdout,
            stderr = outcome.stderr,
            durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
        )
    }

    /**
     * Streams stdout lines without retaining stdout.
     *
     * This is not “the same result as [run], but streaming”: it returns
     * [StreamingResult], whose stderr is limited to the last 64 KiB. Lines
     * longer than 64 KiB are delivered in fragments; concatenating the
     * fragments reconstructs each logical line without its newline. A final
     * unterminated line is delivered at EOF. The callback runs on a
     * background reader thread, so UI work must be posted elsewhere.
     *
     * Must be called from a background thread.
     */
    fun runStreaming(
        command: String,
        shellMode: ShellMode = ShellMode.BUNDLED,
        onLine: (String) -> Unit
    ): StreamingResult {
        requireBackgroundThread("runStreaming")
        val startNs = System.nanoTime()
        val outcome = execute(
            args = shellArgs(command, null, shellMode),
            timeoutMs = null,
            lineCallback = onLine,
            shellMode = shellMode
        )
        val prefix = if (outcome.stderrTruncated) STDERR_TRUNCATED_MARKER else ""
        return StreamingResult(
            exitCode = outcome.exitCode,
            durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs),
            stderrTail = prefix + outcome.stderr,
            stderrTruncated = outcome.stderrTruncated
        )
    }

    /**
     * Runs [script] with the selected shell ([ShellMode.BUNDLED] by default) and the supplied timeout.
     *
     * On timeout, returns [EXIT_TIMEOUT] and appends the marker
     * `[pureshell: timed out after <timeoutMs>ms; exit 124]` to stderr.
     * A legitimate child exit code of 124 is indistinguishable by code alone;
     * check stderr for that marker to distinguish a timeout.
     *
     * Descendant termination is best-effort: detached or double-forked
     * descendants may escape. Per-child memory limits are not enforced.
     * Must be called from a background thread.
     */
    fun runScript(
        script: String,
        timeoutMs: Long = 30_000,
        shellMode: ShellMode = ShellMode.BUNDLED
    ): ShellResult {
        requireBackgroundThread("runScript")
        require(timeoutMs > 0) { "timeoutMs must be positive" }

        val context = initializedContext()
        val scriptFile = File(context.cacheDir, "pureshell-script-${System.nanoTime()}.sh")
        val startNs = System.nanoTime()
        try {
            scriptFile.writeText(script, Charsets.UTF_8)
            val outcome = execute(
                args = shellArgs(null, scriptFile.absolutePath, shellMode),
                timeoutMs = timeoutMs,
                lineCallback = null,
                shellMode = shellMode
            )
            return ShellResult(
                exitCode = outcome.exitCode,
                stdout = outcome.stdout,
                stderr = outcome.stderr,
                durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
            )
        } finally {
            scriptFile.delete()
        }
    }

    /**
     * Opens an interactive PTY session.
     *
     * [onOutput] is registered before the child is spawned, so output emitted
     * immediately is not lost. Raw PTY chunks are delivered on the session
     * reader thread; UI work must be posted to the main thread by the caller.
     */
    fun openSession(onOutput: (ByteArray) -> Unit): InteractiveSession {
        val delegate = DirectPtySession(initializedContext(), onOutput)
        return InteractiveSession(delegate)
    }

    private data class ProcessOutcome(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val stderrTruncated: Boolean
    )

    /** Executable + arguments for a one-shot command or script. */
    private fun shellArgs(command: String?, scriptPath: String?, mode: ShellMode): List<String> {
        val shell = if (mode == ShellMode.SYSTEM) {
            "/system/bin/sh"
        } else {
            Bootstrap(initializedContext()).prepare().prog.absolutePath
        }
        return if (command != null) listOf(shell, "-c", command)
               else listOf(shell, requireNotNull(scriptPath))
    }

    private fun execute(
        args: List<String>,
        timeoutMs: Long?,
        lineCallback: ((String) -> Unit)?,
        shellMode: ShellMode = ShellMode.BUNDLED
    ): ProcessOutcome {
        val context = initializedContext()
        val boot = Bootstrap(context)
        val builder = ProcessBuilder(args)
        builder.directory(context.filesDir)
        val environment = builder.environment()
        val envPairs = if (shellMode == ShellMode.BUNDLED) {
            boot.childEnv(context.filesDir, boot.prepare().libDir)
        } else {
            boot.systemEnv(context.filesDir)
        }
        for (pair in envPairs) {
            val separator = pair.indexOf('=')
            if (separator > 0) {
                environment[pair.substring(0, separator)] = pair.substring(separator + 1)
            }
        }

        val process = builder.start()
        process.outputStream.close()

        val stdoutText = StringBuilder()
        val stderrText = StringBuilder()
        var stderrTruncated = false

        val stdoutFuture = drainExecutor.submit {
            val reader = InputStreamReader(process.inputStream, Charsets.UTF_8)
            if (lineCallback == null) {
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    synchronized(stdoutText) { stdoutText.append(buffer, 0, count) }
                }
            } else {
                val currentLine = StringBuilder()
                val buffer = CharArray(4096)
                fun emit(text: String) {
                    try {
                        lineCallback(text)
                    } catch (_: Throwable) {
                        // A faulty embedder callback must not wedge the reader thread.
                    }
                }
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    for (index in 0 until count) {
                        val ch = buffer[index]
                        if (ch == '\n') {
                            emit(currentLine.removeSuffix("\r").toString())
                            currentLine.setLength(0)
                        } else {
                            currentLine.append(ch)
                            if (currentLine.length >= MAX_STREAM_LINE_CHARS) {
                                emit(currentLine.toString())
                                currentLine.setLength(0)
                            }
                        }
                    }
                }
                if (currentLine.isNotEmpty()) {
                    emit(currentLine.removeSuffix("\r").toString())
                }
            }
        }

        val stderrFuture = drainExecutor.submit {
            val reader = InputStreamReader(process.errorStream, Charsets.UTF_8)
            val buffer = CharArray(4096)
            val retainAll = lineCallback == null
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                synchronized(stderrText) {
                    stderrText.append(buffer, 0, count)
                    if (!retainAll && stderrText.length > STDERR_CAP_BYTES * 2) {
                        val excess = stderrText.length - STDERR_CAP_BYTES
                        stderrText.delete(0, excess)
                        stderrTruncated = true
                    }
                }
            }
        }

        var timedOut = false
        if (timeoutMs == null) {
            process.waitFor()
        } else if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
            timedOut = true
            terminateBestEffort(process)
            process.waitFor(2, TimeUnit.SECONDS)
        }

        // Process destruction closes its pipes, which can surface in readers
        // as InterruptedIOException. After process exit that is EOF, not a
        // command failure. A descendant retaining a pipe can also keep a
        // drain thread alive past the grace period; snapshot what we have.
        try {
            stdoutFuture.get(2, TimeUnit.SECONDS)
        } catch (_: Exception) {
        }
        try {
            stderrFuture.get(2, TimeUnit.SECONDS)
        } catch (_: Exception) {
        }

        val stderrSnapshot = synchronized(stderrText) { stderrText.toString() }
        val finalStderr = if (timedOut) {
            val separator = if (stderrSnapshot.isEmpty() || stderrSnapshot.endsWith("\n")) "" else "\n"
            stderrSnapshot + separator +
                "[pureshell: timed out after ${timeoutMs}ms; exit $EXIT_TIMEOUT]\n"
        } else {
            stderrSnapshot
        }

        return ProcessOutcome(
            exitCode = if (timedOut) EXIT_TIMEOUT else process.exitValue(),
            stdout = synchronized(stdoutText) { stdoutText.toString() },
            stderr = finalStderr,
            stderrTruncated = stderrTruncated
        )
    }

    private fun terminateBestEffort(process: Process) {
        val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(500)
        repeat(3) {
            try {
                // Process.toHandle() is not exposed by every Android SDK stub used at
                // compile time, so access ProcessHandle reflectively where available.
                val handle = Process::class.java.getMethod("toHandle").invoke(process)
                val descendants = handle.javaClass.getMethod("descendants").invoke(handle)
                val forEach = descendants.javaClass.getMethod(
                    "forEach",
                    java.util.function.Consumer::class.java
                )
                forEach.invoke(
                    descendants,
                    java.util.function.Consumer<Any> { descendant ->
                        try {
                            descendant.javaClass.getMethod("destroyForcibly").invoke(descendant)
                        } catch (_: Throwable) {
                            // Best-effort only; descendants may already have exited.
                        }
                    }
                )
            } catch (_: Throwable) {
                // ProcessHandle may be unavailable on some runtimes; direct-child kill remains.
            }
            try {
                process.destroyForcibly()
            } catch (_: Throwable) {
            }
            if (System.nanoTime() >= deadlineNs) return
            try {
                Thread.sleep(100)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
        }
    }

    /**
     * Interactive PTY session.
     *
     * Cross-thread by design: input and lifecycle calls are normally made by
     * the embedder (often the UI thread), while output is delivered on the
     * reader thread. Post all UI work from the output listener.
     */
    class InteractiveSession internal constructor(
        private val delegate: DirectPtySession
    ) {
        /**
         * Writes [bytes]. Main-thread writes are limited to
         * [MAX_MAIN_THREAD_WRITE_BYTES] to bound—not eliminate—possible PTY
         * blocking while the child drains its input buffer.
         */
        fun write(bytes: ByteArray) {
            if (Looper.myLooper() == Looper.getMainLooper() &&
                bytes.size > MAX_MAIN_THREAD_WRITE_BYTES
            ) {
                throw IllegalArgumentException(
                    "Main-thread PureShell writes are limited to $MAX_MAIN_THREAD_WRITE_BYTES bytes; " +
                        "chunk the input or call from a background thread"
                )
            }
            delegate.write(bytes)
        }

        /** Writes [text] encoded as UTF-8, subject to the same main-thread bound. */
        fun write(text: String) = write(text.toByteArray(Charsets.UTF_8))

        /** Resizes the PTY; intended to be safe to call from the UI thread. */
        fun resize(rows: Int, cols: Int) = delegate.resize(rows, cols)

        /** Closes the session. Safe to call repeatedly and from the UI thread. */
        fun close() = delegate.close()

        /** Returns whether the child process is still running. */
        fun isRunning(): Boolean = delegate.isRunning()
    }

    internal class DirectPtySession(
        context: Context,
        onOutput: (ByteArray) -> Unit
    ) {
        private val boot = Bootstrap(context)
        private val pty = PtyNative()

        @Volatile
        private var running = false

        private var readerThread: Thread? = null
        private val closeOnce = Any()

        init {
            val paths = boot.prepare()
            val env = boot.childEnv(context.filesDir, paths.libDir)
            val rc = pty.spawn(
                linker = boot.linker,
                libDir = paths.libDir.absolutePath,
                prog = paths.sh.absolutePath,
                args = arrayOf("-l"),
                env = env,
                rows = 24,
                cols = 80,
                directExec = false
            )
            if (rc <= 0) {
                throw IllegalStateException("PureShell interactive session spawn failed (rc=$rc)")
            }
            running = true
            readerThread = Thread({
                val buffer = ByteArray(8192)
                while (running) {
                    val count = try {
                        pty.read(buffer)
                    } catch (_: Throwable) {
                        -1
                    }
                    if (count > 0) {
                        try {
                            onOutput(buffer.copyOf(count))
                        } catch (_: Throwable) {
                            // A faulty listener must not kill the reader thread.
                        }
                    }
                    val status = try {
                        pty.poll()
                    } catch (_: Throwable) {
                        null
                    }
                    if (status != null) {
                        running = false
                        break
                    }
                    if (count <= 0) {
                        try {
                            Thread.sleep(5)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            break
                        }
                    }
                }
                running = false
            }, "pureshell-pty-reader").apply {
                isDaemon = true
                start()
            }
        }

        fun write(bytes: ByteArray) {
            if (running) {
                try {
                    pty.write(bytes)
                } catch (_: Throwable) {
                    // Reader/poll path reports process termination; write failures are non-fatal here.
                }
            }
        }

        fun resize(rows: Int, cols: Int) {
            if (running) {
                try {
                    pty.resize(rows, cols)
                } catch (_: Throwable) {
                }
            }
        }

        fun close() {
            synchronized(closeOnce) {
                if (!running && readerThread == null) return
                running = false
                try {
                    pty.close()
                } catch (_: Throwable) {
                }
                readerThread?.interrupt()
                readerThread = null
            }
        }

        fun isRunning(): Boolean = running && pty.pid > 0
    }
}
