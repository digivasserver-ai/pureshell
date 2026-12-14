package dev.lab.pureshell.deepsync

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Shizuku setup screen — Dextop pattern (ShizukuSetupActivity).
 * Guides the user through starting Shizuku for privileged device access.
 */
class ShizukuSetupActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 28, 20, 20)
            setBackgroundColor(0xFF0D1117.toInt())
        }

        root.addView(TextView(this).apply {
            text = "🔐 Shizuku Setup"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 24f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_HORIZONTAL
        })

        root.addView(TextView(this).apply {
            text = "Shizuku grants deepsync privileged device access (uid=2000 shell) for ADB-level operations."
            setTextColor(0xFF9CA3AF.toInt())
            textSize = 13f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 8, 0, 0)
        })

        val steps = listOf(
            "1. Install Shizuku: Google Play → <a href=\"https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api\">Shizuku</a> or F-Droid",
            "2. Enable Developer Options → Wireless debugging on the phone",
            "3. Pair Shizuku: adb pair <phone-ip:port> <pairing-code>",
            "4. Start Shizuku in the app, then tap 'Start Shizuku' below",
            "5. Verify: rish -c 'id' → uid=2000(shell)"
        )

        for (step in steps) {
            root.addView(TextView(this).apply {
                text = step
                setTextColor(0xFFD1D5DB.toInt())
                textSize = 14f
                setPadding(0, 8, 0, 8)
            })
        }

        root.addView(TextView(this).apply {
            text = "━".repeat(30)
            setTextColor(0xFF374151.toInt())
            textSize = 12f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 16, 0, 0)
        })

        root.addView(Button(this).apply {
            text = "Start Shizuku"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            setBackgroundColor(0xFFDC2626.toInt())
            setPadding(20, 14, 20, 14)
            setOnClickListener {
                val result = runShizuku()
                Toast.makeText(this@ShizukuSetupActivity, result, Toast.LENGTH_LONG).show()
            }
        })

        root.addView(Button(this).apply {
            text = "Check Status"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            setBackgroundColor(0xFF374151.toInt())
            setPadding(20, 14, 20, 14)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 }
            setOnClickListener {
                val status = try {
                    val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", "ps -A 2>/dev/null | grep shizuku_server"))
                    val output = readFully(process.inputStream).trim()
                    process.waitFor()
                    if (output.isNotEmpty()) "Shizuku is RUNNING" else "Shizuku is NOT running"
                } catch (e: Exception) {
                    "Cannot check: ${e.message}"
                }
                Toast.makeText(this@ShizukuSetupActivity, status, Toast.LENGTH_LONG).show()
            }
        })

        root.addView(TextView(this).apply {
            text = "💡 Shizuku must be restarted after every phone reboot."
            setTextColor(0xFF6B7280.toInt())
            textSize = 11f
            setPadding(0, 20, 0, 0)
            gravity = Gravity.CENTER_HORIZONTAL
        })

        return ScrollView(this).apply { addView(root) }
    }

    private fun runShizuku(): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "/root/shizuku_up.sh"))
            val output = readFully(process.inputStream)
            val errors = readFully(process.errorStream)
            process.waitFor()
            val sb = StringBuilder()
            if (output.isNotBlank()) sb.append(output.trim().take(300))
            if (errors.isNotBlank()) sb.append(" [err: ${errors.trim().take(100)}]")
            sb.append(" (rc=${process.exitValue()})")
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
