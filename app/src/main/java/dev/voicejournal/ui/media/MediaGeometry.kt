package dev.voicejournal.ui.media

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/**
 * Pure geometry math for fitted-image zoom, focal-point double-tap,
 * and edge-clamped panning. Kept free of Android framework state so
 * every boundary condition is unit-testable.
 */
object MediaGeometry {

    fun computeFittedImageSize(
        containerSize: Size,
        intrinsicWidth: Float,
        intrinsicHeight: Float
    ): Size {
        if (containerSize.width <= 0f || containerSize.height <= 0f) return Size.Zero
        if (intrinsicWidth <= 0f || intrinsicHeight <= 0f) return containerSize

        val containerAspect = containerSize.width / containerSize.height
        val imageAspect = intrinsicWidth / intrinsicHeight

        return if (imageAspect > containerAspect) {
            Size(
                width = containerSize.width,
                height = containerSize.width / imageAspect
            )
        } else {
            Size(
                width = containerSize.height * imageAspect,
                height = containerSize.height
            )
        }
    }

    fun computeMaxPanOffset(
        containerSize: Size,
        fittedImageSize: Size,
        scale: Float
    ): Offset {
        if (scale <= 1f || containerSize.width <= 0f || containerSize.height <= 0f) {
            return Offset.Zero
        }
        val scaledWidth = fittedImageSize.width * scale
        val scaledHeight = fittedImageSize.height * scale
        val maxX = ((scaledWidth - containerSize.width) / 2f).coerceAtLeast(0f)
        val maxY = ((scaledHeight - containerSize.height) / 2f).coerceAtLeast(0f)
        return Offset(maxX, maxY)
    }

    fun clampPanOffset(
        offset: Offset,
        containerSize: Size,
        fittedImageSize: Size,
        scale: Float
    ): Offset {
        val maxPan = computeMaxPanOffset(containerSize, fittedImageSize, scale)
        return Offset(
            x = offset.x.coerceIn(-maxPan.x, maxPan.x),
            y = offset.y.coerceIn(-maxPan.y, maxPan.y)
        )
    }

    /**
     * Computes the pan translation so zooming from `1f` to [targetScale] keeps
     * the user's [tapPosition] centered under their finger while clamping to
     * the fitted image edges.
     */
    fun computeDoubleTapOffset(
        tapPosition: Offset,
        containerSize: Size,
        fittedImageSize: Size,
        targetScale: Float
    ): Offset {
        if (targetScale <= 1f || containerSize.width <= 0f || containerSize.height <= 0f) {
            return Offset.Zero
        }
        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
        val rawOffset = (center - tapPosition) * (targetScale - 1f)
        return clampPanOffset(rawOffset, containerSize, fittedImageSize, targetScale)
    }

    fun computeDismissScrimAlpha(
        dragOffsetY: Float,
        dismissThresholdPx: Float,
        baseAlpha: Float = 0.96f,
        minAlpha: Float = 0.25f
    ): Float {
        if (dismissThresholdPx <= 0f) return baseAlpha
        val progress = (kotlin.math.abs(dragOffsetY) / (dismissThresholdPx * 2.2f)).coerceIn(0f, 1f)
        return baseAlpha - (baseAlpha - minAlpha) * progress
    }

    fun computeDismissScale(
        dragOffsetY: Float,
        dismissThresholdPx: Float,
        minScale: Float = 0.86f
    ): Float {
        if (dismissThresholdPx <= 0f) return 1f
        val progress = (kotlin.math.abs(dragOffsetY) / (dismissThresholdPx * 2.5f)).coerceIn(0f, 1f)
        return 1f - (1f - minScale) * progress
    }
}
