package com.github.capntrips.kernelflasher.ui.screens.main

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.github.capntrips.kernelflasher.R
import com.github.capntrips.kernelflasher.ui.components.BentoTile
import com.github.capntrips.kernelflasher.ui.components.DataCard
import com.github.capntrips.kernelflasher.ui.components.DataRow
import com.github.capntrips.kernelflasher.ui.components.HeroCard
import com.github.capntrips.kernelflasher.ui.components.JournalBanner
import com.github.capntrips.kernelflasher.ui.components.PremiumButton
import com.github.capntrips.kernelflasher.ui.components.SlotCard
import com.github.capntrips.kernelflasher.ui.components.StatTile
import com.github.capntrips.kernelflasher.ui.components.rememberFilePicker
import kotlinx.serialization.ExperimentalSerializationApi

/**
 * Home screen. Flashing comes first, because it is what most people open the app for:
 * brand card, then the two big Flash tiles, then stats, shortcuts (backups, updates, reboot),
 * the slot details, device details and the log buttons.
 */
@ExperimentalMaterial3Api
@ExperimentalSerializationApi
@Composable
fun ColumnScope.MainContent(
    viewModel: MainViewModel,
    navController: NavController
) {
    val context = LocalContext.current
    val backupCount = viewModel.backups.backups.size
    val idle = !viewModel.isRefreshing

    // Flashing from home always targets the slot you are running. Slot-specific choices
    // (images for the other slot, custom partitions) are on the flash page and in the slot cards.
    val activeSuffix = viewModel.slotSuffix
    val activeSlot = if (viewModel.isAb && activeSuffix == "_b") viewModel.slotB!! else viewModel.slotA

    // Picks a kernel zip, then opens the flash page where the confirmation dialog appears.
    val pickKernelZip = rememberFilePicker("zip") { uri ->
        activeSlot.flashActionType = "flashAk3"
        activeSlot.flashActionURI = uri
        activeSlot.showConfirmDialog()
        navController.navigate("slot$activeSuffix/flash")
    }

    JournalBanner(navController)
    HeroCard()
    Spacer(Modifier.height(12.dp))

    // 1. Flash
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BentoTile(
            title = stringResource(R.string.home_flash_kernel),
            subtitle = stringResource(R.string.home_flash_kernel_sub),
            icon = painterResource(R.drawable.ic_stat_flash),
            modifier = Modifier.weight(1f),
            enabled = idle,
            primary = true,
            onClick = pickKernelZip
        )
        BentoTile(
            title = stringResource(R.string.home_flash_image),
            subtitle = stringResource(R.string.home_flash_image_sub),
            icon = painterResource(R.drawable.ic_file),
            modifier = Modifier.weight(1f),
            enabled = idle,
            primary = true,
            onClick = { navController.navigate("slot$activeSuffix/flash/image") }
        )
    }
    Spacer(Modifier.height(8.dp))
    PremiumButton(
        text = stringResource(R.string.home_flash_more),
        modifier = Modifier.fillMaxWidth(),
        primary = false,
        compact = true,
        onClick = { if (idle) navController.navigate("slot$activeSuffix/flash") }
    )
    Spacer(Modifier.height(16.dp))

    // 2. Stats. The slot tile only makes sense on A/B devices.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (viewModel.isAb && viewModel.slotSuffix.isNotEmpty()) {
            StatTile(
                value = viewModel.slotSuffix.removePrefix("_").uppercase(),
                label = stringResource(R.string.stat_slot),
                modifier = Modifier.weight(0.7f),
                highlight = true
            )
        }
        StatTile(
            value = viewModel.kernelVersion.substringBefore(' '),
            label = stringResource(R.string.stat_kernel),
            modifier = Modifier.weight(1.6f)
        )
        StatTile(
            value = backupCount.toString(),
            label = stringResource(R.string.stat_backups),
            modifier = Modifier.weight(0.8f)
        )
    }
    Spacer(Modifier.height(16.dp))

    // 3. Shortcuts
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BentoTile(
            title = stringResource(R.string.backups),
            subtitle = stringResource(R.string.bento_backups_sub, backupCount),
            icon = rememberVectorPainter(Icons.AutoMirrored.Filled.List),
            modifier = Modifier.weight(1f),
            enabled = idle,
            onClick = { navController.navigate("backups") }
        )
        BentoTile(
            title = stringResource(R.string.updates),
            subtitle = stringResource(R.string.bento_updates_sub),
            icon = rememberVectorPainter(Icons.Filled.Refresh),
            modifier = Modifier.weight(1f),
            enabled = idle,
            onClick = { navController.navigate("updates") }
        )
    }
    Spacer(Modifier.height(12.dp))
    BentoTile(
        title = stringResource(R.string.reboot),
        subtitle = stringResource(R.string.bento_reboot_sub),
        icon = rememberVectorPainter(Icons.AutoMirrored.Filled.ExitToApp),
        modifier = Modifier.fillMaxWidth(),
        enabled = idle,
        wide = true,
        onClick = { navController.navigate("reboot") }
    )
    Spacer(Modifier.height(16.dp))

    // 4. Slot details ("View" opens that slot's flash page)
    SlotCard(
        title = stringResource(if (viewModel.isAb) R.string.slot_a else R.string.partition_info),
        viewModel = viewModel.slotA,
        navController = navController
    )
    if (viewModel.isAb) {
        Spacer(Modifier.height(16.dp))
        SlotCard(
            title = stringResource(R.string.slot_b),
            viewModel = viewModel.slotB!!,
            navController = navController
        )
    }
    Spacer(Modifier.height(16.dp))

    // 5. Device details
    DataCard(title = stringResource(R.string.device)) {
        val cardWidth = remember { mutableIntStateOf(0) }
        DataRow(stringResource(R.string.model), "${Build.MODEL} (${Build.DEVICE})", mutableMaxWidth = cardWidth)
        DataRow(stringResource(R.string.build_number), Build.ID, mutableMaxWidth = cardWidth)
        DataRow(stringResource(R.string.kernel_version), viewModel.kernelVersion, mutableMaxWidth = cardWidth, clickable = true)
        if (viewModel.isAb)
            DataRow(stringResource(R.string.slot_suffix), viewModel.slotSuffix, mutableMaxWidth = cardWidth)

        if (viewModel.susfsVersion != "v0.0.0" && viewModel.susfsVersion != "Invalid")
            DataRow(stringResource(R.string.susfs_version), viewModel.susfsVersion, mutableMaxWidth = cardWidth)

        if (viewModel.isAb && viewModel.halInfo != "")
            DataRow("Boot HAL version", viewModel.halInfo, mutableMaxWidth = cardWidth)
    }
    Spacer(Modifier.height(16.dp))

    // 6. Log buttons
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PremiumButton(
            text = stringResource(R.string.save_dmesg),
            modifier = Modifier.weight(1f),
            primary = false,
            onClick = { viewModel.saveDmesg(context) }
        )
        PremiumButton(
            text = stringResource(R.string.save_logcat),
            modifier = Modifier.weight(1f),
            primary = false,
            onClick = { viewModel.saveLogcat(context) }
        )
    }
    if (viewModel.hasRamoops) {
        Spacer(Modifier.height(12.dp))
        PremiumButton(
            text = stringResource(R.string.save_ramoops),
            modifier = Modifier.fillMaxWidth(),
            primary = false,
            onClick = { viewModel.saveRamoops(context) }
        )
    }
}
