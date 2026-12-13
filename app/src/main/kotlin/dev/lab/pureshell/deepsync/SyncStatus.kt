package dev.lab.pureshell.deepsync

/** Snapshot of sync health, read from state files the shell scripts write. */
data class SyncStatus(
    val github: String = "unknown",
    val gitlab: String = "unknown",
    val memory: String = "unknown",
    val storage: String = "unknown",
    val lastSavepoint: String = "never",
    val adbEndpoint: String = "none",
    val shizuku: String = "down",
    val apiPort: Int = 0
)
