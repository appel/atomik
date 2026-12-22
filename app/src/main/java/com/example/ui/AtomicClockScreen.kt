package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.audio.ClockTickSynthesizer
import com.example.data.ClockFaceStyle
import com.example.data.ClockSettings
import com.example.ntp.NtpServerOption
import com.example.ntp.NtpSyncResult
import com.example.ui.theme.RobotoMonoFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.min
import kotlin.math.roundToLong

@Composable
fun AtomicClockScreen(
    uiState: AtomicClockUiState,
    onSyncNow: () -> Unit,
    onSelectClockFaceStyle: (ClockFaceStyle) -> Unit,
    onToggle24Hour: (Boolean) -> Unit,
    onToggleMilliseconds: (Boolean) -> Unit,
    onToggleUtc: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleTickSound: (Boolean) -> Unit,
    onSelectServer: (NtpServerOption) -> Unit
) {
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }

    val syncState = uiState.syncState
    val activeResult = syncState.activeResult
    val settings = uiState.settings

    val backgroundColor = MaterialTheme.colorScheme.background
    val accentGlowColor = when (syncState) {
        is SyncState.Synced -> MaterialTheme.colorScheme.secondary
        is SyncState.Syncing -> MaterialTheme.colorScheme.primary
        is SyncState.Error -> if (activeResult != null) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.error
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(color = backgroundColor)
                val radius = maxOf(size.width, size.height) * 0.72f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentGlowColor.copy(alpha = 0.085f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.44f),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(size.width * 0.5f, size.height * 0.44f)
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            TopChronometerBar(
                syncState = syncState,
                clockFaceStyle = settings.clockFaceStyle,
                tickSoundEnabled = settings.tickSoundEnabled,
                onMuteTickSound = { onToggleTickSound(false) },
                onToggleClockFaceStyle = {
                    val nextStyle = when (settings.clockFaceStyle) {
                        ClockFaceStyle.DIGITAL -> ClockFaceStyle.ANALOG_SWISS
                        ClockFaceStyle.ANALOG_SWISS -> ClockFaceStyle.DIGITAL
                    }
                    onSelectClockFaceStyle(nextStyle)
                },
                onSyncNow = onSyncNow,
                onOpenSettings = { showSettingsSheet = true }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                LiveAtomicClockFace(
                    activeResult = activeResult,
                    settings = settings
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimatedVisibility(
                    visible = syncState is SyncState.Error,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(180))
                ) {
                    ErrorStatusBanner(
                        onRetry = onSyncNow
                    )
                }

                PrecisionTelemetryStrip(
                    syncResult = activeResult,
                    onClick = { showSettingsSheet = true }
                )
            }
        }
    }

    if (showSettingsSheet) {
        ClockSettingsSheet(
            settings = settings,
            syncResult = activeResult,
            isSyncing = syncState is SyncState.Syncing,
            onDismiss = { showSettingsSheet = false },
            onSelectClockFaceStyle = onSelectClockFaceStyle,
            onToggle24Hour = onToggle24Hour,
            onToggleMilliseconds = onToggleMilliseconds,
            onToggleUtc = onToggleUtc,
            onToggleKeepScreenOn = onToggleKeepScreenOn,
            onToggleTickSound = onToggleTickSound,
            onSelectServer = onSelectServer,
            onResyncNow = onSyncNow
        )
    }
}

@Composable
private fun TopChronometerBar(
    syncState: SyncState,
    clockFaceStyle: ClockFaceStyle,
    tickSoundEnabled: Boolean,
    onMuteTickSound: () -> Unit,
    onToggleClockFaceStyle: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isSyncing = syncState is SyncState.Syncing
    val activeResult = syncState.activeResult

    val dotColor = when (syncState) {
        is SyncState.Synced -> MaterialTheme.colorScheme.secondary
        is SyncState.Syncing -> MaterialTheme.colorScheme.primary
        is SyncState.Error -> if (activeResult != null) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.error
        }
    }

    val statusText = when (syncState) {
        is SyncState.Synced -> "${stringResource(R.string.status_synced)} · S${syncState.result.stratum}"
        is SyncState.Syncing -> stringResource(R.string.status_syncing)
        is SyncState.Error -> if (activeResult != null) {
            "${stringResource(R.string.status_synced)} · S${activeResult.stratum}"
        } else {
            stringResource(R.string.status_offline)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "status_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isSyncing) 450 else 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    val spinDegrees by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sync_spin"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.testTag("sync_status_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Canvas(modifier = Modifier.size(8.dp)) {
                    drawCircle(
                        color = dotColor.copy(alpha = pulseAlpha),
                        radius = size.minDimension / 2f
                    )
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tickSoundEnabled) {
                IconButton(
                    onClick = onMuteTickSound,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mute_tick_sound_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VolumeUp,
                        contentDescription = stringResource(R.string.action_mute_tick_sound),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(
                onClick = onToggleClockFaceStyle,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_clock_face_button")
            ) {
                Icon(
                    imageVector = when (clockFaceStyle) {
                        ClockFaceStyle.DIGITAL -> Icons.Outlined.Schedule
                        ClockFaceStyle.ANALOG_SWISS -> Icons.Outlined.Pin
                    },
                    contentDescription = when (clockFaceStyle) {
                        ClockFaceStyle.DIGITAL -> stringResource(R.string.action_switch_to_analog)
                        ClockFaceStyle.ANALOG_SWISS -> stringResource(R.string.action_switch_to_digital)
                    },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onSyncNow,
                enabled = !isSyncing,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sync_now_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.action_sync_now),
                    tint = if (isSyncing) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.rotate(if (isSyncing) spinDegrees else 0f)
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = stringResource(R.string.action_open_settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LiveAtomicClockFace(
    activeResult: NtpSyncResult?,
    settings: ClockSettings
) {
    val formatter = remember { ClockTimeFormatter() }
    var currentEpochMs by remember {
        mutableLongStateOf(
            activeResult?.currentAtomicTimeMs()?.roundToLong() ?: System.currentTimeMillis()
        )
    }

    val needsHighFrameRate =
        settings.clockFaceStyle == ClockFaceStyle.ANALOG_SWISS || settings.showMilliseconds

    // Frame-accurate monotonic ticker: runs at VSYNC for smooth analog sweeping or milliseconds,
    // or aligns precisely to each whole-second boundary in digital seconds-only mode.
    LaunchedEffect(activeResult, needsHighFrameRate) {
        if (needsHighFrameRate) {
            while (isActive) {
                withFrameNanos {
                    currentEpochMs = activeResult?.currentAtomicTimeMs()?.roundToLong()
                        ?: System.currentTimeMillis()
                }
            }
        } else {
            while (isActive) {
                val nowMs = activeResult?.currentAtomicTimeMs()?.roundToLong()
                    ?: System.currentTimeMillis()
                currentEpochMs = nowMs
                val msUntilNextSecond = (1000L - (nowMs % 1000L)).coerceIn(16L, 1000L)
                delay(msUntilNextSecond)
            }
        }
    }

    val snapshot = formatter.format(
        epochMs = currentEpochMs,
        use24Hour = settings.use24HourFormat
    )

    // Lifecycle-aware minimal tick-tock acoustic cues synchronized to NTP whole seconds.
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val synthesizer = remember(settings.tickSoundEnabled) {
        if (settings.tickSoundEnabled) ClockTickSynthesizer() else null
    }
    DisposableEffect(synthesizer) {
        onDispose { synthesizer?.release() }
    }

    var lastPlayedEpochSecond by remember(settings.tickSoundEnabled, isResumed) {
        mutableLongStateOf(-1L)
    }
    val currentEpochSecond = currentEpochMs / 1000L
    LaunchedEffect(currentEpochSecond, settings.tickSoundEnabled, isResumed) {
        if (!settings.tickSoundEnabled || !isResumed || synthesizer == null) return@LaunchedEffect
        if (lastPlayedEpochSecond == -1L) {
            // Skip immediate mid-second burst on initial toggle; start cleanly on next rollover.
            lastPlayedEpochSecond = currentEpochSecond
        } else if (currentEpochSecond > lastPlayedEpochSecond) {
            lastPlayedEpochSecond = currentEpochSecond
            synthesizer.playForSecond(snapshot.secondOfMinute)
        }
    }

    AnimatedContent(
        targetState = settings.clockFaceStyle,
        transitionSpec = {
            fadeIn(tween(240)) togetherWith fadeOut(tween(180))
        },
        label = "clock_face_transition"
    ) { faceStyle ->
        when (faceStyle) {
            ClockFaceStyle.DIGITAL -> DigitalAtomicClockFace(
                snapshot = snapshot,
                settings = settings
            )

            ClockFaceStyle.ANALOG_SWISS -> SwissAnalogClockFace(
                snapshot = snapshot,
                settings = settings
            )
        }
    }
}

@Composable
private fun SwissAnalogClockFace(
    snapshot: FormattedClockSnapshot,
    settings: ClockSettings
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val isLandscapeCompact = maxHeight < 300.dp && maxWidth > 420.dp

        if (isLandscapeCompact) {
            val dialSize = min(maxHeight.value - 8f, maxWidth.value * 0.44f).coerceIn(140f, 260f).dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SwissAnalogClock(
                    snapshot = snapshot,
                    modifier = Modifier.size(dialSize)
                )
                ClockMetadataBlock(
                    snapshot = snapshot,
                    showUtcReference = settings.showUtcReference,
                    horizontalAlignment = Alignment.Start
                )
            }
        } else {
            val verticalAllowance = if (settings.showUtcReference) 130f else 92f
            val dialSize = min(maxWidth.value - 16f, maxHeight.value - verticalAllowance)
                .coerceIn(176f, 348f)
                .dp

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                SwissAnalogClock(
                    snapshot = snapshot,
                    modifier = Modifier.size(dialSize)
                )
                ClockMetadataBlock(
                    snapshot = snapshot,
                    showUtcReference = settings.showUtcReference,
                    horizontalAlignment = Alignment.CenterHorizontally
                )
            }
        }
    }
}

@Composable
private fun DigitalAtomicClockFace(
    snapshot: FormattedClockSnapshot,
    settings: ClockSettings
) {

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val availableWidthDp = maxWidth.value
        val availableHeightDp = maxHeight.value
        val isCompactHeight = availableHeightDp < 260f

        // Compute responsive font size so 8 tabular characters ("HH:MM:SS") fit generously
        // across compact phones, landscape viewports, and wide tablet screens.
        val widthBoundSp = (availableWidthDp / 5.45f)
        val heightBoundSp = if (isCompactHeight) availableHeightDp * 0.42f else 116f
        val mainDigitSp = min(widthBoundSp, heightBoundSp).coerceIn(44f, 112f)
        val milliDigitSp = (mainDigitSp * 0.34f).coerceIn(18f, 36f)
        val amPmSp = (mainDigitSp * 0.24f).coerceIn(13f, 24f)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("digital_clock_face"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 12.dp else 20.dp)
        ) {
            // Primary Digital Time Readout
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = snapshot.hours,
                        fontFamily = RobotoMonoFamily,
                        fontSize = mainDigitSp.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = (-2).sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = mainDigitSp.sp,
                            lineHeight = (mainDigitSp * 1.06f).sp,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    ClockColon(fontSizeSp = mainDigitSp)
                    Text(
                        text = snapshot.minutes,
                        fontFamily = RobotoMonoFamily,
                        fontSize = mainDigitSp.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = (-2).sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = mainDigitSp.sp,
                            lineHeight = (mainDigitSp * 1.06f).sp,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    ClockColon(fontSizeSp = mainDigitSp)
                    Text(
                        text = snapshot.seconds,
                        fontFamily = RobotoMonoFamily,
                        fontSize = mainDigitSp.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = (-2).sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = mainDigitSp.sp,
                            lineHeight = (mainDigitSp * 1.06f).sp,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }

                if (settings.showMilliseconds || snapshot.amPm != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (settings.showMilliseconds) {
                            Text(
                                text = ".${snapshot.millis}",
                                fontFamily = RobotoMonoFamily,
                                fontSize = milliDigitSp.sp,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.testTag("milliseconds_readout"),
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontSize = milliDigitSp.sp,
                                    lineHeight = (milliDigitSp * 1.15f).sp,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        if (snapshot.amPm != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = snapshot.amPm,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = amPmSp.sp,
                                        lineHeight = (amPmSp * 1.2f).sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Minimal 60-second precision horizon calibration track
            SecondCalibrationBar(
                secondProgress = snapshot.secondProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .height(18.dp)
            )

            // Date, Timezone & Optional UTC Reference
            ClockMetadataBlock(
                snapshot = snapshot,
                showUtcReference = settings.showUtcReference,
                horizontalAlignment = Alignment.CenterHorizontally
            )
        }
    }
}

@Composable
private fun ClockMetadataBlock(
    snapshot: FormattedClockSnapshot,
    showUtcReference: Boolean,
    horizontalAlignment: Alignment.Horizontal
) {
    val textAlign = if (horizontalAlignment == Alignment.Start) {
        TextAlign.Start
    } else {
        TextAlign.Center
    }
    Column(
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = snapshot.dateLabel,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
            textAlign = textAlign,
            modifier = Modifier.testTag("date_readout")
        )
        Text(
            text = snapshot.timezoneLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign
        )
        if (showUtcReference) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.label_utc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = snapshot.utcTimeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("utc_readout")
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockColon(fontSizeSp: Float) {
    Text(
        text = ":",
        fontFamily = RobotoMonoFamily,
        fontSize = fontSizeSp.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        maxLines = 1,
        softWrap = false,
        style = MaterialTheme.typography.displayLarge.copy(
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.06f).sp,
            fontFeatureSettings = "tnum"
        )
    )
}

@Composable
private fun SecondCalibrationBar(
    secondProgress: Float,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val tickColor = MaterialTheme.colorScheme.outline
    val activeColor = MaterialTheme.colorScheme.primary
    val majorTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barHeight = 3.dp.toPx()
        val barY = h - barHeight

        // 60 precision hairline graduations (every 5th second taller)
        val tickCount = 60
        for (i in 0..tickCount) {
            val fraction = i / tickCount.toFloat()
            val x = w * fraction
            val isMajor = i % 5 == 0
            val tickHeight = if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
            val isPassed = fraction <= secondProgress
            drawLine(
                color = when {
                    isPassed -> activeColor.copy(alpha = if (isMajor) 0.9f else 0.45f)
                    isMajor -> majorTickColor
                    else -> tickColor
                },
                start = Offset(x, barY - 3.dp.toPx() - tickHeight),
                end = Offset(x, barY - 3.dp.toPx()),
                strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
            )
        }

        // Background track
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, barY),
            size = Size(w, barHeight),
            cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
        )

        // Active sweep fill
        val fillWidth = (w * secondProgress.coerceIn(0f, 1f)).coerceAtLeast(barHeight)
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(0f, barY),
            size = Size(fillWidth, barHeight),
            cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
        )
    }
}

@Composable
private fun ErrorStatusBanner(onRetry: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .clickable(onClick = onRetry)
            .testTag("sync_error_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.error_sync_failed_prefix),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.action_resync_now).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun PrecisionTelemetryStrip(
    syncResult: NtpSyncResult?,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .clickable(onClick = onClick)
            .testTag("telemetry_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TelemetryMetric(
                label = stringResource(R.string.label_offset),
                value = syncResult?.let { formatSignedMillis(it.clockOffsetMs) } ?: "—",
                valueColor = if (syncResult != null) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f)
            )
            TelemetryDivider()
            TelemetryMetric(
                label = stringResource(R.string.label_rtt),
                value = syncResult?.let { formatUnsignedMillis(it.roundTripDelayMs) } ?: "—",
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TelemetryDivider()
            TelemetryMetric(
                label = stringResource(R.string.label_server),
                value = syncResult?.serverHost ?: stringResource(R.string.label_uncalibrated),
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1.2f)
            )
        }
    }
}

@Composable
private fun TelemetryMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TelemetryDivider() {
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .drawBehind {
                drawRect(color = dividerColor)
            }
    )
}
