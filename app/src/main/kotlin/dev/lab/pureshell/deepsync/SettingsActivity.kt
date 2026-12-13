package dev.lab.pureshell.deepsync

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Deepsync settings — Dextop-style preference screen.
 * Configures API server, auto-sync, and Shizuku integration.
 */
class SettingsActivity : Activity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("deepsync_prefs", Context.MODE_PRIVATE)
        setContentView(buildUi())
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 28, 20, 20)
            setBackgroundColor(0xFF0D1117.toInt())
        }

        root.addView(TextView(this).apply {
            text = "⚙️ Deepsync Settings"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 24f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_HORIZONTAL
        })
        root.addView(TextView(this).apply {
            text = "Configure API server and sync behavior"
            setTextColor(0xFF9CA3AF.toInt())
            textSize = 13f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 8, 0, 0)
        })

        // Section: Terminal
        root.addView(sectionTitle("Terminal"))
        val systemShell = CheckBox(this).apply {
            text = "Use system shell (mksh + toybox, no bundled GPL userland)"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            isChecked = prefs.getString("shell_mode", "bundled") == "system"
            setPadding(0, 12, 0, 12)
        }
        root.addView(systemShell)

        // Section: API Server
        root.addView(sectionTitle("API Server"))

        val apiEnabled = CheckBox(this).apply {
            text = "Enable embedded API server"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            isChecked = prefs.getBoolean("api_enabled", false)
            setPadding(0, 12, 0, 12)
        }
        root.addView(apiEnabled)

        val apiPort = EditText(this).apply {
            hint = "API port (default 8399)"
            setText(prefs.getString("api_port", "8795"))
            setTextColor(0xFFE5E7EB.toInt())
            setHintTextColor(0xFF6B7280.toInt())
            textSize = 16f
            setPadding(12, 12, 12, 12)
            setBackgroundColor(0xFF1F2937.toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 }
        }
        root.addView(apiPort)

        val apiToken = EditText(this).apply {
            hint = "API bearer secret (regenerated on each service start)"
            setText(prefs.getString("api_token", ""))
            setTextColor(0xFFE5E7EB.toInt())
            setHintTextColor(0xFF6B7280.toInt())
            textSize = 16f
            setPadding(12, 12, 12, 12)
            setBackgroundColor(0xFF1F2937.toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 }
        }
        root.addView(apiToken)

        root.addView(TextView(this).apply {
            text = "Endpoints: GET /status · GET /tools · POST /tool/<name> · GET|POST /endpoint · POST /shizuku"
            setTextColor(0xFF9CA3AF.toInt())
            textSize = 11f
            setPadding(0, 12, 0, 0)
            gravity = Gravity.CENTER_HORIZONTAL
        })

        // Section: Sync behavior
        root.addView(sectionTitle("Sync Behavior"))

        val autoSync = CheckBox(this).apply {
            text = "Auto-sync on boot"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            isChecked = prefs.getBoolean("auto_sync_boot", true)
            setPadding(0, 16, 0, 12)
        }
        root.addView(autoSync)

        val shizukuAuto = CheckBox(this).apply {
            text = "Start Shizuku on boot"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            isChecked = prefs.getBoolean("shizuku_auto_boot", false)
            setPadding(0, 12, 0, 12)
        }
        root.addView(shizukuAuto)

        // Save button
        root.addView(Button(this).apply {
            text = "Save Settings"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 16f
            setBackgroundColor(0xFF374151.toInt())
            setPadding(20, 14, 20, 14)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20; gravity = Gravity.CENTER_HORIZONTAL }
            setOnClickListener {
                val editor = prefs.edit()
                editor.putBoolean("api_enabled", apiEnabled.isChecked)
                editor.putString("shell_mode", if (systemShell.isChecked) "system" else "bundled")
                editor.putString("api_port", apiPort.text.toString())
                editor.putString("api_token", apiToken.text.toString())
                editor.putBoolean("auto_sync_boot", autoSync.isChecked)
                editor.putBoolean("shizuku_auto_boot", shizukuAuto.isChecked)
                editor.apply()
                Toast.makeText(this@SettingsActivity, "Settings saved", Toast.LENGTH_SHORT).show()
            }
        })

        // Restart API button (if port changed)
        root.addView(Button(this).apply {
            text = "Restart API Server"
            setTextColor(0xFFF3F4F6.toInt())
            textSize = 14f
            setBackgroundColor(0xFFDC2626.toInt())
            setPadding(16, 10, 16, 10)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8 }
            setOnClickListener {
                // Signal service to restart API by writing a flag
                val editor = prefs.edit()
                editor.putBoolean("api_restart", true)
                editor.apply()
                Toast.makeText(this@SettingsActivity, "Restart API on next service start", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(TextView(this).apply {
            text = "💡 API uses Bearer auth on loopback/UDS. The secret is regenerated per service start; call: curl -H \"Authorization: Bearer <token>\" http://127.0.0.1:<port>/status"
            setTextColor(0xFF6B7280.toInt())
            textSize = 11f
            setPadding(0, 20, 0, 0)
            gravity = Gravity.CENTER_HORIZONTAL
        })

        return ScrollView(this).apply { addView(root) }
    }

    private fun sectionTitle(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(0xFF60A5FA.toInt()) // #60a5fa blue
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 20, 0, 8)
        }
    }
}
