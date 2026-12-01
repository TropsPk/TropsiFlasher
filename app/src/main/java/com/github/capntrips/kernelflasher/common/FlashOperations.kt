package com.github.capntrips.kernelflasher.common

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.github.capntrips.kernelflasher.AppSettings
import com.github.capntrips.kernelflasher.FlashForegroundService
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tracks running flash / backup / restore jobs. While at least one is running, the foreground
 * service is up. Call [begin] before the work and [end] in a finally block after it.
 */
object FlashOperations {
    private const val TAG = "FlashOperations"
    /** Android kills a foreground service that is stopped before it finished starting, so wait a moment. */
    private const val MIN_SERVICE_UPTIME_MS = 1500L

    private val active = AtomicInteger(0)
    @Volatile
    private var startedAt = 0L

    fun begin(context: Context, title: String) {
        val app = context.applicationContext
        if (active.getAndIncrement() == 0) {
            askNotificationPermissionOnce(context)
            try {
                startedAt = System.currentTimeMillis()
                ContextCompat.startForegroundService(
                    app,
                    Intent(app, FlashForegroundService::class.java)
                        .putExtra(FlashForegroundService.EXTRA_TITLE, title)
                )
            } catch (e: Exception) {
                // The flash is more important than the notification, so carry on without the service.
                Log.w(TAG, "Could not start the foreground service", e)
            }
        }
    }

    fun end(context: Context) {
        if (active.decrementAndGet() <= 0) {
            active.set(0)
            val remaining = MIN_SERVICE_UPTIME_MS - (System.currentTimeMillis() - startedAt)
            if (remaining > 0) {
                try {
                    Thread.sleep(remaining)
                } catch (_: InterruptedException) {
                }
            }
            try {
                val app = context.applicationContext
                app.stopService(Intent(app, FlashForegroundService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Could not stop the foreground service", e)
            }
        }
    }

    /** Asks for the notification permission (Android 13+) the first time a flash starts, never again. */
    private fun askNotificationPermissionOnce(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        AppSettings.ensureInit(context)
        if (AppSettings.hasAskedNotificationPermission()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) return
        val activity = context as? Activity ?: return
        AppSettings.markNotificationPermissionAsked()
        Handler(Looper.getMainLooper()).post {
            try {
                activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4711)
            } catch (e: Exception) {
                Log.w(TAG, "Could not ask for notification permission", e)
            }
        }
    }
}
