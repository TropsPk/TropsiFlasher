package com.github.capntrips.kernelflasher.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.github.capntrips.kernelflasher.R
import com.github.capntrips.kernelflasher.common.FlashJournal
import com.github.capntrips.kernelflasher.common.PendingKind
import com.github.capntrips.kernelflasher.ui.theme.LogWarning
import com.github.capntrips.kernelflasher.ui.theme.TropsiCardShape
import com.github.capntrips.kernelflasher.ui.theme.palette
import java.text.DateFormat
import java.util.Date

/**
 * Shown at the top of the home screen when the flash journal has something to ask:
 *  - a flash was interrupted (the app died part way), or
 *  - the phone rebooted after a successful flash: did the new kernel boot fine?
 * Nothing is drawn when there is nothing to ask.
 */
@Composable
fun ColumnScope.JournalBanner(navController: NavController) {
    val context = LocalContext.current
    val pending = FlashJournal.pending ?: return
    val record = pending.record
    val time = remember(record.startedAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(record.startedAt))
    }
    val interrupted = pending.kind == PendingKind.Interrupted
    val accent = if (interrupted) palette.logWarning else palette.neon

    Surface(
        shape = TropsiCardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(
                    if (interrupted) R.string.journal_interrupted_title else R.string.journal_reboot_title
                ),
                color = accent,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (interrupted) {
                    stringResource(R.string.journal_interrupted_body, record.kind, time)
                } else {
                    stringResource(R.string.journal_reboot_body, record.kind, time)
                },
                style = MaterialTheme.typography.bodyMedium
            )
            record.backup?.let { backupId ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.journal_backup_hint, backupId),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (interrupted) {
                    PremiumButton(
                        text = stringResource(R.string.journal_open_backups),
                        modifier = Modifier.weight(1f),
                        compact = true,
                        onClick = { navController.navigate("backups") }
                    )
                    PremiumButton(
                        text = stringResource(R.string.journal_dismiss),
                        modifier = Modifier.weight(1f),
                        primary = false,
                        compact = true,
                        onClick = { FlashJournal.answer(context, record.id, FlashJournal.FEEDBACK_DISMISSED) }
                    )
                } else {
                    PremiumButton(
                        text = stringResource(R.string.journal_works),
                        modifier = Modifier.weight(1f),
                        compact = true,
                        onClick = { FlashJournal.answer(context, record.id, FlashJournal.FEEDBACK_WORKING) }
                    )
                    PremiumButton(
                        text = stringResource(R.string.journal_issue),
                        modifier = Modifier.weight(1f),
                        primary = false,
                        compact = true,
                        onClick = {
                            FlashJournal.answer(context, record.id, FlashJournal.FEEDBACK_ISSUE)
                            // Point at where the automatic backup lives, so a bad kernel is one tap from a fix.
                            navController.navigate("backups")
                        }
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}
