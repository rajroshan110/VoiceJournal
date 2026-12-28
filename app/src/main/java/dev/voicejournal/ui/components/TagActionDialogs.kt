package dev.voicejournal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.voicejournal.domain.model.Tag
import dev.voicejournal.ui.designsystem.components.buttons.AppCircleIconButton
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenu
import dev.voicejournal.ui.designsystem.components.menus.AppDropdownMenuItem
import dev.voicejournal.ui.designsystem.components.menus.AppExposedDropdownMenu
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.Border
import dev.voicejournal.ui.designsystem.tokens.Radius
import dev.voicejournal.ui.designsystem.tokens.Spacing

@Composable
fun RenameItemDialog(
    itemTitle: String,
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val colors = AppTheme.colors
    var nameInput by rememberSaveable { mutableStateOf(currentName.removePrefix("#").removePrefix("@")) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = itemTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "All associated entries will be updated.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = Spacing.SpaceMd)
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = {
                        Text(
                            text = "Enter new name...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    shape = RoundedCornerShape(Radius.RadiusMd),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            AppPrimaryButton(
                onClick = {
                    if (nameInput.isNotBlank()) {
                        onConfirm(nameInput.trim())
                    }
                },
                enabled = nameInput.isNotBlank() && nameInput.trim() != currentName.removePrefix("#").removePrefix("@")
            ) {
                Text("Rename", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergeItemDialog(
    title: String,
    sourceTag: Tag,
    targetCandidates: List<Tag>,
    onDismiss: () -> Unit,
    onConfirm: (targetTag: Tag) -> Unit
) {
    val colors = AppTheme.colors
    var selectedTarget by remember { mutableStateOf<Tag?>(targetCandidates.firstOrNull()) }
    var expanded by rememberSaveable { mutableStateOf(false) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Merge \"${sourceTag.name}\" into another item. All entries will be moved to the selected target, and duplicate associations will be consolidated.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = Spacing.SpaceLg)
                )

                if (targetCandidates.isEmpty()) {
                    Text(
                        text = "No other target items available to merge into.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                } else {
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded }
                    ) {
                        OutlinedTextField(
                            value = selectedTarget?.name ?: "",
                            onValueChange = {},
                            readOnly = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            label = {
                                Text(
                                    text = "Select Target",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.border,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            shape = RoundedCornerShape(Radius.RadiusMd),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        )

                        AppExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            targetCandidates.forEach { candidate ->
                                AppDropdownMenuItem(
                                    text = candidate.name,
                                    isSelected = candidate == selectedTarget,
                                    onClick = {
                                        selectedTarget = candidate
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppPrimaryButton(
                onClick = {
                    val target = selectedTarget
                    if (target != null) {
                        onConfirm(target)
                    }
                },
                enabled = selectedTarget != null
            ) {
                Text("Merge", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
        }
    )
}

private val MergeArrowIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MergeArrow",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(17f, 20f)
            lineTo(17f, 13f)
            lineTo(12f, 8f)
            lineTo(12f, 4f)
            moveTo(7f, 20f)
            lineTo(7f, 13f)
            lineTo(12f, 8f)
            moveTo(9f, 7f)
            lineTo(12f, 4f)
            lineTo(15f, 7f)
        }
    }.build()
}

@Composable
fun CardOverflowMenu(
    itemLabel: String,
    onRename: (() -> Unit)? = null,
    onMerge: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onRename == null && onMerge == null && onDelete == null) return
    val colors = AppTheme.colors
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier) {
        AppCircleIconButton(
            onClick = { menuExpanded = true },
            visualSize = 30.dp,
            containerColor = if (menuExpanded) colors.primary.copy(alpha = 0.14f) else colors.surfaceVariant.copy(alpha = 0.7f),
            contentColor = if (menuExpanded) colors.primary else colors.textSecondary,
            contentDescription = "Options"
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }

        AppDropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            if (onRename != null) {
                AppDropdownMenuItem(
                    text = "Rename $itemLabel",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
            }
            if (onMerge != null) {
                AppDropdownMenuItem(
                    text = "Merge $itemLabel",
                    leadingIcon = {
                        Icon(
                            imageVector = MergeArrowIcon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onMerge()
                    }
                )
            }
            if (onDelete != null) {
                if (onRename != null || onMerge != null) {
                    HorizontalDivider(
                        color = colors.border.copy(alpha = 0.45f),
                        modifier = Modifier.padding(vertical = Spacing.SpaceX3s)
                    )
                }
                AppDropdownMenuItem(
                    text = "Delete $itemLabel",
                    isDestructive = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
fun DeleteTagOrFolderDialog(
    itemLabel: String,
    itemName: String,
    noteCount: Int,
    onDeleteTagOnly: () -> Unit,
    onDeleteTagAndNotes: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val errorColor = MaterialTheme.colorScheme.error
    val cleanName = Tag.sanitizeName(itemName).ifEmpty { itemName }
    var deleteNotesToo by rememberSaveable(itemName, noteCount) { mutableStateOf(false) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Delete \"$cleanName\"?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            if (noteCount <= 0) {
                Text(
                    text = "This ${itemLabel.lowercase()} has no notes and will be removed from everywhere.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            } else {
                val noteWord = if (noteCount == 1) "note" else "notes"
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)
                ) {
                    Text(
                        text = "Used in $noteCount $noteWord. Choose what to delete:",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )

                    DeleteOptionCard(
                        selected = !deleteNotesToo,
                        title = "Delete ${itemLabel.lowercase()} only",
                        subtitle = "Removes \"$cleanName\" from everywhere. Your $noteCount $noteWord will be kept.",
                        accentColor = colors.primary,
                        onClick = { deleteNotesToo = false }
                    )

                    DeleteOptionCard(
                        selected = deleteNotesToo,
                        title = "Delete ${itemLabel.lowercase()} & $noteCount $noteWord",
                        subtitle = "Removes \"$cleanName\" everywhere and moves all $noteCount $noteWord to Trash.",
                        accentColor = errorColor,
                        onClick = { deleteNotesToo = true }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (noteCount > 0 && deleteNotesToo) {
                        onDeleteTagAndNotes()
                    } else {
                        onDeleteTagOnly()
                    }
                }
            ) {
                val confirmLabel = when {
                    noteCount <= 0 -> "Delete"
                    deleteNotesToo -> "Delete & Trash Notes"
                    else -> "Delete $itemLabel"
                }
                Text(
                    text = confirmLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = errorColor,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
        }
    )
}

@Composable
private fun DeleteOptionCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val containerColor = if (selected) accentColor.copy(alpha = 0.08f) else colors.surfaceVariant.copy(alpha = 0.5f)
    val borderColor = if (selected) accentColor.copy(alpha = 0.65f) else colors.border.copy(alpha = 0.45f)

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(Radius.RadiusMd),
        border = BorderStroke(Border.WidthThin, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.RadiusMd))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.SpaceMd),
            verticalAlignment = Alignment.Top
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(
                    selectedColor = accentColor,
                    unselectedColor = colors.textSecondary
                ),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(Spacing.SpaceXs))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected && accentColor == MaterialTheme.colorScheme.error) accentColor else colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}
