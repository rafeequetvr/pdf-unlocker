package com.example.pdfunlocker.logic

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

object FileHelper {

    fun getFileName(context: Context, uri: Uri): String {
        var name = "document.pdf"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(nameIndex) ?: name
            }
        }
        return name
    }

    fun buildUnlockedName(originalName: String): String {
        val clean = originalName.removePrefix("locked_").removePrefix("unlocked_")
        return if (clean.endsWith(".pdf", ignoreCase = true)) {
            "unlocked_$clean"
        } else {
            "unlocked_$clean.pdf"
        }
    }

    fun buildLockedName(originalName: String): String {
        val clean = originalName.removePrefix("unlocked_").removePrefix("locked_")
        return if (clean.endsWith(".pdf", ignoreCase = true)) {
            "locked_$clean"
        } else {
            "locked_$clean.pdf"
        }
    }

    fun createAutoSaveUri(context: Context, fileName: String, subFolder: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subFolder")
            }
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        } else {
            val dir = File(context.getExternalFilesDir(null), subFolder).apply { mkdirs() }
            val file = uniqueFile(dir, fileName)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    fun createTempShareUri(context: Context, fileName: String): Uri {
        val dir = File(context.cacheDir, "temp_pdfs").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        var file = File(dir, fileName)
        if (!file.exists()) return file
        val base = fileName.substringBeforeLast(".")
        val ext = fileName.substringAfterLast(".", "pdf")
        var count = 1
        while (file.exists()) {
            file = File(dir, "${base}_$count.$ext")
            count++
        }
        return file
    }

    fun openPdf(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Open PDF with"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No PDF viewer app found on this phone.", Toast.LENGTH_SHORT).show()
        }
    }

    fun sharePdf(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share PDF"))
    }

    fun shareMultiplePdfs(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size == 1) {
            sharePdf(context, uris.first())
            return
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "application/pdf"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Unlocked PDFs"))
    }
}
