package dev.voicejournal.ui.notedetail.editor.serializer

import dev.voicejournal.ui.notedetail.editor.model.ParagraphRange
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanRange
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextHtmlSerializerTest {

    @Test
    fun `toHtml and fromHtml preserves link URLs accurately`() {
        val originalDoc = RichTextDocument(
            text = "Visit VoiceJournal or Google today.",
            spans = listOf(
                SpanRange(SpanType.Link("https://voicejournal.dev"), 6, 18),
                SpanRange(SpanType.Link("https://google.com/search?q=test#anchor"), 22, 28)
            )
        )

        val html = RichTextHtmlSerializer.toHtml(originalDoc)
        assertEquals(
            "Visit <a href=\"https://voicejournal.dev\">VoiceJournal</a> or <a href=\"https://google.com/search?q=test#anchor\">Google</a> today.",
            html
        )

        val restoredDoc = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(originalDoc.text, restoredDoc.text)
        assertEquals(2, restoredDoc.spans.size)

        val link1 = restoredDoc.spans[0]
        assertEquals(6, link1.start)
        assertEquals(18, link1.end)
        assertTrue(link1.type is SpanType.Link)
        assertEquals("https://voicejournal.dev", (link1.type as SpanType.Link).url)

        val link2 = restoredDoc.spans[1]
        assertEquals(22, link2.start)
        assertEquals(28, link2.end)
        assertTrue(link2.type is SpanType.Link)
        assertEquals("https://google.com/search?q=test#anchor", (link2.type as SpanType.Link).url)
    }

    @Test
    fun `fromHtml parses note containing ONLY a link without other tags`() {
        val html = "<a href=\"https://example.org\">Click Here</a>"
        val doc = RichTextHtmlSerializer.fromHtml(html)
        assertEquals("Click Here", doc.text)
        assertEquals(1, doc.spans.size)
        assertEquals(SpanType.Link("https://example.org"), doc.spans[0].type)
        assertEquals(0, doc.spans[0].start)
        assertEquals(10, doc.spans[0].end)
    }

    @Test
    fun `fromHtml parses note containing ONLY a list without other tags`() {
        val html = "<ul><li>Single Item</li></ul>"
        val doc = RichTextHtmlSerializer.fromHtml(html)
        assertEquals("Single Item", doc.text)
        assertEquals(1, doc.paragraphs.size)
        assertEquals(ParagraphType.BulletList, doc.paragraphs[0].type)
        assertEquals(0, doc.paragraphs[0].start)
        assertEquals(11, doc.paragraphs[0].end)
    }

    @Test
    fun `toHtml groups consecutive bullet list paragraphs under single ul`() {
        val text = "Apple\nBanana\nCherry"
        val doc = RichTextDocument(
            text = text,
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 5),
                ParagraphRange(ParagraphType.BulletList, 6, 12),
                ParagraphRange(ParagraphType.BulletList, 13, 19)
            )
        )

        val html = RichTextHtmlSerializer.toHtml(doc)
        assertEquals("<ul><li>Apple</li>\n<li>Banana</li>\n<li>Cherry</li></ul>", html)

        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(3, restored.paragraphs.size)
        assertTrue(restored.paragraphs.all { it.type is ParagraphType.BulletList })
    }

    @Test
    fun `toHtml groups consecutive numbered list paragraphs under single ol`() {
        val text = "Step 1\nStep 2"
        val doc = RichTextDocument(
            text = text,
            paragraphs = listOf(
                ParagraphRange(ParagraphType.NumberedList(), 0, 6),
                ParagraphRange(ParagraphType.NumberedList(), 7, 13)
            )
        )

        val html = RichTextHtmlSerializer.toHtml(doc)
        assertEquals("<ol><li>Step 1</li>\n<li>Step 2</li></ol>", html)

        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(2, restored.paragraphs.size)
        assertTrue(restored.paragraphs.all { it.type is ParagraphType.NumberedList })
    }

    @Test
    fun `toHtml handles adjacent different list types properly`() {
        val text = "Bullet item\nNumbered item"
        val doc = RichTextDocument(
            text = text,
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 11),
                ParagraphRange(ParagraphType.NumberedList(), 12, 25)
            )
        )

        val html = RichTextHtmlSerializer.toHtml(doc)
        assertEquals("<ul><li>Bullet item</li></ul>\n<ol><li>Numbered item</li></ol>", html)

        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(2, restored.paragraphs.size)
        assertEquals(ParagraphType.BulletList, restored.paragraphs[0].type)
        assertEquals(ParagraphType.NumberedList(), restored.paragraphs[1].type)
    }

    @Test
    fun `toHtml handles separated list groups with intervening plain paragraph correctly`() {
        val text = "Item 1\nPlain text in middle\nItem 2"
        val doc = RichTextDocument(
            text = text,
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 6),
                ParagraphRange(ParagraphType.BulletList, 28, 34)
            )
        )

        val html = RichTextHtmlSerializer.toHtml(doc)
        assertEquals("<ul><li>Item 1</li></ul>\nPlain text in middle\n<ul><li>Item 2</li></ul>", html)

        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(2, restored.paragraphs.size)
        assertEquals(0, restored.paragraphs[0].start)
        assertEquals(6, restored.paragraphs[0].end)
        assertEquals(28, restored.paragraphs[1].start)
        assertEquals(34, restored.paragraphs[1].end)
    }

    @Test
    fun `fromHtml safely handles HTML entities`() {
        val html = "Tom &amp; Jerry &lt;3 cheese &quot;always&quot;"
        val doc = RichTextHtmlSerializer.fromHtml(html)
        assertEquals("Tom & Jerry <3 cheese \"always\"", doc.text)
    }

    @Test
    fun `fromHtml loads plain text notes literally without converting markdown symbols into spans`() {
        val plainTextWithSymbols = "This is **bold 1** and ~~strike 1~~ followed by **bold 2** and `code`."
        val doc = RichTextHtmlSerializer.fromHtml(plainTextWithSymbols)

        assertEquals(plainTextWithSymbols, doc.text)
        assertTrue(doc.spans.isEmpty())
    }

    @Test
    fun `fromHtml safely handles asterisks, underscores, and hashes without corrupting text or spans`() {
        val raw = "# Header and *item* and _note_ and file_name_final.txt"
        val doc = RichTextHtmlSerializer.fromHtml(raw)

        assertEquals(raw, doc.text)
        assertTrue(doc.spans.isEmpty())
        assertTrue(doc.paragraphs.isEmpty())
    }

    @Test
    fun `toHtml and fromHtml roundtrips combined formatting`() {
        val text = "Bold Title\nQuoted insight here\nHighlighted point"
        val doc = RichTextDocument(
            text = text,
            spans = listOf(
                SpanRange(SpanType.Bold, 0, 10),
                SpanRange(SpanType.Highlight(), 31, 48)
            ),
            paragraphs = listOf(
                ParagraphRange(ParagraphType.Heading(1), 0, 10),
                ParagraphRange(ParagraphType.Quote, 11, 30)
            )
        )

        val html = RichTextHtmlSerializer.toHtml(doc)
        val restored = RichTextHtmlSerializer.fromHtml(html)

        assertEquals(doc.text, restored.text)
        assertEquals(2, restored.spans.size)
        assertEquals(2, restored.paragraphs.size)
    }

    @Test
    fun `fromHtml normalizes multiline ol and ul blocks into per line paragraphs`() {
        val html = "<ol>Line 1\nLine 2\nLine 3</ol>"
        val doc = RichTextHtmlSerializer.fromHtml(html)

        assertEquals("Line 1\nLine 2\nLine 3", doc.text)
        assertEquals(3, doc.paragraphs.size)
        assertEquals(0, doc.paragraphs[0].start)
        assertEquals(6, doc.paragraphs[0].end)
        assertEquals(7, doc.paragraphs[1].start)
        assertEquals(13, doc.paragraphs[1].end)
        assertEquals(14, doc.paragraphs[2].start)
        assertEquals(20, doc.paragraphs[2].end)
    }

    @Test
    fun `toHtml and fromHtml losslessly roundtrips raw angle brackets and ampersands`() {
        val raw = "x < y && y > z and 5 > 3 & AT&T <tag>"
        val doc = RichTextDocument(text = raw)

        val html = RichTextHtmlSerializer.toHtml(doc)
        assertEquals("x &lt; y &amp;&amp; y &gt; z and 5 &gt; 3 &amp; AT&amp;T &lt;tag&gt;", html)

        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(raw, restored.text)
        assertTrue(restored.spans.isEmpty())
        assertTrue(restored.paragraphs.isEmpty())
    }

    @Test
    fun `special characters inside formatted spans roundtrip identically`() {
        val text = "Before a < b & c > d After"
        val doc = RichTextDocument(
            text = text,
            spans = listOf(SpanRange(SpanType.Bold, 7, 20)) // "a < b & c > d" in Bold
        )

        val html = RichTextHtmlSerializer.toHtml(doc)
        assertEquals("Before <b>a &lt; b &amp; c &gt; d</b> After", html)

        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(text, restored.text)
        assertEquals(1, restored.spans.size)
        val boldSpan = restored.spans[0]
        assertEquals(7, boldSpan.start)
        assertEquals(20, boldSpan.end)
        assertEquals(SpanType.Bold, boldSpan.type)
    }

    @Test
    fun `fromHtml parses pre tags and nested pre code tags as Code spans`() {
        val htmlWithPre = "<p>Here is <pre>val num = 42</pre> in pre</p>"
        val doc1 = RichTextHtmlSerializer.fromHtml(htmlWithPre)

        assertEquals("Here is val num = 42 in pre", doc1.text)
        assertEquals(1, doc1.spans.size)
        assertEquals(SpanType.Code, doc1.spans[0].type)
        assertEquals("val num = 42", doc1.text.substring(doc1.spans[0].start, doc1.spans[0].end))

        val htmlWithPreCode = "<pre><code>fun test() = Unit</code></pre>"
        val doc2 = RichTextHtmlSerializer.fromHtml(htmlWithPreCode)

        assertEquals("fun test() = Unit", doc2.text)
        assertEquals(1, doc2.spans.size)
        assertEquals(SpanType.Code, doc2.spans[0].type)
        assertEquals("fun test() = Unit", doc2.text.substring(doc2.spans[0].start, doc2.spans[0].end))
    }

    @Test
    fun `link URL with ampersand query params roundtrips across multiple cycles without double-escaping`() {
        val url = "https://example.com/search?a=1&b=2&c=3"
        val original = RichTextDocument(
            text = "Search",
            spans = listOf(SpanRange(SpanType.Link(url), 0, 6))
        )

        val html1 = RichTextHtmlSerializer.toHtml(original)
        val doc1 = RichTextHtmlSerializer.fromHtml(html1)
        val html2 = RichTextHtmlSerializer.toHtml(doc1)
        val doc2 = RichTextHtmlSerializer.fromHtml(html2)

        assertEquals(html1, html2)
        assertEquals(url, (doc1.spans[0].type as SpanType.Link).url)
        assertEquals(url, (doc2.spans[0].type as SpanType.Link).url)
    }

    @Test
    fun `fromHtml preserves literal angle brackets alongside real HTML tags and handles br`() {
        val html = "<b>Note</b>: if x < 5 and y > 2<br/>Next line List<String>"
        val doc = RichTextHtmlSerializer.fromHtml(html)

        assertEquals("Note: if x < 5 and y > 2\nNext line List<String>", doc.text)
        assertEquals(1, doc.spans.size)
        assertEquals(SpanType.Bold, doc.spans[0].type)
        assertEquals(0, doc.spans[0].start)
        assertEquals(4, doc.spans[0].end)
    }

    @Test
    fun `custom highlight color and flexible text-align CSS roundtrip cleanly`() {
        val customColor = 0xFF81D4FAL
        val original = RichTextDocument(
            text = "Cyan highlight",
            spans = listOf(SpanRange(SpanType.Highlight(customColor), 0, 14))
        )
        val html = RichTextHtmlSerializer.toHtml(original)
        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(customColor, (restored.spans[0].type as SpanType.Highlight).colorArgb)

        val alignHtml = "<p style=\"text-align:   end\">Right</p>\n<p style=\"text-align:  start\">Left</p>"
        val alignDoc = RichTextHtmlSerializer.fromHtml(alignHtml)
        assertEquals(2, alignDoc.alignments.size)
        assertEquals(dev.voicejournal.ui.notedetail.editor.model.TextAlignment.End, alignDoc.alignments[0].alignment)
        assertEquals(dev.voicejournal.ui.notedetail.editor.model.TextAlignment.Start, alignDoc.alignments[1].alignment)
    }

    @Test
    fun `empty bullet, numbered, and quote items survive html save and reload roundtrip`() {
        // Middle blank bullet + trailing blank bullet (matches device test case)
        val doc = RichTextDocument(
            text = "Hey\nThere\nRaj\n\nRoshan\n",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.BulletList, 0, 3),
                ParagraphRange(ParagraphType.BulletList, 4, 9),
                ParagraphRange(ParagraphType.BulletList, 10, 13),
                ParagraphRange(ParagraphType.BulletList, 14, 14),
                ParagraphRange(ParagraphType.BulletList, 15, 21),
                ParagraphRange(ParagraphType.BulletList, 22, 22)
            )
        ).normalize()

        val html = RichTextHtmlSerializer.toHtml(doc)
        assertEquals(
            "<ul><li>Hey</li>\n<li>There</li>\n<li>Raj</li>\n<li></li>\n<li>Roshan</li>\n<li></li></ul>",
            html
        )

        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(doc.text, restored.text)
        assertEquals(6, restored.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.BulletList, 14, 14), restored.paragraphs[3])
        assertEquals(ParagraphRange(ParagraphType.BulletList, 22, 22), restored.paragraphs[5])

        // Empty numbered item and empty quote
        val mixed = RichTextDocument(
            text = "One\n\nQuote\n",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.NumberedList(), 0, 3),
                ParagraphRange(ParagraphType.NumberedList(), 4, 4),
                ParagraphRange(ParagraphType.Quote, 5, 10),
                ParagraphRange(ParagraphType.Quote, 11, 11)
            )
        ).normalize()
        val mixedRestored = RichTextHtmlSerializer.fromHtml(RichTextHtmlSerializer.toHtml(mixed))
        assertEquals(mixed.text, mixedRestored.text)
        assertEquals(4, mixedRestored.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.NumberedList(), 4, 4), mixedRestored.paragraphs[1])
        assertEquals(ParagraphRange(ParagraphType.Quote, 11, 11), mixedRestored.paragraphs[3])

        // Standalone leading empty bullet before plain text
        val leadingEmpty = RichTextDocument(
            text = "\nAfter",
            paragraphs = listOf(ParagraphRange(ParagraphType.BulletList, 0, 0))
        ).normalize()
        val leadingRestored = RichTextHtmlSerializer.fromHtml(RichTextHtmlSerializer.toHtml(leadingEmpty))
        assertEquals("\nAfter", leadingRestored.text)
        assertEquals(listOf(ParagraphRange(ParagraphType.BulletList, 0, 0)), leadingRestored.paragraphs)
    }

    @Test
    fun `checklist roundtrips checked states, stays separate from bullets, and preserves blank items`() {
        val doc = RichTextDocument(
            text = "Todo 1\nDone 2\n\nBullet",
            paragraphs = listOf(
                ParagraphRange(ParagraphType.Checklist(checked = false), 0, 6),
                ParagraphRange(ParagraphType.Checklist(checked = true), 7, 13),
                ParagraphRange(ParagraphType.Checklist(checked = false), 14, 14),
                ParagraphRange(ParagraphType.BulletList, 15, 21)
            )
        ).normalize()

        val html = RichTextHtmlSerializer.toHtml(doc)
        assertEquals(
            "<ul data-type=\"checklist\"><li data-checked=\"false\">Todo 1</li>\n<li data-checked=\"true\">Done 2</li>\n<li data-checked=\"false\"></li></ul>\n<ul><li>Bullet</li></ul>",
            html
        )

        val restored = RichTextHtmlSerializer.fromHtml(html)
        assertEquals(doc.text, restored.text)
        assertEquals(4, restored.paragraphs.size)
        assertEquals(ParagraphRange(ParagraphType.Checklist(checked = false), 0, 6), restored.paragraphs[0])
        assertEquals(ParagraphRange(ParagraphType.Checklist(checked = true), 7, 13), restored.paragraphs[1])
        assertEquals(ParagraphRange(ParagraphType.Checklist(checked = false), 14, 14), restored.paragraphs[2])
        assertEquals(ParagraphRange(ParagraphType.BulletList, 15, 21), restored.paragraphs[3])
    }
}
