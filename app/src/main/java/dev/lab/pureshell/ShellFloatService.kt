package dev.lab.pureshell

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.app.ActivityManager

/**
 * Stationary floating button + floating terminal.
 *
 * Tap the `>_` button  -> show / hide a floating terminal window (a live shell
 *                        running inside this service, not an activity).
 * Long-press the button -> hide the button and stop the service.
 *
 * The terminal keeps its session while hidden, so hiding it is like minimising,
 * not closing. The `×` in the terminal header closes the session.
 *
 * Requires the user-granted SYSTEM_ALERT_WINDOW permission; the dashboard opens
 * that settings screen when it is missing. Nothing is granted by the app itself.
 */
class ShellFloatService : Service(), TerminalView.Listener {

    private var wm: WindowManager? = null
    private var button: View? = null
    private var buttonParams: WindowManager.LayoutParams? = null
    private var panel: View? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var terminal: TerminalView? = null
    private var status: TextView? = null
    private var session: ShellSession? = null
    private var panelVisible = false
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()

        if (intent?.action == ACTION_HIDE) {
            stopSelf()
            return START_NOT_STICKY
        }
        val wantShow = intent?.action == ACTION_SHOW
        if (!Settings.canDrawOverlays(this)) {
            main.post {
                Toast.makeText(this, "Overlay permission is off — enable it in the dashboard", Toast.LENGTH_LONG).show()
            }
            stopSelf()
            return START_NOT_STICKY
        }
        showButton()
        if (wantShow && !panelVisible) togglePanel()
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "shell_float_button"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                channelId,
                "Floating shell",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Stationary button that calls up a floating PureShell terminal"
            nm.createNotificationChannel(channel)
        }
        val open = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pi = PendingIntent.getActivity(
            this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Digivas Coder Board · floating terminal")
            .setContentText("Tap >_ to show or hide the terminal")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    // ---------------------------------------------------------------- button

    private fun showButton() {
        if (button != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val b = Button(this).apply {
            text = ">_"
            textSize = 10f
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF0F766E.toInt())
                setStroke(dp(2), 0xFF34D399.toInt())
            }
            alpha = 0.46f
            contentDescription = "Open floating PureShell terminal"
            setOnClickListener { togglePanel() }
            setOnLongClickListener {
                stopSelf()
                true
            }
        }
        val params = WindowManager.LayoutParams(
            dp(28), dp(28),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            // Stationary: fixed on the left edge, above the gesture-nav area.
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(180)
        }
        wm.addView(b, params)
        this.wm = wm
        button = b
        buttonParams = params
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(PREF_ON, true).apply()
    }

    // ---------------------------------------------------------------- panel

    private fun togglePanel() {
        Log.i(TAG, "togglePanel panelVisible=$panelVisible service=${isRunning(this)}")
        try {
            if (panelVisible) hidePanel() else showPanel()
        } catch (t: Throwable) {
            Log.e(TAG, "togglePanel failed", t)
        }
    }

    private fun showPanel() {
        val wm = this.wm ?: return
        if (panel == null) buildPanel(wm)
        val p = panel ?: return
        val params = panelParams ?: return
        p.visibility = View.VISIBLE
        // Focusable while visible so the soft keyboard can target the terminal.
        // updateViewLayout did NOT change the flags on this device (the window kept
        // its creation-time NOT_FOCUSABLE, VERIFIED in dumpsys window), so the view
        // is re-attached with the new params instead of trusting the update path.
        params.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        try { wm.removeView(p) } catch (_: Exception) {}
        wm.addView(p, params)
        panelVisible = true
        terminal?.post {
            terminal?.requestFocus()
            if (session == null) startSession()
        }
        main.postDelayed({
            try {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                terminal?.let { imm.showSoftInput(it, InputMethodManager.SHOW_IMPLICIT) }
            } catch (_: Exception) {}
        }, 350)
    }

    private fun hidePanel() {
        val wm = this.wm ?: return
        val p = panel ?: return
        val params = panelParams ?: return
        panelVisible = false
        p.visibility = View.GONE
        // Never steal focus or the keyboard while hidden.
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        wm.updateViewLayout(p, params)
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            terminal?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
        } catch (_: Exception) {}
    }

    private fun buildPanel(wm: WindowManager) {
        val metrics = resources.displayMetrics
        val widthPx = (minOf(metrics.widthPixels, metrics.heightPixels) * 0.92f).toInt()
        val heightPx = (maxOf(metrics.widthPixels, metrics.heightPixels) * 0.42f).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xFF0C0C0C.toInt())
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), 0xFF34D399.toInt())
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(6), dp(6))
            setBackgroundColor(0xFF12271C.toInt())
        }
        status = TextView(this).apply {
            text = "Digivas Coder Board"
            setTextColor(0xFF9CDCFE.toInt())
            textSize = 12f
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(status)

        fun chip(label: String, act: () -> Unit) = Button(this).apply {
            text = label
            textSize = 12f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF374151.toInt())
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { act() }
        }
        header.addView(chip("⇥") {
            terminal?.sendControlByte(0x09)
            terminal?.requestFocus()
        })
        header.addView(chip("⌃C") {
            terminal?.sendCtrlC()
            terminal?.requestFocus()
        })
        header.addView(chip("–") { hidePanel() })
        header.addView(chip("×") {
            closeSession()
            hidePanel()
            status?.text = "Digivas · closed"
        })
        root.addView(header)

        // Drag the panel by its header.
        header.setOnTouchListener(object : View.OnTouchListener {
            private var downX = 0f
            private var downY = 0f
            private var startX = 0
            private var startY = 0
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val params = panelParams ?: return false
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY
                        startX = params.x; startY = params.y
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = startX + (e.rawX - downX).toInt()
                        params.y = startY + (e.rawY - downY).toInt()
                        wm.updateViewLayout(root, params)
                        return true
                    }
                }
                return false
            }
        })

        val tv = TerminalView(this).apply {
            textSizePx = resources.displayMetrics.density * 14f
            listener = this@ShellFloatService
        }
        root.addView(tv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val params = WindowManager.LayoutParams(
            widthPx, heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(240)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        wm.addView(root, params)
        panel = root
        panelParams = params
        terminal = tv
    }


    private fun startSession(shellPath: String? = null) {
        val tv = terminal ?: return
        session?.stop()
        session = ShellSession(this,
            onUpdate = { main.post { tv.invalidate() } },
            onExit = { code, sig ->
                Log.i(TAG, "session exit code=$code sig=$sig")
                main.post {
                    val how = if (sig != 0) "signal $sig" else "exit $code"
                    status?.text = "Digivas · $how"
                    session = null
                }
            }
        )
        try {
            session!!.start(tv.rowsForLayout(), tv.colsForLayout(), shellPath)
            tv.attach(session!!.emu)
            status?.text = "Digivas · ${tv.rowsForLayout()}x${tv.colsForLayout()}"
            tv.requestFocus()
            Log.i(TAG, "session started spawnRc=${session?.spawnRc} running=${session?.isRunning}")
        } catch (t: Throwable) {
            Log.e(TAG, "session start failed", t)
            status?.text = "start failed: ${t.message}"
        }
    }

    private fun closeSession() {
        session?.stop()
        session = null
    }

    // ------------------------------------------------------- TerminalView.Listener

    override fun onInput(bytes: ByteArray) {
        session?.input(bytes)
    }

    override fun onSizeChanged(cols: Int, rows: Int) {
        session?.resize(rows, cols)
        status?.text = "Digivas · ${rows}x${cols}"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        closeSession()
        panel?.let { view -> try { wm?.removeView(view) } catch (_: Exception) {} }
        panel = null
        terminal = null
        button?.let { view -> try { wm?.removeView(view) } catch (_: Exception) {} }
        button = null
        wm = null
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(PREF_ON, false).apply()
        super.onDestroy()
    }

    companion object {
        const val ACTION_HIDE = "dev.lab.pureshell.FLOAT_HIDE"
        const val ACTION_SHOW = "dev.lab.pureshell.FLOAT_SHOW"
        private const val PREFS = "deepsync_prefs"
        private const val PREF_ON = "float_button_on"
        private const val NOTIFICATION_ID = 4101
        private const val TAG = "PSFloat"

        fun isRunning(context: Context): Boolean {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            return am.getRunningServices(Int.MAX_VALUE)
                .any { it.service.className == ShellFloatService::class.java.name }
        }
    }
}
