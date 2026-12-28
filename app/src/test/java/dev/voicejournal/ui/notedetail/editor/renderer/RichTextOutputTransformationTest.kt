package dev.voicejournal.ui.notedetail.editor.renderer

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import dev.voicejournal.ui.notedetail.editor.engine.FormattingEngine
import dev.voicejournal.ui.notedetail.editor.model.AlignmentRange
import dev.voicejournal.ui.notedetail.editor.model.ParagraphRange
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanRange
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import dev.voicejournal.ui.notedetail.editor.model.TextAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextOutputTransformationTest {

    private fun render(doc: RichTextDocument): RichTextRenderPlan =
        RichTextOutputTransformation.buildRenderPlan(raw = doc.text, document = doc)

    @Test
    fun `bullet list renders prefixes and maps offsets accurately`() {
        val doc = RichTextDocument(
            text = "Milk\nBread",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 4),
                ParagraphRange(ParagraphType.BulletList, 5, 10)
            )
        )
        val plan = render(doc)
        assertEquals("• Milk\n• Bread", plan.transformedText)
        assertEquals(2, plan.originalToTransformedOffset(0))
        assertEquals(6, plan.originalToTransformedOffset(4))
        assertEquals(9, plan.originalToTransformedOffset(5))
        assertEquals(14, plan.originalToTransformedOffset(10))
        assertEquals(0, plan.transformedToOriginalOffset(0))
        assertEquals(0, plan.transformedToOriginalOffset(2))
        assertEquals(5, plan.transformedToOriginalOffset(9))
        assertEquals(10, plan.transformedToOriginalOffset(14))
        // Sequential prefix insertion positions must land accurately in transformed buffer
        assertEquals(0, plan.prefixInsertions[0].transformedStart)
        assertEquals(7, plan.prefixInsertions[1].transformedStart)
    }

    @Test
    fun `numbered list and quote render expected prefixes`() {
        val doc = RichTextDocument(
            text = "First\nSecond\nThird",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.NumberedList(), 0, 5),
                ParagraphRange(ParagraphType.NumberedList(), 6, 12),
                ParagraphRange(ParagraphType.NumberedList(), 13, 18)
            )
        )
        assertEquals("1. First\n2. Second\n3. Third", render(doc).transformedText)

        val quoteDoc = RichTextDocument(
            text = "Wise quote here",
            paragraphs = listOf(ParagraphRange(ParagraphType.Quote, 0, 15))
        )
        assertEquals("▎ Wise quote here", render(quoteDoc).transformedText)
    }

    @Test
    fun `empty document renders prefix for bullet, numbered, checklist, and quote`() {
        val cases = listOf(
            ParagraphType.BulletList to "• ",
            ParagraphType.NumberedList() to "1. ",
            ParagraphType.Checklist(checked = false) to "☐ ",
            ParagraphType.Checklist(checked = true) to "☑ ",
            ParagraphType.Quote to "▎ "
        )
        for ((type, expectedPrefix) in cases) {
            val doc = RichTextDocument(text = "", paragraphs = listOf(ParagraphRange(type, 0, 0)))
            val plan = render(doc)
            assertEquals(expectedPrefix, plan.transformedText)
            assertEquals(expectedPrefix.length, plan.originalToTransformedOffset(0))
            assertEquals(0, plan.transformedToOriginalOffset(0))
            assertEquals(0, plan.transformedToOriginalOffset(expectedPrefix.length))
        }
    }

    @Test
    fun `alignment paragraph styles merge contiguous lines and use LineBreak Paragraph`() {
        val doc = RichTextDocument(
            text = "Title 1\nTitle 2\nBody text",
            alignments = listOf(
                AlignmentRange(TextAlignment.Center, 0, 7),
                AlignmentRange(TextAlignment.Center, 8, 15)
            )
        )
        val plan = render(doc)
        assertEquals(1, plan.paragraphStyles.size)
        val style = plan.paragraphStyles[0]
        assertEquals(0, style.start)
        assertEquals(16, style.end)
        assertEquals(TextAlign.Center, style.style.textAlign)
        assertEquals(LineBreak.Paragraph, style.style.lineBreak)
        assertEquals(Hyphens.Auto, style.style.hyphens)
    }

    @Test
    fun `unaligned document produces zero paragraph styles`() {
        val doc = RichTextDocument(
            text = "Line 1\nLine 2",
            paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 0, 6))
        )
        val plan = render(doc)
        assertEquals("• Line 1\nLine 2", plan.transformedText)
        assertTrue(plan.paragraphStyles.isEmpty())
    }

    @Test
    fun `multiple enters on aligned paragraph keep alignment contiguous`() {
        var doc = RichTextDocument(
            text = "Paragraph",
            alignments = listOf(AlignmentRange(TextAlignment.Center, 0, 9))
        )
        doc = FormattingEngine.adjustSpansOnTextChange(doc, "Paragraph\n", 9, 0, 1, emptySet())
        doc = FormattingEngine.adjustSpansOnTextChange(doc, "Paragraph\n\n", 10, 0, 1, emptySet())
        val plan = render(doc)
        assertEquals(1, plan.paragraphStyles.size)
        assertEquals(0, plan.paragraphStyles[0].start)
        assertEquals(11, plan.paragraphStyles[0].end)
        assertEquals(TextAlign.Center, plan.paragraphStyles[0].style.textAlign)
    }

    @Test
    fun `checked checklist and struck-through link combine Underline and LineThrough`() {
        val doc = RichTextDocument(
            text = "Open item\nDone Link",
            spans = listOf(
                SpanRange(SpanType.Bold, 0, 4),
                SpanRange(SpanType.Link("https://example.com"), 15, 19)
            ),
            paragraphs = listOf(
                ParagraphRange(ParagraphType.Checklist(checked = false), 0, 9),
                ParagraphRange(ParagraphType.Checklist(checked = true), 10, 19)
            )
        )
        val plan = render(doc)
        assertEquals("☐ Open item\n☑ Done Link", plan.transformedText)

        val expectedCombined = TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
        assertTrue(
            plan.spanStyles.any { it.start == 19 && it.end == 23 && it.style.textDecoration == expectedCombined }
        )
        assertTrue(
            plan.spanStyles.any { it.start == 2 && it.end == 6 && it.style.fontWeight == FontWeight.Bold }
        )
    }

    @Test
    fun `external line-0 prefix avoids wedge at index 0 and subsequent lines replace preceding newline`() {
        val doc = RichTextDocument(
            text = "Hey\nHyy\n",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 3),
                ParagraphRange(ParagraphType.BulletList, 4, 7),
                ParagraphRange(ParagraphType.BulletList, 8, 8)
            )
        )
        val plan = RichTextOutputTransformation.buildRenderPlan(
            raw = doc.text,
            document = doc,
            useExternalLineZeroPrefix = true,
            lineZeroIndentSp = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp)
        )
        // Line 0 prefix is rendered externally (decorator / TextIndent + drawText)
        assertEquals("• ", plan.lineZeroPrefix?.prefix)
        assertEquals(0, plan.originalToTransformedOffset(0))
        // Line 1 & empty Line 2 replace their preceding '\n' so OffsetMappingCalculator is unambiguous
        assertEquals(2, plan.prefixInsertions.size)
        assertTrue(plan.prefixInsertions.all { it.replacesPrecedingNewline })
        assertEquals("Hey\n• Hyy\n• ", plan.transformedText)
        assertEquals(6, plan.originalToTransformedOffset(4))
        assertEquals(12, plan.originalToTransformedOffset(8))
        // Line 0 ParagraphStyle carries textIndent independently
        assertEquals(1, plan.paragraphStyles.size)
        assertEquals(0, plan.paragraphStyles[0].start)
        assertEquals(4, plan.paragraphStyles[0].end)
        assertEquals(14f, plan.paragraphStyles[0].style.textIndent?.firstLine?.value)
    }
}
