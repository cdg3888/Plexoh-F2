package com.cdgapp.plexoh.ui.screens.shorts

import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cdgapp.plexoh.data.preferences.YouTubeHubQuality
import com.cdgapp.plexoh.data.preferences.YouTubeHubTab
import com.cdgapp.plexoh.ui.theme.PlexohColors

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YouTubeHubSettingsSheet(
    uiState: ShortsUiState,
    onDismiss: () -> Unit,
    onSetInitialTab: (YouTubeHubTab) -> Unit,
    onSetDefaultDownloadQuality: (YouTubeHubQuality) -> Unit,
    onSetShowCategoryChips: (Boolean) -> Unit,
    onSetStartupCategory: (String) -> Unit,
    onAddCustomSuggestion: (String) -> Unit,
    onRemoveCustomSuggestion: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141414),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ajustes de YouTube Hub",
                    style = MaterialTheme.typography.titleMedium,
                    color = PlexohColors.ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onDismiss) {
                    Text("Listo", color = PlexohColors.ElectricCyan, fontWeight = FontWeight.SemiBold)
                }
            }

            HubSettingsSectionCard(title = "Inicio del Hub") {
                Text(
                    text = "Pestaña inicial",
                    color = PlexohColors.TextSecondary,
                    style = MaterialTheme.typography.labelMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YouTubeHubTab.entries.forEach { tab ->
                        FilterChip(
                            selected = uiState.hubSettings.initialTab == tab,
                            onClick = { onSetInitialTab(tab) },
                            label = { Text(if (tab == YouTubeHubTab.VIDEOS) "Videos" else "Shorts") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PlexohColors.ElectricCyan,
                                selectedLabelColor = PlexohColors.OnCyan,
                                containerColor = Color(0xFF212121),
                                labelColor = Color.White
                            )
                        )
                    }
                }
            }

            HubSettingsSectionCard(title = "Descargas y Compartir") {
                HubShareDownloadQualitySetting(
                    selected = uiState.hubSettings.downloadQuality,
                    onSelect = onSetDefaultDownloadQuality
                )
            }

            HubSettingsSectionCard(title = "Feed y Sugerencias") {
                HubSettingItem("Categorías", uiState.hubSettings.showCategoryChips, onSetShowCategoryChips)
                HubStartupCategorySetting(
                    categories = uiState.availableCategories,
                    selectedStartup = uiState.hubSettings.startupCategory,
                    customSuggestions = uiState.hubSettings.customSuggestions,
                    onSelectStartup = onSetStartupCategory,
                    onAddCustom = onAddCustomSuggestion,
                    onRemoveCustom = onRemoveCustomSuggestion
                )
            }
        }
    }
}

@Composable
private fun HubSettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF1B1B1B),
        border = BorderStroke(1.dp, Color(0xFF2B2B2B))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = PlexohColors.ElectricCyan,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
private fun HubSettingItem(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = PlexohColors.ElectricCyan)
        )
    }
}

@Composable
private fun HubShareDownloadQualitySetting(
    selected: YouTubeHubQuality,
    onSelect: (YouTubeHubQuality) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val displayLabel: (YouTubeHubQuality) -> String = { quality ->
        if (quality == YouTubeHubQuality.AUTO) "Preguntar siempre" else quality.label
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Descargar con Plexoh",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Box {
                TextButton(onClick = { expanded = true }) {
                    Text(displayLabel(selected), color = PlexohColors.ElectricCyan)
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    containerColor = Color(0xFF212121)
                ) {
                    YouTubeHubQuality.entries.forEach { quality ->
                        DropdownMenuItem(
                            text = { Text(displayLabel(quality), color = Color.White) },
                            onClick = {
                                onSelect(quality)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
        Text(
            text = "Si eliges una calidad fija (ej. 1080p) y no está disponible al compartir un enlace, se guardará automáticamente en Cola de Captura.",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF9E9E9E)
        )
    }
}

@Composable
private fun HubStartupCategorySetting(
    categories: List<ShortsCategory>,
    selectedStartup: String,
    customSuggestions: List<String>,
    onSelectStartup: (String) -> Unit,
    onAddCustom: (String) -> Unit,
    onRemoveCustom: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var newSuggestionText by remember { mutableStateOf("") }
    val selectedLabel = categories.firstOrNull { it.query.equals(selectedStartup, ignoreCase = true) }?.label
        ?: selectedStartup.ifBlank { "Tendencias" }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Sugerencia de inicio",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Box {
                TextButton(onClick = { expanded = true }) {
                    Text(selectedLabel, color = PlexohColors.ElectricCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    containerColor = Color(0xFF212121)
                ) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    cat.label,
                                    color = if (cat.query.equals(selectedStartup, ignoreCase = true)) {
                                        PlexohColors.ElectricCyan
                                    } else {
                                        Color.White
                                    }
                                )
                            },
                            onClick = {
                                onSelectStartup(cat.query)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = newSuggestionText,
                onValueChange = { newSuggestionText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Tema personalizado (ej. fútbol)", fontSize = 12.sp, color = Color(0xFFAAAAAA)) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = Color.White)
            )
            Button(
                onClick = {
                    val clean = newSuggestionText.trim()
                    if (clean.isNotBlank()) {
                        onAddCustom(clean)
                        newSuggestionText = ""
                    }
                },
                enabled = newSuggestionText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PlexohColors.ElectricCyan),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("Fijar", color = PlexohColors.OnCyan, fontSize = 12.sp)
            }
        }
        if (customSuggestions.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(customSuggestions, key = { idx, topic -> "${topic.lowercase()}_$idx" }) { _, topic ->
                    InputChip(
                        selected = topic.equals(selectedStartup, ignoreCase = true),
                        onClick = { onSelectStartup(topic) },
                        label = { Text(topic, fontSize = 12.sp) },
                        colors = InputChipDefaults.inputChipColors(
                            selectedContainerColor = PlexohColors.ElectricCyan,
                            selectedLabelColor = PlexohColors.OnCyan,
                            containerColor = Color(0xFF212121),
                            labelColor = Color.White,
                            trailingIconColor = Color(0xFFAAAAAA)
                        ),
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Eliminar sugerencia $topic",
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onRemoveCustom(topic) }
                            )
                        }
                    )
                }
            }
        }
    }
}
