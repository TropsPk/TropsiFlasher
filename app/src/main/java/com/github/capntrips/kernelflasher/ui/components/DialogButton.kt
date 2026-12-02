package com.github.capntrips.kernelflasher.ui.components

import com.github.capntrips.kernelflasher.ui.theme.TropsiShape

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Composable
fun DialogButton(
	buttonText: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    TextButton(
        modifier = Modifier.padding(0.dp),
        shape = TropsiShape,
        contentPadding = PaddingValues(
            horizontal = ButtonDefaults.ContentPadding.calculateLeftPadding(LayoutDirection.Ltr) - (6.667).dp,
            vertical = ButtonDefaults.ContentPadding.calculateTopPadding()
        ),
        enabled = enabled,
        onClick = onClick
    ) {
        Text(buttonText, 
		maxLines = 1,
		color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.38f)
		)
    }
}
