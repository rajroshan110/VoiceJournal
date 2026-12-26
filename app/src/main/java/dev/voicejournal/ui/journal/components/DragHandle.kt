package dev.voicejournal.ui.journal.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.theme.AppTheme

private fun createDragHandleIcon(tintColor: Color): ImageVector {
    return ImageVector.Builder(
        name = "DragIndicator",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        val centers = listOf(
            9f to 6f, 15f to 6f,
            9f to 12f, 15f to 12f,
            9f to 18f, 15f to 18f
        )
        val r = 1.6f
        centers.forEach { (cx, cy) ->
            path(fill = SolidColor(tintColor)) {
                moveTo(cx - r, cy)
                arcTo(r, r, 0f, true, true, cx + r, cy)
                arcTo(r, r, 0f, true, true, cx - r, cy)
                close()
            }
        }
    }.build()
}

/**
 * Pure visual drag indicator that reports its root bounds to [reorderState].
 * Drag gestures are captured by the persistent outer container in JournalScreen
 * so scrolling, header buttons, or off-screen row recycling never cancel an active drag.
 */
@Composable
fun NoteDragHandle(
    entryId: Long,
    isPinned: Boolean,
    isDragging: Boolean,
    reorderState: JournalReorderState,
    registerBounds: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val tint = if (isDragging) colors.primary else colors.textSecondary.copy(alpha = 0.72f)
    val icon = remember(tint) { createDragHandleIcon(tint) }

    if (registerBounds) {
        DisposableEffect(entryId, reorderState) {
            onDispose {
                reorderState.unregisterHandleBounds(entryId)
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 28.dp, height = 24.dp)
            .semantics { contentDescription = "Drag to reorder note" }
            .then(
                if (registerBounds) {
                    Modifier.onGloballyPositioned { coordinates ->
                        if (coordinates.isAttached) {
                            reorderState.registerHandleBounds(
                                entryId = entryId,
                                isPinned = isPinned,
                                boundsInRoot = coordinates.boundsInRoot()
                            )
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}
