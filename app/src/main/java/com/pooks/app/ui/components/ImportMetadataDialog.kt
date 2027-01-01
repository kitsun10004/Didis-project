package com.pooks.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.pooks.app.data.repository.PendingImport
import com.pooks.app.ui.theme.PooksThemeTokens
import com.pooks.app.ui.theme.blendSpineColor
import java.io.File

@Composable
fun ImportMetadataDialog(
    pending: PendingImport,
    onConfirm: (title: String, author: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(pending) { mutableStateOf(pending.extracted.title) }
    var author by remember(pending) { mutableStateOf(pending.extracted.author) }
    val isNight = PooksThemeTokens.extended.isNight
    val coverFile = pending.extracted.localCoverPath?.let { File(it) }?.takeIf { it.exists() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Import ${pending.extracted.format.name}",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (pending.duplicateBookTitle != null) {
                    Text(
                        text = "Looks like \"${pending.duplicateBookTitle}\" is already on your shelf. You can still save a separate copy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(92.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(blendSpineColor(pending.extracted.dominantColor, isNight))
                    ) {
                        if (coverFile != null) {
                            AsyncImage(
                                model = coverFile,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = pending.extracted.format.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        pending.extracted.pageCount?.let { pages ->
                            Text(
                                text = "$pages pages",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                        pending.extracted.language?.let { lang ->
                            Text(
                                text = lang.uppercase(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_title_input")
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Author") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_author_input")
                )
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, author) },
                modifier = Modifier.testTag("import_confirm_button")
            ) {
                Text("Add to shelf")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
