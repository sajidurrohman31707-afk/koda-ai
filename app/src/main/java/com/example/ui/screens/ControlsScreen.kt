package com.example.ui.screens

import android.media.AudioManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RoutineEntity
import com.example.engine.DeviceSnapshot
import com.example.engine.LaunchableApp
import com.example.engine.RingerModeState
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.VaultCard
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalVaultColors
import kotlin.math.roundToInt

private data class SettingsTile(
    val label: String,
    val action: String,
    val icon: ImageVector,
)

private data class QuickAppTile(
    val label: String,
    val target: String,
    val icon: ImageVector,
)

@Composable
fun ControlsScreen(
    snapshot: DeviceSnapshot,
    routines: List<RoutineEntity>,
    installedApps: List<LaunchableApp>,
    onRefresh: () -> Unit,
    onToggleTorch: () -> Unit,
    onSetRingerMode: (RingerModeState) -> Unit,
    onSetVolume: (Int, Int) -> Unit,
    onOpenSettings: (String) -> Unit,
    onLaunchBuiltIn: (String) -> Unit,
    onLaunchApp: (LaunchableApp) -> Unit,
    onRunRoutine: (RoutineEntity) -> Unit,
    onAddRoutine: (String, String, String) -> Unit,
    onDeleteRoutine: (RoutineEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddRoutineDialog by remember { mutableStateOf(false) }
    val extended = LocalVaultColors.current

    val settingsTiles = remember {
        listOf(
            SettingsTile("Wi-Fi", Settings.ACTION_WIFI_SETTINGS, Icons.Filled.Wifi),
            SettingsTile("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, Icons.Filled.Bluetooth),
            SettingsTile("Display", Settings.ACTION_DISPLAY_SETTINGS, Icons.Filled.Brightness6),
            SettingsTile("Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS, Icons.Filled.LocationOn),
            SettingsTile("Battery", Settings.ACTION_BATTERY_SAVER_SETTINGS, Icons.Filled.BatteryStd),
            SettingsTile("Hotspot", Settings.ACTION_WIRELESS_SETTINGS, Icons.Filled.WifiTethering),
        )
    }

    val builtInApps = remember {
        listOf(
            QuickAppTile("Camera", "camera", Icons.Filled.CameraAlt),
            QuickAppTile("Clock", "clock", Icons.Filled.Alarm),
            QuickAppTile("Phone", "phone", Icons.Filled.Call),
            QuickAppTile("Messages", "messages", Icons.AutoMirrored.Filled.Message),
            QuickAppTile("Browser", "browser", Icons.Filled.Language),
            QuickAppTile("Calc", "calculator", Icons.Filled.Calculate),
            QuickAppTile("Contacts", "contacts", Icons.Filled.Contacts),
            QuickAppTile("Settings", "settings", Icons.Filled.Settings),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Phone Controls",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${snapshot.deviceModel} • Android ${snapshot.androidVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_telemetry_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh device telemetry",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Live Telemetry Card
            item {
                val storageFraction = (snapshot.storageUsedGb / snapshot.storageTotalGb).coerceIn(0f, 1f)
                VaultCard(
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = extended.borderSubtle,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TelemetryTile(
                            icon = if (snapshot.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                            label = "BATTERY",
                            value = "${snapshot.batteryPercent}%",
                            sub = "${if (snapshot.isCharging) "Charging" else "Discharging"} • ${"%.1f".format(snapshot.batteryTempC)}°C",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile(
                            icon = Icons.Filled.Storage,
                            label = "FREE STORAGE",
                            value = "${"%.1f".format(snapshot.storageFreeGb)} GB",
                            sub = "of ${"%.1f".format(snapshot.storageTotalGb)} GB",
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { storageFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Local IP: ${snapshot.localIpAddress}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusChip(
                            text = if (snapshot.wifiConnected) "WI-FI ON" else "OFFLINE",
                            color = if (snapshot.wifiConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }

            // Flashlight & Sound Mode
            item {
                VaultCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (snapshot.torchOn) {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (snapshot.torchOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                                    contentDescription = null,
                                    tint = if (snapshot.torchOn) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column {
                                Text(
                                    text = "Flashlight / Torch",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (!snapshot.torchAvailable) {
                                        "Flash hardware unavailable"
                                    } else if (snapshot.torchOn) {
                                        "Currently ON"
                                    } else {
                                        "Currently OFF"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Button(
                            onClick = onToggleTorch,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (snapshot.torchOn) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (snapshot.torchOn) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier.testTag("torch_toggle_button"),
                        ) {
                            Text(if (snapshot.torchOn) "Turn Off" else "Turn On")
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Sound Mode",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val modes = listOf(
                            Triple(RingerModeState.NORMAL, "Ring", Icons.Filled.NotificationsActive),
                            Triple(RingerModeState.VIBRATE, "Vibrate", Icons.Filled.Vibration),
                            Triple(RingerModeState.SILENT, "Silent", Icons.Filled.NotificationsOff),
                        )
                        modes.forEachIndexed { index, (mode, label, icon) ->
                            SegmentedButton(
                                selected = snapshot.ringerMode == mode,
                                onClick = { onSetRingerMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                                icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("ringer_${mode.name.lowercase()}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    VolumeSliderRow(
                        label = "Media Volume",
                        percent = snapshot.mediaVolumePercent,
                        onChangeFinished = { onSetVolume(AudioManager.STREAM_MUSIC, it) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    VolumeSliderRow(
                        label = "Ring Volume",
                        percent = snapshot.ringVolumePercent,
                        onChangeFinished = { onSetVolume(AudioManager.STREAM_RING, it) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    VolumeSliderRow(
                        label = "Alarm Volume",
                        percent = snapshot.alarmVolumePercent,
                        onChangeFinished = { onSetVolume(AudioManager.STREAM_ALARM, it) },
                    )
                }
            }

            // System Settings Shortcuts
            item {
                SectionHeader(title = "System Panels", subtitle = "Direct Android shortcuts")
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    settingsTiles.chunked(3).forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowTiles.forEach { tile ->
                                Surface(
                                    onClick = { onOpenSettings(tile.action) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, extended.borderSubtle),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("setting_${tile.label.lowercase()}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = tile.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Text(
                                            text = tile.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Custom Local Routines
            item {
                SectionHeader(
                    title = "Local Routines",
                    subtitle = "Chain multiple device commands in one tap",
                    trailing = {
                        Button(
                            onClick = { showAddRoutineDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_routine_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_add_routine), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("New")
                        }
                    },
                )
            }
            items(routines, key = { it.id }) { routine ->
                RoutineCard(
                    routine = routine,
                    onRun = { onRunRoutine(routine) },
                    onDelete = { onDeleteRoutine(routine) },
                )
            }

            // Quick App Launcher
            item {
                SectionHeader(title = "Quick Launch", subtitle = "Open phone tools without searching")
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    builtInApps.chunked(4).forEach { rowApps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowApps.forEach { app ->
                                Surface(
                                    onClick = { onLaunchBuiltIn(app.target) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, extended.borderSubtle),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = app.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (installedApps.isNotEmpty()) {
                item {
                    Text(
                        text = "Installed Apps (${installedApps.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(installedApps.take(20), key = { it.packageName }) { app ->
                            Surface(
                                onClick = { onLaunchApp(app) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, extended.borderSubtle),
                            ) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRoutineDialog) {
        AddRoutineDialog(
            onDismiss = { showAddRoutineDialog = false },
            onSave = { name, desc, cmds ->
                onAddRoutine(name, desc, cmds)
                showAddRoutineDialog = false
            },
        )
    }
}

@Composable
private fun TelemetryTile(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun VolumeSliderRow(
    label: String,
    percent: Int,
    onChangeFinished: (Int) -> Unit,
) {
    var sliderVal by remember(percent) { mutableFloatStateOf(percent.toFloat()) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                text = "${sliderVal.roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Slider(
            value = sliderVal,
            onValueChange = { sliderVal = it },
            onValueChangeFinished = { onChangeFinished(sliderVal.roundToInt()) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        )
    }
}

@Composable
private fun RoutineCard(
    routine: RoutineEntity,
    onRun: () -> Unit,
    onDelete: () -> Unit,
) {
    val icon = when (routine.iconKey) {
        "night" -> Icons.Filled.NightlightRound
        "work" -> Icons.Filled.WorkOutline
        "battery" -> Icons.Filled.BatteryChargingFull
        else -> Icons.Filled.PlayArrow
    }
    VaultCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = routine.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = routine.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (routine.lastRunAt > 0L) {
                    Text(
                        text = "Last run ${formatRelativeTime(routine.lastRunAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalVaultColors.current.mutedText,
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_routine_${routine.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete),
                    tint = LocalVaultColors.current.mutedText,
                )
            }
            Surface(
                onClick = onRun,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("run_routine_${routine.id}"),
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Run ${routine.name}",
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddRoutineDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var commands by remember { mutableStateOf("vibrate, volume 30, torch off") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Local Routine") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Routine name") },
                    placeholder = { Text("e.g. Movie Mode") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("routine_name_input"),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Short note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = commands,
                    onValueChange = { commands = it },
                    label = { Text("Commands (comma separated)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("routine_commands_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, desc, commands) },
                modifier = Modifier.testTag("save_routine_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
