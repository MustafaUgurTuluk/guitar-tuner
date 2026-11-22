package com.example.tuna.ui.tuner

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tuna.R
import com.example.tuna.audio.AudioErrorReason
import com.example.tuna.audio.MicrophonePitchSource
import com.example.tuna.tuner.GuitarString
import com.example.tuna.tuner.TuningMode
import com.example.tuna.tuner.TuningStatus
import com.example.tuna.ui.theme.StudioBackground
import com.example.tuna.ui.theme.StudioOutline
import com.example.tuna.ui.theme.StudioSurface
import com.example.tuna.ui.theme.StudioSurfaceElevated
import com.example.tuna.ui.theme.TunaTheme
import com.example.tuna.ui.theme.TunerAmber
import com.example.tuna.ui.theme.TunerCoral
import com.example.tuna.ui.theme.TunerEmerald
import com.example.tuna.ui.theme.TunerTextPrimary
import com.example.tuna.ui.theme.TunerTextSecondary

@Composable
fun TunerRoute(
    modifier: Modifier = Modifier,
    viewModel: TunerViewModel = viewModel { TunerViewModel(MicrophonePitchSource()) },
) {
    val context = LocalContext.current
    val hapticFeedback = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var hasRequestedPermission by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasRequestedPermission = true
        viewModel.onPermissionResult(granted)
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionResult(granted)
        if (!granted && !hasRequestedPermission) {
            hasRequestedPermission = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted != uiState.hasMicPermission) {
            viewModel.onPermissionResult(granted)
        }
        viewModel.onLifecycleStart()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onLifecycleStop()
    }

    DisposableEffect(uiState.isListening) {
        val window = context.findActivity()?.window
        if (uiState.isListening) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(uiState.inTuneCelebrationCounter) {
        if (uiState.inTuneCelebrationCounter > 0) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    TunerScreen(
        uiState = uiState,
        onToggleListening = viewModel::toggleListening,
        onModeSelected = viewModel::setMode,
        onStringTapped = viewModel::onStringTapped,
        onResetTunedStrings = viewModel::resetTunedStrings,
        onRequestPermission = {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        },
        onOpenSettings = {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        },
        onRetryAudio = viewModel::retryAudio,
        modifier = modifier,
    )
}

@Composable
fun TunerScreen(
    uiState: TunerUiState,
    onToggleListening: () -> Unit,
    onModeSelected: (TuningMode) -> Unit,
    onStringTapped: (GuitarString) -> Unit,
    onResetTunedStrings: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetryAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = StudioBackground,
        topBar = {
            TunaTopBar(
                uiState = uiState,
                onModeSelected = onModeSelected,
                onToggleListening = onToggleListening,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (!uiState.hasMicPermission) {
                PermissionOnboardingCard(
                    onRequestPermission = onRequestPermission,
                    onOpenSettings = onOpenSettings,
                )
            } else {
                uiState.audioError?.let { errorReason ->
                    AudioErrorCard(
                        reason = errorReason,
                        onRetry = onRetryAudio,
                    )
                }

                TunerGauge(
                    activeString = uiState.activeString,
                    tuningUnits = uiState.tuningUnits,
                    displayUnits = uiState.displayUnits,
                    status = uiState.status,
                    isListening = uiState.isListening,
                    signalLevel = uiState.signalLevel,
                )

                GuitarHeadstock(
                    mode = uiState.mode,
                    selectedString = uiState.selectedString,
                    activeString = uiState.activeString,
                    status = uiState.status,
                    tunedStrings = uiState.tunedStrings,
                    onStringTapped = onStringTapped,
                    onResetTunedStrings = onResetTunedStrings,
                )
            }
        }
    }
}

@Composable
private fun TunaTopBar(
    uiState: TunerUiState,
    onModeSelected: (TuningMode) -> Unit,
    onToggleListening: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            color = TunerTextPrimary,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ModeTogglePill(
                selectedMode = uiState.mode,
                onModeSelected = onModeSelected,
            )

            val micDescription = if (uiState.isListening) {
                stringResource(R.string.cd_mic_toggle_pause)
            } else {
                stringResource(R.string.cd_mic_toggle_listen)
            }
            val micBg = if (uiState.isListening) {
                TunerEmerald.copy(alpha = 0.18f)
            } else {
                StudioSurfaceElevated
            }
            val micTint = when {
                !uiState.hasMicPermission -> TunerTextSecondary.copy(alpha = 0.4f)
                uiState.isListening -> TunerEmerald
                else -> TunerTextSecondary
            }

            Surface(
                onClick = onToggleListening,
                enabled = uiState.hasMicPermission,
                modifier = Modifier
                    .size(42.dp)
                    .testTag("mic_toggle_button")
                    .semantics { contentDescription = micDescription },
                shape = CircleShape,
                color = micBg,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (uiState.isListening) TunerEmerald.copy(alpha = 0.6f) else StudioOutline,
                ),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(
                            if (uiState.isListening) R.drawable.ic_mic else R.drawable.ic_mic_off,
                        ),
                        contentDescription = null,
                        tint = micTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    selectedMode: TuningMode,
    onModeSelected: (TuningMode) -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModeSegment(
                label = stringResource(R.string.mode_auto),
                selected = selectedMode == TuningMode.AUTO,
                onClick = { onModeSelected(TuningMode.AUTO) },
            )
            ModeSegment(
                label = stringResource(R.string.mode_manual),
                selected = selectedMode == TuningMode.MANUAL,
                onClick = { onModeSelected(TuningMode.MANUAL) },
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) StudioSurfaceElevated else StudioSurface,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) TunerAmber else TunerTextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun PermissionOnboardingCard(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        shape = RoundedCornerShape(24.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(TunerAmber.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mic),
                    contentDescription = null,
                    tint = TunerAmber,
                    modifier = Modifier.size(30.dp),
                )
            }

            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.titleMedium,
                color = TunerTextPrimary,
                textAlign = TextAlign.Center,
            )

            Text(
                text = stringResource(R.string.permission_description),
                style = MaterialTheme.typography.bodyMedium,
                color = TunerTextSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TunerAmber,
                    contentColor = StudioBackground,
                ),
            ) {
                Text(
                    text = stringResource(R.string.permission_grant_button),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioOutline),
            ) {
                Text(
                    text = stringResource(R.string.permission_settings_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = TunerTextPrimary,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AudioErrorCard(
    reason: AudioErrorReason,
    onRetry: () -> Unit,
) {
    val message = when (reason) {
        AudioErrorReason.PERMISSION_DENIED -> stringResource(R.string.error_audio_permission)
        AudioErrorReason.INIT_FAILED -> stringResource(R.string.error_audio_init)
        AudioErrorReason.READ_FAILED -> stringResource(R.string.error_audio_read)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = TunerCoral.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, TunerCoral.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TunerCoral,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onRetry) {
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.labelLarge,
                    color = TunerTextPrimary,
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun TunerScreenInTunePreview() {
    TunaTheme {
        TunerScreen(
            uiState = TunerUiState(
                hasMicPermission = true,
                isListening = true,
                mode = TuningMode.AUTO,
                activeString = GuitarString.A,
                detectedFrequencyHz = 110.1,
                centsOffset = 1.5,
                tuningUnits = 0.15,
                displayUnits = 0,
                status = TuningStatus.IN_TUNE,
                signalLevel = 0.65f,
                tunedStrings = setOf(GuitarString.LOW_E, GuitarString.A),
            ),
            onToggleListening = {},
            onModeSelected = {},
            onStringTapped = {},
            onResetTunedStrings = {},
            onRequestPermission = {},
            onOpenSettings = {},
            onRetryAudio = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun TunerScreenFlatPreview() {
    TunaTheme {
        TunerScreen(
            uiState = TunerUiState(
                hasMicPermission = true,
                isListening = true,
                mode = TuningMode.MANUAL,
                selectedString = GuitarString.G,
                activeString = GuitarString.G,
                detectedFrequencyHz = 193.7,
                centsOffset = -20.0,
                tuningUnits = -2.0,
                displayUnits = -2,
                status = TuningStatus.FLAT,
                signalLevel = 0.48f,
                tunedStrings = setOf(GuitarString.LOW_E),
            ),
            onToggleListening = {},
            onModeSelected = {},
            onStringTapped = {},
            onResetTunedStrings = {},
            onRequestPermission = {},
            onOpenSettings = {},
            onRetryAudio = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun TunerScreenPermissionPreview() {
    TunaTheme {
        TunerScreen(
            uiState = TunerUiState(hasMicPermission = false),
            onToggleListening = {},
            onModeSelected = {},
            onStringTapped = {},
            onResetTunedStrings = {},
            onRequestPermission = {},
            onOpenSettings = {},
            onRetryAudio = {},
        )
    }
}
