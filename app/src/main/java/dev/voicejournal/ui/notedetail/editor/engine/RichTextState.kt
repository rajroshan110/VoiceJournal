package dev.voicejournal.ui.notedetail.editor.engine

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.voicejournal.ui.notedetail.components.normalizeExternalUrl
import dev.voicejournal.ui.notedetail.editor.model.ParagraphRange
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanRange
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import dev.voicejournal.ui.notedetail.editor.model.TextAlignment

private data class TextDiff(
    val changePos: Int,
    val charsDeleted: Int,
    val charsInserted: Int
)

private fun computeTextDiff(
    oldText: String,
    newText: String,
    oldSelection: TextRange,
    newSelection: TextRange
): TextDiff {
    val minLen = minOf(oldText.length, newText.length)
    var prefixLen = 0
    while (prefixLen < minLen && oldText[prefixLen] == newText[prefixLen]) {
        prefixLen++
    }
    var suffixLen = 0
    while (
        suffixLen < (minLen - prefixLen) &&
        oldText[oldText.length - 1 - suffixLen] == newText[newText.length - 1 - suffixLen]
    ) {
        suffixLen++
    }

    // Disambiguate repeated-character edits (e.g. pressing Enter at index 6 in "Bullet\n" -> "Bullet\n\n"
    // or typing 'a' at index 0 in "ab" -> "aab") using the cursor position when unambiguous.
    if (newSelection.collapsed && oldSelection.collapsed) {
        val newCursor = newSelection.start.coerceIn(0, newText.length)
        val charsDeletedRaw = oldText.length - prefixLen - suffixLen
        val charsInsertedRaw = newText.length - prefixLen - suffixLen

        if (charsDeletedRaw == 0 && charsInsertedRaw > 0) {
            val candidatePos = newCursor - charsInsertedRaw
            if (candidatePos != prefixLen &&
                candidatePos in 0..oldText.length &&
                candidatePos + charsInsertedRaw <= newText.length &&
                newText.substring(0, candidatePos) == oldText.substring(0, candidatePos) &&
                newText.substring(candidatePos + charsInsertedRaw) == oldText.substring(candidatePos)
            ) {
                prefixLen = candidatePos
                suffixLen = oldText.length - candidatePos
            }
        } else if (charsInsertedRaw == 0 && charsDeletedRaw > 0) {
            val candidatePos = newCursor
            if (candidatePos != prefixLen &&
                candidatePos in 0..newText.length &&
                candidatePos + charsDeletedRaw <= oldText.length &&
                newText.substring(0, candidatePos) == oldText.substring(0, candidatePos) &&
                newText.substring(candidatePos) == oldText.substring(candidatePos + charsDeletedRaw)
            ) {
                prefixLen = candidatePos
                suffixLen = newText.length - candidatePos
            }
        }
    }

    // Avoid splitting a UTF-16 surrogate pair when an emoji replacement shares a high/low surrogate.
    if (prefixLen > 0 && prefixLen < oldText.length && prefixLen < newText.length &&
        Character.isHighSurrogate(oldText[prefixLen - 1]) &&
        (Character.isLowSurrogate(oldText[prefixLen]) || Character.isLowSurrogate(newText[prefixLen]))
    ) {
        prefixLen--
    }
    val oldDiffEnd = oldText.length - suffixLen
    val newDiffEnd = newText.length - suffixLen
    if (suffixLen > 0 && oldDiffEnd in (prefixLen + 1) until oldText.length &&
        newDiffEnd in (prefixLen + 1) until newText.length &&
        (Character.isLowSurrogate(oldText[oldDiffEnd]) || Character.isLowSurrogate(newText[newDiffEnd])) &&
        (Character.isHighSurrogate(oldText[oldDiffEnd - 1]) || Character.isHighSurrogate(newText[newDiffEnd - 1]))
    ) {
        suffixLen--
    }

    return TextDiff(
        changePos = prefixLen,
        charsDeleted = (oldText.length - prefixLen - suffixLen).coerceAtLeast(0),
        charsInserted = (newText.length - prefixLen - suffixLen).coerceAtLeast(0)
    )
}

class RichTextState(
    initialDocument: RichTextDocument = RichTextDocument.EMPTY,
    initialSelection: TextRange = TextRange.Zero
) {
    val textFieldState: TextFieldState = TextFieldState(
        initialText = initialDocument.text,
        initialSelection = initialSelection
    )

    var document by mutableStateOf(initialDocument)
        private set

    var selection by mutableStateOf(initialSelection)
        private set

    var composition by mutableStateOf<TextRange?>(null)
        private set

    var pendingActiveStyles by mutableStateOf<Set<SpanType>>(emptySet())
        private set

    private var hasManualPendingStyles = false

    private val undoRedoManager = UndoRedoManager()

    // Reactive Compose state backing canUndo/canRedo so header buttons always recompose
    // even when only the title changed or history stacks mutated.
    var canUndo by mutableStateOf(false)
        private set

    var canRedo by mutableStateOf(false)
        private set

    var titleText by mutableStateOf("")
        private set

    private fun syncHistoryFlags() {
        canUndo = undoRedoManager.canUndo
        canRedo = undoRedoManager.canRedo
    }

    fun setTitleInternal(newTitle: String) {
        titleText = newTitle
    }

    fun onTitleChange(newTitle: String) {
        if (newTitle == titleText) return
        val kind = when {
            newTitle.length - titleText.length > 2 || titleText.length - newTitle.length > 2 -> MutationKind.STRUCTURAL
            newTitle.contains('\n') -> MutationKind.STRUCTURAL
            newTitle.length > titleText.length -> MutationKind.TITLE_TYPING
            else -> MutationKind.TITLE_DELETION
        }
        undoRedoManager.pushState(document, selection, kind, title = titleText)
        titleText = newTitle
        syncHistoryFlags()
    }

    val textFieldValue: TextFieldValue
        get() = TextFieldValue(text = document.text, selection = selection, composition = composition)

    fun isSpanActive(spanType: SpanType): Boolean {
        val start = minOf(selection.start, selection.end)
        val end = maxOf(selection.start, selection.end)

        return if (start == end) {
            pendingActiveStyles.any { FormattingEngine.isMatchingSpanType(it, spanType) }
        } else {
            FormattingEngine.isSpanActive(document, spanType, start, end)
        }
    }

    fun isParagraphActive(paragraphType: ParagraphType): Boolean {
        val (pStart, pEnd) = FormattingEngine.getParagraphBounds(document.text, selection)
        return document.paragraphs.any {
            if (it.type is ParagraphType.Heading && paragraphType is ParagraphType.Heading) {
                it.type.level == paragraphType.level && it.start <= pStart && it.end >= pEnd
            } else if (it.type is ParagraphType.NumberedList && paragraphType is ParagraphType.NumberedList) {
                it.start <= pStart && it.end >= pEnd
            } else if (it.type is ParagraphType.Checklist && paragraphType is ParagraphType.Checklist) {
                it.start <= pStart && it.end >= pEnd
            } else {
                it.type == paragraphType && it.start <= pStart && it.end >= pEnd
            }
        }
    }

    fun getAlignmentAtCursor(): TextAlignment? {
        val (pStart, pEnd) = FormattingEngine.getParagraphBounds(document.text, selection)
        return document.alignments.firstOrNull { it.start <= pStart && it.end >= pEnd }?.alignment
    }

    private fun syncTextFieldStateFromModel(targetText: String, targetSelection: TextRange) {
        val curText = textFieldState.text.toString()
        val curSel = textFieldState.selection
        val maxLen = targetText.length
        val s = minOf(targetSelection.start, targetSelection.end).coerceIn(0, maxLen)
        val e = maxOf(targetSelection.start, targetSelection.end).coerceIn(0, maxLen)
        val directed = if (targetSelection.reversed) TextRange(e, s) else TextRange(s, e)
        if (curText != targetText || curSel != directed) {
            textFieldState.edit {
                if (curText != targetText) {
                    replace(0, length, targetText)
                }
                selection = directed
            }
        }
    }

    private fun commitMutation(
        newDocument: RichTextDocument,
        newSelection: TextRange,
        clearUndo: Boolean = false,
        syncTextFieldState: Boolean = true
    ) {
        val normalized = newDocument.normalize()
        document = normalized
        val maxLen = normalized.length
        val s = minOf(newSelection.start, newSelection.end).coerceIn(0, maxLen)
        val e = maxOf(newSelection.start, newSelection.end).coerceIn(0, maxLen)
        selection = if (newSelection.reversed) TextRange(e, s) else TextRange(s, e)
        if (clearUndo) {
            undoRedoManager.clear()
            pendingActiveStyles = emptySet()
        }
        hasManualPendingStyles = false
        syncHistoryFlags()
        updateActiveStylesForCursor(selection)
        if (syncTextFieldState) {
            syncTextFieldStateFromModel(normalized.text, selection)
        }
    }

    fun getLinkAtCursor(): SpanRange? {
        val start = minOf(selection.start, selection.end)
        val end = maxOf(selection.start, selection.end)
        return document.spans.firstOrNull { it.type is SpanType.Link && (it.intersects(start, end) || (start == end && (it.contains(start) || (start > 0 && it.contains(start - 1))))) }
    }

    fun removeLinkAtCursor() {
        val link = getLinkAtCursor() ?: return
        undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
        val updated = FormattingEngine.removeSpan(document, link.type, link.start, link.end)
        commitMutation(updated, selection)
    }

    fun isLinkActive(): Boolean {
        return getLinkAtCursor() != null
    }

    fun toggleLink(url: String) {
        val start = minOf(selection.start, selection.end)
        val end = maxOf(selection.start, selection.end)
        if (start == end) return

        undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
        val existingLink = document.spans.firstOrNull { it.type is SpanType.Link && it.intersects(start, end) }
        val updated = if (existingLink != null) {
            FormattingEngine.removeSpan(document, existingLink.type, start, end)
        } else {
            FormattingEngine.applySpan(document, SpanType.Link(url), start, end)
        }
        commitMutation(updated, selection)
    }

    fun setDocument(newDocument: RichTextDocument, newSelection: TextRange = TextRange(newDocument.length)) {
        composition = null
        commitMutation(newDocument, newSelection, clearUndo = true)
    }

    fun updateSelection(newSelection: TextRange) {
        val maxLen = document.length
        val s = minOf(newSelection.start, newSelection.end).coerceIn(0, maxLen)
        val e = maxOf(newSelection.start, newSelection.end).coerceIn(0, maxLen)
        selection = if (newSelection.reversed) TextRange(e, s) else TextRange(s, e)
        hasManualPendingStyles = false
        updateActiveStylesForCursor(selection)
        syncTextFieldStateFromModel(document.text, selection)
    }

    /**
     * Synchronizes edits initiated directly inside Compose's [TextFieldState] (typing, IME,
     * native double-tap/triple-tap/long-press selection, cut/paste) without calling back
     * into `textFieldState.edit`, preserving active IME composition and native selection handles.
     */
    fun syncFromTextFieldState(newText: String, newSelection: TextRange, newComposition: TextRange?) {
        val maxLen = newText.length
        val s = minOf(newSelection.start, newSelection.end).coerceIn(0, maxLen)
        val e = maxOf(newSelection.start, newSelection.end).coerceIn(0, maxLen)
        val normalizedNewSelection = if (newSelection.reversed) TextRange(e, s) else TextRange(s, e)
        if (newText == document.text && normalizedNewSelection == selection && newComposition == composition) {
            return
        }
        applyTextFieldChange(
            newText = newText,
            newSelection = normalizedNewSelection,
            newComposition = newComposition,
            syncTextFieldState = false
        )
    }

    fun onTextFieldValueChange(newValue: TextFieldValue) {
        applyTextFieldChange(
            newText = newValue.text,
            newSelection = newValue.selection,
            newComposition = newValue.composition,
            syncTextFieldState = true
        )
    }

    private fun applyTextFieldChange(
        newText: String,
        newSelection: TextRange,
        newComposition: TextRange?,
        syncTextFieldState: Boolean
    ) {
        val oldText = document.text

        if (oldText == newText) {
            // Selection, cursor position, or composition change
            val maxLen = document.length
            val s = minOf(newSelection.start, newSelection.end).coerceIn(0, maxLen)
            val e = maxOf(newSelection.start, newSelection.end).coerceIn(0, maxLen)
            val normalizedNewSelection = if (newSelection.reversed) TextRange(e, s) else TextRange(s, e)
            val selectionChanged = normalizedNewSelection != selection
            selection = normalizedNewSelection
            composition = newComposition
            // Only resync active cursor styles when selection actually changed (or no manual
            // cursor toggle is active) so IME composition/focus pulses don't revert toolbar toggles.
            if (selectionChanged || !hasManualPendingStyles) {
                hasManualPendingStyles = false
                updateActiveStylesForCursor(selection)
            }
            if (syncTextFieldState) {
                syncTextFieldStateFromModel(document.text, selection)
            }
            return
        }

        // Compute exact cursor-anchored diff so IME autocorrect, repeated-char edits,
        // paste-replace, and spell-check replacements adjust spans accurately.
        val diff = computeTextDiff(oldText, newText, selection, newSelection)
        val prefixLen = diff.changePos
        val charsDeleted = diff.charsDeleted
        val charsInserted = diff.charsInserted
        val insertedSlice = if (charsInserted > 0) newText.substring(prefixLen, prefixLen + charsInserted) else ""

        // Save current snapshot for Undo before modifying:
        // force boundaries on newlines anywhere, multi-char pastes, or simultaneous replacements.
        val mutationKind = when {
            insertedSlice.contains('\n') -> MutationKind.STRUCTURAL
            charsInserted > 1 && charsDeleted > 0 -> MutationKind.STRUCTURAL
            charsInserted > 10 || charsDeleted > 10 -> MutationKind.STRUCTURAL
            charsInserted > 0 -> MutationKind.TYPING
            else -> MutationKind.DELETION
        }
        undoRedoManager.pushState(document, selection, mutationKind, title = titleText)

        val updatedDoc = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = document,
            newText = newText,
            changePos = prefixLen,
            charsDeleted = charsDeleted,
            charsInserted = charsInserted,
            activeStyles = if (charsInserted > 0) pendingActiveStyles else emptySet()
        )

        composition = newComposition
        commitMutation(updatedDoc, newSelection, syncTextFieldState = syncTextFieldState)
    }

    fun insertLink(displayText: String, url: String): Boolean {
        val normalizedUrl = normalizeExternalUrl(url) ?: return false

        val selStart = minOf(selection.start, selection.end).coerceIn(0, document.length)
        val selEnd = maxOf(selection.start, selection.end).coerceIn(0, document.length)
        val activeLink = getLinkAtCursor()
        val isEditingExistingLink = activeLink != null && (selection.collapsed || (selStart >= activeLink.start && selEnd <= activeLink.end))
        val start = if (isEditingExistingLink) activeLink!!.start else selStart
        val end = if (isEditingExistingLink) activeLink!!.end else selEnd

        val sanitizedDisplay = displayText.replace("\r", "").replace("\n", " ")
        val effectiveText = if (sanitizedDisplay.isNotBlank()) sanitizedDisplay else normalizedUrl

        undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)

        // Remove any existing link span replaced or overlapped by this insertion so links never merge/corrupt.
        val baseDoc = document.copy(
            spans = document.spans.filterNot { span ->
                span == activeLink || (span.type is SpanType.Link && span.intersects(start, end))
            }
        )

        val newText = baseDoc.text.substring(0, start) + effectiveText + baseDoc.text.substring(end)
        val linkEnd = start + effectiveText.length

        val adjustedDoc = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = baseDoc,
            newText = newText,
            changePos = start,
            charsDeleted = end - start,
            charsInserted = effectiveText.length,
            activeStyles = emptySet()
        )
        val docWithLink = FormattingEngine.applySpan(adjustedDoc, SpanType.Link(normalizedUrl), start, linkEnd)
        commitMutation(docWithLink, TextRange(linkEnd))
        return true
    }

    /**
     * Clears BulletList, NumberedList, or Quote formatting when Backspace is pressed
     * at the start of an empty list/quote line. Returns true if consumed.
     */
    fun clearParagraphAtCursor(): Boolean {
        if (!selection.collapsed) return false
        val (pStart, pEnd) = FormattingEngine.getParagraphBounds(document.text, selection)
        val activePara = document.paragraphs.firstOrNull {
            it.start <= pStart && it.end >= pEnd &&
                (it.type is ParagraphType.BulletList ||
                    it.type is ParagraphType.NumberedList ||
                    it.type is ParagraphType.Checklist ||
                    it.type is ParagraphType.Quote)
        } ?: return false

        val isAtLineStart = selection.start == pStart
        val isEmptyLine = pStart == pEnd || document.text.substring(pStart, pEnd).isBlank()
        if (!isAtLineStart || !isEmptyLine) return false

        undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
        val updated = document.copy(paragraphs = document.paragraphs.filterNot { it == activePara })
        commitMutation(updated, selection)
        return true
    }

    /**
     * Toggles the checked state of a Checklist item starting at [lineStartOffset]
     * without disturbing the current selection/caret.
     */
    fun toggleChecklistItemAt(lineStartOffset: Int): Boolean {
        val target = document.paragraphs.firstOrNull {
            it.start == lineStartOffset && it.type is ParagraphType.Checklist
        } ?: return false
        val currentType = target.type as ParagraphType.Checklist
        undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
        val updatedParagraphs = document.paragraphs.map { para ->
            if (para == target) para.copy(type = currentType.copy(checked = !currentType.checked)) else para
        }
        commitMutation(document.copy(paragraphs = updatedParagraphs), selection)
        return true
    }

    /**
     * Returns the active Highlight ARGB color at the cursor or when the entire selection
     * shares the same highlight color; returns null if unhighlighted or mixed.
     */
    fun getActiveHighlightColor(): Long? {
        val start = minOf(selection.start, selection.end)
        val end = maxOf(selection.start, selection.end)
        return if (start == end) {
            (pendingActiveStyles.firstOrNull { it is SpanType.Highlight } as? SpanType.Highlight)?.colorArgb
        } else {
            val matching = document.spans
                .filter { it.type is SpanType.Highlight && it.intersects(start, end) }
                .sortedBy { it.start }
            if (matching.isEmpty()) return null
            val targetColor = (matching.first().type as SpanType.Highlight).colorArgb
            var coveredUntil = start
            for (span in matching) {
                val color = (span.type as SpanType.Highlight).colorArgb
                if (color != targetColor || span.start > coveredUntil) return null
                coveredUntil = maxOf(coveredUntil, span.end)
                if (coveredUntil >= end) return targetColor
            }
            null
        }
    }

    /**
     * Applies [colorArgb] highlight to the selection (or pending styles when collapsed),
     * replacing any existing highlight color. Pass null to remove highlight.
     */
    fun applyHighlightColor(colorArgb: Long?) {
        val start = minOf(selection.start, selection.end)
        val end = maxOf(selection.start, selection.end)
        if (start == end) {
            val withoutHighlight = pendingActiveStyles.filterNot { it is SpanType.Highlight }.toSet()
            pendingActiveStyles = if (colorArgb != null) {
                withoutHighlight + SpanType.Highlight(colorArgb)
            } else {
                withoutHighlight
            }
            hasManualPendingStyles = true
        } else {
            undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
            var updated = FormattingEngine.removeSpan(document, SpanType.Highlight(), start, end)
            if (colorArgb != null) {
                updated = FormattingEngine.applySpan(updated, SpanType.Highlight(colorArgb), start, end)
            }
            commitMutation(updated, selection)
        }
    }

    /**
     * Clears inline formatting (Bold, Italic, Underline, Strikethrough, Code, Highlight)
     * on the selection while preserving Links, block styles, and alignments.
     * When collapsed, resets pending inline typing styles.
     */
    fun clearInlineFormatting() {
        val start = minOf(selection.start, selection.end)
        val end = maxOf(selection.start, selection.end)
        if (start == end) {
            pendingActiveStyles = emptySet()
            hasManualPendingStyles = true
        } else {
            undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
            val updated = FormattingEngine.clearInlineFormatting(document, start, end)
            commitMutation(updated, selection)
        }
    }

    fun toggleSpan(spanType: SpanType) {
        val start = minOf(selection.start, selection.end)
        val end = maxOf(selection.start, selection.end)

        if (start == end) {
            // Toggle pending style for cursor
            val existing = pendingActiveStyles.firstOrNull { FormattingEngine.isMatchingSpanType(it, spanType) }
            pendingActiveStyles = if (existing != null) {
                pendingActiveStyles - existing
            } else {
                pendingActiveStyles + spanType
            }
            hasManualPendingStyles = true
        } else {
            undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
            val updated = FormattingEngine.toggleSpan(document, spanType, selection)
            commitMutation(updated, selection)
        }
    }

    fun toggleParagraph(paragraphType: ParagraphType) {
        undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
        val updated = FormattingEngine.toggleParagraph(document, paragraphType, selection)
        commitMutation(updated, selection)
    }

    fun setAlignment(alignment: TextAlignment?) {
        undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
        val updated = FormattingEngine.setAlignment(document, alignment, selection)
        commitMutation(updated, selection)
    }

    fun cycleAlignment() {
        undoRedoManager.pushState(document, selection, MutationKind.STRUCTURAL, title = titleText)
        val updated = FormattingEngine.cycleAlignment(document, selection)
        commitMutation(updated, selection)
    }

    fun undo(): EditorSnapshot? {
        val snapshot = undoRedoManager.undo(document, selection, currentTitle = titleText) ?: return null
        composition = null
        pendingActiveStyles = emptySet()
        titleText = snapshot.title
        commitMutation(snapshot.document, snapshot.selection)
        return snapshot
    }

    fun redo(): EditorSnapshot? {
        val snapshot = undoRedoManager.redo(document, selection, currentTitle = titleText) ?: return null
        composition = null
        pendingActiveStyles = emptySet()
        titleText = snapshot.title
        commitMutation(snapshot.document, snapshot.selection)
        return snapshot
    }

    private fun updateActiveStylesForCursor(sel: TextRange) {
        val start = minOf(sel.start, sel.end)
        val end = maxOf(sel.start, sel.end)
        if (start == end) {
            val activeAtCursor = mutableSetOf<SpanType>()
            if (start > 0) {
                for (span in document.spans) {
                    // Links never auto-continue onto newly typed text after the link boundary.
                    if (span.type !is SpanType.Link && span.contains(start - 1)) {
                        activeAtCursor.add(span.type)
                    }
                }
            } else if (start == 0 && document.spans.isNotEmpty()) {
                for (span in document.spans) {
                    if (span.type !is SpanType.Link && span.start == 0 && span.end > 0) {
                        activeAtCursor.add(span.type)
                    }
                }
            }
            pendingActiveStyles = activeAtCursor
        } else if (start != end) {
            pendingActiveStyles = emptySet()
        }
    }
}
