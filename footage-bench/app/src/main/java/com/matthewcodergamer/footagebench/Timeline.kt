package com.matthewcodergamer.footagebench

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private const val MIN_RANGE_SEC = 0.2

private enum class DragTarget { NONE, START, END, REGION }

/**
 * iOS-style two-handle range selector. Drag either handle to trim, drag the
 * middle of the selection to slide it, or tap the track to move the nearest
 * handle there. Start, duration and end update live underneath.
 */
@Composable
internal fun RangeTimeline(
    durationSec: Double,
    startSec: Double,
    endSec: Double,
    onChange: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    playheadSec: Double? = null,
) {
    val c = BenchTheme.colors
    val duration = durationSec.coerceAtLeast(0.0)
    val start = startSec.coerceIn(0.0, duration)
    val end = endSec.coerceIn(start, duration)
    val startNow by rememberUpdatedState(start)
    val endNow by rememberUpdatedState(end)
    val durationNow by rememberUpdatedState(duration)
    val changeNow by rememberUpdatedState(onChange)
    val hit = with(LocalDensity.current) { 28.dp.toPx() }

    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .pointerInput(duration > MIN_RANGE_SEC, enabled) {
                    if (!enabled || durationNow <= MIN_RANGE_SEC) return@pointerInput
                    // Match the 14 dp inset the track is drawn with, otherwise a
                    // grabbed handle jumps to a slightly different time.
                    val inset = 14.dp.toPx()
                    val usable = (size.width - 2f * inset).coerceAtLeast(1f)
                    fun xOf(sec: Double) = inset + ((sec / durationNow) * usable).toFloat()

                    fun secOf(x: Float) =
                        (((x - inset) / usable) * durationNow).coerceIn(0.0, durationNow)

                    fun nearest(x: Float): DragTarget {
                        val sx = xOf(startNow)
                        val ex = xOf(endNow)
                        val ds = abs(x - sx)
                        val de = abs(x - ex)
                        return when {
                            ds <= hit && ds <= de -> DragTarget.START
                            de <= hit -> DragTarget.END
                            x > sx && x < ex -> DragTarget.REGION
                            ds < de -> DragTarget.START
                            else -> DragTarget.END
                        }
                    }

                    var target = DragTarget.NONE
                    var regionStart = 0.0
                    var regionEnd = 0.0
                    var grabSec = 0.0
                    detectDragGestures(
                        onDragStart = { pos ->
                            target = nearest(pos.x)
                            regionStart = startNow
                            regionEnd = endNow
                            grabSec = secOf(pos.x)
                        },
                        onDragEnd = { target = DragTarget.NONE },
                        onDragCancel = { target = DragTarget.NONE },
                        onDrag = { change, _ ->
                            change.consume()
                            val sec = secOf(change.position.x)
                            when (target) {
                                DragTarget.START -> changeNow(
                                    sec.coerceAtMost(endNow - MIN_RANGE_SEC).coerceAtLeast(0.0),
                                    endNow,
                                )
                                DragTarget.END -> changeNow(
                                    startNow,
                                    sec.coerceAtLeast(startNow + MIN_RANGE_SEC).coerceAtMost(durationNow),
                                )
                                DragTarget.REGION -> {
                                    val span = (regionEnd - regionStart).coerceAtLeast(MIN_RANGE_SEC)
                                    val shift = (sec - grabSec).coerceIn(
                                        -regionStart,
                                        durationNow - regionEnd,
                                    )
                                    changeNow(regionStart + shift, regionStart + shift + span)
                                }
                                DragTarget.NONE -> Unit
                            }
                        },
                    )
                }
                .pointerInput(duration > MIN_RANGE_SEC, enabled) {
                    if (!enabled || durationNow <= MIN_RANGE_SEC) return@pointerInput
                    val inset = 14.dp.toPx()
                    val usable = (size.width - 2f * inset).coerceAtLeast(1f)
                    fun xOf(sec: Double) = inset + ((sec / durationNow) * usable).toFloat()
                    fun secOf(x: Float) =
                        (((x - inset) / usable) * durationNow).coerceIn(0.0, durationNow)

                    detectTapGestures { pos ->
                        val sx = xOf(startNow)
                        val ex = xOf(endNow)
                        val ds = abs(pos.x - sx)
                        val de = abs(pos.x - ex)
                        if (ds <= de) {
                            changeNow(
                                secOf(pos.x).coerceAtMost(endNow - MIN_RANGE_SEC),
                                endNow,
                            )
                        } else {
                            changeNow(
                                startNow,
                                secOf(pos.x).coerceAtLeast(startNow + MIN_RANGE_SEC),
                            )
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val d = duration.coerceAtLeast(0.001)
                val trackH = 6.dp.toPx()
                val cy = size.height / 2f
                val left = 14.dp.toPx()
                val right = size.width - 14.dp.toPx()
                val span = (right - left).coerceAtLeast(1f)
                fun xOf(sec: Double) = left + (sec / d).toFloat() * span
                val sx = xOf(start)
                val ex = xOf(end)

                drawRoundRect(
                    c.segmentTrack,
                    Offset(left, cy - trackH / 2f),
                    Size(span, trackH),
                    CornerRadius(trackH / 2f),
                )
                if (end > start) {
                    drawRoundRect(
                        c.accent,
                        Offset(sx, cy - trackH / 2f),
                        Size((ex - sx).coerceAtLeast(trackH), trackH),
                        CornerRadius(trackH / 2f),
                    )
                }
                for (i in 0..4) {
                    val x = left + span * i / 4f
                    drawLine(
                        c.tertiaryLabel.copy(alpha = 0.30f),
                        Offset(x, cy + 12.dp.toPx()),
                        Offset(x, cy + 15.dp.toPx()),
                        1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                playheadSec?.let { p ->
                    val px = xOf(p.coerceIn(0.0, d))
                    drawLine(
                        Color.White.copy(alpha = 0.92f),
                        Offset(px, cy - 14.dp.toPx()),
                        Offset(px, cy + 14.dp.toPx()),
                        2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                val r = 11.dp.toPx()
                fun handle(x: Float) {
                    drawCircle(Color.Black.copy(alpha = 0.12f), r, Offset(x, cy + 1.dp.toPx()))
                    drawCircle(Color.White, r, Offset(x, cy))
                    drawCircle(c.accent, r, Offset(x, cy), style = Stroke(2.5.dp.toPx()))
                    drawLine(
                        c.accent,
                        Offset(x - 3.dp.toPx(), cy - 4.dp.toPx()),
                        Offset(x - 3.dp.toPx(), cy + 4.dp.toPx()),
                        1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        c.accent,
                        Offset(x + 3.dp.toPx(), cy - 4.dp.toPx()),
                        Offset(x + 3.dp.toPx(), cy + 4.dp.toPx()),
                        1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                handle(sx)
                handle(ex)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Util.timeLabel(start), color = c.secondaryLabel, fontSize = 12.sp)
            Text(
                "${Util.timeLabel((end - start).coerceAtLeast(0.0))} selected",
                color = c.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Text(Util.timeLabel(end), color = c.secondaryLabel, fontSize = 12.sp)
        }
    }
}

/**
 * Timestamp input that only accepts digits and adds colons as you type:
 * 7 -> 0:07, 1234 -> 12:34, 12345 -> 1:23:45. Backspace removes one digit.
 */
@Composable
internal fun BenchTimeField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String? = null,
    placeholder: String = "0:00",
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = BenchTheme.colors
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var digits by remember {
        mutableStateOf(value.filter(Char::isDigit).trimStart('0').ifEmpty {
            if (value.isNotBlank()) "0" else ""
        })
    }
    val shown = Util.typedClock(digits)
    LaunchedEffect(value) {
        if (value != shown) {
            digits = value.filter(Char::isDigit).trimStart('0').ifEmpty {
                if (value.isNotBlank()) "0" else ""
            }
        }
    }

    Column(modifier) {
        if (label != null) {
            Text(label, color = c.secondaryLabel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
        }
        BasicTextField(
            value = shown,
            onValueChange = { raw ->
                val old = shown
                val next = when {
                    raw == old -> digits
                    raw.length > old.length && raw.startsWith(old) ->
                        (digits + raw.substring(old.length).filter(Char::isDigit)).take(6)
                    raw.length < old.length && old.startsWith(raw) -> {
                        val removed = old.substring(raw.length)
                        digits.dropLast(removed.count(Char::isDigit))
                    }
                    else -> raw.filter(Char::isDigit).take(6).trimStart('0')
                }
                digits = next
                onValueChange(Util.typedClock(next))
            },
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(color = c.label, fontSize = 16.sp),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (enabled) c.fill else c.fill.copy(alpha = 0.55f))
                        .then(
                            if (focused) {
                                Modifier.border(1.5.dp, c.accent, RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                            },
                        )
                        .padding(start = 14.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (shown.isEmpty()) {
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
                    if (shown.isNotEmpty() && enabled) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .iosClickable {
                                    digits = ""
                                    onValueChange("")
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            BenchIcon(Glyph.Close, tint = c.tertiaryLabel, size = 12.dp, stroke = 2.dp)
                        }
                    } else {
                        Spacer(Modifier.width(6.dp))
                    }
                }
            },
        )
    }
}
