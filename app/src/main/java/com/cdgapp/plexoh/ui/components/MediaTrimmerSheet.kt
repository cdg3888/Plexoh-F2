package com.cdgapp.plexoh.ui.components

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.cdgapp.plexoh.data.engines.MediaTrimmerEngine
import com.cdgapp.plexoh.data.playback.PlaybackCoordinationBus
import com.cdgapp.plexoh.domain.model.LibraryItem
import com.cdgapp.plexoh.domain.model.MediaTrimmerUiState
import com.cdgapp.plexoh.domain.model.TrimMediaRequest
import com.cdgapp.plexoh.domain.model.TrimMediaResult
import com.cdgapp.plexoh.ui.screens.library.LibraryFilterHelpers
import com.cdgapp.plexoh.ui.theme.PlexohColors
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MediaTrimmerEntryPoint {
    fun mediaTrimmerEngine(): MediaTrimmerEngine
    fun playbackCoordinationBus(): PlaybackCoordinationBus
}

private const val STEP_ADJUST_MS = 500L

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaTrimmerSheet(
    item: LibraryItem,
    onDismiss: () -> Unit,
    onTrimSuccess: (TrimMediaResult) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    val entryPoint = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            MediaTrimmerEntryPoint::class.java
        )
    }
    val trimmerEngine = remember(entryPoint) { entryPoint.mediaTrimmerEngine() }
    val coordinationBus = remember(entryPoint) { entryPoint.playbackCoordinationBus() }

    val isAudioSource = remember(item) { LibraryFilterHelpers.isAudioItem(item) }
    val sourceUri = remember(item.filePath) { resolveLocalMediaUri(item.filePath) }

    var totalDurationMs by remember(item.id) {
        mutableLongStateOf((item.durationSeconds.coerceAtLeast(0L) * 1000L).coerceAtLeast(1_000L))
    }
    var hasInitializedEnd by remember(item.id) {
        mutableStateOf(item.durationSeconds > 0L)
    }
    var startMs by remember(item.id) { mutableLongStateOf(0L) }
    var endMs by remember(item.id) {
        mutableLongStateOf((item.durationSeconds.coerceAtLeast(0L) * 1000L).coerceAtLeast(1_000L))
    }
    var userAdjustedRange by remember(item.id) { mutableStateOf(false) }

    var outputName by remember(item.id) { mutableStateOf("${item.title}_recorte") }
    var extractAudioOnly by remember(item.id) { mutableStateOf(false) }
    var replaceOriginal by remember(item.id) { mutableStateOf(false) }

    var uiState by remember(item.id) { mutableStateOf<MediaTrimmerUiState>(MediaTrimmerUiState.Idle) }
    var trimJob by remember { mutableStateOf<Job?>(null) }

    var isPlaying by remember(item.id) { mutableStateOf(false) }
    var currentPositionMs by remember(item.id) { mutableLongStateOf(0L) }
    var previewError by remember(item.id) { mutableStateOf<String?>(null) }

    val minSpanMs = remember(totalDurationMs) {
        if (totalDurationMs < 1_000L) totalDurationMs.coerceAtLeast(500L) else 1_000L
    }

    LaunchedEffect(item.id, item.filePath) {
        val probedMs = withContext(Dispatchers.IO) {
            probeDurationMillis(context, item.filePath)
        }
        if (probedMs > 0L) {
            totalDurationMs = probedMs
            if (!userAdjustedRange) {
                startMs = 0L
                endMs = probedMs
                hasInitializedEnd = true
            } else {
                endMs = endMs.coerceIn(minSpanMs, probedMs)
                startMs = startMs.coerceIn(0L, (endMs - minSpanMs).coerceAtLeast(0L))
            }
        }
    }

    val exoPlayer = remember(item.id, item.filePath) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            playWhenReady = false
            repeatMode = Player.REPEAT_MODE_OFF
            setMediaItem(MediaItem.fromUri(sourceUri))
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val playerDur = exoPlayer.duration.takeIf { it > 0L }
                if (playbackState == Player.STATE_READY && playerDur != null) {
                    totalDurationMs = playerDur
                    if (!hasInitializedEnd || !userAdjustedRange) {
                        startMs = 0L
                        endMs = playerDur
                        hasInitializedEnd = true
                    } else {
                        endMs = endMs.coerceAtMost(playerDur)
                        startMs = startMs.coerceAtMost((endMs - minSpanMs).coerceAtLeast(0L))
                    }
                } else if (playbackState == Player.STATE_ENDED && exoPlayer.playWhenReady) {
                    exoPlayer.seekTo(startMs)
                    exoPlayer.playWhenReady = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                previewError = "Vista previa no compatible con este códec; el recorte con FFmpeg sigue disponible."
                isPlaying = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            trimJob?.cancel()
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.release() }
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, startMs, endMs) {
        while (isPlaying) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            currentPositionMs = pos
            if (endMs > startMs && (pos >= endMs || pos < startMs - 250L)) {
                exoPlayer.seekTo(startMs)
                currentPositionMs = startMs
            }
            delay(100L)
        }
    }

    fun togglePreviewPlayback() {
        if (previewError != null) return
        if (isPlaying) {
            exoPlayer.playWhenReady = false
        } else {
            coordinationBus.onScreencastStarted()
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.playbackState == Player.STATE_ENDED || pos < startMs || pos >= endMs) {
                exoPlayer.seekTo(startMs)
                currentPositionMs = startMs
            }
            exoPlayer.playWhenReady = true
        }
    }

    fun updateRange(newStartMs: Long, newEndMs: Long, seekToStart: Boolean) {
        userAdjustedRange = true
        val maxDur = totalDurationMs.coerceAtLeast(minSpanMs)
        val clampedEnd = newEndMs.coerceIn(minSpanMs, maxDur)
        val clampedStart = newStartMs.coerceIn(0L, (clampedEnd - minSpanMs).coerceAtLeast(0L))
        startMs = clampedStart
        endMs = clampedEnd.coerceAtLeast((clampedStart + minSpanMs).coerceAtMost(maxDur))

        if (previewError == null) {
            val targetSeek = if (seekToStart) {
                startMs
            } else {
                (endMs - 1_000L).coerceAtLeast(startMs)
            }
            exoPlayer.seekTo(targetSeek)
            currentPositionMs = targetSeek
        }
    }

    val isTrimming = uiState is MediaTrimmerUiState.Trimming

    ModalBottomSheet(
        onDismissRequest = {
            trimJob?.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = PlexohColors.Background,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(10.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .background(PlexohColors.BorderSubtle, CircleShape)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(PlexohColors.ElectricCyanContainer, PlexohColors.SurfaceElevated)
                                )
                            )
                            .border(1.dp, PlexohColors.ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCut,
                            contentDescription = null,
                            tint = PlexohColors.ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAudioSource) "Recortar audio" else "Recortar video",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = PlexohColors.TextPrimary
                        )
                        Text(
                            text = "${item.title} · ${item.resolutionOrCodec}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PlexohColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = {
                        trimJob?.cancel()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("trimmer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cerrar editor de recorte",
                        tint = PlexohColors.TextSecondary
                    )
                }
            }

            // Compact Preview (Video or Audio)
            if (!isAudioSource) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 210.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PlexohColors.SurfaceCard)
                        .border(1.dp, PlexohColors.BorderSubtle, RoundedCornerShape(14.dp))
                        .clickable(enabled = previewError == null, onClick = ::togglePreviewPlayback)
                        .testTag("trimmer_video_preview"),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewError == null) {
                        key(exoPlayer) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        useController = false
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        player = exoPlayer
                                    }
                                },
                                update = { view ->
                                    if (view.player !== exoPlayer) {
                                        view.player = exoPlayer
                                    }
                                },
                                onRelease = { view ->
                                    view.player = null
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = PlexohColors.Background.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, PlexohColors.ElectricCyan.copy(alpha = 0.7f)),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pausar vista previa" else "Reproducir vista previa",
                                    tint = PlexohColors.ElectricCyan,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = PlexohColors.Background.copy(alpha = 0.78f),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "Bucle · ${formatTrimTime(currentPositionMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PlexohColors.ElectricCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(PlexohColors.SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!item.thumbnailPath.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.thumbnailPath,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.55f))
                                )
                            }
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = PlexohColors.ElectricCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = previewError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PlexohColors.TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlexohColors.SurfaceCard,
                    border = BorderStroke(1.dp, PlexohColors.BorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trimmer_audio_preview")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PlexohColors.SurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!item.thumbnailPath.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.thumbnailPath,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AudioFile,
                                    contentDescription = null,
                                    tint = PlexohColors.ElectricCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = PlexohColors.ElectricCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isPlaying) "Reproduciendo bucle" else "Vista previa de audio",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PlexohColors.TextPrimary
                                )
                            }
                            Text(
                                text = previewError ?: "Posición: ${formatTrimTime(currentPositionMs)} / ${formatTrimTime(totalDurationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PlexohColors.ElectricCyan
                            )
                        }
                        IconButton(
                            onClick = ::togglePreviewPlayback,
                            enabled = previewError == null,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(PlexohColors.ElectricCyanContainer)
                                .testTag("trimmer_audio_preview_play_btn")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pausar vista previa" else "Reproducir vista previa",
                                tint = PlexohColors.ElectricCyan
                            )
                        }
                    }
                }
            }

            // Range Selector + Time Indicators + Fine Stepper
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PlexohColors.SurfaceCard,
                border = BorderStroke(1.dp, PlexohColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val safeDuration = totalDurationMs.coerceAtLeast(1L).toFloat()
                    val sliderRange = (startMs / safeDuration).coerceIn(0f, 1f)..(endMs / safeDuration).coerceIn(0f, 1f)

                    RangeSlider(
                        value = sliderRange,
                        onValueChange = { newRange ->
                            val candidateStart = (newRange.start * safeDuration).toLong()
                            val candidateEnd = (newRange.endInclusive * safeDuration).toLong()
                            val movedStart = kotlin.math.abs(candidateStart - startMs) >= kotlin.math.abs(candidateEnd - endMs)
                            updateRange(candidateStart, candidateEnd, seekToStart = movedStart)
                        },
                        enabled = !isTrimming && totalDurationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = PlexohColors.ElectricCyan,
                            activeTrackColor = PlexohColors.ElectricCyan,
                            inactiveTrackColor = PlexohColors.SurfaceElevated
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trimmer_range_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TrimMetricBadge(label = "Inicio", value = formatTrimTime(startMs), highlight = false)
                        TrimMetricBadge(
                            label = "Duración",
                            value = formatTrimTime((endMs - startMs).coerceAtLeast(0L)),
                            highlight = true
                        )
                        TrimMetricBadge(label = "Fin", value = formatTrimTime(endMs), highlight = false)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Ajuste Inicio",
                                style = MaterialTheme.typography.labelSmall,
                                color = PlexohColors.TextSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PrecisionStepButton(
                                    label = "-0.5s",
                                    enabled = !isTrimming && startMs > 0L,
                                    onClick = { updateRange(startMs - STEP_ADJUST_MS, endMs, seekToStart = true) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("trimmer_start_minus_btn")
                                )
                                PrecisionStepButton(
                                    label = "+0.5s",
                                    enabled = !isTrimming && startMs + minSpanMs < endMs,
                                    onClick = { updateRange(startMs + STEP_ADJUST_MS, endMs, seekToStart = true) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("trimmer_start_plus_btn")
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Ajuste Fin",
                                style = MaterialTheme.typography.labelSmall,
                                color = PlexohColors.TextSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PrecisionStepButton(
                                    label = "-0.5s",
                                    enabled = !isTrimming && endMs - minSpanMs > startMs,
                                    onClick = { updateRange(startMs, endMs - STEP_ADJUST_MS, seekToStart = false) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("trimmer_end_minus_btn")
                                )
                                PrecisionStepButton(
                                    label = "+0.5s",
                                    enabled = !isTrimming && endMs < totalDurationMs,
                                    onClick = { updateRange(startMs, endMs + STEP_ADJUST_MS, seekToStart = false) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("trimmer_end_plus_btn")
                                )
                            }
                        }
                    }
                }
            }

            // Output Options Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PlexohColors.SurfaceCard,
                border = BorderStroke(1.dp, PlexohColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = outputName,
                        onValueChange = { outputName = it },
                        enabled = !isTrimming,
                        singleLine = true,
                        label = { Text("Nombre del archivo de salida") },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PlexohColors.ElectricCyan,
                            unfocusedBorderColor = PlexohColors.BorderSubtle,
                            focusedLabelColor = PlexohColors.ElectricCyan,
                            unfocusedLabelColor = PlexohColors.TextSecondary,
                            focusedTextColor = PlexohColors.TextPrimary,
                            unfocusedTextColor = PlexohColors.TextPrimary,
                            cursorColor = PlexohColors.ElectricCyan
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trimmer_output_name_input")
                    )

                    if (!isAudioSource) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            ) {
                                Text(
                                    text = "Extraer solo como audio",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PlexohColors.TextPrimary
                                )
                                Text(
                                    text = "Extrae la pista de audio en formato nativo con FFmpeg (-vn -c:a copy) y la guarda en Música",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PlexohColors.TextSecondary
                                )
                            }
                            Switch(
                                checked = extractAudioOnly,
                                onCheckedChange = { extractAudioOnly = it },
                                enabled = !isTrimming,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PlexohColors.OnCyan,
                                    checkedTrackColor = PlexohColors.ElectricCyan,
                                    uncheckedThumbColor = PlexohColors.TextSecondary,
                                    uncheckedTrackColor = PlexohColors.SurfaceElevated
                                ),
                                modifier = Modifier.testTag("trimmer_extract_audio_switch")
                            )
                        }
                    }

                    Text(
                        text = "Destino del guardado:",
                        style = MaterialTheme.typography.labelMedium,
                        color = PlexohColors.TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !replaceOriginal,
                            onClick = { if (!isTrimming) replaceOriginal = false },
                            enabled = !isTrimming,
                            label = { Text("Guardar como copia nueva", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PlexohColors.ElectricCyanContainer,
                                selectedLabelColor = PlexohColors.ElectricCyan,
                                containerColor = PlexohColors.SurfaceElevated,
                                labelColor = PlexohColors.TextSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("trimmer_mode_new_copy")
                        )
                        FilterChip(
                            selected = replaceOriginal,
                            onClick = { if (!isTrimming) replaceOriginal = true },
                            enabled = !isTrimming,
                            label = { Text("Reemplazar archivo original", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PlexohColors.ElectricCyanContainer,
                                selectedLabelColor = PlexohColors.ElectricCyan,
                                containerColor = PlexohColors.SurfaceElevated,
                                labelColor = PlexohColors.TextSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("trimmer_mode_replace")
                        )
                    }
                    if (replaceOriginal) {
                        Text(
                            text = "El archivo original será reemplazado y su duración, peso y miniatura se actualizarán en la Biblioteca.",
                            style = MaterialTheme.typography.labelSmall,
                            color = PlexohColors.Warning
                        )
                    }
                }
            }

            // Progress & Error States
            val trimmingState = uiState as? MediaTrimmerUiState.Trimming
            AnimatedVisibility(visible = trimmingState != null) {
                trimmingState?.let { state ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PlexohColors.SurfaceElevated,
                        border = BorderStroke(1.dp, PlexohColors.ElectricCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.activeEngineLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PlexohColors.ElectricCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${(state.progress * 100f).toInt().coerceIn(0, 100)}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PlexohColors.TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { state.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = PlexohColors.ElectricCyan,
                                trackColor = PlexohColors.SurfaceCard
                            )
                        }
                    }
                }
            }

            val errorState = uiState as? MediaTrimmerUiState.Error
            AnimatedVisibility(visible = errorState != null) {
                errorState?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PlexohColors.Error.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, PlexohColors.Error.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = PlexohColors.Error,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Bottom Action Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (isTrimming) {
                            trimJob?.cancel()
                            trimJob = null
                            uiState = MediaTrimmerUiState.Idle
                        } else {
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("trimmer_cancel_button")
                ) {
                    Text(if (isTrimming) "Cancelar recorte" else "Cerrar")
                }

                Button(
                    onClick = {
                        if (isTrimming) return@Button
                        exoPlayer.playWhenReady = false
                        val sanitizedTitle = outputName.trim().ifBlank { "${item.title}_recorte" }
                        val request = TrimMediaRequest(
                            sourceItem = item,
                            startMs = startMs,
                            endMs = endMs,
                            outputName = sanitizedTitle,
                            extractAudioOnly = extractAudioOnly && !isAudioSource,
                            replaceOriginal = replaceOriginal
                        )
                        uiState = MediaTrimmerUiState.Trimming(0.02f, "Iniciando motor...")
                        trimJob = scope.launch {
                            try {
                                val result = trimmerEngine.trimMedia(request) { progress, engineLabel ->
                                    uiState = MediaTrimmerUiState.Trimming(progress, engineLabel)
                                }
                                result.onSuccess { trimResult ->
                                    uiState = MediaTrimmerUiState.Success(trimResult)
                                    onTrimSuccess(trimResult)
                                }.onFailure { err ->
                                    uiState = MediaTrimmerUiState.Error(
                                        err.message?.takeIf { it.isNotBlank() }
                                            ?: "No se pudo completar el recorte."
                                    )
                                }
                            } catch (_: CancellationException) {
                                uiState = MediaTrimmerUiState.Idle
                            } finally {
                                trimJob = null
                            }
                        }
                    },
                    enabled = !isTrimming && outputName.isNotBlank() && endMs > startMs,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PlexohColors.ElectricCyan,
                        contentColor = PlexohColors.OnCyan
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("trimmer_execute_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCut,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (extractAudioOnly && !isAudioSource) "Extraer audio" else "Recortar",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TrimMetricBadge(
    label: String,
    value: String,
    highlight: Boolean
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = PlexohColors.TextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (highlight) PlexohColors.ElectricCyan else PlexohColors.TextPrimary
        )
    }
}

@Composable
private fun PrecisionStepButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (enabled) PlexohColors.ElectricCyan.copy(alpha = 0.45f) else PlexohColors.BorderSubtle
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) PlexohColors.ElectricCyan else PlexohColors.TextSecondary
        )
    }
}

private fun resolveLocalMediaUri(rawPath: String): Uri {
    val trimmed = rawPath.trim()
    return if (trimmed.startsWith("content://", ignoreCase = true) ||
        trimmed.startsWith("file://", ignoreCase = true)
    ) {
        Uri.parse(trimmed)
    } else {
        Uri.fromFile(File(trimmed))
    }
}

private fun probeDurationMillis(context: android.content.Context, rawPath: String): Long {
    val trimmed = rawPath.trim()
    if (trimmed.isBlank()) return 0L
    val retriever = MediaMetadataRetriever()
    return try {
        if (trimmed.startsWith("content://", ignoreCase = true)) {
            retriever.setDataSource(context, Uri.parse(trimmed))
        } else {
            retriever.setDataSource(trimmed.removePrefix("file://"))
        }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?.coerceAtLeast(0L)
            ?: 0L
    } catch (_: Exception) {
        0L
    } finally {
        runCatching { retriever.release() }
    }
}

private fun formatTrimTime(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalTenths = safe / 100L
    val tenths = totalTenths % 10L
    val totalSeconds = safe / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }
}
