package dev.lab.pureshell.deepsync

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.lab.pureshell.ShellFloatService
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.graphics.drawable.GradientDrawable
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
    // UI-reference redesign (docs/assets/ui-reference/): three sections
    // switched by the bottom nav — Terminal home, Snippets, Connections.
    private lateinit var headerSmall: TextView
    private lateinit var headerTitle: TextView
    private lateinit var homeSection: LinearLayout
    private lateinit var snippetsSection: LinearLayout
    private lateinit var connectionsSection: LinearLayout
    private var connStatus: TextView? = null
    private val navButtons = mutableListOf<Button>()

    // Personal tasks (UI reference: "Today · 3 tasks"): cards that open the
    // terminal and run a command. Lab sync tools live behind the HTTP API /
    // Settings, not on this personal home screen.
    private val targets = listOf(
        Target("disk", "Check disk space", "df -h"),
        Target("whoami", "Who am I", "id"),
        Target("where", "Current directory", "pwd"),
        Target("files", "List files", "ls")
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
        // Re-arm the stationary shell button if the user left it on. Starting a
        // foreground service from an Activity is allowed; boot-time start is not,
        // so this is the honest recovery point after a reboot.
        if (getSharedPreferences("deepsync_prefs", MODE_PRIVATE)
                .getBoolean("float_button_on", false) &&
            Settings.canDrawOverlays(this) && !ShellFloatService.isRunning(this)
        ) {
            val floatIntent = Intent(this, ShellFloatService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(floatIntent)
            } else {
                startService(floatIntent)
            }
        }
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

    private fun rounded(colorHex: Long, radiusDp: Float = 22f): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * resources.displayMetrics.density
            setColor(colorHex.toInt())
        }

    private fun navButton(label: String, tab: Int): Button = Button(this).apply {
        text = label
        textSize = 13f
        setBackgroundColor(0x00000000)
        setOnClickListener { showTab(tab) }
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun showTab(tab: Int) {
        homeSection.visibility = if (tab == 0) View.VISIBLE else View.GONE
        snippetsSection.visibility = if (tab == 1) View.VISIBLE else View.GONE
        connectionsSection.visibility = if (tab == 2) View.VISIBLE else View.GONE
        headerSmall.text = when (tab) { 1 -> "Snippets"; 2 -> "Connections"; else -> "Today" }
        headerTitle.text = when (tab) {
            1 -> "Saved commands"
            2 -> "Your connections"
            else -> "${targets.size} tasks"
        }
        navButtons.forEachIndexed { i, b ->
            b.setTextColor(if (i == tab) 0xFF34D399.toInt() else 0xFF9CA3AF.toInt())
        }
    }

    private fun openTerminal(command: String) {
        val intent = Intent(this, dev.lab.pureshell.MainActivity::class.java)
        intent.putExtra("preset_command", command)
        startActivity(intent)
    }

    private fun snippetCard(title: String, command: String, preset: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(18, 14, 18, 14)
            background = rounded(0xFF161B22)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10 }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title; setTextColor(0xFFF3F4F6.toInt()); textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        texts.addView(TextView(this).apply {
            text = command; setTextColor(0xFF9CA3AF.toInt()); textSize = 12f
            typeface = android.graphics.Typeface.MONOSPACE
        })
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val run = Button(this).apply {
            text = "▶"; setTextColor(0xFFFFFFFF.toInt())
            background = rounded(0xFF059669, 26f)
            setOnClickListener { openTerminal(preset) }
        }
        row.addView(run)
        return row
    }

    private fun buildUi(): View {
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c(0xFF0D1117)) // #0d1117
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 28, 20, 20)
        }

        // Header (UI reference: small grey label + big title + green-dot status)
        headerSmall = TextView(this).apply {
            text = "Today"; setTextColor(0xFF9CA3AF.toInt()); textSize = 16f
        }
        root.addView(headerSmall)
        headerTitle = TextView(this).apply {
            text = "${targets.size} tasks"; setTextColor(0xFFF3F4F6.toInt()); textSize = 30f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        root.addView(headerTitle)
        statusStrip = TextView(this).apply {
            text = "● Initializing…"
            setTextColor(c(0xFF9CA3AF))
            textSize = 13f
            setPadding(0, 4, 0, 0)
        }
        root.addView(statusStrip)

        // ---- Terminal home section (command bar + quick access + task cards)
        homeSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val cmdBar = Button(this).apply {
            text = ">_  Open terminal  ·  no proot, no root"
            setTextColor(0xFFF3F4F6.toInt()); textSize = 15f
            background = rounded(0xFF12271C, 28f)
            setPadding(20, 18, 20, 18)
            setOnClickListener {
                startActivity(Intent(this@DashboardActivity, dev.lab.pureshell.MainActivity::class.java))
            }
        }
        homeSection.addView(cmdBar)

        // Stationary floating shell button (tap = call up terminal, long-press = hide).
        // The overlay permission is user-granted; we only open the settings screen.
        val floatToggle = Button(this@DashboardActivity).apply {
            text = if (ShellFloatService.isRunning(this@DashboardActivity))
                "Floating shell button: ON  (long-press it to hide)" else "Floating shell button: OFF"
            textSize = 14f
            setTextColor(0xFFF3F4F6.toInt())
            background = rounded(0xFF12271C, 28f)
            setPadding(20, 14, 20, 14)
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@DashboardActivity)) {
                    Toast.makeText(
                        this@DashboardActivity,
                        "Enable 'Display over other apps' for PureShell, then tap this again",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                    return@setOnClickListener
                }
                val svc = Intent(this@DashboardActivity, ShellFloatService::class.java)
                if (ShellFloatService.isRunning(this@DashboardActivity)) {
                    stopService(svc)
                    text = "Floating shell button: OFF"
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(svc)
                    } else {
                        startService(svc)
                    }
                    text = "Floating shell button: ON  (long-press it to hide)"
                }
            }
        }
        homeSection.addView(floatToggle)

        homeSection.addView(TextView(this).apply {
            text = "Quick access"; setTextColor(0xFFF3F4F6.toInt()); textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, 22, 0, 10)
        })
        fun quickRow(a: String, b: String, onA: () -> Unit, onB: () -> Unit) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            fun q(text: String, act: () -> Unit) = Button(this@DashboardActivity).apply {
                this.text = text; setTextColor(0xFFF3F4F6.toInt()); textSize = 14f
                background = rounded(0xFF161B22, 24f); setPadding(14, 16, 14, 16)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginEnd = 6; marginStart = 6 }
                setOnClickListener { act() }
            }
            r.addView(q(a, onA)); r.addView(q(b, onB))
            homeSection.addView(r)
            (r.layoutParams as LinearLayout.LayoutParams).bottomMargin = 10
        }
        quickRow("🐚 Terminal", "✂️ Snippets",
            { startActivity(Intent(this, dev.lab.pureshell.MainActivity::class.java)) },
            { showTab(1) })
        quickRow("🔗 Connections", "⚙️ Settings",
            { showTab(2) },
            { startActivity(Intent(this, SettingsActivity::class.java)) })

        homeSection.addView(TextView(this).apply {
            text = "Tasks"; setTextColor(0xFFF3F4F6.toInt()); textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; setPadding(0, 14, 0, 10)
        })
        cards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        homeSection.addView(cards)
        root.addView(homeSection)

        // ---- Snippets section (saved commands; tap ▶ runs the real script)
        snippetsSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        snippetsSection.addView(snippetCard("Disk usage", "df -h", "df -h"))
        snippetsSection.addView(snippetCard("Memory", "cat /proc/meminfo", "cat /proc/meminfo"))
        snippetsSection.addView(snippetCard("Processes", "ps -A", "ps -A"))
        snippetsSection.addView(snippetCard("Network addresses", "ip addr", "ip addr"))
        snippetsSection.addView(snippetCard("Kernel", "uname -a", "uname -a"))
        snippetsSection.visibility = View.GONE
        root.addView(snippetsSection)

        // ---- Connections section (real local API + endpoint, not fake hosts)
        connectionsSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        connStatus = TextView(this).apply {
            setTextColor(0xFFD1D5DB.toInt()); textSize = 14f; setPadding(0, 8, 0, 12)
        }
        connectionsSection.addView(connStatus)
        connectionsSection.addView(Button(this).apply {
            text = "⚙️ Settings"; setTextColor(0xFFF3F4F6.toInt()); textSize = 15f
            background = rounded(0xFF374151, 24f); setPadding(20, 14, 20, 14)
            setOnClickListener { startActivity(Intent(this@DashboardActivity, SettingsActivity::class.java)) }
        })
        connectionsSection.addView(Button(this).apply {
            text = "🔐 Shizuku Setup"; setTextColor(0xFFF3F4F6.toInt()); textSize = 15f
            background = rounded(0xFF374151, 24f); setPadding(20, 14, 20, 14)
            setOnClickListener { startActivity(Intent(this@DashboardActivity, ShizukuSetupActivity::class.java)) }
        })
        connectionsSection.addView(Button(this).apply {
            text = "📱 Get Shizuku on Google Play"; setTextColor(0xFFF3F4F6.toInt()); textSize = 15f
            background = rounded(0xFF1E8E3E, 24f); setPadding(20, 14, 20, 14)
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api")))
            }
        })
        connectionsSection.visibility = View.GONE
        root.addView(connectionsSection)

        val scroll = ScrollView(this).apply { addView(root) }
        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Bottom nav (UI reference): Terminal · Snippets · Connections
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(0xFF161B22, 26f)
            // Bottom inset: keep the buttons clear of the gesture-nav zone,
            // where a tap is stolen as swipe-up-to-home (verified on device).
            setPadding(dp(8), dp(8), dp(8), dp(30))
        }
        navButtons.clear()
        navButtons += navButton(">_ Terminal", 0)
        navButtons += navButton("Snippets", 1)
        navButtons += navButton("Connections", 2)
        navButtons.forEach { nav.addView(it) }
        outer.addView(nav)
        navButtons[0].setTextColor(0xFF34D399.toInt())

        return outer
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
        sb.append("API 127.0.0.1:8795")
        sb.append(" · Endpoint: ").append(status.adbEndpoint)
        sb.append(" · Shizuku: ").append(status.shizuku)
        statusStrip.text = "● " + sb.toString()
        connStatus?.text = "API: 127.0.0.1:8795 (Bearer token)\nADB endpoint: ${status.adbEndpoint}\nShizuku: ${status.shizuku}\nLast savepoint: ${status.lastSavepoint}"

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
            background = rounded(0xFF161B22, 20f)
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
            setOnClickListener { openTerminal(t.desc) }
        })

        row.setOnClickListener { openTerminal(t.desc) }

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
