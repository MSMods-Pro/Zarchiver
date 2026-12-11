package com.example.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.theme.LocalPackRightColors
import com.example.utils.AppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    strings: AppStrings,
    onBack: () -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onSetExtractMode: (DefaultExtractMode) -> Unit,
    onSetDefaultFormat: (ArchiveFormat) -> Unit,
    onSetDefaultLevel: (CompressionLevel) -> Unit,
    onSetShowHidden: (Boolean) -> Unit,
    onSetFoldersFirst: (Boolean) -> Unit,
    onOpenSortDialog: () -> Unit,
    onSetThumbnails: (Boolean) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onClearTempData: () -> Unit,
    onRestoreSampleWorkspace: () -> Unit
) {
    BackHandler { onBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(strings.settings, style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsCard {
                SettingsDropdownRow(
                    icon = Icons.Filled.Palette,
                    title = strings.theme,
                    valueLabel = strings.themeLabel(preferences.themeMode),
                    options = ThemeMode.entries.map { it to strings.themeLabel(it) },
                    onSelect = onSetTheme
                )
                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                SettingsDropdownRow(
                    icon = Icons.Filled.Translate,
                    title = strings.language,
                    valueLabel = preferences.language.displayName,
                    options = AppLanguage.entries.map { it to it.displayName },
                    onSelect = onSetLanguage
                )
            }

            SettingsCard {
                SettingsDropdownRow(
                    icon = Icons.Filled.Unarchive,
                    title = strings.defaultExtractLocation,
                    valueLabel = strings.extractModeLabel(preferences.defaultExtractMode),
                    options = DefaultExtractMode.entries.map { it to strings.extractModeLabel(it) },
                    onSelect = onSetExtractMode
                )
                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                SettingsDropdownRow(
                    icon = Icons.Filled.Inventory2,
                    title = strings.defaultArchiveFormat,
                    valueLabel = preferences.defaultFormat.label,
                    options = listOf(
                        ArchiveFormat.ZIP,
                        ArchiveFormat.SEVEN_Z,
                        ArchiveFormat.TAR,
                        ArchiveFormat.GZ
                    ).map { it to it.label },
                    onSelect = onSetDefaultFormat
                )
                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                SettingsDropdownRow(
                    icon = Icons.Filled.Speed,
                    title = strings.defaultCompressionLevel,
                    valueLabel = strings.levelLabel(preferences.defaultCompressionLevel),
                    options = CompressionLevel.entries.map { it to strings.levelLabel(it) },
                    onSelect = onSetDefaultLevel
                )
            }

            SettingsCard {
                SettingsSwitchRow(
                    icon = Icons.Filled.Visibility,
                    title = strings.showHidden,
                    checked = preferences.showHidden,
                    onCheckedChange = onSetShowHidden
                )
                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                SettingsSwitchRow(
                    icon = Icons.Filled.FolderCopy,
                    title = strings.foldersFirst,
                    checked = preferences.foldersFirst,
                    onCheckedChange = onSetFoldersFirst
                )
                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                SettingsSwitchRow(
                    icon = Icons.Filled.Image,
                    title = strings.thumbnails,
                    checked = preferences.thumbnailsEnabled,
                    onCheckedChange = onSetThumbnails
                )
                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSortDialog)
                        .defaultMinSize(minHeight = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Sort, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.sortOrder, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${strings.sortFieldLabel(preferences.sortField)} • ${preferences.sortOrder.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalPackRightColors.current.mutedText
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = LocalPackRightColors.current.mutedText)
                }
            }

            SettingsCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onClearTempData)
                        .defaultMinSize(minHeight = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("clear_temp_data_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = LocalPackRightColors.current.amber)
                    Spacer(Modifier.width(16.dp))
                    Text(strings.clearTempData, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
                HorizontalDivider(color = LocalPackRightColors.current.borderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRestoreSampleWorkspace)
                        .defaultMinSize(minHeight = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("restore_samples_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Text(strings.resetSampleWorkspace, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalPackRightColors.current.borderSubtle)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .defaultMinSize(minHeight = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> SettingsDropdownRow(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    valueLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = LocalPackRightColors.current.mutedText)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    }
                )
            }
        }
    }
}
