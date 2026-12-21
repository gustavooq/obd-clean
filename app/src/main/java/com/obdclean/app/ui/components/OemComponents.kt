package com.obdclean.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdclean.app.ui.theme.LocalOemTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OemCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    borderColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val oem = LocalOemTheme.current
    val shape = RoundedCornerShape(oem.palette.cardCornerRadius)
    val bg = if (elevated) oem.palette.surfaceElevated else oem.palette.surface
    val stroke = BorderStroke(oem.palette.cardBorderWidth, borderColor ?: oem.palette.border)

    val interactiveModifier = when {
        onClick != null || onLongClick != null -> Modifier
            .clip(shape)
            .combinedClickable(
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick
            )
        else -> Modifier
    }

    Surface(
        modifier = modifier.then(interactiveModifier),
        shape = shape,
        color = bg,
        border = stroke
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun OemStatusBadge(
    text: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null
) {
    val oem = LocalOemTheme.current
    val bg = containerColor ?: dotColor.copy(alpha = if (oem.isDark) 0.16f else 0.12f)
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, dotColor.copy(alpha = 0.35f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            color = oem.palette.textPrimary,
            fontFamily = oem.uiFont,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun OemNumericValue(
    value: String,
    unit: String = "",
    fontSize: TextUnit = 38.sp,
    unitFontSize: TextUnit = 14.sp,
    color: Color? = null,
    modifier: Modifier = Modifier
) {
    val oem = LocalOemTheme.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = value,
            style = TextStyle(
                fontFamily = oem.numericFont,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                fontFeatureSettings = "tnum",
                color = color ?: oem.palette.textPrimary,
                lineHeight = fontSize
            ),
            maxLines = 1,
            softWrap = false
        )
        if (unit.isNotBlank()) {
            Text(
                text = unit,
                modifier = Modifier.padding(bottom = 4.dp),
                style = TextStyle(
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = unitFontSize,
                    color = oem.palette.textSecondary
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun OemArcGauge(
    label: String,
    formattedValue: String,
    unit: String,
    fraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    warningFraction: Float? = null,
    subtitle: String? = null,
    strokeWidth: Dp = 11.dp
) {
    val oem = LocalOemTheme.current
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "gauge_sweep"
    )
    val trackColor = oem.palette.border
    val warnColor = oem.palette.critical.copy(alpha = 0.55f)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val diameter = minOf(size.width, size.height) - strokePx * 1.4f
            if (diameter <= 16f) return@Canvas
            val topLeft = Offset(
                x = (size.width - diameter) / 2f,
                y = (size.height - diameter) / 2f + strokePx * 0.25f
            )
            val arcSize = Size(diameter, diameter)
            val startAngle = 135f
            val sweepTotal = 270f

            // Base track
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Optional redline/warning zone marker
            if (warningFraction != null && warningFraction in 0.05f..0.98f) {
                val warnStart = startAngle + sweepTotal * warningFraction
                val warnSweep = sweepTotal * (1f - warningFraction)
                drawArc(
                    color = warnColor,
                    startAngle = warnStart,
                    sweepAngle = warnSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx * 0.5f, cap = StrokeCap.Round)
                )
            }

            // Active sweep
            val activeSweep = sweepTotal * animatedFraction
            if (activeSweep > 0.5f) {
                drawArc(
                    color = accentColor,
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(
                text = label.uppercase(),
                color = oem.palette.textSecondary,
                fontFamily = oem.uiFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formattedValue,
                style = TextStyle(
                    fontFamily = oem.numericFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 44.sp,
                    fontFeatureSettings = "tnum",
                    color = oem.palette.textPrimary,
                    lineHeight = 46.sp
                ),
                maxLines = 1
            )
            if (unit.isNotBlank()) {
                Text(
                    text = unit,
                    color = oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    maxLines = 1
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = oem.palette.textTertiary,
                    fontFamily = oem.uiFont,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun OemSegmentedRow(
    items: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val oem = LocalOemTheme.current
    val outerShape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .clip(outerShape)
            .background(oem.palette.surfaceElevated)
            .border(1.dp, oem.palette.border, outerShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { (key, label) ->
            val selected = key == selectedKey
            val pillShape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(pillShape)
                    .background(if (selected) oem.accent else Color.Transparent)
                    .clickable { onSelect(key) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.White else oem.palette.textSecondary,
                    fontFamily = oem.uiFont,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun OemSectionTitle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val oem = LocalOemTheme.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = oem.palette.textPrimary,
            fontFamily = oem.uiFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = oem.palette.textSecondary,
                fontFamily = oem.uiFont,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun OemProgressBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val oem = LocalOemTheme.current
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bar_progress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(oem.palette.border)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(height)
                .clip(RoundedCornerShape(999.dp))
                .background(color)
        )
    }
}
