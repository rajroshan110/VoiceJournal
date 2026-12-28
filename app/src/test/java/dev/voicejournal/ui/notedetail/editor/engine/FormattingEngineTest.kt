package dev.voicejournal.ui.notedetail.editor.engine

import androidx.compose.ui.text.TextRange
import dev.voicejournal.ui.notedetail.editor.model.AlignmentRange
import dev.voicejournal.ui.notedetail.editor.model.ParagraphRange
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanRange
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import dev.voicejournal.ui.notedetail.editor.model.TextAlignment
import dev.voicejournal.ui.notedetail.editor.serializer.RichTextHtmlSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattingEngineTest {

    @Test
    fun `isSpanActive detects active span at cursor position 0`() {
        val doc = RichTextDocument(
            text = "Bold text here",
            spans = listOf(SpanRange(SpanType.Bold, 0, 4))
        )

        // At index 0 (start of document)
        assertTrue(FormattingEngine.isSpanActive(doc, SpanType.Bold, 0, 0))
        // At index 2 (inside "Bold")
        assertTrue(FormattingEngine.isSpanActive(doc, SpanType.Bold, 2, 2))
        // At index 5 (outside "Bold")
        assertFalse(FormattingEngine.isSpanActive(doc, SpanType.Bold, 5, 5))
    }

    @Test
    fun `isSpanActive matches Highlight and Link regardless of instance arguments`() {
        val doc = RichTextDocument(
            text = "Link and Highlight text",
            spans = listOf(
                SpanRange(SpanType.Link("https://custom.url"), 0, 4),
                SpanRange(SpanType.Highlight(0xFF112233L), 9, 18)
            )
        )

        // Link with empty URL query should match custom URL link
        assertTrue(FormattingEngine.isSpanActive(doc, SpanType.Link(""), 0, 4))
        // Highlight with default color should match custom color highlight
        assertTrue(FormattingEngine.isSpanActive(doc, SpanType.Highlight(), 9, 18))
    }

    @Test
    fun `adjustSpansOnTextChange splits Heading on Enter into normal paragraph on next line`() {
        val oldDoc = RichTextDocument(
            text = "My Heading",
            paragraphs = listOf(ParagraphRange(ParagraphType.Heading(1), 0, 10))
        )

        // User presses Enter at the end of "My Heading" (pos 10)
        val newText = "My Heading\n"
        val adjusted = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = oldDoc,
            newText = newText,
            changePos = 10,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )

        assertEquals("My Heading\n", adjusted.text)
        assertEquals(1, adjusted.paragraphs.size)
        val p = adjusted.paragraphs[0]
        assertEquals(0, p.start)
        assertEquals(10, p.end)
        assertEquals(ParagraphType.Heading(1), p.type)
    }

    @Test
    fun `adjustSpansOnTextChange splits bullet list item on Enter into new list item`() {
        val oldDoc = RichTextDocument(
            text = "Item 1",
            paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 0, 6))
        )

        // User presses Enter at pos 6
        val newText = "Item 1\n"
        val adjusted = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = oldDoc,
            newText = newText,
            changePos = 6,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )

        assertEquals("Item 1\n", adjusted.text)
        assertEquals(2, adjusted.paragraphs.size)
        // Item 1
        assertEquals(0, adjusted.paragraphs[0].start)
        assertEquals(6, adjusted.paragraphs[0].end)
        assertEquals(ParagraphType.BulletList, adjusted.paragraphs[0].type)
        // New item ready on line 2 (start = 7, end = 7)
        assertEquals(7, adjusted.paragraphs[1].start)
        assertEquals(7, adjusted.paragraphs[1].end)
        assertEquals(ParagraphType.BulletList, adjusted.paragraphs[1].type)
    }

    @Test
    fun `adjustSpansOnTextChange exits bullet list on empty item Enter`() {
        val oldDoc = RichTextDocument(
            text = "Item 1\n",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 6),
                ParagraphRange(ParagraphType.BulletList, 7, 7) // empty bullet item
            )
        )

        // User presses Enter on the empty bullet item at pos 7
        val newText = "Item 1\n\n"
        val adjusted = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = oldDoc,
            newText = newText,
            changePos = 7,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )

        assertEquals(1, adjusted.paragraphs.size)
        assertEquals(0, adjusted.paragraphs[0].start)
        assertEquals(6, adjusted.paragraphs[0].end)
        assertEquals(ParagraphType.BulletList, adjusted.paragraphs[0].type)
    }

    @Test
    fun `applySpan merges adjacent and overlapping spans of same type`() {
        val doc = RichTextDocument(
            text = "Hello world today",
            spans = listOf(
                SpanRange(SpanType.Bold, 0, 5) // "Hello"
            )
        )

        // Apply bold to " world" (starts at 5, touches end of "Hello")
        val updated = FormattingEngine.applySpan(doc, SpanType.Bold, 5, 11)
        assertEquals(1, updated.spans.size)
        assertEquals(0, updated.spans[0].start)
        assertEquals(11, updated.spans[0].end)
    }

    @Test
    fun `removeSpan correctly splits span in the middle`() {
        val doc = RichTextDocument(
            text = "Supercalifragilistic",
            spans = listOf(SpanRange(SpanType.Bold, 0, 20))
        )

        // Remove bold in the middle [5, 10]
        val updated = FormattingEngine.removeSpan(doc, SpanType.Bold, 5, 10)
        assertEquals(2, updated.spans.size)
        assertEquals(0, updated.spans[0].start)
        assertEquals(5, updated.spans[0].end)
        assertEquals(10, updated.spans[1].start)
        assertEquals(20, updated.spans[1].end)
    }

    @Test
    fun `typing at end of bold span does not expand bold when bold is toggled off`() {
        val oldDoc = RichTextDocument(
            text = "Hello",
            spans = listOf(SpanRange(SpanType.Bold, 0, 5))
        )

        // User typed " world" at pos 5 with activeStyles = emptySet() (Bold toggled off)
        val adjusted = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = oldDoc,
            newText = "Hello world",
            changePos = 5,
            charsDeleted = 0,
            charsInserted = 6,
            activeStyles = emptySet()
        )

        assertEquals(1, adjusted.spans.size)
        assertEquals(0, adjusted.spans[0].start)
        assertEquals(5, adjusted.spans[0].end) // Bold stays strictly on "Hello"
    }

    @Test
    fun `typing at end of bold span expands bold when bold is active`() {
        val oldDoc = RichTextDocument(
            text = "Hello",
            spans = listOf(SpanRange(SpanType.Bold, 0, 5))
        )

        // User typed " world" at pos 5 with activeStyles = {Bold}
        val adjusted = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = oldDoc,
            newText = "Hello world",
            changePos = 5,
            charsDeleted = 0,
            charsInserted = 6,
            activeStyles = setOf(SpanType.Bold)
        )

        assertEquals(1, adjusted.spans.size)
        assertEquals(0, adjusted.spans[0].start)
        assertEquals(11, adjusted.spans[0].end) // Bold expands to entire "Hello world"
    }

    @Test
    fun `toggleParagraph on multiline selection creates separate list item per line`() {
        val doc = RichTextDocument(text = "Apple\nBanana\nCherry")
        // Select from "Apple" to "Cherry" (0..19)
        val result = FormattingEngine.toggleParagraph(doc, ParagraphType.BulletList, TextRange(0, 19))

        assertEquals(3, result.paragraphs.size)
        assertEquals(0, result.paragraphs[0].start)
        assertEquals(5, result.paragraphs[0].end)
        assertEquals(ParagraphType.BulletList, result.paragraphs[0].type)

        assertEquals(6, result.paragraphs[1].start)
        assertEquals(12, result.paragraphs[1].end)
        assertEquals(ParagraphType.BulletList, result.paragraphs[1].type)

        assertEquals(13, result.paragraphs[2].start)
        assertEquals(19, result.paragraphs[2].end)
        assertEquals(ParagraphType.BulletList, result.paragraphs[2].type)
    }

    @Test
    fun `applySpan preserves existing non-overlapping spans of same type`() {
        val doc = RichTextDocument(
            text = "First bold and Second bold",
            spans = listOf(
                SpanRange(SpanType.Bold, 0, 5) // "First"
            )
        )

        // Apply bold to "Second" [15, 21]
        val updated = FormattingEngine.applySpan(doc, SpanType.Bold, 15, 21)

        // Both bold spans MUST coexist
        assertEquals(2, updated.spans.size)
        assertEquals(0, updated.spans[0].start)
        assertEquals(5, updated.spans[0].end)
        assertEquals(15, updated.spans[1].start)
        assertEquals(21, updated.spans[1].end)
    }

    @Test
    fun `typing in newly created empty bullet list item expands paragraph bounds`() {
        val oldDoc = RichTextDocument(
            text = "Item 1\n",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 6),
                ParagraphRange(ParagraphType.BulletList, 7, 7) // empty line
            )
        )

        // User types "A" at pos 7
        val adjusted = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = oldDoc,
            newText = "Item 1\nA",
            changePos = 7,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )

        assertEquals(2, adjusted.paragraphs.size)
        assertEquals(0, adjusted.paragraphs[0].start)
        assertEquals(6, adjusted.paragraphs[0].end)
        assertEquals(7, adjusted.paragraphs[1].start)
        assertEquals(8, adjusted.paragraphs[1].end) // Expanded to cover "A"
    }

    @Test
    fun `toggleParagraph on sub-range heading selection applies heading to whole paragraph without splitting text`() {
        val doc = RichTextDocument(text = "Before title. Important Title. After title.")
        // Select "Important Title." (index 14..30)
        val result = FormattingEngine.toggleParagraph(doc, ParagraphType.Heading(1), TextRange(14, 30))

        // Text remains unchanged (no artificial newlines injected)
        assertEquals("Before title. Important Title. After title.", result.text)
        assertEquals(1, result.paragraphs.size)
        assertEquals(0, result.paragraphs[0].start)
        assertEquals(43, result.paragraphs[0].end)
        assertEquals(ParagraphType.Heading(1), result.paragraphs[0].type)
    }

    @Test
    fun `adjustSpansOnTextChange handles Enter at start, middle, and end of Heading`() {
        val doc = RichTextDocument(
            text = "My Heading Line",
            paragraphs = listOf(ParagraphRange(ParagraphType.Heading(1), 0, 15))
        )

        // Enter at end (pos 15) -> heading stays, next line normal
        val atEnd = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "My Heading Line\n",
            changePos = 15,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(1, atEnd.paragraphs.size)
        assertEquals(0, atEnd.paragraphs[0].start)
        assertEquals(15, atEnd.paragraphs[0].end)

        // Enter at start (pos 0) -> creates normal line above, heading moves down
        val atStart = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "\nMy Heading Line",
            changePos = 0,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(1, atStart.paragraphs.size)
        assertEquals(1, atStart.paragraphs[0].start)
        assertEquals(16, atStart.paragraphs[0].end)

        // Enter in middle (pos 3) -> splits into two heading lines
        val inMiddle = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "My \nHeading Line",
            changePos = 3,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(2, inMiddle.paragraphs.size)
        assertEquals(0, inMiddle.paragraphs[0].start)
        assertEquals(3, inMiddle.paragraphs[0].end)
        assertEquals(4, inMiddle.paragraphs[1].start)
        assertEquals(16, inMiddle.paragraphs[1].end)
    }

    @Test
    fun `adjustSpansOnTextChange preserves bullet sequence when Enter is pressed in the middle and start of an item`() {
        val doc = RichTextDocument(
            text = "Hel\nlo",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 3),
                ParagraphRange(ParagraphType.BulletList, 4, 6)
            )
        )

        // Enter at start of 2nd bullet (pos 4)
        val atStart = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "Hel\n\nlo",
            changePos = 4,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        
        // Should have 3 bullets: "Hel" (0-3), "" (4-4), "lo" (5-7)
        assertEquals(3, atStart.paragraphs.size)
        assertEquals(0, atStart.paragraphs[0].start)
        assertEquals(3, atStart.paragraphs[0].end)
        assertEquals(ParagraphType.BulletList, atStart.paragraphs[0].type)
        
        assertEquals(4, atStart.paragraphs[1].start)
        assertEquals(4, atStart.paragraphs[1].end)
        assertEquals(ParagraphType.BulletList, atStart.paragraphs[1].type)
        
        assertEquals(5, atStart.paragraphs[2].start)
        assertEquals(7, atStart.paragraphs[2].end)
        assertEquals(ParagraphType.BulletList, atStart.paragraphs[2].type)
    }

    @Test
    fun `adjustSpansOnTextChange exits bullet list on empty item`() {
        val doc = RichTextDocument(
            text = "Item 1\n",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 6),
                ParagraphRange(ParagraphType.BulletList, 7, 7)
            )
        )

        // Enter on empty bullet line (pos 7) -> exits list
        val result = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "Item 1\n\n",
            changePos = 7,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(1, result.paragraphs.size)
        assertEquals(0, result.paragraphs[0].start)
        assertEquals(6, result.paragraphs[0].end)
    }

    @Test
    fun `setAlignment applies Center alignment to single line`() {
        val doc = RichTextDocument(text = "Hello World")
        val result = FormattingEngine.setAlignment(doc, TextAlignment.Center, TextRange(3, 3))

        assertEquals(1, result.alignments.size)
        assertEquals(TextAlignment.Center, result.alignments[0].alignment)
        assertEquals(0, result.alignments[0].start)
        assertEquals(11, result.alignments[0].end)
    }

    @Test
    fun `setAlignment with null resets alignment`() {
        val doc = RichTextDocument(
            text = "Centered Line",
            alignments = listOf(AlignmentRange(TextAlignment.Center, 0, 13))
        )
        val result = FormattingEngine.setAlignment(doc, null, TextRange(5, 5))

        assertTrue(result.alignments.isEmpty())
    }

    @Test
    fun `cycleAlignment cycles Left to Center to Right to Reset`() {
        var doc = RichTextDocument(text = "Line")
        // 1. Initial unaligned -> cycle -> Start (Left)
        doc = FormattingEngine.cycleAlignment(doc, TextRange(0, 0))
        assertEquals(1, doc.alignments.size)
        assertEquals(TextAlignment.Start, doc.alignments[0].alignment)

        // 2. Start -> cycle -> Center
        doc = FormattingEngine.cycleAlignment(doc, TextRange(0, 0))
        assertEquals(1, doc.alignments.size)
        assertEquals(TextAlignment.Center, doc.alignments[0].alignment)

        // 3. Center -> cycle -> End (Right)
        doc = FormattingEngine.cycleAlignment(doc, TextRange(0, 0))
        assertEquals(1, doc.alignments.size)
        assertEquals(TextAlignment.End, doc.alignments[0].alignment)

        // 4. End -> cycle -> Reset (unaligned)
        doc = FormattingEngine.cycleAlignment(doc, TextRange(0, 0))
        assertTrue(doc.alignments.isEmpty())
    }

    @Test
    fun `setAlignment preserves existing Headings and Spans orthogonally`() {
        val doc = RichTextDocument(
            text = "Important Heading",
            spans = listOf(SpanRange(SpanType.Bold, 0, 9)),
            paragraphs = listOf(ParagraphRange(ParagraphType.Heading(1), 0, 17))
        )
        val result = FormattingEngine.setAlignment(doc, TextAlignment.Center, TextRange(0, 0))

        assertEquals(1, result.spans.size)
        assertEquals(1, result.paragraphs.size)
        assertEquals(1, result.alignments.size)
        assertEquals(TextAlignment.Center, result.alignments[0].alignment)
        assertEquals(ParagraphType.Heading(1), result.paragraphs[0].type)
    }

    @Test
    fun `adjustSpansOnTextChange propagates alignment to new line on Enter`() {
        val doc = RichTextDocument(
            text = "Centered",
            alignments = listOf(AlignmentRange(TextAlignment.Center, 0, 8))
        )
        val result = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "Centered\nNew",
            changePos = 8,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )

        assertEquals(2, result.alignments.size)
        assertEquals(TextAlignment.Center, result.alignments[0].alignment)
        assertEquals(0, result.alignments[0].start)
        assertEquals(8, result.alignments[0].end)
        assertEquals(TextAlignment.Center, result.alignments[1].alignment)
        assertEquals(9, result.alignments[1].start)
    }

    @Test
    fun `RichTextHtmlSerializer roundtrip preserves text alignment`() {
        val original = RichTextDocument(
            text = "Centered Title\nRight Signed",
            alignments = listOf(
                AlignmentRange(TextAlignment.Center, 0, 14),
                AlignmentRange(TextAlignment.End, 15, 27)
            )
        )
        val html = RichTextHtmlSerializer.toHtml(original)
        val roundtrip = RichTextHtmlSerializer.fromHtml(html)

        assertEquals(2, roundtrip.alignments.size)
        assertEquals(TextAlignment.Center, roundtrip.alignments[0].alignment)
        assertEquals(TextAlignment.End, roundtrip.alignments[1].alignment)
    }

    @Test
    fun `typing with active Code style expands span to support multi-word code snippets with spaces`() {
        val initialDoc = RichTextDocument(
            text = "val x",
            spans = listOf(SpanRange(SpanType.Code, 0, 5))
        )

        // Typing space while Code style is active (e.g. typing "val x = 10")
        val withActive = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = initialDoc,
            newText = "val x ",
            changePos = 5,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = setOf(SpanType.Code)
        )

        assertEquals("val x ", withActive.text)
        assertEquals(1, withActive.spans.size)
        // Code span expands so the space and next words stay in code format
        assertEquals(0, withActive.spans[0].start)
        assertEquals(6, withActive.spans[0].end)
        assertEquals(SpanType.Code, withActive.spans[0].type)

        // If toggled off via ribbon (activeStyles is empty), boundary typing does NOT expand
        val withInactive = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = initialDoc,
            newText = "val x ",
            changePos = 5,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )

        assertEquals("val x ", withInactive.text)
        assertEquals(1, withInactive.spans.size)
        assertEquals(0, withInactive.spans[0].start)
        assertEquals(5, withInactive.spans[0].end)
    }

    @Test
    fun `replacement inside styled span preserves inserted length instead of shrinking`() {
        val doc = RichTextDocument(
            text = "this is teh test",
            spans = listOf(SpanRange(SpanType.Bold, 0, 16))
        )
        val adjusted = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "this is the test",
            changePos = 8,
            charsDeleted = 3,
            charsInserted = 3,
            activeStyles = emptySet()
        )
        assertEquals(1, adjusted.spans.size)
        assertEquals(0, adjusted.spans[0].start)
        assertEquals(16, adjusted.spans[0].end)

        // Shorter replacement inside span shrinks only by delta
        val shorter = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "this is a test",
            changePos = 8,
            charsDeleted = 3,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(1, shorter.spans.size)
        assertEquals(0, shorter.spans[0].start)
        assertEquals(14, shorter.spans[0].end)

        // Partial overlap replacement before a span preserves trailing bold characters accurately
        val partialDoc = RichTextDocument(
            text = "abcdefghij",
            spans = listOf(SpanRange(SpanType.Bold, 5, 10)) // "fghij"
        )
        val partial = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = partialDoc,
            newText = "abc12hij",
            changePos = 3,
            charsDeleted = 4,
            charsInserted = 2,
            activeStyles = emptySet()
        )
        assertEquals(1, partial.spans.size)
        assertEquals(5, partial.spans[0].start) // "hij"
        assertEquals(8, partial.spans[0].end)
    }

    @Test
    fun `adjacent links with different URLs and highlights with different colors do not merge`() {
        val doc = RichTextDocument(
            text = "AlphaBeta",
            spans = listOf(
                SpanRange(SpanType.Link("https://a.com"), 0, 5),
                SpanRange(SpanType.Highlight(0xFFFFEB3BL), 0, 5)
            )
        )
        val withSecondLink = FormattingEngine.applySpan(doc, SpanType.Link("https://b.com"), 5, 9)
        val links = withSecondLink.spans.filter { it.type is SpanType.Link }
        assertEquals(2, links.size)
        assertEquals(SpanType.Link("https://a.com"), links[0].type)
        assertEquals(SpanType.Link("https://b.com"), links[1].type)

        val withSecondHighlight = FormattingEngine.applySpan(withSecondLink, SpanType.Highlight(0xFF81D4FAL), 5, 9)
        val highlights = withSecondHighlight.spans.filter { it.type is SpanType.Highlight }
        assertEquals(2, highlights.size)
        assertEquals(0xFFFFEB3BL, (highlights[0].type as SpanType.Highlight).colorArgb)
        assertEquals(0xFF81D4FAL, (highlights[1].type as SpanType.Highlight).colorArgb)
    }

    @Test
    fun `composing commit with newline and Enter replacing selection trigger smart list handling`() {
        val doc = RichTextDocument(
            text = "Ite",
            paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 0, 3))
        )
        // IME commits "m\n" in one step
        val afterComposingEnter = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "Item\n",
            changePos = 3,
            charsDeleted = 0,
            charsInserted = 2,
            activeStyles = emptySet()
        )
        assertEquals(2, afterComposingEnter.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.BulletList, 0, 4), afterComposingEnter.paragraphs[0])
        assertEquals(ParagraphRange(ParagraphType.BulletList, 5, 5), afterComposingEnter.paragraphs[1])

        // Select "em" in "Item" and press Enter
        val fullDoc = RichTextDocument(
            text = "Item",
            paragraphs = listOf(ParagraphRange(ParagraphType.Heading(1), 0, 4))
        )
        val afterSelectionEnter = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = fullDoc,
            newText = "It\n",
            changePos = 2,
            charsDeleted = 2,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(1, afterSelectionEnter.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.Heading(1), 0, 2), afterSelectionEnter.paragraphs[0])
    }

    @Test
    fun `Enter at start index 0 of formatted span does not pull newline into span`() {
        val doc = RichTextDocument(
            text = "Hello",
            spans = listOf(SpanRange(SpanType.Bold, 0, 5))
        )
        val adjusted = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc,
            newText = "\nHello",
            changePos = 0,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = setOf(SpanType.Bold)
        )
        assertEquals(1, adjusted.spans.size)
        assertEquals(1, adjusted.spans[0].start)
        assertEquals(6, adjusted.spans[0].end)
    }

    @Test
    fun `deleting full bullet line, empty bullet below plain line, or select-all leaves no ghost formatting`() {
        // 1. Delete "Item 1\n" between normal lines
        val doc1 = RichTextDocument(
            text = "Normal\nItem 1\nAfter",
            paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 7, 13))
        ).normalize()
        val afterDelLine = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc1,
            newText = "Normal\nAfter",
            changePos = 7,
            charsDeleted = 7,
            charsInserted = 0,
            activeStyles = emptySet()
        ).normalize()
        assertTrue(afterDelLine.paragraphs.isEmpty())

        // 2. Backspace empty bullet on line 2 below plain line 1
        val doc2 = RichTextDocument(
            text = "Intro\n",
            paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 6, 6))
        ).normalize()
        val afterBackspaceEmpty = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc2,
            newText = "Intro",
            changePos = 5,
            charsDeleted = 1,
            charsInserted = 0,
            activeStyles = emptySet()
        ).normalize()
        assertTrue(afterBackspaceEmpty.paragraphs.isEmpty())

        // 3. Select-All + Delete clears heading, bullet, and alignment
        val doc3 = RichTextDocument(
            text = "Title\nBullet",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.Heading(1), 0, 5),
                ParagraphRange(ParagraphType.BulletList, 6, 12)
            ),
            alignments = listOf(AlignmentRange(TextAlignment.Center, 0, 5))
        ).normalize()
        val afterClearAll = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = doc3,
            newText = "",
            changePos = 0,
            charsDeleted = 12,
            charsInserted = 0,
            activeStyles = emptySet()
        ).normalize()
        assertTrue(afterClearAll.paragraphs.isEmpty())
        assertTrue(afterClearAll.alignments.isEmpty())
    }

    @Test
    fun `getParagraphBounds excludes next line when selection ends right after newline`() {
        val text = "Line 1\nLine 2"
        val bounds = FormattingEngine.getParagraphBounds(text, TextRange(0, 7))
        assertEquals(Pair(0, 6), bounds)

        val doc = RichTextDocument(text = text)
        val toggled = FormattingEngine.toggleParagraph(doc, ParagraphType.BulletList, TextRange(0, 7))
        assertEquals(1, toggled.paragraphs.size)
        assertEquals(0, toggled.paragraphs[0].start)
        assertEquals(6, toggled.paragraphs[0].end)
    }

    @Test
    fun `isSpanActive point check at start of later span matches RichTextState cursor semantics`() {
        val doc = RichTextDocument(
            text = "Hello Bold",
            spans = listOf(SpanRange(SpanType.Bold, 6, 10))
        )
        assertFalse(FormattingEngine.isSpanActive(doc, SpanType.Bold, 6, 6))
        assertTrue(FormattingEngine.isSpanActive(doc, SpanType.Bold, 7, 7))
        assertTrue(FormattingEngine.isSpanActive(doc, SpanType.Bold, 10, 10))
    }

    @Test
    fun `checklist toggle ignores checked state and Enter continues unchecked or exits blank`() {
        val checkedDoc = RichTextDocument(
            text = "Buy milk",
            paragraphs = listOf(ParagraphRange(ParagraphType.Checklist(checked = true), 0, 8))
        )
        // Toggling Checklist on a checked item removes Checklist instead of flipping to unchecked
        val toggledOff = FormattingEngine.toggleParagraph(checkedDoc, ParagraphType.Checklist(), TextRange(0, 0))
        assertTrue(toggledOff.paragraphs.isEmpty())

        // Enter at end of checked item preserves checked state on line 1, adds unchecked line 2
        val afterEnterEnd = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = checkedDoc,
            newText = "Buy milk\n",
            changePos = 8,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(2, afterEnterEnd.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.Checklist(checked = true), 0, 8), afterEnterEnd.paragraphs[0])
        assertEquals(ParagraphRange(ParagraphType.Checklist(checked = false), 9, 9), afterEnterEnd.paragraphs[1])

        // Enter on empty checklist item exits checklist
        val afterExit = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = afterEnterEnd,
            newText = "Buy milk\n\n",
            changePos = 9,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(1, afterExit.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.Checklist(checked = true), 0, 8), afterExit.paragraphs[0])

        // Enter at start of non-empty checked item inserts unchecked line above, shifts checked down
        val afterEnterStart = FormattingEngine.adjustSpansOnTextChange(
            oldDocument = checkedDoc,
            newText = "\nBuy milk",
            changePos = 0,
            charsDeleted = 0,
            charsInserted = 1,
            activeStyles = emptySet()
        )
        assertEquals(2, afterEnterStart.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.Checklist(checked = false), 0, 0), afterEnterStart.paragraphs[0])
        assertEquals(ParagraphRange(ParagraphType.Checklist(checked = true), 1, 9), afterEnterStart.paragraphs[1])
    }

    @Test
    fun `clearInlineFormatting strips inline spans while preserving links, blocks, and alignments`() {
        val doc = RichTextDocument(
            text = "Styled link here",
            spans = listOf(
                SpanRange(SpanType.Bold, 0, 16),
                SpanRange(SpanType.Italic, 0, 6),
                SpanRange(SpanType.Underline, 0, 6),
                SpanRange(SpanType.Strikethrough, 7, 11),
                SpanRange(SpanType.Code, 12, 16),
                SpanRange(SpanType.Highlight(0xFFA5D6A7L), 0, 16),
                SpanRange(SpanType.Link("https://example.com"), 7, 11)
            ),
            paragraphs = listOf(ParagraphRange(ParagraphType.Heading(2), 0, 16)),
            alignments = listOf(AlignmentRange(TextAlignment.Center, 0, 16))
        )

        val cleared = FormattingEngine.clearInlineFormatting(doc, 0, 16)
        assertEquals(1, cleared.spans.size)
        assertEquals(SpanType.Link("https://example.com"), cleared.spans[0].type)
        assertEquals(1, cleared.paragraphs.size)
        assertEquals(ParagraphType.Heading(2), cleared.paragraphs[0].type)
        assertEquals(1, cleared.alignments.size)
        assertEquals(TextAlignment.Center, cleared.alignments[0].alignment)
    }
}
