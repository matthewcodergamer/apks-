package com.matthewcodergamer.footagebench

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

enum class CropPreset(val label: String) {
    OFF("Off"),
    PORTRAIT("9:16"),
    SQUARE("1:1"),
    LANDSCAPE("16:9"),
    CUSTOM("Custom"),
}

enum class AudioMode(val label: String) {
    NONE("Off"),
    AAC("AAC 192k"),
    WAV("WAV 48k"),
}

data class CropRect(val w: Int, val h: Int, val x: Int, val y: Int)

/** Pure helpers. Kept free of Android imports so they run in JVM unit tests. */
object Util {

    fun parseTime(input: String): Double? {
        val s = input.trim().lowercase(Locale.US)
        if (s.isEmpty()) return null
        if (s.matches(Regex("^\\d+(?:\\.\\d+)?$"))) return s.toDoubleOrNull()
        if (s.contains(":")) {
            val parts = s.split(":")
            if (parts.size !in 2..3) return null
            val nums = parts.map { it.toDoubleOrNull() ?: return null }
            return when (nums.size) {
                2 -> nums[0] * 60.0 + nums[1]
                else -> nums[0] * 3600.0 + nums[1] * 60.0 + nums[2]
            }
        }
        val m = Regex("^(?:(\\d+(?:\\.\\d+)?)h)?(?:(\\d+(?:\\.\\d+)?)m)?(?:(\\d+(?:\\.\\d+)?)s)?$")
            .matchEntire(s) ?: return null
        if (m.value.isEmpty()) return null
        val h = m.groupValues[1].toDoubleOrNull() ?: 0.0
        val min = m.groupValues[2].toDoubleOrNull() ?: 0.0
        val sec = m.groupValues[3].toDoubleOrNull() ?: 0.0
        return h * 3600.0 + min * 60.0 + sec
    }

    /** Converts a numeric keypad entry into HH:MM:SS without requiring separators. */
    fun formatTimestampDigits(input: String): String {
        val digits = input.filter(Char::isDigit).takeLast(6)
        if (digits.isEmpty()) return ""
        val padded = digits.padStart(6, '0')
        return "${padded.substring(0, 2)}:${padded.substring(2, 4)}:${padded.substring(4, 6)}"
    }

    /** Compact label: 0:07, 12:34 or 1:23:45 (hours only when needed). */
    fun timeLabel(seconds: Double): String {
        val total = seconds.toLong().coerceAtLeast(0)
        return if (total < 3600) {
            String.format(Locale.US, "%d:%02d", total / 60, total % 60)
        } else {
            String.format(Locale.US, "%d:%02d:%02d", total / 3600, (total % 3600) / 60, total % 60)
        }
    }

    /**
     * Turns the player's start/end marks into a section. One mark is enough:
     * a lone start gets 30 s, a lone end gets the 15 s before it. Returns null
     * for an empty, reversed or out-of-range choice.
     */
    fun sectionFromMarks(
        startMark: Double?,
        endMark: Double?,
        duration: Double,
    ): Pair<Double, Double>? {
        if (startMark == null && endMark == null) return null
        if (startMark != null && endMark != null && endMark <= startMark) return null
        var start = startMark
        var end = endMark
        if (start == null && end != null) start = (end - 15.0).coerceAtLeast(0.0)
        if (end == null && start != null) {
            end = if (duration > start) duration.coerceAtMost(start + 30.0) else start + 30.0
        }
        if (start == null || end == null) return null
        if (duration > 0.0) end = end.coerceAtMost(duration)
        return if (end > start) start to end else null
    }

    /** One-decimal label for the live player position: 0:12.4 or 1:02:03.5. */
    fun preciseLabel(seconds: Double): String {
        val tenths = (seconds.coerceAtLeast(0.0) * 10.0).roundToLong()
        val hours = tenths / 36_000
        val minutes = (tenths % 36_000) / 600
        val wholeSeconds = (tenths % 600) / 10
        val fraction = tenths % 10
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, wholeSeconds, fraction)
        } else {
            String.format(Locale.US, "%d:%02d.%d", minutes, wholeSeconds, fraction)
        }
    }

    /**
     * Formats a stream of digits typed without colons, right-aligned like a
     * stopwatch: 7 -> 0:07, 1234 -> 12:34, 12345 -> 1:23:45. Values that
     * overflow seconds/minutes carry upward instead of showing 0:71.
     */
    fun typedClock(input: String): String {
        val digits = input.filter { it.isDigit() }.take(6)
        if (digits.isEmpty()) return ""
        val total = when (digits.length) {
            1, 2 -> digits.toLong()
            3, 4 -> digits.dropLast(2).toLong() * 60 + digits.takeLast(2).toLong()
            else -> digits.dropLast(4).toLong() * 3600 +
                digits.dropLast(2).takeLast(2).toLong() * 60 +
                digits.takeLast(2).toLong()
        }
        return timeLabel(total.toDouble())
    }

    /** HH:MM:SS used by yt-dlp sections and filenames. */
    fun clock(seconds: Double): String {
        val total = seconds.toLong().coerceAtLeast(0)
        return String.format(
            Locale.US, "%02d:%02d:%02d",
            total / 3600, (total % 3600) / 60, total % 60,
        )
    }

    fun longClock(seconds: Double): String {
        val totalMs = (seconds * 1000.0).roundToLong().coerceAtLeast(0)
        val ms = totalMs % 1000
        val total = totalMs / 1000
        return String.format(
            Locale.US, "%02d:%02d:%02d.%03d",
            total / 3600, (total % 3600) / 60, total % 60, ms,
        )
    }

    fun shortClock(seconds: Double): String {
        val total = seconds.toLong().coerceAtLeast(0)
        return String.format(
            Locale.US, "%02d:%02d:%02d",
            total / 3600, (total % 3600) / 60, total % 60,
        )
    }

    fun stamp(seconds: Double): String {
        val total = seconds.toLong().coerceAtLeast(0)
        return String.format(
            Locale.US, "%02d%02d%02d",
            total / 3600, (total % 3600) / 60, total % 60,
        )
    }

    /**
     * Converts a WebView Cookie header ("SID=...; HSID=...") into Netscape
     * cookie lines that yt-dlp can read. Malformed entries are skipped.
     */
    fun netscapeCookies(
        cookieHeader: String,
        domain: String,
        expiryEpochSec: Long,
    ): String {
        val cleanDomain = domain.trim().ifBlank { ".youtube.com" }
        val includeSubdomains = if (cleanDomain.startsWith(".")) "TRUE" else "FALSE"
        return cookieHeader.split(';').mapNotNull { part ->
            val trimmed = part.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val eq = trimmed.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val name = trimmed.substring(0, eq).trim()
            val value = trimmed.substring(eq + 1).trim()
            if (name.isEmpty()) return@mapNotNull null
            if ((name + value).any { it == '\t' || it == '\n' || it == '\r' }) {
                return@mapNotNull null
            }
            listOf(
                cleanDomain,
                includeSubdomains,
                "/",
                "TRUE",
                expiryEpochSec.toString(),
                name,
                value,
            ).joinToString("\t")
        }.joinToString("\n")
    }

    fun parseFfmpegTime(line: String): Double? {
        val m = Regex("time=(-?\\d+):(\\d+):(\\d+(?:\\.\\d+)?)").find(line) ?: return null
        val h = m.groupValues[1].toDoubleOrNull() ?: return null
        val min = m.groupValues[2].toDoubleOrNull() ?: return null
        val sec = m.groupValues[3].toDoubleOrNull() ?: return null
        return (h * 3600.0 + min * 60.0 + sec).coerceAtLeast(0.0)
    }

    fun slug(name: String): String {
        val cleaned = name
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('.', '_', '-')
            .take(80)
        return cleaned.ifBlank { "clip" }
    }

    fun bytes(size: Long): String {
        if (size < 1024) return "$size B"
        val kb = size / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun isoNow(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date())

    fun even(value: Int): Int = (value - (value % 2)).coerceAtLeast(2)

    /**
     * Centre crop rectangle for a preset. Returns null when no crop should be applied.
     * Custom width/height/x/y may be null; omitted values default to the full frame / centre.
     */
    fun cropRect(
        preset: CropPreset,
        srcW: Int,
        srcH: Int,
        customW: Int? = null,
        customH: Int? = null,
        customX: Int? = null,
        customY: Int? = null,
    ): CropRect? {
        if (srcW < 2 || srcH < 2 || preset == CropPreset.OFF) return null

        if (preset == CropPreset.CUSTOM) {
            var w = even((customW ?: srcW).coerceIn(2, srcW))
            var h = even((customH ?: srcH).coerceIn(2, srcH))
            if (w > srcW) w = even(srcW)
            if (h > srcH) h = even(srcH)
            if (w < 2 || h < 2) return null
            var x = customX ?: ((srcW - w) / 2)
            var y = customY ?: ((srcH - h) / 2)
            x = x.coerceIn(0, srcW - w)
            y = y.coerceIn(0, srcH - h)
            return CropRect(w, h, x, y)
        }

        val ratio = when (preset) {
            CropPreset.PORTRAIT -> 9.0 / 16.0
            CropPreset.SQUARE -> 1.0
            CropPreset.LANDSCAPE -> 16.0 / 9.0
            else -> return null
        }
        var w = srcW
        var h = (w / ratio).toInt()
        if (h > srcH) {
            h = srcH
            w = (h * ratio).toInt()
        }
        w = even(w)
        h = even(h)
        if (w < 2 || h < 2 || w > srcW || h > srcH) return null
        return CropRect(w, h, (srcW - w) / 2, (srcH - h) / 2)
    }

    fun uniqueFile(dir: File, name: String): File {
        dir.mkdirs()
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 2
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_$i$ext")
            i++
        }
        return candidate
    }

    fun relative(root: File, file: File): String {
        val prefix = root.absolutePath.trimEnd('/') + "/"
        val path = file.absolutePath
        return if (path.startsWith(prefix)) path.removePrefix(prefix) else path
    }
}
