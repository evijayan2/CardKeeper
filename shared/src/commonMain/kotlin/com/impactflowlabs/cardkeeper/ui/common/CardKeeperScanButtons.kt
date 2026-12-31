package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.form_back_captured
import kards.shared.generated.resources.form_back_cd
import kards.shared.generated.resources.form_document_images
import kards.shared.generated.resources.form_front_captured
import kards.shared.generated.resources.form_front_cd
import kards.shared.generated.resources.form_scan_back
import kards.shared.generated.resources.form_scan_front
import org.jetbrains.compose.resources.stringResource

@Composable
fun CardKeeperScanButtons(
    hasFrontImage: Boolean,
    onScanFront: () -> Unit,
    sectionTitle: String = stringResource(Res.string.form_document_images),
    frontLabel: String = stringResource(Res.string.form_scan_front),
    frontCapturedLabel: String = stringResource(Res.string.form_front_captured),
    hasBackImage: Boolean = false,
    onScanBack: (() -> Unit)? = null,
    backLabel: String = stringResource(Res.string.form_scan_back),
    backCapturedLabel: String = stringResource(Res.string.form_back_captured),
    showBack: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = sectionTitle,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onScanFront,
                modifier = Modifier.weight(1f),
                colors = if (hasFrontImage)
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                else ButtonDefaults.buttonColors()
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.PhotoCamera, stringResource(Res.string.form_front_cd))
                    Text(if (hasFrontImage) frontCapturedLabel else frontLabel)
                }
            }

            if (showBack && onScanBack != null) {
                Button(
                    onClick = onScanBack,
                    modifier = Modifier.weight(1f),
                    colors = if (hasBackImage)
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    else ButtonDefaults.buttonColors()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.PhotoCamera, stringResource(Res.string.form_back_cd))
                        Text(if (hasBackImage) backCapturedLabel else backLabel)
                    }
                }
            }
        }
    }
}
