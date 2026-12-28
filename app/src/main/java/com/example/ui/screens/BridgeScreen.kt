package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.TrustedDeviceEntity
import com.example.engine.BridgeActivity
import com.example.engine.BridgeState
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusChip
import com.example.ui.components.VaultCard
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.LocalVaultColors

@Composable
fun BridgeScreen(
    bridgeState: BridgeState,
    trustedDevices: List<TrustedDeviceEntity>,
    onToggleServer: (Boolean) -> Unit,
    onRegeneratePin: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onAddTrustedDevice: (String, String) -> Unit,
    onDeleteTrustedDevice: (TrustedDeviceEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    val extended = LocalVaultColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_pc_bridge)
    } else null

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
                Column {
                    Text(
                        text = "PC Local Link",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Control your phone from your computer over home Wi-Fi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Hero Illustration Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (bridgeState.isRunning) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            extended.borderSubtle
                        }
                    ),
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                        ) {
                            AsyncImage(
                                model = R.drawable.img_pc_bridge,
                                contentDescription = stringResource(R.string.cd_pc_bridge_banner),
                                placeholder = previewPainter,
                                error = previewPainter,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            StatusChip(
                                text = if (bridgeState.isRunning) "LAN SERVER ACTIVE" else "STOPPED",
                                color = if (bridgeState.isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Direct Wi-Fi Bridge",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (bridgeState.isRunning) {
                                        "Zero cloud • Serving local web panel on port ${bridgeState.port}"
                                    } else {
                                        "Off by default. Toggle on when linking your PC."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = bridgeState.isRunning,
                                onCheckedChange = onToggleServer,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("bridge_server_switch"),
                            )
                        }
                    }
                }
            }

            if (bridgeState.lastError != null) {
                item {
                    VaultCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
                    ) {
                        Text(
                            text = bridgeState.lastError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            // Connection Address + Pairing PIN
            item {
                VaultCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.WifiLock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "OPEN ON YOUR COMPUTER BROWSER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = bridgeState.accessUrl,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                                ),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        IconButton(
                            onClick = { onCopyText("Bridge URL", bridgeState.accessUrl) },
                            modifier = Modifier.testTag("copy_bridge_url_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, extended.borderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.size(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LOCAL 6-DIGIT PAIRING PIN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = bridgeState.pin.chunked(3).joinToString(" "),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                                        letterSpacing = 4.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            IconButton(
                                onClick = { onCopyText("Pairing PIN", bridgeState.pin) },
                                modifier = Modifier.testTag("copy_pin_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = onRegeneratePin,
                                modifier = Modifier.testTag("regenerate_pin_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.cd_regenerate_pin),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Tip: Both your phone and PC must be on the same Wi-Fi. No data touches any internet server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Trusted Computers (Room DB)
            item {
                SectionHeader(
                    title = "Trusted Computers",
                    subtitle = "Saved locally on this phone",
                    trailing = {
                        Button(
                            onClick = { showAddDeviceDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_trusted_pc_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Add PC")
                        }
                    },
                )
            }

            if (trustedDevices.isEmpty()) {
                item {
                    VaultCard(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)) {
                        Text(
                            text = "No saved PC profiles yet. Add your laptop or desktop IP to track local sessions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(trustedDevices, key = { it.id }) { device ->
                    VaultCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Computer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "${device.ipAddress} • ${formatRelativeTime(device.lastSeenAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onDeleteTrustedDevice(device) },
                                modifier = Modifier.testTag("delete_pc_${device.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete),
                                    tint = extended.mutedText,
                                )
                            }
                        }
                    }
                }
            }

            // Live Bridge Request Log
            item {
                SectionHeader(
                    title = "Bridge Session Log",
                    subtitle = "${bridgeState.requestCount} local requests handled",
                )
            }
            if (bridgeState.activities.isEmpty()) {
                item {
                    VaultCard(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)) {
                        Text(
                            text = "Start the bridge and open ${bridgeState.accessUrl} in your computer browser to control flashlight, volume, voice playback, and private notes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(bridgeState.activities, key = { it.id }) { act ->
                    BridgeActivityRow(act)
                }
            }
        }
    }

    if (showAddDeviceDialog) {
        AddTrustedDeviceDialog(
            onDismiss = { showAddDeviceDialog = false },
            onSave = { label, ip ->
                onAddTrustedDevice(label, ip)
                showAddDeviceDialog = false
            },
        )
    }
}

@Composable
private fun BridgeActivityRow(activity: BridgeActivity) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalVaultColors.current.borderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatusChip(
                text = activity.action,
                color = if (activity.allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activity.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${activity.clientIp} • ${activity.timeLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalVaultColors.current.mutedText,
                )
            }
        }
    }
}

@Composable
private fun AddTrustedDeviceDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var ip by remember { mutableStateOf("192.168.1.") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Trusted Computer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Device label") },
                    placeholder = { Text("e.g. Home Laptop") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pc_label_input"),
                )
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("Local IPv4 Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pc_ip_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, ip) },
                modifier = Modifier.testTag("save_pc_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
