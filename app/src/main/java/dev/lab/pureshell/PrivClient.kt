package dev.lab.pureshell

import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Minimal own-code client for the Shizuku service protocol.
 *
 * Written from the protocol as observed in the installed Shizuku+ build
 * (descriptor strings + transaction codes); no Shizuku API dependency.
 *
 * Flow: broadcast REQUEST_BINDER with a delivery binder -> Shizuku answers
 * on delivery-binder code 1 with the service binder -> attachApplication
 * (transact 17, attach-application callback) -> optionally requestPermission
 * (transact 14, result via callback code 3) -> newProcess (transact 7)
 * returns a RemoteProcess binder (fds via codes 1/2/3, waitFor 4).
 *
 * All blocking calls must run off the main thread.
 */
object PrivClient {

    private const val SERVICE_DESCRIPTOR = "moe.shizuku.server.IShizukuService"
    const val APP_DESCRIPTOR = "moe.shizuku.server.IShizukuApplication"
    private const val API_VERSION = 13
    private const val REQUEST_BINDER_ACTION = "rikka.shizuku.intent.action.REQUEST_BINDER"
    private const val PLUS_PACKAGE = "af.shizuku.plus.api"
    private const val STOCK_PACKAGE = "moe.shizuku.privileged.api"

    @Volatile private var service: IBinder? = null
    @Volatile private var granted = false
    @Volatile private var attachReply: Bundle? = null
    private val binderLatch = CountDownLatch(1)
    private val attachLatch = CountDownLatch(1)
    private val permLatch = CountDownLatch(1)
    @Volatile private var permAllowed = false

    /** Binder handed to Shizuku in the broadcast; delivery arrives as code 1
     *  (strongBinder = service, string = calling package); null binder = server down. */
    private val deliveryBinder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != 1) return super.onTransact(code, data, reply, flags)
            val binder = data.readStrongBinder()
            val pkg = data.readString()
            service = binder
            logLine("delivery binder received pkg=$pkg binder=${binder != null}")
            binderLatch.countDown()
            return true
        }
    }

    /** IShizukuApplication callback instance; logic lives in AppCallback below. */
    private val appCallback = AppCallback(
        onAttach = { b ->
            attachReply = b
            granted = b?.getBoolean("shizuku:attach-reply-permission-granted", false) == true
            logLine("attach reply granted=$granted uid=${b?.getInt("shizuku:attach-reply-uid", -1)} " +
                    "version=${b?.getInt("shizuku:attach-reply-version", -1)} " +
                    "secontext=${b?.getString("shizuku:attach-reply-secontext")}")
            attachLatch.countDown()
        },
        onPerm = { req, b ->
            permAllowed = b?.getBoolean("shizuku:request-permission-reply-allowed", false) == true
            logLine("permission result req=$req allowed=$permAllowed")
            permLatch.countDown()
        })

    @Volatile private var logFile: File? = null
    private fun logLine(s: String) {
        try { logFile?.appendText(s + "\n") } catch (_: Exception) {}
    }

    private fun shizukuPackage(ctx: Context): String =
        try { ctx.packageManager.getPackageInfo(PLUS_PACKAGE, 0); PLUS_PACKAGE }
        catch (_: Exception) { STOCK_PACKAGE }

    /** One-shot: request binder, attach, ensure permission, run cmd via newProcess.
     *  Returns combined stdout+stderr text. Blocks; call off-main-thread. */
    fun runCommand(ctx: Context, filesDir: File, cmd: Array<String>, cwd: String?,
                   env: Array<String>?, timeoutSec: Long = 30): String {
        logFile = File(filesDir, "priv_test.log")
        try { logFile?.writeText("") } catch (_: Exception) {}

        val pkg = ctx.packageName
        val extras = Bundle().apply { putBinder("binder", deliveryBinder) }
        val intent = Intent(REQUEST_BINDER_ACTION)
            .setPackage(shizukuPackage(ctx))
            .addFlags(32) // FLAG_INCLUDE_STOPPED_PACKAGES
            .putExtra("data", extras)
            .putExtra("callingPackage", pkg)
            .putExtra("callingUid", android.os.Process.myUid())
        ctx.sendBroadcast(intent)
        logLine("REQUEST_BINDER broadcast sent to ${intent.getPackage()}")
        if (!binderLatch.await(20, TimeUnit.SECONDS)) return "FAIL: no binder delivery in 20s (server down?)"
        val svc = service ?: return "FAIL: delivered binder is null (server not running?)"

        // attachApplication (transact 17)
        val p1 = Parcel.obtain(); val r1 = Parcel.obtain()
        try {
            p1.writeInterfaceToken(SERVICE_DESCRIPTOR)
            p1.writeStrongBinder(appCallback)
            p1.writeInt(1)
            val attachBundle = Bundle().apply {
                putInt("shizuku:attach-api-version", API_VERSION)
                putString("shizuku:attach-package-name", pkg)
            }
            attachBundle.writeToParcel(p1, 0)
            svc.transact(17, p1, r1, 0); r1.readException()
        } finally { p1.recycle(); r1.recycle() }
        if (!attachLatch.await(10, TimeUnit.SECONDS)) return "FAIL: no attach reply in 10s"
        logLine("attached granted=$granted")

        if (!granted) {
            // requestPermission (transact 14, requestCode 0); owner taps Allow on the Shizuku dialog.
            val p2 = Parcel.obtain(); val r2 = Parcel.obtain()
            try {
                p2.writeInterfaceToken(SERVICE_DESCRIPTOR); p2.writeInt(0)
                svc.transact(14, p2, r2, 0); r2.readException()
            } finally { p2.recycle(); r2.recycle() }
            logLine("permission requested, waiting for owner tap...")
            if (!permLatch.await(90, TimeUnit.SECONDS)) return "FAIL: permission not answered in 90s"
            if (!permAllowed) return "FAIL: permission denied by owner"
            granted = true
        }

        // newProcess (transact 7)
        val p3 = Parcel.obtain(); val r3 = Parcel.obtain()
        val remote: IBinder
        try {
            p3.writeInterfaceToken(SERVICE_DESCRIPTOR)
            p3.writeStringArray(cmd)
            p3.writeStringArray(env)
            p3.writeString(cwd)
            svc.transact(7, p3, r3, 0); r3.readException()
            remote = r3.readStrongBinder() ?: return "FAIL: null remote process"
        } finally { p3.recycle(); r3.recycle() }
        logLine("remote process created")

        val errFd = remoteFd(remote, 3)
        val outFd = remoteFd(remote, 2)
        val inFd = remoteFd(remote, 1)
        val out = StringBuilder()
        val tOut = Thread { try { outFd?.let { out.append(ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().toString(Charsets.UTF_8)) } } catch (_: Exception) {} }
        val tErr = Thread { try { errFd?.let { out.append(ParcelFileDescriptor.AutoCloseInputStream(it).readBytes().toString(Charsets.UTF_8)) } } catch (_: Exception) {} }
        tOut.start(); tErr.start()
        try { inFd?.close() } catch (_: Exception) {}
        val exit = remoteInt(remote, 4, timeoutSec)
        tOut.join(3000); tErr.join(1000)
        val result = "exit=$exit out=${out.toString().trim()}"
        logLine("result ${result.take(600)}")
        return result
    }

    data class RemoteProc(val binder: IBinder, val stdin: ParcelFileDescriptor,
                          val stdout: ParcelFileDescriptor, val stderr: ParcelFileDescriptor)

    /** Attach (or reuse a live attachment) and ensure permission. Off-main-thread only.
     *  Returns true when granted. Reuses the one-shot latches from runCommand. */
    fun ensureAttached(ctx: Context, filesDir: File): Boolean {
        logFile = File(filesDir, "priv_test.log")
        val existing = service
        if (existing != null && existing.pingBinder() && attachReply != null) {
            logLine("ensureAttached: reusing live attachment granted=$granted")
            if (granted) return true
        } else {
            val pkg = ctx.packageName
            val extras = Bundle().apply { putBinder("binder", deliveryBinder) }
            val intent = Intent(REQUEST_BINDER_ACTION)
                .setPackage(shizukuPackage(ctx))
                .addFlags(32)
                .putExtra("data", extras)
                .putExtra("callingPackage", pkg)
                .putExtra("callingUid", android.os.Process.myUid())
            ctx.sendBroadcast(intent)
            logLine("ensureAttached: REQUEST_BINDER sent")
            if (!binderLatch.await(20, TimeUnit.SECONDS)) { logLine("ensureAttached FAIL: no delivery"); return false }
            val svc = service ?: run { logLine("ensureAttached FAIL: null binder"); return false }
            val p1 = Parcel.obtain(); val r1 = Parcel.obtain()
            try {
                p1.writeInterfaceToken(SERVICE_DESCRIPTOR)
                p1.writeStrongBinder(appCallback)
                p1.writeInt(1)
                val attachBundle = Bundle().apply {
                    putInt("shizuku:attach-api-version", API_VERSION)
                    putString("shizuku:attach-package-name", pkg)
                }
                attachBundle.writeToParcel(p1, 0)
                svc.transact(17, p1, r1, 0); r1.readException()
            } finally { p1.recycle(); r1.recycle() }
            if (!attachLatch.await(10, TimeUnit.SECONDS)) { logLine("ensureAttached FAIL: no attach reply"); return false }
        }
        if (!granted) {
            val svc = service ?: return false
            val p2 = Parcel.obtain(); val r2 = Parcel.obtain()
            try {
                p2.writeInterfaceToken(SERVICE_DESCRIPTOR); p2.writeInt(0)
                svc.transact(14, p2, r2, 0); r2.readException()
            } finally { p2.recycle(); r2.recycle() }
            logLine("ensureAttached: permission requested, waiting for owner tap...")
            if (!permLatch.await(120, TimeUnit.SECONDS)) { logLine("ensureAttached FAIL: permission unanswered"); return false }
            if (!permAllowed) { logLine("ensureAttached FAIL: permission denied"); return false }
            granted = true
        }
        logLine("ensureAttached OK granted=true")
        return true
    }

    /** Spawn a process on the Shizuku server; null on failure (logged). Off-main-thread. */
    fun spawnRemote(cmd: Array<String>, env: Array<String>?, cwd: String?): RemoteProc? {
        val svc = service ?: return null
        val p = Parcel.obtain(); val r = Parcel.obtain()
        val remote: IBinder
        try {
            p.writeInterfaceToken(SERVICE_DESCRIPTOR)
            p.writeStringArray(cmd); p.writeStringArray(env); p.writeString(cwd)
            svc.transact(7, p, r, 0); r.readException()
            remote = r.readStrongBinder() ?: run { logLine("spawnRemote FAIL: null remote"); return null }
        } catch (e: Exception) { logLine("spawnRemote FAIL: $e"); return null }
        finally { p.recycle(); r.recycle() }
        val stdin = remoteFd(remote, 1) ?: return null
        val stdout = remoteFd(remote, 2) ?: return null
        val stderr = remoteFd(remote, 3) ?: return null
        logLine("spawnRemote OK cmd=${cmd.joinToString(" ")}")
        return RemoteProc(remote, stdin, stdout, stderr)
    }

    fun waitExit(remote: IBinder, timeoutSec: Long): Int = remoteInt(remote, 4, timeoutSec)

    fun destroyRemote(remote: IBinder) {
        val p = Parcel.obtain(); val r = Parcel.obtain()
        try {
            p.writeInterfaceToken("moe.shizuku.server.IRemoteProcess")
            remote.transact(6, p, r, 0); r.readException()
        } catch (_: Exception) {}
        finally { p.recycle(); r.recycle() }
    }

    private fun remoteFd(remote: IBinder, code: Int): ParcelFileDescriptor? {
        val p = Parcel.obtain(); val r = Parcel.obtain()
        return try {
            p.writeInterfaceToken("moe.shizuku.server.IRemoteProcess")
            remote.transact(code, p, r, 0); r.readException()
            if (r.readInt() != 0) ParcelFileDescriptor.CREATOR.createFromParcel(r) else null
        } catch (e: Exception) { logLine("fd code$code failed: $e"); null }
        finally { p.recycle(); r.recycle() }
    }

    private fun remoteInt(remote: IBinder, code: Int, timeoutSec: Long): Int {
        // waitFor (code 4) blocks server-side; run it on a watcher with timeout.
        val latch = CountDownLatch(1); var value = -999
        Thread {
            val p = Parcel.obtain(); val r = Parcel.obtain()
            try {
                p.writeInterfaceToken("moe.shizuku.server.IRemoteProcess")
                remote.transact(code, p, r, 0); r.readException(); value = r.readInt()
            } catch (e: Exception) { logLine("waitFor failed: $e") }
            finally { p.recycle(); r.recycle(); latch.countDown() }
        }.start()
        return if (latch.await(timeoutSec, TimeUnit.SECONDS)) value else -998
    }
}

/** IShizukuApplication callback binder: code 2 = attach reply bundle,
 *  code 3 = permission result, code 4/5 = notifications (ignored). */
private class AppCallback(
    private val onAttach: (Bundle?) -> Unit,
    private val onPerm: (Int, Bundle?) -> Unit
) : Binder(), android.os.IInterface {
    override fun asBinder(): IBinder = this
    init { attachInterface(this, PrivClient.APP_DESCRIPTOR) }
    @Suppress("DEPRECATION")
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == IBinder.INTERFACE_TRANSACTION) {
            reply?.writeString(PrivClient.APP_DESCRIPTOR); return true
        }
        if (code in 1..16777215) data.enforceInterface(PrivClient.APP_DESCRIPTOR)
        when (code) {
            2 -> onAttach(if (data.readInt() != 0) Bundle.CREATOR.createFromParcel(data) else null)
            3 -> {
                val req = data.readInt()
                val b = if (data.readInt() != 0) Bundle.CREATOR.createFromParcel(data) else null
                onPerm(req, b)
            }
            4 -> { data.readString(); data.readString(); data.readString() }
            5 -> { data.readString() }
            else -> return super.onTransact(code, data, reply, flags)
        }
        return true
    }
}
