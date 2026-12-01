package com.github.capntrips.kernelflasher.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.capntrips.kernelflasher.R
import com.github.capntrips.kernelflasher.common.ZipProblem
import com.github.capntrips.kernelflasher.common.ZipReview
import com.github.capntrips.kernelflasher.ui.theme.LogError
import com.github.capntrips.kernelflasher.ui.theme.LogWarning

/**
 * What the pre-flash zip check found: size, SHA-256, kernel name, supported devices, and any
 * warning (device mismatch, in orange) or hard problem (in red, the Flash button is disabled).
 * Shows a small spinner while [review] is still being worked out.
 */
@Composable
fun ZipReviewBlock(review: ZipReview?) {
    val context = LocalContext.current
    if (review == null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.zip_checking), style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        review.problems.forEach { (problem, arg) ->
            Text(
                text = when (problem) {
                    ZipProblem.Invalid -> stringResource(R.string.zip_problem_invalid)
                    ZipProblem.NoScript -> stringResource(R.string.zip_problem_no_script)
                    ZipProblem.UnsafePath -> stringResource(R.string.zip_problem_unsafe, arg)
                    ZipProblem.Duplicate -> stringResource(R.string.zip_problem_duplicate, arg)
                    ZipProblem.TooMany -> stringResource(R.string.zip_problem_too_many)
                },
                color = LogError,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (review.deviceMismatch) {
            Text(
                text = stringResource(R.string.zip_device_mismatch, review.yourDevice),
                color = LogWarning,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            text = stringResource(
                R.string.zip_size,
                Formatter.formatShortFileSize(context, review.sizeBytes)
            ),
            style = MaterialTheme.typography.bodySmall
        )
        review.kernelString?.let {
            Text(stringResource(R.string.zip_kernel, it), style = MaterialTheme.typography.bodySmall)
        }
        if (review.deviceNames.isNotEmpty()) {
            Text(
                stringResource(R.string.zip_devices, review.deviceNames.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall
            )
        } else if (!review.isBlocked) {
            Text(stringResource(R.string.zip_no_device_check), style = MaterialTheme.typography.bodySmall)
        }
        if (review.sha256.isNotEmpty()) {
            SelectionContainer {
                Text(
                    text = stringResource(R.string.zip_sha256, review.sha256),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                )
            }
        }
    }
}
