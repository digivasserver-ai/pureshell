package dev.lab.pureshell

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.util.Log
import android.view.inputmethod.InputMethodManager

class MainActivity : Activity(), TerminalView.Listener {

    private lateinit var tv: TerminalView
    private lateinit var status: TextView
    private var session: ShellSession? = null
    private var privSession: PrivSession? = null

    private val debugInputReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_DEBUG_INPUT) return
            val line = intent.getStringExtra("line") ?: return
            onInput((line + "\n").toByteArray(Charsets.UTF_8))
        }
    }

    companion object {
        const val ACTION_DEBUG_INPUT = "com.digivas.deepsync.pureshell.DEBUG_INPUT"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            // NOT_EXPORTED (2026-12-13): was EXPORTED with no permission guard, so any
            // app could type into this terminal via broadcast. No internal sender uses
            // this receiver; keep it same-app only. API<33 branch below cannot express
            // the flag and remains exported-by-default on those old APIs (device is 37).
            registerReceiver(debugInputReceiver, IntentFilter(ACTION_DEBUG_INPUT), Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(debugInputReceiver, IntentFilter(ACTION_DEBUG_INPUT))
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        status = TextView(this).apply {
            text = "starting…"
            textSize = 11f
            setPadding(8, 4, 8, 4)
            setBackgroundColor(0xFF1A1A1A.toInt())
            setTextColor(0xFF9CDCFE.toInt())
        }
        root.addView(status)

        tv = TerminalView(this)
        tv.textSizePx = resources.displayMetrics.density * 15f
        tv.listener = this

        // Soft keyboards cannot send Ctrl chords: a one-shot Ctrl latch (next
        // typed letter becomes its control byte) plus a direct Ctrl-C button,
        // the two ways an embedder's user interrupts a foreground command.
        val keyRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val ctrlButton = Button(this).apply { text = "Ctrl" }
        ctrlButton.setOnClickListener {
            tv.ctrlLatched = !tv.ctrlLatched
            ctrlButton.text = if (tv.ctrlLatched) "Ctrl:ON" else "Ctrl"
            tv.requestFocus()
        }
        val ctrlCButton = Button(this).apply { text = "Ctrl-C" }
        ctrlCButton.setOnClickListener {
            tv.sendCtrlC()
            ctrlButton.text = "Ctrl"
            tv.requestFocus()
        }
        keyRow.addView(ctrlButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        keyRow.addView(ctrlCButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val ctrlDButton = Button(this).apply { text = "Ctrl-D" }
        ctrlDButton.setOnClickListener {
            tv.sendControlByte(0x04)
            ctrlButton.text = "Ctrl"
            tv.requestFocus()
        }
        keyRow.addView(ctrlDButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(keyRow)
        // Privilege test (own-code Shizuku client, PrivClient.kt): requests the
        // Shizuku binder, asks permission (owner taps Allow), runs `id` as shell.
        val privButton = Button(this).apply {
            text = "Priv"
            setOnClickListener {
                if (!isShizukuAvailable()) {
                    showShizukuSetupDialog()
                } else {
                    status.text = "priv: requesting Shizuku binder…"
                    Thread {
                        val res = try {
                            PrivClient.runCommand(this@MainActivity, filesDir,
                                arrayOf("/system/bin/sh", "-c", "id"), null, null)
                        } catch (e: Exception) { "FAIL exc: $e" }
                        runOnUiThread { status.text = "priv: $res" }
                    }.start()
                }
            }
        }
        keyRow.addView(privButton)

        root.addView(tv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        ))

        setContentView(root)
        // Two userlands, one pty path: "system" = Android's own mksh + toybox
        // (permissive, nothing GPL loaded), "bundled" = the packaged BusyBox.
        val mode = getSharedPreferences("deepsync_prefs", MODE_PRIVATE)
            .getString("shell_mode", "bundled")
        startSession(if (mode == "system") "/system/bin/sh" else null)
        // Personal-UI entry: a task/snippet card launches us with a preset
        // command to type into the fresh PTY once the shell is up.
        // Debug-only shortcut (ignored in release builds): opens the floating
        // terminal without tapping, so the shell path can be tested over adb.
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (debuggable && intent?.getBooleanExtra("float_debug", false) == true) {
            val svc = Intent(this, ShellFloatService::class.java).setAction(ShellFloatService.ACTION_SHOW)
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(svc) else startService(svc)
        }
        intent?.getStringExtra("preset_command")?.let { cmd ->
            Handler(Looper.getMainLooper()).postDelayed({
                session?.input((cmd + "\n").toByteArray(Charsets.UTF_8))
            }, 900)
        }
        // Debug-only in-process PE-loader probe (batch-3 line, 2026-12-19):
        // answers whether untrusted_app allows the loader's anonymous exec
        // mmap. External binaries cannot probe this (untrusted_app cannot exec
        // app_data_file — measured rc 126, domain-pinned), hence JNI.
        // Usage: am start --es pe_debug /data/data/<pkg>/files/ps_pe/hello.exe
        // Result: logcat tag "PeDebug" (pe_run / exit / err + kotlin_side line).
        if (debuggable) intent?.getStringExtra("pe_debug")?.let { pePath ->
            Thread {
                try {
                    val res = NativePeLoader.runFileNative(pePath)
                    Log.i("PeDebug", "kotlin_side: pe_run=${res[0]} exit=${res[1]}")
                } catch (t: Throwable) {
                    Log.e("PeDebug", "kotlin_side: loader threw", t)
                }
            }.start()
        }
    }

    private fun startSession(shellPath: String? = null) {
        session?.stop()
        session = null
        val rows = tv.rowsForLayout()
        val cols = tv.colsForLayout()
        session = ShellSession(this,
            onUpdate = { runOnUiThread { tv.invalidate() } },
            onExit = { code, sig ->
                runOnUiThread {
                    val how = if (sig != 0) "signal $sig" else "exit $code"
                    status.text = "EXIT code=$code sig=$sig spawnRc=${session?.spawnRc}"
                    try { java.io.File(applicationContext.filesDir, "last_exit.txt").writeText("code=$code sig=$sig spawnRc=${session?.spawnRc}\n") } catch (_: Exception) {}
                }
            }
        )
        try {
            session!!.start(rows, cols, shellPath)
            tv.attach(session!!.emu)
            status.text = "shell: $rows x $cols  ·  no proot, no ptrace rc=${session?.spawnRc}"
            tv.requestFocus()
        } catch (t: Throwable) {
            status.text = "failed to start: ${t.message}"
        }
    }

    override fun onInput(bytes: ByteArray) {
        session?.input(bytes)
    }

    override fun onSizeChanged(cols: Int, rows: Int) {
        session?.resize(rows, cols)
        if (session?.isRunning == true) {
            status.text = "shell: $rows x $cols  ·  no proot, no ptrace"
        }
    }

    override fun onBackPressed() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(tv.windowToken, 0)
        val ps = privSession
        if (ps != null) {
            ps.input("\u0003".toByteArray(Charsets.UTF_8))
        } else if (session?.isRunning == true) {
            session?.input("\u0003")
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        unregisterReceiver(debugInputReceiver)
        session?.stop()
        super.onDestroy()
    }

    /** Check if Shizuku service is available and has granted permission. */
    private fun isShizukuAvailable(): Boolean {
        try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", "ps -A 2>/dev/null | grep -c shizuku_server"))
            val output = readFully(process.inputStream).trim()
            process.waitFor()
            val count = output.toIntOrNull() ?: 0
            if (count == 0) return false
            // Also check if permission was granted
            val process2 = Runtime.getRuntime().exec(arrayOf("sh", "-c", "dumpsys package moe.shizuku.privileged.api 2>/dev/null | grep -c 'af.shizuku.plus.permission.API_V23.*granted=true'"))
            val output2 = readFully(process2.inputStream).trim()
            process2.waitFor()
            return (output2.toIntOrNull() ?: 0) > 0
        } catch (e: Exception) {
            return false
        }
    }

    /** Show dialog to guide user to Shizuku setup. */
    private fun showShizukuSetupDialog() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Shizuku Required")
            .setMessage("The Priv feature requires Shizuku to be running with permission granted.\n\nPlease open the Dashboard → Connections → Shizuku Setup to start Shizuku and grant permission.")
            .setPositiveButton("Open Shizuku Setup") { _, _ ->
                startActivity(Intent(this, dev.lab.pureshell.deepsync.ShizukuSetupActivity::class.java))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun readFully(input: java.io.InputStream): String {
        val reader = java.io.BufferedReader(java.io.InputStreamReader(input))
        val sb = StringBuilder()
        var line: String? = reader.readLine()
        while (line != null) {
            sb.append(line).append("\n")
            line = reader.readLine()
        }
        return sb.toString()
    }
}
