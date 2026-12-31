package com.example.pdfunlocker.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.pdfunlocker.logic.*
import kotlinx.coroutines.launch

@Composable
fun UnlockTabContent(
    incomingPdfUris: List<Uri>,
    onIncomingHandled: () -> Unit,
    savedPasswords: List<String>,
    onSaveNewPassword: (String) -> Unit,
    autoSaveEnabled: Boolean,
    onAutoSaveChange: (Boolean) -> Unit,
    autoTryEnabled: Boolean,
    onAutoTryChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectedTitle by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var rememberPassword by remember { mutableStateOf(false) }
    var manualOverride by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var singleSuccess by remember { mutableStateOf<UnlockResult.Success?>(null) }
    var batchSuccess by remember { mutableStateOf<BatchUnlockResult?>(null) }

    val isManualMode = !autoTryEnabled || manualOverride

    fun resetResults() {
        statusError = null
        singleSuccess = null
        batchSuccess = null
    }

    fun runSingleUnlock(
        uri: Uri,
        mode: SaveMode,
        useAutoTry: Boolean,
        manualDest: Uri? = null,
        silentFail: Boolean = false
    ) {
        scope.launch {
            isLoading = true
            resetResults()
            val typedPwd = if (useAutoTry) "" else password
            val result = unlockPdfSmart(
                context = context,
                sourceUri = uri,
                manualPassword = typedPwd,
                savedPasswords = savedPasswords,
                saveMode = mode,
                manualDestUri = manualDest,
                useAutoTry = useAutoTry
            )
            when (result) {
                is UnlockResult.Success -> {
                    if (!useAutoTry && rememberPassword && typedPwd.isNotBlank()) {
                        onSaveNewPassword(typedPwd)
                    }
                    password = ""
                    rememberPassword = false
                    manualOverride = false
                    if (mode == SaveMode.TEMP_SHARE) {
                        FileHelper.sharePdf(context, result.savedUri)
                    }
                    singleSuccess = result
                }
                UnlockResult.WrongPassword -> {
                    if (useAutoTry) {
                        manualOverride = true
                        statusError = "Saved passwords didn't match. Please enter the password manually."
                    } else if (typedPwd.isEmpty()) {
                        statusError = "This PDF requires a password. Please enter it above."
                    } else {
                        statusError = "Wrong password. Please try again."
                    }
                }
                UnlockResult.NotEncrypted -> {
                    statusError = "This PDF is already unlocked (no password)."
                }
                is UnlockResult.Error -> {
                    statusError = result.message
                }
            }
            isLoading = false
        }
    }

    // മറ്റ് ആപ്പുകളിൽ നിന്ന് Share ചെയ്തു വരുന്ന PDF-കൾ
    LaunchedEffect(incomingPdfUris) {
        if (incomingPdfUris.isNotEmpty()) {
            selectedUris = incomingPdfUris
            selectedTitle = if (incomingPdfUris.size == 1) {
                FileHelper.getFileName(context, incomingPdfUris.first())
            } else {
                "${incomingPdfUris.size} PDF files selected"
            }
            password = ""
            manualOverride = false
            resetResults()
            onIncomingHandled()

            if (incomingPdfUris.size == 1 && autoTryEnabled && savedPasswords.isNotEmpty() && autoSaveEnabled) {
                runSingleUnlock(
                    uri = incomingPdfUris.first(),
                    mode = SaveMode.AUTO_DOWNLOADS,
                    useAutoTry = true,
                    silentFail = true
                )
            }
        }
    }

    val singlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUris = listOf(uri)
            selectedTitle = FileHelper.getFileName(context, uri)
            manualOverride = false
            resetResults()
        }
    }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris = uris
            selectedTitle = if (uris.size == 1) {
                FileHelper.getFileName(context, uris.first())
            } else {
                "${uris.size} PDF files selected (Batch)"
            }
            manualOverride = false
            resetResults()
        }
    }

    val manualSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val src = selectedUris.firstOrNull()
        if (destUri != null && src != null) {
            runSingleUnlock(src, SaveMode.MANUAL_URI, useAutoTry = !isManualMode, manualDest = destUri)
        }
    }

    val isBatch = selectedUris.size > 1

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FilePickerCard(
            title = if (isBatch) "Batch Mode (${selectedUris.size} PDFs)" else "Locked PDF",
            subtitle = selectedTitle ?: "Tap to select a PDF file",
            hasSelection = selectedUris.isNotEmpty(),
            actionLabel = if (selectedUris.isNotEmpty()) "Change" else "Browse",
            onPickClick = { singlePicker.launch(arrayOf("application/pdf")) }
        )

        OutlinedButton(
            onClick = { multiPicker.launch(arrayOf("application/pdf")) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.LibraryBooks, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Select Multiple PDFs (Batch Unlock)", fontWeight = FontWeight.SemiBold)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PasswordModeSelector(
                    isManualMode = isManualMode,
                    savedCount = savedPasswords.size,
                    onSelectManual = {
                        manualOverride = false
                        onAutoTryChange(false)
                        statusError = null
                    },
                    onSelectAutoTry = {
                        manualOverride = false
                        onAutoTryChange(true)
                        statusError = null
                    }
                )

                if (isManualMode) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            statusError = null
                        },
                        label = { Text("Enter PDF Password") },
                        placeholder = { Text("Type password manually") },
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (password.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = rememberPassword,
                                onCheckedChange = { rememberPassword = it }
                            )
                            Text(
                                text = "Save password for future Auto-Try",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (savedPasswords.isNotEmpty()) {
                                    "Auto-Try will test your ${savedPasswords.size} saved password(s)."
                                } else {
                                    "No saved passwords yet. Add from top button or switch to Manual."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!isBatch) {
                    AutoSaveToggleRow(
                        enabled = autoSaveEnabled,
                        folderLabel = "UnlockedPDFs",
                        onToggle = onAutoSaveChange
                    )
                }

                Button(
                    onClick = {
                        if (isBatch) {
                            scope.launch {
                                isLoading = true
                                resetResults()
                                val typedPwd = if (isManualMode) password else ""
                                val report = unlockBatchPdfs(
                                    context = context,
                                    sourceUris = selectedUris,
                                    manualPassword = typedPwd,
                                    savedPasswords = savedPasswords,
                                    useAutoTry = !isManualMode
                                )
                                if (isManualMode && rememberPassword && typedPwd.isNotBlank() && report.unlockedCount > 0) {
                                    onSaveNewPassword(typedPwd)
                                }
                                if (report.unlockedCount > 0) {
                                    batchSuccess = report
                                    password = ""
                                } else {
                                    if (!isManualMode) manualOverride = true
                                    statusError = "Could not unlock files. Try entering the password manually."
                                }
                                isLoading = false
                            }
                        } else {
                            val src = selectedUris.firstOrNull() ?: return@Button
                            if (autoSaveEnabled) {
                                runSingleUnlock(src, SaveMode.AUTO_DOWNLOADS, useAutoTry = !isManualMode)
                            } else {
                                val suggested = FileHelper.buildUnlockedName(selectedTitle ?: "document.pdf")
                                manualSaveLauncher.launch(suggested)
                            }
                        }
                    },
                    enabled = selectedUris.isNotEmpty() && !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Unlocking...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                isBatch -> "Unlock All (${selectedUris.size}) to Downloads"
                                autoSaveEnabled -> "Unlock & Auto-Save"
                                else -> "Unlock & Choose Folder"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!isBatch) {
                    OutlinedButton(
                        onClick = {
                            val src = selectedUris.firstOrNull() ?: return@OutlinedButton
                            runSingleUnlock(src, SaveMode.TEMP_SHARE, useAutoTry = !isManualMode)
                        },
                        enabled = selectedUris.isNotEmpty() && !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Unlock & Quick Share (No Save)", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        statusError?.let { ErrorBanner(message = it) }

        singleSuccess?.let { success ->
            SuccessActionCard(
                title = if (success.autoMatched) "Auto-Unlocked!" else "PDF Unlocked!",
                subtitle = success.savedFileName,
                onOpenClick = { FileHelper.openPdf(context, success.savedUri) },
                onShareClick = { FileHelper.sharePdf(context, success.savedUri) },
                onResetClick = {
                    selectedUris = emptyList()
                    selectedTitle = null
                    password = ""
                    manualOverride = false
                    resetResults()
                }
            )
        }

        batchSuccess?.let { report ->
            val details = buildString {
                append("${report.unlockedCount} saved to Downloads/UnlockedPDFs")
                if (report.skippedCount > 0) append(" • ${report.skippedCount} already unlocked")
                if (report.failedCount > 0) append(" • ${report.failedCount} failed")
            }
            SuccessActionCard(
                title = "Batch Unlock Done!",
                subtitle = details,
                showOpen = report.unlockedUris.size == 1,
                shareLabel = "Share All (${report.unlockedCount})",
                onOpenClick = { report.unlockedUris.firstOrNull()?.let { FileHelper.openPdf(context, it) } },
                onShareClick = { FileHelper.shareMultiplePdfs(context, report.unlockedUris) },
                onResetClick = {
                    selectedUris = emptyList()
                    selectedTitle = null
                    password = ""
                    manualOverride = false
                    resetResults()
                }
            )
        }
    }
}

@Composable
private fun PasswordModeSelector(
    isManualMode: Boolean,
    savedCount: Int,
    onSelectManual: () -> Unit,
    onSelectAutoTry: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PasswordModeChip(
                label = "Manual",
                icon = Icons.Rounded.Keyboard,
                selected = isManualMode,
                onClick = onSelectManual,
                modifier = Modifier.weight(1f)
            )
            PasswordModeChip(
                label = "Auto-Try ($savedCount)",
                icon = Icons.Rounded.Bolt,
                selected = !isManualMode,
                onClick = onSelectAutoTry,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PasswordModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
