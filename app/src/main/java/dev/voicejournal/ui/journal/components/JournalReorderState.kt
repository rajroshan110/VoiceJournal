package dev.voicejournal.ui.journal.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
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

data class HandleHitTarget(
    val entryId: Long,
    val isPinned: Boolean,
    val boundsInRoot: Rect
)

@Stable
class JournalReorderState(
    private val listState: LazyListState,
    private val hapticFeedback: HapticFeedback,
    private val edgeThresholdPx: Float,
    private val maxScrollPerFramePx: Float,
    private val handleHitSlopPx: Float,
    private val onCommitOrder: (isPinnedSection: Boolean, orderedEntryIds: List<Long>) -> Unit
) {
    var draggedEntryId by mutableStateOf<Long?>(null)
        private set

    var draggedSectionPinned by mutableStateOf<Boolean?>(null)
        private set

    /** True while the user is holding down on a drag handle before drag activates. */
    var isPendingHandleHold by mutableStateOf(false)

    var autoScrollVelocityPx by mutableFloatStateOf(0f)
        private set

    private var lastPointerRootY by mutableFloatStateOf(0f)
    private var grabOffsetInItemPx by mutableFloatStateOf(0f)
    private var listViewportRootTop by mutableFloatStateOf(0f)
    private var listViewportRootBottom by mutableFloatStateOf(0f)

    private var workingEntries by mutableStateOf<List<JournalEntry>?>(null)
    private var initialSectionIds: List<Long> = emptyList()
    internal var pendingCommit by mutableStateOf<Pair<Boolean, List<Long>>?>(null)
        private set

    private val handleBounds = HashMap<Long, HandleHitTarget>()
    private var lastSwapTargetId: Long? = null
    private var lastSwapTimestampNanos: Long = 0L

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
                workingEntries = null
                return sourceEntries
            }
        }
        return workingEntries ?: sourceEntries
    }

    internal fun clearPendingCommit() {
        if (!isDragging && pendingCommit != null) {
            pendingCommit = null
            workingEntries = null
        }
    }

    fun startDrag(entryId: Long, isPinned: Boolean, currentEntries: List<JournalEntry>, pointerRootY: Float) {
        if (currentEntries.none { it.id == entryId }) return
        val activeKey = "entry_$entryId"
        val draggedInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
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

        workingEntries = currentEntries.toList()
        initialSectionIds = currentEntries.filter { it.isPinned == isPinned }.map { it.id }
        draggedEntryId = entryId
        draggedSectionPinned = isPinned
        isPendingHandleHold = false
        lastPointerRootY = pointerRootY
        autoScrollVelocityPx = 0f
        lastSwapTargetId = null
        lastSwapTimestampNanos = 0L
        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun updatePointerPosition(pointerRootY: Float) {
        val activeId = draggedEntryId ?: return
        val sectionPinned = draggedSectionPinned ?: return
        val entries = workingEntries ?: return

        lastPointerRootY = pointerRootY
        trySwapAndUpdateAutoScroll(activeId, sectionPinned, entries)
    }

    /**
     * Computes exact vertical translation anchored directly to the live fingertip position.
     * Read inside `graphicsLayer { ... }` so it stays locked to the finger even across
     * variable-height swaps, LazyColumn anchor shifts, and auto-scrolling with zero drift.
     */
    fun translationYFor(entryId: Long): Float {
        if (draggedEntryId != entryId) return 0f
        val layoutInfo = listState.layoutInfo
        val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == "entry_$entryId" }
            ?: return 0f
        val desiredTop = desiredVisualTop(layoutInfo, draggedInfo.size)
        return desiredTop - draggedInfo.offset.toFloat()
    }

    private fun desiredVisualTop(
        layoutInfo: LazyListLayoutInfo,
        itemSize: Int,
        sectionPinned: Boolean? = draggedSectionPinned,
        entries: List<JournalEntry>? = workingEntries
    ): Float {
        val pointerInList = if (listViewportRootBottom > listViewportRootTop) {
            lastPointerRootY - listViewportRootTop
        } else {
            lastPointerRootY
        }
        val rawTop = pointerInList - grabOffsetInItemPx
        val (sectionMinTop, sectionMaxBottom) = computeSectionPixelBounds(
            layoutInfo = layoutInfo,
            sectionPinned = sectionPinned,
            entries = entries
        )
        val minTop = sectionMinTop.coerceAtLeast(layoutInfo.viewportStartOffset.toFloat())
        val maxTop = (sectionMaxBottom.coerceAtMost(layoutInfo.viewportEndOffset.toFloat()) - itemSize).coerceAtLeast(minTop)
        return rawTop.coerceIn(minTop, maxTop)
    }

    private fun computeSectionPixelBounds(
        layoutInfo: LazyListLayoutInfo,
        sectionPinned: Boolean?,
        entries: List<JournalEntry>?
    ): Pair<Float, Float> {
        val vpStart = layoutInfo.viewportStartOffset.toFloat()
        val vpEnd = layoutInfo.viewportEndOffset.toFloat()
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

    fun endDrag() {
        val sectionPinned = draggedSectionPinned
        val finalEntries = workingEntries
        if (sectionPinned != null && finalEntries != null) {
            val finalSectionIds = finalEntries.filter { it.isPinned == sectionPinned }.map { it.id }
            if (finalSectionIds.size >= 2 && finalSectionIds != initialSectionIds) {
                pendingCommit = sectionPinned to finalSectionIds
                draggedEntryId = null
                draggedSectionPinned = null
                isPendingHandleHold = false
                autoScrollVelocityPx = 0f
                initialSectionIds = emptyList()
                lastSwapTargetId = null
                lastSwapTimestampNanos = 0L
                onCommitOrder(sectionPinned, finalSectionIds)
                return
            }
        }
        reset()
    }

    fun cancelDrag() {
        reset()
    }

    internal suspend fun performAutoScrollStep() {
        val velocity = autoScrollVelocityPx
        if (velocity == 0f || !isDragging) return
        val consumed = listState.scrollBy(velocity)
        if (consumed != 0f) {
            val activeId = draggedEntryId ?: return
            val sectionPinned = draggedSectionPinned ?: return
            val entries = workingEntries ?: return
            trySwapAndUpdateAutoScroll(activeId, sectionPinned, entries)
        } else {
            autoScrollVelocityPx = 0f
        }
    }

    private fun trySwapAndUpdateAutoScroll(
        activeId: Long,
        sectionPinned: Boolean,
        entries: List<JournalEntry>
    ) {
        val layoutInfo = listState.layoutInfo
        val entriesById = entries.associateBy { it.id }
        val activeKey = "entry_$activeId"
        val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey }
        val hasViewportBounds = listViewportRootBottom > listViewportRootTop
        val pointerYInList = if (hasViewportBounds) {
            (lastPointerRootY - listViewportRootTop).coerceIn(
                layoutInfo.viewportStartOffset.toFloat(),
                layoutInfo.viewportEndOffset.toFloat()
            )
        } else {
            null
        }

        if (draggedInfo != null) {
            val desiredTop = desiredVisualTop(layoutInfo, draggedInfo.size)
            val desiredCenter = desiredTop + draggedInfo.size / 2f
            val targetInfo = findSwapTarget(
                visibleItems = layoutInfo.visibleItemsInfo,
                draggedInfo = draggedInfo,
                desiredCenter = desiredCenter,
                sectionPinned = sectionPinned,
                entriesById = entriesById
            )

            if (targetInfo != null) {
                val targetId = (targetInfo.key as String).removePrefix("entry_").toLongOrNull()
                val nowNanos = System.nanoTime()
                val isImmediateReverse = targetId == lastSwapTargetId && (nowNanos - lastSwapTimestampNanos) < 200_000_000L
                if (targetId != null && !isImmediateReverse) {
                    val fromIdx = entries.indexOfFirst { it.id == activeId }
                    val toIdx = entries.indexOfFirst { it.id == targetId }
                    val movingDown = targetInfo.index > draggedInfo.index
                    val orderConsistent = fromIdx != -1 && toIdx != -1 &&
                        ((movingDown && toIdx > fromIdx) || (!movingDown && toIdx < fromIdx))
                    if (orderConsistent) {
                        val updated = moveEntryWithinSection(
                            entries = entries,
                            fromEntryId = activeId,
                            toEntryId = targetId,
                            sectionIsPinned = sectionPinned
                        )
                        if (updated !== entries) {
                            workingEntries = updated
                            lastSwapTargetId = targetId
                            lastSwapTimestampNanos = nowNanos
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            }
        } else if (pointerYInList != null) {
            val fallbackTarget = findOffscreenSwapTarget(
                visibleItems = layoutInfo.visibleItemsInfo,
                sectionPinned = sectionPinned,
                entriesById = entriesById,
                scrollingUp = autoScrollVelocityPx < 0f || pointerYInList < (layoutInfo.viewportEndOffset / 2f)
            )
            if (fallbackTarget != null) {
                val targetId = (fallbackTarget.key as String).removePrefix("entry_").toLongOrNull()
                if (targetId != null && targetId != activeId) {
                    val updated = moveEntryWithinSection(
                        entries = entries,
                        fromEntryId = activeId,
                        toEntryId = targetId,
                        sectionIsPinned = sectionPinned
                    )
                    if (updated !== entries) {
                        workingEntries = updated
                        lastSwapTargetId = targetId
                        lastSwapTimestampNanos = System.nanoTime()
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
        }

        autoScrollVelocityPx = computeAutoScrollVelocity(layoutInfo, draggedInfo, hasViewportBounds, sectionPinned, entries)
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
        val vpEnd = layoutInfo.viewportEndOffset
        val visible = layoutInfo.visibleItemsInfo
        if (sectionPinned) {
            val allHeader = visible.firstOrNull { it.key == "hdr_All" }
            if (allHeader != null && allHeader.offset <= vpEnd) {
                return true
            }
        }
        val lastSectionId = entries.lastOrNull { it.isPinned == sectionPinned }?.id ?: return true
        val lastInfo = visible.firstOrNull { it.key == "entry_$lastSectionId" } ?: return false
        return (lastInfo.offset + lastInfo.size) <= vpEnd
    }

    private fun computeAutoScrollVelocity(
        layoutInfo: LazyListLayoutInfo,
        draggedInfo: LazyListItemInfo?,
        hasViewportBounds: Boolean,
        sectionPinned: Boolean,
        entries: List<JournalEntry>
    ): Float {
        val rawVelocity = if (hasViewportBounds) {
            val topEdge = listViewportRootTop + edgeThresholdPx
            val bottomEdge = listViewportRootBottom - edgeThresholdPx
            when {
                lastPointerRootY < topEdge -> {
                    val ratio = ((topEdge - lastPointerRootY) / edgeThresholdPx).coerceIn(0f, 1.5f)
                    -maxScrollPerFramePx * ratio
                }
                lastPointerRootY > bottomEdge -> {
                    val ratio = ((lastPointerRootY - bottomEdge) / edgeThresholdPx).coerceIn(0f, 1.5f)
                    maxScrollPerFramePx * ratio
                }
                else -> 0f
            }
        } else {
            val info = draggedInfo ?: return 0f
            val desiredTop = desiredVisualTop(layoutInfo, info.size, sectionPinned, entries)
            val desiredBottom = desiredTop + info.size
            val viewportStart = layoutInfo.viewportStartOffset.toFloat()
            val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
            when {
                desiredTop < viewportStart + edgeThresholdPx -> {
                    val ratio = ((viewportStart + edgeThresholdPx - desiredTop) / edgeThresholdPx).coerceIn(0f, 1f)
                    -maxScrollPerFramePx * ratio
                }
                desiredBottom > viewportEnd - edgeThresholdPx -> {
                    val ratio = ((desiredBottom - (viewportEnd - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0f, 1f)
                    maxScrollPerFramePx * ratio
                }
                else -> 0f
            }
        }

        if (rawVelocity < 0f && isAtSectionTopBoundary(layoutInfo, sectionPinned, entries)) {
            return 0f
        }
        if (rawVelocity > 0f && isAtSectionBottomBoundary(layoutInfo, sectionPinned, entries)) {
            return 0f
        }
        return rawVelocity
    }

    private fun findOffscreenSwapTarget(
        visibleItems: List<LazyListItemInfo>,
        sectionPinned: Boolean,
        entriesById: Map<Long, JournalEntry>,
        scrollingUp: Boolean
    ): LazyListItemInfo? {
        val candidates = visibleItems.filter { info ->
            val key = info.key as? String ?: return@filter false
            if (!key.startsWith("entry_")) return@filter false
            val candidateId = key.removePrefix("entry_").toLongOrNull() ?: return@filter false
            val candidate = entriesById[candidateId] ?: return@filter false
            candidate.isPinned == sectionPinned
        }
        return if (scrollingUp) candidates.firstOrNull() else candidates.lastOrNull()
    }

    private fun findSwapTarget(
        visibleItems: List<LazyListItemInfo>,
        draggedInfo: LazyListItemInfo,
        desiredCenter: Float,
        sectionPinned: Boolean,
        entriesById: Map<Long, JournalEntry>
    ): LazyListItemInfo? {
        // Check closest neighbor below first
        val belowTarget = visibleItems.firstOrNull { info ->
            if (info.index <= draggedInfo.index) return@firstOrNull false
            val key = info.key as? String ?: return@firstOrNull false
            if (!key.startsWith("entry_")) return@firstOrNull false
            val candidateId = key.removePrefix("entry_").toLongOrNull() ?: return@firstOrNull false
            val candidate = entriesById[candidateId] ?: return@firstOrNull false
            candidate.isPinned == sectionPinned && desiredCenter > (info.offset + info.size / 2f)
        }
        if (belowTarget != null) return belowTarget

        // Check closest neighbor above (lastOrNull so fast drags swap smoothly step-by-step)
        return visibleItems.lastOrNull { info ->
            if (info.index >= draggedInfo.index) return@lastOrNull false
            val key = info.key as? String ?: return@lastOrNull false
            if (!key.startsWith("entry_")) return@lastOrNull false
            val candidateId = key.removePrefix("entry_").toLongOrNull() ?: return@lastOrNull false
            val candidate = entriesById[candidateId] ?: return@lastOrNull false
            candidate.isPinned == sectionPinned && desiredCenter < (info.offset + info.size / 2f)
        }
    }

    private fun reset() {
        draggedEntryId = null
        draggedSectionPinned = null
        isPendingHandleHold = false
        autoScrollVelocityPx = 0f
        grabOffsetInItemPx = 0f
        workingEntries = null
        initialSectionIds = emptyList()
        pendingCommit = null
        lastSwapTargetId = null
        lastSwapTimestampNanos = 0L
    }
}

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

@Composable
fun rememberJournalReorderState(
    listState: LazyListState,
    onCommitOrder: (isPinnedSection: Boolean, orderedEntryIds: List<Long>) -> Unit
): JournalReorderState {
    val hapticFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestCommit by rememberUpdatedState(onCommitOrder)
    val edgeThresholdPx = with(density) { 80.dp.toPx() }
    val maxScrollPerFramePx = with(density) { 18.dp.toPx() }
    val handleHitSlopPx = with(density) { 6.dp.toPx() }

    val state = remember(listState, hapticFeedback, edgeThresholdPx, maxScrollPerFramePx, handleHitSlopPx) {
        JournalReorderState(
            listState = listState,
            hapticFeedback = hapticFeedback,
            edgeThresholdPx = edgeThresholdPx,
            maxScrollPerFramePx = maxScrollPerFramePx,
            handleHitSlopPx = handleHitSlopPx,
            onCommitOrder = { isPinned, ids -> latestCommit(isPinned, ids) }
        )
    }

    val isAutoScrolling = state.isDragging && state.autoScrollVelocityPx != 0f
    LaunchedEffect(isAutoScrolling) {
        while (state.isDragging && state.autoScrollVelocityPx != 0f) {
            withFrameNanos { }
            state.performAutoScrollStep()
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
