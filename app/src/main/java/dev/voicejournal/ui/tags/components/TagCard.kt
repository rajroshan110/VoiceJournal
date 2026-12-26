package dev.voicejournal.ui.tags.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.voicejournal.domain.model.TagType
import dev.voicejournal.ui.components.CollectionCardGrid
import dev.voicejournal.ui.components.CollectionCardList
import dev.voicejournal.ui.components.getTagIcon
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.tags.TagItem

@Composable
fun TagCategoryIcon(
    tagType: TagType,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    if (tagType == TagType.PERSON) {
        Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            tint = colors.primary,
            modifier = modifier.size(size)
        )
    } else {
        Icon(
            imageVector = getTagIcon(colors.primary),
            contentDescription = null,
            tint = colors.primary,
            modifier = modifier.size(size)
        )
    }
}

@Composable
fun CategoryFolderCard(
    title: String,
    tagType: TagType,
    tagCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, colors.border.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = colors.primary.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        TagCategoryIcon(tagType = tagType, size = 24.dp)
                    }
                }

                Surface(
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "$tagCount ${if (tagCount == 1) "tag" else "tags"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Explore all $title tags",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
fun TagCardGrid(
    tagItem: TagItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRename: (() -> Unit)? = null,
    onMerge: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val displayTitle = remember(tagItem.tag.name) {
        tagItem.tag.name.trim().trimStart('#', '@').trim()
    }

    CollectionCardGrid(
        title = displayTitle,
        noteCount = tagItem.noteCount,
        itemLabel = "Tag",
        onClick = onClick,
        icon = { TagCategoryIcon(tagType = tagItem.tag.type, size = 24.dp) },
        modifier = modifier,
        onRename = onRename,
        onMerge = onMerge,
        onDelete = onDelete
    )
}

@Composable
fun TagCardList(
    tagItem: TagItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRename: (() -> Unit)? = null,
    onMerge: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val displayTitle = remember(tagItem.tag.name) {
        tagItem.tag.name.trim().trimStart('#', '@').trim()
    }

    CollectionCardList(
        title = displayTitle,
        noteCount = tagItem.noteCount,
        itemLabel = "Tag",
        onClick = onClick,
        icon = { TagCategoryIcon(tagType = tagItem.tag.type, size = 22.dp) },
        modifier = modifier,
        onRename = onRename,
        onMerge = onMerge,
        onDelete = onDelete
    )
}
