package com.example.pdfunlocker.logic

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

enum class SaveMode {
    AUTO_DOWNLOADS,
    TEMP_SHARE,
    MANUAL_URI
}

sealed interface UnlockResult {
    data class Success(
        val savedUri: Uri,
        val savedFileName: String,
        val autoMatched: Boolean
    ) : UnlockResult

    data object WrongPassword : UnlockResult
    data object NotEncrypted : UnlockResult
    data class Error(val message: String) : UnlockResult
}

sealed interface LockResult {
    data class Success(val savedUri: Uri, val savedFileName: String) : LockResult
    data object AlreadyEncrypted : LockResult
    data class Error(val message: String) : LockResult
}

data class BatchUnlockResult(
    val unlockedUris: List<Uri>,
    val unlockedCount: Int,
    val skippedCount: Int,
    val failedCount: Int
)

suspend fun unlockPdfSmart(
    context: Context,
    sourceUri: Uri,
    manualPassword: String,
    savedPasswords: List<String>,
    saveMode: SaveMode,
    manualDestUri: Uri? = null,
    useAutoTry: Boolean = true
): UnlockResult = withContext(Dispatchers.IO) {
    try {
        val pdfBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: return@withContext UnlockResult.Error("Could not read the selected PDF.")

        val candidates = buildList {
            if (manualPassword.isNotEmpty()) {
                add(manualPassword)
                val trimmed = manualPassword.trim()
                if (trimmed.isNotEmpty() && trimmed != manualPassword) {
                    add(trimmed)
                }
            } else {
                add("")
            }

            if (useAutoTry) {
                if ("" !in this) add("")
                savedPasswords.forEach { pwd ->
                    if (pwd.isNotEmpty() && pwd !in this) add(pwd)
                }
            }
        }

        var loadedDoc: PDDocument? = null
        var matchedPwd: String? = null

        for (candidate in candidates) {
            try {
                loadedDoc = PDDocument.load(ByteArrayInputStream(pdfBytes), candidate)
                matchedPwd = candidate
                break
            } catch (_: InvalidPasswordException) {
                // അടുത്ത പാസ്‌വേഡ് ശ്രമിക്കുന്നു
            }
        }

        val document = loadedDoc ?: return@withContext UnlockResult.WrongPassword

        document.use { doc ->
            if (!doc.isEncrypted) {
                return@withContext UnlockResult.NotEncrypted
            }

            doc.setAllSecurityToBeRemoved(true)

            val originalName = FileHelper.getFileName(context, sourceUri)
            val outputName = FileHelper.buildUnlockedName(originalName)

            val targetUri = when (saveMode) {
                SaveMode.AUTO_DOWNLOADS -> FileHelper.createAutoSaveUri(context, outputName, "UnlockedPDFs")
                SaveMode.TEMP_SHARE -> FileHelper.createTempShareUri(context, outputName)
                SaveMode.MANUAL_URI -> manualDestUri
            } ?: return@withContext UnlockResult.Error("Could not create destination file.")

            context.contentResolver.openOutputStream(targetUri)?.use { output ->
                doc.save(output)
            } ?: return@withContext UnlockResult.Error("Could not write unlocked PDF.")

            val finalName = if (saveMode == SaveMode.MANUAL_URI) {
                FileHelper.getFileName(context, targetUri)
            } else {
                outputName
            }

            val wasAutoMatched = useAutoTry && manualPassword.isEmpty() && !matchedPwd.isNullOrEmpty()
            UnlockResult.Success(targetUri, finalName, wasAutoMatched)
        }
    } catch (e: Exception) {
        UnlockResult.Error(e.localizedMessage ?: "Something went wrong.")
    }
}

suspend fun unlockBatchPdfs(
    context: Context,
    sourceUris: List<Uri>,
    manualPassword: String,
    savedPasswords: List<String>,
    useAutoTry: Boolean = true
): BatchUnlockResult = withContext(Dispatchers.IO) {
    val unlockedUris = mutableListOf<Uri>()
    var skipped = 0
    var failed = 0

    for (uri in sourceUris) {
        when (
            val res = unlockPdfSmart(
                context = context,
                sourceUri = uri,
                manualPassword = manualPassword,
                savedPasswords = savedPasswords,
                saveMode = SaveMode.AUTO_DOWNLOADS,
                useAutoTry = useAutoTry
            )
        ) {
            is UnlockResult.Success -> unlockedUris.add(res.savedUri)
            UnlockResult.NotEncrypted -> skipped++
            UnlockResult.WrongPassword, is UnlockResult.Error -> failed++
        }
    }

    BatchUnlockResult(
        unlockedUris = unlockedUris,
        unlockedCount = unlockedUris.size,
        skippedCount = skipped,
        failedCount = failed
    )
}

suspend fun lockPdfSmart(
    context: Context,
    sourceUri: Uri,
    password: String,
    saveMode: SaveMode,
    manualDestUri: Uri? = null
): LockResult = withContext(Dispatchers.IO) {
    try {
        val pdfBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: return@withContext LockResult.Error("Could not read the selected PDF.")

        val document = try {
            PDDocument.load(ByteArrayInputStream(pdfBytes))
        } catch (_: InvalidPasswordException) {
            return@withContext LockResult.AlreadyEncrypted
        }

        document.use { doc ->
            if (doc.isEncrypted) {
                return@withContext LockResult.AlreadyEncrypted
            }

            val accessPermission = AccessPermission()
            val policy = StandardProtectionPolicy(password, password, accessPermission).apply {
                encryptionKeyLength = 128
                permissions = accessPermission
            }
            doc.protect(policy)

            val originalName = FileHelper.getFileName(context, sourceUri)
            val outputName = FileHelper.buildLockedName(originalName)

            val targetUri = when (saveMode) {
                SaveMode.AUTO_DOWNLOADS -> FileHelper.createAutoSaveUri(context, outputName, "LockedPDFs")
                SaveMode.TEMP_SHARE -> FileHelper.createTempShareUri(context, outputName)
                SaveMode.MANUAL_URI -> manualDestUri
            } ?: return@withContext LockResult.Error("Could not create destination file.")

            context.contentResolver.openOutputStream(targetUri)?.use { output ->
                doc.save(output)
            } ?: return@withContext LockResult.Error("Could not write locked PDF.")

            val finalName = if (saveMode == SaveMode.MANUAL_URI) {
                FileHelper.getFileName(context, targetUri)
            } else {
                outputName
            }

            LockResult.Success(targetUri, finalName)
        }
    } catch (e: Exception) {
        LockResult.Error(e.localizedMessage ?: "Failed to lock PDF.")
    }
}
