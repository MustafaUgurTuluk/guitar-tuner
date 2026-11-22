package com.example.tuna.ui.tuner

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tuna.R
import com.example.tuna.tuner.GuitarString
import com.example.tuna.tuner.TuningStatus
import com.example.tuna.ui.theme.StudioBackground
import com.example.tuna.ui.theme.StudioOutline
import com.example.tuna.ui.theme.StudioSurfaceElevated
import com.example.tuna.ui.theme.TunerAmber
import com.example.tuna.ui.theme.TunerCoral
import com.example.tuna.ui.theme.TunerEmerald
import com.example.tuna.ui.theme.TunerTextPrimary
import com.example.tuna.ui.theme.TunerTextSecondary
import kotlin.math.roundToInt

@Composable
fun TunerGauge(
    activeString: GuitarString,
    tuningUnits: Double,
    displayUnits: Int,
    status: TuningStatus,
    isListening: Boolean,
    signalLevel: Float,
    modifier: Modifier = Modifier,
) {
    val isActiveReading = isListening && status != TuningStatus.IDLE
    val targetStatusColor = if (isActiveReading) {
        statusColor(status = status)
    } else {
        TunerTextSecondary
    }
    val animatedStatusColorState = animateColorAsState(
        targetValue = targetStatusColor,
        animationSpec = tween(durationMillis = 160),
        label = "statusColor",
    )

    val clampedTargetUnits = if (isActiveReading) {
        tuningUnits.toFloat().coerceIn(-10f, 10f)
    } else {
        0f
    }

    val animatedUnitsState = animateFloatAsState(
        targetValue = clampedTargetUnits,
        animationSpec = spring(
            dampingRatio = 0.74f,
            stiffness = Spring.StiffnessLow,
        ),
        label = "meterUnits",
    )

    val animatedSignalLevelState = animateFloatAsState(
        targetValue = if (isListening) signalLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 100),
        label = "signalLevel",
    )

    val statusText = when {
        !isListening -> stringResource(R.string.status_paused)
        status == TuningStatus.IN_TUNE -> stringResource(R.string.status_in_tune)
        status == TuningStatus.FLAT || status == TuningStatus.VERY_FLAT ->
            stringResource(R.string.status_tighten)
        status == TuningStatus.SHARP || status == TuningStatus.VERY_SHARP ->
            stringResource(R.string.status_loosen)
        else -> ""
    }

    val unitDisplayText = when {
        !isActiveReading -> "0"
        displayUnits == 0 -> "0"
        displayUnits > 0 -> "+$displayUnits"
        else -> displayUnits.toString()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = activeString.displayLabel,
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 60.sp,
                lineHeight = 64.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = when {
                !isListening -> TunerTextSecondary
                status == TuningStatus.IN_TUNE -> TunerEmerald
                else -> TunerTextPrimary
            },
        )

        Box(
            modifier = Modifier.height(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (statusText.isNotEmpty()) {
                AnimatedStatusLabel(
                    text = statusText,
                    colorState = animatedStatusColorState,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val horizontalInset = 28.dp
        val indicatorSize = 48.dp

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp),
        ) {
            val maxWidthDp = maxWidth

            Canvas(modifier = Modifier.fillMaxSize()) {
                val insetPx = horizontalInset.toPx()
                val trackLeft = insetPx
                val trackRight = (size.width - insetPx).coerceAtLeast(trackLeft + 1f)
                val trackSpan = trackRight - trackLeft
                val centerX = trackLeft + trackSpan * 0.5f
                val trackY = size.height * 0.52f
                val currentProgress = ((animatedUnitsState.value + 10f) / 20f).coerceIn(0f, 1f)
                val accentColor = animatedStatusColorState.value

                val triTopY = 2.dp.toPx()
                val triHeight = 6.dp.toPx()
                val triHalfW = 5.dp.toPx()
                val trianglePath = Path().apply {
                    moveTo(centerX, triTopY + triHeight)
                    lineTo(centerX - triHalfW, triTopY)
                    lineTo(centerX + triHalfW, triTopY)
                    close()
                }
                drawPath(
                    path = trianglePath,
                    color = if (isActiveReading && status == TuningStatus.IN_TUNE) {
                        TunerEmerald
                    } else {
                        TunerEmerald.copy(alpha = 0.65f)
                    },
                )

                drawLine(
                    color = StudioOutline,
                    start = Offset(trackLeft, trackY),
                    end = Offset(trackRight, trackY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                for (tick in -10..10) {
                    val x = trackLeft + trackSpan * ((tick + 10f) / 20f)
                    val isZero = tick == 0
                    val isMajor = tick % 5 == 0
                    val halfTickHeight = when {
                        isZero -> 14.dp.toPx()
                        isMajor -> 8.dp.toPx()
                        else -> 4.dp.toPx()
                    }
                    val tickColor = when {
                        isZero -> TunerEmerald.copy(alpha = if (status == TuningStatus.IN_TUNE) 1f else 0.65f)
                        isMajor -> TunerTextSecondary.copy(alpha = 0.7f)
                        else -> StudioOutline
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(x, trackY - halfTickHeight),
                        end = Offset(x, trackY + halfTickHeight),
                        strokeWidth = if (isZero) 2.5.dp.toPx() else if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                if (isActiveReading) {
                    val indicatorX = trackLeft + trackSpan * currentProgress
                    drawLine(
                        color = accentColor,
                        start = Offset(centerX, trackY),
                        end = Offset(indicatorX, trackY),
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            UnitIndicatorCircle(
                unitDisplayText = unitDisplayText,
                isActiveReading = isActiveReading,
                isZero = displayUnits == 0,
                colorState = animatedStatusColorState,
                modifier = Modifier
                    .size(indicatorSize)
                    .offset {
                        val insetPx = horizontalInset.toPx()
                        val trackSpan = (maxWidthDp.toPx() - insetPx * 2f).coerceAtLeast(1f)
                        val progress = ((animatedUnitsState.value + 10f) / 20f).coerceIn(0f, 1f)
                        val centerX = insetPx + trackSpan * progress
                        val xPx = (centerX - indicatorSize.toPx() / 2f).roundToInt()
                        val yPx = (70.dp.toPx() * 0.52f - indicatorSize.toPx() / 2f).roundToInt()
                        IntOffset(x = xPx, y = yPx)
                    }
                    .testTag("tuner_unit_indicator"),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = "-10",
                style = MaterialTheme.typography.labelMedium,
                color = TunerTextSecondary,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            Text(
                text = "0",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isActiveReading && displayUnits == 0) TunerEmerald else TunerTextSecondary,
                modifier = Modifier.align(Alignment.Center),
            )
            Text(
                text = "+10",
                style = MaterialTheme.typography.labelMedium,
                color = TunerTextSecondary,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(2.dp)
                .clip(CircleShape)
                .background(StudioSurfaceElevated),
        ) {
            val level = animatedSignalLevelState.value
            if (level > 0f) {
                val barWidth = size.width * level
                val startX = (size.width - barWidth) * 0.5f
                drawLine(
                    color = animatedStatusColorState.value.copy(alpha = 0.75f),
                    start = Offset(startX, size.height * 0.5f),
                    end = Offset(startX + barWidth, size.height * 0.5f),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun AnimatedStatusLabel(
    text: String,
    colorState: State<Color>,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = colorState.value,
    )
}

@Composable
private fun UnitIndicatorCircle(
    unitDisplayText: String,
    isActiveReading: Boolean,
    isZero: Boolean,
    colorState: State<Color>,
    modifier: Modifier = Modifier,
) {
    val accentColor = colorState.value
    val circleFill = when {
        !isActiveReading -> StudioSurfaceElevated
        isZero -> TunerEmerald
        else -> StudioSurfaceElevated
    }
    val circleBorder = if (isActiveReading) accentColor else StudioOutline
    val circleTextColor = when {
        !isActiveReading -> TunerTextSecondary
        isZero -> StudioBackground
        else -> accentColor
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = circleFill,
        border = BorderStroke(
            width = if (isActiveReading) 2.dp else 1.dp,
            color = circleBorder,
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = unitDisplayText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                ),
                color = circleTextColor,
            )
        }
    }
}

fun statusColor(status: TuningStatus): Color = when (status) {
    TuningStatus.IN_TUNE -> TunerEmerald
    TuningStatus.FLAT, TuningStatus.SHARP -> TunerAmber
    TuningStatus.VERY_FLAT, TuningStatus.VERY_SHARP -> TunerCoral
    TuningStatus.IDLE -> TunerTextSecondary
}
