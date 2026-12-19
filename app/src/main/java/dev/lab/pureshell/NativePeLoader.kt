package dev.lab.pureshell

/**
 * Debug-only JNI binding for the experimental ARM64 PE loader (pe_jni.c /
 * pe_loader.c). Loads libpejni.so (arm64-v8a). NOT part of the SDK surface
 * and not referenced by any release code path; the only trigger is the
 * FLAG_DEBUGGABLE-gated `pe_debug` intent extra in MainActivity.
 *
 * Purpose (batch-3 line, 2026-12-19): answer whether the loader's
 * anonymous PROT_EXEC mmap + direct call survives inside an untrusted_app
 * process. External test binaries cannot answer it — untrusted_app cannot
 * exec app_data_file on this build (measured: rc 126 EACCES, domain-pinned
 * against a runas_app control) — so the probe must run in-process.
 */
object NativePeLoader {
    init {
        System.loadLibrary("pejni")
    }

    /** Returns int[]{run_rc, exit_code}; the loader's err text is logged
     *  under tag "PeDebug" (never written to a file). */
    external fun runFileNative(path: String): IntArray
}
