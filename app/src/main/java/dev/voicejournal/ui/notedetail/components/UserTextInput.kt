package dev.voicejournal.ui.notedetail.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.notedetail.editor.engine.RichTextState
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.RichTextDocument
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import dev.voicejournal.ui.notedetail.editor.renderer.RichTextVisualTransformation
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
    transformed: TransformedText,
    position: Offset,
    leftPaddingPx: Float
): Int? {
    val checklists = document.paragraphs.filter { it.type is ParagraphType.Checklist }
    if (checklists.isEmpty()) return null
    val textLen = layout.layoutInput.text.length
    if (textLen < 2) return null

    for (para in checklists) {
        val rawStart = para.start.coerceIn(0, document.length)
        val tLineStart = transformed.offsetMapping.originalToTransformed(rawStart) - 2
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

    val visualTransformation = remember(richTextState.document, colors) {
        RichTextVisualTransformation(
            linkColor = colors.primary,
            quoteColor = colors.textSecondary,
            codeBackground = colors.surfaceVariant,
            codeTextColor = colors.textPrimary
        ) { richTextState.document }
    }

    val textSelectionColors = remember(colors.primary) {
        TextSelectionColors(
            handleColor = colors.primary,
            backgroundColor = colors.primary.copy(alpha = 0.35f)
        )
    }

    var isTextFieldFocused by remember { mutableStateOf(false) }
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cursorBringIntoViewRequester = remember { BringIntoViewRequester() }

    val currentTextLayoutResult by rememberUpdatedState(textLayoutResult)
    val currentSelection by rememberUpdatedState(richTextState.textFieldValue.selection)
    val currentText by rememberUpdatedState(richTextState.textFieldValue.text)
    val currentDocument by rememberUpdatedState(richTextState.document)
    val currentVisualTransformation by rememberUpdatedState(visualTransformation)
    val checkboxLeftSlopPx = with(density) { 12.dp.toPx() }

    val imeInsets = WindowInsets.ime
    val imeBottom = imeInsets.getBottom(density)
    val isKeyboardOpen = imeBottom > 0

    suspend fun bringCursorIntoView(source: String) {
        val layout = currentTextLayoutResult ?: return
        val rawText = currentText
        val selection = currentSelection
        val rawOffset = selection.start.coerceIn(0, rawText.length)
        val transformed = currentVisualTransformation.filter(AnnotatedString(rawText))
        val transformedOffset = transformed.offsetMapping.originalToTransformed(rawOffset)
            .coerceIn(0, layout.layoutInput.text.length)
        val rawCursorRect = layout.getCursorRect(transformedOffset)
        cursorBringIntoViewRequester.bringIntoView(rawCursorRect)
    }

    // 1. When the keyboard opens or resizes, wait for the IME animation to settle
    // so the container reaches its final open height before bringing the cursor into view.
    LaunchedEffect(isTextFieldFocused) {
        if (!isTextFieldFocused) return@LaunchedEffect
        snapshotFlow { imeInsets.getBottom(density) }
            .distinctUntilChanged()
            .collectLatest { bottom ->
                if (bottom > 0 && currentSelection.collapsed) {
                    delay(50)
                    bringCursorIntoView("IME settled ($bottom px)")
                }
            }
    }

    // 2. When the selection changes, text layout is updated, or keyboard becomes open:
    // bring the cursor into view immediately only when selection is collapsed (not dragging selection range).
    LaunchedEffect(richTextState.textFieldValue.selection, textLayoutResult, isKeyboardOpen) {
        if (isTextFieldFocused && isKeyboardOpen && richTextState.textFieldValue.selection.collapsed) {
            bringCursorIntoView("selection/layout/imeOpen")
        }
    }

    // Isolate BasicTextField's internal bring-into-view so it does not evaluate
    // scroll calculations against its own unbounded height and swallow requests.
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
        if (richTextState.document.isEmpty && richTextState.document.paragraphs.isEmpty()) {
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
                value = richTextState.textFieldValue,
                onValueChange = { newValue ->
                    richTextState.onTextFieldValueChange(newValue)
                },
                onTextLayout = { layout ->
                    textLayoutResult = layout
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = colors.textPrimary
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                visualTransformation = visualTransformation,
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = responsiveMinHeight)
                    .bringIntoViewRequester(cursorBringIntoViewRequester)
                    .focusRequester(focusRequester)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val layout = currentTextLayoutResult ?: return@awaitEachGesture
                            val doc = currentDocument
                            if (doc.paragraphs.none { it.type is ParagraphType.Checklist }) return@awaitEachGesture
                            val transformed = currentVisualTransformation.filter(AnnotatedString(doc.text))
                            val targetLineStart = findChecklistPrefixAtPosition(
                                document = doc,
                                layout = layout,
                                transformed = transformed,
                                position = down.position,
                                leftPaddingPx = checkboxLeftSlopPx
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
