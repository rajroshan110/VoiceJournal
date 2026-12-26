package dev.voicejournal.ui.journal.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.voicejournal.domain.model.JournalEntry
import kotlinx.coroutines.delay

/**
 * Pure helper that moves [fromEntryId] to the position of [toEntryId] only if both belong
 * to the same Pinned / All section. Returns the original list if no move should occur.
 */
internal fun moveEntryWithinSection(
    entries: List<JournalEntry>,
    fromEntryId: Long,
    toEntryId: Long,
    sectionIsPinned: Boolean
): List<JournalEntry> {
    if (fromEntryId == toEntryId) return entries
    val fromIndex = entries.indexOfFirst { it.id == fromEntryId }
    val toIndex = entries.indexOfFirst { it.id == toEntryId }
    if (fromIndex == -1 || toIndex == -1) return entries
    if (entries[fromIndex].isPinned != sectionIsPinned || entries[toIndex].isPinned != sectionIsPinned) {
        return entries
    }
    return entries.toMutableList().apply {
        val moved = removeAt(fromIndex)
        add(toIndex, moved)
    }
}

/**
 * Pure helper returning the final section index after moving an item at [originalIndex]
 * to sit before [insertBeforeIndex] within a section of size [sectionSize].
 */
internal fun resolveFinalSectionIndex(
    originalIndex: Int,
    insertBeforeIndex: Int,
    sectionSize: Int
): Int {
    if (sectionSize <= 1) return 0
    val adjusted = if (insertBeforeIndex > originalIndex) {
        insertBeforeIndex - 1
    } else {
        insertBeforeIndex
    }
    return adjusted.coerceIn(0, sectionSize - 1)
}

/**
 * Pure helper clamping the active section pixel bounds safely inside [viewportStart, viewportEnd].
 */
internal fun clampSectionBounds(
    minTop: Float,
    maxBottom: Float,
    viewportStart: Float,
    viewportEnd: Float
): Pair<Float, Float> {
    val safeMin = minTop.coerceIn(viewportStart, viewportEnd)
    val safeMax = maxBottom.coerceIn(safeMin, viewportEnd)
    return safeMin to safeMax
}

/**
 * Smooth linear edge ramp so auto-scroll engages immediately and stays identical in both
 * directions, capping at [maxSpeedPxPerSec] regardless of display refresh rate.
 */
internal fun computeEdgeScrollSpeed(
    normalizedDepth: Float,
    baseSpeedPxPerSec: Float,
    maxSpeedPxPerSec: Float
): Float {
    val d = normalizedDepth.coerceIn(0f, 1.5f)
    if (d <= 0f) return 0f
    return if (d <= 1f) {
        baseSpeedPxPerSec * d
    } else {
        val extra = (d - 1f) / 0.5f
        baseSpeedPxPerSec + (maxSpeedPxPerSec - baseSpeedPxPerSec) * extra
    }
}

data class HandleHitTarget(
    val entryId: Long,
    val isPinned: Boolean,
    val boundsInRoot: Rect
)

/**
 * Symmetrical, jitter-free reorder state for variable-height LazyColumn items.
 *
 * The LazyColumn list order never mutates while dragging — eliminating white holes,
 * firstVisibleItemIndex jumps, requestScrollToItem fights, and animateItem collisions.
 * A floating overlay card tracks the fingertip, a crisp insertion line shows the exact
 * drop slot within the active Pinned/All section, and the single reorder commits on release.
 */
@Stable
class JournalReorderState(
    private val listState: LazyListState,
    private val hapticFeedback: HapticFeedback,
    private val edgeThresholdPx: Float,
    private val baseScrollSpeedPxPerSec: Float,
    private val maxScrollSpeedPxPerSec: Float,
    private val handleHitSlopPx: Float,
    private val bottomClearancePx: Float = 0f,
    private val onCommitOrder: (isPinnedSection: Boolean, orderedEntryIds: List<Long>) -> Unit
) {
    var draggedEntryId by mutableStateOf<Long?>(null)
        private set

    var draggedSectionPinned by mutableStateOf<Boolean?>(null)
        private set

    /** True while holding down on a drag handle before drag activates. */
    var isPendingHandleHold by mutableStateOf(false)

    /** Live Y coordinate (in list viewport coords) where the insertion line renders, or null if unchanged. */
    var dropIndicatorY by mutableStateOf<Float?>(null)
        private set

    /** Signed auto-scroll speed in px/sec (negative = up, positive = down). */
    var autoScrollVelocityPxPerSec by mutableFloatStateOf(0f)
        private set

    private var lastPointerRootY by mutableFloatStateOf(0f)
    private var grabOffsetInItemPx by mutableFloatStateOf(0f)
    private var draggedItemHeightPx by mutableFloatStateOf(0f)
    private var listViewportRootTop by mutableFloatStateOf(0f)
    private var listViewportRootBottom by mutableFloatStateOf(0f)

    private var frozenEntries by mutableStateOf<List<JournalEntry>?>(null)
    private var targetSectionIndex: Int? = null
    private var lastHapticTargetIndex: Int? = null
    private var consecutiveZeroScrollFrames: Int = 0

    internal var pendingCommit by mutableStateOf<Pair<Boolean, List<Long>>?>(null)
        private set
    private var pendingPreviewEntries by mutableStateOf<List<JournalEntry>?>(null)

    private val handleBounds = HashMap<Long, HandleHitTarget>()

    val isDragging: Boolean
        get() = draggedEntryId != null

    fun registerHandleBounds(entryId: Long, isPinned: Boolean, boundsInRoot: Rect) {
        handleBounds[entryId] = HandleHitTarget(entryId, isPinned, boundsInRoot)
    }

    fun unregisterHandleBounds(entryId: Long) {
        handleBounds.remove(entryId)
    }

    fun updateListViewportBounds(rootTop: Float, rootBottom: Float) {
        listViewportRootTop = rootTop
        listViewportRootBottom = rootBottom
    }

    fun findHitHandle(rootX: Float, rootY: Float): HandleHitTarget? {
        if (listViewportRootBottom > listViewportRootTop &&
            (rootY < listViewportRootTop || rootY > listViewportRootBottom)
        ) {
            return null
        }
        return handleBounds.values.firstOrNull { target ->
            val b = target.boundsInRoot
            rootX >= b.left - handleHitSlopPx &&
                rootX <= b.right + handleHitSlopPx &&
                rootY >= b.top - handleHitSlopPx &&
                rootY <= b.bottom + handleHitSlopPx
        }
    }

    fun displayEntries(sourceEntries: List<JournalEntry>): List<JournalEntry> {
        val pending = pendingCommit
        if (pending != null) {
            val sourceSectionIds = sourceEntries.filter { it.isPinned == pending.first }.map { it.id }
            val membershipChanged = sourceSectionIds.toSet() != pending.second.toSet()
            if (sourceSectionIds == pending.second || membershipChanged) {
                pendingCommit = null
                pendingPreviewEntries = null
                return sourceEntries
            }
            return pendingPreviewEntries ?: sourceEntries
        }
        return frozenEntries ?: sourceEntries
    }

    internal fun clearPendingCommit() {
        if (!isDragging && pendingCommit != null) {
            pendingCommit = null
            pendingPreviewEntries = null
        }
    }

    fun startDrag(entryId: Long, isPinned: Boolean, currentEntries: List<JournalEntry>, pointerRootY: Float) {
        if (currentEntries.none { it.id == entryId }) return
        val draggedInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "entry_$entryId" }
        val pointerInList = if (listViewportRootBottom > listViewportRootTop) {
            pointerRootY - listViewportRootTop
        } else {
            pointerRootY
        }
        grabOffsetInItemPx = if (draggedInfo != null) {
            (pointerInList - draggedInfo.offset).coerceIn(0f, draggedInfo.size.toFloat())
        } else {
            0f
        }
        draggedItemHeightPx = draggedInfo?.size?.toFloat() ?: 0f

        frozenEntries = currentEntries.toList()
        draggedEntryId = entryId
        draggedSectionPinned = isPinned
        isPendingHandleHold = false
        lastPointerRootY = pointerRootY
        dropIndicatorY = null
        targetSectionIndex = null
        lastHapticTargetIndex = null
        autoScrollVelocityPxPerSec = 0f
        consecutiveZeroScrollFrames = 0
        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun updatePointerPosition(pointerRootY: Float) {
        if (!isDragging) return
        lastPointerRootY = pointerRootY
        updateDropTargetAndAutoScroll()
    }

    /**
     * Exact Y translation for the floating overlay card above LazyColumn,
     * clamped strictly within the active Pinned / All section bounds.
     */
    fun overlayTranslationY(entryId: Long, measuredHeightPx: Int): Float {
        if (draggedEntryId != entryId) return 0f
        val layoutInfo = listState.layoutInfo
        val itemSize = if (measuredHeightPx > 0) measuredHeightPx else draggedItemHeightPx.toInt()
        val pointerInList = if (listViewportRootBottom > listViewportRootTop) {
            lastPointerRootY - listViewportRootTop
        } else {
            lastPointerRootY
        }
        val rawTop = pointerInList - grabOffsetInItemPx
        val (sectionMinTop, sectionMaxBottom) = computeSectionPixelBounds(
            layoutInfo = layoutInfo,
            sectionPinned = draggedSectionPinned,
            entries = frozenEntries
        )
        val effectiveVpEnd = (layoutInfo.viewportEndOffset.toFloat() - bottomClearancePx)
            .coerceAtLeast(sectionMinTop)
        val minTop = sectionMinTop.coerceAtLeast(layoutInfo.viewportStartOffset.toFloat())
        val maxTop = (sectionMaxBottom.coerceAtMost(effectiveVpEnd) - itemSize).coerceAtLeast(minTop)
        return rawTop.coerceIn(minTop, maxTop)
    }

    fun endDrag() {
        val activeId = draggedEntryId
        val sectionPinned = draggedSectionPinned
        val entries = frozenEntries
        val finalIdx = targetSectionIndex

        if (activeId != null && sectionPinned != null && entries != null && finalIdx != null) {
            val sectionEntries = entries.filter { it.isPinned == sectionPinned }
            val originalIdx = sectionEntries.indexOfFirst { it.id == activeId }
            if (originalIdx != -1 && finalIdx != originalIdx && sectionEntries.size >= 2) {
                val reorderedSection = sectionEntries.toMutableList().apply {
                    val moved = removeAt(originalIdx)
                    add(finalIdx.coerceIn(0, lastIndex), moved)
                }
                val newOrderIds = reorderedSection.map { it.id }
                val pinnedList = if (sectionPinned) reorderedSection else entries.filter { it.isPinned }
                val allList = if (!sectionPinned) reorderedSection else entries.filterNot { it.isPinned }
                pendingPreviewEntries = pinnedList + allList
                pendingCommit = sectionPinned to newOrderIds
                clearActiveDragFields()
                onCommitOrder(sectionPinned, newOrderIds)
                return
            }
        }
        reset()
    }

    fun cancelDrag() {
        reset()
    }

    internal suspend fun performAutoScrollStep(dtSeconds: Float) {
        val velocityPxPerSec = autoScrollVelocityPxPerSec
        if (velocityPxPerSec == 0f || dtSeconds <= 0f || !isDragging) return
        val consumed = listState.scrollBy(velocityPxPerSec * dtSeconds)
        if (consumed == 0f) {
            consecutiveZeroScrollFrames++
            if (consecutiveZeroScrollFrames >= 3) {
                autoScrollVelocityPxPerSec = 0f
                consecutiveZeroScrollFrames = 0
                return
            }
        } else {
            consecutiveZeroScrollFrames = 0
        }
        updateDropTargetAndAutoScroll()
    }

    private fun updateDropTargetAndAutoScroll() {
        val activeId = draggedEntryId ?: return
        val sectionPinned = draggedSectionPinned ?: return
        val entries = frozenEntries ?: return
        val layoutInfo = listState.layoutInfo

        val sectionEntries = entries.filter { it.isPinned == sectionPinned }
        val sectionIndexById = sectionEntries.withIndex().associate { (idx, entry) -> entry.id to idx }
        val originalIdx = sectionIndexById[activeId]

        if (originalIdx != null && sectionEntries.size >= 2) {
            val (sectionMinTop, sectionMaxBottom) = computeSectionPixelBounds(layoutInfo, sectionPinned, entries)
            val pointerInList = if (listViewportRootBottom > listViewportRootTop) {
                lastPointerRootY - listViewportRootTop
            } else {
                lastPointerRootY
            }
            val cursorY = pointerInList.coerceIn(sectionMinTop, sectionMaxBottom)

            val visibleSectionItems = layoutInfo.visibleItemsInfo.mapNotNull { info ->
                val key = info.key as? String ?: return@mapNotNull null
                if (!key.startsWith("entry_")) return@mapNotNull null
                val id = key.removePrefix("entry_").toLongOrNull() ?: return@mapNotNull null
                val secIdx = sectionIndexById[id] ?: return@mapNotNull null
                Triple(secIdx, info.offset.toFloat(), info.size.toFloat())
            }.sortedBy { it.first }

            if (visibleSectionItems.isNotEmpty()) {
                val chosenBefore = visibleSectionItems.firstOrNull { (_, top, size) ->
                    cursorY < (top + size / 2f)
                }
                val insertBeforeIdx: Int
                val lineY: Float
                if (chosenBefore != null) {
                    insertBeforeIdx = chosenBefore.first
                    lineY = chosenBefore.second
                } else {
                    val last = visibleSectionItems.last()
                    insertBeforeIdx = last.first + 1
                    lineY = last.second + last.third
                }

                val finalIdx = resolveFinalSectionIndex(originalIdx, insertBeforeIdx, sectionEntries.size)
                if (finalIdx == originalIdx) {
                    targetSectionIndex = null
                    dropIndicatorY = null
                } else {
                    targetSectionIndex = finalIdx
                    dropIndicatorY = lineY.coerceIn(sectionMinTop, sectionMaxBottom)
                    if (lastHapticTargetIndex != finalIdx) {
                        lastHapticTargetIndex = finalIdx
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
        }

        autoScrollVelocityPxPerSec = computeAutoScrollVelocity(layoutInfo, sectionPinned, entries)
    }

    private fun computeSectionPixelBounds(
        layoutInfo: LazyListLayoutInfo,
        sectionPinned: Boolean?,
        entries: List<JournalEntry>?
    ): Pair<Float, Float> {
        val vpStart = layoutInfo.viewportStartOffset.toFloat()
        val vpEnd = (layoutInfo.viewportEndOffset.toFloat() - bottomClearancePx).coerceAtLeast(vpStart)
        if (sectionPinned == null) return vpStart to vpEnd

        val visible = layoutInfo.visibleItemsInfo
        val ownHeaderKey = if (sectionPinned) "hdr_Pinned" else "hdr_All"
        val ownHeader = visible.firstOrNull { it.key == ownHeaderKey }
        val minTop = if (ownHeader != null) {
            (ownHeader.offset + ownHeader.size).toFloat().coerceAtLeast(vpStart)
        } else {
            vpStart
        }

        val maxBottom = if (sectionPinned) {
            val allHeader = visible.firstOrNull { it.key == "hdr_All" }
            if (allHeader != null) {
                allHeader.offset.toFloat().coerceAtMost(vpEnd)
            } else {
                val lastPinnedId = entries?.lastOrNull { it.isPinned }?.id
                val lastPinnedInfo = lastPinnedId?.let { id -> visible.firstOrNull { it.key == "entry_$id" } }
                if (lastPinnedInfo != null) {
                    (lastPinnedInfo.offset + lastPinnedInfo.size).toFloat().coerceAtMost(vpEnd)
                } else {
                    vpEnd
                }
            }
        } else {
            val lastAllId = entries?.lastOrNull { !it.isPinned }?.id
            val lastAllInfo = lastAllId?.let { id -> visible.firstOrNull { it.key == "entry_$id" } }
            if (lastAllInfo != null) {
                (lastAllInfo.offset + lastAllInfo.size).toFloat().coerceAtMost(vpEnd)
            } else {
                vpEnd
            }
        }

        return clampSectionBounds(minTop, maxBottom, vpStart, vpEnd)
    }

    private fun isAtSectionTopBoundary(
        layoutInfo: LazyListLayoutInfo,
        sectionPinned: Boolean,
        entries: List<JournalEntry>
    ): Boolean {
        val vpStart = layoutInfo.viewportStartOffset
        val visible = layoutInfo.visibleItemsInfo
        val ownHeaderKey = if (sectionPinned) "hdr_Pinned" else "hdr_All"
        val ownHeader = visible.firstOrNull { it.key == ownHeaderKey }
        if (ownHeader != null && ownHeader.offset >= vpStart) {
            return true
        }
        val firstSectionId = entries.firstOrNull { it.isPinned == sectionPinned }?.id ?: return true
        val firstInfo = visible.firstOrNull { it.key == "entry_$firstSectionId" } ?: return false
        return firstInfo.offset >= vpStart
    }

    private fun isAtSectionBottomBoundary(
        layoutInfo: LazyListLayoutInfo,
        sectionPinned: Boolean,
        entries: List<JournalEntry>
    ): Boolean {
        val effectiveVpEnd = (layoutInfo.viewportEndOffset - bottomClearancePx.toInt())
            .coerceAtLeast(layoutInfo.viewportStartOffset)
        val visible = layoutInfo.visibleItemsInfo
        if (sectionPinned) {
            val allHeader = visible.firstOrNull { it.key == "hdr_All" }
            if (allHeader != null && allHeader.offset <= effectiveVpEnd) {
                return true
            }
        }
        val lastSectionId = entries.lastOrNull { it.isPinned == sectionPinned }?.id ?: return true
        val lastInfo = visible.firstOrNull { it.key == "entry_$lastSectionId" } ?: return false
        return (lastInfo.offset + lastInfo.size) <= effectiveVpEnd
    }

    private fun computeAutoScrollVelocity(
        layoutInfo: LazyListLayoutInfo,
        sectionPinned: Boolean,
        entries: List<JournalEntry>
    ): Float {
        if (listViewportRootBottom <= listViewportRootTop) return 0f
        val topEdge = listViewportRootTop + edgeThresholdPx
        val effectiveRootBottom = (listViewportRootBottom - bottomClearancePx).coerceAtLeast(listViewportRootTop)
        val bottomEdge = (effectiveRootBottom - edgeThresholdPx).coerceAtLeast(topEdge)

        val rawVelocity = when {
            lastPointerRootY < topEdge -> {
                val depth = ((topEdge - lastPointerRootY) / edgeThresholdPx).coerceIn(0f, 1.5f)
                -computeEdgeScrollSpeed(depth, baseScrollSpeedPxPerSec, maxScrollSpeedPxPerSec)
            }
            lastPointerRootY > bottomEdge -> {
                val depth = ((lastPointerRootY - bottomEdge) / edgeThresholdPx).coerceIn(0f, 1.5f)
                computeEdgeScrollSpeed(depth, baseScrollSpeedPxPerSec, maxScrollSpeedPxPerSec)
            }
            else -> 0f
        }

        if (rawVelocity < 0f && isAtSectionTopBoundary(layoutInfo, sectionPinned, entries)) {
            return 0f
        }
        if (rawVelocity > 0f && isAtSectionBottomBoundary(layoutInfo, sectionPinned, entries)) {
            return 0f
        }
        return rawVelocity
    }

    private fun clearActiveDragFields() {
        draggedEntryId = null
        draggedSectionPinned = null
        isPendingHandleHold = false
        dropIndicatorY = null
        targetSectionIndex = null
        lastHapticTargetIndex = null
        autoScrollVelocityPxPerSec = 0f
        grabOffsetInItemPx = 0f
        draggedItemHeightPx = 0f
        frozenEntries = null
        consecutiveZeroScrollFrames = 0
    }

    private fun reset() {
        clearActiveDragFields()
        pendingCommit = null
        pendingPreviewEntries = null
    }
}

@Composable
fun rememberJournalReorderState(
    listState: LazyListState,
    bottomClearanceDp: Dp = 0.dp,
    onCommitOrder: (isPinnedSection: Boolean, orderedEntryIds: List<Long>) -> Unit
): JournalReorderState {
    val hapticFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestCommit by rememberUpdatedState(onCommitOrder)
    val edgeThresholdPx = with(density) { 88.dp.toPx() }
    val baseScrollSpeedPxPerSec = with(density) { 680.dp.toPx() }
    val maxScrollSpeedPxPerSec = with(density) { 1150.dp.toPx() }
    val handleHitSlopPx = with(density) { 6.dp.toPx() }
    val bottomClearancePx = with(density) { bottomClearanceDp.toPx() }

    val state = remember(
        listState,
        hapticFeedback,
        edgeThresholdPx,
        baseScrollSpeedPxPerSec,
        maxScrollSpeedPxPerSec,
        handleHitSlopPx,
        bottomClearancePx
    ) {
        JournalReorderState(
            listState = listState,
            hapticFeedback = hapticFeedback,
            edgeThresholdPx = edgeThresholdPx,
            baseScrollSpeedPxPerSec = baseScrollSpeedPxPerSec,
            maxScrollSpeedPxPerSec = maxScrollSpeedPxPerSec,
            handleHitSlopPx = handleHitSlopPx,
            bottomClearancePx = bottomClearancePx,
            onCommitOrder = { isPinned, ids -> latestCommit(isPinned, ids) }
        )
    }

    val isAutoScrolling = state.isDragging && state.autoScrollVelocityPxPerSec != 0f
    LaunchedEffect(isAutoScrolling) {
        var lastFrameNanos = 0L
        while (state.isDragging && state.autoScrollVelocityPxPerSec != 0f) {
            val frameNanos = withFrameNanos { it }
            val dtSeconds = if (lastFrameNanos == 0L) {
                1f / 60f
            } else {
                ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            }
            lastFrameNanos = frameNanos
            state.performAutoScrollStep(dtSeconds)
        }
    }

    LaunchedEffect(state.pendingCommit) {
        if (state.pendingCommit != null) {
            delay(500L)
            state.clearPendingCommit()
        }
    }

    return state
}
