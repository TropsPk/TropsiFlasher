package com.github.capntrips.kernelflasher.ui.screens.updates

import com.github.capntrips.kernelflasher.ui.components.TropsiButton

import com.github.capntrips.kernelflasher.ui.theme.TropsiShape

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import com.github.capntrips.kernelflasher.ui.theme.palette
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.github.capntrips.kernelflasher.R
import com.github.capntrips.kernelflasher.common.types.room.updates.DateSerializer
import com.github.capntrips.kernelflasher.ui.components.DataCard
import com.github.capntrips.kernelflasher.ui.components.DataRow
import kotlinx.serialization.ExperimentalSerializationApi

@ExperimentalMaterial3Api
@ExperimentalSerializationApi
@Composable
fun ColumnScope.UpdatesViewContent(
    viewModel: UpdatesViewModel,
    navController: NavController
) {
    val context = LocalContext.current
    viewModel.currentUpdate?.let { currentUpdate ->
        DataCard(currentUpdate.kernelName) {
            val cardWidth = remember { mutableIntStateOf(0) }
            DataRow(stringResource(R.string.version), currentUpdate.kernelVersion, mutableMaxWidth = cardWidth)
            DataRow(stringResource(R.string.date_released), DateSerializer.formatter.format(currentUpdate.kernelDate), mutableMaxWidth = cardWidth)
            DataRow(
                label = stringResource(R.string.last_updated),
                value = UpdatesViewModel.lastUpdatedFormatter.format(currentUpdate.lastUpdated!!),
                labelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.33f),
                labelStyle = MaterialTheme.typography.labelMedium.copy(
                    fontStyle = FontStyle.Italic
                ),
                valueColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.33f),
                valueStyle = MaterialTheme.typography.titleSmall.copy(
                    fontStyle = FontStyle.Italic,
                ),
                mutableMaxWidth = cardWidth
            )
        }
        if (viewModel.isDownloading) {
            Spacer(Modifier.height(8.dp))
            if (viewModel.downloadProgress >= 0f) {
                Text(stringResource(R.string.download_progress, (viewModel.downloadProgress * 100).toInt()))
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { viewModel.downloadProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.bright,
                    trackColor = palette.hairline
                )
            } else {
                Text(stringResource(R.string.download_progress_unknown))
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.bright,
                    trackColor = palette.hairline
                )
            }
        }
        AnimatedVisibility(!viewModel.isRefreshing) {
            Column {
                Spacer(Modifier.height(5.dp))
                TropsiButton(
                    modifier = Modifier
                        .fillMaxWidth(),
                    shape = TropsiShape,
                    onClick = { viewModel.downloadChangelog { navController.navigate("updates/view/${currentUpdate.id}/changelog") } }
                ) {
                    Text(stringResource(R.string.changelog))
                }
                TropsiButton(
                    modifier = Modifier
                        .fillMaxWidth(),
                    shape = TropsiShape,
                    onClick = { viewModel.downloadKernel(context) }
                ) {
                    Text(stringResource(R.string.download))
                }
                TropsiButton(
                    modifier = Modifier
                        .fillMaxWidth(),
                    shape = TropsiShape,
                    onClick = { viewModel.update() }
                ) {
                    Text(stringResource(R.string.check_for_updates))
                }
                TropsiButton(
                    modifier = Modifier
                        .fillMaxWidth(),
                    shape = TropsiShape,
                    onClick = { viewModel.delete { navController.popBackStack() } }
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
        }
    }
}
