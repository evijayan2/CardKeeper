package com.impactflowlabs.cardkeeper.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.impactflowlabs.cardkeeper.R

val WELCOME_PRIVACY_POINTS = listOf("On-device only", "Hardware-encrypted", "Zero cloud")

@Composable
fun WelcomeScreen(
    onRegisterClick: () -> Unit,
    onQuitClick: () -> Unit,
    suggestedPackLabel: String? = null,
    suggestedPackSelected: Boolean = suggestedPackLabel != null,
    onSuggestedPackToggle: ((Boolean) -> Unit)? = null
) {
    val privacyPoints = listOf(
        stringResource(R.string.ui_privacy_on_device),
        stringResource(R.string.ui_privacy_hardware_encrypted),
        stringResource(R.string.ui_privacy_zero_cloud)
    )
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val configuration = LocalConfiguration.current
            val screenHeight = configuration.screenHeightDp.dp
            val logoSize = (screenHeight * 0.22f).coerceIn(100.dp, 180.dp)

            // App Logo
            Image(
                painter = painterResource(id = R.mipmap.ic_app_logo_1),
                contentDescription = null, // Decorative; the app name below describes the screen.
                modifier = Modifier.size(logoSize)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // App Name
            Text(
                text = stringResource(id = R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(id = R.string.stored_only_device),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    privacyPoints.forEach { point ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.secondary,
                                        shape = CircleShape
                                    )
                            )
                            Text(
                                text = point,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (!suggestedPackLabel.isNullOrBlank()) {
                // Drop the trailing " Pack" so the title does not repeat "Region Pack".
                val packBaseName = suggestedPackLabel.orEmpty().removeSuffix(" Pack").trim()
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                role = Role.Checkbox,
                                enabled = onSuggestedPackToggle != null,
                                onClick = { onSuggestedPackToggle?.invoke(!suggestedPackSelected) }
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ui_enable_pack_title, packBaseName),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.suggested_pack_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // Visual selection state; the whole row handles the toggle click.
                        Checkbox(
                            checked = suggestedPackSelected,
                            onCheckedChange = null,
                            enabled = onSuggestedPackToggle != null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Unlock Button
            Button(
                onClick = onRegisterClick,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)
            ) {
                Text(stringResource(R.string.ui_unlock_with_biometrics))
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quit Button
            OutlinedButton(
                onClick = onQuitClick,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)
            ) {
                Text(stringResource(R.string.ui_quit))
            }
        }
    }
}
