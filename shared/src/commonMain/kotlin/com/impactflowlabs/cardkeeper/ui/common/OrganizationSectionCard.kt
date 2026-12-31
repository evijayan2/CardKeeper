package com.impactflowlabs.cardkeeper.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.home_add
import kards.shared.generated.resources.home_folder_optional
import kards.shared.generated.resources.home_hide
import kards.shared.generated.resources.home_optional_folder_tags
import kards.shared.generated.resources.home_organization
import kards.shared.generated.resources.home_tags_comma
import org.jetbrains.compose.resources.stringResource

/**
 * Collapsible card matching the legacy Add/Edit flow for assigning an optional
 * folder and comma-separated tags to any document record.
 */
@Composable
fun OrganizationSectionCard(
    folder: String,
    onFolderChange: (String) -> Unit,
    tagsText: String,
    onTagsTextChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(folder.isNotBlank() || tagsText.isNotBlank()) }
    LaunchedEffect(folder, tagsText) {
        if (folder.isNotBlank() || tagsText.isNotBlank()) {
            expanded = true
        }
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                    Text(stringResource(Res.string.home_organization), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(Res.string.home_optional_folder_tags),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) stringResource(Res.string.home_hide) else stringResource(Res.string.home_add))
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null
                    )
                }
            }
            if (expanded) {
                val textFieldColors = cardKeeperTextFieldColors()
                OutlinedTextField(
                    value = folder,
                    onValueChange = onFolderChange,
                    label = { Text(stringResource(Res.string.home_folder_optional)) },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)
                )
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = onTagsTextChange,
                    label = { Text(stringResource(Res.string.home_tags_comma)) },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** Parses a comma-separated tag input string into trimmed, distinct non-blank tag values. */
fun parseOrganizationTagsInput(tagsText: String): List<String> =
    tagsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
