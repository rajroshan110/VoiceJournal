package dev.voicejournal.ui.folders

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.voicejournal.ui.components.getFolderIcon
import dev.voicejournal.ui.components.getGridViewIcon
import dev.voicejournal.ui.designsystem.components.SearchBar
import dev.voicejournal.ui.designsystem.components.buttons.AppFab
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.tokens.ComponentDimens
import dev.voicejournal.ui.designsystem.tokens.physicalMinTouchTarget
import dev.voicejournal.ui.folders.components.FolderCardGrid
import dev.voicejournal.ui.folders.components.FolderCardList
import dev.voicejournal.ui.components.getListViewIcon
import dev.voicejournal.ui.journal.components.LightboxDialog
import dev.voicejournal.ui.navigation.Screen
import dev.voicejournal.ui.designsystem.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    navController: NavController,
    viewModel: FoldersViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = AppTheme.colors
    val isWideLayout = AppTheme.windowInfo.isWideLayout

    var selectedLightboxImage by rememberSaveable { mutableStateOf<String?>(null) }
    var isSearchVisible by rememberSaveable { mutableStateOf(false) }

    // Handle system back button to exit selected folder first, or navigate back
    BackHandler(enabled = uiState.selectedFolder != null || isSearchVisible) {
        if (isSearchVisible) {
            isSearchVisible = false
            viewModel.setSearchQuery("")
        } else if (uiState.selectedFolder != null) {
            viewModel.selectFolder(null)
        }
    }

    val bottomContentClearance = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 88.dp

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            val selectedFolder = uiState.selectedFolder
            Box(modifier = Modifier.navigationBarsPadding()) {
                AppFab(
                    onClick = {
                        if (selectedFolder == null) {
                            viewModel.setCreateFolderDialogOpen(true)
                        } else {
                            navController.navigate(Screen.NoteDetail.createRoute(-1L, initialFolder = selectedFolder.name))
                        }
                    }
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = if (selectedFolder == null) "New Folder" else "New Note")
                }
            }
        }
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            Surface(
                color = colors.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ComponentDimens.TopBarHeight)
                        .padding(horizontal = 12.dp)
                ) {
                    if (isSearchVisible && uiState.selectedFolder == null) {
                        SearchBar(
                            query = uiState.searchQuery,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                            placeholder = "Search folders...",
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
                                onClick = {
                                    if (uiState.selectedFolder != null) {
                                        viewModel.selectFolder(null)
                                    } else {
                                        navController.popBackStack()
                                    }
                                },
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
                                text = uiState.selectedFolder?.name ?: "Folder Manager",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (uiState.selectedFolder == null) {
                                IconButton(
                                    onClick = { isSearchVisible = true },
                                    modifier = Modifier.physicalMinTouchTarget()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search Folders",
                                        tint = colors.textSecondary
                                    )
                                }

                                IconButton(
                                    onClick = { viewModel.toggleViewMode() },
                                    modifier = Modifier.physicalMinTouchTarget()
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isGridView) getListViewIcon(colors.textSecondary) else getGridViewIcon(colors.textSecondary),
                                        contentDescription = "Toggle view mode",
                                        tint = colors.textSecondary
                                    )
                                }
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
            val selectedFolder = uiState.selectedFolder

            if (selectedFolder != null) {
                // Folder Notes View
                val notes = uiState.notesInSelectedFolder

                if (notes.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize().padding(32.dp).padding(bottom = bottomContentClearance)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📁", style = MaterialTheme.typography.displayMedium.copy(fontSize = 48.sp, lineHeight = 56.sp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No notes in '${selectedFolder.name}'",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Add this folder tag to your journal entries or tap '+' to create a new note here.",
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
                                        imageVector = getFolderIcon(colors.primary),
                                        contentDescription = null,
                                        tint = colors.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "${notes.size} ${if (notes.size == 1) "note" else "notes"} in ${selectedFolder.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }

                        items(notes, key = { it.id }) { entry ->
                            dev.voicejournal.ui.folders.components.FolderNoteCard(
                                entry = entry,
                                onClick = {
                                    navController.navigate(Screen.NoteDetail.createRoute(entry.id))
                                },
                                timeFormat = uiState.timeFormat
                            )
                        }
                    }
                }
            } else {
                // All Folders View
                val filteredFolders = remember(uiState.folders, uiState.searchQuery) {
                    if (uiState.searchQuery.isBlank()) {
                        uiState.folders
                    } else {
                        uiState.folders.filter {
                            it.tag.name.contains(uiState.searchQuery, ignoreCase = true)
                        }
                    }
                }

                if (filteredFolders.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize().padding(32.dp).padding(bottom = bottomContentClearance)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📁", style = MaterialTheme.typography.displayMedium.copy(fontSize = 48.sp, lineHeight = 56.sp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (uiState.searchQuery.isBlank()) "No folders created yet" else "No matching folders",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (uiState.searchQuery.isBlank())
                                    "Tap '+' to create a new folder, or add folder tags to your journal notes!"
                                else "Try a different search keyword.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            if (uiState.searchQuery.isBlank()) {
                                Spacer(modifier = Modifier.height(20.dp))
                                AppPrimaryButton(
                                    onClick = { viewModel.setCreateFolderDialogOpen(true) }
                                ) {
                                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Create New Folder")
                                }
                            }
                        }
                    }
                } else if (uiState.isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isWideLayout) 3 else 2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentClearance),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredFolders, key = { it.tag.id }) { item ->
                            FolderCardGrid(
                                folderItem = item,
                                onClick = { viewModel.selectFolder(item.tag) },
                                onRename = { viewModel.setFolderToRename(item.tag) },
                                onMerge = { viewModel.setFolderToMerge(item.tag) },
                                onDelete = { viewModel.setFolderToDelete(item) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentClearance),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredFolders, key = { it.tag.id }) { item ->
                            FolderCardList(
                                folderItem = item,
                                onClick = { viewModel.selectFolder(item.tag) },
                                onRename = { viewModel.setFolderToRename(item.tag) },
                                onMerge = { viewModel.setFolderToMerge(item.tag) },
                                onDelete = { viewModel.setFolderToDelete(item) }
                            )
                        }
                    }
                }
            }
        }
        }
    }

    // Create Folder Dialog
    if (uiState.isCreateFolderDialogOpen) {
        var folderNameInput by rememberSaveable { mutableStateOf("") }

        AppAlertDialog(
            onDismissRequest = { viewModel.setCreateFolderDialogOpen(false) },
            title = {
                Text(
                    text = "New Folder",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                OutlinedTextField(
                    value = folderNameInput,
                    onValueChange = { folderNameInput = it },
                    placeholder = { Text("Enter folder name...", color = colors.textSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.border,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                AppPrimaryButton(
                    onClick = { viewModel.createFolder(folderNameInput) },
                    enabled = folderNameInput.isNotBlank()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setCreateFolderDialogOpen(false) }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Rename Folder Dialog
    val folderToRename = uiState.folderToRename
    if (folderToRename != null) {
        dev.voicejournal.ui.components.RenameItemDialog(
            itemTitle = "Rename Folder",
            currentName = folderToRename.name,
            onDismiss = { viewModel.setFolderToRename(null) },
            onConfirm = { newName -> viewModel.renameFolder(folderToRename, newName) }
        )
    }

    // Merge Folder Dialog
    val folderToMerge = uiState.folderToMerge
    if (folderToMerge != null) {
        val targetCandidates = uiState.folders.map { it.tag }.filter { it.id != folderToMerge.id }
        dev.voicejournal.ui.components.MergeItemDialog(
            title = "Merge Folder",
            sourceTag = folderToMerge,
            targetCandidates = targetCandidates,
            onDismiss = { viewModel.setFolderToMerge(null) },
            onConfirm = { targetTag -> viewModel.mergeFolder(folderToMerge, targetTag) }
        )
    }

    // Delete Folder Dialog
    val folderToDelete = uiState.folderToDelete
    if (folderToDelete != null) {
        dev.voicejournal.ui.components.DeleteTagOrFolderDialog(
            itemLabel = "Folder",
            itemName = folderToDelete.tag.name,
            noteCount = folderToDelete.noteCount,
            onDeleteTagOnly = { viewModel.deleteFolderOnly(folderToDelete.tag) },
            onDeleteTagAndNotes = { viewModel.deleteFolderAndNotes(folderToDelete.tag) },
            onDismiss = { viewModel.setFolderToDelete(null) }
        )
    }

    // Lightbox for note images
    if (selectedLightboxImage != null) {
        LightboxDialog(
            imageUri = selectedLightboxImage!!,
            onDismiss = { selectedLightboxImage = null }
        )
    }
}
