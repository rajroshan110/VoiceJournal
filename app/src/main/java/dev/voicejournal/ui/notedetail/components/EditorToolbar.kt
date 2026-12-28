package dev.voicejournal.ui.notedetail.components

import android.content.res.Configuration
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.ui.notedetail.editor.engine.RichTextState
import dev.voicejournal.ui.notedetail.editor.model.ParagraphType
import dev.voicejournal.ui.notedetail.editor.model.SpanType
import dev.voicejournal.ui.notedetail.editor.model.TextAlignment

private val HIGHLIGHT_SWATCHES = listOf(
    0xFFFFEB3BL to "Yellow",
    0xFFA5D6A7L to "Green",
    0xFF81D4FAL to "Blue",
    0xFFF48FB1L to "Pink",
    0xFFFFCC80L to "Orange",
    0xFFCE93D8L to "Purple"
)

@Composable
fun EditorToolbar(
    richTextState: RichTextState,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val windowInfo = AppTheme.windowInfo
    var showLinkDialog by rememberSaveable { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    var showHeadingBar by rememberSaveable { mutableStateOf(false) }
    var showHighlightBar by rememberSaveable { mutableStateOf(false) }

    val configuration = LocalConfiguration.current
    val isLandscape = windowInfo.isCompactLandscape || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Detect active heading level (1..6), highlight color, and block style at the caret
    val activeHighlightColor = richTextState.getActiveHighlightColor()
    val activeHeadingLevel = (1..6).firstOrNull { level ->
        richTextState.isParagraphActive(ParagraphType.Heading(level))
    }
    val isHeadingActive = activeHeadingLevel != null
    val isQuoteActive = richTextState.isParagraphActive(ParagraphType.Quote)
    val isBulletListActive = richTextState.isParagraphActive(ParagraphType.BulletList)
    val isNumberedListActive = richTextState.isParagraphActive(ParagraphType.NumberedList())
    val isChecklistActive = richTextState.isParagraphActive(ParagraphType.Checklist())
    val activeBlockParagraph: ParagraphType? = when {
        activeHeadingLevel != null -> ParagraphType.Heading(activeHeadingLevel)
        isQuoteActive -> ParagraphType.Quote
        isBulletListActive -> ParagraphType.BulletList
        isNumberedListActive -> ParagraphType.NumberedList()
        isChecklistActive -> ParagraphType.Checklist()
        else -> null
    }
    val isBodyActive = activeBlockParagraph == null
    val currentAlignment = richTextState.getAlignmentAtCursor()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        LinkActionPopup(
            richTextState = richTextState,
            onEditLink = { showLinkDialog = true }
        )

        // Expandable Highlight Color Picker Bar (opens above the ribbon, mutually exclusive with Heading bar)
        AnimatedVisibility(
            visible = showHighlightBar,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier.align(if (isLandscape) Alignment.End else Alignment.CenterHorizontally)
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(Radius.RadiusLg),
                shadowElevation = 8.dp,
                tonalElevation = 6.dp,
                border = BorderStroke(Border.WidthThin, colors.textSecondary.copy(alpha = 0.15f)),
                modifier = if (isLandscape) {
                    Modifier
                        .padding(end = 52.dp, bottom = Spacing.SpaceX2s)
                        .widthIn(max = (windowInfo.normalizedWidthDp * 0.72f).dp.coerceAtMost(420.dp))
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.SpaceXs, vertical = Spacing.SpaceX2s)
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.SpaceXs, vertical = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
                ) {
                    ToolbarButton(
                        isActive = activeHighlightColor == null,
                        contentDescription = "Remove Highlight",
                        modifier = Modifier
                            .defaultMinSize(minWidth = 52.dp, minHeight = 40.dp)
                            .padding(horizontal = Spacing.SpaceX3s),
                        onClick = { richTextState.applyHighlightColor(null) }
                    ) {
                        Text(
                            text = "None",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                            fontWeight = if (activeHighlightColor == null) FontWeight.Bold else FontWeight.Normal,
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(20.dp)
                            .padding(horizontal = Spacing.SpaceX3s),
                        color = colors.textSecondary.copy(alpha = 0.25f)
                    )

                    HIGHLIGHT_SWATCHES.forEach { (colorArgb, label) ->
                        val isSelected = activeHighlightColor == colorArgb
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .padding(if (isSelected) 3.dp else 0.dp)
                                .clip(CircleShape)
                                .background(Color(colorArgb))
                                .clickable { richTextState.applyHighlightColor(colorArgb) }
                                .semantics {
                                    contentDescription = "Highlight $label"
                                    selected = isSelected
                                }
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f, fill = false))

                    IconButton(
                        onClick = { showHighlightBar = false },
                        modifier = Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Highlight Picker",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(IconSize.IconSm)
                        )
                    }
                }
            }
        }

        // Expandable Paragraph & Heading Selector Bar (opens above the ribbon)
        AnimatedVisibility(
            visible = showHeadingBar,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier.align(if (isLandscape) Alignment.End else Alignment.CenterHorizontally)
        ) {
            Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(Radius.RadiusLg),
                    shadowElevation = 8.dp,
                    tonalElevation = 6.dp,
                    border = BorderStroke(Border.WidthThin, colors.textSecondary.copy(alpha = 0.15f)),
                    modifier = if (isLandscape) {
                        Modifier
                            .padding(end = 52.dp, bottom = Spacing.SpaceX2s)
                            .widthIn(max = (windowInfo.normalizedWidthDp * 0.72f).dp.coerceAtMost(420.dp))
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.SpaceXs, vertical = Spacing.SpaceX2s)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.SpaceXs, vertical = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (isLandscape) Arrangement.SpaceBetween else Arrangement.spacedBy(Spacing.SpaceX2s)
                    ) {
                        // Normal Body Paragraph (clears active heading, quote, or list)
                        ToolbarButton(
                            isActive = isBodyActive,
                            contentDescription = "Normal Body Text",
                            modifier = Modifier
                                .defaultMinSize(minWidth = 58.dp, minHeight = 40.dp)
                                .padding(horizontal = Spacing.SpaceX3s),
                            onClick = {
                                if (activeBlockParagraph != null) {
                                    richTextState.toggleParagraph(activeBlockParagraph)
                                }
                            }
                        ) {
                            Text(
                                text = "¶ Body",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                                fontWeight = if (isBodyActive) FontWeight.Bold else FontWeight.Normal,
                                color = colors.textPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier
                                .height(20.dp)
                                .padding(horizontal = Spacing.SpaceX3s),
                            color = colors.textSecondary.copy(alpha = 0.25f)
                        )

                        // Headings H1 through H6
                        for (level in 1..6) {
                            val isLevelActive = activeHeadingLevel == level
                            ToolbarButton(
                                isActive = isLevelActive,
                                contentDescription = "Heading $level",
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                                    .padding(horizontal = 1.dp),
                                onClick = {
                                    richTextState.toggleParagraph(ParagraphType.Heading(level))
                                }
                            ) {
                                Text(
                                    text = "H$level",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                                    fontWeight = if (isLevelActive) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f, fill = false))

                        IconButton(
                            onClick = { showHeadingBar = false },
                            modifier = Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Heading Selector",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(IconSize.IconSm)
                            )
                        }
                    }
                }
            }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.SpaceXs, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Scrollable formatting ribbon containing the 3 format groups
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceX2s)
                ) {
                    // GROUP 1: Character Spans
                    ToolbarButton(
                        isActive = richTextState.isSpanActive(SpanType.Bold),
                        contentDescription = "Bold",
                        onClick = { richTextState.toggleSpan(SpanType.Bold) }
                    ) {
                        Text("B", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = richTextState.isSpanActive(SpanType.Italic),
                        contentDescription = "Italic",
                        onClick = { richTextState.toggleSpan(SpanType.Italic) }
                    ) {
                        Text("I", fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = richTextState.isSpanActive(SpanType.Underline),
                        contentDescription = "Underline",
                        onClick = { richTextState.toggleSpan(SpanType.Underline) }
                    ) {
                        Text("U", textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = richTextState.isSpanActive(SpanType.Strikethrough),
                        contentDescription = "Strikethrough",
                        onClick = { richTextState.toggleSpan(SpanType.Strikethrough) }
                    ) {
                        Text("S", textDecoration = TextDecoration.LineThrough, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = activeHighlightColor != null || showHighlightBar,
                        contentDescription = "Highlight Color",
                        onClick = {
                            showHighlightBar = !showHighlightBar
                            if (showHighlightBar) showHeadingBar = false
                        }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("A", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, softWrap = false)
                            Box(
                                modifier = Modifier
                                    .width(16.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(Color(activeHighlightColor ?: 0xFFFFEB3BL))
                            )
                        }
                    }

                    ToolbarButton(
                        isActive = richTextState.isSpanActive(SpanType.Code),
                        contentDescription = "Code",
                        onClick = { richTextState.toggleSpan(SpanType.Code) }
                    ) {
                        Text("</>", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp), color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = richTextState.isLinkActive(),
                        contentDescription = "Insert Link",
                        onClick = { showLinkDialog = true }
                    ) {
                        Text("🔗", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = false,
                        contentDescription = "Clear Formatting",
                        onClick = { richTextState.clearInlineFormatting() }
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                append("T")
                                withStyle(SpanStyle(fontSize = 10.sp, baselineShift = BaselineShift.Subscript)) {
                                    append("x")
                                }
                            },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(22.dp)
                            .padding(horizontal = Spacing.SpaceX2s),
                        color = colors.textSecondary.copy(alpha = 0.25f)
                    )

                    // GROUP 2: Blocks & Lists
                    ToolbarButton(
                        isActive = isQuoteActive,
                        contentDescription = "Quote",
                        onClick = { richTextState.toggleParagraph(ParagraphType.Quote) }
                    ) {
                        Text("❝", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = isBulletListActive,
                        contentDescription = "Bullet List",
                        onClick = { richTextState.toggleParagraph(ParagraphType.BulletList) }
                    ) {
                        Text("•≡", style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp), fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = isNumberedListActive,
                        contentDescription = "Numbered List",
                        onClick = { richTextState.toggleParagraph(ParagraphType.NumberedList()) }
                    ) {
                        Text("1≡", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    ToolbarButton(
                        isActive = isChecklistActive,
                        contentDescription = "Checklist",
                        onClick = { richTextState.toggleParagraph(ParagraphType.Checklist()) }
                    ) {
                        Text("☑", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, softWrap = false)
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(22.dp)
                            .padding(horizontal = Spacing.SpaceX2s),
                        color = colors.textSecondary.copy(alpha = 0.25f)
                    )

                    // GROUP 3: Structure & Formatting (Paragraph/Heading & Alignment)
                    // Consolidates H1–H6 into a single adaptive button that displays the active heading
                    // and opens the heading bar above the ribbon with an upward pointer (▴).
                    val headingButtonText = if (activeHeadingLevel != null) "H$activeHeadingLevel ▴" else "¶ ▴"
                    ToolbarButton(
                        isActive = isHeadingActive || showHeadingBar,
                        contentDescription = if (activeHeadingLevel != null) "Heading $activeHeadingLevel (Tap to change)" else "Paragraph Style (Tap to change)",
                        modifier = Modifier
                            .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
                            .padding(horizontal = Spacing.SpaceX3s),
                        onClick = {
                            showHeadingBar = !showHeadingBar
                            if (showHeadingBar) showHighlightBar = false
                        }
                    ) {
                        Text(
                            text = headingButtonText,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // Traditional Line Alignment Button: click-only cycle (Left -> Center -> Right -> Reset)
                    val isAlignActive = currentAlignment != null
                    val activeAlign = currentAlignment ?: TextAlignment.Start
                    ToolbarButton(
                        isActive = isAlignActive,
                        contentDescription = when (currentAlignment) {
                            TextAlignment.Start -> "Text Alignment: Left"
                            TextAlignment.Center -> "Text Alignment: Center"
                            TextAlignment.End -> "Text Alignment: Right"
                            null -> "Text Alignment: Default (Tap to align)"
                        },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                            .padding(horizontal = Spacing.SpaceX3s),
                        onClick = { richTextState.cycleAlignment() }
                    ) {
                        AlignmentIcon(
                            alignment = activeAlign,
                            tint = if (isAlignActive) colors.primary else colors.textPrimary
                        )
                    }
                }
            }
        }
    }

    // Link Input Modal Dialog
    if (showLinkDialog) {
        val activeLink = richTextState.getLinkAtCursor()
        val selStart = minOf(richTextState.selection.start, richTextState.selection.end)
        val selEnd = maxOf(richTextState.selection.start, richTextState.selection.end)

        val initialSelectedText = if (activeLink != null) {
            val s = activeLink.start.coerceIn(0, richTextState.document.length)
            val e = activeLink.end.coerceIn(0, richTextState.document.length)
            richTextState.document.text.substring(s, e)
        } else if (selStart < selEnd && selEnd <= richTextState.document.text.length) {
            richTextState.document.text.substring(selStart, selEnd)
        } else ""

        val initialUrl = if (activeLink != null) {
            (activeLink.type as? SpanType.Link)?.url ?: ""
        } else ""

        var linkText by rememberSaveable(activeLink, showLinkDialog) { mutableStateOf(initialSelectedText) }
        var urlText by rememberSaveable(activeLink, showLinkDialog) { mutableStateOf(initialUrl) }
        var urlError by rememberSaveable(activeLink, showLinkDialog) { mutableStateOf<String?>(null) }
        val normalizedPreview = remember(urlText) { normalizeExternalUrl(urlText) }
        val canApplyLink = normalizedPreview != null

        AppAlertDialog(
            onDismissRequest = { showLinkDialog = false },
            title = {
                Text(
                    text = if (activeLink != null) "Edit Link" else "Insert Link",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                ) {
                    OutlinedTextField(
                        value = linkText,
                        onValueChange = { linkText = it },
                        label = { Text("Link Text", style = MaterialTheme.typography.bodySmall) },
                        placeholder = { Text("Text to display", color = colors.textSecondary.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = {
                            urlText = it
                            urlError = null
                        },
                        label = { Text("Link URL", style = MaterialTheme.typography.bodySmall) },
                        placeholder = { Text("https://example.com", color = colors.textSecondary.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium) },
                        isError = urlError != null || (urlText.isNotBlank() && !canApplyLink),
                        supportingText = if (urlError != null || (urlText.isNotBlank() && !canApplyLink)) {
                            {
                                Text(
                                    text = urlError ?: "Enter a valid http:// or https:// URL",
                                    color = colors.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceXs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeLink != null) {
                        TextButton(onClick = {
                            richTextState.removeLinkAtCursor()
                            showLinkDialog = false
                        }) {
                            Text("Remove Link", color = colors.error, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(
                        enabled = canApplyLink,
                        onClick = {
                            val inserted = richTextState.insertLink(displayText = linkText, url = urlText.trim())
                            if (inserted) {
                                showLinkDialog = false
                            } else {
                                urlError = "Enter a valid http:// or https:// URL"
                            }
                        }
                    ) {
                        Text(
                            "Apply",
                            color = if (canApplyLink) colors.primary else colors.textSecondary.copy(alpha = 0.45f),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) {
                    Text("Cancel", color = colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }
}

@Composable
private fun ToolbarButton(
    isActive: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = AppTheme.colors
    val backgroundColor = if (isActive) colors.primary.copy(alpha = if (colors.isLight) 0.18f else 0.25f) else Color.Transparent
    val borderStroke = if (isActive) BorderStroke(Border.WidthThin, colors.primary) else null
    val shape = RoundedCornerShape(Radius.RadiusSm)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .clip(shape)
            .background(backgroundColor)
            .then(if (borderStroke != null) Modifier.border(borderStroke, shape) else Modifier)
            .clickable(
                onClick = onClick,
                role = Role.Checkbox
            )
            .semantics {
                this.contentDescription = contentDescription
                this.selected = isActive
            }
            .padding(horizontal = Spacing.SpaceX2s, vertical = Spacing.SpaceX2s),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun AlignmentIcon(
    alignment: TextAlignment,
    tint: Color,
    modifier: Modifier = Modifier.size(18.dp)
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 2.dp.toPx()
        val cap = StrokeCap.Round
        val w = size.width
        val h = size.height

        val y1 = h * 0.22f
        val y2 = h * 0.50f
        val y3 = h * 0.78f

        // Top line (full width)
        drawLine(
            color = tint,
            start = Offset(w * 0.12f, y1),
            end = Offset(w * 0.88f, y1),
            strokeWidth = strokeWidth,
            cap = cap
        )

        // Middle line (traditional staggered alignment)
        val (midStart, midEnd) = when (alignment) {
            TextAlignment.Start -> Pair(w * 0.12f, w * 0.58f)
            TextAlignment.Center -> Pair(w * 0.26f, w * 0.74f)
            TextAlignment.End -> Pair(w * 0.42f, w * 0.88f)
        }
        drawLine(
            color = tint,
            start = Offset(midStart, y2),
            end = Offset(midEnd, y2),
            strokeWidth = strokeWidth,
            cap = cap
        )

        // Bottom line (full width)
        drawLine(
            color = tint,
            start = Offset(w * 0.12f, y3),
            end = Offset(w * 0.88f, y3),
            strokeWidth = strokeWidth,
            cap = cap
        )
    }
}
