package dev.voicejournal.ui.notedetail.editor.engine

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.voicejournal.ui.notedetail.editor.model.ParagraphRange
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanRange
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextStateTest {

    @Test
    fun `insertLink embeds link into selected text`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(text = "Visit my site for more info"),
            initialSelection = TextRange(9, 13) // "site"
        )

        state.insertLink(displayText = "portfolio site", url = "example.com")

        assertEquals("Visit my portfolio site for more info", state.document.text)
        assertEquals(1, state.document.spans.size)
        val linkSpan = state.document.spans[0]
        assertEquals(9, linkSpan.start)
        assertEquals(23, linkSpan.end)
        assertEquals(SpanType.Link("https://example.com"), linkSpan.type)
    }

    @Test
    fun `typed markdown symbols remain literal text without auto conversion`() {
        val state = RichTextState()

        // User types "**bold text**"
        state.onTextFieldValueChange(TextFieldValue(text = "**bold text**", selection = TextRange(13)))

        assertEquals("**bold text**", state.document.text)
        assertTrue(state.document.spans.isEmpty())
    }

    @Test
    fun `typed hash space remains literal text without converting to Heading`() {
        val state = RichTextState()

        // User types "# Title"
        state.onTextFieldValueChange(TextFieldValue(text = "# Title", selection = TextRange(7)))

        assertEquals("# Title", state.document.text)
        assertTrue(state.document.paragraphs.isEmpty())
    }

    @Test
    fun `typed number dot space remains literal text without converting to NumberedList`() {
        val state = RichTextState()

        // User types "2. Item"
        state.onTextFieldValueChange(TextFieldValue(text = "2. Item", selection = TextRange(7)))

        assertEquals("2. Item", state.document.text)
        assertTrue(state.document.paragraphs.isEmpty())
    }

    @Test
    fun `toggling span off at cursor immediately de-highlights active state`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Hello world",
                spans = listOf(SpanRange(SpanType.Bold, 0, 5))
            ),
            initialSelection = TextRange(5) // Right at boundary of "Hello"
        )

        // Move cursor to pos 5 -> updates active styles to {Bold}
        state.onTextFieldValueChange(TextFieldValue(text = "Hello world", selection = TextRange(5)))
        assertTrue(state.isSpanActive(SpanType.Bold))

        // User toggles bold off before typing next character
        state.toggleSpan(SpanType.Bold)

        // Must IMMEDIATELY de-highlight bold
        org.junit.Assert.assertFalse(state.isSpanActive(SpanType.Bold))
    }

    @Test
    fun `applying multiple headings makes only the latest heading active`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(text = "My Title"),
            initialSelection = TextRange(0, 8)
        )

        // Apply H1
        state.toggleParagraph(ParagraphType.Heading(1))
        assertTrue(state.isParagraphActive(ParagraphType.Heading(1)))
        org.junit.Assert.assertFalse(state.isParagraphActive(ParagraphType.Heading(2)))

        // Apply H2 on the same line -> replaces H1
        state.toggleParagraph(ParagraphType.Heading(2))
        org.junit.Assert.assertFalse(state.isParagraphActive(ParagraphType.Heading(1)))
        assertTrue(state.isParagraphActive(ParagraphType.Heading(2)))
        assertEquals(1, state.document.paragraphs.size)
        assertEquals(ParagraphType.Heading(2), state.document.paragraphs[0].type)
    }

    @Test
    fun `getLinkAtCursor and removeLinkAtCursor manage links properly`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Visit my site now",
                spans = listOf(SpanRange(SpanType.Link("https://example.com"), 9, 13))
            ),
            initialSelection = TextRange(11) // inside "site"
        )

        val link = state.getLinkAtCursor()
        org.junit.Assert.assertNotNull(link)
        assertEquals("https://example.com", (link?.type as? SpanType.Link)?.url)

        // Remove link
        state.removeLinkAtCursor()
        org.junit.Assert.assertNull(state.getLinkAtCursor())
        assertTrue(state.document.spans.none { it.type is SpanType.Link })
        assertEquals("Visit my site now", state.document.text)
    }

    @Test
    fun `typed URL remains literal text and is formatted via ribbon insertLink`() {
        val state = RichTextState()

        // User types "Visit https://google.com "
        state.onTextFieldValueChange(TextFieldValue(text = "Visit https://google.com ", selection = TextRange(25)))

        assertEquals("Visit https://google.com ", state.document.text)
        assertTrue(state.document.spans.isEmpty())

        // Formatted via ribbon link dialog
        state.onTextFieldValueChange(TextFieldValue(text = "Visit Google ", selection = TextRange(6, 12)))
        state.insertLink("Google", "https://google.com")
        assertEquals(1, state.document.spans.size)
        assertEquals(SpanType.Link("https://google.com"), state.document.spans[0].type)
    }

    @Test
    fun `typing at trailing boundary of a link continues as unlinked text`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Visit https://google.com",
                spans = listOf(SpanRange(SpanType.Link("https://google.com"), 6, 24))
            ),
            initialSelection = TextRange(24) // Right at end of link
        )

        // User types " today" at pos 24
        state.onTextFieldValueChange(TextFieldValue(text = "Visit https://google.com today", selection = TextRange(30)))

        assertEquals("Visit https://google.com today", state.document.text)
        assertEquals(1, state.document.spans.size)
        val linkSpan = state.document.spans[0]
        assertEquals(6, linkSpan.start)
        assertEquals(24, linkSpan.end) // Unexpanded! " today" is normal unlinked text!
    }

    @Test
    fun `switching from BulletList to NumberedList converts directly without toggling off`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "My Item",
                paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 0, 7))
            ),
            initialSelection = TextRange(0, 7)
        )

        assertTrue(state.isParagraphActive(ParagraphType.BulletList))

        // Direct switch to NumberedList
        state.toggleParagraph(ParagraphType.NumberedList())

        org.junit.Assert.assertFalse(state.isParagraphActive(ParagraphType.BulletList))
        assertTrue(state.isParagraphActive(ParagraphType.NumberedList()))
        assertEquals(1, state.document.paragraphs.size)
        assertEquals(ParagraphType.NumberedList(), state.document.paragraphs[0].type)
    }

    @Test
    fun `toggleSpan on mixed selection applies span to entire selection`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Hello beautiful world",
                spans = listOf(SpanRange(SpanType.Bold, 0, 5)) // Only "Hello" is bold
            ),
            initialSelection = TextRange(0, 21) // Entire line selected
        )

        // Mixed: not all bold -> toggleSpan should apply Bold to the ENTIRE selection [0, 21]
        state.toggleSpan(SpanType.Bold)

        assertTrue(state.isSpanActive(SpanType.Bold))
        assertEquals(1, state.document.spans.size)
        assertEquals(0, state.document.spans[0].start)
        assertEquals(21, state.document.spans[0].end)
    }

    @Test
    fun `undo coalesces continuous typing into a single step`() {
        val state = RichTextState()

        // User types "Hello" character by character or word by word
        state.onTextFieldValueChange(TextFieldValue(text = "H", selection = TextRange(1)))
        state.onTextFieldValueChange(TextFieldValue(text = "He", selection = TextRange(2)))
        state.onTextFieldValueChange(TextFieldValue(text = "Hello", selection = TextRange(5)))

        assertEquals("Hello", state.document.text)
        assertTrue(state.canUndo)

        // Single Undo reverts the whole continuous typing run
        state.undo()
        assertEquals("", state.document.text)
    }

    @Test
    fun `editing existing link replaces original text and updates url without duplicating`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Check this link for details",
                spans = listOf(SpanRange(SpanType.Link("https://old.com"), 6, 15)) // "this link"
            ),
            initialSelection = TextRange(10) // cursor inside "this link"
        )

        // User edits the link via dialog to "my new website" with https://new.com
        state.insertLink(displayText = "my new website", url = "https://new.com")

        assertEquals("Check my new website for details", state.document.text)
        val link = state.getLinkAtCursor()
        org.junit.Assert.assertNotNull(link)
        assertEquals("https://new.com", (link?.type as? SpanType.Link)?.url)
        assertEquals(6, link?.start)
        assertEquals(20, link?.end) // 6 + "my new website".length (14) = 20
    }

    @Test
    fun `IME replacement adjusts trailing spans accurately`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "teh world",
                spans = listOf(SpanRange(SpanType.Bold, 4, 9)) // "world"
            ),
            initialSelection = TextRange(3)
        )

        // Autocorrect "teh" -> "the" (same length, replace in place)
        state.onTextFieldValueChange(TextFieldValue(text = "the world", selection = TextRange(3)))
        assertEquals("the world", state.document.text)
        assertEquals(4, state.document.spans.first().start)
        assertEquals(9, state.document.spans.first().end)

        // Replace "the" -> "hello" (+2 chars delta before bold span)
        state.onTextFieldValueChange(TextFieldValue(text = "hello world", selection = TextRange(5)))
        assertEquals(6, state.document.spans.first().start)
        assertEquals(11, state.document.spans.first().end)
    }

    @Test
    fun `mid-text newline creates a separate undo boundary`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(text = "HelloWorld"),
            initialSelection = TextRange(5)
        )

        state.onTextFieldValueChange(TextFieldValue(text = "Hello\nWorld", selection = TextRange(6)))
        state.onTextFieldValueChange(TextFieldValue(text = "Hello\n!World", selection = TextRange(7)))

        assertEquals("Hello\n!World", state.document.text)
        state.undo()
        assertEquals("Hello\nWorld", state.document.text)
        state.undo()
        assertEquals("HelloWorld", state.document.text)
    }

    @Test
    fun `title changes participate in unified undo and redo`() {
        val state = RichTextState()
        state.setTitleInternal("Initial")
        state.onTitleChange("Updated Title")
        assertTrue(state.canUndo)
        assertEquals("Updated Title", state.titleText)

        val undone = state.undo()
        org.junit.Assert.assertNotNull(undone)
        assertEquals("Initial", state.titleText)
        assertTrue(state.canRedo)

        state.redo()
        assertEquals("Updated Title", state.titleText)
    }

    @Test
    fun `typing immediately after inserting a link stays unlinked and preserves alignments`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Visit site",
                alignments = listOf(dev.voicejournal.ui.notedetail.editor.model.AlignmentRange(dev.voicejournal.ui.notedetail.editor.model.TextAlignment.Center, 0, 10))
            ),
            initialSelection = TextRange(10, 6) // Reversed selection covering "site"
        )

        val inserted = state.insertLink(displayText = "Google", url = "google.com")
        assertTrue(inserted)
        assertEquals("Visit Google", state.document.text)
        assertEquals(1, state.document.alignments.size)
        assertEquals(dev.voicejournal.ui.notedetail.editor.model.TextAlignment.Center, state.document.alignments[0].alignment)

        // User immediately types after insertLink (commitMutation already synced cursor styles)
        state.onTextFieldValueChange(TextFieldValue(text = "Visit Google now", selection = TextRange(16)))
        val link = state.document.spans.first { it.type is SpanType.Link }
        assertEquals(6, link.start)
        assertEquals(12, link.end)
    }

    @Test
    fun `insertLink rejects invalid schemes and does not crash shrinking across paragraphs`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Intro\nSome very long paragraph text",
                paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 6, 35))
            ),
            initialSelection = TextRange(0, 35)
        )

        org.junit.Assert.assertFalse(state.insertLink("Bad", "javascript:alert(1)"))
        org.junit.Assert.assertFalse(state.insertLink("Bad", "mailto:user@example.com"))
        assertTrue(state.insertLink("Ok", "https://example.com"))
        assertEquals("Ok", state.document.text)
        assertEquals(1, state.document.spans.size)
    }

    @Test
    fun `repeated newline Enter at cursor 6 in Bullet list splits instead of exiting`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Bullet\n",
                paragraphs = listOf(
                    ParagraphRange(ParagraphType.BulletList, 0, 6),
                    ParagraphRange(ParagraphType.BulletList, 7, 7)
                )
            ),
            initialSelection = TextRange(6)
        )

        state.onTextFieldValueChange(TextFieldValue(text = "Bullet\n\n", selection = TextRange(7)))
        assertEquals(3, state.document.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.BulletList, 0, 6), state.document.paragraphs[0])
        assertEquals(ParagraphRange(ParagraphType.BulletList, 7, 7), state.document.paragraphs[1])
        assertEquals(ParagraphRange(ParagraphType.BulletList, 8, 8), state.document.paragraphs[2])
    }

    @Test
    fun `same-selection IME update does not revert toolbar toggle off`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Hello",
                spans = listOf(SpanRange(SpanType.Bold, 0, 5))
            ),
            initialSelection = TextRange(0)
        )
        state.updateSelection(TextRange(5))
        assertTrue(state.isSpanActive(SpanType.Bold))

        state.toggleSpan(SpanType.Bold)
        org.junit.Assert.assertFalse(state.isSpanActive(SpanType.Bold))

        // IME sends a composition update with identical text and identical selection
        state.onTextFieldValueChange(TextFieldValue(text = "Hello", selection = TextRange(5), composition = TextRange(0, 5)))
        org.junit.Assert.assertFalse(state.isSpanActive(SpanType.Bold))
    }

    @Test
    fun `clearParagraphAtCursor clears empty list or quote and supports undo`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "",
                paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 0, 0))
            ),
            initialSelection = TextRange.Zero
        )

        assertTrue(state.clearParagraphAtCursor())
        assertTrue(state.document.paragraphs.isEmpty())

        state.undo()
        assertEquals(1, state.document.paragraphs.size)
        assertEquals(ParagraphType.BulletList, state.document.paragraphs[0].type)
    }

    @Test
    fun `emoji replacement inside bold span preserves full surrogate pair span`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Hi 😀!",
                spans = listOf(SpanRange(SpanType.Bold, 0, 6))
            ),
            initialSelection = TextRange(5)
        )

        state.onTextFieldValueChange(TextFieldValue(text = "Hi 😁!", selection = TextRange(5)))
        assertEquals(1, state.document.spans.size)
        assertEquals(0, state.document.spans[0].start)
        assertEquals(6, state.document.spans[0].end)
    }

    @Test
    fun `toggleChecklistItemAt flips checked state with undo and clearParagraphAtCursor clears empty item`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Task",
                paragraphs = listOf(ParagraphRange(ParagraphType.Checklist(checked = false), 0, 4))
            ),
            initialSelection = TextRange(4)
        )

        assertTrue(state.toggleChecklistItemAt(0))
        assertEquals(ParagraphType.Checklist(checked = true), state.document.paragraphs[0].type)
        assertEquals(TextRange(4), state.selection)

        state.undo()
        assertEquals(ParagraphType.Checklist(checked = false), state.document.paragraphs[0].type)

        val emptyChecklistState = RichTextState(
            initialDocument = RichTextDocument(
                text = "",
                paragraphs = listOf(ParagraphRange(ParagraphType.Checklist(checked = false), 0, 0))
            ),
            initialSelection = TextRange.Zero
        )
        assertTrue(emptyChecklistState.clearParagraphAtCursor())
        assertTrue(emptyChecklistState.document.paragraphs.isEmpty())
    }

    @Test
    fun `applyHighlightColor switches pastel colors and removes highlight on ranged and collapsed selection`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(text = "Highlight me"),
            initialSelection = TextRange(0, 9)
        )

        state.applyHighlightColor(0xFFA5D6A7L)
        assertEquals(0xFFA5D6A7L, state.getActiveHighlightColor())
        assertEquals(SpanRange(SpanType.Highlight(0xFFA5D6A7L), 0, 9), state.document.spans.single())

        // Switch color on same selection
        state.applyHighlightColor(0xFF81D4FAL)
        assertEquals(0xFF81D4FAL, state.getActiveHighlightColor())
        assertEquals(SpanRange(SpanType.Highlight(0xFF81D4FAL), 0, 9), state.document.spans.single())

        // Remove highlight
        state.applyHighlightColor(null)
        org.junit.Assert.assertNull(state.getActiveHighlightColor())
        assertTrue(state.document.spans.isEmpty())

        // Collapsed cursor pending highlight
        state.updateSelection(TextRange(12))
        state.applyHighlightColor(0xFFF48FB1L)
        assertEquals(0xFFF48FB1L, state.getActiveHighlightColor())
        state.clearInlineFormatting()
        org.junit.Assert.assertNull(state.getActiveHighlightColor())
    }

    @Test
    fun `clearInlineFormatting preserves links and blocks on selection`() {
        val state = RichTextState(
            initialDocument = RichTextDocument(
                text = "Link here",
                spans = listOf(
                    SpanRange(SpanType.Bold, 0, 9),
                    SpanRange(SpanType.Highlight(0xFFFFEB3BL), 0, 9),
                    SpanRange(SpanType.Link("https://example.com"), 0, 4)
                ),
                paragraphs = listOf(ParagraphRange(ParagraphType.Checklist(checked = false), 0, 9))
            ),
            initialSelection = TextRange(0, 9)
        )

        state.clearInlineFormatting()
        assertEquals(1, state.document.spans.size)
        assertEquals(SpanType.Link("https://example.com"), state.document.spans[0].type)
        assertEquals(1, state.document.paragraphs.size)
        assertEquals(ParagraphType.Checklist(checked = false), state.document.paragraphs[0].type)
    }

    @Test
    fun `getActiveHighlightColor returns null on partial or mixed color selection`() {
        val mixedDoc = RichTextDocument(
            text = "YellowBluePlain",
            spans = listOf(
                SpanRange(SpanType.Highlight(0xFFFFEB3BL), 0, 6),
                SpanRange(SpanType.Highlight(0xFF81D4FAL), 6, 10)
            )
        )
        val state = RichTextState(initialDocument = mixedDoc, initialSelection = TextRange(0, 10))
        org.junit.Assert.assertNull(state.getActiveHighlightColor())

        // Partial coverage (includes unhighlighted tail) -> null
        state.updateSelection(TextRange(6, 15))
        org.junit.Assert.assertNull(state.getActiveHighlightColor())

        // Full single-color coverage -> exact color
        state.updateSelection(TextRange(6, 10))
        assertEquals(0xFF81D4FAL, state.getActiveHighlightColor())
    }

    @Test
    fun `syncFromTextFieldState syncs edits and selection without losing undo history`() {
        val state = RichTextState()
        state.syncFromTextFieldState("Hello", TextRange(5), null)
        assertEquals("Hello", state.document.text)
        assertEquals(TextRange(5), state.selection)
        assertTrue(state.canUndo)

        // Native double-tap word selection update
        state.syncFromTextFieldState("Hello", TextRange(0, 5), null)
        assertEquals(TextRange(0, 5), state.selection)
        assertEquals("Hello", state.document.text)

        // Undo syncs back into textFieldState cleanly
        state.undo()
        assertEquals("", state.document.text)
        assertEquals("", state.textFieldState.text.toString())
        assertEquals(TextRange.Zero, state.textFieldState.selection)
    }
}
