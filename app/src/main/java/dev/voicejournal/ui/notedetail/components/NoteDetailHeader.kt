package dev.voicejournal.ui.notedetail.components

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import dev.voicejournal.ui.components.getDraftIcon
import dev.voicejournal.ui.notedetail.AutosaveStatus
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.designsystem.components.buttons.AppCircleIconButton
import dev.voicejournal.ui.designsystem.components.buttons.AppCompactPillButton
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.util.TimeFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ArchiveIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Outlined.Archive",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(20.54f, 5.23f)
            lineTo(19.15f, 3.55f)
            curveTo(18.88f, 3.21f, 18.47f, 3f, 18f, 3f)
            horizontalLineTo(6f)
            curveTo(5.53f, 3f, 5.12f, 3.21f, 4.84f, 3.55f)
            lineTo(3.46f, 5.23f)
            curveTo(3.17f, 5.57f, 3f, 6.02f, 3f, 6.5f)
            verticalLineTo(19f)
            curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
            horizontalLineTo(19f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
            verticalLineTo(6.5f)
            curveTo(21f, 6.02f, 20.83f, 5.57f, 20.54f, 5.23f)
            close()
            moveTo(5.12f, 5f)
            horizontalLineTo(18.87f)
            lineTo(19.66f, 6f)
            horizontalLineTo(4.34f)
            lineTo(5.12f, 5f)
            close()
            moveTo(19f, 19f)
            horizontalLineTo(5f)
            verticalLineTo(8f)
            horizontalLineTo(19f)
            verticalLineTo(19f)
            close()
            moveTo(12f, 9.5f)
            lineTo(8f, 13.5f)
            horizontalLineTo(10.5f)
            verticalLineTo(17f)
            horizontalLineTo(13.5f)
            verticalLineTo(13.5f)
            horizontalLineTo(16f)
            lineTo(12f, 9.5f)
            close()
        }
    }.build()
}

private val UndoIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Rounded.Undo",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(12.5f, 8f)
            curveTo(9.85f, 8f, 7.45f, 8.99f, 5.6f, 10.6f)
            lineTo(2f, 7f)
            verticalLineTo(16f)
            horizontalLineTo(11f)
            lineTo(7.38f, 12.38f)
            curveTo(8.77f, 11.22f, 10.54f, 10.5f, 12.5f, 10.5f)
            curveTo(16.04f, 10.5f, 19.05f, 12.81f, 20.1f, 16f)
            lineTo(22.47f, 15.22f)
            curveTo(21.08f, 11.03f, 17.15f, 8f, 12.5f, 8f)
            close()
        }
    }.build()
}

private val RedoIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Rounded.Redo",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero
        ) {
            moveTo(18.4f, 10.6f)
            curveTo(16.55f, 8.99f, 14.15f, 8f, 11.5f, 8f)
            curveTo(6.85f, 8f, 2.92f, 11.03f, 1.54f, 15.22f)
            lineTo(3.9f, 16f)
            curveTo(4.95f, 12.81f, 7.95f, 10.5f, 11.5f, 10.5f)
            curveTo(13.45f, 10.5f, 15.23f, 11.22f, 16.62f, 12.38f)
            lineTo(13f, 16f)
            horizontalLineTo(22f)
            verticalLineTo(7f)
            lineTo(18.4f, 10.6f)
            close()
        }
    }.build()
}

private val AddMoodIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Outlined.AddReaction",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.NonZero
        ) {
            // Plus badge at top right
            moveTo(18f, 9f)
            verticalLineTo(7f)
            horizontalLineToRelative(-2f)
            verticalLineTo(5f)
            horizontalLineToRelative(2f)
            verticalLineTo(3f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(2f)
            close()
            // Outer face arc (leaves gap at top-right for plus)
            moveTo(2f, 12f)
            curveTo(2f, 6.48f, 6.48f, 2f, 12f, 2f)
            curveToRelative(1.1f, 0f, 2.16f, 0.18f, 3.16f, 0.51f)
            lineToRelative(-0.67f, 1.88f)
            curveTo(13.7f, 4.13f, 12.87f, 4f, 12f, 4f)
            curveToRelative(-4.41f, 0f, -8f, 3.59f, -8f, 8f)
            reflectiveCurveToRelative(3.59f, 8f, 8f, 8f)
            reflectiveCurveToRelative(8f, -3.59f, 8f, -8f)
            curveToRelative(0f, -0.34f, -0.02f, -0.68f, -0.07f, -1.01f)
            lineToRelative(1.98f, -0.27f)
            curveTo(21.97f, 11.14f, 22f, 11.57f, 22f, 12f)
            curveToRelative(0f, 5.52f, -4.48f, 10f, -10f, 10f)
            reflectiveCurveTo(2f, 17.52f, 2f, 12f)
            close()
            // Eyes
            moveTo(8.5f, 11f)
            curveToRelative(0.83f, 0f, 1.5f, -0.67f, 1.5f, -1.5f)
            reflectiveCurveTo(9.33f, 8f, 8.5f, 8f)
            reflectiveCurveTo(7f, 8.67f, 7f, 9.5f)
            reflectiveCurveTo(7.67f, 11f, 8.5f, 11f)
            close()
            moveTo(15.5f, 11f)
            curveToRelative(0.83f, 0f, 1.5f, -0.67f, 1.5f, -1.5f)
            reflectiveCurveTo(16.33f, 8f, 15.5f, 8f)
            reflectiveCurveTo(14f, 8.67f, 14f, 9.5f)
            reflectiveCurveTo(14.67f, 11f, 15.5f, 11f)
            close()
            // Smile
            moveTo(12f, 17.5f)
            curveToRelative(2.33f, 0f, 4.31f, -1.46f, 5.11f, -3.5f)
            horizontalLineTo(6.89f)
            curveToRelative(0.8f, 2.04f, 2.78f, 3.5f, 5.11f, 3.5f)
            close()
        }
    }.build()
}

val EMOTION_EMOJIS = listOf(
    "😊" to "Happy",
    "😌" to "Peaceful",
    "😔" to "Sad / Sorrow",
    "😤" to "Frustrated",
    "😡" to "Angry"
)

@Composable
fun NoteDetailHeader(
    onClose: () -> Unit,
    onMoodSelect: (String?) -> Unit,
    currentMood: String?,
    onAddPhoto: () -> Unit,
    createdAt: Long = 0L,
    updatedAt: Long = 0L,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    isDraft: Boolean = false,
    isArchived: Boolean = false,
    autosaveStatus: AutosaveStatus = AutosaveStatus.IDLE,
    onToggleDraft: (() -> Unit)? = null,
    onArchiveClick: (() -> Unit)? = null,
    onShareNote: (() -> Unit)? = null,
    onDeleteNote: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    selectedCount: Int = 0,
    onClearSelection: () -> Unit = {},
    onDeleteSelectedTracks: () -> Unit = {},
    timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    isMoodEnabled: Boolean = true
) {
    val colors = AppTheme.colors
    val windowInfo = AppTheme.windowInfo
    val actionVisualSize = if (windowInfo.isNarrowPhone) 36.dp else ComponentDimens.CircleActionVisualSize
    val context = LocalContext.current
    var moodMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var moreMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val moreMenuTransitionState = remember { MutableTransitionState(false) }
    LaunchedEffect(moreMenuExpanded) {
        moreMenuTransitionState.targetState = moreMenuExpanded
    }

    val formattedCreated = remember(createdAt, timeFormat, context) {
        if (createdAt > 0) {
            TimeFormatter.formatHeaderDateTime(createdAt, timeFormat, context)
        } else "Just now"
    }

    val formattedUpdated = remember(updatedAt, createdAt, timeFormat, context) {
        val targetTime = if (updatedAt > 0) updatedAt else createdAt
        if (targetTime > 0) {
            TimeFormatter.formatHeaderDateTime(targetTime, timeFormat, context)
        } else "Just now"
    }

    Surface(
        color = colors.background,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .semantics { isTraversalGroup = true }
    ) {
        if (isSelectionMode) {
            // Selection Mode Header Layout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceXs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Close / Clear Selection Button (Circle X)
                AppCircleIconButton(
                    onClick = onClearSelection,
                    visualSize = actionVisualSize,
                    contentDescription = "Clear Selection"
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }

                // Selection Count Title
                Text(
                    text = "$selectedCount selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                // Delete Selected Tracks Button (Circle 🗑)
                AppCircleIconButton(
                    onClick = onDeleteSelectedTracks,
                    visualSize = actionVisualSize,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    contentDescription = "Delete Selected Tracks"
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }
            }
        } else {
        // Standard Note Detail Header Layout
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .padding(horizontal = Spacing.SpaceMd, vertical = Spacing.SpaceXs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Cluster: Close (X) + Mood Selector + Add Attachment (+)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (windowInfo.isNarrowPhone) Spacing.SpaceX3s else Spacing.SpaceX2s)
            ) {
                // Minimalist Close Button (Circle X)
                AppCircleIconButton(
                    onClick = onClose,
                    visualSize = actionVisualSize,
                    contentDescription = "Close"
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }

                // Minimalist Emoji Selector Button (Circle Emoji or Add Mood icon)
                if (isMoodEnabled) {
                    Box {
                        AppCircleIconButton(
                            onClick = { moodMenuExpanded = true },
                            visualSize = actionVisualSize,
                            contentDescription = if (currentMood != null) "Select Mood" else "Add Mood"
                        ) {
                            if (currentMood != null) {
                                Text(
                                    text = currentMood,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            } else {
                                Icon(
                                    imageVector = AddMoodIcon,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(IconSize.IconMd)
                                )
                            }
                        }

                        AppDropdownMenu(
                            expanded = moodMenuExpanded,
                            onDismissRequest = { moodMenuExpanded = false }
                        ) {
                            EMOTION_EMOJIS.forEach { (emoji, label) ->
                                AppDropdownMenuItem(
                                    text = "$emoji  $label",
                                    isSelected = emoji == currentMood,
                                    onClick = {
                                        onMoodSelect(emoji)
                                        moodMenuExpanded = false
                                    }
                                )
                            }
                            if (currentMood != null) {
                                HorizontalDivider(color = colors.divider)
                                AppDropdownMenuItem(
                                    text = "Clear mood",
                                    onClick = {
                                        onMoodSelect(null)
                                        moodMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Minimalist Attachment Button (Circle +)
                AppCircleIconButton(
                    onClick = onAddPhoto,
                    visualSize = actionVisualSize,
                    contentDescription = "Add Item"
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }
            }

            // Flexible separator pinning Left Cluster to start and Right Cluster to end
            Spacer(modifier = Modifier.weight(1f))

            // Right Cluster: Undo + Redo + Options (⋮)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (windowInfo.isNarrowPhone) Spacing.SpaceX3s else Spacing.SpaceX2s)
            ) {
                AppCircleIconButton(
                    onClick = { if (canUndo) onUndo() },
                    visualSize = actionVisualSize,
                    contentColor = if (canUndo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                    contentDescription = "Undo"
                ) {
                    Icon(
                        imageVector = UndoIcon,
                        contentDescription = null,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }

                AppCircleIconButton(
                    onClick = { if (canRedo) onRedo() },
                    visualSize = actionVisualSize,
                    contentColor = if (canRedo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                    contentDescription = "Redo"
                ) {
                    Icon(
                        imageVector = RedoIcon,
                        contentDescription = null,
                        modifier = Modifier.size(IconSize.IconMd)
                    )
                }

                // Minimalist 3-Dot Options Button (Circle ⋮) with smooth animated popup
                Box {
                    val density = LocalDensity.current
                    AppCircleIconButton(
                        onClick = { moreMenuExpanded = !moreMenuExpanded },
                        visualSize = actionVisualSize,
                        containerColor = if (moreMenuExpanded) colors.primary.copy(alpha = 0.15f) else colors.surfaceVariant,
                        contentColor = if (moreMenuExpanded) colors.primary else colors.textPrimary,
                        contentDescription = "More Options"
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = null,
                            modifier = Modifier.size(IconSize.IconMd)
                        )
                    }

                    if (moreMenuTransitionState.currentState || moreMenuTransitionState.targetState) {
                        Popup(
                            alignment = Alignment.TopEnd,
                            offset = IntOffset(x = 0, y = with(density) { 50.dp.roundToPx() }),
                            onDismissRequest = { moreMenuExpanded = false },
                            properties = PopupProperties(focusable = true)
                        ) {
                            Box {
                                androidx.compose.animation.AnimatedVisibility(
                                    visibleState = moreMenuTransitionState,
                                    enter = fadeIn(animationSpec = tween(180)) + scaleIn(
                                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                                        transformOrigin = TransformOrigin(1f, 0f),
                                        initialScale = 0.75f
                                    ),
                                    exit = fadeOut(animationSpec = tween(140)) + scaleOut(
                                        animationSpec = tween(140, easing = FastOutSlowInEasing),
                                        transformOrigin = TransformOrigin(1f, 0f),
                                        targetScale = 0.75f
                                    )
                                ) {
                                    Surface(
                                        color = colors.surface,
                                        shape = RoundedCornerShape(ComponentDimens.MenuCornerRadius),
                                        shadowElevation = 12.dp,
                                        tonalElevation = 0.dp,
                                        border = BorderStroke(Border.WidthThin, colors.textSecondary.copy(alpha = 0.15f)),
                                        modifier = Modifier
                                            .widthIn(
                                                min = 210.dp,
                                                max = (windowInfo.normalizedWidthDp * 0.72f).dp.coerceAtMost(280.dp)
                                            )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = Spacing.SpaceXs)
                                        ) {
                                            // Created & Modified Time Info Header
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceX2s)
                                            ) {
                                                Text(
                                                    text = "Created",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textSecondary
                                                )
                                                Text(
                                                    text = formattedCreated,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.textPrimary
                                                )
                                                Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                                                Text(
                                                    text = "Last Modified",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textSecondary
                                                )
                                                Text(
                                                    text = formattedUpdated,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = colors.textPrimary
                                                )
                                                Spacer(modifier = Modifier.height(Spacing.SpaceX2s))
                                                val statusText = when (autosaveStatus) {
                                                    AutosaveStatus.SAVING -> "Saving…"
                                                    AutosaveStatus.SAVED -> if (isDraft) "Draft · Auto-saved" else "All changes saved"
                                                    AutosaveStatus.ERROR -> "Auto-save failed"
                                                    AutosaveStatus.IDLE -> if (isDraft) "Draft" else "Auto-save ready"
                                                }
                                                val statusColor = when (autosaveStatus) {
                                                    AutosaveStatus.ERROR -> MaterialTheme.colorScheme.error
                                                    AutosaveStatus.SAVED -> colors.primary
                                                    else -> colors.textSecondary
                                                }
                                                Text(
                                                    text = statusText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = statusColor
                                                )
                                            }

                                            if (onToggleDraft != null || onArchiveClick != null || onShareNote != null || onDeleteNote != null) {
                                                HorizontalDivider(
                                                    color = colors.divider.copy(alpha = 0.5f),
                                                    modifier = Modifier.padding(vertical = Spacing.SpaceX2s)
                                                )
                                            }
                                            if (onToggleDraft != null) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = ComponentDimens.DropdownItemMinHeight)
                                                        .clip(RoundedCornerShape(Radius.RadiusSm))
                                                        .clickable {
                                                            moreMenuExpanded = false
                                                            onToggleDraft()
                                                        }
                                                        .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceXs),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isDraft) Icons.Default.Check else getDraftIcon(colors.textPrimary),
                                                        contentDescription = if (isDraft) "Publish to Journal" else "Move to Drafts",
                                                        tint = if (isDraft) colors.primary else colors.textPrimary,
                                                        modifier = Modifier.size(IconSize.IconSm)
                                                    )
                                                    Text(
                                                        text = if (isDraft) "Publish to Journal" else "Move to Drafts",
                                                        color = if (isDraft) colors.primary else colors.textPrimary,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            if (onArchiveClick != null && !isDraft) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = ComponentDimens.DropdownItemMinHeight)
                                                        .clip(RoundedCornerShape(Radius.RadiusSm))
                                                        .clickable {
                                                            moreMenuExpanded = false
                                                            onArchiveClick()
                                                        }
                                                        .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceXs),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                                                ) {
                                                    Icon(
                                                        imageVector = ArchiveIcon,
                                                        contentDescription = if (isArchived) "Unarchive Note" else "Archive Note",
                                                        tint = colors.textPrimary,
                                                        modifier = Modifier.size(IconSize.IconSm)
                                                    )
                                                    Text(
                                                        text = if (isArchived) "Unarchive Note" else "Archive Note",
                                                        color = colors.textPrimary,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            if (onShareNote != null) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = ComponentDimens.DropdownItemMinHeight)
                                                        .clip(RoundedCornerShape(Radius.RadiusSm))
                                                        .clickable {
                                                            moreMenuExpanded = false
                                                            onShareNote()
                                                        }
                                                        .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceXs),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Share,
                                                        contentDescription = "Share Note",
                                                        tint = colors.textPrimary,
                                                        modifier = Modifier.size(IconSize.IconSm)
                                                    )
                                                    Text(
                                                        text = "Share Note",
                                                        color = colors.textPrimary,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                            if (onDeleteNote != null) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = ComponentDimens.DropdownItemMinHeight)
                                                        .clip(RoundedCornerShape(Radius.RadiusSm))
                                                        .clickable {
                                                            moreMenuExpanded = false
                                                            onDeleteNote()
                                                        }
                                                        .padding(horizontal = Spacing.SpaceLg, vertical = Spacing.SpaceXs),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = "Delete Note",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(IconSize.IconSm)
                                                    )
                                                    Text(
                                                        text = "Delete Note",
                                                        color = MaterialTheme.colorScheme.error,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}


