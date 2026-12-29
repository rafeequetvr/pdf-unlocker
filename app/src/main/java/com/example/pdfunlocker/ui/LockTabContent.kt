package com.example.pdfunlocker.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.pdfunlocker.logic.FileHelper
import com.example.pdfunlocker.logic.LockResult
import com.example.pdfunlocker.logic.SaveMode
import com.example.pdfunlocker.logic.lockPdfSmart
import kotlinx.coroutines.launch

@Composable
fun LockTabContent(
    autoSaveEnabled: Boolean,
    onAutoSaveChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockSuccess by remember { mutableStateOf<LockResult.Success?>(null) }

    fun runLock(mode: SaveMode, manualDest: Uri? = null) {
        val src = selectedUri ?: return
        if (password.isBlank()) {
            errorMessage = "Please enter a password to protect this PDF."
            return
        }
        if (password != confirmPassword) {
            errorMessage = "Passwords do not match."
            return
        }

        scope.launch {
            isLoading = true
            errorMessage = null
            lockSuccess = null

            when (val res = lockPdfSmart(context, src, password, mode, manualDest)) {
                is LockResult.Success -> {
                    password = ""
                    confirmPassword = ""
                    if (mode == SaveMode.TEMP_SHARE) {
                        FileHelper.sharePdf(context, res.savedUri)
                    }
                    lockSuccess = res
                }
                LockResult.AlreadyEncrypted -> {
                    errorMessage = "This PDF already has a password."
                }
                is LockResult.Error -> {
                    errorMessage = res.message
                }
            }
            isLoading = false
        }
    }

    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedFileName = FileHelper.getFileName(context, uri)
            errorMessage = null
            lockSuccess = null
        }
    }

    val manualSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            runLock(SaveMode.MANUAL_URI, manualDest = destUri)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FilePickerCard(
            title = "PDF to Protect",
            subtitle = selectedFileName ?: "Tap to select an unlocked PDF",
            hasSelection = selectedUri != null,
            actionLabel = if (selectedUri != null) "Change" else "Browse",
            onPickClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) }
        )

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
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = { Text("Set New Password") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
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

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorMessage = null
                    },
                    label = { Text("Confirm Password") },
                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                AutoSaveToggleRow(
                    enabled = autoSaveEnabled,
                    folderLabel = "LockedPDFs",
                    onToggle = onAutoSaveChange
                )

                Button(
                    onClick = {
                        if (password.isBlank() || password != confirmPassword) {
                            runLock(SaveMode.AUTO_DOWNLOADS)
                        } else if (autoSaveEnabled) {
                            runLock(SaveMode.AUTO_DOWNLOADS)
                        } else {
                            val suggested = FileHelper.buildLockedName(selectedFileName ?: "document.pdf")
                            manualSaveLauncher.launch(suggested)
                        }
                    },
                    enabled = selectedUri != null && !isLoading,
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
                        Text("Locking...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Lock, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (autoSaveEnabled) "Lock & Auto-Save" else "Lock & Choose Folder",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = { runLock(SaveMode.TEMP_SHARE) },
                    enabled = selectedUri != null && !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Lock & Quick Share (No Save)", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        errorMessage?.let { ErrorBanner(message = it) }

        lockSuccess?.let { success ->
            SuccessActionCard(
                title = "PDF Locked!",
                subtitle = success.savedFileName,
                onOpenClick = { FileHelper.openPdf(context, success.savedUri) },
                onShareClick = { FileHelper.sharePdf(context, success.savedUri) },
                onResetClick = {
                    selectedUri = null
                    selectedFileName = null
                    password = ""
                    confirmPassword = ""
                    errorMessage = null
                    lockSuccess = null
                }
            )
        }
    }
}
