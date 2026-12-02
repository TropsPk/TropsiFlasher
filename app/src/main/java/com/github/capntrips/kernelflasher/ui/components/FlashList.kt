package com.github.capntrips.kernelflasher.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.ExperimentalUnitApi
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.github.capntrips.kernelflasher.AppSettings
import com.github.capntrips.kernelflasher.R
import com.github.capntrips.kernelflasher.ui.theme.LogError
import com.github.capntrips.kernelflasher.ui.theme.LogSuccess
import com.github.capntrips.kernelflasher.ui.theme.LogWarning
import com.github.capntrips.kernelflasher.ui.theme.glowEnabled
import com.github.capntrips.kernelflasher.ui.theme.palette

private enum class LogKind { Plain, Error, Warning, Success }

private val errorWords = listOf(
    "error", "fail", "abort", "cannot", "can't", "unable", "not found",
    "denied", "invalid", "corrupt", "mismatch", "unsupported"
)
private val warningWords = listOf("warn", "caution", "skipp", "deprecated")
private val successWords = listOf("success", "done", "complete", "finished", "verified")

/** Picks a colour class for one log line. Errors win over warnings, warnings over successes. */
private fun classify(line: String): LogKind {
    val l = line.lowercase()
    return when {
        errorWords.any { l.contains(it) } -> LogKind.Error
        warningWords.any { l.contains(it) } -> LogKind.Warning
        successWords.any { l.contains(it) } -> LogKind.Success
        else -> LogKind.Plain
    }
}

/**
 * Log card. Lines are coloured (red errors, orange warnings, green successes), the header shows a
 * Running / Completed / Failed pill, the text can be selected, and a finished log can be copied or shared.
 * [isRunning] and [wasSuccessful] are optional; without them the log looks like a plain one.
 */
@ExperimentalUnitApi
@Composable
fun ColumnScope.FlashList(
    cardTitle: String,
    output: List<String>,
    isRunning: Boolean = false,
    wasSuccessful: Boolean? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val context = LocalContext.current
    val p = palette
    val glowOn = glowEnabled && isRunning

    // A screen that turns off in the middle of a flash is the last thing you want, so keep it awake
    // while the job runs (can be turned off in Settings). It is released again when the job ends
    // or the screen is left.
    val view = LocalView.current
    val keepAwake = isRunning && AppSettings.keepScreenOn
    DisposableEffect(keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose { view.keepScreenOn = false }
    }
    val listState = rememberLazyListState()
    var hasDragged by remember { mutableStateOf(false) }
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    if (isDragged) {
        hasDragged = true
    }
    var shouldScroll = false
    if (!hasDragged) {
        if (listState.layoutInfo.visibleItemsInfo.firstOrNull()?.index != null) {
            if (listState.layoutInfo.totalItemsCount - listState.layoutInfo.visibleItemsInfo.size > listState.layoutInfo.visibleItemsInfo.firstOrNull()?.index!!) {
                shouldScroll = true
            }
        }
    }
    LaunchedEffect(shouldScroll) {
        listState.animateScrollToItem(output.size)
    }

    val badge: String? = when {
        isRunning -> stringResource(R.string.log_running)
        wasSuccessful == true -> stringResource(R.string.log_completed)
        wasSuccessful == false -> stringResource(R.string.log_failed)
        else -> null
    }
    val badgeColor: Color? = when {
        isRunning -> p.neon
        wasSuccessful == true -> p.logSuccess
        wasSuccessful == false -> p.logError
        else -> null
    }
    DataCard(cardTitle, badge = badge, badgeColor = badgeColor)
    if (isRunning) {
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = p.bright,
            trackColor = p.hairline
        )
    }
    Spacer(Modifier.height(4.dp))

    // The glow breathes while the job runs. The value is read while drawing only, so it does not recompose.
    val pulse = rememberInfiniteTransition(label = "logPulse").animateFloat(
        initialValue = 0.04f,
        targetValue = 0.16f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "logPulseAlpha"
    )
    SelectionContainer(
        Modifier
            .weight(1.0f)
            .drawBehind {
                if (glowOn) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(p.core.copy(alpha = pulse.value), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height),
                            radius = size.width * 0.9f
                        )
                    )
                }
            }
    ) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .scrollbar(listState),
            listState
        ) {
            items(output) { message ->
                val lineColor = when (classify(message)) {
                    LogKind.Error -> p.logError
                    LogKind.Warning -> p.logWarning
                    LogKind.Success -> p.logSuccess
                    LogKind.Plain -> MaterialTheme.colorScheme.onSurface
                }
                Text(message,
                    color = lineColor,
                    style = LocalTextStyle.current.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = TextUnit(12.0f, TextUnitType.Sp),
                        lineHeight = TextUnit(18.0f, TextUnitType.Sp)
                    )
                )
            }
        }
    }

    if (output.isNotEmpty() && !isRunning) {
        val copiedText = stringResource(R.string.log_copied)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PremiumButton(
                text = stringResource(R.string.log_copy),
                modifier = Modifier.weight(1f),
                primary = false,
                compact = true,
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("log", output.joinToString("\n")))
                    // Android 13+ shows its own "copied" confirmation.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                    }
                }
            )
            PremiumButton(
                text = stringResource(R.string.log_share),
                modifier = Modifier.weight(1f),
                primary = false,
                compact = true,
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        // Very long logs would not fit in an intent, so only the end is shared.
                        putExtra(Intent.EXTRA_TEXT, output.joinToString("\n").takeLast(200_000))
                    }
                    try {
                        context.startActivity(Intent.createChooser(send, null))
                    } catch (_: ActivityNotFoundException) {
                    }
                }
            )
        }
        Spacer(Modifier.height(8.dp))
    }
    content()
}

// https://stackoverflow.com/a/68056586/434343
fun Modifier.scrollbar(
    state: LazyListState,
    width: Dp = 6.dp
): Modifier = composed {
    var visibleItemsCountChanged = false
    var visibleItemsCount by remember { mutableIntStateOf(state.layoutInfo.visibleItemsInfo.size) }
    if (visibleItemsCount != state.layoutInfo.visibleItemsInfo.size) {
        visibleItemsCountChanged = true
        visibleItemsCount = state.layoutInfo.visibleItemsInfo.size
    }

    val hidden = state.layoutInfo.visibleItemsInfo.size == state.layoutInfo.totalItemsCount
    val targetAlpha = if (!hidden && (state.isScrollInProgress || visibleItemsCountChanged)) 0.5f else 0f
    val delay = if (!hidden && (state.isScrollInProgress || visibleItemsCountChanged)) 0 else 250
    val duration = if (hidden || visibleItemsCountChanged) 0 else if (state.isScrollInProgress) 150 else 500

    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(delayMillis = delay, durationMillis = duration)
    )

    drawWithContent {
        drawContent()

        val firstVisibleElementIndex = state.layoutInfo.visibleItemsInfo.firstOrNull()?.index
        val needDrawScrollbar = state.isScrollInProgress || visibleItemsCountChanged || alpha > 0.0f

        if (needDrawScrollbar && firstVisibleElementIndex != null) {
            val elementHeight = this.size.height / state.layoutInfo.totalItemsCount
            val scrollbarOffsetY = firstVisibleElementIndex * elementHeight
            val scrollbarHeight = state.layoutInfo.visibleItemsInfo.size * elementHeight

            drawRoundRect(
                color = Color.Gray,
                topLeft = Offset(this.size.width - width.toPx(), scrollbarOffsetY),
                size = Size(width.toPx(), scrollbarHeight),
                cornerRadius = CornerRadius(width.toPx(), width.toPx()),
                alpha = alpha
            )
        }
    }
}
