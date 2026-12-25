package dev.voicejournal.ui.notedetail.editor.engine

import androidx.compose.ui.text.TextRange
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanRange
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoRedoManagerTest {

    @Test
    fun `undo and redo restores snapshots in correct stack order`() {
        val manager = UndoRedoManager(maxHistorySize = 10)

        val doc1 = RichTextDocument(text = "Hello")
        val doc2 = RichTextDocument(text = "Hello World", spans = listOf(SpanRange(SpanType.Bold, 6, 11)))
        val doc3 = RichTextDocument(text = "Hello World!", spans = listOf(SpanRange(SpanType.Bold, 6, 11)))

        assertFalse(manager.canUndo)
        assertFalse(manager.canRedo)

        // Push state 1
        manager.pushState(doc1, TextRange(5), forceSnapshot = true)
        assertTrue(manager.canUndo)

        // Push state 2
        manager.pushState(doc2, TextRange(11), forceSnapshot = true)

        // Undo from state 3 -> should get state 2
        val undone1 = manager.undo(doc3, TextRange(12))
        assertNotNull(undone1)
        assertEquals("Hello World", undone1!!.document.text)
        assertTrue(manager.canRedo)

        // Undo again -> should get state 1
        val undone2 = manager.undo(undone1.document, undone1.selection)
        assertNotNull(undone2)
        assertEquals("Hello", undone2!!.document.text)

        // Redo -> should get state 2
        val redone1 = manager.redo(undone2.document, undone2.selection)
        assertNotNull(redone1)
        assertEquals("Hello World", redone1!!.document.text)

        // Redo -> should get state 3
        val redone2 = manager.redo(redone1.document, redone1.selection)
        assertNotNull(redone2)
        assertEquals("Hello World!", redone2!!.document.text)

        // No more redo
        assertFalse(manager.canRedo)
    }

    @Test
    fun `clear resets undo and redo stacks`() {
        val manager = UndoRedoManager()
        manager.pushState(RichTextDocument(text = "A"), TextRange(1), forceSnapshot = true)
        assertTrue(manager.canUndo)

        manager.clear()
        assertFalse(manager.canUndo)
        assertFalse(manager.canRedo)
    }

    @Test
    fun `unified undo and redo restores both title and body chronologically`() {
        val manager = UndoRedoManager()
        val body1 = RichTextDocument(text = "Line 1")
        val body2 = RichTextDocument(text = "Line 1 updated")

        manager.pushState(body1, TextRange(6), MutationKind.STRUCTURAL, title = "Old Title")
        manager.pushState(body1, TextRange(6), MutationKind.STRUCTURAL, title = "New Title")

        val undone1 = manager.undo(body2, TextRange(14), currentTitle = "New Title")
        assertNotNull(undone1)
        assertEquals("New Title", undone1!!.title)
        assertEquals("Line 1", undone1.document.text)

        val undone2 = manager.undo(undone1.document, undone1.selection, currentTitle = undone1.title)
        assertNotNull(undone2)
        assertEquals("Old Title", undone2!!.title)

        val redone = manager.redo(undone2.document, undone2.selection, currentTitle = undone2.title)
        assertNotNull(redone)
        assertEquals("New Title", redone!!.title)
    }

    @Test
    fun `typing batching groups edits inside 700ms and splits after pause`() {
        var now = 1_000L
        val manager = UndoRedoManager(batchWindowMs = 700L, clock = { now })

        manager.pushState(RichTextDocument(text = ""), TextRange.Zero, MutationKind.TYPING)
        now += 300L
        manager.pushState(RichTextDocument(text = "a"), TextRange(1), MutationKind.TYPING)
        assertEquals(1, manager.undoSize)

        now += 800L
        manager.pushState(RichTextDocument(text = "ab"), TextRange(2), MutationKind.TYPING)
        assertEquals(2, manager.undoSize)
    }

    @Test
    fun `history enforces maxHistorySize cap of 100`() {
        val manager = UndoRedoManager(maxHistorySize = 100)
        for (i in 0 until 125) {
            manager.pushState(RichTextDocument(text = "step $i"), TextRange(5), MutationKind.STRUCTURAL)
        }
        assertEquals(100, manager.undoSize)
    }

    @Test
    fun `typing batch splits when cursor jumps to a non-contiguous position`() {
        var now = 1_000L
        val manager = UndoRedoManager(batchWindowMs = 700L, clock = { now })

        manager.pushState(RichTextDocument(text = "hello world"), TextRange(5), MutationKind.TYPING)
        now += 100L
        manager.pushState(RichTextDocument(text = "hello! world"), TextRange(6), MutationKind.TYPING)
        assertEquals(1, manager.undoSize)

        // Jump cursor to the end (12) within the 700ms window
        now += 100L
        manager.pushState(RichTextDocument(text = "hello! world"), TextRange(12), MutationKind.TYPING)
        assertEquals(2, manager.undoSize)
    }
}
