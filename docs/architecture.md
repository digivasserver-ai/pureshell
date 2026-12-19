---
layout: default
title: Architecture — PureShell
---

# Architecture

## Overview

PureShell uses a **PTY/JNI bridge** to provide a real shell inside an Android app sandbox.

```
┌─────────────────────────────────────────────────────────┐
│                    Android App                          │
├─────────────────────────────────────────────────────────┤
│  Kotlin UI (TerminalView, Dashboard, Settings)         │
├─────────────────────────────────────────────────────────┤
│  ShellSession (PTY owner)                              │
│  ├── PTY Master (Java) ←→ PTY Slave (Native)           │
│  └── fork()/execve() shell on slave                    │
├─────────────────────────────────────────────────────────┤
│  JNI Bridge (ptyjni.c)                                 │
│  ├── openpty()                                         │
│  ├── fork() + execve()                                 │
│  ├── read()/write() byte shuttle                       │
│  └── ioctl() for window size                           │
├─────────────────────────────────────────────────────────┤
│  Native Shell (shell.c / /system/bin/sh)               │
│  └── fork/execvp/waitpid loop                          │
└─────────────────────────────────────────────────────────┘
```

## Two Shell Modes

| Mode | Shell | Use Case |
|------|-------|----------|
| **Bundled** | `shell.c` (2197 lines, Apache-2.0) | Full control, no GPL |
| **System** | `/system/bin/sh` (mksh) | Compatibility, POSIX |

Both use the **same PTY path** — only the executable changes.

## PTY/JNI Bridge

### Native Side (`ptyjni.c`)
```c
// Open PTY master/slave pair
int openpty(int *master, int *slave, char *name, ...)

// Fork and exec shell on slave
pid_t fork_exec(const char *shell_path, char *const argv[])

// Byte shuttle (Java ↔ Native)
JNIEXPORT jint JNICALL read_bytes(...)
JNIEXPORT jint JNICALL write_bytes(...)
```

### Java Side (`PtyNative.kt`)
```kotlin
external fun openpty(): IntArray  // returns [masterFd, slaveFd]
external fun forkExec(shellPath: String): Int  // returns PID
external fun readBytes(fd: Int, buffer: ByteArray): Int
external fun writeBytes(fd: Int, buffer: ByteArray): Int
external fun setWindowSize(fd: Int, rows: Int, cols: Int)
```

## Shell Implementation (`shell.c`)

2197 lines, Apache-2.0, fork/execvp/waitpid loop:
```c
int main(int argc, char *argv[]) {
    while (1) {
        print_prompt();
        char *line = read_line();
        if (!line) break;
        execute_line(line);
    }
    return 0;
}
```
- Builtins: `cd`, `pwd`, `exit`, `uname`, `ps` (via `/proc`), `kill`, `sysctl`
- External: `fork()` + `execvp()` + `waitpid()`
- No readline, no job control, no aliases

## HTTP API Server

Embedded in `SyncService` (foreground service):
- Port: 8795 (configurable)
- Bind: Loopback only (default), LAN opt-in
- Auth: Bearer token (auto-generated)
- Endpoints:
  - `GET /health` — health check
  - `GET /status` — sync status JSON
  - `GET /tools` — list tools
  - `POST /tool/<name>` — run sync tool
  - `GET/POST /endpoint` — ADB endpoint
  - `POST /shizuku` — start Shizuku

Auth: `Authorization: Bearer <token>` or `?token=` query

## Build System

- **JNI**: Prebuilt `libptyjni.so` (Termux clang, aarch64)
- **Shell**: Compiled separately with Termux clang
- **APK**: Debug 898 KB, Release TBD
- **No androidx**: Zero AAR dependencies

## Verification

| Artifact | Command | Expected |
|----------|---------|----------|
| Source | `wc -l -c shell.c` | 2563 / 92534 |
| Binary (SDK committed) | `wc -c pureshell-sdk/src/main/assets/bin/sh` | 62328 |
| ELF | `readelf -h` | ELF64 AArch64 PIE |
| APK | `unzip -l` | 10 native artifacts (4 ABI `libptyjni.so` + 1 `libpejni.so` + 5 `sh`) |
| GPL | `grep -ci gpl` | 0 |

## Security Model

| Layer | Protection |
|-------|------------|
| **App Sandbox** | UID isolation, SELinux |
| **PTY** | No extra permissions |
| **API** | Bearer token required |
| **Network** | Loopback only (default) |
| **Auth** | Constant-time token compare |
| **Token** | 32-byte secure random |

## Verification Commands

```bash
# Source
wc -l -c app/src/main/c/shell.c
# 2563 92534

# Binary
wc -c app/src/main/assets/bin/sh
# 62328

# ELF
readelf -h app/src/main/assets/bin/sh
# Class: ELF64, Machine: AArch64, Type: DYN, Entry: 0x3200
# Interpreter: /system/bin/linker64

# APK
unzip -l app-debug.apk | grep -E '\.so$|bin/sh'
# 10 native artifacts: 4x libptyjni.so (12208/10456/9500/11512) + 1x libpejni.so (8752) + 5x sh (62328/62328/65516/60576/65744)

# GPL check
unzip -l app-debug.apk | grep -ci gpl
# 0

# Checkout
git rev-parse HEAD
```
EOF