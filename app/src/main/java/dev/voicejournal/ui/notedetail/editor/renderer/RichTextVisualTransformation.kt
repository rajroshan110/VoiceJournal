package dev.voicejournal.ui.notedetail.editor.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import dev.voicejournal.ui.notedetail.editor.model.TextAlignment

class RichTextVisualTransformation(
    private val linkColor: Color = Color(0xFF2196F3),
    private val quoteColor: Color = Color(0xFF757575),
    private val codeBackground: Color = Color(0x28888888),
    private val codeTextColor: Color = Color.Unspecified,
    private val getDocument: () -> RichTextDocument
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val document = getDocument()
        val raw = text.text
        if (raw.isEmpty()) {
            val emptyPara = document.paragraphs.firstOrNull { it.start == 0 }
            val emptyPrefix = when (val t = emptyPara?.type) {
                is ParagraphType.BulletList -> "• "
                is ParagraphType.NumberedList -> "1. "
                is ParagraphType.Checklist -> if (t.checked) "☑ " else "☐ "
                is ParagraphType.Quote -> "▎ "
                else -> null
            } ?: return TransformedText(text, OffsetMapping.Identity)

            val emptyBuilder = AnnotatedString.Builder()
            emptyBuilder.append(emptyPrefix)
            when (val t = emptyPara?.type) {
                is ParagraphType.Quote -> emptyBuilder.addStyle(
                    SpanStyle(color = quoteColor, fontWeight = FontWeight.Black),
                    0,
                    emptyPrefix.length
                )
                is ParagraphType.Checklist -> emptyBuilder.addStyle(
                    SpanStyle(color = if (t.checked) linkColor else quoteColor),
                    0,
                    emptyPrefix.length
                )
                else -> Unit
            }
            val emptyOffsetMapping = object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = emptyPrefix.length
                override fun transformedToOriginal(offset: Int): Int = 0
            }
            return TransformedText(emptyBuilder.toAnnotatedString(), emptyOffsetMapping)
        }

        // Determine line prefixes for ParagraphTypes
        val prefixesByStart = mutableMapOf<Int, Pair<String, ParagraphType>>()
        var currentNumber = 0
        val sortedParas = document.paragraphs.sortedBy { it.start }

        for (i in sortedParas.indices) {
            val para = sortedParas[i]
            val prev = if (i > 0) sortedParas[i - 1] else null
            when (para.type) {
                is ParagraphType.BulletList -> {
                    prefixesByStart[para.start] = "• " to para.type
                }
                is ParagraphType.NumberedList -> {
                    val isAdjacent = prev != null && prev.type is ParagraphType.NumberedList &&
                            (prev.end == para.start || prev.end + 1 >= para.start)
                    currentNumber = if (isAdjacent) currentNumber + 1 else 1
                    prefixesByStart[para.start] = "$currentNumber. " to para.type
                }
                is ParagraphType.Checklist -> {
                    prefixesByStart[para.start] = (if (para.type.checked) "☑ " else "☐ ") to para.type
                }
                is ParagraphType.Quote -> {
                    prefixesByStart[para.start] = "▎ " to para.type
                }
                is ParagraphType.Heading -> { /* No prefix */ }
            }
        }

        // Build transformed text and bi-directional offset mapping
        val originalToTransformed = IntArray(raw.length + 1)
        val transformedToOriginal = ArrayList<Int>(raw.length + 64)
        val builder = AnnotatedString.Builder()
        val transformedText = StringBuilder(raw.length + 32)
        val prefixRanges = mutableListOf<Triple<Int, Int, ParagraphType>>()

        var rawIdx = 0
        while (rawIdx <= raw.length) {
            val prefixEntry = prefixesByStart[rawIdx]
            if (prefixEntry != null) {
                val (prefix, pType) = prefixEntry
                val pStart = builder.length
                for (char in prefix) {
                    transformedToOriginal.add(rawIdx)
                    builder.append(char)
                    transformedText.append(char)
                }
                val pEnd = builder.length
                prefixRanges.add(Triple(pStart, pEnd, pType))
            }

            originalToTransformed[rawIdx] = builder.length

            if (rawIdx < raw.length) {
                transformedToOriginal.add(rawIdx)
                builder.append(raw[rawIdx])
                transformedText.append(raw[rawIdx])
            }
            rawIdx++
        }
        // Terminal mapping for end-of-text cursor position
        transformedToOriginal.add(raw.length)

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                return originalToTransformed[clamped]
            }

            override fun transformedToOriginal(offset: Int): Int {
                if (transformedToOriginal.isEmpty()) return 0
                val clamped = offset.coerceIn(0, transformedToOriginal.size - 1)
                return transformedToOriginal[clamped]
            }
        }

        // 1. Style prefixes (quote bar styled with quoteColor, bullets and numbers in regular font)
        for ((pStart, pEnd, type) in prefixRanges) {
            when (type) {
                is ParagraphType.Quote -> {
                    builder.addStyle(SpanStyle(color = quoteColor, fontWeight = FontWeight.Black), pStart, pEnd)
                }
                is ParagraphType.Checklist -> {
                    builder.addStyle(SpanStyle(color = if (type.checked) linkColor else quoteColor), pStart, pEnd)
                }
                else -> { /* Normal text appearance for bullet & number prefixes */ }
            }
        }

        // 2. Apply Paragraph Spans FIRST (so character spans like Bold, Italic layer on top)
        for (para in document.paragraphs) {
            val rawStart = para.start.coerceIn(0, raw.length)
            val rawEnd = para.end.coerceIn(0, raw.length)
            if (rawStart >= rawEnd) continue

            val tStart = originalToTransformed[rawStart]
            val tEnd = originalToTransformed[rawEnd]
            if (tStart >= tEnd) continue

            when (val t = para.type) {
                is ParagraphType.Heading -> {
                    val size = when (t.level) {
                        1 -> 24.sp
                        2 -> 20.sp
                        3 -> 18.sp
                        4 -> 16.sp
                        5 -> 15.sp
                        else -> 14.sp
                    }
                    builder.addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = size), tStart, tEnd)
                }
                is ParagraphType.Quote -> {
                    builder.addStyle(
                        SpanStyle(
                            fontStyle = FontStyle.Italic,
                            color = quoteColor
                        ),
                        tStart,
                        tEnd
                    )
                }
                is ParagraphType.Checklist -> {
                    if (t.checked) {
                        builder.addStyle(SpanStyle(color = quoteColor), tStart, tEnd)
                    }
                }
                is ParagraphType.BulletList, is ParagraphType.NumberedList -> {
                    // Do NOT override font weight on list text so manual Bold, Italic works cleanly
                }
            }
        }

        // 2.5 Apply Paragraph Alignments
        // All explicit alignments in document.alignments (Start, Center, End) receive ParagraphStyles
        // with balanced line-wrapping and automatic hyphenation to prevent awkward premature line breaks.
        // Unaligned text (not in document.alignments) generates 0 ParagraphStyle objects,
        // completely preserving natural Compose flow and standard list/quote spacing.
        val activeAlignments = document.alignments

        if (activeAlignments.isNotEmpty()) {
            data class LineInfo(
                val start: Int,
                val endWithNl: Int,
                val alignment: TextAlignment?
            )

            val lines = mutableListOf<LineInfo>()
            var lineStart = 0
            while (lineStart <= transformedText.length) {
                val nextNl = transformedText.indexOf('\n', lineStart)
                val lineEndWithNl = if (nextNl == -1) transformedText.length else nextNl + 1

                val rawPos = if (lineStart < transformedToOriginal.size) transformedToOriginal[lineStart] else raw.length
                val align = activeAlignments.firstOrNull { it.start <= rawPos && rawPos <= it.end }?.alignment

                lines.add(LineInfo(lineStart, lineEndWithNl, align))

                if (nextNl == -1) break
                lineStart = nextNl + 1
            }

            // Merge contiguous lines with the same non-default alignment into a single ParagraphStyle
            var idx = 0
            while (idx < lines.size) {
                val currentAlign = lines[idx].alignment
                if (currentAlign != null) {
                    val groupStart = lines[idx].start
                    var groupEnd = lines[idx].endWithNl
                    var nextIdx = idx + 1
                    while (nextIdx < lines.size && lines[nextIdx].alignment == currentAlign) {
                        groupEnd = maxOf(groupEnd, lines[nextIdx].endWithNl)
                        nextIdx++
                    }

                    val composeAlign = when (currentAlign) {
                        TextAlignment.Center -> TextAlign.Center
                        TextAlignment.End -> TextAlign.End
                        TextAlignment.Start -> TextAlign.Start
                    }
                    if (groupStart < groupEnd) {
                        builder.addStyle(
                            ParagraphStyle(
                                textAlign = composeAlign,
                                lineBreak = LineBreak.Paragraph,
                                hyphens = Hyphens.Auto
                            ),
                            groupStart,
                            groupEnd
                        )
                    }
                    idx = nextIdx
                } else {
                    idx++
                }
            }
        }

        // 3. Pre-process TextDecorations to combine overlapping Underline, Link, Strikethrough, and checked Checklist items
        val underlineRanges = document.spans
            .filter { it.type is SpanType.Underline || it.type is SpanType.Link }
            .map { it.start.coerceIn(0, raw.length) to it.end.coerceIn(0, raw.length) }
        val strikeRanges = document.spans
            .filter { it.type is SpanType.Strikethrough }
            .map { it.start.coerceIn(0, raw.length) to it.end.coerceIn(0, raw.length) } +
            document.paragraphs
                .filter { it.type is ParagraphType.Checklist && it.type.checked }
                .map { it.start.coerceIn(0, raw.length) to it.end.coerceIn(0, raw.length) }
                .filter { (s, e) -> s < e }

        val decorationPoints = (underlineRanges.flatMap { listOf(it.first, it.second) } +
                strikeRanges.flatMap { listOf(it.first, it.second) })
            .distinct()
            .sorted()

        for (k in 0 until decorationPoints.size - 1) {
            val rawSegStart = decorationPoints[k]
            val rawSegEnd = decorationPoints[k + 1]
            if (rawSegStart >= rawSegEnd) continue

            val tSegStart = originalToTransformed[rawSegStart]
            val tSegEnd = originalToTransformed[rawSegEnd]
            if (tSegStart >= tSegEnd) continue

            val hasU = underlineRanges.any { (s, e) -> s <= rawSegStart && e >= rawSegEnd }
            val hasS = strikeRanges.any { (s, e) -> s <= rawSegStart && e >= rawSegEnd }
            if (hasU && hasS) {
                builder.addStyle(SpanStyle(textDecoration = TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))), tSegStart, tSegEnd)
            } else if (hasU) {
                builder.addStyle(SpanStyle(textDecoration = TextDecoration.Underline), tSegStart, tSegEnd)
            } else if (hasS) {
                builder.addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), tSegStart, tSegEnd)
            }
        }

        // 4. Apply Character Spans
        for (span in document.spans) {
            val rawStart = span.start.coerceIn(0, raw.length)
            val rawEnd = span.end.coerceIn(0, raw.length)
            if (rawStart >= rawEnd) continue

            val tStart = originalToTransformed[rawStart]
            val tEnd = originalToTransformed[rawEnd]
            if (tStart >= tEnd) continue

            when (val t = span.type) {
                is SpanType.Bold -> builder.addStyle(SpanStyle(fontWeight = FontWeight.Bold), tStart, tEnd)
                is SpanType.Italic -> builder.addStyle(SpanStyle(fontStyle = FontStyle.Italic), tStart, tEnd)
                is SpanType.Underline, is SpanType.Strikethrough -> { /* Handled above */ }
                is SpanType.Code -> builder.addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        letterSpacing = (-0.2).sp,
                        background = codeBackground,
                        color = codeTextColor
                    ),
                    tStart,
                    tEnd
                )
                is SpanType.Highlight -> builder.addStyle(
                    SpanStyle(
                        background = Color(t.colorArgb),
                        color = Color(0xFF121212)
                    ),
                    tStart,
                    tEnd
                )
                is SpanType.Link -> builder.addStyle(
                    SpanStyle(
                        color = linkColor
                    ),
                    tStart,
                    tEnd
                )
            }
        }

        val transformed = builder.toAnnotatedString()
        return TransformedText(transformed, offsetMapping)
    }
}
