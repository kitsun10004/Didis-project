package com.pooks.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pooks.app.R
import com.pooks.app.data.model.AppPreferences
import com.pooks.app.data.model.ThemeMode
import com.pooks.app.data.repository.AuthUser
import com.pooks.app.ui.viewmodel.StorageBreakdown
import com.pooks.app.util.BookUtils

@Composable
fun SettingsScreen(
    user: AuthUser?,
    preferences: AppPreferences,
    storage: StorageBreakdown,
    gutenbergCount: Int,
    statusMessage: String?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onReduceAnimationsChange: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onRefreshCatalog: () -> Unit,
    onSyncNow: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onMessageShown: () -> Unit
) {
    val context = LocalContext.current
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
    val accountDeletionUrl = stringResource(R.string.account_deletion_url)
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showCreditsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            snackbarHostState.showSnackbar(statusMessage)
            onMessageShown()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Account section
            item {
                SectionCard(title = "Account") {
                    if (user != null) {
                        Text(
                            text = user.displayName ?: user.email ?: user.phoneNumber ?: "Signed in",
                            style = MaterialTheme.typography.titleMedium
                        )
                        val secondary = user.email?.takeIf { it.isNotBlank() }
                            ?: user.phoneNumber?.takeIf { it.isNotBlank() }
                        if (!secondary.isNullOrBlank()) {
                            Text(
                                text = secondary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onSyncNow, enabled = !isBusy) {
                                Text("Sync now")
                            }
                            OutlinedButton(onClick = onSignOut, enabled = !isBusy) {
                                Text("Sign out")
                            }
                        }
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("settings_delete_account")
                        ) {
                            Text("Delete account", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Text(
                            text = "Guest mode — your library stays on this device.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onSignInClick) {
                            Text("Sign in to sync")
                        }
                    }
                }
            }

            // Appearance
            item {
                SectionCard(title = "Appearance") {
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.displayName) },
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow(
                        label = "Reduce animations",
                        checked = preferences.reduceAnimations,
                        onCheckedChange = onReduceAnimationsChange
                    )
                }
            }

            // Downloads & Catalog
            item {
                SectionCard(title = "Downloads") {
                    ToggleRow(
                        label = "Wi-Fi only downloads",
                        checked = preferences.wifiOnlyDownloads,
                        onCheckedChange = onWifiOnlyChange
                    )
                    Text(
                        text = "Off allows downloads over Wi-Fi or mobile data. Turn it on to wait for Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Project Gutenberg catalog", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (gutenbergCount > 0) "$gutenbergCount titles available in Gutendex" else "Catalogue count not loaded",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                            )
                        }
                        TextButton(onClick = onRefreshCatalog, enabled = !isBusy) {
                            Text("Refresh")
                        }
                    }
                }
            }

            // Storage breakdown
            item {
                SectionCard(title = "Storage") {
                    StorageRow("Downloaded books", BookUtils.formatBytes(storage.booksBytes))
                    StorageRow("Cover thumbnails", BookUtils.formatBytes(storage.coversBytes))
                    StorageRow("Cache & offline info", BookUtils.formatBytes(storage.cacheBytes))
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onClearCache,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("settings_clear_cache")
                    ) {
                        Text("Clear cache")
                    }
                }
            }

            // About & Legal
            item {
                SectionCard(title = "About") {
                    ClickableRow("Credits & Data Sources") { showCreditsDialog = true }
                    ClickableRow("Privacy Policy") { showPrivacyDialog = true }
                    ClickableRow("Open-source licenses") { showLicensesDialog = true }
                    ClickableRow("Delete account via web") {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(accountDeletionUrl))
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete account?") },
            text = {
                Text("This permanently deletes your Pooks cloud account and synced library metadata. Books downloaded on this device will stay here.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "Pooks keeps your EPUB and PDF files strictly on your device—book files are never uploaded or synced. " +
                        "When you sign in, only your library metadata, shelf order, reading progress, bookmarks, and highlights are synced securely to Firebase Firestore. " +
                        "You can delete your account anytime in Settings or via ${accountDeletionUrl}."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(privacyPolicyUrl)))
                        }
                        showPrivacyDialog = false
                    }
                ) { Text("Read full policy") }
            },
            dismissButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }

    if (showCreditsDialog) {
        AlertDialog(
            onDismissRequest = { showCreditsDialog = false },
            title = { Text("Credits & Sources") },
            text = {
                Text(
                    "• General book metadata: Open Library\n" +
                        "• Project Gutenberg catalogue: Gutendex API\n" +
                        "• Gutenberg EPUB/PDF downloads: Project Gutenberg\n" +
                        "• Other public-domain books: Standard Ebooks & Wikisource (WS Export)\n" +
                        "• Reader engine: Readium Kotlin Toolkit & PDFium\n" +
                        "• Typography: Cormorant Garamond & Inter"
                )
            },
            confirmButton = {
                TextButton(onClick = { showCreditsDialog = false }) { Text("Close") }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-source licenses") },
            text = {
                Text(
                    "Pooks uses open-source libraries including Jetpack Compose, Room, DataStore, WorkManager, " +
                        "Coil, OkHttp, Retrofit, Moshi, Readium Kotlin Toolkit (BSD-3-Clause), PDFium (Apache 2.0), " +
                        "and Firebase Android SDK."
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StorageRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f))
    }
}

@Composable
private fun ClickableRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
