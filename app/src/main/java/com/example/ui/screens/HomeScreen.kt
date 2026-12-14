package com.example.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.DeviceVideoCapabilities
import com.example.model.LayerType
import com.example.model.MotionProject
import com.example.model.PerformanceSettings
import com.example.model.PreviewQuality
import com.example.model.SavedAnimation
import com.example.model.SoundClip
import com.example.model.SoundFolder
import com.example.ui.MotionCraftViewModel
import com.example.ui.theme.McAmber
import com.example.ui.theme.McBlack
import com.example.ui.theme.McObsidian
import com.example.ui.theme.McPurpleDeep
import com.example.ui.theme.McPurpleLight
import com.example.ui.theme.McPurpleVibrant
import com.example.ui.theme.McSilver
import com.example.ui.theme.McSilverMuted
import com.example.ui.theme.McSurface
import com.example.ui.theme.McSurfaceBorder
import com.example.ui.theme.McSurfaceElevated
import com.example.ui.theme.McWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MotionCraftViewModel,
    onOpenEditor: () -> Unit,
    onOpenLibrary: () -> Unit = {}
) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val savedAnimations by viewModel.savedAnimations.collectAsStateWithLifecycle()
    val soundFolders by viewModel.soundFolders.collectAsStateWithLifecycle()
    val soundClips by viewModel.allSoundClips.collectAsStateWithLifecycle()
    val perfSettings by viewModel.performanceSettings.collectAsStateWithLifecycle()

    var showNewProjectDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<MotionProject?>(null) }
    var showSavedAnimationsSheet by remember { mutableStateOf(false) }
    var showSoundLibrarySheet by remember { mutableStateOf(false) }
    var showPerfSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = McBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            // Top Brand Row matching reference
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(McPurpleLight, McPurpleDeep)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "M",
                            color = McWhite,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Motion Craft",
                            style = MaterialTheme.typography.titleLarge,
                            color = McWhite
                        )
                        Text(
                            text = "3D Motion • No Watermark",
                            style = MaterialTheme.typography.labelMedium,
                            color = McSilverMuted
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onOpenLibrary,
                        modifier = Modifier.testTag("open_saved_animations_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Animation,
                            contentDescription = "My Library",
                            tint = McSilver
                        )
                    }
                    IconButton(
                        onClick = { showSoundLibrarySheet = true },
                        modifier = Modifier.testTag("open_sound_library_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Sound Library",
                            tint = McSilver
                        )
                    }
                    IconButton(
                        onClick = { showPerfSheet = true },
                        modifier = Modifier.testTag("open_perf_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = "Performance Settings",
                            tint = McSilver
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Large "+ New project" Purple CTA matching Reference Screen 1
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(McPurpleVibrant, McPurpleDeep)
                        )
                    )
                    .clickable { showNewProjectDialog = true }
                    .testTag("new_project_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = McWhite,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "New project",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                        color = McWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent projects",
                    style = MaterialTheme.typography.titleMedium,
                    color = McWhite
                )
                if (projects.isNotEmpty()) {
                    Text(
                        text = "${projects.size} saved on device",
                        style = MaterialTheme.typography.labelMedium,
                        color = McSilverMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (projects.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(McSurface)
                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(20.dp))
                            .padding(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = null,
                            tint = McPurpleLight,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No projects yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = McWhite
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap + New project to create your first keyframed motion graphic or video edit.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = McSilverMuted
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(projects, key = { it.id }) { project ->
                        ProjectGridCard(
                            project = project,
                            onClick = {
                                viewModel.openProject(project.id, onLoaded = onOpenEditor)
                            },
                            onRename = { renameTarget = project },
                            onDelete = { viewModel.deleteProject(project.id) }
                        )
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onCreate = { name, w, h, starter ->
                showNewProjectDialog = false
                viewModel.createNewProject(
                    name = name,
                    aspectWidth = w,
                    aspectHeight = h,
                    includeStarterElement = starter,
                    onCreated = { onOpenEditor() }
                )
            }
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            title = "Rename project",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                viewModel.renameProject(target.id, newName)
                renameTarget = null
            }
        )
    }

    if (showSavedAnimationsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSavedAnimationsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            SavedAnimationsSheetContent(
                animations = savedAnimations,
                onRename = { id, newName -> viewModel.renameSavedAnimation(id, newName) },
                onDelete = { id -> viewModel.deleteSavedAnimation(id) }
            )
        }
    }

    if (showSoundLibrarySheet) {
        ModalBottomSheet(
            onDismissRequest = { showSoundLibrarySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            SoundLibrarySheetContent(
                folders = soundFolders,
                clips = soundClips,
                onCreateFolder = { viewModel.createSoundFolder(it) },
                onDeleteFolder = { viewModel.deleteSoundFolder(it) },
                onImportAudioToFolder = { folderId, uri -> viewModel.importSoundIntoFolder(folderId, uri) },
                onDeleteClip = { viewModel.deleteSoundClip(it) }
            )
        }
    }

    if (showPerfSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPerfSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = McObsidian,
            contentColor = McWhite
        ) {
            PerformanceSettingsSheetContent(
                settings = perfSettings,
                capabilities = viewModel.deviceCapabilities,
                onUpdate = { viewModel.updatePerformanceSettings(it) }
            )
        }
    }
}

@Composable
private fun ProjectGridCard(
    project: MotionProject,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateStr = remember(project.updatedAt) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(project.updatedAt))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("project_card_${project.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = McSurface),
        border = BorderStroke(1.dp, McSurfaceBorder)
    ) {
        Column {
            // Mini Visual Thumbnail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.35f)
                    .background(McBlack),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val hasShape = project.layers.any { it.type == LayerType.SHAPE }
                    val hasText = project.layers.any { it.type == LayerType.TEXT }
                    val has3D = project.layers.any { it.effects.any { e -> e.effectId.startsWith("3d_") } }
                    if (hasShape || project.layers.isNotEmpty()) {
                        val boxSize = size.minDimension * 0.42f
                        rotate(degrees = 10f) {
                            drawRoundRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(McPurpleLight, McPurpleDeep)
                                ),
                                topLeft = Offset((size.width - boxSize) / 2f, (size.height - boxSize) / 2f),
                                size = Size(boxSize, boxSize),
                                cornerRadius = CornerRadius(18f, 18f)
                            )
                        }
                    }
                    if (hasText) {
                        drawRoundRect(
                            color = McSilver.copy(alpha = 0.7f),
                            topLeft = Offset(size.width * 0.28f, size.height * 0.72f),
                            size = Size(size.width * 0.44f, 6f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                    if (has3D) {
                        drawCircle(
                            color = McAmber,
                            radius = 5f,
                            center = Offset(size.width - 18f, 18f)
                        )
                    }
                }

                // Duration badge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(McBlack.copy(alpha = 0.75f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatTimeShort(project.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = McSilver
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = McWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${project.layers.size} layers • $dateStr",
                        style = MaterialTheme.typography.labelMedium,
                        color = McSilverMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Project options",
                            tint = McSilverMuted
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = McSurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename", color = McWhite) },
                            leadingIcon = {
                                Icon(Icons.Default.DriveFileRenameOutline, null, tint = McSilver)
                            },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = Color(0xFFEF4444)) },
                            leadingIcon = {
                                Icon(Icons.Default.Delete, null, tint = Color(0xFFEF4444))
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
    }
}

@Composable
private fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Int, Int, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("Motion Project") }
    var aspectIndex by remember { mutableStateOf(0) }
    var includeStarter by remember { mutableStateOf(true) }
    val aspects = listOf(
        Triple("9:16 Portrait", 1080, 1920),
        Triple("1:1 Square", 1080, 1080),
        Triple("16:9 Wide", 1920, 1080)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = McSurface,
        titleContentColor = McWhite,
        textContentColor = McSilver,
        title = { Text("Create project", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = McPurpleVibrant,
                        unfocusedBorderColor = McSurfaceBorder,
                        focusedTextColor = McWhite,
                        unfocusedTextColor = McWhite,
                        focusedLabelColor = McPurpleLight,
                        unfocusedLabelColor = McSilverMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Canvas ratio", style = MaterialTheme.typography.labelMedium, color = McSilver)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    aspects.forEachIndexed { idx, (label, _, _) ->
                        FilterChip(
                            selected = aspectIndex == idx,
                            onClick = { aspectIndex = idx },
                            label = { Text(label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = McPurpleVibrant,
                                selectedLabelColor = McWhite,
                                containerColor = McSurfaceElevated,
                                labelColor = McSilver
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Include starter motion box", style = MaterialTheme.typography.bodyMedium, color = McSilver)
                    Switch(
                        checked = includeStarter,
                        onCheckedChange = { includeStarter = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = McWhite, checkedTrackColor = McPurpleVibrant)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val (_, w, h) = aspects[aspectIndex]
                    onCreate(name, w, h, includeStarter)
                },
                colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = McSilver)
            }
        }
    )
}

@Composable
fun RenameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = McSurface,
        title = { Text(title, color = McWhite) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = McPurpleVibrant,
                    unfocusedBorderColor = McSurfaceBorder,
                    focusedTextColor = McWhite,
                    unfocusedTextColor = McWhite
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = McSilver) }
        }
    )
}

@Composable
private fun SavedAnimationsSheetContent(
    animations: List<SavedAnimation>,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    var renameTarget by remember { mutableStateOf<SavedAnimation?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding()
    ) {
        Text("Saved animations", style = MaterialTheme.typography.titleLarge, color = McWhite)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Reuse your custom keyframe curves across any layer or project.",
            style = MaterialTheme.typography.bodyMedium,
            color = McSilverMuted
        )
        Spacer(modifier = Modifier.height(16.dp))

        if (animations.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(McSurface)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "No saved animations yet. Open the Keyframe panel in the editor and tap Save animation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = McSilverMuted
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(340.dp)
            ) {
                items(animations, key = { it.id }) { anim ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(McSurface)
                            .border(1.dp, McSurfaceBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(anim.name, style = MaterialTheme.typography.titleMedium, color = McWhite)
                            Text(
                                "${anim.keyframes.size} keyframes",
                                style = MaterialTheme.typography.labelMedium,
                                color = McAmber
                            )
                        }
                        Row {
                            IconButton(onClick = { renameTarget = anim }) {
                                Icon(Icons.Default.DriveFileRenameOutline, "Rename", tint = McSilver)
                            }
                            IconButton(onClick = { onDelete(anim.id) }) {
                                Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFEF4444))
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }

    renameTarget?.let { target ->
        RenameDialog(
            title = "Rename animation",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                onRename(target.id, newName)
                renameTarget = null
            }
        )
    }
}

@Composable
private fun SoundLibrarySheetContent(
    folders: List<SoundFolder>,
    clips: List<SoundClip>,
    onCreateFolder: (String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onImportAudioToFolder: (String, Uri) -> Unit,
    onDeleteClip: (String) -> Unit
) {
    var selectedFolderId by remember(folders) { mutableStateOf<String?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var playingClipId by remember { mutableStateOf<String?>(null) }
    val previewPlayer = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { previewPlayer.value?.release() }
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val folderId = selectedFolderId
        if (uri != null && folderId != null) {
            onImportAudioToFolder(folderId, uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedFolderId != null) {
                    IconButton(onClick = { selectedFolderId = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to folders", tint = McWhite)
                    }
                }
                Column {
                    val activeFolder = folders.firstOrNull { it.id == selectedFolderId }
                    Text(
                        text = activeFolder?.name ?: "Sound Effects Library",
                        style = MaterialTheme.typography.titleLarge,
                        color = McWhite
                    )
                    Text(
                        text = "Personal device sounds • No built-in clutter",
                        style = MaterialTheme.typography.labelMedium,
                        color = McSilverMuted
                    )
                }
            }
            if (selectedFolderId == null) {
                IconButton(onClick = { showCreateFolder = true }) {
                    Icon(Icons.Default.CreateNewFolder, "New folder", tint = McPurpleLight)
                }
            } else {
                OutlinedButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    border = BorderStroke(1.dp, McPurpleVibrant),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = McWhite)
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (selectedFolderId == null) {
            if (folders.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(McSurface)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Create a folder to organize your own sound effects.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = McSilverMuted
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { showCreateFolder = true },
                            colors = ButtonDefaults.buttonColors(containerColor = McPurpleVibrant)
                        ) {
                            Text("New Folder")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(320.dp)
                ) {
                    items(folders, key = { it.id }) { folder ->
                        val count = clips.count { it.folderId == folder.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(McSurface)
                                .clickable { selectedFolderId = folder.id }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, null, tint = McPurpleLight)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(folder.name, style = MaterialTheme.typography.titleMedium, color = McWhite)
                                    Text("$count sounds", style = MaterialTheme.typography.labelMedium, color = McSilverMuted)
                                }
                            }
                            IconButton(onClick = { onDeleteFolder(folder.id) }) {
                                Icon(Icons.Default.Delete, "Delete folder", tint = McSilverMuted)
                            }
                        }
                    }
                }
            }
        } else {
            val folderClips = clips.filter { it.folderId == selectedFolderId }
            if (folderClips.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(McSurface)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Tap Import to add audio files from your phone into this folder.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = McSilverMuted
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(320.dp)
                ) {
                    items(folderClips, key = { it.id }) { clip ->
                        val isPlayingThis = playingClipId == clip.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(McSurface)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            previewPlayer.value?.release()
                                            previewPlayer.value = null
                                        }
                                        if (isPlayingThis) {
                                            playingClipId = null
                                        } else {
                                            runCatching {
                                                val mp = MediaPlayer().apply {
                                                    setDataSource(clip.uri)
                                                    prepare()
                                                    setOnCompletionListener { playingClipId = null }
                                                    start()
                                                }
                                                previewPlayer.value = mp
                                                playingClipId = clip.id
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(McPurpleVibrant.copy(alpha = 0.22f))
                                ) {
                                    Icon(
                                        imageVector = if (isPlayingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = "Preview sound",
                                        tint = McPurpleLight
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(clip.name, color = McWhite, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatTimeShort(clip.durationMs), color = McSilverMuted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            IconButton(onClick = { onDeleteClip(clip.id) }) {
                                Icon(Icons.Default.Delete, "Delete clip", tint = McSilverMuted)
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showCreateFolder) {
        RenameDialog(
            title = "New sound folder",
            initialName = "Whooshes",
            onDismiss = { showCreateFolder = false },
            onConfirm = {
                onCreateFolder(it)
                showCreateFolder = false
            }
        )
    }
}

@Composable
private fun PerformanceSettingsSheetContent(
    settings: PerformanceSettings,
    capabilities: DeviceVideoCapabilities,
    onUpdate: (PerformanceSettings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Device Performance", style = MaterialTheme.typography.titleLarge, color = McWhite)
        Text(
            "Optimize editing smoothness and memory on your Android device.",
            style = MaterialTheme.typography.bodyMedium,
            color = McSilverMuted
        )

        Text("Preview Quality", style = MaterialTheme.typography.labelMedium, color = McSilver)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PreviewQuality.entries.forEach { quality ->
                val selected = settings.previewQuality == quality
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) McPurpleVibrant.copy(alpha = 0.22f) else McSurface)
                        .border(
                            1.dp,
                            if (selected) McPurpleVibrant else McSurfaceBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onUpdate(settings.copy(previewQuality = quality)) }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(quality.label, style = MaterialTheme.typography.titleMedium, color = McWhite)
                        Text(quality.description, style = MaterialTheme.typography.labelMedium, color = McSilverMuted)
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(McPurpleVibrant)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(McSurface)
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Hardware Acceleration", style = MaterialTheme.typography.titleMedium, color = McWhite)
                Text(
                    "Max encoder: ${capabilities.maxSupportedWidth}x${capabilities.maxSupportedHeight} • H.265: ${if (capabilities.supportsHevc) "Yes" else "No"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = McSilverMuted
                )
            }
            Switch(
                checked = settings.gpuAcceleration,
                onCheckedChange = { onUpdate(settings.copy(gpuAcceleration = it)) },
                colors = SwitchDefaults.colors(checkedThumbColor = McWhite, checkedTrackColor = McPurpleVibrant)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

fun formatTimeShort(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
