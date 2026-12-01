package com.github.capntrips.kernelflasher.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.github.capntrips.kernelflasher.AppSettings
import com.github.capntrips.kernelflasher.R
import java.util.Date
import java.text.DateFormat
import com.github.capntrips.kernelflasher.ui.theme.LogWarning
import com.github.capntrips.kernelflasher.ui.theme.LogSuccess
import com.github.capntrips.kernelflasher.ui.theme.LogError
import com.github.capntrips.kernelflasher.common.FlashRecord
import com.github.capntrips.kernelflasher.common.FlashJournal
import com.github.capntrips.kernelflasher.ui.components.Card
import com.github.capntrips.kernelflasher.ui.components.TropsiButton
import com.github.capntrips.kernelflasher.ui.components.rememberTick
import com.github.capntrips.kernelflasher.ui.components.pressScale
import com.github.capntrips.kernelflasher.ui.theme.ThemeId
import com.github.capntrips.kernelflasher.ui.theme.ThemePresets
import com.github.capntrips.kernelflasher.ui.theme.TropsiPalette
import com.github.capntrips.kernelflasher.ui.theme.isMaterialYouSupported
import com.github.capntrips.kernelflasher.ui.theme.resolvePalette

@Suppress("UNUSED_PARAMETER")
@Composable
fun ColumnScope.SettingsContent(navController: NavController) {
    val context = LocalContext.current
    AppSettings.ensureInit(context)

    // Theme
    Card {
        SectionTitle(stringResource(R.string.settings_theme))
        Spacer(Modifier.height(10.dp))
        val options = buildList {
            ThemePresets.forEach { add(it) }
            if (isMaterialYouSupported) add(resolvePalette(ThemeId.MATERIAL_YOU))
        }
        options.forEachIndexed { index, option ->
            if (index > 0) Spacer(Modifier.height(8.dp))
            ThemeOption(
                option = option,
                selected = AppSettings.themeId == option.id,
                onClick = { AppSettings.updateThemeId(option.id) }
            )
        }
    }
    Spacer(Modifier.height(16.dp))

    // Effects
    Card {
        SectionTitle(stringResource(R.string.settings_effects))
        SwitchRow(
            title = stringResource(R.string.setting_glow),
            subtitle = stringResource(R.string.setting_glow_desc),
            checked = AppSettings.glow,
            onChange = { AppSettings.updateGlow(it) }
        )
        SwitchRow(
            title = stringResource(R.string.setting_rim),
            subtitle = stringResource(R.string.setting_rim_desc),
            checked = AppSettings.rimBorder,
            onChange = { AppSettings.updateRimBorder(it) }
        )
        SwitchRow(
            title = stringResource(R.string.setting_haptics),
            subtitle = stringResource(R.string.setting_haptics_desc),
            checked = AppSettings.haptics,
            onChange = { AppSettings.updateHaptics(it) }
        )
        Spacer(Modifier.height(10.dp))
        TropsiButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = { AppSettings.resetAppearance() }
        ) {
            Text(stringResource(R.string.settings_reset_appearance))
        }
    }
    Spacer(Modifier.height(16.dp))

    // Flashing
    Card {
        SectionTitle(stringResource(R.string.settings_flashing))
        SwitchRow(
            title = stringResource(R.string.setting_keep_screen_on),
            subtitle = stringResource(R.string.setting_keep_screen_on_desc),
            checked = AppSettings.keepScreenOn,
            onChange = { AppSettings.updateKeepScreenOn(it) }
        )
        SwitchRow(
            title = stringResource(R.string.setting_backup_before_flash),
            subtitle = stringResource(R.string.setting_backup_before_flash_desc),
            checked = AppSettings.backupBeforeFlash,
            onChange = { AppSettings.updateBackupBeforeFlash(it) }
        )
        if (AppSettings.backupBeforeFlash) {
            StepperRow(
                title = stringResource(R.string.setting_keep_backups),
                subtitle = stringResource(R.string.setting_keep_backups_desc),
                value = AppSettings.keepAutoBackups,
                min = AppSettings.MIN_AUTO_BACKUPS,
                max = AppSettings.MAX_AUTO_BACKUPS,
                onChange = { AppSettings.updateKeepAutoBackups(it) }
            )
        }
    }
    Spacer(Modifier.height(16.dp))

    // Flash history
    Card {
        SectionTitle(stringResource(R.string.settings_history))
        if (FlashJournal.records.isEmpty()) {
            Text(
                text = stringResource(R.string.history_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            FlashJournal.records.take(5).forEach { HistoryRow(it) }
        }
    }
    Spacer(Modifier.height(16.dp))

    // About
    Card {
        SectionTitle(stringResource(R.string.settings_about))
        Spacer(Modifier.height(6.dp))
        val version = remember(context) {
            try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
            } catch (e: Exception) {
                "?"
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.settings_version),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium
            )
            Text(text = version, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        modifier = Modifier.padding(vertical = 9.dp),
        text = text,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleLarge
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeOption(option: TropsiPalette, selected: Boolean, onClick: () -> Unit) {
    val name = when (option.id) {
        ThemeId.TROPSI_RED -> stringResource(R.string.theme_name_tropsi_red)
        ThemeId.NEON_BLUE -> stringResource(R.string.theme_name_neon_blue)
        ThemeId.AMOLED_PURE -> stringResource(R.string.theme_name_amoled_pure)
        ThemeId.VIOLET -> stringResource(R.string.theme_name_violet)
        ThemeId.EMERALD -> stringResource(R.string.theme_name_emerald)
        ThemeId.MATERIAL_YOU -> stringResource(R.string.theme_name_material_you)
    }
    val description = when (option.id) {
        ThemeId.TROPSI_RED -> stringResource(R.string.theme_desc_tropsi_red)
        ThemeId.NEON_BLUE -> stringResource(R.string.theme_desc_neon_blue)
        ThemeId.AMOLED_PURE -> stringResource(R.string.theme_desc_amoled_pure)
        ThemeId.VIOLET -> stringResource(R.string.theme_desc_violet)
        ThemeId.EMERALD -> stringResource(R.string.theme_desc_emerald)
        ThemeId.MATERIAL_YOU -> stringResource(R.string.theme_desc_material_you)
    }
    // Each tile is drawn in its own colours, so it doubles as a live preview.
    val source = remember { MutableInteractionSource() }
    val tick = rememberTick()
    Surface(
        onClick = {
            tick()
            onClick()
        },
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(source),
        interactionSource = source,
        shape = RoundedCornerShape(14.dp),
        color = option.panel,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) option.bright else option.hairline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Swatch(option.bright)
            Spacer(Modifier.width(4.dp))
            Swatch(option.core)
            Spacer(Modifier.width(4.dp))
            Swatch(option.neon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = name,
                    color = if (selected) option.bright else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (selected) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = option.bright
                )
            }
        }
    }
}

@Composable
private fun Swatch(color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    val tick = rememberTick()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = {
                tick()
                onChange(it)
            }
        )
    }
}

@Composable
private fun StepperRow(
    title: String,
    subtitle: String,
    value: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit
) {
    val tick = rememberTick()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        IconButton(
            enabled = value > min,
            onClick = {
                tick()
                onChange(value - 1)
            }
        ) {
            Text("\u2212", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            text = value.toString(),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium
        )
        IconButton(
            enabled = value < max,
            onClick = {
                tick()
                onChange(value + 1)
            }
        ) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun HistoryRow(record: FlashRecord) {
    val time = remember(record.startedAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(record.startedAt))
    }
    val (statusText, statusColor) = when (record.status) {
        FlashJournal.STATUS_SUCCESS -> stringResource(R.string.history_success) to LogSuccess
        FlashJournal.STATUS_FAILED -> stringResource(R.string.history_failed) to LogError
        FlashJournal.STATUS_INTERRUPTED -> stringResource(R.string.history_interrupted) to LogWarning
        else -> stringResource(R.string.history_running) to MaterialTheme.colorScheme.primary
    }
    val feedbackText = when (record.feedback) {
        FlashJournal.FEEDBACK_WORKING -> stringResource(R.string.history_working)
        FlashJournal.FEEDBACK_ISSUE -> stringResource(R.string.history_issue)
        else -> null
    }
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = record.kind,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1
            )
            Text(text = statusText, color = statusColor, style = MaterialTheme.typography.labelMedium)
        }
        Text(
            text = listOfNotNull(time, record.slot.removePrefix("_").uppercase().ifEmpty { null }, feedbackText)
                .joinToString(" \u00B7 "),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
