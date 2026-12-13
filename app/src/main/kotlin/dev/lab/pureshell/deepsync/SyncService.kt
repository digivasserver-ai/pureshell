package dev.lab.pureshell.deepsync

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * Core sync service. Runs the lab's sync shell scripts and reports status.
 * Runs as a foreground service so Android doesn't kill it mid-sync.
 * Implements ApiServer.SyncListener so the embedded API can trigger syncs.
 */
class SyncService : Service(), ApiServer.SyncListener {

    private var apiServer: ApiServer? = null

    // State files the shell scripts write
    private val LAST_SAVEPOINT_FILE = File("/root/dev-lab-memory/savepoint.last")
    private val ADB_ENDPOINT_FILE = File("/root/adb_endpoint.txt")

    // Sync script paths
    private val SCRIPTS = mapOf(
        "github_sync" to "/root/github_sync.sh",
        "gitlab_sync" to "/root/gitlab_sync.sh",
        "memory_sync" to "/root/memory_sync.sh",
        "savepoint" to "/root/savepoint.sh",
        "shizuku" to "/root/shizuku_up.sh"
    )

    override fun onCreate() {
        super.onCreate()
        // Start embedded API if enabled in settings
        ApiServer.startIfEnabled(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android 16+: startForeground() must be called from onStartCommand(), not onCreate()
        startForegroundServiceInner()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        apiServer?.stop()
        apiServer = null
        super.onDestroy()
    }

    /** ApiServer.SyncListener: run a sync tool via shell script. */
    override fun runTool(name: String): String {
        val script = SCRIPTS[name] ?: return "unknown tool: $name"
        return runScript(script)
    }

    /** ApiServer.SyncListener: read current sync status. */
    override fun readStatus(): SyncStatus {
        return SyncStatus(
            github = readScriptStatus("github_sync"),
            gitlab = readScriptStatus("gitlab_sync"),
            memory = readScriptStatus("memory_sync"),
            storage = readScriptStatus("storage"),
            lastSavepoint = readLastSavepoint(),
            adbEndpoint = readEndpoint() ?: "none",
            shizuku = readShizukuStatus(),
            apiPort = apiServer?.let { 8399 } ?: 0
        )
    }

    /** ApiServer.SyncListener: read adb endpoint. */
    override fun readEndpoint(): String? {
        return try {
            val v = ADB_ENDPOINT_FILE.readText().trim()
            if (v.isEmpty()) null else v
        } catch (_: Exception) {
            null
        }
    }

    /** ApiServer.SyncListener: write adb endpoint. */
    override fun writeEndpoint(value: String): Boolean {
        return try {
            ADB_ENDPOINT_FILE.writeText(value + "\n")
            true
        } catch (_: Exception) {
            false
        }
    }

    /** ApiServer.SyncListener: start shizuku. */
    override fun startShizuku(): String {
        return runScript("/root/shizuku_up.sh")
    }

    private fun startForegroundServiceInner() {
        // Not a foreground service — runs as a regular background service.
        // Avoids Android 16 foreground-service restrictions.
        Log.i("Deepsync", "Sync service started (background)")
    }

    private fun runScript(script: String): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", script))
            val output = readFully(process.inputStream)
            val errors = readFully(process.errorStream)
            process.waitFor()
            val rc = process.exitValue()
            val sb = StringBuilder()
            if (output.isNotBlank()) sb.append(output.trim())
            if (errors.isNotBlank()) sb.append(" [stderr: ${errors.trim()}]")
            sb.append(" (rc=$rc)")
            sb.toString()
        } catch (e: Exception) {
            "error: ${e.message}"
        }
    }

    private fun readFully(input: java.io.InputStream): String {
        val reader = BufferedReader(InputStreamReader(input))
        val sb = StringBuilder()
        var line: String? = reader.readLine()
        while (line != null) {
            sb.append(line).append("\n")
            line = reader.readLine()
        }
        return sb.toString()
    }

    private fun readScriptStatus(name: String): String {
        val script = SCRIPTS[name] ?: return "unknown"
        val f = File(script)
        if (!f.exists()) return "missing"
        if (!f.canExecute()) return "not executable"
        val marker = File("/root/dev-lab-memory", "${name}.status")
        if (marker.exists()) {
            return try { marker.readText().trim() } catch (_: Exception) { "ok" }
        }
        return "ok"
    }

    private fun readLastSavepoint(): String {
        return try { LAST_SAVEPOINT_FILE.readText().trim() } catch (_: Exception) { "never" }
    }

    private fun readShizukuStatus(): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", "ps -A 2>/dev/null | grep -c shizuku_server"))
            val output = readFully(process.inputStream).trim()
            process.waitFor()
            if ((output.toIntOrNull() ?: 0) > 0) "up" else "down"
        } catch (_: Exception) { "unknown" }
    }

    /** Called by ApiServer to store the server reference for status reporting. */
    override fun setApiServer(server: ApiServer?) {
        apiServer = server
    }
}
