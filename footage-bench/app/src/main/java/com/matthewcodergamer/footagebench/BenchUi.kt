package com.matthewcodergamer.footagebench

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
// Design tokens
// ---------------------------------------------------------------------------

internal data class BenchColors(
    val background: Color,
    val card: Color,
    val fill: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val hairline: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val segmentTrack: Color,
    val segmentSelected: Color,
    val switchTrack: Color,
)

private val LightBenchColors = BenchColors(
    background = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    fill = Color(0xFFF2F2F7),
    label = Color(0xFF000000),
    secondaryLabel = Color(0xFF6C6C70),
    tertiaryLabel = Color(0xFF8E8E93),
    separator = Color(0xFFC6C6C8),
    hairline = Color(0xFFE5E5EA),
    accent = Color(0xFF007AFF),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFE9F2FF),
    success = Color(0xFF34C759),
    successSoft = Color(0xFFE8F8EC),
    warning = Color(0xFFFF9F0A),
    warningSoft = Color(0xFFFFF3E0),
    danger = Color(0xFFFF3B30),
    dangerSoft = Color(0xFFFDECEA),
    segmentTrack = Color(0x1F767680),
    segmentSelected = Color(0xFFFFFFFF),
    switchTrack = Color(0xFFE9E9EA),
)

private val DarkBenchColors = BenchColors(
    background = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    fill = Color(0xFF2C2C2E),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0xFFA1A1A6),
    tertiaryLabel = Color(0xFF8E8E93),
    separator = Color(0xFF38383A),
    hairline = Color(0xFF2C2C2E),
    accent = Color(0xFF0A84FF),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0x260A84FF),
    success = Color(0xFF30D158),
    successSoft = Color(0x2630D158),
    warning = Color(0xFFFF9F0A),
    warningSoft = Color(0x26FF9F0A),
    danger = Color(0xFFFF453A),
    dangerSoft = Color(0x26FF453A),
    segmentTrack = Color(0x52787880),
    segmentSelected = Color(0xFF636366),
    switchTrack = Color(0xFF39393D),
)

internal val LocalBenchColors = staticCompositionLocalOf { LightBenchColors }

internal object BenchTheme {
    val colors: BenchColors
        @Composable
        @ReadOnlyComposable
        get() = LocalBenchColors.current
}

private val BenchTypography = Typography(
    displayLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    displayMedium = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
)

@Composable
internal fun FootageBenchTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) DarkBenchColors else LightBenchColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            secondary = palette.success,
            background = palette.background,
            onBackground = palette.label,
            surface = palette.card,
            onSurface = palette.label,
            surfaceVariant = palette.fill,
            onSurfaceVariant = palette.secondaryLabel,
            outline = palette.hairline,
            error = palette.danger,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            secondary = palette.success,
            background = palette.background,
            onBackground = palette.label,
            surface = palette.card,
            onSurface = palette.label,
            surfaceVariant = palette.fill,
            onSurfaceVariant = palette.secondaryLabel,
            outline = palette.hairline,
            error = palette.danger,
            onError = Color.White,
        )
    }
    CompositionLocalProvider(
        LocalBenchColors provides palette,
        LocalContentColor provides palette.label,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = BenchTypography,
            content = content,
        )
    }
}

// ---------------------------------------------------------------------------
// Icons, drawn as simple iOS-style strokes so the APK stays small.
// ---------------------------------------------------------------------------

internal enum class Glyph {
    Download,
    Crop,
    Clock,
    Folder,
    Play,
    Fullscreen,
    Share,
    Copy,
    Update,
    Paste,
    Info,
    Close,
    Check,
    ChevronRight,
    ChevronDown,
    Doc,
    Audio,
    Warning,
    Pip,
    Person,
}

@Composable
internal fun BenchIcon(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    tint: Color = BenchTheme.colors.label,
    size: Dp = 22.dp,
    stroke: Dp = 1.8.dp,
) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val w = stroke.toPx()
        val strokeStyle = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun at(x: Float, y: Float) = Offset(x * u, y * u)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, at(x1, y1), at(x2, y2), strokeWidth = w, cap = StrokeCap.Round)
        }

        fun poly(vararg points: Pair<Float, Float>, close: Boolean = false) {
            if (points.isEmpty()) return
            val path = Path()
            points.forEachIndexed { index, point ->
                if (index == 0) path.moveTo(point.first * u, point.second * u)
                else path.lineTo(point.first * u, point.second * u)
            }
            if (close) path.close()
            drawPath(path, tint, style = strokeStyle)
        }

        fun polygon(vararg points: Pair<Float, Float>) {
            if (points.isEmpty()) return
            val path = Path()
            points.forEachIndexed { index, point ->
                if (index == 0) path.moveTo(point.first * u, point.second * u)
                else path.lineTo(point.first * u, point.second * u)
            }
            path.close()
            drawPath(path, tint, style = Fill)
        }

        fun circle(cx: Float, cy: Float, r: Float, filled: Boolean = false) {
            drawCircle(
                color = tint,
                radius = r * u,
                center = at(cx, cy),
                style = if (filled) Fill else strokeStyle,
            )
        }

        fun roundRect(x: Float, y: Float, wx: Float, hy: Float, r: Float, filled: Boolean = false) {
            drawRoundRect(
                color = tint,
                topLeft = at(x, y),
                size = Size(wx * u, hy * u),
                cornerRadius = CornerRadius(r * u, r * u),
                style = if (filled) Fill else strokeStyle,
            )
        }

        when (glyph) {
            Glyph.Download -> {
                line(12f, 3f, 12f, 14.5f)
                poly(7.5f to 10f, 12f to 14.5f, 16.5f to 10f)
                poly(4f to 17f, 4f to 20f, 20f to 20f, 20f to 17f)
            }

            Glyph.Crop -> {
                poly(7f to 3f, 7f to 17f, 21f to 17f)
                poly(3f to 7f, 17f to 7f, 17f to 21f)
            }

            Glyph.Clock -> {
                circle(12f, 12f, 8.5f)
                line(12f, 7f, 12f, 12f)
                line(12f, 12f, 15.5f, 14f)
            }

            Glyph.Folder -> poly(
                3f to 19f, 3f to 6f, 9f to 6f, 11f to 8.5f, 21f to 8.5f, 21f to 19f,
                close = true,
            )

            Glyph.Play -> polygon(8f to 5f, 19f to 12f, 8f to 19f)

            Glyph.Fullscreen -> {
                poly(4f to 9f, 4f to 4f, 9f to 4f)
                poly(15f to 4f, 20f to 4f, 20f to 9f)
                poly(20f to 15f, 20f to 20f, 15f to 20f)
                poly(9f to 20f, 4f to 20f, 4f to 15f)
            }

            Glyph.Share -> {
                line(12f, 3f, 12f, 15f)
                poly(8f to 7f, 12f to 3f, 16f to 7f)
                poly(6f to 11f, 4f to 11f, 4f to 21f, 20f to 21f, 20f to 11f, 18f to 11f)
            }

            Glyph.Copy -> {
                roundRect(3f, 3f, 13f, 13f, 2.5f)
                roundRect(8f, 8f, 13f, 13f, 2.5f)
            }

            Glyph.Update -> {
                poly(4f to 8f, 18f to 8f)
                poly(15f to 5f, 18f to 8f, 15f to 11f)
                poly(20f to 16f, 6f to 16f)
                poly(9f to 13f, 6f to 16f, 9f to 19f)
            }

            Glyph.Paste -> {
                roundRect(5f, 4f, 14f, 17f, 2.5f)
                roundRect(9f, 2f, 6f, 4f, 1.2f)
                line(9f, 10f, 15f, 10f)
                line(9f, 14f, 13f, 14f)
            }

            Glyph.Info -> {
                circle(12f, 12f, 8.5f)
                circle(12f, 7.8f, 0.9f, filled = true)
                line(12f, 11f, 12f, 16.5f)
            }

            Glyph.Close -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }

            Glyph.Check -> poly(5f to 13f, 10f to 18f, 19f to 6f)

            Glyph.ChevronRight -> poly(9f to 6f, 15f to 12f, 9f to 18f)

            Glyph.ChevronDown -> poly(6f to 9f, 12f to 15f, 18f to 9f)

            Glyph.Doc -> {
                roundRect(5f, 3f, 14f, 18f, 2f)
                line(9f, 8f, 15f, 8f)
                line(9f, 12f, 15f, 12f)
                line(9f, 16f, 13f, 16f)
            }

            Glyph.Audio -> {
                polygon(4f to 9f, 8f to 9f, 13f to 5f, 13f to 19f, 8f to 15f, 4f to 15f)
                drawArc(
                    color = tint,
                    startAngle = -55f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = at(13f, 8f),
                    size = Size(7f * u, 8f * u),
                    style = strokeStyle,
                )
            }

            Glyph.Warning -> {
                poly(12f to 3f, 22f to 20f, 2f to 20f, close = true)
                line(12f, 9f, 12f, 14f)
                circle(12f, 17f, 0.9f, filled = true)
            }

            Glyph.Pip -> {
                roundRect(3f, 5f, 18f, 14f, 2.5f)
                roundRect(12f, 12f, 6.5f, 4.5f, 1f, filled = true)
            }

            Glyph.Person -> {
                circle(12f, 8f, 4f)
                poly(4f to 20.5f, 4.5f to 17.5f, 8f to 15f, 16f to 15f, 19.5f to 17.5f, 20f to 20.5f)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Press feedback and buttons
// ---------------------------------------------------------------------------

@Composable
internal fun Modifier.iosClickable(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.62f else 1f,
        animationSpec = tween(120),
        label = "iosPress",
    )
    return this
        .graphicsLayer { this.alpha = alpha }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

internal enum class BenchButtonKind { Primary, Secondary, Danger }

@Composable
internal fun BenchButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glyph: Glyph? = null,
    kind: BenchButtonKind = BenchButtonKind.Primary,
) {
    val c = BenchTheme.colors
    val background = when {
        !enabled -> c.fill
        kind == BenchButtonKind.Primary -> c.accent
        kind == BenchButtonKind.Secondary -> c.fill
        else -> c.danger
    }
    val foreground = when {
        !enabled -> c.tertiaryLabel
        kind == BenchButtonKind.Primary -> c.onAccent
        kind == BenchButtonKind.Secondary -> c.accent
        else -> Color.White
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(background)
            .iosClickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            BenchIcon(glyph, tint = foreground, size = 19.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = foreground,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun QuickAction(
    label: String,
    glyph: Glyph,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = BenchTheme.colors
    // A borderless icon-and-label column, like an iOS toolbar. The old filled
    // pills made the whole screen read as a web page rather than an app.
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .iosClickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        BenchIcon(
            glyph,
            tint = if (enabled) c.accent else c.tertiaryLabel,
            size = 21.dp,
            stroke = 1.8.dp,
        )
        Text(
            label,
            color = if (enabled) c.label else c.tertiaryLabel,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
internal fun QuickBar(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        content()
    }
}

@Composable
internal fun BenchChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = BenchTheme.colors
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .iosClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (enabled) c.accent else c.tertiaryLabel,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------
// Cards, rows and labels
// ---------------------------------------------------------------------------

@Composable
internal fun BenchCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = BenchTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(18.dp))
            .padding(contentPadding),
        content = content,
    )
}

@Composable
internal fun BenchDivider(startIndent: Dp = 0.dp) {
    val c = BenchTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(c.hairline),
    )
}

@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        color = BenchTheme.colors.secondaryLabel,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.7.sp,
    )
}

@Composable
internal fun IconTile(
    glyph: Glyph,
    tint: Color = BenchTheme.colors.accent,
    size: Dp = 34.dp,
) {
    val c = BenchTheme.colors
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(if (tint == c.accent) c.accentSoft else tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        BenchIcon(glyph, tint = tint, size = size * 0.55f)
    }
}

/** The real YouTube mark: red rounded rectangle with a white play triangle. */
@Composable
internal fun YouTubeMark(markSize: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(markSize)
            .clip(RoundedCornerShape(markSize * 0.28f))
            .background(Color(0xFFFF0000)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(markSize * 0.46f)) {
            val path = Path().apply {
                moveTo(size.width * 0.10f, size.height * 0.06f)
                lineTo(size.width * 0.94f, size.height * 0.5f)
                lineTo(size.width * 0.10f, size.height * 0.94f)
                close()
            }
            drawPath(path, Color.White)
        }
    }
}

@Composable
internal fun BenchRow(
    title: String,
    subtitle: String? = null,
    icon: Glyph? = null,
    iconTint: Color = BenchTheme.colors.accent,
    value: String? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = BenchTheme.colors
    val modifier = Modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.iosClickable(onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = 12.dp)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconTile(icon, tint = iconTint)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = c.label,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    color = c.secondaryLabel,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(8.dp))
            Text(value, color = c.secondaryLabel, fontSize = 14.sp)
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
        if (showChevron) {
            Spacer(Modifier.width(8.dp))
            BenchIcon(Glyph.ChevronRight, tint = c.tertiaryLabel, size = 15.dp, stroke = 2.dp)
        }
    }
}

@Composable
internal fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val c = BenchTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onChange)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = c.label, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.secondaryLabel, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        BenchSwitch(checked)
    }
}

@Composable
internal fun BenchSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = BenchTheme.colors
    val offset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = tween(170),
        label = "switchThumb",
    )
    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(if (checked) c.accent else c.switchTrack),
    ) {
        Box(
            Modifier
                .offset(x = offset, y = 2.dp)
                .size(27.dp)
                .shadow(1.5.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
internal fun <T> BenchSegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: (T) -> String,
) {
    val c = BenchTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.segmentTrack)
            .padding(2.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) c.segmentSelected else Color.Transparent)
                    .iosClickable(enabled = enabled) { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    color = if (isSelected) c.label else c.secondaryLabel,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun BenchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val c = BenchTheme.colors
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    fun finishEditing() {
        if (onImeAction != null) onImeAction.invoke() else focusManager.clearFocus()
    }
    Column(modifier) {
        if (label != null) {
            Text(label, color = c.secondaryLabel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(color = c.label, fontSize = 16.sp),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = KeyboardActions(
                onDone = { finishEditing() },
                onGo = { finishEditing() },
                onSearch = { finishEditing() },
                onSend = { finishEditing() },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (enabled) c.fill else c.fill.copy(alpha = 0.55f))
                        .then(
                            if (focused) Modifier.border(1.5.dp, c.accent, RoundedCornerShape(13.dp))
                            else Modifier,
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            color = c.tertiaryLabel,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

@Composable
internal fun BenchNote(text: String, modifier: Modifier = Modifier) {
    val c = BenchTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BenchIcon(Glyph.Info, tint = c.tertiaryLabel, size = 13.dp, stroke = 1.6.dp)
        Text(
            text,
            color = c.tertiaryLabel,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun StatColumn(value: String, label: String, modifier: Modifier = Modifier) {
    val c = BenchTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, color = c.label, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text(label, color = c.secondaryLabel, fontSize = 11.sp)
    }
}

// ---------------------------------------------------------------------------
// Screen chrome
// ---------------------------------------------------------------------------

@Composable
internal fun ScreenHeader(
    kicker: String,
    title: String,
    subtitle: String,
) {
    val c = BenchTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Text(
            kicker.uppercase(),
            color = c.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            title,
            color = c.label,
            fontSize = 31.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.6).sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            color = c.secondaryLabel,
            fontSize = 14.sp,
            lineHeight = 19.sp,
        )
    }
}

@Composable
internal fun BenchTabBar(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = BenchTheme.colors
    val tabs = listOf(
        Triple("Get", Glyph.Download, 0),
        Triple("Studio", Glyph.Crop, 1),
        Triple("Library", Glyph.Folder, 2),
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.card.copy(alpha = 0.98f)),
    ) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.separator.copy(alpha = 0.5f)))
        Box(Modifier.navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(54.dp)) {
                tabs.forEach { (label, glyph, index) ->
                    val isSelected = selected == index
                    val tint = if (isSelected) c.accent else c.secondaryLabel
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(
                                selected = isSelected,
                                onClick = { onSelect(index) },
                                role = androidx.compose.ui.semantics.Role.Tab,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        BenchIcon(
                            glyph,
                            tint = tint,
                            size = 23.dp,
                            stroke = if (isSelected) 2.dp else 1.8.dp,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            label,
                            color = tint,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BenchSpinner(size: Dp = 18.dp, tint: Color = BenchTheme.colors.accent) {
    CircularProgressIndicator(
        modifier = Modifier.size(size),
        color = tint,
        strokeWidth = 2.dp,
    )
}

@Composable
internal fun StorageAccessCard(onOpenSettings: () -> Unit) {
    val c = BenchTheme.colors
    BenchCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .iosClickable(onClick = onOpenSettings)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(Glyph.Warning, tint = c.warning, size = 30.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Documents access",
                    color = c.label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Clips stay in app storage until you allow it.",
                    color = c.secondaryLabel,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
            BenchIcon(Glyph.ChevronRight, tint = c.tertiaryLabel, size = 13.dp, stroke = 2.dp)
        }
    }
}

@Composable
internal fun NumberedStep(number: Int, title: String, body: String) {
    val c = BenchTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(27.dp)
                .clip(CircleShape)
                .background(c.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = c.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(body, color = c.secondaryLabel, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

// ---------------------------------------------------------------------------
// Sheets
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BenchSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = BenchTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = c.card,
        contentColor = c.label,
        scrimColor = Color.Black.copy(alpha = 0.3f),
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(c.separator),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            content = content,
        )
    }
}

@Composable
internal fun SheetHeader(
    title: String,
    subtitle: String? = null,
    onDone: () -> Unit,
) {
    val c = BenchTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 10.dp, top = 2.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = c.label,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    color = c.secondaryLabel,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(22.dp))
                .iosClickable(onClick = onDone)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Done", color = c.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun SheetActionRow(
    glyph: Glyph,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val c = BenchTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .iosClickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(glyph)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = c.label, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = c.secondaryLabel, fontSize = 12.sp)
            }
        }
        BenchIcon(Glyph.ChevronRight, tint = c.tertiaryLabel, size = 14.dp, stroke = 2.dp)
    }
}

// ---------------------------------------------------------------------------
// Job dock and result banner
// ---------------------------------------------------------------------------

@Composable
internal fun JobDock(
    progress: Float,
    log: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = BenchTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val latest = remember(log) { log.lines().lastOrNull { it.isNotBlank() } }
    val tail = remember(log) { log.lines().filter { it.isNotBlank() }.takeLast(6).joinToString("\n") }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(16.dp))
            .animateContentSize(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .iosClickable { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BenchSpinner(size = 18.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    if (progress > 0f) "Working · ${(progress * 100).toInt()}%" else "Working…",
                    color = c.label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    latest ?: "Starting…",
                    color = c.secondaryLabel,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .iosClickable(onClick = onCancel)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Cancel", color = c.danger, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (progress > 0f) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = c.accent,
                trackColor = c.fill,
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = c.accent,
                trackColor = c.fill,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BenchDivider()
                Text(
                    tail.ifBlank { "Waiting for output…" },
                    color = c.secondaryLabel,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                Text(
                    "Tap the card to hide the log",
                    color = c.tertiaryLabel,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
internal fun ResultBanner(
    message: String,
    onDismiss: () -> Unit,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = BenchTheme.colors
    val failed = message.startsWith("FAILED")
    val clean = message.removePrefix("FAILED:").trim()
    val lines = clean.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val title = lines.firstOrNull() ?: (if (failed) "Something went wrong" else "Done")
    val detail = lines.drop(1).joinToString(" ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(0.5.dp, c.hairline, RoundedCornerShape(16.dp))
            .padding(start = 11.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(
            if (failed) Glyph.Warning else Glyph.Check,
            tint = if (failed) c.danger else c.success,
            size = 30.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                title.replaceFirstChar { it.uppercase() },
                color = c.label,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    color = c.secondaryLabel,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .iosClickable(onClick = onAction)
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    actionLabel,
                    color = c.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .iosClickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            BenchIcon(Glyph.Close, tint = c.tertiaryLabel, size = 12.dp, stroke = 2.dp)
        }
    }
}

@Composable
internal fun InlineEmpty(
    glyph: Glyph,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    val c = BenchTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconTile(glyph, size = 52.dp)
        Text(title, color = c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(
            body,
            color = c.secondaryLabel,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
        )
    }
}
