package com.github.capntrips.kernelflasher.ui.screens.updates

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import androidx.room.Room
import com.github.capntrips.kernelflasher.common.types.room.AppDatabase
import com.github.capntrips.kernelflasher.common.types.room.updates.Update
import com.github.capntrips.kernelflasher.common.types.room.updates.UpdateSerializer
import com.topjohnwu.superuser.nio.FileSystemManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.io.path.Path
import kotlin.io.path.name

@ExperimentalSerializationApi
class UpdatesViewModel(
    context: Context,
    @Suppress("unused") private val fileSystemManager: FileSystemManager,
    private val navController: NavController,
    private val _isRefreshing: MutableState<Boolean>
) : ViewModel() {
    companion object {
        const val TAG: String = "KernelFlasher/UpdatesState"
        val lastUpdatedFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }

    private val client = OkHttpClient()
    private val db = Room.databaseBuilder(context, AppDatabase::class.java, "kernel-flasher").build()
    private val updateDao = db.updateDao()
    private val _updates: SnapshotStateList<Update> = mutableStateListOf()

    var currentUpdate: Update? = null
    var changelog: String? = null

    val updates: List<Update>
        get() = _updates
    val isRefreshing: Boolean
        get() = _isRefreshing.value

    private val _isDownloading = mutableStateOf(false)
    private val _downloadProgress = mutableFloatStateOf(-1f)

    /** True while a kernel zip is being downloaded. */
    val isDownloading: Boolean
        get() = _isDownloading.value

    /** 0..1 while the size is known, -1 when it is not. */
    val downloadProgress: Float
        get() = _downloadProgress.floatValue

    init {
        launch {
            val updates = updateDao.getAll()
            viewModelScope.launch(Dispatchers.Main) {
                _updates.addAll(updates)
            }
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            viewModelScope.launch(Dispatchers.Main) {
                _isRefreshing.value = true
            }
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
            viewModelScope.launch(Dispatchers.Main) {
                _isRefreshing.value = false
            }
        }
    }

    @Suppress("SameParameterValue")
    private fun log(context: Context, message: String, shouldThrow: Boolean = false) {
        Log.d(TAG, message)
        if (!shouldThrow) {
            viewModelScope.launch(Dispatchers.Main) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        } else {
            throw Exception(message)
        }
    }

    fun clearCurrent() {
        currentUpdate = null
        changelog = null
    }

    fun add(url: String, callback: (updateId: Int) -> Unit) {
        launch {
            val request = Request.Builder()
                .url(url)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Unexpected response: $response")
                val update: Update = Json.decodeFromString(UpdateSerializer, response.body!!.string())
                update.updateUri = url
                update.lastUpdated = Date()
                val updateId = updateDao.insert(update).toInt()
                val inserted = updateDao.load(updateId)
                withContext (Dispatchers.Main) {
                    _updates.add(inserted)
                    callback.invoke(updateId)
                }
            }
        }
    }

    fun update() {
        launch {
            val request = Request.Builder()
                .url(currentUpdate!!.updateUri!!)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Unexpected response: $response")
                val update: Update = Json.decodeFromString(UpdateSerializer, response.body!!.string())
                currentUpdate!!.let {
                    withContext (Dispatchers.Main) {
                        it.kernelName = update.kernelName
                        it.kernelVersion = update.kernelVersion
                        it.kernelLink = update.kernelLink
                        it.kernelChangelogUrl = update.kernelChangelogUrl
                        it.kernelDate = update.kernelDate
                        it.kernelSha1 = update.kernelSha1
                        it.supportLink = update.supportLink
                        it.lastUpdated = Date()
                        viewModelScope.launch(Dispatchers.IO) {
                            updateDao.update(it)
                        }
                    }
                }
            }
        }
    }

    fun downloadChangelog(callback: () -> Unit) {
        launch {
            val request = Request.Builder()
                .url(currentUpdate!!.kernelChangelogUrl)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Unexpected response: $response")
                changelog = response.body!!.string()
                withContext (Dispatchers.Main) {
                    callback.invoke()
                }
            }
        }
    }

    private fun insertDownload(context: Context, filename: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues()
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        values.put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        return resolver.insert(MediaStore.Files.getContentUri("external"), values)
    }

    fun downloadKernel(context: Context) {
        launch {
            val remoteUri = Uri.parse(currentUpdate!!.kernelLink)
            val filename = Path(remoteUri.path!!).name
            val localUri = insertDownload(context, filename)
            localUri!!.let { uri ->
                val request = Request.Builder()
                    .url(remoteUri.toString())
                    .build()

                val expectedSha1 = currentUpdate!!.kernelSha1.trim().lowercase()
                _isDownloading.value = true
                _downloadProgress.floatValue = -1f
                try {
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("Unexpected response: $response")
                        val body = response.body!!
                        val total = body.contentLength()
                        val digest = MessageDigest.getInstance("SHA-1")
                        var done = 0L
                        var lastPercent = -1
                        body.byteStream().use { inputStream ->
                            context.contentResolver.openOutputStream(uri)!!.use { outputStream ->
                                val buffer = ByteArray(1 shl 16)
                                while (true) {
                                    val n = inputStream.read(buffer)
                                    if (n < 0) break
                                    outputStream.write(buffer, 0, n)
                                    digest.update(buffer, 0, n)
                                    done += n
                                    if (total > 0) {
                                        val percent = (done * 100 / total).toInt()
                                        if (percent != lastPercent) {
                                            lastPercent = percent
                                            _downloadProgress.floatValue = percent / 100f
                                        }
                                    }
                                }
                            }
                        }
                        val actualSha1 = digest.digest().joinToString("") { "%02x".format(it) }
                        if (expectedSha1.length == 40 && expectedSha1 != actualSha1) {
                            // The file is not what the update feed promised, so do not leave it lying around.
                            try {
                                context.contentResolver.delete(uri, null, null)
                            } catch (_: Exception) {
                            }
                            throw IOException("Download does not match its SHA-1 and was deleted (expected $expectedSha1, got $actualSha1)")
                        }
                        log(context, if (expectedSha1.length == 40) "Saved $filename to Downloads (SHA-1 verified)" else "Saved $filename to Downloads")
                    }
                } catch (e: Exception) {
                    // Never leave an empty or half-written zip in Downloads.
                    try {
                        context.contentResolver.delete(uri, null, null)
                    } catch (_: Exception) {
                    }
                    throw e
                } finally {
                    _isDownloading.value = false
                    _downloadProgress.floatValue = -1f
                }
            }
        }
    }

    fun delete(callback: () -> Unit) {
        launch {
            updateDao.delete(currentUpdate!!)
            withContext (Dispatchers.Main) {
                _updates.remove(currentUpdate!!)
                callback.invoke()
                currentUpdate = null
            }
        }
    }
}