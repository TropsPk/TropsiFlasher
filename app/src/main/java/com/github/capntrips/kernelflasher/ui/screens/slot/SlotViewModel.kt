package com.github.capntrips.kernelflasher.ui.screens.slot

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.github.capntrips.kernelflasher.SharedViewModels
import com.github.capntrips.kernelflasher.common.KsuPatch
import com.github.capntrips.kernelflasher.AppSettings
import com.github.capntrips.kernelflasher.R
import com.github.capntrips.kernelflasher.common.FlashJournal
import com.github.capntrips.kernelflasher.common.FlashOperations
import com.github.capntrips.kernelflasher.common.PartitionUtil
import com.github.capntrips.kernelflasher.common.extensions.ByteArray.toHex
import com.github.capntrips.kernelflasher.common.extensions.ExtendedFile.inputStream
import com.github.capntrips.kernelflasher.common.extensions.ExtendedFile.outputStream
import com.github.capntrips.kernelflasher.common.types.backups.Backup
import com.github.capntrips.kernelflasher.common.types.partitions.Partitions
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.nio.ExtendedFile
import com.topjohnwu.superuser.nio.FileSystemManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import java.io.File
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import android.os.Environment
import android.os.StatFs
import java.util.zip.ZipFile

class SlotViewModel(
    context: Context,
    private val fileSystemManager: FileSystemManager,
    private val navController: NavController,
    private val _isRefreshing: MutableState<Boolean>,
    val isActive: Boolean,
    val slotSuffix: String,
    val boot: File,
    val initBoot: File?,
    private val _backups: MutableMap<String, Backup>
) : ViewModel() {
    companion object {
        const val TAG: String = "KernelFlasher/SlotState"
        const val HEADER_VER = "HEADER_VER"
        const val KERNEL_FMT = "KERNEL_FMT"
        const val RAMDISK_FMT = "RAMDISK_FMT"
        const val VND_RAMDISK = "VND_RAMDISK"
    }

    data class BootSlotInfo(
        var unbootable: String? = null,
        var successful: String? = null,
    )

    data class BootImgInfo(
        var kernelVersion: String? = null,
        var bootFmt: String? = null,
        var headerVersion: String? = null,
    )

    data class RamdiskInfo(
        var headerVersion: String? = null,
        var ramdiskFmt: String? = null,
        var ramdiskLocation: String? = null,
    )

    data class SlotInfo(
        var bootSlotInfo: BootSlotInfo,
        var bootImgInfo: BootImgInfo,
        var ramdiskInfo: RamdiskInfo,
    )
    
    

    private var _sha1: String? = null
    private val _slotInfo: MutableState<SlotInfo> = mutableStateOf(SlotInfo(BootSlotInfo(), BootImgInfo(), RamdiskInfo()))
    var hasVendorDlkm: Boolean = false
    var isVendorDlkmMapped: Boolean = false
    var isVendorDlkmMounted: Boolean = false
    private val _flashOutput: SnapshotStateList<String> = mutableStateListOf()
    private val _wasFlashSuccess: MutableState<Boolean?> = mutableStateOf(null)
    private val _backupPartitions: SnapshotStateMap<String, Boolean> = mutableStateMapOf()
    private var wasSlotReset: Boolean = false
    private var flashUri: Uri? = null
    private var flashFilename: String? = null
    private val hashAlgorithm: String = "SHA-256"
    private var inInit = true
    private var _error: String? = null
	private val _showCautionDialog: MutableState<Boolean> = mutableStateOf(false)
	private val _showConfirmDialog: MutableState<Boolean> = mutableStateOf(false)
    var flashActionType: String = ""
    var flashActionURI: Uri? = null
    var flashActionPartName: String? = null
    var flashActionDisplayName: String? = null
    var flashActionBlockDevice: String? = null
    var flashActionBackupFirst: Boolean = false
    var flashActionExtraWarning: Boolean = false
    var flashActionSuffixes: List<String> = emptyList()

    val sha1: String?
        get() = _sha1
    val flashOutput: List<String>
        get() = _flashOutput
    val uiPrintedOutput: List<String>
        get() = _flashOutput.filter { it.startsWith("ui_print") }.map { it.substringAfter("ui_print").trim() }.filter { it.isNotEmpty() || it == "" }
    val wasFlashSuccess: MutableState<Boolean?>
        get() = _wasFlashSuccess
    val backupPartitions: MutableMap<String, Boolean>
        get() = _backupPartitions
    val isRefreshing: MutableState<Boolean>
        get() = _isRefreshing
    val hasError: Boolean
        get() = _error != null
    val error: String?
        get() = _error
	val showCautionDialog: Boolean
		get() = _showCautionDialog.value
    val showConfirmDialog: Boolean
        get() = _showConfirmDialog.value
    val slotInfo: SlotInfo
        get() = _slotInfo.value

    init {
        refresh(context)
    }

    private fun extractKernelValues(input: String, key: String, isVendor_boot: Boolean = false): String? {
        val regex = if(isVendor_boot == true) Regex("VND_RAMDISK.*fmt=\\[([^]]+)]") else Regex("$key\\s*\\[([^]]+)]")
        return regex.find(input)?.groupValues?.get(1)
    }

    fun refresh(context: Context) {
        _error = null
        _sha1 = null
        _slotInfo.value.bootSlotInfo = _slotInfo.value.bootSlotInfo.copy(null, null)
        _slotInfo.value.bootImgInfo = _slotInfo.value.bootImgInfo.copy(null, null, null)
        _slotInfo.value.ramdiskInfo = _slotInfo.value.ramdiskInfo.copy(null, null, null)

        if (!isActive) {
            inInit = true
        }

        val magiskboot = File(context.filesDir, "magiskboot")
        val bootctl = File(context.filesDir, "bootctl")
        Shell.cmd("$magiskboot cleanup").exec()

        val unpackBootOutput = mutableListOf<String>()
        Shell.cmd("$magiskboot unpack $boot").to(unpackBootOutput, unpackBootOutput).exec()
        val bootUnpackOp = unpackBootOutput.joinToString("\n")

        if(slotSuffix != "") {
            val resCode1 = Shell.cmd("$bootctl is-slot-bootable " + if (slotSuffix == "_a") "0" else "1").exec().code
            _slotInfo.value.bootSlotInfo.unbootable = if(resCode1 == 0) "No" else "Yes"
            val resCode2 = Shell.cmd("$bootctl is-slot-marked-successful " + if (slotSuffix == "_a") "0" else "1").exec().code
            _slotInfo.value.bootSlotInfo.successful = if(resCode2 == 0) "Yes" else "No"
        }

        _slotInfo.value.bootImgInfo.headerVersion = extractKernelValues(bootUnpackOp.trimIndent(), HEADER_VER)
        _slotInfo.value.bootImgInfo.bootFmt = extractKernelValues(bootUnpackOp.trimIndent(), KERNEL_FMT)
        _slotInfo.value.ramdiskInfo.ramdiskFmt = extractKernelValues(bootUnpackOp.trimIndent(), RAMDISK_FMT)
        if (_slotInfo.value.ramdiskInfo.ramdiskFmt != null)
        {
            _slotInfo.value.ramdiskInfo.ramdiskLocation = "boot.img"
            _slotInfo.value.ramdiskInfo.headerVersion = _slotInfo.value.bootImgInfo.headerVersion
        }
        Log.d(TAG, _slotInfo.value.bootImgInfo.toString())

        if (initBoot != null && _slotInfo.value.ramdiskInfo.ramdiskFmt == null) {
            val unpackInitBootOutput = mutableListOf<String>()
            if(Shell.cmd("$magiskboot unpack $initBoot").to(unpackInitBootOutput, unpackInitBootOutput).exec().isSuccess)
            {
                val initBootUnpackOp = unpackInitBootOutput.joinToString("\n")
                _slotInfo.value.ramdiskInfo.ramdiskFmt = extractKernelValues(initBootUnpackOp.trimIndent(), RAMDISK_FMT)
                _slotInfo.value.ramdiskInfo.ramdiskLocation = "init_boot.img"
            }
        }
        else
        {
            var vendor_boot = PartitionUtil.findPartitionBlockDevice(context, "vendor_boot", slotSuffix)
            val unpackVendorBootOutput = mutableListOf<String>()
            if(Shell.cmd("$magiskboot unpack $vendor_boot").to(unpackVendorBootOutput, unpackVendorBootOutput).exec().isSuccess)
            {
                val vendorBootUnpackOp = unpackVendorBootOutput.joinToString("\n")
                _slotInfo.value.ramdiskInfo.ramdiskFmt = extractKernelValues(vendorBootUnpackOp.trimIndent(), VND_RAMDISK, true)
                _slotInfo.value.ramdiskInfo.ramdiskLocation = "vendor_boot.img"
            }
        }

        val ramdisk = File(context.filesDir, "ramdisk.cpio")
        val kernel = File(context.filesDir, "kernel")

        var vendorDlkm = PartitionUtil.findPartitionBlockDevice(context, "vendor_dlkm", slotSuffix)
        hasVendorDlkm = vendorDlkm != null
        if (hasVendorDlkm) {
            isVendorDlkmMapped = vendorDlkm?.exists() == true
            if (isVendorDlkmMapped) {
                isVendorDlkmMounted = isPartitionMounted(vendorDlkm!!)
                if (!isVendorDlkmMounted) {
                    vendorDlkm = fileSystemManager.getFile("/dev/block/mapper/vendor_dlkm-verity")
                    isVendorDlkmMounted = isPartitionMounted(vendorDlkm)
                }
            } else {
                isVendorDlkmMounted = false
            }
        }

        if (ramdisk.exists()) {
            when (Shell.cmd("$magiskboot cpio ramdisk.cpio test").exec().code) {
                0 -> _sha1 = Shell.cmd("$magiskboot sha1 $boot").exec().out.firstOrNull()
                1 -> _sha1 = Shell.cmd("$magiskboot cpio ramdisk.cpio sha1").exec().out.firstOrNull()
                else -> _error = "Invalid ramdisk in boot.img"
            }
        } else if (kernel.exists()) {
            _sha1 = Shell.cmd("$magiskboot sha1 $boot").exec().out.firstOrNull()
            if(_slotInfo.value.bootImgInfo.headerVersion.equals("4") && _slotInfo.value.ramdiskInfo.ramdiskLocation.equals(null))
            {
                _slotInfo.value.ramdiskInfo.ramdiskLocation = "boot.img"
                _slotInfo.value.ramdiskInfo.ramdiskFmt = "lz4_legacy"
            }
        } else {
            if(_slotInfo.value.bootImgInfo.headerVersion.equals("4") && _slotInfo.value.ramdiskInfo.ramdiskLocation.equals(null))
            {
                _slotInfo.value.ramdiskInfo.ramdiskLocation = "boot.img"
                _slotInfo.value.ramdiskInfo.ramdiskFmt = "lz4_legacy"
            }
            _error = "Unable to generate SHA1 hash. Invalid boot.img or magiskboot unpack failed!"
        }
        Shell.cmd("$magiskboot cleanup").exec()

        PartitionUtil.AvailablePartitions.forEach { partitionName ->
            _backupPartitions[partitionName] = true
        }

        _slotInfo.value.bootImgInfo.kernelVersion = null
        inInit = false
    }

    // TODO: use base class for common functions
    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _isRefreshing.value = true
            try {
                block()
            } catch (e: Exception) {
                withContext (Dispatchers.Main) {
                    Log.e(TAG, e.message, e)
                    navController.navigate("error/${Uri.encode(e.message ?: "Unknown error")}") {
                        popUpTo("main")
                    }
                }
            }
            _isRefreshing.value = false
        }
    }
	
	private fun showCautionDialog() {
		_showCautionDialog.value = true
	}
	
	fun hideCautionDialog() {
		_showCautionDialog.value = false
	}

    fun showConfirmDialog() {
        _showConfirmDialog.value = true
    }

    fun hideConfirmDialog() {
        _showConfirmDialog.value = false
    }

    // TODO: use base class for common functions
    @Suppress("SameParameterValue")
    private fun log(context: Context, message: String, shouldThrow: Boolean = false) {
        Log.d(TAG, message)
        if (!shouldThrow) {
            viewModelScope.launch(Dispatchers.Main) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        } else {
            if (inInit) {
                _error = message
            } else {
                throw Exception(message)
            }
        }
    }

    @Suppress("SameParameterValue")
    private fun uiPrint(message: String) {
        viewModelScope.launch(Dispatchers.Main) {
            _flashOutput.add("ui_print $message")
        }
    }

    // TODO: use base class for common functions
    private fun addMessage(message: String) {
        viewModelScope.launch(Dispatchers.Main) {
            _flashOutput.add(message)
        }
    }

    private fun clearTmp(context: Context) {
        if (flashFilename != null) {
            val zip = File(context.filesDir, flashFilename!!)
            if (zip.exists()) {
                zip.delete()
            }
        }
    }

    @Suppress("FunctionName")
    private fun _clearFlash() {
        _flashOutput.clear()
        _wasFlashSuccess.value = null
    }

    fun clearFlash(context: Context) {
        _clearFlash()
        PartitionUtil.AvailablePartitions.forEach { partitionName ->
            _backupPartitions[partitionName] = true
        }
        launch {
            clearTmp(context)
        }
    }

    // TODO: use base class for common functions
    @SuppressLint("SdCardPath")
    fun saveLog(context: Context) {
        launch {
            val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd--HH-mm"))
            val logName = if (navController.currentDestination!!.route!!.contains("ak3")) {
                "ak3"
            } else if (navController.currentDestination!!.route!!.endsWith("/backup")) {
                "backup"
            } else {
                "flash"
            }
            val log = File("/sdcard/Download/$logName-log--$now.log")
            if (navController.currentDestination!!.route!!.contains("ak3")) {
                log.writeText(flashOutput.filter { !it.matches("""progress [\d.]* [\d.]*""".toRegex()) }.joinToString("\n").replace("""ui_print (.*)\n {6}ui_print""".toRegex(), "$1"))
            } else {
                log.writeText(flashOutput.joinToString("\n"))
            }
            if (log.exists()) {
                log(context, "Saved $logName log to $log")
            } else {
                log(context, "Failed to save $log", shouldThrow = true)
            }
        }
    }

    @Suppress("FunctionName", "SameParameterValue")
    private fun _getKernel(context: Context) {
        val magiskboot = File(context.filesDir, "magiskboot")
        Shell.cmd("$magiskboot unpack $boot").exec()
        val kernel = File(context.filesDir, "kernel")
        if (kernel.exists()) {
            val result = Shell.cmd("strings kernel | grep -E -m1 'Linux version.*#' | cut -d\\  -f3-").exec().out
            if (result.isNotEmpty()) {
                _slotInfo.value.bootImgInfo.kernelVersion = result[0].replace("""\(.+\)""".toRegex(), "").replace("""\s+""".toRegex(), " ")
            }
        }
        Shell.cmd("$magiskboot cleanup").exec()
    }

    fun getKernel(context: Context) {
        launch {
            _getKernel(context)
        }
    }

    private fun isPartitionMounted(partition: File): Boolean {
        @Suppress("LiftReturnOrAssignment")
        if (partition.exists()) {
            val dmPath = Shell.cmd("readlink -f $partition").exec().out[0]
            val mounts = Shell.cmd("mount | grep -w $dmPath").exec().out
            return mounts.isNotEmpty()
        } else {
            return false
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun unmountVendorDlkm(context: Context) {
        launch {
            val httools = File(context.filesDir, "httools_static")
            Shell.cmd("$httools umount vendor_dlkm").exec()
            SharedViewModels.mainViewModel.markRefreshNeeded()
            refresh(context)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun mountVendorDlkm(context: Context) {
        launch {
            val httools = File(context.filesDir, "httools_static")
            Shell.cmd("$httools mount vendor_dlkm").exec()
            SharedViewModels.mainViewModel.markRefreshNeeded()
            refresh(context)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun unmapVendorDlkm(context: Context) {
        launch {
            val lptools = File(context.filesDir, "lptools_static")
            val mapperDir = "/dev/block/mapper"
            val vendorDlkm = fileSystemManager.getFile(mapperDir, "vendor_dlkm$slotSuffix")
            if (vendorDlkm.exists()) {
                val vendorDlkmVerity = fileSystemManager.getFile(mapperDir, "vendor_dlkm-verity")
                if (vendorDlkmVerity.exists()) {
                    Shell.cmd("$lptools unmap vendor_dlkm-verity").exec()
                } else {
                    Shell.cmd("$lptools unmap vendor_dlkm$slotSuffix").exec()
                }
            }
            SharedViewModels.mainViewModel.markRefreshNeeded()
            refresh(context)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun mapVendorDlkm(context: Context) {
        launch {
            val lptools = File(context.filesDir, "lptools_static")
            Shell.cmd("$lptools map vendor_dlkm$slotSuffix").exec()
            SharedViewModels.mainViewModel.markRefreshNeeded()
            refresh(context)
        }
    }

    private fun backupPartition(partition: ExtendedFile, destination: ExtendedFile): String? {
        if (partition.exists()) {
            val messageDigest = MessageDigest.getInstance(hashAlgorithm)
            partition.inputStream().use { inputStream ->
                destination.outputStream().use { outputStream ->
                    DigestOutputStream(outputStream, messageDigest).use { digestOutputStream ->
                        inputStream.copyTo(digestOutputStream)
                    }
                }
            }
            return messageDigest.digest().toHex()
        }
        return null
    }

    /**
     * Copies partitions of this slot into [destination]. Normally the ones ticked in the backup screen
     * are saved; with [only] set, exactly those are saved instead. Progress goes to [say] (the flash
     * log by default).
     */
    private fun backupPartitions(
        context: Context,
        destination: ExtendedFile,
        only: Collection<String>? = null,
        say: ((String) -> Unit)? = null,
        required: Collection<String> = emptyList()
    ): Partitions? {
        val partitions = HashMap<String, String>()
        for (partitionName in PartitionUtil.PartitionNames) {
            val selected = if (only != null) partitionName in only else _backupPartitions[partitionName] == true
            if (selected) {
                val blockDevice = PartitionUtil.findPartitionBlockDevice(context, partitionName, slotSuffix)
                if (blockDevice != null) {
                    if (say != null) say("Saving $partitionName") else addMessage("Saving $partitionName")
                    val hash = backupPartition(blockDevice, destination.getChildFile("$partitionName.img"))
                    if (hash != null) {
                        partitions[partitionName] = hash
                    } else if (partitionName in required) {
                        throw Exception("$partitionName could not be read")
                    }
                } else if (partitionName in required) {
                    throw Exception("$partitionName was not found on this device")
                }
            }
        }
        // An automatic backup is only a safety net if every partition that is about to be written is in it.
        for (name in required) {
            if (name !in partitions) throw Exception("$name was not saved")
        }
        if (partitions.isNotEmpty()) {
            return Partitions.from(partitions)
        }
        return null
    }

    private fun createBackupDir(context: Context, now: String): ExtendedFile {
        @SuppressLint("SdCardPath")
        val externalDir = fileSystemManager.getFile("/sdcard/KernelFlasher")
        if (!externalDir.exists()) {
            if (!externalDir.mkdir()) {
                log(context, "Failed to create KernelFlasher dir on /sdcard", shouldThrow = true)
            }
        }
        val backupsDir = externalDir.getChildFile("backups")
        if (!backupsDir.exists()) {
            if (!backupsDir.mkdir()) {
                log(context, "Failed to create backups dir", shouldThrow = true)
            }
        }
        val backupDir = backupsDir.getChildFile(now)
        if (backupDir.exists()) {
            log(context, "Backup $now already exists", shouldThrow = true)
        } else {
            if (!backupDir.mkdir()) {
                log(context, "Failed to create backup dir", shouldThrow = true)
            }
        }
        return backupDir
    }

    // Id of the journal entry for the job that is running, so the automatic backup can be linked to it.
    private var journalId: Long = 0L

    /**
     * Wraps a job that writes partitions. While it runs the foreground service keeps the app alive and
     * the CPU awake, and the journal records it. Both are closed again however the job ends; if the
     * app dies first, the journal shows the flash as interrupted at the next start.
     */
    private suspend fun flashOperation(context: Context, kind: String, block: suspend () -> Unit) {
        FlashOperations.begin(context, kind)
        val id = FlashJournal.begin(context, kind, slotSuffix)
        journalId = id
        try {
            block()
        } finally {
            FlashJournal.finish(context, id, _wasFlashSuccess.value == true)
            FlashOperations.end(context)
        }
    }

    private fun launchFlash(context: Context, kind: String, block: suspend () -> Unit) {
        launch {
            flashOperation(context, kind, block)
        }
    }

    /**
     * Saves the boot images of the current slot (plus [extraPartition], for example the recovery when a
     * recovery is about to be flashed) before anything is written, if "Backup before flashing" is on.
     * Only the newest few automatic backups are kept. Throws, and so cancels the flash, if the backup
     * cannot be made: flashing without the safety net the user asked for would be worse.
     */
    @OptIn(ExperimentalSerializationApi::class)
    private fun autoBackupBeforeFlash(context: Context, say: (String) -> Unit, extraPartition: String? = null) {
        AppSettings.ensureInit(context)
        if (!AppSettings.backupBeforeFlash) return
        val names = LinkedHashSet<String>()
        for (name in AUTO_BACKUP_PARTITIONS) {
            if (name in PartitionUtil.PartitionNames) names.add(name)
        }
        if (extraPartition != null && extraPartition in PartitionUtil.PartitionNames) {
            names.add(extraPartition)
        }
        var backupDir: ExtendedFile? = null
        try {
            val free = try {
                StatFs(Environment.getExternalStorageDirectory().path).availableBytes
            } catch (e: Exception) {
                Long.MAX_VALUE
            }
            if (free < MIN_FREE_BYTES_FOR_AUTO_BACKUP) {
                throw Exception(context.getString(R.string.auto_backup_low_space))
            }
            val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd--HH-mm-ss"))
            val now = "$AUTO_BACKUP_PREFIX$timestamp$slotSuffix"
            say(context.getString(R.string.auto_backup_saving, now))
            val dir = createBackupDir(context, now)
            backupDir = dir
            val hashes = backupPartitions(
                context, dir, only = names, say = say,
                required = listOf(extraPartition ?: "boot").filter { it in names }
            ) ?: throw Exception("no partition could be read")
            val currentKernelVersion = _slotInfo.value.bootImgInfo.kernelVersion ?: run {
                _getKernel(context)
                _slotInfo.value.bootImgInfo.kernelVersion ?: System.getProperty("os.version")!!
            }
            val backup = Backup(now, "raw", currentKernelVersion, sha1, null, hashes, hashAlgorithm)
            val indentedJson = Json { prettyPrint = true }
            dir.getChildFile("backup.json").outputStream()
                .use { it.write(indentedJson.encodeToString(backup).toByteArray(Charsets.UTF_8)) }
            _backups[now] = backup
            FlashJournal.attachBackup(context, journalId, now)
            say(context.getString(R.string.auto_backup_saved))
            pruneAutoBackups(AppSettings.keepAutoBackups)
        } catch (e: Exception) {
            try {
                backupDir?.deleteRecursively()
            } catch (_: Exception) {
            }
            throw Exception(context.getString(R.string.auto_backup_failed, e.message ?: "unknown error"))
        }
    }

    /** Deletes the oldest automatic backups so that only the newest [keep] stay. */
    private fun pruneAutoBackups(keep: Int) {
        try {
            val backupsDir = fileSystemManager.getFile("/sdcard/KernelFlasher/backups")
            val autos = backupsDir.listFiles()
                ?.filter { it.isDirectory && it.name.startsWith(AUTO_BACKUP_PREFIX) && it.name.endsWith(slotSuffix) }
                ?.sortedByDescending { it.name }
                ?: return
            for (old in autos.drop(keep)) {
                old.deleteRecursively()
                _backups.remove(old.name)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not prune automatic backups", e)
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun backup(context: Context, customName: String = "", slotSuffix: String = "") {
        launch {
            _clearFlash()

            val currentKernelVersion = _slotInfo.value.bootImgInfo.kernelVersion ?: run {
                _getKernel(context)
                _slotInfo.value.bootImgInfo.kernelVersion ?: System.getProperty("os.version")!!
            }

            val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd--HH-mm"))
            // Sanitize the custom name to prevent file system errors
            val safeName = customName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val prefix = if (safeName.isNotBlank()) "${safeName}_" else ""
            
            // Forge the final directory name
            val now = "$prefix$timestamp$slotSuffix"

            val backupDir = createBackupDir(context, now)
            addMessage("Saving backup $now")
            val hashes = backupPartitions(context, backupDir)
            if (hashes == null) {
                log(context, "No partitions saved", shouldThrow = true)
            }
            val jsonFile = backupDir.getChildFile("backup.json")
            val backup = Backup(now, "raw", currentKernelVersion, sha1, null, hashes, hashAlgorithm)
            val indentedJson = Json { prettyPrint = true }
            jsonFile.outputStream().use { it.write(indentedJson.encodeToString(backup).toByteArray(Charsets.UTF_8)) }
            _backups[now] = backup
            addMessage("Backup $now saved")
            _wasFlashSuccess.value = true
            SharedViewModels.mainViewModel.markRefreshNeeded()
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun backupZip(context: Context, callback: () -> Unit) {
        launch {
            val source = context.contentResolver.openInputStream(flashUri!!)
            if (source != null) {
                _getKernel(context)
                val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd--HH-mm"))
                val backupDir = createBackupDir(context, now)
                val jsonFile = backupDir.getChildFile("backup.json")
                val backup = Backup(now, "ak3", _slotInfo.value.bootImgInfo.kernelVersion!!, null, flashFilename)
                val indentedJson = Json { prettyPrint = true }
                jsonFile.outputStream().use { it.write(indentedJson.encodeToString(backup).toByteArray(Charsets.UTF_8)) }
                val destination = backupDir.getChildFile(flashFilename!!)
                source.use { inputStream ->
                    destination.outputStream().use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                _backups[now] = backup
                withContext (Dispatchers.Main) {
                    callback.invoke()
                }
            } else {
                log(context, "AK3 zip is missing", shouldThrow = true)
            }
            SharedViewModels.mainViewModel.markRefreshNeeded()
        }
    }

    private fun resetSlot() {
        val activeSlotSuffix = Shell.cmd("getprop ro.boot.slot_suffix").exec().out[0]
        val newSlot = if (activeSlotSuffix == "_a") "_b" else "_a"
        Shell.cmd("resetprop -n ro.boot.slot_suffix $newSlot").exec()
        wasSlotReset = !wasSlotReset
    }

    @Suppress("FunctionName")
    private suspend fun _checkZip(context: Context, zip: File, callback: (() -> Unit)? = null) {
        if (zip.exists()) {
            try {
                @Suppress("BlockingMethodInNonBlockingContext")
                val zipFile = ZipFile(zip)
                zipFile.use { z ->
                    if (z.getEntry("anykernel.sh") == null) {
                        log(context, "Invalid AK3 zip", shouldThrow = true)
                    }
                    withContext (Dispatchers.Main) {
                        callback?.invoke()
                    }
                }
            } catch (e: Exception) {
                zip.delete()
                throw e
            }
        } else {
            log(context, "Failed to save zip", shouldThrow = true)
        }
    }

    @Suppress("FunctionName")
    private fun _copyFile(context: Context, currentBackup: String, filename: String) {
        flashUri = null
        flashFilename = filename
        @SuppressLint("SdCardPath")
        val externalDir = File("/sdcard/KernelFlasher")
        val backupsDir = fileSystemManager.getFile("$externalDir/backups")
        val backupDir = backupsDir.getChildFile(currentBackup)
        if (!backupDir.exists()) {
            log(context, "Backup $currentBackup does not exists", shouldThrow = true)
        }
        val source = backupDir.getChildFile(flashFilename!!)
        val zip = File(context.filesDir, flashFilename!!)
        source.newInputStream().use { inputStream ->
            zip.outputStream().use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }
    }

    @Suppress("FunctionName")
    private fun _copyFile(context: Context, uri: Uri) {
        flashUri = uri
        flashFilename = if (uri.scheme == "file") {
            File(uri.path ?: "").name
        } else {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                return@use cursor.getString(name)
            } ?: "ak3.zip"
        }
        val source = context.contentResolver.openInputStream(uri)
        val file = File(context.filesDir, flashFilename!!)
        source.use { inputStream ->
            file.outputStream().use { outputStream ->
                inputStream?.copyTo(outputStream)
            }
        }
    }

    @Suppress("FunctionName")
    private fun _copyDriver(context: Context, uri: Uri) {
        flashUri = uri
        flashFilename = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            return@use cursor.getString(name)
        } ?: "kernelsu.ko"
        val source = context.contentResolver.openInputStream(uri)
        val file = File(context.filesDir, "kernelsu.ko")
        source.use { inputStream ->
            file.outputStream().use { outputStream ->
                inputStream?.copyTo(outputStream)
            }
        }
        Shell.cmd("chmod +rwx $file").exec()
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Suppress("FunctionName")
    private suspend fun _flashAk3(context: Context, type: String) {
        if (!isActive) {
            resetSlot()
        }
        val zip = File(context.filesDir.canonicalPath, flashFilename!!)
        _checkZip(context, zip)
        try {
            if (zip.exists()) {
                autoBackupBeforeFlash(context, { uiPrint(it) })
                _wasFlashSuccess.value = false
                val files = File(context.filesDir.canonicalPath)
                val flashScript = File(files, "flash_ak3$type.sh")
                val result = Shell.Builder.create().setFlags(Shell.FLAG_MOUNT_MASTER).build().newJob().add("F=$files Z=\"$zip\" /system/bin/sh $flashScript").to(flashOutput, flashOutput).exec()
                val outputTail = flashOutput.takeLast(5).joinToString("\n")
                val fakeFail = "sched_setattr: not found" in outputTail &&
                        "Done!" in outputTail &&
                        result.code == 127
                if (result.isSuccess || fakeFail) {
                    log(context, "AnyKernel Zip flashed successfully")
                    _wasFlashSuccess.value = true
                } else {
                    log(context, "Failed to flash zip", shouldThrow = false)
//                    Log.e(TAG, "Error: ${result.stderr.joinToString("\n")}")
                }
                clearTmp(context)
            } else {
                log(context, "AK3 zip is missing", shouldThrow = true)
            }
        } catch (e: Exception) {
            clearFlash(context)
            throw e
        } finally {
            uiPrint("")
            if (wasSlotReset) {
                resetSlot()
                viewModelScope.launch(Dispatchers.Main) {
					showCautionDialog() // Show dialog instead of uiPrint
				}
            }
            SharedViewModels.mainViewModel.markRefreshNeeded()
        }
    }
	
	fun switchSlot(context: Context) {
		viewModelScope.launch(Dispatchers.IO) {
			try {
				// Get current slot
				val currentSlot = Shell.cmd("getprop ro.boot.slot_suffix").exec().out.firstOrNull() ?: "_a"
				val targetSlot = if (currentSlot == "_a") "b" else "a"
				
				// Execute bootctl command
                val bootctl = File(context.filesDir, "bootctl")
				val result = Shell.cmd("$bootctl set-active-boot-slot $targetSlot").exec()
				
				if (result.isSuccess) {
					log(context, "Slot was successfully switched to $targetSlot", shouldThrow = false)
				} else {
					log(context, "Failed to switch slot", shouldThrow = false)
				}
			} catch (e: Exception) {
				withContext(Dispatchers.Main) {
					Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
				}
				throw e
			}
		}
	}

    fun flashAk3(context: Context, currentBackup: String, filename: String) {
        launchFlash(context, "AnyKernel zip") {
            _clearFlash()
            _copyFile(context, currentBackup, filename)
            _flashAk3(context, "")
        }
    }

    fun flashAk3(context: Context, uri: Uri) {
        launchFlash(context, "AnyKernel zip") {
            _clearFlash()
            _copyFile(context, uri)
            _flashAk3(context, "")
        }
    }

    fun flashAk3_mkbootfs(context: Context, currentBackup: String, filename: String) {
        launchFlash(context, "AnyKernel zip (mkbootfs)") {
            _clearFlash()
            _copyFile(context, currentBackup, filename)
            _flashAk3(context, "_mkbootfs")
        }
    }

    fun flashAk3_mkbootfs(context: Context, uri: Uri) {
        launchFlash(context, "AnyKernel zip (mkbootfs)") {
            _clearFlash()
            _copyFile(context, uri)
            _flashAk3(context, "_mkbootfs")
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun flashKsuDriver(context: Context, uri: Uri) {
        launchFlash(context, "KernelSU driver") {
            _clearFlash()
            addMessage("Copying KernelSU Driver ...")
            _copyDriver(context, uri)
            if (!isActive) {
                resetSlot()
            }
            val driver = fileSystemManager.getFile(context.filesDir, "kernelsu.ko")
            val newBootImg = File(context.filesDir, "new-boot.img")
            var image: ExtendedFile? = null
            try {
                if (driver.exists()) {
                    addMessage("Copied $flashFilename")
                    autoBackupBeforeFlash(context, { addMessage(it) })
                    _wasFlashSuccess.value = false
                    val partitionName = _slotInfo.value.ramdiskInfo.ramdiskLocation?.removeSuffix(".img") ?: "boot"
                    val magiskboot = File(context.filesDir, "magiskboot")
                    val ksuinit = File(context.filesDir, "ksuinit")
                    Shell.cmd("$magiskboot cleanup").exec()
                    if (newBootImg.exists())
                        newBootImg.delete()
                    addMessage("Unpacking $partitionName")
                    var ramdisk = File(context.filesDir, "ramdisk.cpio")
                    if(partitionName == "boot")
                        Shell.cmd("$magiskboot unpack $boot").exec()
                    else if(partitionName == "init_boot")
                        Shell.cmd("$magiskboot unpack $initBoot").exec()
                    else {
                        var vendor_boot = PartitionUtil.findPartitionBlockDevice(context, "vendor_boot", slotSuffix)
                        Shell.cmd("$magiskboot unpack $vendor_boot").exec()
                        ramdisk = File(context.filesDir, KsuPatch.pickVendorRamdisk { File(context.filesDir, it).exists() } ?: "vendor_ramdisk/ramdisk.cpio")
                    }



                    if (ramdisk.exists()) {
                        if (KsuPatch.isMagiskPatched(Shell.cmd("$magiskboot cpio $ramdisk test").exec().code)) {
                            Shell.cmd("$magiskboot cleanup").exec()
                            log(context, "Cannot work with a Magisk patched image, flash the stock boot image first", shouldThrow = true)
                        }

                        addMessage("Patching Ramdisk")
                        val alreadyPatched = Shell.cmd("$magiskboot cpio $ramdisk 'exists kernelsu.ko'").exec().isSuccess
                        val hasInit = Shell.cmd("$magiskboot cpio $ramdisk 'exists init'").exec().isSuccess
                        val patchArgs = KsuPatch.toShellArgs(KsuPatch.patchCommands(alreadyPatched, hasInit, ksuinit.toString(), driver.toString()))
                        if (!Shell.cmd("$magiskboot cpio $ramdisk $patchArgs").to(flashOutput, flashOutput).exec().isSuccess) {
                            Shell.cmd("$magiskboot cleanup").exec()
                            log(context, "Ramdisk patch failed", shouldThrow = true)
                        }
                        if (!Shell.cmd("$magiskboot cpio $ramdisk 'exists kernelsu.ko'").exec().isSuccess) {
                            Shell.cmd("$magiskboot cleanup").exec()
                            log(context, "Ramdisk patch verification failed", shouldThrow = true)
                        }

                        addMessage("Repacking $partitionName")
                        if(partitionName == "boot")
                            Shell.cmd("$magiskboot repack $boot").exec()
                        else if(partitionName == "init_boot")
                            Shell.cmd("$magiskboot repack $initBoot").exec()
                        else {
                            var vendor_boot = PartitionUtil.findPartitionBlockDevice(context, "vendor_boot", slotSuffix)
                            Shell.cmd("$magiskboot repack $vendor_boot").exec()
                        }

                        if(newBootImg.exists()) {
                            image = fileSystemManager.getFile(context.filesDir, "new-boot.img")
                        }
                        else {
                            Shell.cmd("$magiskboot cleanup").exec()
                            log(context, "Image Repack Failed!", shouldThrow = true)
                        }
                    } else {
                        Shell.cmd("$magiskboot cleanup").exec()
                        log(context, "Ramdisk not found", shouldThrow = true)
                    }
                    Shell.cmd("$magiskboot cleanup").exec()

                    addMessage("Flashing $image to $partitionName$slotSuffix ...")
                    val blockDevice = partitionName.let {
                        PartitionUtil.findPartitionBlockDevice(context,
                            it, slotSuffix)
                    }
                    if (blockDevice != null && blockDevice.exists()) {
                        if (PartitionUtil.isPartitionLogical(context, partitionName)) {
                            if (image != null) {
                                PartitionUtil.flashLogicalPartition(context, image, blockDevice, partitionName, slotSuffix, hashAlgorithm) { message ->
                                    addMessage(message)
                                }
                            }
                        } else {
                            if (image != null) {
                                PartitionUtil.flashBlockDevice(image, blockDevice, hashAlgorithm)
                            }
                        }
                    } else {
                        log(context, "Partition $partitionName$slotSuffix was not found", shouldThrow = true)
                    }
                    addMessage("Flashed ${image?.name} to $partitionName$slotSuffix")
                    addMessage("Cleaning up ...")
                    clearTmp(context)
                    addMessage("Done.")
                    _wasFlashSuccess.value = true
                } else {
                log(context, "KernelSU Driver is missing", shouldThrow = true)
            }
            } catch (e: Exception) {
                clearFlash(context)
                throw e
            } finally {
                addMessage("")
                if (driver.exists())
                    driver.delete()
                if (newBootImg.exists())
                    newBootImg.delete()
                if (wasSlotReset) {
                    resetSlot()
                    viewModelScope.launch(Dispatchers.Main) {
                        showCautionDialog() // Show dialog instead of uiPrint
                    }
                }
            }
            SharedViewModels.mainViewModel.markRefreshNeeded()
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun flashRecoveryZip(context: Context, uri: Uri) {
        launchFlash(context, "Recovery zip") {
            _clearFlash()
            addMessage("Copying zip ...")
            _copyFile(context, uri)
            if (!isActive) {
                resetSlot()
            }
            val zip = File(context.filesDir, flashFilename!!)
            val extracted = File(context.filesDir, "recovery_extracted.img")
            try {
                if (!zip.exists()) {
                    throw Exception("Recovery zip is missing")
                }
                autoBackupBeforeFlash(context, { addMessage(it) }, extraPartition = "recovery")
                _wasFlashSuccess.value = false
                addMessage("Extracting recovery.img ...")
                ZipFile(zip).use { z ->
                    val entry = z.getEntry("recovery.img")
                        ?: z.entries().asSequence().firstOrNull {
                            !it.isDirectory && it.name.substringAfterLast('/') == "recovery.img"
                        }
                        ?: throw Exception("recovery.img not found in zip")
                    z.getInputStream(entry).use { input ->
                        extracted.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                val header = ByteArray(8)
                val headerRead = extracted.inputStream().use { it.read(header) }
                if (headerRead != 8 || String(header, Charsets.US_ASCII) != "ANDROID!") {
                    throw Exception("recovery.img is not a valid Android boot image")
                }
                val image = fileSystemManager.getFile(context.filesDir, extracted.name)
                addMessage("Flashing recovery.img to recovery$slotSuffix ...")
                val blockDevice = PartitionUtil.findPartitionBlockDevice(context, "recovery", slotSuffix)
                if (blockDevice != null && blockDevice.exists()) {
                    PartitionUtil.flashBlockDevice(image, blockDevice, hashAlgorithm)
                } else {
                    throw Exception("Partition recovery$slotSuffix was not found")
                }
                addMessage("Flashed recovery.img to recovery$slotSuffix")
                addMessage("Cleaning up ...")
                clearTmp(context)
                addMessage("Done.")
                _wasFlashSuccess.value = true
            } catch (e: Exception) {
                clearFlash(context)
                throw e
            } finally {
                if (extracted.exists()) {
                    extracted.delete()
                }
                addMessage("")
                if (wasSlotReset) {
                    resetSlot()
                    viewModelScope.launch(Dispatchers.Main) {
                        showCautionDialog()
                    }
                }
                SharedViewModels.mainViewModel.markRefreshNeeded()
            }
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun flashImage(context: Context, uri: Uri, partitionName: String) {
        launchFlash(context, "Image: $partitionName") {
            _clearFlash()
            addMessage("Copying image ...")
            _copyFile(context, uri)
            if (!isActive) {
                resetSlot()
            }
            val image = fileSystemManager.getFile(context.filesDir, flashFilename!!)
            try {
                if (image.exists()) {
                    addMessage("Copied $flashFilename")
                    autoBackupBeforeFlash(context, { addMessage(it) }, extraPartition = partitionName)
                    _wasFlashSuccess.value = false
                    addMessage("Flashing $flashFilename to $partitionName ...")
                    val blockDevice = PartitionUtil.findPartitionBlockDevice(context, partitionName, slotSuffix)
                    if (blockDevice != null && blockDevice.exists()) {
                        if (PartitionUtil.isPartitionLogical(context, partitionName)) {
                            PartitionUtil.flashLogicalPartition(context, image, blockDevice, partitionName, slotSuffix, hashAlgorithm) { message ->
                                addMessage(message)
                            }
                        } else {
                            PartitionUtil.flashBlockDevice(image, blockDevice, hashAlgorithm)
                        }
                    } else {
                        log(context, "Partition $partitionName was not found", shouldThrow = true)
                    }
                    addMessage("Flashed $flashFilename to $partitionName")
                    addMessage("Cleaning up ...")
                    clearTmp(context)
                    addMessage("Done.")
                    _wasFlashSuccess.value = true
                } else {
                    log(context, "Partition image is missing", shouldThrow = true)
                }
            } catch (e: Exception) {
                clearFlash(context)
                throw e
            } finally {
                addMessage("")
                if (wasSlotReset) {
                    resetSlot()
                    viewModelScope.launch(Dispatchers.Main) {
                        showCautionDialog() // Show dialog instead of uiPrint
                    }
                }
                SharedViewModels.mainViewModel.markRefreshNeeded()
            }
        }
    }

    /**
     * Custom partition flash, step 1: validate the typed name for every chosen slot and find
     * the block devices. Shows the confirm dialog only when all of them are valid,
     * otherwise shows the reason and nothing else happens.
     */
    fun prepareCustomFlash(
        context: Context,
        uri: Uri,
        displayName: String,
        rawName: String,
        backupFirst: Boolean,
        target: PartitionUtil.CustomSlotTarget
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val suffixes = when (target) {
                PartitionUtil.CustomSlotTarget.CURRENT -> listOf(slotSuffix)
                PartitionUtil.CustomSlotTarget.SLOT_A -> listOf("_a")
                PartitionUtil.CustomSlotTarget.SLOT_B -> listOf("_b")
                PartitionUtil.CustomSlotTarget.BOTH -> listOf("_a", "_b")
            }
            var rejection: String? = null
            val devicePaths = LinkedHashMap<String, Boolean>()
            try {
                for (suffix in suffixes) {
                    val result = PartitionUtil.resolveCustomPartition(rawName, suffix)
                    if (result is PartitionUtil.CustomPartitionResult.Ok) {
                        devicePaths[result.devicePath] = result.needsExtraWarning
                    } else {
                        rejection = (result as PartitionUtil.CustomPartitionResult.Rejected).reason
                        break
                    }
                }
            } catch (e: Exception) {
                rejection = "Could not check the partition"
            }
            withContext(Dispatchers.Main) {
                val reason = rejection
                if (reason != null) {
                    Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
                } else {
                    flashActionType = "flashCustomImage"
                    flashActionURI = uri
                    flashActionPartName = rawName.trim()
                    flashActionDisplayName = displayName
                    flashActionBlockDevice = devicePaths.keys.joinToString("\n")
                    flashActionBackupFirst = backupFirst
                    flashActionExtraWarning = devicePaths.values.any { it }
                    flashActionSuffixes = suffixes
                    showConfirmDialog()
                }
            }
        }
    }

    /**
     * Custom partition flash, step 2: runs after the user confirmed.
     * Every check and every backup for every target runs before anything is written.
     * Targets are then flashed one at a time and each one is verified before the next starts.
     */
    fun flashCustomImage(
        context: Context,
        uri: Uri,
        partitionName: String,
        displayName: String,
        backupFirst: Boolean,
        suffixes: List<String>
    ) {
        launchFlash(context, "Custom partition: $partitionName") {
            _clearFlash()
            flashUri = uri
            flashFilename = "custom_flash.img"
            try {
                // Resolve every target again. Same partition found twice is flashed once.
                val targets = LinkedHashMap<String, ExtendedFile>()
                for (suffix in suffixes) {
                    val resolved = PartitionUtil.resolveCustomPartition(partitionName, suffix)
                    if (resolved !is PartitionUtil.CustomPartitionResult.Ok) {
                        throw Exception((resolved as PartitionUtil.CustomPartitionResult.Rejected).reason)
                    }
                    targets.putIfAbsent(resolved.devicePath, resolved.blockDevice)
                }
                if (targets.isEmpty()) {
                    throw Exception("No partition selected")
                }

                addMessage("Copying $displayName ...")
                val temporaryFile = File(context.filesDir, "custom_flash.img")
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw Exception("Unable to open the selected file")
                inputStream.use { input ->
                    temporaryFile.outputStream().use { output -> input.copyTo(output) }
                }
                val imageSize = temporaryFile.length()
                if (imageSize <= 0L) {
                    throw Exception("The selected image is empty")
                }
                val magic = ByteArray(4)
                val magicRead = temporaryFile.inputStream().use { it.read(magic) }
                if (magicRead == 4 &&
                    magic[0] == 0x3A.toByte() && magic[1] == 0xFF.toByte() &&
                    magic[2] == 0x26.toByte() && magic[3] == 0xED.toByte()
                ) {
                    throw Exception("This is a sparse image. Convert it to a raw image first")
                }

                // Check every target before touching any of them.
                val sizes = LinkedHashMap<String, Long>()
                for ((path, device) in targets) {
                    val partitionSize = PartitionUtil.blockDeviceSize(device)
                        ?: throw Exception("Unable to read the size of ${device.name}")
                    if (imageSize > partitionSize) {
                        throw Exception("The image is larger than ${device.name}")
                    }
                    sizes[path] = partitionSize
                    addMessage("Checks passed for ${device.name}. Image $imageSize bytes, partition $partitionSize bytes")
                }

                // Back up every target before touching any of them.
                if (backupFirst) {
                    for ((path, device) in targets) {
                        addMessage("Backing up ${device.name} ...")
                        val backupPath = PartitionUtil.backupBlockDevice(device, device.name, sizes[path]!!)
                            ?: throw Exception("Backup of ${device.name} failed. Nothing was flashed")
                        addMessage("Backup saved to $backupPath")
                    }
                }

                _wasFlashSuccess.value = false
                val image = fileSystemManager.getFile(context.filesDir, "custom_flash.img")
                val flashedNames = mutableListOf<String>()
                for ((_, device) in targets) {
                    try {
                        addMessage("Flashing $displayName to ${device.name} ...")
                        val hash = PartitionUtil.flashBlockDevice(image, device, hashAlgorithm)
                        val written = PartitionUtil.sha256OfBlockDevice(device, imageSize)
                        if (written == null) {
                            addMessage("Verification skipped. sha256sum is not available")
                        } else if (written.equals(hash, ignoreCase = true)) {
                            addMessage("Verified ${device.name}. Written data matches the image")
                        } else {
                            throw Exception("Verification of ${device.name} failed. Do not reboot")
                        }
                        flashedNames.add(device.name)
                        addMessage("Flashed $displayName to ${device.name}")
                    } catch (e: Exception) {
                        if (flashedNames.isEmpty()) {
                            throw e
                        }
                        throw Exception("${e.message}. Already flashed: ${flashedNames.joinToString(" and ")}")
                    }
                }

                addMessage("Cleaning up ...")
                clearTmp(context)
                addMessage("Done.")
                _wasFlashSuccess.value = true
            } catch (e: Exception) {
                clearFlash(context)
                throw e
            } finally {
                addMessage("")
                SharedViewModels.mainViewModel.markRefreshNeeded()
            }
        }
    }
}

/** Name prefix of automatic backups made right before a flash; only these are pruned. */
private const val AUTO_BACKUP_PREFIX = "auto_"

/** What an automatic backup saves, if the device has it: everything a kernel flash can touch. */
private val AUTO_BACKUP_PARTITIONS = listOf("boot", "init_boot", "vendor_boot", "vendor_kernel_boot", "dtbo", "vbmeta")

/** Refuse to start an automatic backup with less than this free, so a flash cannot fail half way for lack of space. */
private const val MIN_FREE_BYTES_FOR_AUTO_BACKUP = 400L * 1024 * 1024
