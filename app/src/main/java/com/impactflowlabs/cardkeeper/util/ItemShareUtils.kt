package com.impactflowlabs.cardkeeper.util

import android.app.AlertDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.impactflowlabs.cardkeeper.ui.export.ExportableImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ItemShareUtils {
    /**
     * Authenticates the user, prompts for an optional PDF export password (AES-256 via `pdfbox-android`),
     * and shares the generated PDF via `FileProvider`. Applies automatically to all 10 item routes.
     */
    fun shareItemAsPdf(
        context: Context,
        itemTitle: String,
        imagePaths: List<Pair<String, String>>,
        securityConfig: PdfExportSecurityConfig? = null
    ) {
        val validItems = imagePaths
            .filter { it.second.isNotBlank() }
            .mapIndexed { idx, (label, path) ->
                ExportableImage(id = "img_$idx", label = label, encryptedPath = path)
            }
        if (validItems.isEmpty()) {
            Toast.makeText(context, "No scanned images available to export", Toast.LENGTH_SHORT).show()
            return
        }

        val fragmentActivity = context.findFragmentActivity()
        if (fragmentActivity == null) {
            Toast.makeText(context, "Authentication unavailable", Toast.LENGTH_SHORT).show()
            return
        }

        if (securityConfig != null) {
            authenticateAndExport(fragmentActivity, itemTitle, validItems, securityConfig)
            return
        }

        showPasswordPromptAndExport(fragmentActivity, itemTitle, validItems)
    }

    /** Direct entry point for Compose `ExportOptionsDialog` callers with pre-selected images. */
    fun shareSelectedImagesAsPdf(
        context: Context,
        itemTitle: String,
        selectedImages: List<ExportableImage>,
        securityConfig: PdfExportSecurityConfig?
    ) {
        val fragmentActivity = context.findFragmentActivity()
        if (fragmentActivity == null) {
            Toast.makeText(context, "Authentication unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        authenticateAndExport(fragmentActivity, itemTitle, selectedImages, securityConfig)
    }

    private fun showPasswordPromptAndExport(
        activity: FragmentActivity,
        itemTitle: String,
        validItems: List<ExportableImage>
    ) {
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * activity.resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val hintText = TextView(activity).apply {
            text = "Protect this PDF with AES-256 encryption. Share the password via a separate channel."
        }
        val passwordInput = EditText(activity).apply {
            hint = "Export Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        container.addView(hintText)
        container.addView(passwordInput)

        AlertDialog.Builder(activity)
            .setTitle("Export $itemTitle")
            .setView(container)
            .setPositiveButton("Protect & Export") { _, _ ->
                val pwd = passwordInput.text?.toString().orEmpty()
                if (pwd.isBlank()) {
                    Toast.makeText(activity, "Enter a password or choose Unprotected Export.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                authenticateAndExport(
                    activity = activity,
                    itemTitle = itemTitle,
                    items = validItems,
                    securityConfig = PdfExportSecurityConfig(userPassword = pwd)
                )
            }
            .setNeutralButton("Export Without Password") { _, _ ->
                authenticateAndExport(activity, itemTitle, validItems, securityConfig = null)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun authenticateAndExport(
        activity: FragmentActivity,
        itemTitle: String,
        items: List<ExportableImage>,
        securityConfig: PdfExportSecurityConfig?
    ) {
        Toast.makeText(activity, "Authenticating...", Toast.LENGTH_SHORT).show()
        BiometricAuthHelper(
            activity = activity,
            onSuccess = {
                Toast.makeText(activity, "Generating PDF...", Toast.LENGTH_SHORT).show()
                CoroutineScope(Dispatchers.Main).launch {
                    val exportManager = PdfExportManager(activity)
                    val result = exportManager.exportSelectedImagesToPdf(
                        itemTitle = itemTitle,
                        selectedImages = items,
                        securityConfig = securityConfig
                    )
                    if (result.isSuccess) {
                        val pdfFile = result.getOrNull()
                        if (pdfFile != null && pdfFile.exists()) {
                            try {
                                val uri = FileProvider.getUriForFile(
                                    activity,
                                    "${activity.packageName}.fileprovider",
                                    pdfFile
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                activity.startActivity(
                                    Intent.createChooser(shareIntent, "Share Scanned Document PDF")
                                )
                            } catch (e: Exception) {
                                Toast.makeText(activity, "Failed to share PDF: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        Toast.makeText(
                            activity,
                            "Failed to generate PDF: ${result.exceptionOrNull()?.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onError = { err ->
                Toast.makeText(activity, "Authentication failed: $err", Toast.LENGTH_SHORT).show()
            }
        ).authenticate(
            title = "Authentication Required",
            subtitle = "Confirm your identity to share $itemTitle"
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
