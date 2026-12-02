package com.github.capntrips.kernelflasher.ui.screens.slot

import com.github.capntrips.kernelflasher.ui.components.slotTitleRes
import com.github.capntrips.kernelflasher.ui.components.TropsiButton

import com.github.capntrips.kernelflasher.ui.theme.TropsiShape

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import com.github.capntrips.kernelflasher.ui.components.ZipReviewBlock
import com.github.capntrips.kernelflasher.common.ZipReview
import com.github.capntrips.kernelflasher.common.ZipInspector
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import com.github.capntrips.kernelflasher.ui.components.rememberFilePicker
import com.github.capntrips.kernelflasher.ui.components.BentoTile
import com.github.capntrips.kernelflasher.AppSettings
import androidx.compose.ui.unit.ExperimentalUnitApi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavController
import com.github.capntrips.kernelflasher.R
import com.github.capntrips.kernelflasher.common.KernelUtil
import com.github.capntrips.kernelflasher.common.PartitionUtil
import com.github.capntrips.kernelflasher.ui.components.CustomFlashButton
import com.github.capntrips.kernelflasher.ui.components.DataCard
import com.github.capntrips.kernelflasher.ui.components.FlashButton
import com.github.capntrips.kernelflasher.ui.components.FlashList
import com.github.capntrips.kernelflasher.ui.components.SlotCard
import com.github.capntrips.kernelflasher.ui.components.DialogButton
import kotlinx.serialization.ExperimentalSerializationApi
import java.io.File

@ExperimentalAnimationApi
@ExperimentalMaterialApi
@ExperimentalMaterial3Api
@ExperimentalUnitApi
@ExperimentalSerializationApi
@Composable
fun ColumnScope.SlotFlashContent(
    viewModel: SlotViewModel,
    slotSuffix: String,
    navController: NavController
) {
    val context = LocalContext.current

    val isRefreshing by remember { derivedStateOf { viewModel.isRefreshing } }
    val currentRoute = navController.currentDestination?.route.orEmpty()

    val isAk3 = currentRoute.contains("ak3")
    val isFlashImage = currentRoute.endsWith("/flash/image")
    val isBackup = currentRoute.endsWith("/backup")
    val isBackupResult = currentRoute.endsWith("/backup/backup")
    var showBackupDialog by remember { mutableStateOf(false) }
    var customBackupName by remember { mutableStateOf("") }
    val isFlashAk3 = currentRoute.endsWith("/flash/ak3")
    val isImageFlashResult = currentRoute.endsWith("/flash/image/flash")

    val isFlashScreen = currentRoute.endsWith("/flash")
    val isSlotScreen = !(isFlashAk3 || isImageFlashResult || isBackupResult) // Not in Flashing Screen; So Its considered Slot Screen

    BackHandler(enabled = ((isFlashAk3 || isImageFlashResult || isBackupResult) && isRefreshing.value)) { }

    if (isSlotScreen) {
        // The two flash choosers show a short header instead of the full slot card.
        val isFlashChooser = isFlashScreen || isFlashImage
        if (!isFlashChooser) {
            SlotCard(
                title = stringResource(slotTitleRes(slotSuffix)),
                viewModel = viewModel,
                navController = navController,
                isSlotScreen = true,
                showDlkm = false
            )
            Spacer(Modifier.height(16.dp))
        }
        if (isFlashScreen) {
            DataCard(
                title = stringResource(R.string.flash),
                badge = stringResource(slotTitleRes(slotSuffix))
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    if (AppSettings.backupBeforeFlash) R.string.flash_intro_backup else R.string.flash_intro_no_backup
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))

            // The usual way: an AnyKernel3 zip.
            val pickKernelZip = rememberFilePicker("zip") { uri ->
                viewModel.flashActionType = "flashAk3"
                viewModel.flashActionURI = uri
                viewModel.showConfirmDialog()
            }
            BentoTile(
                title = stringResource(R.string.flash_opt_kernel),
                subtitle = stringResource(R.string.flash_opt_kernel_sub),
                icon = painterResource(R.drawable.ic_stat_flash),
                modifier = Modifier.fillMaxWidth(),
                wide = true,
                primary = true,
                onClick = pickKernelZip
            )

            // Images
            if (PartitionUtil.AvailablePartitions.contains("boot")) {
                val pickBootImage = rememberFilePicker("img") { uri ->
                    viewModel.flashActionType = "flashImage"
                    viewModel.flashActionPartName = "boot"
                    viewModel.flashActionURI = uri
                    viewModel.showConfirmDialog()
                }
                Spacer(Modifier.height(8.dp))
                BentoTile(
                    title = stringResource(R.string.flash_opt_boot),
                    subtitle = stringResource(R.string.flash_opt_boot_sub),
                    icon = painterResource(R.drawable.ic_file),
                    modifier = Modifier.fillMaxWidth(),
                    wide = true,
                    onClick = pickBootImage
                )
            }
            if (PartitionUtil.AvailablePartitions.contains("recovery")) {
                val pickRecoveryImage = rememberFilePicker("img") { uri ->
                    viewModel.flashActionType = "flashImage"
                    viewModel.flashActionPartName = "recovery"
                    viewModel.flashActionURI = uri
                    viewModel.showConfirmDialog()
                }
                Spacer(Modifier.height(8.dp))
                BentoTile(
                    title = stringResource(R.string.flash_opt_recovery),
                    subtitle = stringResource(R.string.flash_opt_recovery_sub),
                    icon = painterResource(R.drawable.ic_file),
                    modifier = Modifier.fillMaxWidth(),
                    wide = true,
                    onClick = pickRecoveryImage
                )
            }
            Spacer(Modifier.height(8.dp))
            BentoTile(
                title = stringResource(R.string.flash_opt_other),
                subtitle = stringResource(R.string.flash_opt_other_sub),
                icon = painterResource(R.drawable.ic_file),
                modifier = Modifier.fillMaxWidth(),
                wide = true,
                onClick = { navController.navigate("slot$slotSuffix/flash/image") }
            )

            // Less common choices stay out of the way until asked for.
            var showAdvanced by remember { mutableStateOf(false) }
            Spacer(Modifier.height(12.dp))
            TropsiButton(
                modifier = Modifier.fillMaxWidth(),
                shape = TropsiShape,
                onClick = { showAdvanced = !showAdvanced }
            ) {
                Text(stringResource(R.string.flash_advanced) + if (showAdvanced) "  \u25B2" else "  \u25BC")
            }
            AnimatedVisibility(showAdvanced) {
                Column {
                    // GKI-only tools (KernelSU LKM). Hidden on non-GKI devices (kernel < 5.10), e.g. OnePlus SM8250 on 4.19.
                    if (KernelUtil.isGkiCapable) {
                        FlashButton(stringResource(R.string.flash_ak3_zip_mkbootfs), "zip" ,callback = { uri ->
                            viewModel.flashActionType = "flashAk3_mkbootfs"
                            viewModel.flashActionURI = uri
                            viewModel.showConfirmDialog()
                        })
                        FlashButton(stringResource(R.string.flash_ksu_lkm), "ko" ,callback = { uri ->
                            viewModel.flashActionType = "flashKsuDriver"
                            viewModel.flashActionURI = uri
                            viewModel.showConfirmDialog()
                        })
                    }
                    if (PartitionUtil.AvailablePartitions.contains("recovery")) {
                        FlashButton(stringResource(R.string.flash_recovery_zip), "zip" ,callback = { uri ->
                            viewModel.flashActionType = "flashRecoveryZip"
                            viewModel.flashActionURI = uri
                            viewModel.showConfirmDialog()
                        })
                    }
                }
            }
        } else if (isFlashImage) {
            DataCard(
                title = stringResource(R.string.flash_partition_image),
                badge = stringResource(slotTitleRes(slotSuffix))
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.flash_image_intro),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            // Common partitions first, with a plain-words hint; the rest follow in their usual order.
            val partitions = PartitionUtil.AvailablePartitions.sortedBy {
                val rank = PARTITION_ORDER.indexOf(it)
                if (rank >= 0) rank else PARTITION_ORDER.size
            }
            for (partitionName in partitions) {
                FlashButton(partitionLabel(partitionName), "img" ,callback = { uri ->
                    viewModel.flashActionType = "flashImage"
                    viewModel.flashActionURI = uri
                    viewModel.flashActionPartName = partitionName
                    viewModel.showConfirmDialog()
                })
            }
            CustomFlashButton(slotSuffix = slotSuffix, onPicked = { uri, displayName, customPartitionName, backupFirst, target ->
                viewModel.prepareCustomFlash(context, uri, displayName, customPartitionName, backupFirst, target)
            })
        } else if (isBackup) {
            DataCard (stringResource(R.string.backup))
            Spacer(Modifier.height(5.dp))
            val disabledColor = ButtonDefaults.buttonColors(
                Color.Transparent,
                MaterialTheme.colorScheme.onSurface
            )
            for (partitionName in PartitionUtil.AvailablePartitions) {
                TropsiButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (viewModel.backupPartitions[partitionName] == true) 1.0f else 0.5f),
                    shape = TropsiShape,
                    colors = if (viewModel.backupPartitions[partitionName]!!) ButtonDefaults.outlinedButtonColors() else disabledColor,
                    onClick = {
                        viewModel.backupPartitions[partitionName] = !viewModel.backupPartitions[partitionName]!!
                    },
                ) {
                    Box(Modifier.fillMaxWidth()) {
                        Checkbox(viewModel.backupPartitions[partitionName]!!, null,
                            Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = -(16.dp)))
                        Text(partitionName, Modifier.align(Alignment.Center))
                    }
                }
            }
            TropsiButton(
                modifier = Modifier
                    .fillMaxWidth(),
                shape = TropsiShape,
                onClick = {
                    showBackupDialog = true
                },
                enabled = viewModel.backupPartitions.filter { it.value }.isNotEmpty()
            ) {
                Text(stringResource(R.string.backup_now))
            }
        }
    } else {
        Text("")
        FlashList(
            stringResource(if (isBackupResult) R.string.backup else R.string.flash),
            if (isAk3)
                viewModel.uiPrintedOutput
            else viewModel.flashOutput,
            isRunning = viewModel.isRefreshing.value,
            wasSuccessful = viewModel.wasFlashSuccess.value
        ) {
            AnimatedVisibility(!viewModel.isRefreshing.value && viewModel.wasFlashSuccess.value != null) {
                Column {
                    if (isAk3) {
                        TropsiButton(
                            modifier = Modifier
                                .fillMaxWidth(),
                            shape = TropsiShape,
                            onClick = { viewModel.saveLog(context) }
                        ) {
                            Text(stringResource(R.string.save_ak3_log))
                        }
                    }
                    if (isAk3) {
                        AnimatedVisibility(!currentRoute.endsWith("/backups/{backupId}/flash/ak3") && viewModel.wasFlashSuccess.value != false) {
                            TropsiButton(
                                modifier = Modifier
                                    .fillMaxWidth(),
                                shape = TropsiShape,
                                onClick = {
                                    viewModel.backupZip(context) {
                                        navController.navigate("slot$slotSuffix/backups") {
                                            popUpTo("slot$slotSuffix")
                                        }
                                    }
                                }
                            ) {
                                Text(stringResource(R.string.save_ak3_zip_as_backup))
                            }
                        }
                    }
					if (viewModel.wasFlashSuccess.value == true && viewModel.showCautionDialog == true){
						AlertDialog(
							onDismissRequest = { viewModel.hideCautionDialog() },
							title = { Text("CAUTION!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
							text = {
								Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
									Text("You have flashed to inactive slot!", fontWeight = FontWeight.Bold)
									Text("But the active slot is not changed after flashing.", fontWeight = FontWeight.Bold)
									Text("Change active slot or return to System Updater to complete OTA.", fontWeight = FontWeight.Bold)
									Text("Do not reboot from here, unless you know what you are doing.", fontWeight = FontWeight.Bold)
								}
							},
							confirmButton = {
								DialogButton(
									"CHANGE SLOT"
                                ) {
                                    viewModel.hideCautionDialog()
                                    viewModel.switchSlot(context)
                                }
                            },
							dismissButton = {
								DialogButton(
									"CANCEL"
                                ) {
                                    viewModel.hideCautionDialog()
                                }
                            },
							modifier = Modifier.padding(16.dp)
						)
					}
                    if (viewModel.wasFlashSuccess.value != false && isBackupResult) {
                        TropsiButton(
                            modifier = Modifier
                                .fillMaxWidth(),
                            shape = TropsiShape,
                            onClick = { navController.popBackStack() }
                        ) {
                            Text(stringResource(R.string.back))
                        }
                    } else {
                        TropsiButton(
                            modifier = Modifier
                                .fillMaxWidth(),
                            shape = TropsiShape,
                            onClick = { navController.navigate("reboot") }
                        ) {
                            Text(stringResource(R.string.reboot))
                        }
                    }
                }
            }
        }
    }
    if(viewModel.showConfirmDialog == true)
    {
        var filename = when {
            viewModel.flashActionURI?.scheme == "file" -> {
                File(viewModel.flashActionURI?.path ?: "").name
            }
            viewModel.flashActionURI != null -> {
                context.contentResolver.query(viewModel.flashActionURI!!, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst() && nameIndex != -1) {
                        cursor.getString(nameIndex)
                    } else null
                } ?: "Unable to determine filename!"
            }
            else -> "Unable to determine filename!"
        }

        // Zip review: size, SHA-256, kernel name and device list, read before anything is flashed.
        val reviewUri = viewModel.flashActionURI
        val needsReview = reviewUri != null && (
            viewModel.flashActionType == "flashAk3" ||
                viewModel.flashActionType == "flashAk3_mkbootfs" ||
                viewModel.flashActionType == "flashRecoveryZip"
            )
        val zipReview by produceState<ZipReview?>(
            initialValue = null,
            reviewUri,
            viewModel.flashActionType
        ) {
            value = if (needsReview) {
                ZipInspector.inspect(context, reviewUri!!, viewModel.flashActionType != "flashRecoveryZip")
            } else null
        }

        AlertDialog(
            onDismissRequest = { viewModel.hideConfirmDialog() },
            title = { Text("CAUTION!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Are you sure you want to flash this file?", fontWeight = FontWeight.Bold)
                    
                    Text("Source: $filename")
                    
                    if (viewModel.flashActionType == "flashImage" && viewModel.flashActionPartName != null) {
                        Text("Destination Partition: ${viewModel.flashActionPartName}", fontWeight = FontWeight.Bold)
                    } else if (viewModel.flashActionType == "flashAk3" || viewModel.flashActionType == "flashAk3_mkbootfs") {
                        Text("Destination: AnyKernel3 (Auto-detect)", fontWeight = FontWeight.Bold)
                    } else if (viewModel.flashActionType == "flashRecoveryZip") {
                        Text("Destination Partition: recovery (recovery.img from zip)", fontWeight = FontWeight.Bold)
                    } else if (viewModel.flashActionType == "flashCustomImage") {
                        Text("Destination Partition: ${viewModel.flashActionPartName}", fontWeight = FontWeight.Bold)
                        Text("Block device:\n${viewModel.flashActionBlockDevice}")
                        Text(if (viewModel.flashActionBackupFirst) "The current partition will be backed up first." else "No backup will be made.")
                        if (viewModel.flashActionExtraWarning) {
                            Text("This partition is sensitive. A wrong image can stop the phone from working.", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (needsReview) {
                        ZipReviewBlock(zipReview)
                    }
                }
            },
            confirmButton = {
                DialogButton(
                    "Flash",
                    enabled = !(needsReview && zipReview?.isBlocked == true)
                ) {
                    viewModel.hideConfirmDialog()
                    val isOtherFlash =
                        viewModel.flashActionType != "flashImage" && viewModel.flashActionURI != null
                    val isPartitionFlash =
                        viewModel.flashActionType == "flashImage" && viewModel.flashActionPartName != null && viewModel.flashActionURI != null

                    if (isOtherFlash || isPartitionFlash) {
                        val uri = viewModel.flashActionURI!!
                        val partitionName: String? = viewModel.flashActionPartName

                        when (viewModel.flashActionType) {
                            "flashAk3" -> {
                                navController.navigate("slot$slotSuffix/flash/ak3") {
                                    popUpTo("slot$slotSuffix")
                                }
                                viewModel.flashAk3(context, uri)
                            }

                            "flashRecoveryZip" -> {
                                navController.navigate("slot$slotSuffix/flash/image/flash") {
                                    popUpTo("slot$slotSuffix")
                                }
                                viewModel.flashRecoveryZip(context, uri)
                            }

                            "flashAk3_mkbootfs" -> {
                                navController.navigate("slot$slotSuffix/flash/ak3") {
                                    popUpTo("slot$slotSuffix")
                                }
                                viewModel.flashAk3_mkbootfs(context, uri)
                            }

                            "flashKsuDriver" -> {
                                navController.navigate("slot$slotSuffix/flash/image/flash") {
                                    popUpTo("slot$slotSuffix")
                                }
                                viewModel.flashKsuDriver(context, uri)
                            }

                            "flashImage" -> {
                                navController.navigate("slot$slotSuffix/flash/image/flash") {
                                    popUpTo("slot$slotSuffix")
                                }
                                viewModel.flashImage(
                                    context,
                                    uri,
                                    partitionName!!
                                )
                            }

                            "flashCustomImage" -> {
                                navController.navigate("slot$slotSuffix/flash/image/flash") {
                                    popUpTo("slot$slotSuffix")
                                }
                                viewModel.flashCustomImage(
                                    context,
                                    uri,
                                    partitionName!!,
                                    viewModel.flashActionDisplayName ?: "image.img",
                                    viewModel.flashActionBackupFirst,
                                    viewModel.flashActionSuffixes
                                )
                            }
                        }
                        viewModel.flashActionType = ""
                        viewModel.flashActionURI = null
                        viewModel.flashActionPartName = null
                    }
                }
            },
            dismissButton = {
                DialogButton(
                    "CANCEL"
                ) {
                    viewModel.hideConfirmDialog()
                }
            },
            modifier = Modifier.padding(16.dp)
        )
    }
    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            title = { Text("Custom Backup Name") },
            text = {
                OutlinedTextField(
                    value = customBackupName,
                    onValueChange = { customBackupName = it },
                    label = { Text("Optional Prefix (e.g. Sultan)") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBackupDialog = false
                    viewModel.backup(context, customBackupName, slotSuffix)
                    navController.navigate("slot$slotSuffix/backup/backup") {
                        popUpTo("slot$slotSuffix") 
                    }
                }) {
                    Text("Start Backup")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/** Partitions most people flash, in the order they are listed. Everything else follows. */
private val PARTITION_ORDER = listOf("boot", "init_boot", "vendor_boot", "vendor_kernel_boot", "recovery", "dtbo", "vbmeta")

/** Button text for a partition: its real name plus a plain-words hint where there is one. */
private fun partitionLabel(name: String): String = when (name) {
    "boot" -> "boot  \u00B7  kernel and ramdisk (most common)"
    "init_boot" -> "init_boot  \u00B7  ramdisk (Android 13+)"
    "vendor_boot" -> "vendor_boot  \u00B7  vendor ramdisk"
    "vendor_kernel_boot" -> "vendor_kernel_boot  \u00B7  vendor kernel"
    "recovery" -> "recovery  \u00B7  custom recovery"
    "dtbo" -> "dtbo  \u00B7  device tree overlay"
    "vbmeta" -> "vbmeta  \u00B7  verification (advanced)"
    "system_dlkm" -> "system_dlkm  \u00B7  system modules (advanced)"
    "vendor_dlkm" -> "vendor_dlkm  \u00B7  vendor modules (advanced)"
    else -> name
}
