package com.github.capntrips.kernelflasher.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.capntrips.kernelflasher.ui.theme.RimBorder
import com.github.capntrips.kernelflasher.ui.theme.TropsiCardShape
import com.github.capntrips.kernelflasher.ui.theme.glowEnabled
import com.github.capntrips.kernelflasher.ui.theme.palette

/**
 * Small "big number" tile for the home dashboard: a value on top, a mono label below.
 * [highlight] draws the value in the accent colour with a soft glow in the corner.
 */
@Composable
fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    val p = palette
    val glowOn = glowEnabled && highlight
    Surface(
        modifier = modifier,
        shape = TropsiCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, p.hairline)
    ) {
        Column(
            modifier = Modifier
                .drawBehind {
                    if (glowOn) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(p.core.copy(alpha = 0.24f), Color.Transparent),
                                center = Offset(size.width, 0f),
                                radius = size.width * 1.1f
                            )
                        )
                    }
                }
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Text(
                text = value,
                color = if (highlight) p.bright else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label.uppercase(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                ),
                maxLines = 1
            )
        }
    }
}

/**
 * Big tappable tile for the home dashboard. [wide] lays the icon beside the text so the tile can
 * span the full width. Presses shrink it slightly, with a light haptic tick.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BentoTile(
    title: String,
    subtitle: String,
    icon: Painter,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    wide: Boolean = false,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    val p = palette
    val source = remember { MutableInteractionSource() }
    val tick = rememberTick()
    Surface(
        onClick = {
            tick()
            onClick()
        },
        enabled = enabled,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.5f)
            .pressScale(source),
        shape = TropsiCardShape,
        color = if (primary) p.deep.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
        border = if (primary) BorderStroke(1.5.dp, p.bright.copy(alpha = 0.85f)) else RimBorder,
        interactionSource = source
    ) {
        val iconBox: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.bright.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = p.bright)
            }
        }
        val texts: @Composable () -> Unit = {
            Column {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                iconBox()
                Spacer(Modifier.width(14.dp))
                texts()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(16.dp)
            ) {
                iconBox()
                Spacer(Modifier.height(14.dp))
                texts()
            }
        }
    }
}
