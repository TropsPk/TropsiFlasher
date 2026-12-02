package com.github.capntrips.kernelflasher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.capntrips.kernelflasher.ui.theme.palette

/** Small rounded label. With [accent] set (for example green for "Completed") it is drawn in that colour. */
@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color? = null
) {
    val p = palette
    val fill = accent?.copy(alpha = 0.16f) ?: p.deep.copy(alpha = 0.55f)
    val edge = accent?.copy(alpha = 0.65f) ?: p.bright.copy(alpha = 0.6f)
    Text(
        modifier = modifier
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, edge, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        text = text,
        color = accent ?: MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1
    )
}
