package dev.lab.pureshell.deepsync

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Embedded HTTP API server for deepsync.
 *
 * Endpoints (mirrors /root/endpoint_sync.py conventions):
 *   GET    /health          -> {"ok":true}
 *   GET    /status          -> JSON sync status
 *   GET    /tools           -> list of runnable tool names
 *   POST   /tool/<name>     -> run a sync tool (shell script)
 *   GET    /endpoint        -> current adb endpoint
 *   POST   /endpoint        -> set adb endpoint (body: "ip:port" or JSON)
 *   POST   /shizuku         -> start shizuku server
 *
 * Auth: Bearer token via Authorization header, or ?token= query param.
 * Token read from SharedPreferences (set in SettingsActivity).
 */
class ApiServer private constructor(
    private val context: Context,
    private val port: Int,
    private val token: String?,
    private val syncListener: SyncListener,
    private val bindLan: Boolean = false
) : Runnable {

    private var serverSocket: ServerSocket? = null
    private var running = false
    private var thread: Thread? = null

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
            // With no token configured, this server must not be reachable from the
            // network: an unauthenticated control socket accepting /tool/<name>
            // (savepoint, memory_sync, ...) is a bigger risk than the terminal parser.
            // Loopback still serves the proot and the phone's own browser, which share
            // this loopback. A configured token is what unlocks a wider bind.
            // Loopback by default. Loopback is shared across apps on Android, so it is
            // NOT a trust boundary - the token check below is. LAN exposure is opt-in.
            val bindAddr = if (bindLan) null else InetAddress.getByName("127.0.0.1")
            serverSocket = ServerSocket(port, 50, bindAddr)
            serverSocket!!.setReuseAddress(true)
            running = true
            thread = Thread(this, "deepsync-api")
            thread!!.isDaemon = true
            thread!!.start()
            Log.i("DeepsyncApi", "API server listening on ${bindAddr ?: "0.0.0.0"}:$port")
            return true
        } catch (e: Exception) {
            Log.e("DeepsyncApi", "failed to bind port $port", e)
            running = false
            serverSocket = null
            return false
        }
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
    }

    override fun run() {
        while (running) {
            try {
                val client = serverSocket?.accept() ?: break
                client.setSoTimeout(5000)
                Thread(handleClient(client), "deepsync-api-client").start()
            } catch (_: Exception) {
                if (running) Log.w("DeepsyncApi", "accept error")
            }
        }
    }

    private fun handleClient(client: Socket) = Runnable {
        var reader: BufferedReader? = null
        var writer: PrintWriter? = null
        try {
            reader = BufferedReader(InputStreamReader(client.getInputStream()))
            writer = PrintWriter(OutputStreamWriter(client.getOutputStream()), true)

            // Read request line
            var requestLine: String? = reader.readLine()
            if (requestLine == null) return@Runnable

            val parts = requestLine.split(" ").toList()
            if (parts.size < 2) return@Runnable
            val method = parts[0].uppercase()
            var path = parts[1]
            val queryStart = path.indexOf('?')
            var query: Map<String, String> = emptyMap()
            if (queryStart >= 0) {
                query = parseQuery(path.substring(queryStart + 1))
                path = path.substring(0, queryStart)
            }

            // Read headers
            var contentLength = 0
            var authHeader: String? = null
            while (true) {
                val header = reader.readLine()
                if (header == null || header.isEmpty()) break
                val h = header.lowercase()
                if (h.startsWith("content-length:")) {
                    contentLength = h.substringAfter("content-length:").trim().toIntOrNull() ?: 0
                }
                if (h.startsWith("authorization:")) {
                    // Compare the KEY case-insensitively but take the VALUE from the
                    // original line: lowercasing the whole header also lowercases
                    // "Bearer", and removePrefix("Bearer ") is case-sensitive - that
                    // rejected a CORRECT token with 401.
                    authHeader = header.substringAfter(":").trim()
                }
            }

            // Read body
            var body = ""
            if (contentLength > 0) {
                val buf = CharArray(contentLength)
                val read = reader.read(buf, 0, contentLength)
                body = String(buf, 0, read)
            }

            // Auth check. There is no unauthenticated state: an empty token
            // used to mean "open", which made every loopback app (loopback is
            // shared across apps on Android, not a boundary) a controller.
            val tokenOk = run {
                // The scheme is case-insensitive (RFC 7235): take whatever follows
                // the first space, so "Bearer", "bearer" and a bare token all work.
                val provided = authHeader?.let { it.substringAfter(' ', it).trim() } ?: query["token"]
                // Constant-time compare so a co-resident loopback client cannot
                // oracle the token byte-by-byte from response timing.
                !token.isNullOrBlank() && provided != null &&
                    java.security.MessageDigest.isEqual(
                        provided.toByteArray(Charsets.UTF_8),
                        token.toByteArray(Charsets.UTF_8)
                    )
            }
            if (!tokenOk) {
                // Cheap online-guessing friction: small fixed delay on auth
                // failure. The token is 128-bit random, so this is defence in
                // depth against scanners, not the primary control.
                try { Thread.sleep(120) } catch (_: Exception) {}
            }

            val response = when {
                !tokenOk -> json(mapOf("error" to "unauthorized"), 401)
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
                        "apiPort" to s.apiPort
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
                            // try JSON parse manually (no gson available)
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

            writer.println("HTTP/1.1 ${response.status} ${statusText(response.status)}")
            writer.println("Content-Type: application/json")
            writer.println("Content-Length: ${response.body.toByteArray().size}")
            writer.println("Connection: close")
            writer.println()
            writer.print(response.body)
            writer.flush()
        } catch (e: Exception) {
            Log.w("DeepsyncApi", "client handler error", e)
        } finally {
            try { reader?.close() } catch (_: Exception) {}
            try { writer?.close() } catch (_: Exception) {}
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun parseQuery(q: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        for (pair in q.split("&")) {
            val eq = pair.indexOf('=')
            if (eq >= 0) {
                out[pair.substring(0, eq)] = pair.substring(eq + 1)
            } else {
                out[pair] = ""
            }
        }
        return out
    }

    private fun extractJsonString(json: String, key: String): String? {
        val pattern = "\"$key\"\\s*:\\s*\"([^\"]+)\""
        // simple regex-free extraction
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
                null -> sb.append("null")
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
        201 -> "Created"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        500 -> "Internal Server Error"
        else -> "Unknown"
    }

    companion object {
        fun startIfEnabled(context: Context, listener: SyncListener) {
            val prefs: SharedPreferences = context.getSharedPreferences("deepsync_prefs", Context.MODE_PRIVATE)
            val enabled = prefs.getBoolean("api_enabled", true)
            if (!enabled) return
            // 8795, not 8399: the lab's endpoint_sync already owns 8399, so a bind
            // there always fails (VERIFIED 2026-12-13, EADDRINUSE).
            val portStr = prefs.getString("api_port", "8795")
            val port = portStr?.toIntOrNull() ?: 8795
            // Generate a token on first run instead of running open. Stored in
            // the app's own prefs and shown in Settings, so the proot can still
            // be given it deliberately.
            var token = prefs.getString("api_token", null)
            if (token.isNullOrBlank()) {
                val rnd = java.security.SecureRandom()
                val bytes = ByteArray(16).also { rnd.nextBytes(it) }
                token = bytes.joinToString("") { "%02x".format(it) }
                prefs.edit().putString("api_token", token).apply()
                Log.i("DeepsyncApi", "generated API token (see Settings)")
            }

            val bindLan = prefs.getBoolean("api_bind_lan", false)
            val server = ApiServer(context, port, token, listener, bindLan)
            if (server.start()) {
                Log.i("DeepsyncApi", "API server started on port $port")
                listener.setApiServer(server)
            }
        }
    }
}
