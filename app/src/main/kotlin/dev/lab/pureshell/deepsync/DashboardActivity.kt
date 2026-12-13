package dev.lab.pureshell.deepsync

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.BufferedReader

/**
 * Deepsync dashboard — Dextop-style grid of cards.
 * Each card shows a sync target's status and a button to trigger it.
 * Polls status every 5 seconds.
 */
class DashboardActivity : Activity() {

    private lateinit var handler: Handler
    private val pollEveryMs = 5_000L
    private lateinit var cards: LinearLayout
    private lateinit var statusStrip: TextView

    // Sync targets: (key, label, description)
    private val targets = listOf(
        Target("github_sync", "GitHub Sync", "Push memory repo to GitHub mirror"),
        Target("gitlab_sync", "GitLab Sync", "Push memory repo to GitLab mirror"),
        Target("memory_sync", "Memory Sync", "Regenerate maps, verify wiring, commit"),
        Target("shizuku", "Shizuku", "Start Shizuku privileged-access server"),
        Target("endpoint", "ADB Endpoint", "View/set wireless debugging endpoint")
    )

    private data class Target(val key: String, val label: String, val desc: String)

    /** Hex color literal -> Int (0xFFRRGGBB overflows kotlin.Int, so wrap). */
    private fun c(hex: Long): Int = hex.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handler = Handler(Looper.getMainLooper())
        setContentView(buildUi())
        // Start the sync service
        startService(Intent(this, SyncService::class.java))
        // Begin polling
        handler.postDelayed(tick, 250)
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(tick, 250)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private val tick = object : Runnable {
        override fun run() {
            refreshStatus()
            handler.postDelayed(this, pollEveryMs)
        }
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 28, 20, 20)
            setBackgroundColor(c(0xFF0D1117)) // #0d1117
        }

        // Header
        root.addView(TextView(this).apply {
            text = "🔄 Deepsync"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 28f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_HORIZONTAL
        })
        root.addView(TextView(this).apply {
            text = "Lab sync dashboard · polls every 5s"
            setTextColor(0xFF9CA3AF.toInt())
            textSize = 13f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 8, 0, 0)
        })

        // Status strip
        statusStrip = TextView(this).apply {
            text = "Initializing…"
            setTextColor(c(0xFFD1D5DB))
            textSize = 12f
            setPadding(0, 16, 0, 0)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(statusStrip)

        // Settings button
        root.addView(Button(this).apply {
            text = "⚙️ Settings"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            setBackgroundColor(0xFF374151.toInt())
            setPadding(20, 14, 20, 14)
            setOnClickListener {
                startActivity(Intent(this@DashboardActivity, SettingsActivity::class.java))
            }
        })

        // PureShell terminal entry
        root.addView(Button(this).apply {
            text = "🐚 PureShell Terminal"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            setBackgroundColor(0xFF059669.toInt())
            setPadding(20, 14, 20, 14)
            setOnClickListener {
                startActivity(Intent(this@DashboardActivity, dev.lab.pureshell.MainActivity::class.java))
            }
        })

        // Shizuku setup entry
        root.addView(Button(this).apply {
            text = "🔐 Shizuku Setup"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            setBackgroundColor(0xFF374151.toInt())
            setPadding(20, 14, 20, 14)
            setOnClickListener {
                startActivity(Intent(this@DashboardActivity, ShizukuSetupActivity::class.java))
            }
        })

        // Cards grid
        cards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(cards)

        root.addView(TextView(this).apply {
            text = "💡 Tap a card to run that sync · long-press for details"
            setTextColor(0xFF6B7280.toInt())
            textSize = 11f
            setPadding(0, 20, 0, 0)
            gravity = Gravity.CENTER_HORIZONTAL
        })

        return ScrollView(this).apply { addView(root) }
    }

    private fun refreshStatus() {
        // Run on UI thread; read status from SyncService via a lightweight file read
        val status = SyncStatus(
            github = readMarker("github_sync"),
            gitlab = readMarker("gitlab_sync"),
            memory = readMarker("memory_sync"),
            storage = readMarker("storage"),
            lastSavepoint = readLastSavepoint(),
            adbEndpoint = readEndpoint() ?: "none",
            shizuku = readShizukuStatus(),
            apiPort = 0
        )

        val sb = StringBuilder()
        sb.append("GitHub: ").append(status.github)
        sb.append(" · GitLab: ").append(status.gitlab)
        sb.append(" · Memory: ").append(status.memory)
        sb.append(" · Savepoint: ").append(status.lastSavepoint)
        sb.append(" · Shizuku: ").append(status.shizuku)
        statusStrip.text = sb.toString()

        // Rebuild cards (simple approach: clear and re-add)
        cards.removeAllViews()
        for (t in targets) {
            cards.addView(card(t))
        }
    }

    private fun card(t: Target): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 16, 18, 16)
            setBackgroundColor(0xFF1F2937.toInt()) // #1f2937
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 }
        }

        // Header row: label + status badge
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = t.label
            setTextColor(0xFF34D399.toInt()) // #34d399 green
            textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        val badge = TextView(this).apply {
            text = "●"
            setTextColor(0xFF10B981.toInt())
            textSize = 16f
            setPadding(0, 0, 8, 0)
        }
        header.addView(badge)
        row.addView(header)

        row.addView(TextView(this).apply {
            text = t.desc
            setTextColor(0xFFD1D5DB.toInt())
            textSize = 13f
            setPadding(0, 6, 0, 0)
        })

        // Run button
        row.addView(Button(this).apply {
            text = "Run ${t.label}"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 14f
            setBackgroundColor(0xFF374151.toInt())
            setPadding(16, 10, 16, 10)
            setOnClickListener {
                runTarget(t.key, t.label)
            }
        })

        row.setOnClickListener {
            runTarget(t.key, t.label)
        }

        return row
    }

    private fun runTarget(key: String, label: String) {
        Toast.makeText(this, "Running $label…", Toast.LENGTH_SHORT).show()
        // Execute in background thread to avoid blocking UI
        Thread({
            val result = when (key) {
                "endpoint" -> {
                    val ep = readEndpoint()
                    "Current endpoint: ${ep ?: "none"}"
                }
                else -> runScript("/root/$key.sh")
            }
            handler.post {
                Toast.makeText(this@DashboardActivity, "$label: $result", Toast.LENGTH_LONG).show()
                refreshStatus()
            }
        }).start()
    }

    private fun runScript(script: String): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", script))
            val output = readFully(process.inputStream)
            val errors = readFully(process.errorStream)
            process.waitFor()
            val rc = process.exitValue()
            val sb = StringBuilder()
            if (output.isNotBlank()) sb.append(output.trim().take(200))
            if (errors.isNotBlank()) sb.append(" [err: ${errors.trim().take(100)}]")
            sb.append(" (rc=$rc)")
            sb.toString()
        } catch (e: Exception) {
            "error: ${e.message}"
        }
    }

    private fun readFully(input: java.io.InputStream): String {
        val reader = BufferedReader(java.io.InputStreamReader(input))
        val sb = StringBuilder()
        var line: String? = reader.readLine()
        while (line != null) {
            sb.append(line).append("\n")
            line = reader.readLine()
        }
        return sb.toString()
    }

    private fun readMarker(name: String): String {
        val f = File("/root/dev-lab-memory/${name}.status")
        return if (f.exists()) try { f.readText().trim() } catch (_: Exception) { "ok" } else "ok"
    }

    private fun readLastSavepoint(): String {
        return try { File("/root/dev-lab-memory/savepoint.last").readText().trim() }
        catch (_: Exception) { "never" }
    }

    private fun readEndpoint(): String? {
        return try {
            val v = File("/root/adb_endpoint.txt").readText().trim()
            if (v.isEmpty()) null else v
        } catch (_: Exception) { null }
    }

    private fun readShizukuStatus(): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", "ps -A 2>/dev/null | grep -c shizuku_server"))
            val output = readFully(process.inputStream).trim()
            process.waitFor()
            if ((output.toIntOrNull() ?: 0) > 0) "up" else "down"
        } catch (_: Exception) { "unknown" }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        fun dp(value: Int, context: Context): Int =
            (value * context.resources.displayMetrics.density).toInt()
    }
}
