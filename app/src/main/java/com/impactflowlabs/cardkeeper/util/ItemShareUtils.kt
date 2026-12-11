package com.impactflowlabs.cardkeeper.util

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ItemShareUtils {
    fun shareItemAsPdf(
        context: Context,
        itemTitle: String,
        imagePaths: List<Pair<String, String>>
    ) {
        val validPaths = imagePaths.filter { !it.second.isNullOrBlank() }
        if (validPaths.isEmpty()) {
            Toast.makeText(context, "No scanned images available to export", Toast.LENGTH_SHORT).show()
            return
        }

        val fragmentActivity = context.findFragmentActivity()
        if (fragmentActivity == null) {
            Toast.makeText(context, "Authentication unavailable", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(context, "Authenticating...", Toast.LENGTH_SHORT).show()
        BiometricAuthHelper(
            activity = fragmentActivity,
            onSuccess = {
                Toast.makeText(context, "Generating PDF...", Toast.LENGTH_SHORT).show()
                CoroutineScope(Dispatchers.Main).launch {
                    val exportManager = PdfExportManager(context)
                    val result = exportManager.exportItemToPdf(itemTitle, validPaths)
                    if (result.isSuccess) {
                        val pdfFile = result.getOrNull()
                        if (pdfFile != null && pdfFile.exists()) {
                            try {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    pdfFile
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Scanned Document PDF"))
                            } catch (e: Exception) {
                                Toast.makeText(context, "Failed to share PDF: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        Toast.makeText(context, "Failed to generate PDF: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onError = { err ->
                Toast.makeText(context, "Authentication failed: $err", Toast.LENGTH_SHORT).show()
            }
        ).authenticate(
            title = "Authentication Required",
            subtitle = "Confirm your identity to share $itemTitle PDF"
        )
    }

    private fun Context.findFragmentActivity(): FragmentActivity? {
        var ctx: Context? = this
        while (ctx != null) {
            if (ctx is FragmentActivity) return ctx
            ctx = if (ctx is ContextWrapper) ctx.baseContext else null
        }
        return null
    }
}
