package com.github.capntrips.kernelflasher

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

interface GitHubApi {
    @GET("repos/TropsPk/TropsiFlasher/releases/latest")
    suspend fun getLatestRelease(): Response<AppUpdater.GitHubRelease>
}

object AppUpdater {

    data class GitHubAsset(
        val name: String,
        @SerializedName("browser_download_url") val downloadUrl: String,
        // GitHub reports a checksum for release assets as "sha256:<hex>"; older releases have none.
        val digest: String? = null
    )

    data class GitHubRelease(
        @SerializedName("tag_name") val tagName: String,
        val body: String?,
        val assets: List<GitHubAsset>
    )

    private val api: GitHubApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .addConverterFactory(GsonConverterFactory.create(Gson()))
        .build()
        .create(GitHubApi::class.java)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // "v1.2.3-beta" -> [1, 2, 3]. Anything after a '-' or '+' is ignored.
    private fun versionParts(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
            .split(".")
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    // True when [latest] is a higher version than [current]. Compared part by part from the left,
    // so 1.1.0 is newer than 1.0.9, and 1.6 equals 1.6.0.
    internal fun isNewer(latest: String, current: String): Boolean {
        val l = versionParts(latest)
        val c = versionParts(current)
        for (i in 0 until maxOf(l.size, c.size)) {
            val a = l.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    suspend fun hasActiveInternetConnection(): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://connectivitycheck.gstatic.com/generate_204")
            val connection = url.openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", "Android")
            connection.connectTimeout = 1500
            connection.connect()
            return@withContext connection.responseCode == 204
        } catch (e: IOException) {
            return@withContext false
        }
    }

    // Checks if an update is available
    suspend fun checkForUpdate(
        context: Context,
        currentVersion: String,
        onShowDialog: (String, List<String>, () -> Unit) -> Unit
    ) {
        val response = try {
            api.getLatestRelease()
        } catch (e: Exception) {
            return // offline or rate limited: just skip the check
        }
        if (response.isSuccessful) {
            val release = response.body() ?: return
            val latestVersion = release.tagName.removePrefix("v")
            if (isNewer(latestVersion, currentVersion)) {
                val apk = release.assets.find { it.name.endsWith(".apk") } ?: return
                val dialogTitle = "New version: $latestVersion"
                val dialogLines = listOf(
                    "Changelog:",
                    *release.body.orEmpty().split("\n").toTypedArray()
                )
                val confirmAction = { downloadAndInstallApk(context, apk, latestVersion) }
                onShowDialog(dialogTitle, dialogLines, confirmAction)
            }
        }
    }

    private fun toast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun downloadAndInstallApk(context: Context, asset: GitHubAsset, latestVersion: String) {
        val appContext = context.applicationContext
        Toast.makeText(context, "Downloading Update in Background. Don't perform any operations till update is completed!", Toast.LENGTH_LONG).show()
        val request = DownloadManager.Request(Uri.parse(asset.downloadUrl))
        request.setTitle("TropsiFlasher update $latestVersion")
        request.setDescription("Downloading update...")
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "TropsiFlasher_$latestVersion.apk")
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)

        val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = manager.enqueue(request)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                val downloadId = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id != downloadId) return
                // This download is ours and it is finished, so stop listening (the old code never did).
                try {
                    appContext.unregisterReceiver(this)
                } catch (_: IllegalArgumentException) {
                }
                val apkUri = manager.getUriForDownloadedFile(id)
                if (apkUri == null) {
                    toast(appContext, "Update download failed")
                    return
                }
                scope.launch { verifyAndInstall(appContext, apkUri, asset) }
            }
        }

        val intentFilter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        // The completion broadcast comes from the download provider, which is another process.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, intentFilter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(receiver, intentFilter)
        }
    }

    // Copies the download to our cache, checks it, and only then opens the installer.
    private fun verifyAndInstall(context: Context, apkUri: Uri, asset: GitHubAsset) {
        val copy = File(context.cacheDir, "update.apk")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(apkUri)?.use { input ->
                copy.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                    }
                }
            } ?: throw IOException("Cannot read the downloaded file")
            val sha256 = digest.digest().toHexString()

            val expected = asset.digest?.removePrefix("sha256:")?.lowercase()
            if (!expected.isNullOrEmpty() && asset.digest!!.startsWith("sha256:") && expected != sha256) {
                toast(context, "Update rejected: the download is corrupted")
                return
            }
            if (!signedBySameKey(context, copy)) {
                toast(context, "Update rejected: it is not signed with the same key as this app")
                return
            }

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(installIntent)
        } catch (e: Exception) {
            toast(context, "Update failed: ${e.message}")
        } finally {
            copy.delete()
        }
    }

    // True when the downloaded APK is signed by the same key as the app that is running.
    private fun signedBySameKey(context: Context, apk: File): Boolean {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val installed = pm.getPackageInfo(context.packageName, flags)
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return false
        val installedSigners = currentSigners(installed)
        val archiveSigners = allSigners(archive)
        return installedSigners.isNotEmpty() && archiveSigners.containsAll(installedSigners)
    }

    // The key(s) the installed app is signed with right now.
    private fun currentSigners(info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        return signing.apkContentsSigners.map { sha256(it.toByteArray()) }.toSet()
    }

    // Every key the APK has been signed with, including older ones after a key rotation.
    private fun allSigners(info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        val signatures = if (signing.hasMultipleSigners()) {
            signing.apkContentsSigners
        } else {
            signing.signingCertificateHistory
        }
        return signatures.map { sha256(it.toByteArray()) }.toSet()
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    private fun ByteArray.toHexString(): String = joinToString("") { "%02x".format(it) }
}
