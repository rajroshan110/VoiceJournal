package dev.voicejournal.ui.notedetail.editor.engine

import androidx.compose.ui.text.TextRange
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument

data class EditorSnapshot(
    val document: RichTextDocument,
    val selection: TextRange,
    val title: String = ""
)

enum class MutationKind {
    TYPING,
    DELETION,
    TITLE_TYPING,
    TITLE_DELETION,
    STRUCTURAL
}

class UndoRedoManager(
    private val maxHistorySize: Int = 100,
    private val batchWindowMs: Long = 700L,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()
    private var lastPushTimestamp: Long = 0L
    private var currentSessionKind: MutationKind? = null
    private var lastSelection: TextRange? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoSize: Int get() = undoStack.size
    val redoSize: Int get() = redoStack.size

    fun pushState(
        document: RichTextDocument,
        selection: TextRange,
        kind: MutationKind = MutationKind.STRUCTURAL,
        title: String = ""
    ) {
        val now = clock()
        if (undoStack.isNotEmpty()) {
            val last = undoStack.last()
            if (last.document == document && last.selection == selection && last.title == title) return

            val prevSel = lastSelection
            val isContiguousSelection = if (kind == MutationKind.TYPING || kind == MutationKind.DELETION) {
                prevSel == null || (prevSel.collapsed && selection.collapsed && kotlin.math.abs(selection.start - prevSel.start) <= 1)
            } else {
                true
            }

            val isBatchable = kind != MutationKind.STRUCTURAL &&
                kind == currentSessionKind &&
                isContiguousSelection &&
                (now - lastPushTimestamp < batchWindowMs)
            if (isBatchable) {
                lastPushTimestamp = now
                lastSelection = selection
                return
            }
        }

        undoStack.addLast(EditorSnapshot(document, selection, title))
        if (undoStack.size > maxHistorySize) {
            undoStack.removeFirst()
        }
        redoStack.clear()
        lastPushTimestamp = now
        currentSessionKind = kind
        lastSelection = selection
    }

    fun pushState(document: RichTextDocument, selection: TextRange, forceSnapshot: Boolean) {
        pushState(document, selection, if (forceSnapshot) MutationKind.STRUCTURAL else MutationKind.TYPING)
    }

    fun undo(
        currentDocument: RichTextDocument,
        currentSelection: TextRange,
        currentTitle: String = ""
    ): EditorSnapshot? {
        if (!canUndo) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(EditorSnapshot(currentDocument, currentSelection, currentTitle))
        currentSessionKind = null
        lastPushTimestamp = 0L
        lastSelection = null
        return previous
    }

    fun redo(
        currentDocument: RichTextDocument,
        currentSelection: TextRange,
        currentTitle: String = ""
    ): EditorSnapshot? {
        if (!canRedo) return null
        val next = redoStack.removeLast()
        undoStack.addLast(EditorSnapshot(currentDocument, currentSelection, currentTitle))
        currentSessionKind = null
        lastPushTimestamp = 0L
        lastSelection = null
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        lastPushTimestamp = 0L
        currentSessionKind = null
        lastSelection = null
    }
}
