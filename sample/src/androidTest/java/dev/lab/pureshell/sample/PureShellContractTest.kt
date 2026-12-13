package dev.lab.pureshell.sample

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.lab.pureshell.PureShell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class PureShellContractTest {

    companion object {
        @BeforeClass
        @JvmStatic
        fun initPureShell() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            try {
                PureShell.init(context.applicationContext)
            } catch (_: IllegalStateException) {
                // Another test class/process state already initialized it.
            }
        }
    }

    @Test
    fun separateStreams_interleaved() {
        val result = PureShell.run(
            "printf 'out1\\n'; printf 'err1\\n' >&2; printf 'out2\\n'; printf 'err2\\n' >&2"
        )
        assertEquals(0, result.exitCode)
        assertEquals("out1\nout2\n", result.stdout)
        assertEquals("err1\nerr2\n", result.stderr)
    }

    @Test
    fun streamingLongLine_fragmentsWithoutRetainingStdout() {
        val fragments = mutableListOf<String>()
        val result = PureShell.runStreaming("head -c 204800 /dev/zero | tr '\\0' a") { line ->
            synchronized(fragments) { fragments.add(line) }
        }
        val snapshot = synchronized(fragments) { fragments.toList() }
        assertEquals(0, result.exitCode)
        assertTrue("fragments=${snapshot.size}", snapshot.size > 1)
        assertEquals(204800, snapshot.sumOf { it.length })
        assertTrue(snapshot.joinToString("").all { it == 'a' })
    }

    @Test
    fun scriptTimeout_returns124WithMarker() {
        val started = System.nanoTime()
        val result = PureShell.runScript("while true; do :; done", timeoutMs = 2000)
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
        assertEquals(PureShell.EXIT_TIMEOUT, result.exitCode)
        assertTrue(result.stderr.contains("[pureshell: timed out after 2000ms; exit 124]"))
        assertTrue("elapsedMs=$elapsedMs", elapsedMs in 1800..5000)
    }

    @Test
    fun interactiveListener_receivesImmediateOutput() {
        val output = StringBuilder()
        val firstOutput = CountDownLatch(1)
        val session = PureShell.openSession { chunk ->
            synchronized(output) { output.append(String(chunk, Charsets.UTF_8)) }
            firstOutput.countDown()
        }
        try {
            assertTrue(
                "no immediate output: ${synchronized(output) { output.toString() }}",
                firstOutput.await(5, TimeUnit.SECONDS)
            )
            session.write("echo WRITE_OK\n")
            assertTrue(
                "WRITE_OK not observed: ${synchronized(output) { output.toString() }}",
                awaitOutput(output, "WRITE_OK", 5000)
            )
        } finally {
            session.close()
        }
    }

    @Test
    fun interactiveWrite_mainThreadBoundEnforced() {
        val session = PureShell.openSession { }
        try {
            var rejected = false
            var smallAccepted = false
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                try {
                    session.write(ByteArray(PureShell.MAX_MAIN_THREAD_WRITE_BYTES + 1))
                } catch (_: IllegalArgumentException) {
                    rejected = true
                }
                try {
                    session.write("echo OK\n")
                    smallAccepted = true
                } catch (_: Throwable) {
                    smallAccepted = false
                }
            }
            assertTrue("oversized main-thread write was not rejected", rejected)
            assertTrue("small main-thread write failed", smallAccepted)
        } finally {
            session.close()
        }
    }

    private fun awaitOutput(output: StringBuilder, needle: String, timeoutMs: Long): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (System.nanoTime() < deadline) {
            if (synchronized(output) { needle in output.toString() }) return true
            Thread.sleep(100)
        }
        return synchronized(output) { needle in output.toString() }
    }
}
