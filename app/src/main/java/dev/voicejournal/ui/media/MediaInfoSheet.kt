package dev.voicejournal.ui.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.voicejournal.domain.model.TimeFormat
import dev.voicejournal.ui.designsystem.components.buttons.AppSecondaryOutlinedButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppModalBottomSheet
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.util.TimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaInfoSheet(
    attachment: MediaAttachment,
    noteTimestampMs: Long? = null,
    timeFormat: TimeFormat = TimeFormat.SYSTEM_DEFAULT,
    onOpenExternally: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors

    var isLoading by remember(attachment.uri) { mutableStateOf(true) }
    var metadata by remember(attachment.uri) { mutableStateOf<MediaMetadata?>(null) }

    LaunchedEffect(attachment.uri) {
        isLoading = true
        metadata = MediaFileActions.inspectMetadata(context, attachment)
        isLoading = false
    }

    AppModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.SpaceLg)
                .padding(bottom = Spacing.SpaceXl),
            verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)
        ) {
            Text(
                text = if (attachment.isVideo) "Video details" else "Photo details",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            HorizontalDivider(color = colors.divider)

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.SpaceXl),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = colors.primary,
                        strokeWidth = 2.5.dp
                    )
                }
            } else {
                val info = metadata
                if (info != null) {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceXs)) {
                            InfoRow(
                                label = "File name",
                                value = info.fileName.ifBlank { "Unknown" }
                            )

                            val dimensionValue = if (info.widthPx != null && info.heightPx != null) {
                                val ratio = MediaFileActions.formatAspectRatio(info.widthPx, info.heightPx)
                                if (ratio != null) "${info.widthPx} × ${info.heightPx} px ($ratio)"
                                else "${info.widthPx} × ${info.heightPx} px"
                            } else {
                                if (info.exists) "Unavailable" else "File missing"
                            }
                            InfoRow(label = "Dimensions", value = dimensionValue)

                            info.durationMs?.takeIf { it > 0L }?.let { dur ->
                                InfoRow(
                                    label = "Duration",
                                    value = dev.voicejournal.data.media.VideoProcessor.formatDurationShort(dur)
                                )
                            }

                            info.sizeBytes?.let { bytes ->
                                InfoRow(label = "File size", value = MediaFileActions.formatFileSize(bytes))
                            }

                            val formatLabel = info.mimeType.substringAfter('/', info.mimeType).uppercase()
                            InfoRow(label = "Format", value = formatLabel)

                            val dateMs = info.lastModifiedMs ?: noteTimestampMs
                            if (dateMs != null && dateMs > 0L) {
                                val formattedDate = TimeFormatter.formatHeaderDateTime(
                                    timestamp = dateMs,
                                    timeFormat = timeFormat,
                                    context = context
                                )
                                InfoRow(label = "Saved on", value = formattedDate)
                            }

                            InfoRow(
                                label = "Storage",
                                value = when {
                                    !info.exists -> "Missing from storage"
                                    info.isInternalStorage -> "Stored inside VoiceJournal"
                                    else -> "External media URI"
                                }
                            )
                        }
                    }

                    if (onOpenExternally != null && info.exists) {
                        Spacer(modifier = Modifier.height(Spacing.SpaceXs))
                        AppSecondaryOutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenExternally()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = MediaViewerIcons.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(IconSize.IconSm)
                            )
                            Spacer(modifier = Modifier.width(Spacing.SpaceXs))
                            Text(
                                text = "Open with another app",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.width(104.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
