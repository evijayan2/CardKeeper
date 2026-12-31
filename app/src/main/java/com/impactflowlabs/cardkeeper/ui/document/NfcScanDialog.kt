package com.impactflowlabs.cardkeeper.ui.document

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.provider.Settings
import android.util.Log
import com.impactflowlabs.cardkeeper.BuildConfig
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.CardKeeperApplication
import com.impactflowlabs.cardkeeper.R
import com.impactflowlabs.cardkeeper.scanning.nfc.NfcEmvReader
import com.impactflowlabs.cardkeeper.scanning.nfc.NfcFailureReason
import com.impactflowlabs.cardkeeper.scanning.nfc.NfcReadResult
import com.impactflowlabs.cardkeeper.scanning.nfc.hasNfcPermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

private const val NFC_DIALOG_TAG = "NfcScanDialog"

private const val EMV_READER_FLAGS =
    NfcAdapter.FLAG_READER_NFC_A or
        NfcAdapter.FLAG_READER_NFC_B or
        NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK

/**
 * Foreground NFC reader dialog scoped strictly to the Add/Edit card screen.
 * Uses [NfcAdapter.enableReaderMode] so Kards never intercepts global Wallet/transit taps.
 */
@Composable
internal fun NfcCardScanDialog(
    activity: Activity,
    onResult: (NfcReadResult) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val latestOnResult by rememberUpdatedState(onResult)
    val inFlight = remember { AtomicBoolean(false) }
    var isReading by remember { mutableStateOf(false) }
    var retryMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(activity) {
        if (!hasNfcPermission(activity)) {
            latestOnResult(NfcReadResult.Failure(NfcFailureReason.PERMISSION_DENIED))
            return@DisposableEffect onDispose {}
        }
        val adapter = try {
            NfcAdapter.getDefaultAdapter(activity)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(NFC_DIALOG_TAG, "getDefaultAdapter failed: ${e.javaClass.simpleName}")
            }
            null
        }
        if (adapter == null) {
            latestOnResult(NfcReadResult.Failure(NfcFailureReason.UNAVAILABLE))
            return@DisposableEffect onDispose {}
        }
        val callback = NfcAdapter.ReaderCallback { tag ->
            if (!inFlight.compareAndSet(false, true)) return@ReaderCallback
            scope.launch(Dispatchers.Main.immediate) {
                isReading = true
                retryMessage = null
                val result = try {
                    withContext(Dispatchers.IO) {
                        NfcEmvReader.readTag(tag)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SecurityException) {
                    if (BuildConfig.DEBUG) {
                        Log.w(NFC_DIALOG_TAG, "NFC read denied: ${e.javaClass.simpleName}")
                    }
                    NfcReadResult.Failure(NfcFailureReason.PERMISSION_DENIED)
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) {
                        Log.w(NFC_DIALOG_TAG, "NFC read failed: ${e.javaClass.simpleName}")
                    }
                    NfcReadResult.Failure(NfcFailureReason.IO_ERROR)
                } finally {
                    isReading = false
                }
                if (result is NfcReadResult.Failure && isRetryableNfcFailure(result.reason)) {
                    retryMessage = activity.getString(nfcFailureRes(result.reason))
                    inFlight.set(false)
                } else {
                    if (result is NfcReadResult.Failure) {
                        inFlight.set(false)
                    }
                    latestOnResult(result)
                }
            }
        }
        val enableError = try {
            adapter.enableReaderMode(activity, callback, EMV_READER_FLAGS, null)
            null
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(NFC_DIALOG_TAG, "enableReaderMode failed: ${e.javaClass.simpleName}")
            }
            e
        }
        if (enableError != null) {
            val reason = if (enableError is SecurityException) {
                NfcFailureReason.PERMISSION_DENIED
            } else {
                NfcFailureReason.UNAVAILABLE
            }
            latestOnResult(NfcReadResult.Failure(reason))
        }
        onDispose {
            try {
                adapter.disableReaderMode(activity)
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.w(NFC_DIALOG_TAG, "disableReaderMode failed: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Nfc,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.ui_tap_card_to_read)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.hold_card_steady),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(R.string.valid_chip_fields),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isReading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.ui_reading_chip), style = MaterialTheme.typography.bodySmall)
                    }
                } else if (retryMessage != null) {
                    Text(
                        text = retryMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_cancel))
            }
        }
    )
}

/**
 * Dialog shown when the device supports NFC hardware but NFC is currently turned off in Settings.
 */
@Composable
internal fun NfcDisabledDialog(
    context: Context,
    onSettingsLaunchFailed: () -> Unit = {},
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Nfc, contentDescription = null) },
        title = { Text(stringResource(R.string.ui_turn_on_nfc)) },
        text = {
            Text(stringResource(R.string.ui_nfc_turned_off_message))
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val app = context.applicationContext as? CardKeeperApplication
                    app?.isExternalActionActive = true
                    val launched = tryLaunchSettings(context, Settings.ACTION_NFC_SETTINGS) ||
                        tryLaunchSettings(context, Settings.ACTION_WIRELESS_SETTINGS)
                    if (!launched) {
                        app?.isExternalActionActive = false
                        onSettingsLaunchFailed()
                    }
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.ui_open_nfc_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_cancel))
            }
        }
    )
}

internal fun isRetryableNfcFailure(reason: NfcFailureReason): Boolean =
    reason == NfcFailureReason.TAG_LOST || reason == NfcFailureReason.IO_ERROR

internal fun nfcFailureRes(reason: NfcFailureReason): Int = when (reason) {
    NfcFailureReason.PERMISSION_DENIED -> R.string.ui_nfc_fail_permission
    NfcFailureReason.UNAVAILABLE -> R.string.ui_nfc_fail_unavailable
    NfcFailureReason.TAG_LOST -> R.string.ui_nfc_fail_tag_lost
    NfcFailureReason.UNSUPPORTED_CARD -> R.string.ui_nfc_fail_unsupported
    NfcFailureReason.NO_CARD_DATA -> R.string.ui_nfc_fail_no_data
    NfcFailureReason.IO_ERROR -> R.string.ui_nfc_fail_io_error
}

internal fun nfcFailureMessage(reason: NfcFailureReason): String = when (reason) {
    NfcFailureReason.PERMISSION_DENIED -> "NFC permission is required to scan cards."
    NfcFailureReason.UNAVAILABLE -> "NFC reader is unavailable right now. Enter details manually or scan a photo."
    NfcFailureReason.TAG_LOST -> "Card moved away too soon. Hold it steady and try again."
    NfcFailureReason.UNSUPPORTED_CARD -> "This card does not support contactless NFC reading."
    NfcFailureReason.NO_CARD_DATA -> "Could not read card details via NFC. Try again or scan a photo."
    NfcFailureReason.IO_ERROR -> "NFC read failed. Reposition the card and try again."
}

private fun tryLaunchSettings(context: Context, action: String): Boolean = try {
    context.startActivity(Intent(action))
    true
} catch (e: Exception) {
    if (BuildConfig.DEBUG) {
        Log.w(NFC_DIALOG_TAG, "Settings launch failed ($action): ${e.javaClass.simpleName}")
    }
    false
}
