// PATENT APPLICATION IN PREPARATION (NOT YET FILED): Evidence-gated PTY/JNI shell embedding architecture
// Patent owner: Digivas Connect
// No application number yet - provisionals in preparation

/*
 * PureShell - native PTY bridge.
 *
 * Owns a forkpty() session and exposes it to Kotlin. Deliberately tiny: this layer
 * only does what JNI can do that Kotlin cannot, namely forkpty + fd I/O.
 * Parsing is Kotlin's job (see TerminalEmulator.kt).
 *
 * Why forkpty on Android works at all: Android has no /dev/ptmx by default and SELinux
 * blocks app-private execve of ELF files. Both are handled here --
 *   - /dev/ptmx IS present on Android 11+, and the device's own libc.so exports
 *     forkpty/openpty/login_tty (verified by reading /system/lib64/libc.so over adb).
 *   - the child does NOT execve a bundled binary directly; it execs /system/bin/linker64
 *     and passes our ELF as an argument, which is the loader path Android permits.
 * That is the whole trick that makes a proot-free Linux userland possible unrooted.
 */

#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/wait.h>
#include <termios.h>
#include <pty.h>
#include <unistd.h>

#include "ptyjni.h"

static int g_master = -1;

/* Look a variable up in the envp WE built, never in the process's environ.
 * getenv() reads the APP's environment, which on Android has no HOME (the child
 * gets HOME only through envp at execve) - so getenv("HOME") in the child was
 * NULL and the chdir silently never ran, while PWD advertised the home dir. */
static const char *env_lookup(char **envp, const char *key) {
    size_t kl = strlen(key);
    if (envp == NULL) return NULL;
    for (char **e = envp; *e != NULL; e++) {
        if (strncmp(*e, key, kl) == 0 && (*e)[kl] == '=') return *e + kl + 1;
    }
    return NULL;
}

/* Read up to `len` bytes from the PTY master. Returns bytes read, 0 on EOF,
 * -1 on error. A negative returncode from the child does NOT close the fd here;
 * Kotlin decides that via waitpid, because a PTY master can still hold buffered
 * output after the child exits. */
JNIEXPORT jint JNICALL
Java_dev_lab_pureshell_PtyNative_nativeRead(JNIEnv *env, jobject thiz, jbyteArray buf, jint len) {
    (void)thiz;
    if (g_master < 0) return -1;
    jbyte *bytes = (*env)->GetByteArrayElements(env, buf, NULL);
    if (bytes == NULL) return -1;
    ssize_t n = read(g_master, bytes, (size_t)len);
    (*env)->ReleaseByteArrayElements(env, buf, bytes, 0);
    if (n < 0) return -1;
    return (jint)n;
}

JNIEXPORT jint JNICALL
Java_dev_lab_pureshell_PtyNative_nativeWrite(JNIEnv *env, jobject thiz, jbyteArray buf, jint len) {
    (void)thiz;
    if (g_master < 0) return -1;
    jbyte *bytes = (*env)->GetByteArrayElements(env, buf, NULL);
    if (bytes == NULL) return -1;
    ssize_t n = write(g_master, bytes, (size_t)len);
    (*env)->ReleaseByteArrayElements(env, buf, bytes, JNI_ABORT);
    if (n < 0) return -1;
    return (jint)n;
}

/* Tell the kernel the window size so the child shell enables colour and wraps at the
 * right column. Programs that never receive TIOCSWINSZ stay stuck at 80x24 and look
 * broken in a phone-sized terminal, so this is not optional. */
JNIEXPORT void JNICALL
Java_dev_lab_pureshell_PtyNative_nativeResize(JNIEnv *env, jobject thiz, jint rows, jint cols) {
    (void)thiz;
    if (g_master < 0) return;
    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_row = (unsigned short)rows;
    ws.ws_col = (unsigned short)cols;
    ws.ws_xpixel = (unsigned short)(cols * 8);
    ws.ws_ypixel = (unsigned short)(rows * 16);
    ioctl(g_master, TIOCSWINSZ, &ws);
}

JNIEXPORT void JNICALL
Java_dev_lab_pureshell_PtyNative_nativeClose(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    if (g_master >= 0) {
        close(g_master);
        g_master = -1;
    }
}

/* Reap the child without blocking the UI thread forever.
 *   out_status[0] = exit code, [1] = signal number if it died from one.
 * Returns 1 if a child was reaped, 0 if still running, -1 if nothing to reap. */
JNIEXPORT jint JNICALL
Java_dev_lab_pureshell_PtyNative_nativeWait(JNIEnv *env, jobject thiz, jintArray out_status) {
    (void)thiz;
    int status = 0;
    pid_t r = waitpid(-1, &status, WNOHANG);
    if (r <= 0) return -1;
    jint s[2];
    if (WIFEXITED(status)) {
        s[0] = (jint)WEXITSTATUS(status);
        s[1] = 0;
    } else if (WIFSIGNALED(status)) {
        s[0] = -1;
        s[1] = (jint)WTERMSIG(status);
    } else {
        s[0] = -1;
        s[1] = 0;
    }
    if (out_status != NULL) {
        (*env)->SetIntArrayRegion(env, out_status, 0, 2, s);
    }
    return 1;
}

/*
 * Start the shell.
 *
 * On this Android 17 device, /system/bin/linker64 has NO --library-path option.
 * Its usage is: linker64 PROGRAM [ARGS-FOR-PROGRAM...]. So the argv layout is:
 *   /system/bin/linker64 <appdir>/bin/sh -l
 *
 * The shared-library search path for Termux's busybox stub is supplied in the
 * child environment as LD_LIBRARY_PATH by Bootstrap.childEnv(). Do not reintroduce
 * --library-path here: linker64 exits with "error: expected absolute path" if it
 * sees it.
 *
 * We still exec the real linker64 and pass our own program path as its argument,
 * so the kernel never sees an execve of an app-private ELF. That is what keeps
 * SELinux happy.
 */
JNIEXPORT jint JNICALL
Java_dev_lab_pureshell_PtyNative_nativeSpawn(
        JNIEnv *env, jobject thiz,
        jstring linkerPath, jstring libDir, jstring progPath,
        jobjectArray extraArgs,
        jobjectArray envPairs,
        jint rows, jint cols, jboolean directExec) {
    (void)thiz;
    if (g_master >= 0) return -2; /* already running */

    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_row = (unsigned short)rows;
    ws.ws_col = (unsigned short)cols;

    /* Fetch EVERYTHING from the JVM BEFORE the fork.
     *
     * This is correctness, not style: a forked child of a multithreaded ART process
     * must make only async-signal-safe calls until execve. Calling back into JNI from
     * the child (GetArrayLength / GetObjectArrayElement / GetStringUTFChars) can abort
     * with "libbinder: ProcessState can not be used after fork()" or deadlock on a
     * runtime lock another thread held at fork time. Every string and array element is
     * materialised here, in the parent; the child touches only plain C memory. */
    const char *linker = (*env)->GetStringUTFChars(env, linkerPath, NULL);
    const char *libdir = (*env)->GetStringUTFChars(env, libDir, NULL);
    const char *prog   = (*env)->GetStringUTFChars(env, progPath, NULL);
    (void)libdir;
    if (linker == NULL || prog == NULL) return -3;

    jsize ealen = (*env)->GetArrayLength(env, envPairs);
    char **envp = (char **)calloc((size_t)ealen + 1, sizeof(char *));
    for (jsize i = 0; envp != NULL && i < ealen; i++) {
        jstring e = (jstring)(*env)->GetObjectArrayElement(env, envPairs, i);
        const char *es = (e == NULL) ? NULL : (*env)->GetStringUTFChars(env, e, NULL);
        envp[i] = (es == NULL) ? NULL : strdup(es);
        if (e != NULL && es != NULL) (*env)->ReleaseStringUTFChars(env, e, es);
    }

    /* directExec=1 execs prog itself (a system shell such as /system/bin/sh);
     * directExec=0 execs linker64 with prog as its argument, which is the only way
     * SELinux lets us map an app-private ELF. */
    jsize xlen = (*env)->GetArrayLength(env, extraArgs);
    int base = directExec ? 1 : 2;
    int argc = base + (xlen > 0 ? xlen : 0);
    char **argv = (char **)calloc((size_t)argc + 1, sizeof(char *));
    if (argv != NULL) {
        if (directExec) {
            argv[0] = strdup(prog);
        } else {
            argv[0] = strdup(linker);
            argv[1] = strdup(prog);
        }
        for (jsize i = 0; i < xlen; i++) {
            jstring a = (jstring)(*env)->GetObjectArrayElement(env, extraArgs, i);
            const char *as = (a == NULL) ? NULL : (*env)->GetStringUTFChars(env, a, NULL);
            argv[base + i] = (as == NULL) ? NULL : strdup(as);
            if (a != NULL && as != NULL) (*env)->ReleaseStringUTFChars(env, a, as);
        }
    }

    if (envp == NULL || argv == NULL) {
        free(envp);
        free(argv);
        return -4;
    }

    /* openpty + fork instead of forkpty.
     *
     * bionic's forkpty calls login_tty() in the child and _exit(1)s if ANY of its
     * steps fails, with no errno visible to us - that was the silent exit code 1.
     * Doing the steps here lets us trace each one and, more importantly, treat the
     * controlling tty as best-effort: a shell needs stdio ON a tty, not the
     * TIOCSCTTY ioctl, so a denied ioctl must not kill the session. */
    int master = -1, slave = -1;
    if (openpty(&master, &slave, NULL, NULL, &ws) < 0) return -(2000 + errno);
    pid_t pid = fork();
    if (pid < 0) { close(master); close(slave); return -(1000 + errno); }
    /* Encoded failure codes so Kotlin can report them without liblog:
     *   -(1000+errno) forkpty failed, -(2000+errno) master fd failed.
     *
     * The master check MUST stay in the parent: bionic's forkpty sets
     * *master = -1 in the CHILD after closing it. Checking it before the child
     * branch made the child return to Kotlin instead of exec'ing - the forked
     * child then kept running ART and aborted with
     * "libbinder ProcessState can not be used after fork". The child below may
     * only execve() or _exit(). */
    if (pid < 0) return -(1000 + errno);

    if (pid == 0) {
        /* ---- child: no JNI, no malloc, only async-signal-safe calls ---- */
        /* Trace hook: getenv/open/write/close are safe enough here (no allocation,
         * no locks in bionic), and this is the only way to see where the child
         * dies without liblog. */
        const char *trace = env_lookup(envp, "PURESHELL_TRACE");
        int tfd = -1;
        if (trace) tfd = open(trace, O_WRONLY | O_CREAT | O_APPEND, 0600);
        close(master);
        int e_setsid = 0, e_ctty = 0;
        if (setsid() < 0) e_setsid = errno;
        if (ioctl(slave, TIOCSCTTY, 0) < 0) e_ctty = errno;
        dup2(slave, 0); dup2(slave, 1); dup2(slave, 2);
        if (slave > 2) close(slave);
        /* Start in HOME, not in "/": the env already advertises PWD=$HOME, so a
         * shell whose real cwd is "/" both lies and cannot run `sh script` by
         * relative name. chdir is async-signal-safe; failure is non-fatal. */
        {
            const char *home = env_lookup(envp, "HOME");
            if (home != NULL) (void)!chdir(home);
        }
        if (tfd >= 0) {
            char m[96];
            int n = snprintf(m, sizeof(m), "child setsid_errno=%d tiocsctty_errno=%d\n", e_setsid, e_ctty);
            if (n > 0) (void)!write(tfd, m, (size_t)n);
            close(tfd);
        }
        signal(SIGPIPE, SIG_DFL);
        signal(SIGCHLD, SIG_DFL);
        {
            /* A forked child inherits the JVM's blocked signal mask. On this device
             * signal 36 (SIGRTMIN+2) arrives blocked, which is why the child became a
             * zombie before exec. Unblock it AND ignore it so a stray 36 cannot kill
             * the shell, then reset the standard shell signals. */
            sigset_t set;
            sigemptyset(&set);
            sigaddset(&set, 36);
            sigprocmask(SIG_UNBLOCK, &set, NULL);
            signal(36, SIG_IGN);
        }
        execve(directExec ? prog : linker, argv, envp);
        if (trace) {
            int tfd = open(trace, O_WRONLY | O_CREAT | O_APPEND, 0600);
            if (tfd >= 0) {
                char m[64]; int n = snprintf(m, sizeof(m), "execfailed errno=%d\n", errno);
                if (n > 0) (void)!write(tfd, m, (size_t)n);
                close(tfd);
            }
        }
        {
            char m[320];
            int n = snprintf(m, sizeof(m),
                "\r\n\033[31mPureShell: execve(%s) failed: %s (errno %d)\033[0m\r\n",
                linker, strerror(errno), errno);
            if (n > 0) { ssize_t w = write(2, m, (size_t)n); (void)w; }
        }
        _exit(127);
    }

    /* ---- parent ---- */
    close(slave);
    if (master < 0) return -(2000 + errno);
    for (jsize i = 0; i <= ealen; i++) free(envp[i]);
    free(envp);
    for (int i = 0; i <= argc; i++) free(argv[i]);
    free(argv);
    g_master = master;
    /* Loopback self-test: writing to a pty master normally ECHOes to reads
     * only if the slave side is open. Here the child holds it. */
    /* Non-blocking so the Kotlin reader loop stays responsive to input and never
     * wedges the UI thread on a program that produces nothing. */
    int fl = fcntl(g_master, F_GETFL, 0);
    if (fl >= 0) fcntl(g_master, F_SETFL, fl | O_NONBLOCK);
    return (jint)pid;
}

JNIEXPORT jint JNICALL
Java_dev_lab_pureshell_PtyNative_nativeMaster(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    return (jint)g_master;
}