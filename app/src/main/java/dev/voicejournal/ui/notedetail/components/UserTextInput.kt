package dev.voicejournal.ui.notedetail.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.notedetail.editor.engine.RichTextState
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import dev.voicejournal.ui.notedetail.editor.renderer.RichTextOutputTransformation
import dev.voicejournal.ui.notedetail.editor.renderer.RichTextRenderPlan
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Returns the raw start offset of a Checklist paragraph if [position] lands on its
 * `☐ ` / `☑ ` prefix bounds (with left-side slop so tapping the text starts editing),
 * or null otherwise.
 */
internal fun findChecklistPrefixAtPosition(
    document: RichTextDocument,
    layout: TextLayoutResult,
    renderPlan: RichTextRenderPlan,
    position: Offset,
    leftPaddingPx: Float,
    lineZeroPrefixWidthPx: Float = 0f
): Int? {
    val checklists = document.paragraphs.filter { it.type is ParagraphType.Checklist }
    if (checklists.isEmpty()) return null
    val textLen = layout.layoutInput.text.length

    for (para in checklists) {
        val rawStart = para.start.coerceIn(0, document.length)
        if (rawStart == 0 && renderPlan.lineZeroPrefix?.type is ParagraphType.Checklist) {
            if (document.isEmpty) {
                val rect = layout.getCursorRect(0)
                val left = -leftPaddingPx
                val right = lineZeroPrefixWidthPx
                val top = rect.top - 4f
                val bottom = rect.bottom + 4f
                if (position.x in left..right && position.y in top..bottom) return 0
            } else {
                val rect = layout.getCursorRect(0)
                val left = rect.left - lineZeroPrefixWidthPx - leftPaddingPx
                val right = rect.left
                val top = rect.top - 4f
                val bottom = rect.bottom + 4f
                if (position.x in left..right && position.y in top..bottom) return 0
            }
            continue
        }

        if (textLen < 2) continue
        val tLineStart = renderPlan.originalToTransformedOffset(rawStart) - 2
        if (tLineStart < 0 || tLineStart >= textLen) continue
        val boxStart = layout.getBoundingBox(tLineStart)
        val boxEnd = layout.getBoundingBox((tLineStart + 1).coerceAtMost(textLen - 1))
        val top = minOf(boxStart.top, boxEnd.top) - 4f
        val bottom = maxOf(boxStart.bottom, boxEnd.bottom) + 4f
        val left = minOf(boxStart.left, boxEnd.left) - leftPaddingPx
        val right = maxOf(boxStart.right, boxEnd.right)
        if (position.x in left..right && position.y in top..bottom) {
            return rawStart
        }
    }
    return null
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserTextInput(
    richTextState: RichTextState,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {}
) {
    val colors = AppTheme.colors
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary)

    // Line 0 has no preceding '\n' to replace, so rendering its prefix externally
    // (decorator when empty, TextIndent + drawText when non-empty) prevents Compose's
    // zero-width wedge ambiguity at index 0 — cursor & double-tap selection never land before it.
    val lineZeroPrefix = remember(richTextState.document) {
        RichTextOutputTransformation.resolveLineZeroPrefix(richTextState.document)
    }
    val lineZeroPrefixStyle = remember(lineZeroPrefix, bodyStyle, colors) {
        when (val t = lineZeroPrefix?.type) {
            is ParagraphType.Quote -> bodyStyle.copy(color = colors.textSecondary, fontWeight = FontWeight.Black)
            is ParagraphType.Checklist -> bodyStyle.copy(color = if (t.checked) colors.primary else colors.textSecondary)
            else -> bodyStyle
        }
    }
    val lineZeroPrefixLayout = remember(lineZeroPrefix?.prefix, lineZeroPrefixStyle) {
        lineZeroPrefix?.let {
            textMeasurer.measure(text = it.prefix, style = lineZeroPrefixStyle)
        }
    }
    val lineZeroPrefixWidthPx = lineZeroPrefixLayout?.size?.width?.toFloat() ?: 0f
    val lineZeroIndentSp = remember(lineZeroPrefixWidthPx, density) {
        if (lineZeroPrefixWidthPx > 0f) with(density) { lineZeroPrefixWidthPx.toSp() } else TextUnit.Unspecified
    }

    // Re-create OutputTransformation whenever the formatted document, theme colors, or indent change
    // so BTF2 re-applies styles immediately even when raw text didn't change.
    val outputTransformation = remember(richTextState.document, colors, lineZeroIndentSp) {
        RichTextOutputTransformation(
            linkColor = colors.primary,
            quoteColor = colors.textSecondary,
            codeBackground = colors.surfaceVariant,
            codeTextColor = colors.textPrimary,
            useExternalLineZeroPrefix = true,
            lineZeroIndentSp = lineZeroIndentSp
        ) { richTextState.document }
    }

    val textSelectionColors = remember(colors.primary) {
        TextSelectionColors(
            handleColor = colors.primary,
            backgroundColor = colors.primary.copy(alpha = 0.35f)
        )
    }

    var isTextFieldFocused by remember { mutableStateOf(false) }
    var textLayoutResultProvider by remember { mutableStateOf<(() -> TextLayoutResult?)?>(null) }
    val cursorBringIntoViewRequester = remember { BringIntoViewRequester() }

    val currentLayoutProvider by rememberUpdatedState(textLayoutResultProvider)
    val currentSelection by rememberUpdatedState(richTextState.textFieldState.selection)
    val currentDocument by rememberUpdatedState(richTextState.document)
    val currentColors by rememberUpdatedState(colors)
    val currentLineZeroIndentSp by rememberUpdatedState(lineZeroIndentSp)
    val currentLineZeroPrefixWidthPx by rememberUpdatedState(lineZeroPrefixWidthPx)
    val checkboxLeftSlopPx = with(density) { 12.dp.toPx() }

    // Synchronize all user edits, IME composition, and native double-tap/triple-tap/long-press
    // selection changes from TextFieldState into RichTextState without calling back into edit{}.
    LaunchedEffect(richTextState) {
        snapshotFlow {
            Triple(
                richTextState.textFieldState.text.toString(),
                richTextState.textFieldState.selection,
                richTextState.textFieldState.composition
            )
        }.collect { (text, sel, comp) ->
            richTextState.syncFromTextFieldState(text, sel, comp)
        }
    }

    val imeInsets = WindowInsets.ime
    val imeBottom = imeInsets.getBottom(density)
    val isKeyboardOpen = imeBottom > 0

    suspend fun bringCursorIntoView() {
        val layout = currentLayoutProvider?.invoke() ?: return
        val doc = currentDocument
        val selection = currentSelection
        val rawOffset = selection.start.coerceIn(0, doc.length)
        val plan = RichTextOutputTransformation.buildRenderPlan(
            raw = doc.text,
            document = doc,
            linkColor = currentColors.primary,
            quoteColor = currentColors.textSecondary,
            codeBackground = currentColors.surfaceVariant,
            codeTextColor = currentColors.textPrimary,
            useExternalLineZeroPrefix = true,
            lineZeroIndentSp = currentLineZeroIndentSp
        )
        val transformedOffset = plan.originalToTransformedOffset(rawOffset)
            .coerceIn(0, layout.layoutInput.text.length)
        val rawCursorRect = layout.getCursorRect(transformedOffset)
        cursorBringIntoViewRequester.bringIntoView(rawCursorRect)
    }

    // 1. Wait for IME animation to settle before bringing the cursor into view.
    LaunchedEffect(isTextFieldFocused) {
        if (!isTextFieldFocused) return@LaunchedEffect
        snapshotFlow { imeInsets.getBottom(density) }
            .distinctUntilChanged()
            .collectLatest { bottom ->
                if (bottom > 0 && currentSelection.collapsed) {
                    delay(50)
                    bringCursorIntoView()
                }
            }
    }

    // 2. Keep collapsed cursor visible when typing, moving selection, or opening the keyboard.
    LaunchedEffect(richTextState.textFieldState.selection, richTextState.document.text, isKeyboardOpen) {
        if (isTextFieldFocused && isKeyboardOpen && richTextState.textFieldState.selection.collapsed) {
            bringCursorIntoView()
        }
    }

    // Isolate BasicTextField's internal bring-into-view so it does not swallow requests
    // against its own unbounded height inside the scrolling column.
    val textFieldBringIntoViewSpec = remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float
            ): Float = 0f
        }
    }

    val responsiveMinHeight = (AppTheme.windowInfo.normalizedHeightDp * 0.38f).dp.coerceIn(200.dp, 350.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = responsiveMinHeight)
            .padding(vertical = Spacing.SpaceX2s)
            .clipToBounds()
    ) {
        if (richTextState.textFieldState.text.isEmpty() && richTextState.document.paragraphs.isEmpty()) {
            Text(
                text = "Add your thoughts, questions, or notes...",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        CompositionLocalProvider(
            LocalTextSelectionColors provides textSelectionColors,
            LocalBringIntoViewSpec provides textFieldBringIntoViewSpec
        ) {
            BasicTextField(
                state = richTextState.textFieldState,
                lineLimits = TextFieldLineLimits.MultiLine(),
                outputTransformation = outputTransformation,
                onTextLayout = { getResult ->
                    textLayoutResultProvider = getResult
                },
                textStyle = bodyStyle,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                cursorBrush = SolidColor(colors.primary),
                decorator = { innerTextField ->
                    if (richTextState.textFieldState.text.isEmpty() && lineZeroPrefix != null) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = lineZeroPrefix.prefix,
                                style = lineZeroPrefixStyle
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                innerTextField()
                            }
                        }
                    } else {
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = responsiveMinHeight)
                    .bringIntoViewRequester(cursorBringIntoViewRequester)
                    .focusRequester(focusRequester)
                    .drawWithContent {
                        drawContent()
                        val layoutResult = currentLayoutProvider?.invoke()
                        val prefixLayout = lineZeroPrefixLayout
                        if (richTextState.textFieldState.text.isNotEmpty() && lineZeroPrefix != null && prefixLayout != null && layoutResult != null) {
                            val firstCharRect = layoutResult.getCursorRect(0)
                            drawText(
                                textLayoutResult = prefixLayout,
                                topLeft = Offset(
                                    x = (firstCharRect.left - prefixLayout.size.width).coerceAtLeast(0f),
                                    y = firstCharRect.top
                                )
                            )
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val layout = currentLayoutProvider?.invoke() ?: return@awaitEachGesture
                            val doc = currentDocument
                            if (doc.paragraphs.none { it.type is ParagraphType.Checklist }) return@awaitEachGesture
                            val plan = RichTextOutputTransformation.buildRenderPlan(
                                raw = doc.text,
                                document = doc,
                                linkColor = currentColors.primary,
                                quoteColor = currentColors.textSecondary,
                                codeBackground = currentColors.surfaceVariant,
                                codeTextColor = currentColors.textPrimary,
                                useExternalLineZeroPrefix = true,
                                lineZeroIndentSp = currentLineZeroIndentSp
                            )
                            val targetLineStart = findChecklistPrefixAtPosition(
                                document = doc,
                                layout = layout,
                                renderPlan = plan,
                                position = down.position,
                                leftPaddingPx = checkboxLeftSlopPx,
                                lineZeroPrefixWidthPx = currentLineZeroPrefixWidthPx
                            ) ?: return@awaitEachGesture

                            val up = waitForUpOrCancellation(pass = PointerEventPass.Initial) ?: return@awaitEachGesture
                            val movedX = abs(up.position.x - down.position.x)
                            val movedY = abs(up.position.y - down.position.y)
                            if (movedX < viewConfiguration.touchSlop && movedY < viewConfiguration.touchSlop) {
                                up.consume()
                                richTextState.toggleChecklistItemAt(targetLineStart)
                            }
                        }
                    }
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val isPrimaryShortcut = (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && !keyEvent.isAltPressed
                        if (isPrimaryShortcut) {
                            when (keyEvent.key) {
                                Key.B -> {
                                    richTextState.toggleSpan(SpanType.Bold)
                                    true
                                }
                                Key.I -> {
                                    richTextState.toggleSpan(SpanType.Italic)
                                    true
                                }
                                Key.U -> {
                                    richTextState.toggleSpan(SpanType.Underline)
                                    true
                                }
                                Key.Z -> {
                                    if (keyEvent.isShiftPressed) onRedo() else onUndo()
                                    true
                                }
                                Key.Y -> {
                                    if (!keyEvent.isShiftPressed) {
                                        onRedo()
                                        true
                                    } else false
                                }
                                else -> false
                            }
                        } else if (
                            keyEvent.key == Key.Backspace &&
                            !keyEvent.isCtrlPressed &&
                            !keyEvent.isMetaPressed &&
                            !keyEvent.isAltPressed &&
                            !keyEvent.isShiftPressed
                        ) {
                            richTextState.clearParagraphAtCursor()
                        } else {
                            false
                        }
                    }
                    .onFocusChanged { focusState ->
                        isTextFieldFocused = focusState.isFocused
                    }
            )
        }
    }
}
