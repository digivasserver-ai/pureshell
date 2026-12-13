/*
 * Minimal compile-time shim for android/log.h.
 *
 * Why: Termux's clang targets aarch64-linux-android and the device exports
 * __android_log_print from liblog.so, but the NDK sysroot headers are not
 * installed in this proot. Adding Termux's whole include/ dir pulls glibc
 * headers and breaks the bionic target. This declaration is ABI-exact for
 * Android: variadic int __android_log_print(int, const char*, const char*, ...).
 * The symbol itself stays UND and is resolved by the device loader at runtime.
 */
#ifndef PURESHELL_ANDROID_LOG_SHIM_H
#define PURESHELL_ANDROID_LOG_SHIM_H

#ifdef __cplusplus
extern "C" {
#endif

typedef enum android_LogPriority {
    ANDROID_LOG_UNKNOWN = 0,
    ANDROID_LOG_DEFAULT,
    ANDROID_LOG_VERBOSE,
    ANDROID_LOG_DEBUG,
    ANDROID_LOG_INFO,
    ANDROID_LOG_WARN,
    ANDROID_LOG_ERROR,
    ANDROID_LOG_FATAL,
    ANDROID_LOG_SILENT
} android_LogPriority;

int __android_log_print(int prio, const char *tag, const char *fmt, ...);

#ifdef __cplusplus
}
#endif
#endif
