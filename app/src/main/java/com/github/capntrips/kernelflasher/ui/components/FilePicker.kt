package com.github.capntrips.kernelflasher.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * True while the system file picker is open. MainActivity checks it in onResume so that coming back
 * from the picker does not trigger a refresh that would wipe the screen state.
 */
object PickerState {
    @Volatile
    var awaiting = false
}

/**
 * Returns a function that opens the system file picker. [onPicked] is called only for a file whose
 * name ends with [validExtension] (for example "zip" or "img"); anything else shows a short message.
 */
@Composable
fun rememberFilePicker(validExtension: String, onPicked: (Uri) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latestOnPicked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val name = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1 && cursor.moveToFirst()) cursor.getString(index) else null
            }
            if (name != null && name.endsWith(validExtension, ignoreCase = true)) {
                latestOnPicked(uri)
            } else {
                Toast.makeText(
                    context.applicationContext,
                    "Invalid file selected! Choose a .$validExtension file.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        PickerState.awaiting = false
    }
    return {
        PickerState.awaiting = true
        launcher.launch("*/*")
    }
}
