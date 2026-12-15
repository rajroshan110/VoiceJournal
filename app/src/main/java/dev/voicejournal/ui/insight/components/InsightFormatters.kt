package dev.voicejournal.ui.insight.components

import android.provider.Settings
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FULL_DATE_FORMATTER = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

/**
 * Formats a duration in milliseconds into a concise human-readable string (e.g. "45s", "12m", "1h 15m").
 */
fun formatCompactDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
    if (totalSeconds < 60L) {
        return "${totalSeconds}s"
    }
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${totalMinutes}m"
    }
}

/**
 * Formats a day's total duration for chart inspection readouts (e.g. "4m 20s", "45s").
 */
fun formatDetailedDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
    if (totalSeconds <= 0L) return "0s"
    if (totalSeconds < 60L) return "${totalSeconds}s"
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val hours = minutes / 60L
    val remMinutes = minutes % 60L
    return when {
        hours > 0L && remMinutes > 0L -> "${hours}h ${remMinutes}m"
        hours > 0L -> "${hours}h"
        seconds > 0L -> "${minutes}m ${seconds}s"
        else -> "${minutes}m"
    }
}

fun formatEntryCount(count: Int): String = if (count == 1) "1 entry" else "$count entries"

fun formatReflectionCount(count: Int): String = if (count == 1) "reflection" else "reflections"

fun formatDayCount(days: Int): String = if (days == 1) "1-day" else "$days-day"

fun formatInspectDate(date: LocalDate): String = date.format(FULL_DATE_FORMATTER)

@Composable
fun rememberIsReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Shared tap-to-toggle and long-press-drag scrub gesture for slot-based charts.
 * Using long-press drag avoids stealing quick horizontal swipes from parent HorizontalPager.
 */
fun Modifier.chartSlotInspection(
    key: Any?,
    slotCount: Int,
    leftMarginPx: Float = 0f,
    selectedIndex: Int?,
    haptics: HapticFeedback,
    onSelect: (Int?) -> Unit
): Modifier {
    if (slotCount <= 0) return this

    fun indexForX(totalWidthPx: Float, x: Float): Int {
        val chartWidth = (totalWidthPx - leftMarginPx).coerceAtLeast(1f)
        val relX = (x - leftMarginPx).coerceIn(0f, chartWidth)
        val slotWidth = chartWidth / slotCount
        return (relX / slotWidth).toInt().coerceIn(0, slotCount - 1)
    }

    return this
        .pointerInput(key, slotCount, leftMarginPx, selectedIndex) {
            detectTapGestures { offset ->
                val tapped = indexForX(size.width.toFloat(), offset.x)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(if (selectedIndex == tapped) null else tapped)
            }
        }
        .pointerInput(key, slotCount, leftMarginPx) {
            var lastEmitted: Int? = null
            detectDragGesturesAfterLongPress(
                onDragStart = { offset ->
                    val idx = indexForX(size.width.toFloat(), offset.x)
                    lastEmitted = idx
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelect(idx)
                },
                onDrag = { change, _ ->
                    change.consume()
                    val idx = indexForX(size.width.toFloat(), change.position.x)
                    if (lastEmitted != idx) {
                        lastEmitted = idx
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    }
                }
            )
        }
}
