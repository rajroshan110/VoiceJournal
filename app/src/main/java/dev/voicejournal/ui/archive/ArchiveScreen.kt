package dev.voicejournal.ui.archive

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.voicejournal.ui.components.getArchiveIcon
import dev.voicejournal.ui.designsystem.components.SearchBar
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import dev.voicejournal.domain.model.LocalNavigationBarConfig
import dev.voicejournal.ui.designsystem.motion.NavigationMotion
import dev.voicejournal.ui.folders.components.FolderNoteCard
import dev.voicejournal.ui.navigation.BottomNavHostOverlay
import dev.voicejournal.ui.navigation.Screen
import dev.voicejournal.ui.navigation.rememberBottomNavScrollState
import dev.voicejournal.ui.designsystem.theme.AppTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArchiveScreen(
    navController: NavController,
    viewModel: ArchiveViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectionState by viewModel.selectionState.collectAsStateWithLifecycle()
    val colors = AppTheme.colors

    var isSearchVisible by rememberSaveable { mutableStateOf(false) }
    var showUnarchiveConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirmDialog by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = selectionState.isSelectionMode || isSearchVisible) {
        if (selectionState.isSelectionMode) {
            viewModel.clearSelection()
        } else if (isSearchVisible) {
            isSearchVisible = false
            viewModel.setSearchQuery("")
        }
    }

    val context = LocalContext.current
    val navConfig = LocalNavigationBarConfig.current
    val isReducedMotion = remember(context) { NavigationMotion.isReducedMotion(context) }
    val bottomNavScrollState = rememberBottomNavScrollState(
        disableAutoHide = navConfig.disableAutoHide || selectionState.isSelectionMode || isSearchVisible,
        isReducedMotion = isReducedMotion
    )

    BottomNavHostOverlay(
        navController = navController,
        scrollState = bottomNavScrollState
    ) { bottomContentClearance ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .nestedScroll(bottomNavScrollState.nestedScrollConnection)
        ) {
            Surface(
                color = colors.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                if (selectionState.isSelectionMode) {
                    // Selection Mode Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = { viewModel.clearSelection() },
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear Selection",
                                    tint = colors.textPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${selectionState.selectedCount} selected",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Unarchive Icon Button
                            IconButton(
                                onClick = { showUnarchiveConfirmDialog = true },
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = getArchiveIcon(colors.primary),
                                    contentDescription = "Unarchive Selected Notes",
                                    tint = colors.primary
                                )
                            }

                            // Delete Icon Button (Move to Trash)
                            IconButton(
                                onClick = { showDeleteConfirmDialog = true },
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Move Selected Notes to Trash",
                                    tint = colors.error
                                )
                            }
                        }
                    }
                } else {
                    // Standard Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSearchVisible) {
                            SearchBar(
                                query = uiState.searchQuery,
                                onQueryChange = { viewModel.setSearchQuery(it) },
                                placeholder = "Search archived notes...",
                                requestFocusOnLaunch = true,
                                onClose = {
                                    isSearchVisible = false
                                    viewModel.setSearchQuery("")
                                },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = { navController.popBackStack() },
                                    modifier = Modifier.physicalMinTouchTarget()
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = colors.textPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Archive",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            IconButton(
                                onClick = { isSearchVisible = true },
                                modifier = Modifier.physicalMinTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "Search Archived Notes",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
            if (uiState.isLoading) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    CircularProgressIndicator(color = colors.primary)
                }
            } else if (uiState.entries.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                        .padding(bottom = bottomContentClearance)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("📥", style = MaterialTheme.typography.displayMedium.copy(fontSize = 48.sp, lineHeight = 56.sp))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No Archived Notes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Notes you archive from Note Detail will appear here, keeping your main feed clean.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentClearance),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Surface(
                            color = colors.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = getArchiveIcon(colors.primary),
                                    contentDescription = null,
                                    tint = colors.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "${uiState.entries.size} ${if (uiState.entries.size == 1) "note" else "notes"} in Archive",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }

                    items(uiState.entries, key = { it.id }) { entry ->
                        val isSelected = entry.id in selectionState.selectedIds
                        FolderNoteCard(
                            entry = entry,
                            isSelected = isSelected,
                            onClick = {
                                if (selectionState.isSelectionMode) {
                                    viewModel.toggleSelection(entry.id)
                                } else {
                                    navController.navigate(Screen.NoteDetail.createRoute(entry.id))
                                }
                            },
                            onLongClick = {
                                viewModel.toggleSelectionMode(entry.id)
                            },
                            timeFormat = uiState.timeFormat
                        )
                    }
                }
            }
        }
        }
    }

    // Unarchive Confirmation Dialog
    if (showUnarchiveConfirmDialog) {
        val count = selectionState.selectedCount
        AppAlertDialog(
            onDismissRequest = { showUnarchiveConfirmDialog = false },
            title = {
                Text(
                    text = "Unarchive notes?",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to unarchive $count selected note(s)? They will be restored to your Journal and Calendar tabs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = {
                        showUnarchiveConfirmDialog = false
                        viewModel.unarchiveSelectedEntries()
                    }
                ) {
                    Text("Unarchive")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnarchiveConfirmDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Delete Confirmation Dialog (Move to Trash)
    if (showDeleteConfirmDialog) {
        val count = selectionState.selectedCount
        dev.voicejournal.ui.components.MoveToTrashDialog(
            message = "Are you sure you want to move $count selected note(s) to Trash?",
            onConfirm = {
                showDeleteConfirmDialog = false
                viewModel.deleteSelectedEntries()
            },
            onDismiss = { showDeleteConfirmDialog = false }
        )
    }
}
