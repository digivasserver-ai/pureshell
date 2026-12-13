package dev.lab.pureshell.sample

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import dev.lab.pureshell.PureShell
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PureShell.init(applicationContext)
        Thread({ runTests() }, "pureshell-sdk-tests").start()
    }

    private fun runTests() {
        try {
            testSeparateStreams()
            testStreamingLongLine()
            testScriptTimeout()
            testInteractiveSession()
            Log.i(TAG, "TESTS_COMPLETE PASS")
        } catch (t: Throwable) {
            Log.e(TAG, "TESTS_COMPLETE FAIL ${t.message}", t)
        }
    }

    private fun testSeparateStreams() {
        val result = PureShell.run(
            "printf 'out1\\n'; printf 'err1\\n' >&2; printf 'out2\\n'; printf 'err2\\n' >&2"
        )
        check(result.exitCode == 0) { "exit=${result.exitCode}" }
        check(result.stdout == "out1\nout2\n") { "stdout=${result.stdout.escape()}" }
        check(result.stderr == "err1\nerr2\n") { "stderr=${result.stderr.escape()}" }
        Log.i(TAG, "TEST1_SEPARATE_STREAMS PASS stdout=${result.stdout.escape()} stderr=${result.stderr.escape()}")
    }

    private fun testStreamingLongLine() {
        val fragments = mutableListOf<String>()
        val result = PureShell.runStreaming(
            "head -c 204800 /dev/zero | tr '\\0' a"
        ) { line ->
            synchronized(fragments) { fragments.add(line) }
        }
        val snapshot = synchronized(fragments) { fragments.toList() }
        val totalLength = snapshot.sumOf { it.length }
        val joined = snapshot.joinToString("")
        check(result.exitCode == 0) { "exit=${result.exitCode}" }
        check(snapshot.size > 1) { "fragments=${snapshot.size}" }
        check(totalLength == 204800) { "totalLength=$totalLength" }
        check(joined.all { it == 'a' }) { "joined contains non-a" }
        Log.i(
            TAG,
            "TEST2_STREAMING_LONG_LINE PASS fragments=${snapshot.size} total=$totalLength " +
                "firstFragment=${snapshot.first().length} stderrTruncated=${result.stderrTruncated}"
        )
    }

    private fun testScriptTimeout() {
        val started = System.nanoTime()
        val result = PureShell.runScript("while true; do :; done", timeoutMs = 2000)
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        check(result.exitCode == PureShell.EXIT_TIMEOUT) {
            "exit=${result.exitCode} stderr=${result.stderr.escape()}"
        }
        check("[pureshell: timed out after 2000ms; exit 124]" in result.stderr) {
            "missing timeout marker stderr=${result.stderr.escape()}"
        }
        check(elapsedMs in 1800..5000) { "elapsedMs=$elapsedMs" }
        Log.i(TAG, "TEST3_SCRIPT_TIMEOUT PASS exit=${result.exitCode} elapsedMs=$elapsedMs stderr=${result.stderr.escape()}")
    }

    private fun testInteractiveSession() {
        val output = StringBuilder()
        val firstOutput = CountDownLatch(1)
        val session = PureShell.openSession { chunk ->
            synchronized(output) { output.append(String(chunk, Charsets.UTF_8)) }
            firstOutput.countDown()
        }
        try {
            check(firstOutput.await(5, TimeUnit.SECONDS)) {
                "no immediate output; observed=${synchronized(output) { output.toString().escape() }}"
            }

            val mainThreadDone = CountDownLatch(1)
            var rejected = false
            var smallWriteOk = false
            Handler(Looper.getMainLooper()).post {
                try {
                    session.write(ByteArray(PureShell.MAX_MAIN_THREAD_WRITE_BYTES + 1))
                } catch (_: IllegalArgumentException) {
                    rejected = true
                }
                try {
                    session.write("echo WRITE_OK\n")
                    smallWriteOk = true
                } catch (_: Throwable) {
                }
                mainThreadDone.countDown()
            }
            check(mainThreadDone.await(5, TimeUnit.SECONDS)) { "main-thread write test did not run" }
            check(rejected) { "oversized main-thread write was not rejected" }
            check(smallWriteOk) { "small main-thread write failed" }

            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (System.nanoTime() < deadline) {
                val text = synchronized(output) { output.toString() }
                if ("WRITE_OK" in text) break
                Thread.sleep(100)
            }
            val observed = synchronized(output) { output.toString() }
            check("WRITE_OK" in observed) { "WRITE_OK not observed; output=${observed.escape()}" }
            Log.i(
                TAG,
                "TEST4_5_INTERACTIVE PASS immediateOutput=true oversizedMainWriteRejected=true " +
                    "smallMainWrite=true output=${observed.escape()}"
            )
        } finally {
            session.close()
        }
    }

    private fun String.escape(): String = replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    companion object {
        private const val TAG = "PURESHELL_TEST"
    }
}
