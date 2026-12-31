package com.example.pdfunlocker.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.pdfunlocker.logic.PasswordStore

@Composable
fun UnlockerScreen(
    incomingPdfUris: List<Uri> = emptyList(),
    onIncomingPdfsHandled: () -> Unit = {}
) {
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var savedPasswords by remember { mutableStateOf(PasswordStore.getPasswords(context)) }
    var autoSaveEnabled by remember { mutableStateOf(PasswordStore.isAutoSaveEnabled(context)) }
    var autoTryEnabled by remember { mutableStateOf(PasswordStore.isAutoTryEnabled(context)) }
    var showPasswordsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(incomingPdfUris) {
        if (incomingPdfUris.isNotEmpty()) {
            selectedTab = 0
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
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HeaderBanner(
                savedPasswordCount = savedPasswords.size,
                onManagePasswordsClick = { showPasswordsDialog = true }
            )

            ModeTabRow(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )

            if (selectedTab == 0) {
                UnlockTabContent(
                    incomingPdfUris = incomingPdfUris,
                    onIncomingHandled = onIncomingPdfsHandled,
                    savedPasswords = savedPasswords,
                    onSaveNewPassword = { pwd ->
                        savedPasswords = PasswordStore.addPassword(context, pwd)
                    },
                    autoSaveEnabled = autoSaveEnabled,
                    onAutoSaveChange = { enabled ->
                        autoSaveEnabled = enabled
                        PasswordStore.setAutoSaveEnabled(context, enabled)
                    },
                    autoTryEnabled = autoTryEnabled,
                    onAutoTryChange = { enabled ->
                        autoTryEnabled = enabled
                        PasswordStore.setAutoTryEnabled(context, enabled)
                    }
                )
            } else {
                LockTabContent(
                    autoSaveEnabled = autoSaveEnabled,
                    onAutoSaveChange = { enabled ->
                        autoSaveEnabled = enabled
                        PasswordStore.setAutoSaveEnabled(context, enabled)
                    }
                )
            }
        }
    }

    if (showPasswordsDialog) {
        SavedPasswordsDialog(
            passwords = savedPasswords,
            onAdd = { pwd ->
                savedPasswords = PasswordStore.addPassword(context, pwd)
            },
            onDelete = { pwd ->
                savedPasswords = PasswordStore.removePassword(context, pwd)
            },
            onDismiss = { showPasswordsDialog = false }
        )
    }
}
