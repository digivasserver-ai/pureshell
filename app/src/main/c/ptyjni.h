#ifndef PURE_SHELL_PTYJNI_H
#define PURE_SHELL_PTYJNI_H

#include <jni.h>

#ifdef __cplusplus
extern "C" {
#endif

JNIEXPORT jint JNICALL Java_dev_lab_pureshell_PtyNative_nativeRead(JNIEnv *, jobject, jbyteArray, jint);
JNIEXPORT jint JNICALL Java_dev_lab_pureshell_PtyNative_nativeWrite(JNIEnv *, jobject, jbyteArray, jint);
JNIEXPORT void JNICALL Java_dev_lab_pureshell_PtyNative_nativeResize(JNIEnv *, jobject, jint, jint);
JNIEXPORT void JNICALL Java_dev_lab_pureshell_PtyNative_nativeClose(JNIEnv *, jobject);
JNIEXPORT jint JNICALL Java_dev_lab_pureshell_PtyNative_nativeWait(JNIEnv *, jobject, jintArray);
JNIEXPORT jint JNICALL Java_dev_lab_pureshell_PtyNative_nativeSpawn(
        JNIEnv *, jobject, jstring, jstring, jstring, jobjectArray, jobjectArray, jint, jint, jboolean);
JNIEXPORT jint JNICALL Java_dev_lab_pureshell_PtyNative_nativeMaster(JNIEnv *, jobject);

#ifdef __cplusplus
}
#endif

#endif /* PURE_SHELL_PTYJNI_H */