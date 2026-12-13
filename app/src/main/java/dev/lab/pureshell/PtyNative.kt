// PATENT PENDING: Evidence-gated PTY/JNI shell embedding architecture
// Patent owner: Digivas Connect
// US Provisional Application No. TBD

// PATENT PENDING: Evidence-gated PTY/JNI shell embedding architecture
// Patent owner: Digivas Connect
// US Provisional Application No. TBD

package dev.lab.pureshell

/**
 * Kotlin face of the native PTY layer. All forkpty/fd work lives in C; this class owns
 * lifecycle, the reader thread, and turning a byte stream into emulator state.
 *
 * Threading: one dedicated reader thread per session blocks in nativeRead() and feeds
 * the emulator. It is the ONLY thread touching the emulator, so no locking is needed on
 * the parse path. Writes come from the UI thread; nativeWrite() is a single write(2) on
 * the master fd and is safe to call concurrently.
 */
class PtyNative {

    companion object {
        init { System.loadLibrary("ptyjni") }
    }

    @Volatile var pid: Int = -1

    fun spawn(linker: String, libDir: String, prog: String, args: Array<String>, env: Array<String>, rows: Int, cols: Int, directExec: Boolean = false): Int {
        val r = nativeSpawn(linker, libDir, prog, args, env, rows, cols, directExec)
        if (r > 0) pid = r
        return r
    }

    fun read(buf: ByteArray): Int = nativeRead(buf, buf.size)
    fun write(bytes: ByteArray): Int = nativeWrite(bytes, bytes.size)
    fun write(s: String) { if (s.isNotEmpty()) write(s.toByteArray(Charsets.UTF_8)) }
    fun resize(rows: Int, cols: Int) = nativeResize(rows, cols)
    fun close() { nativeClose(); pid = -1 }

    /** @return [exitCode, signal] or null if the child is still running. */
    fun poll(): IntArray? {
        val out = IntArray(2)
        val r = nativeWait(out)
        return if (r == 1) out else null
    }

    val masterFd: Int get() = nativeMaster()

    @Suppress("unused")
    private external fun nativeRead(buf: ByteArray, len: Int): Int
    @Suppress("unused")
    private external fun nativeWrite(buf: ByteArray, len: Int): Int
    @Suppress("unused")
    private external fun nativeResize(rows: Int, cols: Int)
    @Suppress("unused")
    private external fun nativeClose()
    @Suppress("unused")
    private external fun nativeWait(out: IntArray): Int
    @Suppress("unused")
    private external fun nativeSpawn(linker: String, libDir: String, prog: String, args: Array<String>, env: Array<String>, rows: Int, cols: Int, directExec: Boolean): Int
    @Suppress("unused")
    private external fun nativeMaster(): Int
}