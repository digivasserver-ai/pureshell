package dev.lab.pureshell.deepsync

import android.content.Context
import android.content.SharedPreferences
import android.net.LocalServerSocket
import android.net.LocalSocket
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/**
 * Embedded HTTP API server for deepsync.
 *
 * Transports:
 *  - Unix-domain socket in the abstract namespace named "pureshell.sock"
 *    (preferred; no filesystem path — Android's Java LocalSocket cannot bind
 *    a filesystem socket in the app dir on this build, verified on-device)
 *  - TCP loopback on 127.0.0.1 (opt-in legacy/lab mode for cross-UID clients)
 *
 * There is deliberately no LAN/0.0.0.0 bind mode.
 *
 * Auth: a per-server-run 32-byte secret is required in the Authorization
 * header on both transports. Query-string auth is not accepted.
 */
class ApiServer(
    private val context: Context,
    private val tcpPort: Int,
    secretOverride: String?,
    private val syncListener: SyncListener,
    private val enableTcpLoopback: Boolean = true,
    udsNameOverride: String? = null
) : Runnable {

    internal val udsName: String = udsNameOverride ?: "pureshell.sock"

    @Volatile
    private var activeSecret: String? = secretOverride

    @Volatile
    internal var boundTcpPort: Int = tcpPort
        private set

    private var localServerSocket: LocalServerSocket? = null
    private var tcpServerSocket: ServerSocket? = null
    @Volatile private var running = false
    private var udsThread: Thread? = null
    private var tcpThread: Thread? = null

    private val authLimiter = AuthRateLimiter()

    interface SyncListener {
        fun runTool(name: String): String
        fun readStatus(): SyncStatus
        fun readEndpoint(): String?
        fun writeEndpoint(value: String): Boolean
        fun startShizuku(): String
        fun setApiServer(server: ApiServer?)
    }

    fun start(): Boolean {
        if (running) return true
        try {
            if (activeSecret.isNullOrBlank()) {
                activeSecret = generateSecret()
            }

            // UDS first, in the abstract namespace. Verified on-device:
            // LocalServerSocket(String) is the constructor that actually
            // accepts connections (clients use Namespace.ABSTRACT);
            // filesystem binds fail (ENOENT absolute / EROFS relative), and
            // a manual bind+listen+dup socket connects but never accepts.
            // close() may not release the abstract name promptly, so retry
            // the bind once after a short pause.
            localServerSocket = try {
                LocalServerSocket(udsName)
            } catch (_: java.io.IOException) {
                Thread.sleep(250)
                LocalServerSocket(udsName)
            }

            if (enableTcpLoopback) {
                val bindAddr = InetAddress.getByName("127.0.0.1")
                tcpServerSocket = ServerSocket(tcpPort, 50, bindAddr)
                tcpServerSocket?.reuseAddress = true
                boundTcpPort = tcpServerSocket?.localPort ?: tcpPort
            }

            running = true
            udsThread = Thread(this, "deepsync-api-uds").apply {
                isDaemon = true
                start()
            }
            if (enableTcpLoopback) {
                tcpThread = Thread({ runTcpLoop() }, "deepsync-api-tcp").apply {
                    isDaemon = true
                    start()
                }
            }
            Log.i("DeepsyncApi", "API server started (uds=$udsName, tcpLoopback=$enableTcpLoopback)")
            return true
        } catch (e: Exception) {
            Log.e("DeepsyncApi", "failed to bind API transports", e)
            running = false
            activeSecret = null
            closeTransports()
            return false
        }
    }

    /** Test-only accessor; production callers must never log or persist-return this. */
    internal fun activeSecretForTesting(): String = activeSecret ?: ""

    fun stop() {
        running = false
        activeSecret = null
        closeTransports()
    }

    override fun run() {
        val server = localServerSocket ?: return
        while (running) {
            try {
                val client = server.accept()
                client.soTimeout = 5000
                Thread(
                    handleClient(
                        input = client.getInputStream(),
                        output = client.getOutputStream(),
                        closeAction = { try { client.close() } catch (_: Exception) {} },
                        peerKey = peerKey(client)
                    ),
                    "deepsync-api-client"
                ).start()
            } catch (_: Exception) {
                if (running) Log.w("DeepsyncApi", "UDS accept error")
            }
        }
    }

    private fun runTcpLoop() {
        val server = tcpServerSocket ?: return
        while (running) {
            try {
                val client = server.accept()
                client.soTimeout = 5000
                Thread(
                    handleClient(
                        input = client.getInputStream(),
                        output = client.getOutputStream(),
                        closeAction = { try { client.close() } catch (_: Exception) {} },
                        peerKey = "tcp:127.0.0.1"
                    ),
                    "deepsync-api-client"
                ).start()
            } catch (_: Exception) {
                if (running) Log.w("DeepsyncApi", "TCP accept error")
            }
        }
    }

    private fun peerKey(client: LocalSocket): String {
        try {
            val credentials = client.peerCredentials
            if (credentials != null) {
                return "uds:${credentials.uid}"
            }
        } catch (_: Throwable) {
            // Fall through to the global fallback key.
        }
        return "uds:unknown"
    }

    private fun closeTransports() {
        try { localServerSocket?.close() } catch (_: Exception) {}
        try { tcpServerSocket?.close() } catch (_: Exception) {}
        localServerSocket = null
        tcpServerSocket = null
    }

    private fun handleClient(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        closeAction: () -> Unit,
        peerKey: String
    ) = Runnable {
        var reader: BufferedReader? = null
        var writer: PrintWriter? = null
        try {
            reader = BufferedReader(InputStreamReader(input))
            writer = PrintWriter(OutputStreamWriter(output), true)

            var requestLine: String? = reader.readLine()
            if (requestLine == null) return@Runnable

            val parts = requestLine.split(" ").toList()
            if (parts.size < 2) return@Runnable
            val method = parts[0].uppercase()
            var path = parts[1]
            val queryStart = path.indexOf('?')
            if (queryStart >= 0) {
                path = path.substring(0, queryStart)
            }

            var contentLength = 0
            var authHeader: String? = null
            while (true) {
                val header = reader.readLine()
                if (header == null || header.isEmpty()) break
                val lower = header.lowercase()
                if (lower.startsWith("content-length:")) {
                    contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                }
                if (lower.startsWith("authorization:")) {
                    authHeader = header.substringAfter(":").trim()
                }
            }

            var body = ""
            if (contentLength > 0) {
                val buf = CharArray(contentLength)
                val read = reader.read(buf, 0, contentLength)
                body = String(buf, 0, read)
            }

            val provided = authHeader?.substringAfter(' ', authHeader)?.trim()
            val secret = activeSecret
            val tokenOk = !secret.isNullOrBlank() && provided != null &&
                constantTimeEquals(provided, secret)

            val response = when {
                authLimiter.isLimited(peerKey) -> json(mapOf("error" to "too many attempts"), 429)
                !tokenOk -> {
                    authLimiter.recordFailure(peerKey)
                    json(mapOf("error" to "unauthorized"), 401)
                }
                else -> {
                    authLimiter.recordSuccess(peerKey)
                    route(method, path, body)
                }
            }

            writer.println("HTTP/1.1 ${response.status} ${statusText(response.status)}")
            writer.println("Content-Type: application/json")
            writer.println("Content-Length: ${response.body.toByteArray(Charsets.UTF_8).size}")
            writer.println("Connection: close")
            writer.println()
            writer.print(response.body)
            writer.flush()
        } catch (e: Exception) {
            Log.w("DeepsyncApi", "client handler error")
        } finally {
            try { reader?.close() } catch (_: Exception) {}
            try { writer?.close() } catch (_: Exception) {}
            try { closeAction() } catch (_: Exception) {}
        }
    }

    private fun route(method: String, path: String, body: String): Response {
        return when {
            path == "/health" -> json(mapOf("ok" to true, "service" to "deepsync"), 200)
            path == "/status" -> {
                val s = syncListener.readStatus()
                json(mapOf(
                    "github" to s.github,
                    "gitlab" to s.gitlab,
                    "memory" to s.memory,
                    "storage" to s.storage,
                    "lastSavepoint" to s.lastSavepoint,
                    "adbEndpoint" to s.adbEndpoint,
                    "shizuku" to s.shizuku,
                    "apiPort" to boundTcpPort
                ), 200)
            }
            path == "/tools" -> json(mapOf(
                "tools" to listOf("github_sync", "gitlab_sync", "memory_sync", "savepoint", "endpoint_sync")
            ), 200)
            path.startsWith("/tool/") -> {
                val name = path.substringAfter("/tool/")
                val result = syncListener.runTool(name)
                json(mapOf("tool" to name, "result" to result), 200)
            }
            path == "/endpoint" -> {
                if (method == "GET") {
                    val ep = syncListener.readEndpoint()
                    json(mapOf("endpoint" to ep), 200)
                } else if (method == "POST") {
                    var value = body.trim()
                    if (value.startsWith("{")) {
                        val epKey = extractJsonString(value, "endpoint")
                            ?: extractJsonString(value, "ip")
                            ?: extractJsonString(value, "address")
                        value = epKey ?: value
                    }
                    val ok = syncListener.writeEndpoint(value)
                    json(mapOf("endpoint" to value, "ok" to ok), if (ok) 200 else 500)
                } else {
                    json(mapOf("error" to "method not allowed"), 405)
                }
            }
            path == "/shizuku" -> {
                val result = syncListener.startShizuku()
                json(mapOf("result" to result), 200)
            }
            else -> json(mapOf("error" to "not found"), 404)
        }
    }

    private fun constantTimeEquals(provided: String, expected: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val providedHash = digest.digest(provided.toByteArray(Charsets.UTF_8))
        val expectedHash = digest.digest(expected.toByteArray(Charsets.UTF_8))
        return MessageDigest.isEqual(providedHash, expectedHash)
    }

    private fun extractJsonString(json: String, key: String): String? {
        val search = "\"$key\":\""
        var idx = json.indexOf(search)
        if (idx < 0) {
            val search2 = "\"$key\": \""
            idx = json.indexOf(search2)
            if (idx < 0) return null
            idx += search2.length
        } else {
            idx += search.length
        }
        var end = idx
        while (end < json.length && json[end] != '"') end++
        return if (end > idx) json.substring(idx, end) else null
    }

    private data class Response(val body: String, val status: Int)

    private fun json(map: Map<String, Any?>, status: Int): Response {
        val sb = StringBuilder("{")
        var first = true
        for ((k, v) in map) {
            if (!first) sb.append(",")
            first = false
            sb.append("\"").append(escapeJson(k)).append("\":")
            when (v) {
                null -> sb.append("\"").append(escapeJson(v.toString())).append("\"")
                is String -> sb.append("\"").append(escapeJson(v)).append("\"")
                is Int, is Long -> sb.append(v)
                is Boolean -> sb.append(v)
                is List<*> -> {
                    sb.append("[")
                    var f2 = true
                    for (item in v) {
                        if (!f2) sb.append(",")
                        f2 = false
                        sb.append("\"").append(escapeJson(item.toString())).append("\"")
                    }
                    sb.append("]")
                }
                else -> sb.append("\"").append(escapeJson(v.toString())).append("\"")
            }
        }
        sb.append("}")
        return Response(sb.toString(), status)
    }

    private fun escapeJson(s: String): String {
        return s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
    }

    private fun statusText(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        429 -> "Too Many Requests"
        500 -> "Internal Server Error"
        else -> "Unknown"
    }

    internal class AuthRateLimiter {
        private val failuresByPeer = ConcurrentHashMap<String, ArrayDeque<Long>>()

        fun isLimited(peerKey: String, nowMs: Long = System.currentTimeMillis()): Boolean {
            val failures = failuresByPeer[peerKey] ?: return false
            synchronized(failures) {
                prune(failures, nowMs)
                return failures.size >= AUTH_MAX_FAILURES
            }
        }

        fun recordFailure(peerKey: String, nowMs: Long = System.currentTimeMillis()) {
            val failures = failuresByPeer.computeIfAbsent(peerKey) { ArrayDeque() }
            synchronized(failures) {
                prune(failures, nowMs)
                failures.addLast(nowMs)
            }
        }

        fun recordSuccess(peerKey: String) {
            failuresByPeer.remove(peerKey)
        }

        private fun prune(failures: ArrayDeque<Long>, nowMs: Long) {
            val cutoff = nowMs - AUTH_WINDOW_MS
            while (failures.isNotEmpty() && failures.first() < cutoff) {
                failures.removeFirst()
            }
        }
    }

    companion object {
        const val NONCE_BYTES = 32
        const val AUTH_MAX_FAILURES = 5
        const val AUTH_WINDOW_MS = 10_000L

        fun generateSecret(): String {
            val bytes = ByteArray(NONCE_BYTES)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun startIfEnabled(context: Context, listener: SyncListener) {
            val prefs: SharedPreferences = context.getSharedPreferences("deepsync_prefs", Context.MODE_PRIVATE)
            val enabled = prefs.getBoolean("api_enabled", true)
            if (!enabled) return

            val portStr = prefs.getString("api_port", "8795")
            val port = portStr?.toIntOrNull() ?: 8795
            // Per-run secret: rotate every start and persist only so Settings
            // and deliberate local tooling can retrieve the current value.
            // The secret itself is never logged.
            val secret = generateSecret()
            prefs.edit().putString("api_token", secret).apply()

            // Legacy cross-UID lab clients (proot/browser) use TCP loopback.
            // The deprecated LAN preference is ignored: there is no wildcard bind.
            val enableTcp = prefs.getBoolean("api_tcp_loopback", true)
            val server = ApiServer(context, port, secret, listener, enableTcp)
            if (server.start()) {
                Log.i("DeepsyncApi", "API server started (tcpLoopback=$enableTcp)")
                listener.setApiServer(server)
            }
        }
    }
}
