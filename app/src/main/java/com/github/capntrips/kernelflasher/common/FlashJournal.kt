package com.github.capntrips.kernelflasher.common

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** One flash, backup-and-flash or restore, as remembered by [FlashJournal]. */
@Serializable
data class FlashRecord(
    val id: Long,
    /** Human readable, e.g. "AnyKernel zip" or "Image: boot". */
    val kind: String,
    val slot: String,
    val startedAt: Long,
    /** Value of /proc/sys/kernel/random/boot_id when the job started; it changes on every reboot. */
    val bootId: String,
    /** running, success, failed or interrupted */
    val status: String,
    val finishedAt: Long? = null,
    /** Id of the automatic backup taken just before this flash, if any. */
    val backup: String? = null,
    /** working, issue or dismissed, once the user has answered. */
    val feedback: String? = null
)

enum class PendingKind { Interrupted, Rebooted }

data class PendingFlash(val kind: PendingKind, val record: FlashRecord)

/**
 * Small persistent log of recent flashes. It does two jobs:
 *  - If the app died in the middle of a flash, the next start knows (status "running" turns into
 *    "interrupted") and can warn that the boot image may be incomplete.
 *  - After a successful flash, the next start with a different boot id means the phone rebooted, so
 *    it can ask whether the new kernel boots fine and remember the answer.
 */
object FlashJournal {
    private const val FILE_NAME = "flash_journal.json"
    private const val MAX_RECORDS = 20
    private const val PROMPT_WINDOW_MS = 14L * 24 * 60 * 60 * 1000

    const val STATUS_RUNNING = "running"
    const val STATUS_SUCCESS = "success"
    const val STATUS_FAILED = "failed"
    const val STATUS_INTERRUPTED = "interrupted"
    const val FEEDBACK_WORKING = "working"
    const val FEEDBACK_ISSUE = "issue"
    const val FEEDBACK_DISMISSED = "dismissed"

    private val json = Json { ignoreUnknownKeys = true }
    private var loaded = false

    /** Newest first. */
    val records = mutableStateListOf<FlashRecord>()

    var pending by mutableStateOf<PendingFlash?>(null)
        private set

    /** Reads the journal once per process and works out what, if anything, to ask the user. */
    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val list = try {
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists()) json.decodeFromString<List<FlashRecord>>(file.readText()) else emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        // A fresh process cannot have a job in progress, so anything still "running" was cut short.
        val reconciled = list.map {
            if (it.status == STATUS_RUNNING) it.copy(status = STATUS_INTERRUPTED, finishedAt = it.finishedAt ?: it.startedAt) else it
        }
        records.clear()
        records.addAll(reconciled.take(MAX_RECORDS))
        if (reconciled != list) persist(context)
        recomputePending()
    }

    /** Records the start of a job and returns its id. */
    @Synchronized
    fun begin(context: Context, kind: String, slot: String): Long {
        load(context)
        val now = System.currentTimeMillis()
        val record = FlashRecord(
            id = now,
            kind = kind,
            slot = slot,
            startedAt = now,
            bootId = currentBootId(),
            status = STATUS_RUNNING
        )
        records.add(0, record)
        while (records.size > MAX_RECORDS) records.removeAt(records.lastIndex)
        persist(context)
        return record.id
    }

    @Synchronized
    fun attachBackup(context: Context, id: Long, backupId: String) {
        update(context, id) { it.copy(backup = backupId) }
    }

    @Synchronized
    fun finish(context: Context, id: Long, success: Boolean) {
        update(context, id) {
            it.copy(
                status = if (success) STATUS_SUCCESS else STATUS_FAILED,
                finishedAt = System.currentTimeMillis()
            )
        }
    }

    /** Stores the user's answer to the banner and hides it. */
    @Synchronized
    fun answer(context: Context, id: Long, feedback: String) {
        update(context, id) { it.copy(feedback = feedback) }
    }

    private fun update(context: Context, id: Long, change: (FlashRecord) -> FlashRecord) {
        val index = records.indexOfFirst { it.id == id }
        if (index < 0) return
        records[index] = change(records[index])
        persist(context)
        recomputePending()
    }

    private fun recomputePending() {
        val bootNow = currentBootId()
        val now = System.currentTimeMillis()
        val interrupted = records.firstOrNull { it.status == STATUS_INTERRUPTED && it.feedback == null }
        pending = when {
            interrupted != null -> PendingFlash(PendingKind.Interrupted, interrupted)
            else -> records.firstOrNull {
                it.status == STATUS_SUCCESS &&
                    it.feedback == null &&
                    it.bootId.isNotEmpty() &&
                    bootNow.isNotEmpty() &&
                    it.bootId != bootNow &&
                    now - it.startedAt < PROMPT_WINDOW_MS
            }?.let { PendingFlash(PendingKind.Rebooted, it) }
        }
    }

    private fun persist(context: Context) {
        try {
            val file = File(context.filesDir, FILE_NAME)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(json.encodeToString(records.toList()))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        } catch (_: Exception) {
            // The journal is a convenience; failing to write it must never stop a flash.
        }
    }

    private fun currentBootId(): String = try {
        File("/proc/sys/kernel/random/boot_id").readText().trim()
    } catch (e: Exception) {
        ""
    }
}
