package com.cdgapp.plexoh.karaoke.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.cdgapp.plexoh.karaoke.data.ai.KaraokeQualityProfile
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KaraokeStudioBottomSheet(
    onDismiss: () -> Unit,
    onSelectLocalFile: () -> Unit,
    onSelectFromLibrary: () -> Unit
) {
    val context = LocalContext.current
    var qualityProfile by remember {
        mutableStateOf(KaraokeQualityProfile.selectedOrRecommended(context))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Estudio Karaoke / Extractor IA",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Selecciona el origen de audio o video para separar voces o generar tu video karaoke.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Calidad de separación",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "La opción rápida se recomienda para teléfonos con poca memoria. Puedes cambiarla cuando quieras.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = qualityProfile == KaraokeQualityProfile.FAST,
                            onClick = {
                                qualityProfile = KaraokeQualityProfile.FAST
                                KaraokeQualityProfile.saveSelection(context, qualityProfile)
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Rápido · 29,7 MB")
                            Text(
                                "Modelo ligero · solapamiento 25 %",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = qualityProfile == KaraokeQualityProfile.HIGH_QUALITY,
                            onClick = {
                                qualityProfile = KaraokeQualityProfile.HIGH_QUALITY
                                KaraokeQualityProfile.saveSelection(context, qualityProfile)
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Alta calidad · 66,8 MB")
                            Text(
                                "Modelo actual · solapamiento 50 %",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onSelectLocalFile,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text("Abrir archivo local del teléfono")
            }

            Button(
                onClick = onSelectFromLibrary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.MicOff, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text("Elegir audio descargado en Plexoh")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
