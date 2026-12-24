package com.impactflowlabs.cardkeeper.ui.export

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/**
 * Generic exportable image/page descriptor shared across legacy item routes
 * and Wave 2 dynamic `DocumentRecord` detail screens.
 */
data class ExportableImage(
    val id: String,
    val label: String,
    val encryptedPath: String
)

/** Final export configuration confirmed by the user in [ExportOptionsDialog]. */
data class PdfExportRequest(
    val selectedImages: List<ExportableImage>,
    val passwordProtect: Boolean,
    val userPassword: String,
    val includeLocation: Boolean = true
)

/**
 * Reusable PDF export dialog supporting default-on password protection (Free)
 * and selective per-page/image checkboxes (Pro).
 */
@Composable
fun ExportOptionsDialog(
    itemTitle: String,
    availableImages: List<ExportableImage>,
    isProUser: Boolean,
    onDismiss: () -> Unit,
    onConfirmExport: (PdfExportRequest) -> Unit,
    onRequestProUpsell: (() -> Unit)? = null
) {
    val validImages = remember(availableImages) {
        availableImages.filter { it.encryptedPath.isNotBlank() }
    }
    var selectedIds by remember(validImages, isProUser) {
        mutableStateOf(validImages.map { it.id }.toSet())
    }
    var passwordProtect by remember { mutableStateOf(true) }
    var userPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val allSelected = validImages.isNotEmpty() && selectedIds.size == validImages.size
    val canExport = selectedIds.isNotEmpty() && (!passwordProtect || userPassword.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export $itemTitle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (validImages.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isProUser) "Pages to Include" else "Pages to Include (Pro)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(
                            enabled = isProUser,
                            onClick = {
                                selectedIds = if (allSelected) emptySet() else validImages.map { it.id }.toSet()
                            }
                        ) {
                            Text(if (allSelected) "Clear" else "Select All")
                        }
                    }
                    validImages.forEach { image ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = !isProUser || image.id in selectedIds,
                                enabled = isProUser,
                                onCheckedChange = { checked ->
                                    selectedIds = if (checked) selectedIds + image.id else selectedIds - image.id
                                }
                            )
                            Text(
                                text = image.label,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (!isProUser && onRequestProUpsell != null) {
                        TextButton(onClick = onRequestProUpsell) {
                            Text("Unlock selective page export with Kards Pro")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Password Protect PDF",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(checked = passwordProtect, onCheckedChange = { passwordProtect = it })
                }

                if (passwordProtect) {
                    OutlinedTextField(
                        value = userPassword,
                        onValueChange = { userPassword = it },
                        label = { Text("Export Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Share this password via a separate channel from the PDF file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canExport,
                onClick = {
                    val chosen = if (isProUser) {
                        validImages.filter { it.id in selectedIds }
                    } else {
                        validImages
                    }
                    onConfirmExport(
                        PdfExportRequest(
                            selectedImages = chosen,
                            passwordProtect = passwordProtect,
                            userPassword = if (passwordProtect) userPassword else "",
                            includeLocation = true
                        )
                    )
                }
            ) {
                Text("Export PDF")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
