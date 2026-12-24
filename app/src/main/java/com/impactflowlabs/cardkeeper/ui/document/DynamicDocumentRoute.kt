package com.impactflowlabs.cardkeeper.ui.document

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.util.SecureClipboardHelper

/**
 * Android route wrapper connecting [DynamicDocumentDetailView] to [SecureClipboardHelper]
 * (API 33+ `EXTRA_IS_SENSITIVE` + 30-second auto-clear).
 */
@Composable
fun DynamicDocumentDetailRoute(
    docType: ResolvedDocumentType,
    fieldValues: Map<String, String>,
    localeTag: String = "en",
    onRequestBiometricReveal: ((onSuccess: () -> Unit) -> Unit)? = null,
    onOpenFullscreenBarcode: (() -> Unit)? = null,
    barcodeContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    DynamicDocumentDetailView(
        docType = docType,
        fieldValues = fieldValues,
        localeTag = localeTag,
        onCopyField = { value, label, sensitive ->
            SecureClipboardHelper.copy(
                context = context,
                label = label,
                text = value,
                sensitive = sensitive
            )
        },
        onRequestBiometricReveal = onRequestBiometricReveal,
        onOpenFullscreenBarcode = onOpenFullscreenBarcode,
        barcodeContent = barcodeContent,
        modifier = modifier
    )
}

/**
 * Temporarily boosts screen brightness to maximum while displaying Rewards barcodes/QRs.
 */
@Composable
fun MaxBrightnessEffect(enabled: Boolean) {
    val context = LocalContext.current
    DisposableEffect(enabled, context) {
        val window = (context as? Activity)?.window
        val previous = window?.attributes?.screenBrightness
        if (enabled && window != null) {
            window.attributes = window.attributes.apply {
                screenBrightness = 1.0f
            }
        }
        onDispose {
            if (enabled && window != null && previous != null) {
                window.attributes = window.attributes.apply {
                    screenBrightness = previous
                }
            }
        }
    }
}
