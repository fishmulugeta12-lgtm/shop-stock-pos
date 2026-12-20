@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.shopstock.pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(
    pendingCount: Int,
    lastSyncTime: String,
    webAppUrl: String,
    syncSecret: String,
    staffNames: List<String>,
    isOwnerUnlocked: Boolean,
    isSyncing: Boolean,
    statusMessage: String?,
    onSyncNow: () -> Unit,
    onRestore: () -> Unit,
    onSaveConnection: (url: String, secret: String) -> Unit,
    onChangePin: (String) -> Unit,
    onSaveStaff: (List<String>) -> Unit,
    onToggleOwnerLock: () -> Unit
) {
    var urlInput by remember(webAppUrl) { mutableStateOf(webAppUrl) }
    var secretInput by remember(syncSecret) { mutableStateOf(syncSecret) }
    var staffInput by remember(staffNames) { mutableStateOf(staffNames.joinToString(", ")) }
    var newPin by remember { mutableStateOf("") }
    var newPinAgain by remember { mutableStateOf("") }
    var pinMessage by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }

    val backupOn = webAppUrl.startsWith("https://")

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
    ) {
        // ---------- Backup ----------
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Backup to Google Sheets")
                    when {
                        !backupOn -> Text(
                            "Backup is OFF. Your sales are only on this phone. If the phone is lost or broken, they are gone. Ask the owner to set up the backup link below.",
                            color = AmberWarning,
                            fontWeight = FontWeight.Medium
                        )
                        pendingCount > 0 -> Text(
                            "$pendingCount changes waiting to be backed up. This happens by itself when there is internet.",
                            color = AmberWarning,
                            fontWeight = FontWeight.Medium
                        )
                        else -> Text("Everything is backed up.", color = EmeraldGreen, fontWeight = FontWeight.Bold)
                    }
                    Text("Last backup: $lastSyncTime", style = MaterialTheme.typography.bodySmall)

                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncing && backupOn,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Working…")
                        } else {
                            Icon(Icons.Default.Backup, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Back up now", fontWeight = FontWeight.Bold)
                        }
                    }
                    statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // ---------- Owner ----------
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionTitle("Owner mode")
                            Text(
                                if (isOwnerUnlocked) "ON – profit, prices and stock changes are open." else "OFF – helpers cannot see profit or change prices.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        OutlinedButton(onClick = onToggleOwnerLock) {
                            Icon(if (isOwnerUnlocked) Icons.Default.LockOpen else Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isOwnerUnlocked) "Lock" else "Unlock")
                        }
                    }
                    if (!isOwnerUnlocked) {
                        Text(
                            "Owner mode locks itself again when you leave the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (isOwnerUnlocked) {
            // ---------- Staff ----------
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Who sells in your shop?")
                        Text(
                            "Type the names, separated by commas. Each sale shows who made it.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = staffInput,
                            onValueChange = { staffInput = it },
                            label = { Text("Names") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = { onSaveStaff(staffInput.split(",")) }) { Text("Save names") }
                    }
                }
            }

            // ---------- PIN ----------
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Change owner PIN")
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { if (it.length <= 6) newPin = it.filter { ch -> ch.isDigit() }; pinMessage = null },
                            label = { Text("New PIN (4 to 6 digits)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newPinAgain,
                            onValueChange = { if (it.length <= 6) newPinAgain = it.filter { ch -> ch.isDigit() }; pinMessage = null },
                            label = { Text("Type it again") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        pinMessage?.let { Text(it, color = AlertRed, style = MaterialTheme.typography.bodySmall) }
                        Button(
                            enabled = newPin.isNotEmpty(),
                            onClick = {
                                when {
                                    newPin.length < 4 -> pinMessage = "Use at least 4 digits."
                                    newPin != newPinAgain -> pinMessage = "The two PINs are not the same."
                                    else -> { onChangePin(newPin); newPin = ""; newPinAgain = ""; pinMessage = null }
                                }
                            }
                        ) { Text("Save new PIN") }
                        Text(
                            "Forgot the PIN? Reinstall the app, then use \"Restore from backup\" to get your records back.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // ---------- Connection ----------
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Backup link (one-time setup)")
                        Text(
                            "Paste the web app link and the secret word from your Google Sheet script. The README explains how to get them.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("Web app link (https://script.google.com/…)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = secretInput,
                            onValueChange = { secretInput = it },
                            label = { Text("Secret word") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = { onSaveConnection(urlInput, secretInput) }) { Text("Save link") }
                    }
                }
            }

            // ---------- Restore ----------
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, AmberWarning),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("New phone? Restore from backup")
                        Text(
                            "Copies all products, restocks and sales from your Google Sheet onto this phone. Nothing on this phone is deleted.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(onClick = { confirmRestore = true }, enabled = backupOn && !isSyncing) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore from backup")
                        }
                    }
                }
            }
        }
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore from backup?") },
            text = { Text("Records from your Google Sheet will be added to this phone. Newer records win.") },
            confirmButton = { Button(onClick = { confirmRestore = false; onRestore() }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } }
        )
    }
}
