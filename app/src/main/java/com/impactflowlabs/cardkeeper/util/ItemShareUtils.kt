package com.impactflowlabs.cardkeeper.util

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.security.PasswordPolicy
import com.impactflowlabs.cardkeeper.security.PasswordTier
import com.impactflowlabs.cardkeeper.ui.export.ExportableImage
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
        securityConfig: PdfExportSecurityConfig? = null,
        includeLocation: Boolean = false
    ) {
        val validItems = imagePaths
            .filter { it.second.isNotBlank() }
            .mapIndexed { idx, (label, path) ->
                ExportableImage(id = "img_$idx", label = label, encryptedPath = path)
            }
        if (validItems.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.ui_no_scanned_images), Toast.LENGTH_SHORT).show()
            return
        }

        val fragmentActivity = context.findFragmentActivity()
        if (fragmentActivity == null) {
            Toast.makeText(context, context.getString(R.string.ui_auth_unavailable), Toast.LENGTH_SHORT).show()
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
        includeLocation: Boolean = false
    ) {
        val fragmentActivity = context.findFragmentActivity()
        if (fragmentActivity == null) {
            Toast.makeText(context, context.getString(R.string.ui_auth_unavailable), Toast.LENGTH_SHORT).show()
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
            text = activity.getString(R.string.protect_pdf_aes, PasswordPolicy.PDF_MIN_LENGTH)
        }
        val passwordInput = EditText(activity).apply {
            hint = activity.getString(R.string.ui_export_password)
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        container.addView(hintText)
        container.addView(passwordInput)

        val dialog = AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.ui_export_named, itemTitle))
            .setView(container)
            .setPositiveButton(activity.getString(R.string.ui_protect_and_export), null)
            .setNeutralButton(activity.getString(R.string.ui_export_without_password)) { _, _ ->
                authenticateAndExport(
                    activity = activity,
                    itemTitle = itemTitle,
                    items = validItems,
                    securityConfig = null,
                    includeLocation = false
                )
            }
            .setNegativeButton(activity.getString(R.string.ui_cancel), null)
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
                    includeLocation = false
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
        includeLocation: Boolean = false
    ) {
        Toast.makeText(activity, activity.getString(R.string.ui_authenticating), Toast.LENGTH_SHORT).show()
        BiometricAuthHelper(
            activity = activity,
            onSuccess = {
                Toast.makeText(activity, activity.getString(R.string.ui_generating_pdf), Toast.LENGTH_SHORT).show()
                val locationLabel = if (includeLocation) {
                    val resolved = ExportLocationProvider.resolveLastKnownLocationLabel(activity)
                    if (resolved == null) {
                        Toast.makeText(
                            activity,
                            activity.getString(R.string.ui_location_unavailable),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    resolved
                } else {
                    null
                }
                activity.lifecycleScope.launch {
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
                                    Intent.createChooser(
                                        shareIntent,
                                        activity.getString(R.string.ui_share_pdf_chooser)
                                    )
                                )
                            } catch (e: Exception) {
                                Toast.makeText(activity, activity.getString(R.string.ui_share_pdf_failed), Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        Toast.makeText(
                            activity,
                            activity.getString(R.string.ui_generate_pdf_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onError = { err ->
                Toast.makeText(activity, activity.getString(R.string.ui_auth_failed), Toast.LENGTH_SHORT).show()
            }
        ).authenticate(
            title = activity.getString(R.string.ui_auth_required),
            subtitle = activity.getString(R.string.ui_confirm_identity_share, itemTitle)
        )
    }

}
