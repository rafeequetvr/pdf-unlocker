package com.example.pdfunlocker.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import com.example.pdfunlocker.logic.UnlockResult
import com.example.pdfunlocker.logic.unlockPdf
import kotlinx.coroutines.launch

@Composable
fun UnlockerScreen(
    incomingPdfUri: Uri? = null,
    onIncomingPdfHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var unlockedUri by remember { mutableStateOf<Uri?>(null) }
    var unlockedFileName by remember { mutableStateOf("") }

    // മറ്റ് ആപ്പുകളിൽ നിന്ന് Share ചെയ്തു വരുന്ന PDF തനിയെ ലോഡ് ചെയ്യുന്നു
    LaunchedEffect(incomingPdfUri) {
        if (incomingPdfUri != null) {
            selectedUri = incomingPdfUri
            selectedFileName = FileHelper.getFileName(context, incomingPdfUri)
            password = ""
            errorMessage = null
            unlockedUri = null
            onIncomingPdfHandled()
        }
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedFileName = FileHelper.getFileName(context, uri)
            errorMessage = null
            unlockedUri = null
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val sourceUri = selectedUri
        if (destUri != null && sourceUri != null) {
            scope.launch {
                isLoading = true
                errorMessage = null
                unlockedUri = null

                when (val result = unlockPdf(context, sourceUri, destUri, password)) {
                    is UnlockResult.Success -> {
                        unlockedUri = result.savedUri
                        unlockedFileName = FileHelper.getFileName(context, result.savedUri)
                        password = ""
                    }
                    UnlockResult.WrongPassword -> {
                        errorMessage = "Wrong password. Please try again."
                    }
                    UnlockResult.NotEncrypted -> {
                        errorMessage = "This PDF is not password protected."
                    }
                    is UnlockResult.Error -> {
                        errorMessage = result.message
                    }
                }
                isLoading = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            HeaderBanner()

            Spacer(modifier = Modifier.height(6.dp))

            FilePickerCard(
                fileName = selectedFileName,
                onPickClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }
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
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        label = { Text("Enter PDF Password") },
                        placeholder = { Text("Leave blank if only print/copy locked") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Key, contentDescription = null)
                        },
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

                    Button(
                        onClick = {
                            val suggestedName = FileHelper.buildUnlockedName(selectedFileName ?: "document.pdf")
                            savePdfLauncher.launch(suggestedName)
                        },
                        enabled = selectedUri != null && !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Unlocking...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Unlock & Save PDF", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            errorMessage?.let { msg ->
                ErrorBanner(message = msg)
            }

            unlockedUri?.let { savedUri ->
                SuccessActionCard(
                    savedFileName = unlockedFileName,
                    onOpenClick = { FileHelper.openPdf(context, savedUri) },
                    onShareClick = { FileHelper.sharePdf(context, savedUri) },
                    onResetClick = {
                        selectedUri = null
                        selectedFileName = null
                        password = ""
                        unlockedUri = null
                        errorMessage = null
                    }
                )
            }
        }
    }
}
