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
import androidx.core.app.ActivityCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.impactflowlabs.cardkeeper.security.PasswordPolicy
import com.impactflowlabs.cardkeeper.security.PasswordTier
import com.impactflowlabs.cardkeeper.ui.export.ExportableImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ItemShareUtils {
    private const val REQUEST_EXPORT_LOCATION_PERMISSION = 216

    /**
     * Authenticates the user, prompts for an optional PDF export password (AES-256 via `pdfbox-android`),
     * and shares the generated PDF via `FileProvider`. Applies automatically to all 10 item routes.
     */
    fun shareItemAsPdf(
        context: Context,
        itemTitle: String,
        imagePaths: List<Pair<String, String>>,
        securityConfig: PdfExportSecurityConfig? = null,
        includeLocation: Boolean = true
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
            authenticateAndExport(fragmentActivity, itemTitle, validItems, securityConfig, includeLocation)
            return
        }

        showPasswordPromptAndExport(fragmentActivity, itemTitle, validItems)
    }

    /** Direct entry point for Compose `ExportOptionsDialog` callers with pre-selected images. */
    fun shareSelectedImagesAsPdf(
        context: Context,
        itemTitle: String,
        selectedImages: List<ExportableImage>,
        securityConfig: PdfExportSecurityConfig?,
        includeLocation: Boolean = true
    ) {
        val fragmentActivity = context.findFragmentActivity()
        if (fragmentActivity == null) {
            Toast.makeText(context, "Authentication unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        authenticateAndExport(fragmentActivity, itemTitle, selectedImages, securityConfig, includeLocation)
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
            text = "Protect this PDF with AES-256 encryption (min ${PasswordPolicy.PDF_MIN_LENGTH} characters). Share the password via a separate channel."
        }
        val passwordInput = EditText(activity).apply {
            hint = "Export Password"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        if (!ExportLocationProvider.hasLocationPermission(activity)) {
            ActivityCompat.requestPermissions(
                activity,
                ExportLocationProvider.LOCATION_PERMISSIONS,
                REQUEST_EXPORT_LOCATION_PERMISSION
            )
        }
        container.addView(hintText)
        container.addView(passwordInput)

        val dialog = AlertDialog.Builder(activity)
            .setTitle("Export $itemTitle")
            .setView(container)
            .setPositiveButton("Protect & Export", null)
            .setNeutralButton("Export Without Password") { _, _ ->
                authenticateAndExport(
                    activity = activity,
                    itemTitle = itemTitle,
                    items = validItems,
                    securityConfig = null,
                    includeLocation = true
                )
            }
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pwd = passwordInput.text?.toString().orEmpty()
                val validation = PasswordPolicy.validate(pwd, PasswordTier.PDF_EXPORT)
                if (!validation.isValid) {
                    passwordInput.error = validation.errorMessage
                    return@setOnClickListener
                }
                validation.warningMessage?.let { tip ->
                    Toast.makeText(activity, tip, Toast.LENGTH_SHORT).show()
                }
                dialog.dismiss()
                authenticateAndExport(
                    activity = activity,
                    itemTitle = itemTitle,
                    items = validItems,
                    securityConfig = PdfExportSecurityConfig(userPassword = pwd),
                    includeLocation = true
                )
            }
        }
        dialog.show()
    }

    private fun authenticateAndExport(
        activity: FragmentActivity,
        itemTitle: String,
        items: List<ExportableImage>,
        securityConfig: PdfExportSecurityConfig?,
        includeLocation: Boolean = true
    ) {
        Toast.makeText(activity, "Authenticating...", Toast.LENGTH_SHORT).show()
        BiometricAuthHelper(
            activity = activity,
            onSuccess = {
                Toast.makeText(activity, "Generating PDF...", Toast.LENGTH_SHORT).show()
                val locationLabel = if (includeLocation) {
                    val resolved = ExportLocationProvider.resolveLastKnownLocationLabel(activity)
                    if (resolved == null) {
                        Toast.makeText(
                            activity,
                            "Location unavailable; exporting without location metadata.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    resolved
                } else {
                    null
                }
                CoroutineScope(Dispatchers.Main).launch {
                    val exportManager = PdfExportManager(activity)
                    val result = exportManager.exportSelectedImagesToPdf(
                        itemTitle = itemTitle,
                        selectedImages = items,
                        securityConfig = securityConfig,
                        locationLabel = locationLabel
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
