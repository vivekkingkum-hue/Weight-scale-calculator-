package com.example.export

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

private const val TAG = "ShareHelper"

sealed interface ShareOutcome {
    data object Launched : ShareOutcome
    data class Failed(val message: String) : ShareOutcome
}

object ShareHelper {
    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val MIME_CSV = "text/csv"
    const val MIME_PDF = "application/pdf"

    fun shareFile(context: Context, file: File, mimeType: String, title: String): ShareOutcome {
        if (!file.exists() || file.length() <= 0L) {
            return ShareOutcome.Failed("Report file is missing or empty. Please export again.")
        }
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, title)
                clipData = ClipData.newUri(context.contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val hostActivity = context.findActivity()
            val chooser = Intent.createChooser(sendIntent, "Share $title").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (hostActivity == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            (hostActivity ?: context).startActivity(chooser)
            ShareOutcome.Launched
        } catch (e: Exception) {
            Log.e(TAG, "Failed to share report file", e)
            ShareOutcome.Failed(e.localizedMessage ?: "No share app available on this device.")
        }
    }

    fun openFile(context: Context, file: File, mimeType: String, title: String): ShareOutcome {
        if (!file.exists() || file.length() <= 0L) {
            return ShareOutcome.Failed("Report file is missing or empty. Please export again.")
        }
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                clipData = ClipData.newUri(context.contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val hostActivity = context.findActivity()
            if (hostActivity == null) {
                viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            (hostActivity ?: context).startActivity(Intent.createChooser(viewIntent, "Open $title"))
            ShareOutcome.Launched
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open report file", e)
            ShareOutcome.Failed("No PDF/spreadsheet viewer app found. Tap Share instead.")
        }
    }

    private fun Context.findActivity(): Activity? {
        var current = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
