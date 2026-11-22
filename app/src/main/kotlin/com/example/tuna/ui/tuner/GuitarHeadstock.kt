package com.example.tuna.ui.tuner

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tuna.R
import com.example.tuna.tuner.GuitarString
import com.example.tuna.tuner.TuningMode
import com.example.tuna.tuner.TuningStatus
import com.example.tuna.ui.theme.HeadstockWoodBorder
import com.example.tuna.ui.theme.HeadstockWoodDark
import com.example.tuna.ui.theme.StudioOutline
import com.example.tuna.ui.theme.StudioSurface
import com.example.tuna.ui.theme.StudioSurfaceElevated
import com.example.tuna.ui.theme.TunerAmber
import com.example.tuna.ui.theme.TunerEmerald
import com.example.tuna.ui.theme.TunerTextPrimary
import com.example.tuna.ui.theme.TunerTextSecondary

@Composable
fun GuitarHeadstock(
    mode: TuningMode,
    selectedString: GuitarString,
    activeString: GuitarString,
    status: TuningStatus,
    tunedStrings: Set<GuitarString>,
    onStringTapped: (GuitarString) -> Unit,
    onResetTunedStrings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeAccent = if (status == TuningStatus.IDLE) {
        TunerAmber
    } else {
        statusColor(status = status)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        if (tunedStrings.isNotEmpty()) {
            val resetDescription = stringResource(R.string.cd_reset_progress)
            Surface(
                onClick = onResetTunedStrings,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(34.dp)
                    .semantics { contentDescription = resetDescription },
                shape = CircleShape,
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioOutline),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        tint = TunerTextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                GuitarString.leftHeadstockOrder.forEach { guitarString ->
                    StringPegButton(
                        guitarString = guitarString,
                        isActive = guitarString == activeString,
                        isLocked = mode == TuningMode.MANUAL && guitarString == selectedString,
                        isTuned = guitarString in tunedStrings,
                        activeAccent = activeAccent,
                        onClick = { onStringTapped(guitarString) },
                    )
                }
            }

            HeadstockSilhouetteCanvas(
                activeString = activeString,
                activeAccent = activeAccent,
                tunedStrings = tunedStrings,
                modifier = Modifier
                    .width(136.dp)
                    .fillMaxHeight(),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start,
            ) {
                GuitarString.rightHeadstockOrder.forEach { guitarString ->
                    StringPegButton(
                        guitarString = guitarString,
                        isActive = guitarString == activeString,
                        isLocked = mode == TuningMode.MANUAL && guitarString == selectedString,
                        isTuned = guitarString in tunedStrings,
                        activeAccent = activeAccent,
                        onClick = { onStringTapped(guitarString) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StringPegButton(
    guitarString: GuitarString,
    isActive: Boolean,
    isLocked: Boolean,
    isTuned: Boolean,
    activeAccent: Color,
    onClick: () -> Unit,
) {
    val targetBorderColor = when {
        isActive -> activeAccent
        isTuned -> TunerEmerald.copy(alpha = 0.6f)
        else -> StudioOutline
    }
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = 160),
        label = "pegBorder",
    )
    val containerColor = when {
        isActive -> activeAccent.copy(alpha = 0.18f)
        isTuned -> TunerEmerald.copy(alpha = 0.1f)
        else -> StudioSurfaceElevated
    }
    val pegDescription = stringResource(R.string.cd_string_peg_format, guitarString.noteName)

    Box(
        modifier = Modifier.size(62.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(56.dp)
                .testTag("string_peg_${guitarString.name}")
                .semantics { contentDescription = pegDescription },
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(
                width = if (isActive || isLocked) 2.dp else 1.dp,
                color = borderColor,
            ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = guitarString.displayLabel,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (isActive) activeAccent else TunerTextPrimary,
                )
            }
        }

        if (isTuned) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(TunerEmerald),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.cd_string_tuned),
                    tint = Color(0xFF0D1117),
                    modifier = Modifier.size(11.dp),
                )
            }
        } else if (isLocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(activeAccent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = stringResource(R.string.cd_string_locked),
                    tint = Color(0xFF0D1117),
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
private fun HeadstockSilhouetteCanvas(
    activeString: GuitarString,
    activeAccent: Color,
    tunedStrings: Set<GuitarString>,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val nutY = h - 10.dp.toPx()

            val headstockPath = Path().apply {
                moveTo(w * 0.25f, nutY)
                lineTo(w * 0.12f, h * 0.72f)
                lineTo(w * 0.10f, h * 0.14f)
                quadraticTo(w * 0.50f, h * 0.03f, w * 0.90f, h * 0.14f)
                lineTo(w * 0.88f, h * 0.72f)
                lineTo(w * 0.75f, nutY)
                close()
            }
            val borderStroke = Stroke(width = 1.5.dp.toPx())
            val nutTopLeft = Offset(w * 0.23f, nutY - 3.dp.toPx())
            val nutSize = Size(w * 0.54f, 6.dp.toPx())
            val nutCornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())

            val rowCentersY = floatArrayOf(h * (1f / 6f), h * 0.5f, h * (5f / 6f))
            val nutStartX = w * 0.29f
            val nutSpan = w * 0.42f

            val pegStrings = arrayOf(
                GuitarString.LOW_E,
                GuitarString.A,
                GuitarString.D,
                GuitarString.G,
                GuitarString.B,
                GuitarString.HIGH_E,
            )
            val postCenters = arrayOf(
                Offset(w * 0.24f, rowCentersY[2]),
                Offset(w * 0.25f, rowCentersY[1]),
                Offset(w * 0.27f, rowCentersY[0]),
                Offset(w * 0.73f, rowCentersY[0]),
                Offset(w * 0.75f, rowCentersY[1]),
                Offset(w * 0.76f, rowCentersY[2]),
            )
            val nutOffsets = Array(6) { slotIndex ->
                Offset(nutStartX + (nutSpan / 5f) * slotIndex, nutY)
            }
            val stringStrokes = FloatArray(6) { slotIndex ->
                (3.1f - slotIndex * 0.36f).dp.toPx()
            }
            val glowExtraPx = 5.dp.toPx()
            val postOuterRadius = 5.5.dp.toPx()
            val postInnerRadius = 2.dp.toPx()
            val nutColor = Color(0xFFD6CFC7)
            val defaultStringColor = Color(0xFF9AA5B4).copy(alpha = 0.65f)
            val defaultPostColor = Color(0xFF566273)

            onDrawBehind {
                drawPath(path = headstockPath, color = HeadstockWoodDark)
                drawPath(
                    path = headstockPath,
                    color = HeadstockWoodBorder,
                    style = borderStroke,
                )

                drawRoundRect(
                    color = nutColor,
                    topLeft = nutTopLeft,
                    size = nutSize,
                    cornerRadius = nutCornerRadius,
                )

                for (slotIndex in 0 until 6) {
                    val guitarString = pegStrings[slotIndex]
                    val postCenter = postCenters[slotIndex]
                    val nutStart = nutOffsets[slotIndex]
                    val isActive = guitarString == activeString
                    val isTuned = guitarString in tunedStrings
                    val strokePx = stringStrokes[slotIndex]

                    val stringColor = when {
                        isActive -> activeAccent
                        isTuned -> TunerEmerald.copy(alpha = 0.75f)
                        else -> defaultStringColor
                    }

                    if (isActive) {
                        drawLine(
                            color = activeAccent.copy(alpha = 0.28f),
                            start = nutStart,
                            end = postCenter,
                            strokeWidth = strokePx + glowExtraPx,
                            cap = StrokeCap.Round,
                        )
                    }

                    drawLine(
                        color = stringColor,
                        start = nutStart,
                        end = postCenter,
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )

                    drawCircle(
                        color = if (isActive) activeAccent else defaultPostColor,
                        radius = postOuterRadius,
                        center = postCenter,
                    )
                    drawCircle(
                        color = StudioSurface,
                        radius = postInnerRadius,
                        center = postCenter,
                    )
                }
            }
        },
    )
}
