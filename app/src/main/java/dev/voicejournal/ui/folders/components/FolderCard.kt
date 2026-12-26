package dev.voicejournal.ui.folders.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.voicejournal.ui.components.CollectionCardGrid
import dev.voicejournal.ui.components.CollectionCardList
import dev.voicejournal.ui.components.getFolderIcon
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.folders.FolderItem

@Composable
fun FolderCardGrid(
    folderItem: FolderItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRename: (() -> Unit)? = null,
    onMerge: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val colors = AppTheme.colors

    CollectionCardGrid(
        title = folderItem.tag.name,
        noteCount = folderItem.noteCount,
        itemLabel = "Folder",
        onClick = onClick,
        icon = {
            Icon(
                imageVector = getFolderIcon(colors.primary),
                contentDescription = folderItem.tag.name,
                tint = colors.primary,
                modifier = Modifier.size(24.dp)
            )
        },
        modifier = modifier,
        onRename = onRename,
        onMerge = onMerge,
        onDelete = onDelete
    )
}

@Composable
fun FolderCardList(
    folderItem: FolderItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRename: (() -> Unit)? = null,
    onMerge: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val colors = AppTheme.colors

    CollectionCardList(
        title = folderItem.tag.name,
        noteCount = folderItem.noteCount,
        itemLabel = "Folder",
        onClick = onClick,
        icon = {
            Icon(
                imageVector = getFolderIcon(colors.primary),
                contentDescription = folderItem.tag.name,
                tint = colors.primary,
                modifier = Modifier.size(22.dp)
            )
        },
        modifier = modifier,
        onRename = onRename,
        onMerge = onMerge,
        onDelete = onDelete
    )
}
