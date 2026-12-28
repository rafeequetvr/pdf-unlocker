package com.example.pdfunlocker.logic

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface UnlockResult {
    data class Success(val savedUri: Uri) : UnlockResult
    data object WrongPassword : UnlockResult
    data object NotEncrypted : UnlockResult
    data class Error(val message: String) : UnlockResult
}

suspend fun unlockPdf(
    context: Context,
    sourceUri: Uri,
    destinationUri: Uri,
    password: String
): UnlockResult = withContext(Dispatchers.IO) {
    try {
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            PDDocument.load(input, password).use { document ->
                if (!document.isEncrypted) {
                    return@withContext UnlockResult.NotEncrypted
                }

                document.setAllSecurityToBeRemoved(true)

                context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                    document.save(output)
                } ?: return@withContext UnlockResult.Error("Could not save the unlocked file.")
            }
        } ?: return@withContext UnlockResult.Error("Could not read the selected PDF.")

        UnlockResult.Success(destinationUri)
    } catch (e: InvalidPasswordException) {
        UnlockResult.WrongPassword
    } catch (e: Exception) {
        UnlockResult.Error(e.localizedMessage ?: "Something went wrong.")
    }
}
