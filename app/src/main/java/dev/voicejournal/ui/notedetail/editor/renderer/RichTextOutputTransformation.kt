package dev.voicejournal.ui.notedetail.editor.renderer

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import dev.voicejournal.ui.notedetail.editor.model.TextAlignment

internal data class PrefixInsertion(
    val rawOffset: Int,
    val transformedStart: Int,
    val prefix: String,
    val type: ParagraphType,
    val replacesPrecedingNewline: Boolean = false
)

internal data class LineZeroPrefix(
    val prefix: String,
    val type: ParagraphType
)

internal data class StyleRange<T>(
    val style: T,
    val start: Int,
    val end: Int
)

internal data class RichTextRenderPlan(
    val transformedText: String,
    val originalToTransformed: IntArray,
    val transformedToOriginal: IntArray,
    val prefixInsertions: List<PrefixInsertion>,
    val lineZeroPrefix: LineZeroPrefix? = null,
    val spanStyles: List<StyleRange<SpanStyle>>,
    val paragraphStyles: List<StyleRange<ParagraphStyle>>
) {
    fun originalToTransformedOffset(offset: Int): Int {
        if (originalToTransformed.isEmpty()) return 0
        return originalToTransformed[offset.coerceIn(0, originalToTransformed.size - 1)]
    }

    fun transformedToOriginalOffset(offset: Int): Int {
        if (transformedToOriginal.isEmpty()) return 0
        return transformedToOriginal[offset.coerceIn(0, transformedToOriginal.size - 1)]
    }
}

class RichTextOutputTransformation(
    private val linkColor: Color = Color(0xFF2196F3),
    private val quoteColor: Color = Color(0xFF757575),
    private val codeBackground: Color = Color(0x28888888),
    private val codeTextColor: Color = Color.Unspecified,
    private val useExternalLineZeroPrefix: Boolean = false,
    private val lineZeroIndentSp: TextUnit = TextUnit.Unspecified,
    private val getDocument: () -> RichTextDocument
) : OutputTransformation {

    override fun TextFieldBuffer.transformOutput() {
        val document = getDocument()
        val raw = originalText.toString()
        val plan = buildRenderPlan(
            raw = raw,
            document = document,
            linkColor = linkColor,
            quoteColor = quoteColor,
            codeBackground = codeBackground,
            codeTextColor = codeTextColor,
            useExternalLineZeroPrefix = useExternalLineZeroPrefix,
            lineZeroIndentSp = lineZeroIndentSp
        )

        for (insertion in plan.prefixInsertions) {
            if (insertion.replacesPrecedingNewline) {
                // Replacing the preceding '\n' with "\n<prefix>" avoids Compose's ambiguous
                // zero-width insertion wedge (which defaults to WedgeAffinity.Start and places
                // both the cursor on Enter and double-tap selection starts BEFORE the prefix).
                val nlPos = insertion.transformedStart - 1
                replace(nlPos, nlPos + 1, "\n${insertion.prefix}")
            } else {
                replace(insertion.transformedStart, insertion.transformedStart, insertion.prefix)
            }
        }

        val bufLen = length
        for (range in plan.paragraphStyles) {
            val s = range.start.coerceIn(0, bufLen)
            val e = range.end.coerceIn(0, bufLen)
            if (s < e) {
                addStyle(range.style, s, e)
            }
        }

        for (range in plan.spanStyles) {
            val s = range.start.coerceIn(0, bufLen)
            val e = range.end.coerceIn(0, bufLen)
            if (s < e) {
                addStyle(range.style, s, e)
            }
        }
    }

    companion object {
        internal fun prefixForParagraphType(type: ParagraphType, number: Int = 1): String? = when (type) {
            is ParagraphType.BulletList -> "• "
            is ParagraphType.NumberedList -> "$number. "
            is ParagraphType.Checklist -> if (type.checked) "☑ " else "☐ "
            is ParagraphType.Quote -> "▎ "
            is ParagraphType.Heading -> null
        }

        internal fun resolveLineZeroPrefix(document: RichTextDocument): LineZeroPrefix? {
            val firstPara = document.paragraphs.firstOrNull { it.start == 0 } ?: return null
            val prefix = prefixForParagraphType(firstPara.type, number = 1) ?: return null
            return LineZeroPrefix(prefix = prefix, type = firstPara.type)
        }

        internal fun buildRenderPlan(
            raw: String,
            document: RichTextDocument,
            linkColor: Color = Color(0xFF2196F3),
            quoteColor: Color = Color(0xFF757575),
            codeBackground: Color = Color(0x28888888),
            codeTextColor: Color = Color.Unspecified,
            useExternalLineZeroPrefix: Boolean = false,
            lineZeroIndentSp: TextUnit = TextUnit.Unspecified
        ): RichTextRenderPlan {
            val lineZeroPrefix = if (useExternalLineZeroPrefix) resolveLineZeroPrefix(document) else null

            if (raw.isEmpty()) {
                if (useExternalLineZeroPrefix) {
                    return RichTextRenderPlan(
                        transformedText = "",
                        originalToTransformed = intArrayOf(0),
                        transformedToOriginal = intArrayOf(0),
                        prefixInsertions = emptyList(),
                        lineZeroPrefix = lineZeroPrefix,
                        spanStyles = emptyList(),
                        paragraphStyles = emptyList()
                    )
                }

                val emptyPara = document.paragraphs.firstOrNull { it.start == 0 }
                val emptyPrefix = emptyPara?.let { prefixForParagraphType(it.type, number = 1) }
                    ?: return RichTextRenderPlan(
                        transformedText = "",
                        originalToTransformed = intArrayOf(0),
                        transformedToOriginal = intArrayOf(0),
                        prefixInsertions = emptyList(),
                        spanStyles = emptyList(),
                        paragraphStyles = emptyList()
                    )

                val pType = emptyPara.type
                val prefixSpanStyles = when (pType) {
                    is ParagraphType.Quote -> listOf(
                        StyleRange(SpanStyle(color = quoteColor, fontWeight = FontWeight.Black), 0, emptyPrefix.length)
                    )
                    is ParagraphType.Checklist -> listOf(
                        StyleRange(SpanStyle(color = if (pType.checked) linkColor else quoteColor), 0, emptyPrefix.length)
                    )
                    else -> emptyList()
                }
                return RichTextRenderPlan(
                    transformedText = emptyPrefix,
                    originalToTransformed = intArrayOf(emptyPrefix.length),
                    transformedToOriginal = IntArray(emptyPrefix.length + 1) { 0 },
                    prefixInsertions = listOf(PrefixInsertion(0, 0, emptyPrefix, pType, replacesPrecedingNewline = false)),
                    spanStyles = prefixSpanStyles,
                    paragraphStyles = emptyList()
                )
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

            val originalToTransformed = IntArray(raw.length + 1)
            val transformedToOriginalList = ArrayList<Int>(raw.length + 64)
            val transformedBuilder = StringBuilder(raw.length + 32)
            val prefixInsertions = mutableListOf<PrefixInsertion>()

            var rawIdx = 0
            while (rawIdx <= raw.length) {
                val prefixEntry = prefixesByStart[rawIdx]
                if (prefixEntry != null && !(useExternalLineZeroPrefix && rawIdx == 0)) {
                    val (prefix, pType) = prefixEntry
                    val pStart = transformedBuilder.length
                    val replacesNewline = rawIdx > 0 && raw[rawIdx - 1] == '\n'
                    for (char in prefix) {
                        transformedToOriginalList.add(rawIdx)
                        transformedBuilder.append(char)
                    }
                    prefixInsertions.add(
                        PrefixInsertion(
                            rawOffset = rawIdx,
                            transformedStart = pStart,
                            prefix = prefix,
                            type = pType,
                            replacesPrecedingNewline = replacesNewline
                        )
                    )
                }

                originalToTransformed[rawIdx] = transformedBuilder.length

                if (rawIdx < raw.length) {
                    transformedToOriginalList.add(rawIdx)
                    transformedBuilder.append(raw[rawIdx])
                }
                rawIdx++
            }
            transformedToOriginalList.add(raw.length)

            val transformedText = transformedBuilder.toString()
            val transformedToOriginal = transformedToOriginalList.toIntArray()
            val spanStyles = mutableListOf<StyleRange<SpanStyle>>()
            val paragraphStyles = mutableListOf<StyleRange<ParagraphStyle>>()

            // 1. Style inserted prefixes
            for (insertion in prefixInsertions) {
                val pStart = insertion.transformedStart
                val pEnd = pStart + insertion.prefix.length
                when (val type = insertion.type) {
                    is ParagraphType.Quote -> {
                        spanStyles.add(StyleRange(SpanStyle(color = quoteColor, fontWeight = FontWeight.Black), pStart, pEnd))
                    }
                    is ParagraphType.Checklist -> {
                        spanStyles.add(StyleRange(SpanStyle(color = if (type.checked) linkColor else quoteColor), pStart, pEnd))
                    }
                    else -> Unit
                }
            }

            // 2. Paragraph spans FIRST so character spans layer cleanly on top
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
                        spanStyles.add(StyleRange(SpanStyle(fontWeight = FontWeight.Bold, fontSize = size), tStart, tEnd))
                    }
                    is ParagraphType.Quote -> {
                        spanStyles.add(StyleRange(SpanStyle(fontStyle = FontStyle.Italic, color = quoteColor), tStart, tEnd))
                    }
                    is ParagraphType.Checklist -> {
                        if (t.checked) {
                            spanStyles.add(StyleRange(SpanStyle(color = quoteColor), tStart, tEnd))
                        }
                    }
                    is ParagraphType.BulletList, is ParagraphType.NumberedList -> Unit
                }
            }

            // 2.5 Paragraph alignments & optional external line-0 TextIndent
            val activeAlignments = document.alignments
            val applyLine0Indent = lineZeroPrefix != null && lineZeroIndentSp != TextUnit.Unspecified
            val firstLineNl = transformedText.indexOf('\n')
            val line0EndWithNl = if (firstLineNl == -1) transformedText.length else firstLineNl + 1

            if (activeAlignments.isNotEmpty() || applyLine0Indent) {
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

                // If line 0 uses an external prefix indent, emit its ParagraphStyle independently so
                // subsequent aligned lines don't inherit the indent.
                var idx = 0
                if (applyLine0Indent && lines.isNotEmpty() && line0EndWithNl > 0) {
                    val line0Align = lines[0].alignment?.let {
                        when (it) {
                            TextAlignment.Center -> TextAlign.Center
                            TextAlignment.End -> TextAlign.End
                            TextAlignment.Start -> TextAlign.Start
                        }
                    }
                    paragraphStyles.add(
                        StyleRange(
                            ParagraphStyle(
                                textAlign = line0Align ?: TextAlign.Unspecified,
                                lineBreak = if (line0Align != null) LineBreak.Paragraph else LineBreak.Unspecified,
                                hyphens = if (line0Align != null) Hyphens.Auto else Hyphens.Unspecified,
                                textIndent = TextIndent(firstLine = lineZeroIndentSp)
                            ),
                            0,
                            line0EndWithNl
                        )
                    )
                    idx = 1
                }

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
                            paragraphStyles.add(
                                StyleRange(
                                    ParagraphStyle(
                                        textAlign = composeAlign,
                                        lineBreak = LineBreak.Paragraph,
                                        hyphens = Hyphens.Auto
                                    ),
                                    groupStart,
                                    groupEnd
                                )
                            )
                        }
                        idx = nextIdx
                    } else {
                        idx++
                    }
                }
            }

            // 3. Combined TextDecorations (Underline, Link, Strikethrough, checked Checklist)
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
                    spanStyles.add(
                        StyleRange(
                            SpanStyle(textDecoration = TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))),
                            tSegStart,
                            tSegEnd
                        )
                    )
                } else if (hasU) {
                    spanStyles.add(StyleRange(SpanStyle(textDecoration = TextDecoration.Underline), tSegStart, tSegEnd))
                } else if (hasS) {
                    spanStyles.add(StyleRange(SpanStyle(textDecoration = TextDecoration.LineThrough), tSegStart, tSegEnd))
                }
            }

            // 4. Character spans
            for (span in document.spans) {
                val rawStart = span.start.coerceIn(0, raw.length)
                val rawEnd = span.end.coerceIn(0, raw.length)
                if (rawStart >= rawEnd) continue

                val tStart = originalToTransformed[rawStart]
                val tEnd = originalToTransformed[rawEnd]
                if (tStart >= tEnd) continue

                when (val t = span.type) {
                    is SpanType.Bold -> spanStyles.add(StyleRange(SpanStyle(fontWeight = FontWeight.Bold), tStart, tEnd))
                    is SpanType.Italic -> spanStyles.add(StyleRange(SpanStyle(fontStyle = FontStyle.Italic), tStart, tEnd))
                    is SpanType.Underline, is SpanType.Strikethrough -> Unit
                    is SpanType.Code -> spanStyles.add(
                        StyleRange(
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
                    )
                    is SpanType.Highlight -> spanStyles.add(
                        StyleRange(
                            SpanStyle(
                                background = Color(t.colorArgb),
                                color = Color(0xFF121212)
                            ),
                            tStart,
                            tEnd
                        )
                    )
                    is SpanType.Link -> spanStyles.add(
                        StyleRange(SpanStyle(color = linkColor), tStart, tEnd)
                    )
                }
            }

            return RichTextRenderPlan(
                transformedText = transformedText,
                originalToTransformed = originalToTransformed,
                transformedToOriginal = transformedToOriginal,
                prefixInsertions = prefixInsertions,
                lineZeroPrefix = lineZeroPrefix,
                spanStyles = spanStyles,
                paragraphStyles = paragraphStyles
            )
        }
    }
}
