package dev.lab.pureshell.deepsync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log

/**
 * Boot receiver — Dextop pattern (BootReceiver).
 * Auto-starts the sync service and optionally Shizuku on device boot.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != "android.intent.action.BOOT_COMPLETED") return

        Log.i("DeepsyncBoot", "Boot completed, starting deepsync service")

        val prefs: SharedPreferences = context.getSharedPreferences("deepsync_prefs", Context.MODE_PRIVATE)
        val autoSync = prefs.getBoolean("auto_sync_boot", true)
        val shizukuAuto = prefs.getBoolean("shizuku_auto_boot", false)

        // Start sync service
        val serviceIntent = Intent(context, SyncService::class.java)
        context.startService(serviceIntent)

        // Optionally start Shizuku
        if (shizukuAuto) {
            Thread({
                try {
                    Thread.sleep(5000) // give the system time to settle
                    val process = Runtime.getRuntime().exec(arrayOf("sh", "/root/shizuku_up.sh"))
                    process.waitFor()
                    Log.i("DeepsyncBoot", "Shizuku auto-start rc=${process.exitValue()}")
                } catch (e: Exception) {
                    Log.e("DeepsyncBoot", "Shizuku auto-start failed", e)
                }
            }).start()
        }
    }
}
