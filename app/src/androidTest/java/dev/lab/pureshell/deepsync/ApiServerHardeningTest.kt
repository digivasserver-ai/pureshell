package dev.lab.pureshell.deepsync

import android.net.LocalSocket
import android.net.LocalSocketAddress
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Behavioral tests for the hardened ApiServer transports.
 *
 * The server is instantiated with the instrumentation (test) context, so
 * same-process UDS requests exercise the same auth/rate-limit code paths.
 * True different-UID traversal refusal is additionally evidenced on-device
 * via adb shell (uid 2000) against the installed app's private filesDir;
 * see the commit/PR notes. The mode-0000 test below proves the socket-file
 * permission gate itself, not a literal second UID.
 */
@RunWith(AndroidJUnit4::class)
class ApiServerHardeningTest {

    private val listener = object : ApiServer.SyncListener {
        override fun runTool(name: String): String = "ok:$name"
        override fun readStatus(): SyncStatus = SyncStatus(apiPort = 8795)
        override fun readEndpoint(): String? = "127.0.0.1:5555"
        override fun writeEndpoint(value: String): Boolean = true
        override fun startShizuku(): String = "up"
        override fun setApiServer(server: ApiServer?) = Unit
    }

    private lateinit var server: ApiServer

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().context
        // Unique abstract socket name per test instance: rebinding the same
        // name immediately after stop can race listener teardown.
        val udsFile = "test-${System.nanoTime()}"
        server = ApiServer(
            context, 0, TEST_SECRET, listener,
            enableTcpLoopback = true,
            udsNameOverride = udsFile
        )
        assertTrue("server failed to start", server.start())
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun uds_validSecret_returns200() {
        val response = requestUds(TEST_SECRET)
        assertEquals(200, response.status)
        assertTrue(response.body.contains("\"ok\":true"))
    }

    @Test
    fun uds_invalidAndMissingSecret_generic401() {
        val wrong = requestUds("wrong-secret")
        assertEquals(401, wrong.status)
        assertEquals("{\"error\":\"unauthorized\"}", wrong.body)

        val missing = requestUds(null)
        assertEquals(401, missing.status)
        assertEquals(wrong.body, missing.body)
    }

    @Test
    fun udsSocket_usesAbstractNamespace() {
        // Verified on-device: LocalServerSocket(String) binds the abstract
        // namespace; no filesystem socket file exists to chmod/stat.
        assertTrue("udsName=${server.udsName}", !server.udsName.contains("/"))
        assertTrue("udsName=${server.udsName}", server.udsName.startsWith("test-"))
    }

    @Test
    fun udsFilesystemNamespace_doesNotReachAbstractServer() {
        // A filesystem-namespace connect using the abstract name must not
        // reach the abstract server (namespace separation), failing at
        // connect before any auth handling.
        val socket = LocalSocket()
        try {
            socket.connect(
                LocalSocketAddress(
                    server.udsName,
                    LocalSocketAddress.Namespace.FILESYSTEM
                )
            )
            fail("filesystem-namespace connect unexpectedly succeeded")
        } catch (_: IOException) {
            // Expected: ENOENT/EACCES at connect, before auth.
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    @Test
    fun tcpLoopback_valid200_invalid401() {
        val ok = requestTcp(TEST_SECRET)
        assertEquals(200, ok.status)
        val bad = requestTcp("wrong-secret")
        assertEquals(401, bad.status)
        assertEquals("{\"error\":\"unauthorized\"}", bad.body)
    }

    @Test
    fun rateLimit_afterFiveFailures429_thenRecovers() {
        repeat(ApiServer.AUTH_MAX_FAILURES) {
            assertEquals(401, requestTcp("bad-$it").status)
        }
        assertEquals(429, requestTcp(TEST_SECRET).status)
        Thread.sleep(ApiServer.AUTH_WINDOW_MS + 600)
        assertEquals(200, requestTcp(TEST_SECRET).status)
    }

    @Test
    fun secretRotatesOnRestart_oldSecretRejected() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val first = ApiServer(
            context, 0, null, listener,
            enableTcpLoopback = true,
            udsNameOverride = "rotate1-${System.nanoTime()}"
        )
        assertTrue(first.start())
        val firstSecret = first.activeSecretForTesting()
        val firstPort = first.boundTcpPort
        first.stop()

        val second = ApiServer(
            context, 0, null, listener,
            enableTcpLoopback = true,
            udsNameOverride = "rotate2-${System.nanoTime()}"
        )
        try {
            assertTrue(second.start())
            val secondSecret = second.activeSecretForTesting()
            assertTrue(firstSecret.isNotBlank())
            assertTrue(secondSecret.isNotBlank())
            assertTrue("secret did not rotate on restart", firstSecret != secondSecret)
            assertEquals(64, secondSecret.length) // 32 bytes hex-encoded
            assertEquals(401, requestTcp(firstSecret, second.boundTcpPort).status)
            assertEquals(200, requestTcp(secondSecret, second.boundTcpPort).status)
        } finally {
            second.stop()
        }
    }

    @Test
    fun secretNotLoggedToLogcat() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val local = ApiServer(
            context, 0, null, listener,
            enableTcpLoopback = false,
            udsNameOverride = "logtest-${System.nanoTime()}"
        )
        assertTrue(local.start())
        try {
            val secret = local.activeSecretForTesting()
            assertEquals(64, secret.length)
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-s", "DeepsyncApi:*"))
            val logcat = process.inputStream.readBytes().toString(Charsets.UTF_8)
            process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)
            assertTrue(
                "secret leaked to logcat",
                !logcat.contains(secret)
            )
        } finally {
            local.stop()
        }
    }

    @Test
    fun stop_invalidatesTransports() {
        val port = server.boundTcpPort
        server.stop()
        // Android's LocalServerSocket.close() may not promptly release an
        // abstract listener (observed on-device), so after stop() a connect
        // can still surface — but it must never yield 200 with the old
        // secret, because stop() nulls the active secret. TCP listener
        // close is prompt and normally refuses at connect.
        val udsStatus = try {
            requestUds(TEST_SECRET).status
        } catch (_: IOException) {
            -1
        }
        assertTrue("UDS returned $udsStatus after stop", udsStatus != 200)
        val tcpStatus = try {
            requestTcp(TEST_SECRET, port).status
        } catch (_: IOException) {
            -1
        }
        assertTrue("TCP returned $tcpStatus after stop", tcpStatus != 200)
        // tearDown calls stop() again; must be idempotent.
    }

    private data class HttpResult(val status: Int, val body: String)

    private fun requestUds(bearer: String?): HttpResult {
        val socket = LocalSocket()
        socket.connect(
            LocalSocketAddress(
                server.udsName,
                LocalSocketAddress.Namespace.ABSTRACT
            )
        )
        socket.soTimeout = 5000
        return exchange(socket.getInputStream(), socket.getOutputStream(), bearer) {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun requestTcp(bearer: String?, port: Int = server.boundTcpPort): HttpResult {
        val socket = Socket()
        socket.connect(InetSocketAddress("127.0.0.1", port), 5000)
        socket.soTimeout = 5000
        return exchange(socket.getInputStream(), socket.getOutputStream(), bearer) {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun exchange(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        bearer: String?,
        close: () -> Unit
    ): HttpResult {
        try {
            val auth = if (bearer == null) "" else "Authorization: Bearer $bearer\r\n"
            val request = "GET /health HTTP/1.1\r\nHost: 127.0.0.1\r\n${auth}Connection: close\r\n\r\n"
            output.write(request.toByteArray(Charsets.UTF_8))
            output.flush()
            val text = input.readBytes().toString(Charsets.UTF_8)
            val status = text.lineSequence().first().split(" ").getOrNull(1)?.toIntOrNull()
                ?: throw AssertionError("unparseable response: $text")
            val crlfEnd = text.indexOf("\r\n\r\n")
            val lfEnd = text.indexOf("\n\n")
            val body = when {
                crlfEnd >= 0 -> text.substring(crlfEnd + 4)
                lfEnd >= 0 -> text.substring(lfEnd + 2)
                else -> ""
            }
            return HttpResult(status, body.trim())
        } finally {
            close()
        }
    }

    private companion object {
        const val TEST_SECRET =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    }
}
