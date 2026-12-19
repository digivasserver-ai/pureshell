/* JNI wrapper for the experimental ARM64 PE loader (batch-3 line, 2026-12-19).
 * Purpose: answer the recorded "not yet" from E2E-NATIVE-ARM64-PE-ON-DEVICE —
 * does pureshell_pe_run_file() work INSIDE an untrusted_app process? External
 * test binaries cannot (untrusted_app cannot exec app_data_file on this build —
 * measured 2026-12-19: rc 126 EACCES, domain-pinned via a runas_app control),
 * so the loader must run in-process. Debug-gated trigger: MainActivity
 * --es pe_debug <path> (FLAG_DEBUGGABLE only).
 *
 * Returns int[]{run_rc, exit_code}; the err text goes to logcat tag "PeDebug"
 * (never to a file — keeps the device clean). */
#include <jni.h>
#include <android/log.h>
#include "pe_loader.h"

#define TAG "PeDebug"

JNIEXPORT jintArray JNICALL
Java_dev_lab_pureshell_NativePeLoader_runFileNative(JNIEnv *env, jobject thiz, jstring path) {
    (void)thiz;
    const char *p = (*env)->GetStringUTFChars(env, path, NULL);
    if (!p) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "GetStringUTFChars failed");
        return NULL;
    }
    int rc = -1;
    char err[128] = {0};
    int r = pureshell_pe_run_file(p, &rc, err, sizeof err);
    (*env)->ReleaseStringUTFChars(env, path, p);
    __android_log_print(ANDROID_LOG_INFO, TAG, "pe_run=%d exit=%d err=%s", r, rc, err);
    jintArray out = (*env)->NewIntArray(env, 2);
    if (!out) return NULL;
    jint vals[2] = {r, rc};
    (*env)->SetIntArrayRegion(env, out, 0, 2, vals);
    return out;
}
